package com.termux.x11;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.Log;

import com.termux.x11.X11ProtocolTypes.DisplaySnapshot;
import com.termux.x11.X11ProtocolTypes.Drawable;
import com.termux.x11.X11ProtocolTypes.X11Font;
import com.termux.x11.X11ProtocolTypes.X11GC;
import com.termux.x11.X11ProtocolTypes.X11Pixmap;
import com.termux.x11.X11ProtocolTypes.X11Property;
import com.termux.x11.X11ProtocolTypes.X11Window;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Embedded pure-Android X11R6 protocol server engine for Termux:X11 displays (`:0`, `:1`, ...).
 * Listens on TCP `127.0.0.1:(6000 + displayNumber)` so any X11 client in Termux (`tkinter`,
 * `pygame`, `matplotlib`, `xclock`, `xterm`, `gtk`, `qt`, `openbox`, `xfce4`) renders directly
 * onto [LorieView] with zero NDK/W^X blockers and full multi-display isolation.
 */
public final class X11ServerEngine {

    private static final String TAG = "TermuxX11Server";
    private static final int BASE_X11_PORT = 6000;
    private static final int TITLE_BAR_HEIGHT = 28;

    public interface Listener {
        void onFrameDirty(int displayNumber);
        void onDisplayStateChanged(DisplaySnapshot snapshot, boolean newlyMappedWindow);
    }

    public final int displayNumber;
    public final int port;
    private volatile int screenWidth;
    private volatile int screenHeight;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicInteger clientIdGen = new AtomicInteger(1);
    private final AtomicInteger atomIdGen = new AtomicInteger(69);

    private ServerSocket serverSocket;
    private Thread acceptThread;

    private final Map<Integer, ClientConnection> clients = new ConcurrentHashMap<>();
    private final Map<Integer, X11Window> windows = new ConcurrentHashMap<>();
    private final Map<Integer, X11Pixmap> pixmaps = new ConcurrentHashMap<>();
    private final Map<Integer, X11GC> gcs = new ConcurrentHashMap<>();
    private final Map<Integer, X11Font> fonts = new ConcurrentHashMap<>();
    private final Map<String, Integer> atomByName = new ConcurrentHashMap<>();
    private final Map<Integer, String> atomById = new ConcurrentHashMap<>();
    private final Map<Integer, Integer> selectionOwners = new ConcurrentHashMap<>();
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();

    private final X11Window rootWindow;
    private final X11Font defaultFont;
    private volatile int focusedWindowId = X11ProtocolTypes.ROOT_WINDOW_ID;
    private volatile int pointerX = 240;
    private volatile int pointerY = 240;
    private volatile int pointerButtons = 0;
    private volatile int modifierState = 0;

    // Window drag state for interactive titlebars
    private volatile int draggingWindowId = 0;
    private int dragOffsetX = 0;
    private int dragOffsetY = 0;

    private final Paint chromeBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chromeBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chromeTitlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chromeClosePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);

    public X11ServerEngine(int displayNumber, int initialWidth, int initialHeight) {
        this.displayNumber = displayNumber;
        this.port = BASE_X11_PORT + displayNumber;
        this.screenWidth = Math.max(320, initialWidth);
        this.screenHeight = Math.max(240, initialHeight);

        initPredefinedAtoms();
        this.defaultFont = new X11Font(0, "fixed");
        this.rootWindow = new X11Window(
                X11ProtocolTypes.ROOT_WINDOW_ID,
                0,
                0,
                0,
                this.screenWidth,
                this.screenHeight,
                0,
                24,
                1
        );
        this.rootWindow.backgroundPixel = 0xFF0E131D;
        this.rootWindow.mapped = true;
        // Lazy root bitmap allocation: 0 KB RAM until a GUI client explicitly draws onto the root window
        windows.put(rootWindow.id, rootWindow);

        chromeBgPaint.setColor(0xFF1B2333);
        chromeBorderPaint.setColor(0xFF38BDF8);
        chromeBorderPaint.setStyle(Paint.Style.STROKE);
        chromeBorderPaint.setStrokeWidth(1.5f);
        chromeTitlePaint.setColor(0xFFE2E8F0);
        chromeTitlePaint.setTextSize(15f);
        chromeClosePaint.setColor(0xFFEF4444);
    }

    private void initPredefinedAtoms() {
        String[] predefined = {
                "", "PRIMARY", "SECONDARY", "ARC", "ATOM", "BITMAP", "CARDINAL", "COLORMAP",
                "CURSOR", "CUT_BUFFER0", "CUT_BUFFER1", "CUT_BUFFER2", "CUT_BUFFER3", "CUT_BUFFER4",
                "CUT_BUFFER5", "CUT_BUFFER6", "CUT_BUFFER7", "DRAWABLE", "FONT", "INTEGER", "PIXMAP",
                "POINT", "RECTANGLE", "RESOURCE_MANAGER", "RGB_COLOR_MAP", "RGB_BEST_MAP",
                "RGB_BLUE_MAP", "RGB_DEFAULT_MAP", "RGB_GRAY_MAP", "RGB_GREEN_MAP", "RGB_RED_MAP",
                "STRING", "VISUALID", "WINDOW", "WM_COMMAND", "WM_HINTS", "WM_CLIENT_MACHINE",
                "WM_ICON_NAME", "WM_ICON_SIZE", "WM_NAME", "WM_NORMAL_HINTS", "WM_SIZE_HINTS",
                "WM_ZOOM_HINTS", "MIN_SPACE", "NORM_SPACE", "MAX_SPACE", "END_SPACE", "SUPERSCRIPT_X",
                "SUPERSCRIPT_Y", "SUBSCRIPT_X", "SUBSCRIPT_Y", "UNDERLINE_POSITION",
                "UNDERLINE_THICKNESS", "STRIKEOUT_ASCENT", "STRIKEOUT_DESCENT", "ITALIC_ANGLE",
                "X_HEIGHT", "QUAD_WIDTH", "WEIGHT", "POINT_SIZE", "RESOLUTION", "COPYRIGHT", "NOTICE",
                "FONT_NAME", "FAMILY_NAME", "FULL_NAME", "CAP_HEIGHT", "WM_CLASS", "WM_TRANSIENT_FOR"
        };
        for (int i = 1; i < predefined.length; i++) {
            atomByName.put(predefined[i], i);
            atomById.put(i, predefined[i]);
        }
        internAtom("UTF8_STRING", false);
        internAtom("WM_PROTOCOLS", false);
        internAtom("WM_DELETE_WINDOW", false);
        internAtom("_NET_WM_NAME", false);
        internAtom("CLIPBOARD", false);
        internAtom("TARGETS", false);
    }

    public int internAtom(String name, boolean onlyIfExists) {
        Integer existing = atomByName.get(name);
        if (existing != null) return existing;
        if (onlyIfExists) return 0;
        int id = atomIdGen.getAndIncrement();
        Integer prev = atomByName.putIfAbsent(name, id);
        if (prev != null) return prev;
        atomById.put(id, name);
        return id;
    }

    public void addListener(Listener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    public boolean isRunning() {
        return running.get();
    }

    public int getScreenWidth() {
        return screenWidth;
    }

    public int getScreenHeight() {
        return screenHeight;
    }

    public int getPointerX() {
        return pointerX;
    }

    public int getPointerY() {
        return pointerY;
    }

    public synchronized boolean start() {
        if (running.get()) return true;
        try {
            serverSocket = new ServerSocket(port, 32, InetAddress.getByName("127.0.0.1"));
            serverSocket.setReuseAddress(true);
            running.set(true);
            acceptThread = new Thread(this::acceptLoop, "TermuxX11-Accept-:" + displayNumber);
            acceptThread.setDaemon(true);
            acceptThread.start();
            notifyStateChanged(false);
            Log.i(TAG, "Started Termux:X11 display :" + displayNumber + " on 127.0.0.1:" + port);
            return true;
        } catch (IOException e) {
            Log.e(TAG, "Failed to bind X11 display :" + displayNumber + " on port " + port, e);
            return false;
        }
    }

    public synchronized void stop() {
        if (!running.getAndSet(false)) return;
        try {
            if (serverSocket != null) serverSocket.close();
        } catch (IOException ignored) {}
        for (ClientConnection c : clients.values()) {
            c.closeQuietly();
        }
        clients.clear();
        for (X11Window w : windows.values()) {
            if (w.id != rootWindow.id) w.dispose();
        }
        windows.clear();
        windows.put(rootWindow.id, rootWindow);
        rootWindow.children.clear();
        for (X11Pixmap p : pixmaps.values()) {
            p.dispose();
        }
        pixmaps.clear();
        gcs.clear();
        notifyStateChanged(false);
    }

    public void setScreenSize(int width, int height) {
        int w = Math.max(320, Math.min(width, 3840));
        int h = Math.max(240, Math.min(height, 2160));
        if (w == screenWidth && h == screenHeight) return;
        screenWidth = w;
        screenHeight = h;
        synchronized (rootWindow) {
            if (rootWindow.bitmap != null && !rootWindow.bitmap.isRecycled()) {
                rootWindow.resize(w, h, 0xFF0E131D);
            } else {
                rootWindow.width = w;
                rootWindow.height = h;
            }
        }
        notifyFrameDirty();
        notifyStateChanged(false);
    }

    public DisplaySnapshot snapshot() {
        int mappedCount = 0;
        String activeTitle = "";
        for (Integer childId : rootWindow.children) {
            X11Window w = windows.get(childId);
            if (w != null && w.mapped && w.windowClass != 2) {
                mappedCount++;
                if (w.title != null && !w.title.isEmpty()) {
                    activeTitle = w.title;
                }
            }
        }
        return new DisplaySnapshot(
                displayNumber,
                port,
                screenWidth,
                screenHeight,
                running.get(),
                clients.size(),
                mappedCount,
                activeTitle
        );
    }

    private void acceptLoop() {
        while (running.get()) {
            try {
                Socket socket = serverSocket.accept();
                socket.setTcpNoDelay(true);
                int cid = clientIdGen.getAndIncrement();
                ClientConnection conn = new ClientConnection(cid, socket);
                clients.put(cid, conn);
                notifyStateChanged(false);
                Thread t = new Thread(conn, "TermuxX11-Client-" + displayNumber + "-" + cid);
                t.setDaemon(true);
                t.start();
            } catch (IOException e) {
                if (running.get()) {
                    Log.w(TAG, "Accept error on :" + displayNumber + ": " + e.getMessage());
                }
            }
        }
    }

    private void notifyFrameDirty() {
        for (Listener l : listeners) {
            l.onFrameDirty(displayNumber);
        }
    }

    private void notifyStateChanged(boolean newlyMappedWindow) {
        DisplaySnapshot snap = snapshot();
        for (Listener l : listeners) {
            l.onDisplayStateChanged(snap, newlyMappedWindow);
        }
    }

    /**
     * Composites the root screen and all mapped X11 windows onto the target Android Canvas.
     */
    public void compositeToCanvas(Canvas canvas) {
        canvas.drawColor(0xFF0B101B);
        synchronized (rootWindow) {
            if (rootWindow.bitmap != null && !rootWindow.bitmap.isRecycled()) {
                canvas.drawBitmap(rootWindow.bitmap, 0f, 0f, bitmapPaint);
            }
        }
        for (Integer childId : rootWindow.children) {
            X11Window top = windows.get(childId);
            if (top == null || !top.mapped || top.windowClass == 2) continue;
            drawWindowSubtree(canvas, top, 0, 0, true);
        }
    }

    private void drawWindowSubtree(Canvas canvas, X11Window win, int originX, int originY, boolean isTopLevel) {
        int wx = originX + win.x;
        int wy = originY + win.y;
        boolean showChrome = isTopLevel && !win.overrideRedirect && (win.width < screenWidth - 8 || win.height < screenHeight - 8);
        if (showChrome) {
            int topBarY = Math.max(0, wy - TITLE_BAR_HEIGHT);
            canvas.drawRect(wx - 1f, topBarY, wx + win.width + 1f, wy, chromeBgPaint);
            String label = (win.title != null && !win.title.isEmpty()) ? win.title : ("X11 Window 0x" + Integer.toHexString(win.id));
            canvas.save();
            canvas.clipRect(wx + 6f, topBarY, wx + win.width - 28f, wy);
            canvas.drawText(label, wx + 8f, topBarY + 19f, chromeTitlePaint);
            canvas.restore();
            // Close button dot
            canvas.drawCircle(wx + win.width - 14f, topBarY + TITLE_BAR_HEIGHT / 2f, 7f, chromeClosePaint);
            canvas.drawRect(wx - 1f, topBarY, wx + win.width + 1f, wy + win.height + 1f, chromeBorderPaint);
        }
        synchronized (win) {
            if (win.bitmap != null && !win.bitmap.isRecycled()) {
                canvas.drawBitmap(win.bitmap, wx, wy, bitmapPaint);
            }
        }
        for (Integer childId : win.children) {
            X11Window child = windows.get(childId);
            if (child != null && child.mapped && child.windowClass != 2) {
                drawWindowSubtree(canvas, child, wx, wy, false);
            }
        }
    }

    /**
     * Dispatches mouse pointer movement or button press/release from [LorieView] into X11 clients.
     */
    public void injectPointerEvent(int x, int y, int button, boolean down, boolean isMove) {
        pointerX = Math.max(0, Math.min(screenWidth - 1, x));
        pointerY = Math.max(0, Math.min(screenHeight - 1, y));

        // Handle titlebar drag or close button click on top-level framed windows
        if (draggingWindowId != 0) {
            X11Window dw = windows.get(draggingWindowId);
            if (dw != null && !(!down && !isMove)) {
                dw.x = Math.max(0, Math.min(screenWidth - 40, pointerX - dragOffsetX));
                dw.y = Math.max(TITLE_BAR_HEIGHT, Math.min(screenHeight - 40, pointerY - dragOffsetY));
                notifyFrameDirty();
                return;
            } else {
                draggingWindowId = 0;
            }
        }

        if (!isMove && down && button == 1) {
            X11Window chromeHit = findTopLevelChromeHit(pointerX, pointerY);
            if (chromeHit != null) {
                raiseWindow(chromeHit);
                // Check close dot
                int closeCx = chromeHit.x + chromeHit.width - 14;
                int closeCy = Math.max(0, chromeHit.y - TITLE_BAR_HEIGHT) + TITLE_BAR_HEIGHT / 2;
                if (Math.hypot(pointerX - closeCx, pointerY - closeCy) <= 14) {
                    sendDeleteWindowOrClose(chromeHit);
                    return;
                }
                draggingWindowId = chromeHit.id;
                dragOffsetX = pointerX - chromeHit.x;
                dragOffsetY = pointerY - chromeHit.y;
                return;
            }
        }

        int maskBit = buttonMaskFor(button);
        if (!isMove) {
            if (down) pointerButtons |= maskBit;
            else pointerButtons &= ~maskBit;
        }

        HitResult hit = findWindowAt(pointerX, pointerY);
        if (hit == null) return;

        if (!isMove && down) {
            X11Window top = findTopLevelAncestor(hit.window);
            if (top != null && top.id != rootWindow.id) {
                raiseWindow(top);
            }
            focusedWindowId = hit.window.id;
        }

        int eventCode = isMove ? 6 : (down ? 4 : 5);
        int detail = isMove ? 0 : button;
        int state = modifierState | pointerButtons;
        sendPointerOrKeyEvent(hit.window, eventCode, detail, pointerX, pointerY, hit.localX, hit.localY, state);
    }

    public void injectKeyEvent(int xKeyCode, boolean down, int modMask) {
        if (xKeyCode <= 0 || xKeyCode > 255) return;
        if (modMask != 0) {
            if (down) modifierState |= modMask;
            else modifierState &= ~modMask;
        }
        X11Window target = windows.get(focusedWindowId);
        if (target == null || !target.mapped || target.id == rootWindow.id) {
            target = findTopMappedWindow();
        }
        if (target == null) return;
        int[] abs = getWindowAbsoluteOrigin(target);
        int localX = pointerX - abs[0];
        int localY = pointerY - abs[1];
        sendPointerOrKeyEvent(target, down ? 2 : 3, xKeyCode, pointerX, pointerY, localX, localY, modifierState | pointerButtons);
    }

    public void injectKeySymTap(int keysym, boolean shift) {
        int kc = X11KeySymMapper.xKeyCodeForKeySym(keysym);
        if (kc <= 0) return;
        int shiftKc = X11KeySymMapper.xKeyCodeForKeySym(X11KeySymMapper.XK_Shift_L);
        if (shift) injectKeyEvent(shiftKc, true, 1);
        injectKeyEvent(kc, true, 0);
        injectKeyEvent(kc, false, 0);
        if (shift) injectKeyEvent(shiftKc, false, 1);
    }

    private X11Window findTopLevelChromeHit(int px, int py) {
        for (int i = rootWindow.children.size() - 1; i >= 0; i--) {
            X11Window w = windows.get(rootWindow.children.get(i));
            if (w == null || !w.mapped || w.overrideRedirect || w.windowClass == 2) continue;
            if (w.width >= screenWidth - 8 && w.height >= screenHeight - 8) continue;
            int topY = Math.max(0, w.y - TITLE_BAR_HEIGHT);
            if (px >= w.x && px <= w.x + w.width && py >= topY && py <= w.y) {
                return w;
            }
        }
        return null;
    }

    private void raiseWindow(X11Window win) {
        X11Window parent = windows.get(win.parentId);
        if (parent != null) {
            parent.children.remove(Integer.valueOf(win.id));
            parent.children.add(win.id);
            notifyFrameDirty();
        }
    }

    private void sendDeleteWindowOrClose(X11Window win) {
        ClientConnection owner = clients.get(win.ownerClientId);
        if (owner != null) {
            int wmProtocols = internAtom("WM_PROTOCOLS", false);
            int wmDelete = internAtom("WM_DELETE_WINDOW", false);
            byte[] ev = new byte[32];
            ByteBuffer bb = ByteBuffer.wrap(ev).order(owner.byteOrder);
            bb.put((byte) 33); // ClientMessage
            bb.put((byte) 32); // format 32
            bb.putShort((short) owner.lastSeq);
            bb.putInt(win.id);
            bb.putInt(wmProtocols);
            bb.putInt(wmDelete);
            bb.putInt((int) (System.currentTimeMillis() & 0xFFFFFFFFL));
            owner.sendPacket(ev);
        }
    }

    private static int buttonMaskFor(int button) {
        switch (button) {
            case 1: return 0x100;
            case 2: return 0x200;
            case 3: return 0x400;
            case 4: return 0x800;
            case 5: return 0x1000;
            default: return 0;
        }
    }

    private static final class HitResult {
        final X11Window window;
        final int localX;
        final int localY;

        HitResult(X11Window window, int localX, int localY) {
            this.window = window;
            this.localX = localX;
            this.localY = localY;
        }
    }

    private HitResult findWindowAt(int px, int py) {
        return findWindowRecursive(rootWindow, px, py);
    }

    private HitResult findWindowRecursive(X11Window parent, int lx, int ly) {
        for (int i = parent.children.size() - 1; i >= 0; i--) {
            X11Window child = windows.get(parent.children.get(i));
            if (child == null || !child.mapped) continue;
            if (lx >= child.x && lx < child.x + child.width && ly >= child.y && ly < child.y + child.height) {
                return findWindowRecursive(child, lx - child.x, ly - child.y);
            }
        }
        return new HitResult(parent, lx, ly);
    }

    private X11Window findTopLevelAncestor(X11Window w) {
        X11Window cur = w;
        while (cur != null && cur.parentId != rootWindow.id && cur.parentId != 0) {
            cur = windows.get(cur.parentId);
        }
        return cur;
    }

    private X11Window findTopMappedWindow() {
        for (int i = rootWindow.children.size() - 1; i >= 0; i--) {
            X11Window w = windows.get(rootWindow.children.get(i));
            if (w != null && w.mapped && w.windowClass != 2) return w;
        }
        return null;
    }

    private int[] getWindowAbsoluteOrigin(X11Window w) {
        int ax = 0, ay = 0;
        X11Window cur = w;
        int guard = 0;
        while (cur != null && cur.id != rootWindow.id && guard++ < 64) {
            ax += cur.x;
            ay += cur.y;
            cur = windows.get(cur.parentId);
        }
        return new int[]{ax, ay};
    }

    private void sendPointerOrKeyEvent(X11Window target, int eventCode, int detail, int rootX, int rootY, int eventX, int eventY, int state) {
        ClientConnection owner = clients.get(target.ownerClientId);
        if (owner == null) return;
        byte[] ev = new byte[32];
        ByteBuffer bb = ByteBuffer.wrap(ev).order(owner.byteOrder);
        bb.put((byte) eventCode);
        bb.put((byte) detail);
        bb.putShort((short) owner.lastSeq);
        bb.putInt((int) (System.currentTimeMillis() & 0xFFFFFFFFL));
        bb.putInt(rootWindow.id);
        bb.putInt(target.id);
        bb.putInt(0); // child
        bb.putShort((short) rootX);
        bb.putShort((short) rootY);
        bb.putShort((short) eventX);
        bb.putShort((short) eventY);
        bb.putShort((short) state);
        bb.put((byte) 1); // sameScreen = true
        bb.put((byte) 0);
        owner.sendPacket(ev);
    }

    private void sendExposeEvent(X11Window win) {
        ClientConnection owner = clients.get(win.ownerClientId);
        if (owner == null) return;
        byte[] ev = new byte[32];
        ByteBuffer bb = ByteBuffer.wrap(ev).order(owner.byteOrder);
        bb.put((byte) 12); // Expose
        bb.put((byte) 0);
        bb.putShort((short) owner.lastSeq);
        bb.putInt(win.id);
        bb.putShort((short) 0);
        bb.putShort((short) 0);
        bb.putShort((short) win.width);
        bb.putShort((short) win.height);
        bb.putShort((short) 0); // count = 0
        owner.sendPacket(ev);
    }

    private void sendMapNotify(X11Window win) {
        ClientConnection owner = clients.get(win.ownerClientId);
        if (owner == null) return;
        byte[] ev = new byte[32];
        ByteBuffer bb = ByteBuffer.wrap(ev).order(owner.byteOrder);
        bb.put((byte) 19); // MapNotify
        bb.put((byte) 0);
        bb.putShort((short) owner.lastSeq);
        bb.putInt(win.id);
        bb.putInt(win.id);
        bb.put((byte) (win.overrideRedirect ? 1 : 0));
        owner.sendPacket(ev);
    }

    private void sendConfigureNotify(X11Window win) {
        ClientConnection owner = clients.get(win.ownerClientId);
        if (owner == null) return;
        byte[] ev = new byte[32];
        ByteBuffer bb = ByteBuffer.wrap(ev).order(owner.byteOrder);
        bb.put((byte) 22); // ConfigureNotify
        bb.put((byte) 0);
        bb.putShort((short) owner.lastSeq);
        bb.putInt(win.id);
        bb.putInt(win.id);
        bb.putInt(0); // aboveSibling
        bb.putShort((short) win.x);
        bb.putShort((short) win.y);
        bb.putShort((short) win.width);
        bb.putShort((short) win.height);
        bb.putShort((short) win.borderWidth);
        bb.put((byte) (win.overrideRedirect ? 1 : 0));
        owner.sendPacket(ev);
    }

    private Drawable findDrawable(int id) {
        X11Window w = windows.get(id);
        if (w != null) return w;
        return pixmaps.get(id);
    }

    private static int pad4(int len) {
        return (4 - (len & 3)) & 3;
    }

    /**
     * Handles a single X11 client TCP connection using the standard X11R6 wire protocol.
     */
    private final class ClientConnection implements Runnable {
        final int clientId;
        final Socket socket;
        ByteOrder byteOrder = ByteOrder.LITTLE_ENDIAN;
        int lastSeq = 0;
        private BufferedOutputStream out;
        private final Object writeLock = new Object();

        ClientConnection(int clientId, Socket socket) {
            this.clientId = clientId;
            this.socket = socket;
        }

        void sendPacket(byte[] data) {
            synchronized (writeLock) {
                try {
                    if (out != null) {
                        out.write(data);
                        out.flush();
                    }
                } catch (IOException ignored) {}
            }
        }

        void closeQuietly() {
            try {
                socket.close();
            } catch (IOException ignored) {}
        }

        @Override
        public void run() {
            try {
                DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream(), 32768));
                out = new BufferedOutputStream(socket.getOutputStream(), 32768);

                if (!handleSetup(in)) {
                    return;
                }

                while (running.get() && !socket.isClosed()) {
                    int opcode = in.read();
                    if (opcode < 0) break;
                    int dataByte = in.readUnsignedByte();
                    int lenLow = readU16(in);
                    int wordLen = lenLow;
                    int headerConsumed = 4;
                    if (wordLen == 0) {
                        // BIG-REQUESTS extension length word
                        wordLen = readI32(in);
                        headerConsumed = 8;
                    }
                    int totalBytes = wordLen * 4;
                    int payloadLen = Math.max(0, totalBytes - headerConsumed);
                    byte[] payload = new byte[payloadLen];
                    if (payloadLen > 0) {
                        in.readFully(payload);
                    }
                    lastSeq = (lastSeq + 1) & 0xFFFF;
                    handleRequest(opcode, dataByte, ByteBuffer.wrap(payload).order(byteOrder));
                }
            } catch (EOFException ignored) {
                // Normal client disconnect
            } catch (IOException e) {
                if (running.get()) {
                    Log.d(TAG, "Client " + clientId + " disconnected: " + e.getMessage());
                }
            } finally {
                cleanupClient();
            }
        }

        private void cleanupClient() {
            clients.remove(clientId);
            closeQuietly();
            List<Integer> toRemove = new ArrayList<>();
            for (X11Window w : windows.values()) {
                if (w.ownerClientId == clientId && w.id != rootWindow.id) {
                    toRemove.add(w.id);
                }
            }
            for (int wid : toRemove) {
                destroyWindowInternal(wid);
            }
            notifyFrameDirty();
            notifyStateChanged(false);
        }

        private int readU16(DataInputStream in) throws IOException {
            int b0 = in.readUnsignedByte();
            int b1 = in.readUnsignedByte();
            return byteOrder == ByteOrder.LITTLE_ENDIAN ? (b0 | (b1 << 8)) : ((b0 << 8) | b1);
        }

        private int readI32(DataInputStream in) throws IOException {
            int b0 = in.readUnsignedByte();
            int b1 = in.readUnsignedByte();
            int b2 = in.readUnsignedByte();
            int b3 = in.readUnsignedByte();
            return byteOrder == ByteOrder.LITTLE_ENDIAN
                    ? (b0 | (b1 << 8) | (b2 << 16) | (b3 << 24))
                    : ((b0 << 24) | (b1 << 16) | (b2 << 8) | b3);
        }

        private boolean handleSetup(DataInputStream in) throws IOException {
            int orderByte = in.read();
            if (orderByte < 0) return false;
            byteOrder = (orderByte == 'B') ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN;
            in.readUnsignedByte(); // unused
            readU16(in); // major
            readU16(in); // minor
            int authNameLen = readU16(in);
            int authDataLen = readU16(in);
            readU16(in); // unused
            int skip = authNameLen + pad4(authNameLen) + authDataLen + pad4(authDataLen);
            if (skip > 0) in.skipBytes(skip);

            byte[] vendor = "RonIDE Termux:X11".getBytes(StandardCharsets.US_ASCII);
            int vendorPad = pad4(vendor.length);

            // Body: 32 fixed + vendor + pad + 2 pixmap formats (16) + 1 screen (40) + 1 depth (8) + 1 visual (24)
            int bodyBytes = 32 + vendor.length + vendorPad + 16 + 40 + 8 + 24;
            byte[] reply = new byte[8 + bodyBytes];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1); // Success
            bb.put((byte) 0);
            bb.putShort((short) 11); // Protocol major 11
            bb.putShort((short) 0);  // Protocol minor 0
            bb.putShort((short) (bodyBytes / 4));

            // Additional data
            bb.putInt(11000000); // release number
            bb.putInt(clientId << 21); // resource-id-base
            bb.putInt(0x001FFFFF);     // resource-id-mask
            bb.putInt(256);            // motion-buffer-size
            bb.putShort((short) vendor.length);
            bb.putShort((short) 65535); // max-request-length
            bb.put((byte) 1);           // number of roots
            bb.put((byte) 2);           // number of pixmap formats
            bb.put((byte) (byteOrder == ByteOrder.LITTLE_ENDIAN ? 0 : 1)); // image-byte-order
            bb.put((byte) (byteOrder == ByteOrder.LITTLE_ENDIAN ? 0 : 1)); // bitmap-format-bit-order
            bb.put((byte) 32);          // bitmap-format-scanline-unit
            bb.put((byte) 32);          // bitmap-format-scanline-pad
            bb.put((byte) X11KeySymMapper.MIN_KEYCODE);
            bb.put((byte) X11KeySymMapper.MAX_KEYCODE);
            bb.putInt(0); // unused
            bb.put(vendor);
            for (int i = 0; i < vendorPad; i++) bb.put((byte) 0);

            // Format 1: depth 1, bpp 1, scanline-pad 32
            bb.put((byte) 1); bb.put((byte) 1); bb.put((byte) 32);
            bb.put(new byte[5]);
            // Format 2: depth 24, bpp 32, scanline-pad 32
            bb.put((byte) 24); bb.put((byte) 32); bb.put((byte) 32);
            bb.put(new byte[5]);

            // Screen
            bb.putInt(rootWindow.id);
            bb.putInt(X11ProtocolTypes.COLORMAP_ID);
            bb.putInt(0x00FFFFFF); // whitePixel
            bb.putInt(0x00000000); // blackPixel
            bb.putInt(0);          // currentInputMasks
            bb.putShort((short) screenWidth);
            bb.putShort((short) screenHeight);
            bb.putShort((short) Math.max(100, (screenWidth * 254) / 960));  // width mm
            bb.putShort((short) Math.max(100, (screenHeight * 254) / 960)); // height mm
            bb.putShort((short) 1); // minInstalledMaps
            bb.putShort((short) 1); // maxInstalledMaps
            bb.putInt(X11ProtocolTypes.VISUAL_ID);
            bb.put((byte) 1); // backingStores = WhenMapped
            bb.put((byte) 0); // saveUnders
            bb.put((byte) 24); // rootDepth
            bb.put((byte) 1);  // allowedDepths count

            // Depth 24
            bb.put((byte) 24);
            bb.put((byte) 0);
            bb.putShort((short) 1); // visuals count
            bb.putInt(0);

            // VisualType (TrueColor)
            bb.putInt(X11ProtocolTypes.VISUAL_ID);
            bb.put((byte) 4); // TrueColor
            bb.put((byte) 8); // bitsPerRgbValue
            bb.putShort((short) 256); // colormapEntries
            bb.putInt(0x00FF0000); // redMask
            bb.putInt(0x0000FF00); // greenMask
            bb.putInt(0x000000FF); // blueMask
            bb.putInt(0);

            sendPacket(reply);
            return true;
        }

        private void handleRequest(int opcode, int dataByte, ByteBuffer p) {
            switch (opcode) {
                case 1: handleCreateWindow(dataByte, p); break;
                case 2: handleChangeWindowAttributes(p); break;
                case 3: handleGetWindowAttributes(p); break;
                case 4: {
                    int wid = p.getInt();
                    destroyWindowInternal(wid);
                    notifyFrameDirty();
                    notifyStateChanged(false);
                    break;
                }
                case 7: handleReparentWindow(p); break;
                case 8: handleMapWindow(p.getInt()); break;
                case 9: handleMapSubwindows(p.getInt()); break;
                case 10: handleUnmapWindow(p.getInt()); break;
                case 12: handleConfigureWindow(p); break;
                case 14: handleGetGeometry(p.getInt()); break;
                case 15: handleQueryTree(p.getInt()); break;
                case 16: handleInternAtom(dataByte != 0, p); break;
                case 17: handleGetAtomName(p.getInt()); break;
                case 18: handleChangeProperty(dataByte, p); break;
                case 19: handleDeleteProperty(p); break;
                case 20: handleGetProperty(dataByte != 0, p); break;
                case 21: handleListProperties(p.getInt()); break;
                case 22: {
                    int owner = p.getInt();
                    int atom = p.getInt();
                    selectionOwners.put(atom, owner);
                    break;
                }
                case 23: handleGetSelectionOwner(p.getInt()); break;
                case 26: handleGrabReply(0); break; // GrabPointer
                case 31: handleGrabReply(0); break; // GrabKeyboard
                case 38: handleQueryPointer(p.getInt()); break;
                case 40: handleTranslateCoordinates(p); break;
                case 42: {
                    int focus = p.getInt();
                    if (focus == 0 || focus == 1) focusedWindowId = rootWindow.id;
                    else if (windows.containsKey(focus)) focusedWindowId = focus;
                    break;
                }
                case 43: handleGetInputFocus(); break;
                case 44: handleQueryKeymap(); break;
                case 45: handleOpenFont(p); break;
                case 46: fonts.remove(p.getInt()); break;
                case 47: handleQueryFont(p.getInt()); break;
                case 48: handleQueryTextExtents(dataByte != 0, p); break;
                case 49: handleListFonts(p); break;
                case 52: handleGetFontPath(); break;
                case 53: handleCreatePixmap(dataByte, p); break;
                case 54: {
                    X11Pixmap pm = pixmaps.remove(p.getInt());
                    if (pm != null) pm.dispose();
                    break;
                }
                case 55: handleCreateGC(p); break;
                case 56: handleChangeGC(p); break;
                case 59: handleSetClipRectangles(p); break;
                case 60: gcs.remove(p.getInt()); break;
                case 61: handleClearArea(dataByte != 0, p); break;
                case 62: handleCopyArea(p); break;
                case 63: handleCopyArea(p); break; // CopyPlane fallback
                case 64: handlePolyPoint(dataByte, p); break;
                case 65: handlePolyLine(dataByte, p); break;
                case 66: handlePolySegment(p); break;
                case 67: handlePolyRectangle(p, false); break;
                case 68: handlePolyArc(p, false); break;
                case 69: handleFillPoly(p); break;
                case 70: handlePolyRectangle(p, true); break;
                case 71: handlePolyArc(p, true); break;
                case 72: handlePutImage(dataByte, p); break;
                case 73: handleGetImage(p); break;
                case 74: handlePolyText8(p); break;
                case 76: handleImageText8(dataByte, p); break;
                case 77: handleImageText16(dataByte, p); break;
                case 84: handleAllocColor(p); break;
                case 85: handleAllocNamedColor(p); break;
                case 91: handleQueryColors(p); break;
                case 92: handleLookupColor(p); break;
                case 97: handleQueryBestSize(p); break;
                case 98: handleQueryExtension(p); break;
                case 99: handleListExtensions(); break;
                case 101: handleGetKeyboardMapping(p); break;
                case 103: handleGetKeyboardControl(); break;
                case 106: handleGetPointerControl(); break;
                case 108: handleGetScreenSaver(); break;
                case 117: handleGetPointerMapping(); break;
                case 119: handleGetModifierMapping(); break;
                case 133: handleBigRequestsEnable(); break;
                default:
                    // Ignore non-reply requests cleanly (e.g. NoOperation 127, Bell 104, FreeColors 88, FreeCursor 95)
                    break;
            }
        }

        private void handleCreateWindow(int depth, ByteBuffer p) {
            int wid = p.getInt();
            int parentId = p.getInt();
            int x = p.getShort();
            int y = p.getShort();
            int w = p.getShort() & 0xFFFF;
            int h = p.getShort() & 0xFFFF;
            int bw = p.getShort() & 0xFFFF;
            int winClass = p.getShort() & 0xFFFF;
            p.getInt(); // visual
            int mask = p.getInt();

            // Cascade top-level windows placed at (0,0) slightly so titlebars stay visible
            if (parentId == rootWindow.id && x == 0 && y == 0 && w < screenWidth - 8 && h < screenHeight - 8) {
                int idx = rootWindow.children.size() % 6;
                x = 24 + idx * 28;
                y = TITLE_BAR_HEIGHT + 16 + idx * 28;
            }

            X11Window win = new X11Window(wid, parentId, x, y, w, h, bw, depth == 0 ? 24 : depth, winClass == 0 ? 1 : winClass);
            win.ownerClientId = clientId;
            applyWindowValueMask(win, mask, p);
            windows.put(wid, win);
            X11Window parent = windows.get(parentId);
            if (parent != null) {
                parent.children.add(wid);
            }
        }

        private void applyWindowValueMask(X11Window win, int mask, ByteBuffer p) {
            for (int bit = 0; bit < 15; bit++) {
                if ((mask & (1 << bit)) == 0 || p.remaining() < 4) continue;
                int val = p.getInt();
                switch (bit) {
                    case 1: // BackgroundPixel
                        win.backgroundPixel = 0xFF000000 | (val & 0x00FFFFFF);
                        win.hasBackgroundPixel = true;
                        if (win.windowClass != 2) {
                            win.ensureBitmap(win.backgroundPixel);
                            if (win.canvas != null) win.canvas.drawColor(win.backgroundPixel);
                        }
                        break;
                    case 9: // OverrideRedirect
                        win.overrideRedirect = (val != 0);
                        break;
                    case 11: // EventMask
                        win.eventMask = val;
                        break;
                    default:
                        break;
                }
            }
        }

        private void handleChangeWindowAttributes(ByteBuffer p) {
            int wid = p.getInt();
            int mask = p.getInt();
            X11Window win = windows.get(wid);
            if (win != null) {
                applyWindowValueMask(win, mask, p);
                notifyFrameDirty();
            }
        }

        private void handleGetWindowAttributes(ByteBuffer p) {
            int wid = p.getInt();
            X11Window win = windows.get(wid);
            byte[] reply = new byte[44];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 1); // backingStore
            bb.putShort((short) lastSeq);
            bb.putInt(3); // additional 3 words (12 bytes)
            bb.putInt(X11ProtocolTypes.VISUAL_ID);
            bb.putShort((short) (win != null ? win.windowClass : 1));
            bb.put((byte) 0); // bitGravity
            bb.put((byte) 0); // winGravity
            bb.putInt(0); // backingPlanes
            bb.putInt(0); // backingPixel
            bb.put((byte) 0); // saveUnder
            bb.put((byte) 1); // mapIsInstalled
            bb.put((byte) (win != null && win.mapped ? 2 : 0)); // IsViewable=2, IsUnmapped=0
            bb.put((byte) (win != null && win.overrideRedirect ? 1 : 0));
            bb.putInt(X11ProtocolTypes.COLORMAP_ID);
            bb.putInt(win != null ? win.eventMask : 0);
            bb.putInt(win != null ? win.eventMask : 0);
            bb.putShort((short) 0);
            sendPacket(reply);
        }

        private void handleReparentWindow(ByteBuffer p) {
            int wid = p.getInt();
            int newParentId = p.getInt();
            int x = p.getShort();
            int y = p.getShort();
            X11Window win = windows.get(wid);
            X11Window newParent = windows.get(newParentId);
            if (win != null && newParent != null) {
                X11Window oldParent = windows.get(win.parentId);
                if (oldParent != null) oldParent.children.remove(Integer.valueOf(wid));
                win.parentId = newParentId;
                win.x = x;
                win.y = y;
                newParent.children.add(wid);
                notifyFrameDirty();
            }
        }

        private void handleMapWindow(int wid) {
            X11Window win = windows.get(wid);
            if (win == null) return;
            boolean wasMapped = win.mapped;
            win.mapped = true;
            if (win.parentId == rootWindow.id && win.windowClass != 2) {
                focusedWindowId = wid;
            }
            sendMapNotify(win);
            sendExposeEvent(win);
            notifyFrameDirty();
            notifyStateChanged(!wasMapped && win.parentId == rootWindow.id && win.windowClass != 2);
        }

        private void handleMapSubwindows(int wid) {
            X11Window parent = windows.get(wid);
            if (parent == null) return;
            for (Integer cid : parent.children) {
                handleMapWindow(cid);
            }
        }

        private void handleUnmapWindow(int wid) {
            X11Window win = windows.get(wid);
            if (win == null) return;
            win.mapped = false;
            notifyFrameDirty();
            notifyStateChanged(false);
        }

        private void handleConfigureWindow(ByteBuffer p) {
            int wid = p.getInt();
            int mask = p.getShort() & 0xFFFF;
            p.getShort(); // pad
            X11Window win = windows.get(wid);
            if (win == null) return;
            int nx = win.x, ny = win.y, nw = win.width, nh = win.height;
            if ((mask & 1) != 0 && p.remaining() >= 4) nx = (short) p.getInt();
            if ((mask & 2) != 0 && p.remaining() >= 4) ny = (short) p.getInt();
            if ((mask & 4) != 0 && p.remaining() >= 4) nw = p.getInt() & 0xFFFF;
            if ((mask & 8) != 0 && p.remaining() >= 4) nh = p.getInt() & 0xFFFF;
            if ((mask & 16) != 0 && p.remaining() >= 4) win.borderWidth = p.getInt() & 0xFFFF;
            win.x = nx;
            win.y = ny;
            if (nw != win.width || nh != win.height) {
                win.resize(nw, nh, win.backgroundPixel);
            }
            sendConfigureNotify(win);
            sendExposeEvent(win);
            notifyFrameDirty();
        }

        private void handleGetGeometry(int did) {
            Drawable d = findDrawable(did);
            X11Window w = windows.get(did);
            byte[] reply = new byte[32];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) (d != null ? d.depth : 24));
            bb.putShort((short) lastSeq);
            bb.putInt(0);
            bb.putInt(rootWindow.id);
            bb.putShort((short) (w != null ? w.x : 0));
            bb.putShort((short) (w != null ? w.y : 0));
            bb.putShort((short) (d != null ? d.width : screenWidth));
            bb.putShort((short) (d != null ? d.height : screenHeight));
            bb.putShort((short) (w != null ? w.borderWidth : 0));
            sendPacket(reply);
        }

        private void handleQueryTree(int wid) {
            X11Window win = windows.get(wid);
            List<Integer> kids = win != null ? new ArrayList<>(win.children) : new ArrayList<>();
            byte[] reply = new byte[32 + kids.size() * 4];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 0);
            bb.putShort((short) lastSeq);
            bb.putInt(kids.size());
            bb.putInt(rootWindow.id);
            bb.putInt(win != null ? win.parentId : 0);
            bb.putShort((short) kids.size());
            bb.position(32);
            for (int k : kids) bb.putInt(k);
            sendPacket(reply);
        }

        private void handleInternAtom(boolean onlyIfExists, ByteBuffer p) {
            int nameLen = p.getShort() & 0xFFFF;
            p.getShort();
            byte[] nb = new byte[Math.min(nameLen, p.remaining())];
            p.get(nb);
            String name = new String(nb, StandardCharsets.UTF_8);
            int atom = internAtom(name, onlyIfExists);
            byte[] reply = new byte[32];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 0);
            bb.putShort((short) lastSeq);
            bb.putInt(0);
            bb.putInt(atom);
            sendPacket(reply);
        }

        private void handleGetAtomName(int atom) {
            String name = atomById.get(atom);
            if (name == null) name = "";
            byte[] nb = name.getBytes(StandardCharsets.UTF_8);
            int pad = pad4(nb.length);
            byte[] reply = new byte[32 + nb.length + pad];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 0);
            bb.putShort((short) lastSeq);
            bb.putInt((nb.length + pad) / 4);
            bb.putShort((short) nb.length);
            bb.position(32);
            bb.put(nb);
            sendPacket(reply);
        }

        private void handleChangeProperty(int mode, ByteBuffer p) {
            int wid = p.getInt();
            int propAtom = p.getInt();
            int typeAtom = p.getInt();
            int format = p.get() & 0xFF;
            p.get(); p.get(); p.get();
            int count = p.getInt();
            int byteLen = count * Math.max(1, format / 8);
            byte[] data = new byte[Math.min(byteLen, p.remaining())];
            p.get(data);
            X11Window win = windows.get(wid);
            if (win == null) return;
            win.properties.put(propAtom, new X11Property(propAtom, typeAtom, format, data));
            String atomName = atomById.get(propAtom);
            if ("WM_NAME".equals(atomName) || "_NET_WM_NAME".equals(atomName)) {
                win.title = new String(data, StandardCharsets.UTF_8).replace("\u0000", "").trim();
                notifyFrameDirty();
                notifyStateChanged(false);
            }
        }

        private void handleDeleteProperty(ByteBuffer p) {
            int wid = p.getInt();
            int propAtom = p.getInt();
            X11Window win = windows.get(wid);
            if (win != null) win.properties.remove(propAtom);
        }

        private void handleGetProperty(boolean delete, ByteBuffer p) {
            int wid = p.getInt();
            int propAtom = p.getInt();
            p.getInt(); // type
            int longOffset = p.getInt();
            int longLength = p.getInt();
            X11Window win = windows.get(wid);
            X11Property prop = win != null ? win.properties.get(propAtom) : null;
            if (prop == null) {
                byte[] reply = new byte[32];
                ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
                bb.put((byte) 1);
                bb.put((byte) 0);
                bb.putShort((short) lastSeq);
                bb.putInt(0);
                sendPacket(reply);
                return;
            }
            int start = Math.min(prop.data.length, longOffset * 4);
            int maxBytes = (int) Math.min((long) prop.data.length - start, (long) longLength * 4L);
            byte[] slice = new byte[Math.max(0, maxBytes)];
            if (slice.length > 0) System.arraycopy(prop.data, start, slice, 0, slice.length);
            int pad = pad4(slice.length);
            byte[] reply = new byte[32 + slice.length + pad];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) prop.format);
            bb.putShort((short) lastSeq);
            bb.putInt((slice.length + pad) / 4);
            bb.putInt(prop.type);
            bb.putInt(Math.max(0, prop.data.length - start - slice.length));
            bb.putInt(slice.length / Math.max(1, prop.format / 8));
            bb.position(32);
            bb.put(slice);
            if (delete) win.properties.remove(propAtom);
            sendPacket(reply);
        }

        private void handleListProperties(int wid) {
            X11Window win = windows.get(wid);
            List<Integer> atoms = win != null ? new ArrayList<>(win.properties.keySet()) : new ArrayList<>();
            byte[] reply = new byte[32 + atoms.size() * 4];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 0);
            bb.putShort((short) lastSeq);
            bb.putInt(atoms.size());
            bb.putShort((short) atoms.size());
            bb.position(32);
            for (int a : atoms) bb.putInt(a);
            sendPacket(reply);
        }

        private void handleGetSelectionOwner(int atom) {
            Integer owner = selectionOwners.get(atom);
            byte[] reply = new byte[32];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 0);
            bb.putShort((short) lastSeq);
            bb.putInt(0);
            bb.putInt(owner != null ? owner : 0);
            sendPacket(reply);
        }

        private void handleGrabReply(int status) {
            byte[] reply = new byte[32];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) status);
            bb.putShort((short) lastSeq);
            bb.putInt(0);
            sendPacket(reply);
        }

        private void handleQueryPointer(int wid) {
            X11Window win = windows.get(wid);
            int[] abs = win != null ? getWindowAbsoluteOrigin(win) : new int[]{0, 0};
            byte[] reply = new byte[32];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 1); // sameScreen
            bb.putShort((short) lastSeq);
            bb.putInt(0);
            bb.putInt(rootWindow.id);
            bb.putInt(0);
            bb.putShort((short) pointerX);
            bb.putShort((short) pointerY);
            bb.putShort((short) (pointerX - abs[0]));
            bb.putShort((short) (pointerY - abs[1]));
            bb.putShort((short) (modifierState | pointerButtons));
            sendPacket(reply);
        }

        private void handleTranslateCoordinates(ByteBuffer p) {
            int srcId = p.getInt();
            int dstId = p.getInt();
            int sx = p.getShort();
            int sy = p.getShort();
            X11Window src = windows.get(srcId);
            X11Window dst = windows.get(dstId);
            int[] sa = src != null ? getWindowAbsoluteOrigin(src) : new int[]{0, 0};
            int[] da = dst != null ? getWindowAbsoluteOrigin(dst) : new int[]{0, 0};
            byte[] reply = new byte[32];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 1);
            bb.putShort((short) lastSeq);
            bb.putInt(0);
            bb.putInt(0);
            bb.putShort((short) (sa[0] + sx - da[0]));
            bb.putShort((short) (sa[1] + sy - da[1]));
            sendPacket(reply);
        }

        private void handleGetInputFocus() {
            byte[] reply = new byte[32];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 1); // RevertToPointerRoot
            bb.putShort((short) lastSeq);
            bb.putInt(0);
            bb.putInt(focusedWindowId);
            sendPacket(reply);
        }

        private void handleQueryKeymap() {
            byte[] reply = new byte[40];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 0);
            bb.putShort((short) lastSeq);
            bb.putInt(2);
            sendPacket(reply);
        }

        private void handleOpenFont(ByteBuffer p) {
            int fid = p.getInt();
            int nameLen = p.getShort() & 0xFFFF;
            p.getShort();
            byte[] nb = new byte[Math.min(nameLen, p.remaining())];
            p.get(nb);
            fonts.put(fid, new X11Font(fid, new String(nb, StandardCharsets.UTF_8)));
        }

        private void handleQueryFont(int fid) {
            X11Font f = fonts.get(fid);
            if (f == null) f = defaultFont;
            // Reply: 60 bytes header + 0 properties + 0 charInfos (uniform metric bounds)
            byte[] reply = new byte[60];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 0);
            bb.putShort((short) lastSeq);
            bb.putInt(7); // (60 - 32) / 4 = 7
            // minBounds (12 bytes)
            bb.putShort((short) 0);
            bb.putShort((short) f.charWidth);
            bb.putShort((short) f.charWidth);
            bb.putShort((short) f.ascent);
            bb.putShort((short) f.descent);
            bb.putShort((short) 0);
            bb.putInt(0);
            // maxBounds (12 bytes)
            bb.putShort((short) 0);
            bb.putShort((short) f.charWidth);
            bb.putShort((short) f.charWidth);
            bb.putShort((short) f.ascent);
            bb.putShort((short) f.descent);
            bb.putShort((short) 0);
            bb.putInt(0);
            bb.putShort((short) 32);  // minCharOrByte2
            bb.putShort((short) 126); // maxCharOrByte2
            bb.putShort((short) 32);  // defaultChar
            bb.putShort((short) 0);   // properties count
            bb.put((byte) 0);         // drawDirection L->R
            bb.put((byte) 0);         // minByte1
            bb.put((byte) 0);         // maxByte1
            bb.put((byte) 1);         // allCharsExist
            bb.putShort((short) f.ascent);
            bb.putShort((short) f.descent);
            bb.putInt(0);             // charInfos count
            sendPacket(reply);
        }

        private void handleQueryTextExtents(boolean oddLen, ByteBuffer p) {
            int fid = p.getInt();
            X11Font f = fonts.get(fid);
            if (f == null) f = defaultFont;
            int charCount = Math.max(0, (p.remaining() / 2) - (oddLen ? 1 : 0));
            int overallWidth = charCount * f.charWidth;
            byte[] reply = new byte[32];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 0);
            bb.putShort((short) lastSeq);
            bb.putInt(0);
            bb.putShort((short) f.ascent);
            bb.putShort((short) f.descent);
            bb.putShort((short) f.ascent);
            bb.putShort((short) f.descent);
            bb.putInt(overallWidth);
            bb.putInt(0);
            bb.putInt(overallWidth);
            sendPacket(reply);
        }

        private void handleListFonts(ByteBuffer p) {
            int maxNames = p.getShort() & 0xFFFF;
            List<String> names = X11ProtocolTypes.defaultFontNames();
            if (names.size() > maxNames) names = names.subList(0, maxNames);
            int totalBytes = 0;
            for (String n : names) totalBytes += 1 + n.length();
            int pad = pad4(totalBytes);
            byte[] reply = new byte[32 + totalBytes + pad];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 0);
            bb.putShort((short) lastSeq);
            bb.putInt((totalBytes + pad) / 4);
            bb.putShort((short) names.size());
            bb.position(32);
            for (String n : names) {
                byte[] nb = n.getBytes(StandardCharsets.US_ASCII);
                bb.put((byte) nb.length);
                bb.put(nb);
            }
            sendPacket(reply);
        }

        private void handleGetFontPath() {
            byte[] reply = new byte[32];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 0);
            bb.putShort((short) lastSeq);
            bb.putInt(0);
            bb.putShort((short) 0);
            sendPacket(reply);
        }

        private void handleCreatePixmap(int depth, ByteBuffer p) {
            int pid = p.getInt();
            p.getInt(); // drawable
            int w = p.getShort() & 0xFFFF;
            int h = p.getShort() & 0xFFFF;
            pixmaps.put(pid, new X11Pixmap(pid, w, h, depth));
        }

        private void handleCreateGC(ByteBuffer p) {
            int gcId = p.getInt();
            p.getInt(); // drawable
            int mask = p.getInt();
            X11GC gc = new X11GC(gcId);
            applyGCMask(gc, mask, p);
            gcs.put(gcId, gc);
        }

        private void handleChangeGC(ByteBuffer p) {
            int gcId = p.getInt();
            int mask = p.getInt();
            X11GC gc = gcs.get(gcId);
            if (gc != null) applyGCMask(gc, mask, p);
        }

        private void applyGCMask(X11GC gc, int mask, ByteBuffer p) {
            for (int bit = 0; bit < 23; bit++) {
                if ((mask & (1 << bit)) == 0 || p.remaining() < 4) continue;
                int val = p.getInt();
                switch (bit) {
                    case 0: gc.function = val; break;
                    case 2: gc.foreground = 0xFF000000 | (val & 0x00FFFFFF); break;
                    case 3: gc.background = 0xFF000000 | (val & 0x00FFFFFF); break;
                    case 4: gc.lineWidth = val & 0xFFFF; break;
                    case 5: gc.lineStyle = val; break;
                    case 6: gc.capStyle = val; break;
                    case 7: gc.joinStyle = val; break;
                    case 8: gc.fillStyle = val; break;
                    case 10: gc.tilePixmap = val; break;
                    case 11: gc.stipplePixmap = val; break;
                    case 14: gc.fontId = val; break;
                    case 17: gc.clipXOrigin = (short) val; break;
                    case 18: gc.clipYOrigin = (short) val; break;
                    default: break;
                }
            }
        }

        private void handleSetClipRectangles(ByteBuffer p) {
            int gcId = p.getInt();
            int cx = p.getShort();
            int cy = p.getShort();
            X11GC gc = gcs.get(gcId);
            if (gc == null) return;
            gc.clipXOrigin = cx;
            gc.clipYOrigin = cy;
            List<int[]> rects = new ArrayList<>();
            while (p.remaining() >= 8) {
                int rx = p.getShort();
                int ry = p.getShort();
                int rw = p.getShort() & 0xFFFF;
                int rh = p.getShort() & 0xFFFF;
                rects.add(new int[]{rx, ry, rw, rh});
            }
            gc.clipRects = rects.isEmpty() ? null : rects;
        }

        private void handleClearArea(boolean exposures, ByteBuffer p) {
            int wid = p.getInt();
            int x = p.getShort();
            int y = p.getShort();
            int w = p.getShort() & 0xFFFF;
            int h = p.getShort() & 0xFFFF;
            X11Window win = windows.get(wid);
            if (win == null || win.windowClass == 2) return;
            synchronized (win) {
                win.ensureBitmap(win.backgroundPixel);
                int cw = w == 0 ? win.width - x : w;
                int ch = h == 0 ? win.height - y : h;
                Paint paint = new Paint();
                paint.setColor(win.backgroundPixel);
                win.canvas.drawRect(x, y, x + cw, y + ch, paint);
            }
            if (exposures) sendExposeEvent(win);
            notifyFrameDirty();
        }

        private void handleCopyArea(ByteBuffer p) {
            int srcId = p.getInt();
            int dstId = p.getInt();
            p.getInt(); // gc
            int sx = p.getShort();
            int sy = p.getShort();
            int dx = p.getShort();
            int dy = p.getShort();
            int w = p.getShort() & 0xFFFF;
            int h = p.getShort() & 0xFFFF;
            Drawable src = findDrawable(srcId);
            Drawable dst = findDrawable(dstId);
            if (src == null || dst == null || w == 0 || h == 0) return;
            synchronized (src) {
                if (src.bitmap == null || src.bitmap.isRecycled()) return;
                synchronized (dst) {
                    dst.ensureBitmap(0xFF000000);
                    Rect sr = new Rect(sx, sy, sx + w, sy + h);
                    Rect dr = new Rect(dx, dy, dx + w, dy + h);
                    dst.canvas.drawBitmap(src.bitmap, sr, dr, null);
                }
            }
            notifyFrameDirty();
        }

        private void handlePolyPoint(int coordMode, ByteBuffer p) {
            int did = p.getInt();
            int gcId = p.getInt();
            Drawable d = findDrawable(did);
            X11GC gc = gcs.get(gcId);
            if (d == null || gc == null) return;
            Paint paint = gc.buildFillPaint();
            synchronized (d) {
                d.ensureBitmap(0xFF000000);
                int cx = 0, cy = 0;
                while (p.remaining() >= 4) {
                    int x = p.getShort();
                    int y = p.getShort();
                    if (coordMode == 1) { cx += x; cy += y; } else { cx = x; cy = y; }
                    d.canvas.drawPoint(cx, cy, paint);
                }
            }
            notifyFrameDirty();
        }

        private void handlePolyLine(int coordMode, ByteBuffer p) {
            int did = p.getInt();
            int gcId = p.getInt();
            Drawable d = findDrawable(did);
            X11GC gc = gcs.get(gcId);
            if (d == null || gc == null || p.remaining() < 8) return;
            Paint paint = gc.buildStrokePaint();
            synchronized (d) {
                d.ensureBitmap(0xFF000000);
                int x0 = p.getShort();
                int y0 = p.getShort();
                while (p.remaining() >= 4) {
                    int nx = p.getShort();
                    int ny = p.getShort();
                    int x1 = coordMode == 1 ? x0 + nx : nx;
                    int y1 = coordMode == 1 ? y0 + ny : ny;
                    d.canvas.drawLine(x0, y0, x1, y1, paint);
                    x0 = x1;
                    y0 = y1;
                }
            }
            notifyFrameDirty();
        }

        private void handlePolySegment(ByteBuffer p) {
            int did = p.getInt();
            int gcId = p.getInt();
            Drawable d = findDrawable(did);
            X11GC gc = gcs.get(gcId);
            if (d == null || gc == null) return;
            Paint paint = gc.buildStrokePaint();
            synchronized (d) {
                d.ensureBitmap(0xFF000000);
                while (p.remaining() >= 8) {
                    int x1 = p.getShort();
                    int y1 = p.getShort();
                    int x2 = p.getShort();
                    int y2 = p.getShort();
                    d.canvas.drawLine(x1, y1, x2, y2, paint);
                }
            }
            notifyFrameDirty();
        }

        private void handlePolyRectangle(ByteBuffer p, boolean fill) {
            int did = p.getInt();
            int gcId = p.getInt();
            Drawable d = findDrawable(did);
            X11GC gc = gcs.get(gcId);
            if (d == null || gc == null) return;
            Paint paint = fill ? gc.buildFillPaint() : gc.buildStrokePaint();
            synchronized (d) {
                d.ensureBitmap(0xFF000000);
                while (p.remaining() >= 8) {
                    int rx = p.getShort();
                    int ry = p.getShort();
                    int rw = p.getShort() & 0xFFFF;
                    int rh = p.getShort() & 0xFFFF;
                    d.canvas.drawRect(rx, ry, rx + rw, ry + rh, paint);
                }
            }
            notifyFrameDirty();
        }

        private void handlePolyArc(ByteBuffer p, boolean fill) {
            int did = p.getInt();
            int gcId = p.getInt();
            Drawable d = findDrawable(did);
            X11GC gc = gcs.get(gcId);
            if (d == null || gc == null) return;
            Paint paint = fill ? gc.buildFillPaint() : gc.buildStrokePaint();
            synchronized (d) {
                d.ensureBitmap(0xFF000000);
                while (p.remaining() >= 12) {
                    int ax = p.getShort();
                    int ay = p.getShort();
                    int aw = p.getShort() & 0xFFFF;
                    int ah = p.getShort() & 0xFFFF;
                    float a1 = -(p.getShort() / 64f);
                    float a2 = -(p.getShort() / 64f);
                    RectF oval = new RectF(ax, ay, ax + aw, ay + ah);
                    d.canvas.drawArc(oval, a1, a2, fill, paint);
                }
            }
            notifyFrameDirty();
        }

        private void handleFillPoly(ByteBuffer p) {
            int did = p.getInt();
            int gcId = p.getInt();
            p.get(); // shape
            int coordMode = p.get() & 0xFF;
            p.getShort();
            Drawable d = findDrawable(did);
            X11GC gc = gcs.get(gcId);
            if (d == null || gc == null || p.remaining() < 12) return;
            Path path = new Path();
            int cx = p.getShort();
            int cy = p.getShort();
            path.moveTo(cx, cy);
            while (p.remaining() >= 4) {
                int x = p.getShort();
                int y = p.getShort();
                if (coordMode == 1) { cx += x; cy += y; } else { cx = x; cy = y; }
                path.lineTo(cx, cy);
            }
            path.close();
            synchronized (d) {
                d.ensureBitmap(0xFF000000);
                d.canvas.drawPath(path, gc.buildFillPaint());
            }
            notifyFrameDirty();
        }

        private void handlePutImage(int format, ByteBuffer p) {
            int did = p.getInt();
            int gcId = p.getInt();
            int w = p.getShort() & 0xFFFF;
            int h = p.getShort() & 0xFFFF;
            int dx = p.getShort();
            int dy = p.getShort();
            p.get(); // leftPad
            int depth = p.get() & 0xFF;
            p.getShort(); // unused
            Drawable d = findDrawable(did);
            if (d == null || w == 0 || h == 0) return;

            int[] pixels = new int[w * h];
            if (format == 2) { // ZPixmap
                if (depth >= 24 && p.remaining() >= w * h * 4) {
                    for (int i = 0; i < w * h; i++) {
                        int b0 = p.get() & 0xFF;
                        int b1 = p.get() & 0xFF;
                        int b2 = p.get() & 0xFF;
                        p.get(); // alpha/pad
                        if (byteOrder == ByteOrder.LITTLE_ENDIAN) {
                            pixels[i] = 0xFF000000 | (b2 << 16) | (b1 << 8) | b0;
                        } else {
                            pixels[i] = 0xFF000000 | (b0 << 16) | (b1 << 8) | b2;
                        }
                    }
                } else if (depth == 16 && p.remaining() >= w * h * 2) {
                    for (int i = 0; i < w * h; i++) {
                        int v = p.getShort() & 0xFFFF;
                        int r = ((v >> 11) & 0x1F) * 255 / 31;
                        int g = ((v >> 5) & 0x3F) * 255 / 63;
                        int b = (v & 0x1F) * 255 / 31;
                        pixels[i] = 0xFF000000 | (r << 16) | (g << 8) | b;
                    }
                } else {
                    return;
                }
            } else {
                // XYBitmap (depth 1)
                X11GC gc = gcs.get(gcId);
                int fg = gc != null ? gc.foreground : 0xFFFFFFFF;
                int bg = gc != null ? gc.background : 0xFF000000;
                int strideBytes = ((w + 31) / 32) * 4;
                for (int row = 0; row < h; row++) {
                    int rowStart = p.position() + row * strideBytes;
                    for (int col = 0; col < w; col++) {
                        int byteIdx = rowStart + (col / 8);
                        if (byteIdx < p.limit()) {
                            int bit = (p.get(byteIdx) >> (col & 7)) & 1;
                            pixels[row * w + col] = bit != 0 ? fg : bg;
                        }
                    }
                }
            }

            synchronized (d) {
                d.ensureBitmap(0xFF000000);
                Bitmap patch = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888);
                d.canvas.drawBitmap(patch, dx, dy, null);
                patch.recycle();
            }
            notifyFrameDirty();
        }

        private void handleGetImage(ByteBuffer p) {
            int did = p.getInt();
            int x = p.getShort();
            int y = p.getShort();
            int w = p.getShort() & 0xFFFF;
            int h = p.getShort() & 0xFFFF;
            Drawable d = findDrawable(did);
            int[] px = new int[w * h];
            if (d != null) {
                synchronized (d) {
                    if (d.bitmap != null && !d.bitmap.isRecycled()) {
                        int rw = Math.min(w, Math.max(0, d.width - x));
                        int rh = Math.min(h, Math.max(0, d.height - y));
                        if (rw > 0 && rh > 0 && x >= 0 && y >= 0) {
                            d.bitmap.getPixels(px, 0, w, x, y, rw, rh);
                        }
                    }
                }
            }
            byte[] reply = new byte[32 + px.length * 4];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 24);
            bb.putShort((short) lastSeq);
            bb.putInt(px.length);
            bb.putInt(X11ProtocolTypes.VISUAL_ID);
            bb.position(32);
            for (int argb : px) {
                int r = (argb >> 16) & 0xFF;
                int g = (argb >> 8) & 0xFF;
                int b = argb & 0xFF;
                if (byteOrder == ByteOrder.LITTLE_ENDIAN) {
                    bb.put((byte) b); bb.put((byte) g); bb.put((byte) r); bb.put((byte) 0xFF);
                } else {
                    bb.put((byte) 0xFF); bb.put((byte) r); bb.put((byte) g); bb.put((byte) b);
                }
            }
            sendPacket(reply);
        }

        private void handlePolyText8(ByteBuffer p) {
            int did = p.getInt();
            int gcId = p.getInt();
            int x = p.getShort();
            int y = p.getShort();
            Drawable d = findDrawable(did);
            X11GC gc = gcs.get(gcId);
            if (d == null || gc == null) return;
            X11Font font = fonts.getOrDefault(gc.fontId, defaultFont);
            if (font == null) font = defaultFont;
            Paint tp = new Paint(font.paint);
            tp.setColor(0xFF000000 | (gc.foreground & 0x00FFFFFF));
            synchronized (d) {
                d.ensureBitmap(0xFF000000);
                while (p.remaining() >= 2) {
                    int len = p.get() & 0xFF;
                    if (len == 0) break;
                    if (len == 255) {
                        if (p.remaining() < 4) break;
                        int fid = ((p.get() & 0xFF) << 24) | ((p.get() & 0xFF) << 16) | ((p.get() & 0xFF) << 8) | (p.get() & 0xFF);
                        X11Font nf = fonts.get(fid);
                        if (nf != null) {
                            font = nf;
                            tp.setTypeface(font.paint.getTypeface());
                            tp.setTextSize(font.textSizePx);
                        }
                    } else {
                        int delta = p.get();
                        x += delta;
                        byte[] sb = new byte[Math.min(len, p.remaining())];
                        p.get(sb);
                        String text = new String(sb, StandardCharsets.ISO_8859_1);
                        d.canvas.drawText(text, x, y, tp);
                        x += (int) Math.ceil(tp.measureText(text));
                    }
                }
            }
            notifyFrameDirty();
        }

        private void handleImageText8(int strLen, ByteBuffer p) {
            int did = p.getInt();
            int gcId = p.getInt();
            int x = p.getShort();
            int y = p.getShort();
            byte[] sb = new byte[Math.min(strLen, p.remaining())];
            p.get(sb);
            drawImageText(did, gcId, x, y, new String(sb, StandardCharsets.ISO_8859_1));
        }

        private void handleImageText16(int strLen, ByteBuffer p) {
            int did = p.getInt();
            int gcId = p.getInt();
            int x = p.getShort();
            int y = p.getShort();
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < strLen && p.remaining() >= 2; i++) {
                int hi = p.get() & 0xFF;
                int lo = p.get() & 0xFF;
                sb.append((char) ((hi << 8) | lo));
            }
            drawImageText(did, gcId, x, y, sb.toString());
        }

        private void drawImageText(int did, int gcId, int x, int y, String text) {
            Drawable d = findDrawable(did);
            X11GC gc = gcs.get(gcId);
            if (d == null || gc == null) return;
            X11Font font = fonts.getOrDefault(gc.fontId, defaultFont);
            if (font == null) font = defaultFont;
            Paint tp = new Paint(font.paint);
            tp.setColor(0xFF000000 | (gc.foreground & 0x00FFFFFF));
            Paint bg = new Paint();
            bg.setColor(0xFF000000 | (gc.background & 0x00FFFFFF));
            float tw = tp.measureText(text);
            synchronized (d) {
                d.ensureBitmap(0xFF000000);
                d.canvas.drawRect(x, y - font.ascent, x + tw, y + font.descent, bg);
                d.canvas.drawText(text, x, y, tp);
            }
            notifyFrameDirty();
        }

        private void handleAllocColor(ByteBuffer p) {
            p.getInt(); // cmap
            int r = p.getShort() & 0xFFFF;
            int g = p.getShort() & 0xFFFF;
            int b = p.getShort() & 0xFFFF;
            int pixel = ((r >> 8) << 16) | ((g >> 8) << 8) | (b >> 8);
            byte[] reply = new byte[32];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 0);
            bb.putShort((short) lastSeq);
            bb.putInt(0);
            bb.putShort((short) r);
            bb.putShort((short) g);
            bb.putShort((short) b);
            bb.putShort((short) 0);
            bb.putInt(pixel);
            sendPacket(reply);
        }

        private void handleAllocNamedColor(ByteBuffer p) {
            p.getInt(); // cmap
            int nameLen = p.getShort() & 0xFFFF;
            p.getShort();
            byte[] nb = new byte[Math.min(nameLen, p.remaining())];
            p.get(nb);
            int rgb = X11ProtocolTypes.resolveColorName(new String(nb, StandardCharsets.US_ASCII));
            int r16 = ((rgb >> 16) & 0xFF) * 257;
            int g16 = ((rgb >> 8) & 0xFF) * 257;
            int b16 = (rgb & 0xFF) * 257;
            byte[] reply = new byte[32];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 0);
            bb.putShort((short) lastSeq);
            bb.putInt(0);
            bb.putInt(rgb);
            bb.putShort((short) r16); bb.putShort((short) g16); bb.putShort((short) b16);
            bb.putShort((short) r16); bb.putShort((short) g16); bb.putShort((short) b16);
            sendPacket(reply);
        }

        private void handleLookupColor(ByteBuffer p) {
            p.getInt();
            int nameLen = p.getShort() & 0xFFFF;
            p.getShort();
            byte[] nb = new byte[Math.min(nameLen, p.remaining())];
            p.get(nb);
            int rgb = X11ProtocolTypes.resolveColorName(new String(nb, StandardCharsets.US_ASCII));
            int r16 = ((rgb >> 16) & 0xFF) * 257;
            int g16 = ((rgb >> 8) & 0xFF) * 257;
            int b16 = (rgb & 0xFF) * 257;
            byte[] reply = new byte[32];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 0);
            bb.putShort((short) lastSeq);
            bb.putInt(0);
            bb.putShort((short) r16); bb.putShort((short) g16); bb.putShort((short) b16);
            bb.putShort((short) r16); bb.putShort((short) g16); bb.putShort((short) b16);
            sendPacket(reply);
        }

        private void handleQueryColors(ByteBuffer p) {
            p.getInt(); // cmap
            int count = p.remaining() / 4;
            byte[] reply = new byte[32 + count * 8];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 0);
            bb.putShort((short) lastSeq);
            bb.putInt(count * 2);
            bb.putShort((short) count);
            bb.position(32);
            for (int i = 0; i < count; i++) {
                int pixel = p.getInt();
                bb.putShort((short) (((pixel >> 16) & 0xFF) * 257));
                bb.putShort((short) (((pixel >> 8) & 0xFF) * 257));
                bb.putShort((short) ((pixel & 0xFF) * 257));
                bb.putShort((short) 0);
            }
            sendPacket(reply);
        }

        private void handleQueryBestSize(ByteBuffer p) {
            p.getInt();
            int w = p.getShort() & 0xFFFF;
            int h = p.getShort() & 0xFFFF;
            byte[] reply = new byte[32];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 0);
            bb.putShort((short) lastSeq);
            bb.putInt(0);
            bb.putShort((short) w);
            bb.putShort((short) h);
            sendPacket(reply);
        }

        private void handleQueryExtension(ByteBuffer p) {
            int nameLen = p.getShort() & 0xFFFF;
            p.getShort();
            byte[] nb = new byte[Math.min(nameLen, p.remaining())];
            p.get(nb);
            String ext = new String(nb, StandardCharsets.US_ASCII);
            boolean isBigReq = "BIG-REQUESTS".equals(ext);
            byte[] reply = new byte[32];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 0);
            bb.putShort((short) lastSeq);
            bb.putInt(0);
            bb.put((byte) (isBigReq ? 1 : 0)); // present
            bb.put((byte) (isBigReq ? 133 : 0)); // majorOpcode
            bb.put((byte) 0);
            bb.put((byte) 0);
            sendPacket(reply);
        }

        private void handleBigRequestsEnable() {
            byte[] reply = new byte[32];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 0);
            bb.putShort((short) lastSeq);
            bb.putInt(0);
            bb.putInt(4194303); // max request length in 4-byte units
            sendPacket(reply);
        }

        private void handleListExtensions() {
            byte[] ext = "BIG-REQUESTS".getBytes(StandardCharsets.US_ASCII);
            int total = 1 + ext.length;
            int pad = pad4(total);
            byte[] reply = new byte[32 + total + pad];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 1); // count = 1
            bb.putShort((short) lastSeq);
            bb.putInt((total + pad) / 4);
            bb.position(32);
            bb.put((byte) ext.length);
            bb.put(ext);
            sendPacket(reply);
        }

        private void handleGetKeyboardMapping(ByteBuffer p) {
            int first = p.get() & 0xFF;
            int count = p.get() & 0xFF;
            int kpk = X11KeySymMapper.KEYSYMS_PER_KEYCODE;
            int words = count * kpk;
            byte[] reply = new byte[32 + words * 4];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) kpk);
            bb.putShort((short) lastSeq);
            bb.putInt(words);
            bb.position(32);
            for (int i = 0; i < count; i++) {
                int kc = first + i;
                for (int c = 0; c < kpk; c++) {
                    bb.putInt(X11KeySymMapper.getKeySym(kc, c));
                }
            }
            sendPacket(reply);
        }

        private void handleGetKeyboardControl() {
            byte[] reply = new byte[52];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 1);
            bb.putShort((short) lastSeq);
            bb.putInt(5);
            sendPacket(reply);
        }

        private void handleGetPointerControl() {
            byte[] reply = new byte[32];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 0);
            bb.putShort((short) lastSeq);
            bb.putInt(0);
            bb.putShort((short) 1);
            bb.putShort((short) 1);
            bb.putShort((short) 1);
            sendPacket(reply);
        }

        private void handleGetScreenSaver() {
            byte[] reply = new byte[32];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 0);
            bb.putShort((short) lastSeq);
            bb.putInt(0);
            sendPacket(reply);
        }

        private void handleGetPointerMapping() {
            byte[] reply = new byte[32 + 8];
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 5); // 5 buttons
            bb.putShort((short) lastSeq);
            bb.putInt(2);
            bb.position(32);
            bb.put((byte) 1); bb.put((byte) 2); bb.put((byte) 3); bb.put((byte) 4); bb.put((byte) 5);
            sendPacket(reply);
        }

        private void handleGetModifierMapping() {
            byte[] reply = new byte[32 + 8]; // 1 keycode per modifier (8 modifiers)
            ByteBuffer bb = ByteBuffer.wrap(reply).order(byteOrder);
            bb.put((byte) 1);
            bb.put((byte) 1);
            bb.putShort((short) lastSeq);
            bb.putInt(2);
            bb.position(32);
            bb.put((byte) 144); // Shift
            bb.put((byte) 0);   // Lock
            bb.put((byte) 145); // Control
            bb.put((byte) 146); // Mod1 (Alt)
            bb.put((byte) 0);   // Mod2
            bb.put((byte) 0);   // Mod3
            bb.put((byte) 147); // Mod4 (Super)
            bb.put((byte) 0);   // Mod5
            sendPacket(reply);
        }
    }

    private void destroyWindowInternal(int wid) {
        if (wid == rootWindow.id) return;
        X11Window win = windows.remove(wid);
        if (win == null) return;
        X11Window parent = windows.get(win.parentId);
        if (parent != null) parent.children.remove(Integer.valueOf(wid));
        for (Integer cid : new ArrayList<>(win.children)) {
            destroyWindowInternal(cid);
        }
        win.dispose();
    }
}
