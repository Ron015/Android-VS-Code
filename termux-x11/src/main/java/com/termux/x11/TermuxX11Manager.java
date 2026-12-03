package com.termux.x11;

import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.termux.x11.X11ProtocolTypes.DisplaySnapshot;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Multi-display Termux:X11 server orchestrator.
 * Pre-initializes primary Display `:0` (`127.0.0.1:6000`) silently in the background with zero
 * UI clutter, supports creating/switching/stopping multiple concurrent displays (`:0`, `:1`, `:2`...),
 * listens on localhost control port `6099` for CLI `termux-x11` commands from bash, and notifies
 * the host app to show the GUI display automatically only when a GUI window is mapped or requested.
 */
public final class TermuxX11Manager implements X11ServerEngine.Listener {

    private static final String TAG = "TermuxX11Manager";
    public static final int CONTROL_PORT = 6099;
    private static final int DEFAULT_WIDTH = 1280;
    private static final int DEFAULT_HEIGHT = 720;

    public interface HostListener {
        void onDisplaysUpdated(@NonNull List<DisplaySnapshot> displays, int activeDisplayNumber);
        void onGuiDisplayNeeded(int displayNumber);
    }

    private static final TermuxX11Manager INSTANCE = new TermuxX11Manager();

    public static TermuxX11Manager getInstance() {
        return INSTANCE;
    }

    private final Map<Integer, X11ServerEngine> displays = new TreeMap<>();
    private final CopyOnWriteArrayList<HostListener> hostListeners = new CopyOnWriteArrayList<>();
    private final AtomicBoolean controlRunning = new AtomicBoolean(false);
    private ServerSocket controlSocket;
    private volatile int activeDisplayNumber = 0;

    private TermuxX11Manager() {}

    /**
     * Pre-sets up Display `:0` and the `termux-x11` local control bridge silently in the background.
     * Does NOT show any GUI screen until an X11 GUI client maps a window or `termux-x11` requests it.
     */
    public synchronized void ensurePreSetupReady() {
        startControlBridge();
        if (!displays.containsKey(0)) {
            createOrGetDisplay(0, DEFAULT_WIDTH, DEFAULT_HEIGHT);
        }
    }

    public void addHostListener(@NonNull HostListener listener) {
        if (!hostListeners.contains(listener)) {
            hostListeners.add(listener);
            listener.onDisplaysUpdated(getDisplaySnapshots(), activeDisplayNumber);
        }
    }

    public void removeHostListener(@NonNull HostListener listener) {
        hostListeners.remove(listener);
    }

    public synchronized X11ServerEngine createOrGetDisplay(int displayNumber, int width, int height) {
        int safeNum = Math.max(0, Math.min(displayNumber, 15));
        X11ServerEngine existing = displays.get(safeNum);
        if (existing != null) {
            if (!existing.isRunning()) existing.start();
            return existing;
        }
        X11ServerEngine engine = new X11ServerEngine(safeNum, width, height);
        engine.addListener(this);
        engine.start();
        displays.put(safeNum, engine);
        emitUpdated();
        return engine;
    }

    public synchronized X11ServerEngine createNextDisplay() {
        int next = 0;
        while (displays.containsKey(next) && next < 15) {
            next++;
        }
        X11ServerEngine created = createOrGetDisplay(next, DEFAULT_WIDTH, DEFAULT_HEIGHT);
        activeDisplayNumber = created.displayNumber;
        emitUpdated();
        return created;
    }

    @Nullable
    public synchronized X11ServerEngine getDisplay(int displayNumber) {
        return displays.get(displayNumber);
    }

    public int getActiveDisplayNumber() {
        return activeDisplayNumber;
    }

    public synchronized void selectDisplay(int displayNumber) {
        if (displays.containsKey(displayNumber)) {
            activeDisplayNumber = displayNumber;
            emitUpdated();
        }
    }

    public synchronized void resizeDisplay(int displayNumber, int width, int height) {
        X11ServerEngine eng = displays.get(displayNumber);
        if (eng != null) {
            eng.setScreenSize(width, height);
        }
    }

    public synchronized void stopDisplay(int displayNumber) {
        X11ServerEngine eng = displays.remove(displayNumber);
        if (eng != null) {
            eng.removeListener(this);
            eng.stop();
        }
        if (displays.isEmpty()) {
            // Keep :0 pre-setup alive when all extra displays are closed
            createOrGetDisplay(0, DEFAULT_WIDTH, DEFAULT_HEIGHT);
            activeDisplayNumber = 0;
        } else if (activeDisplayNumber == displayNumber) {
            activeDisplayNumber = displays.keySet().iterator().next();
        }
        emitUpdated();
    }

    public synchronized List<DisplaySnapshot> getDisplaySnapshots() {
        List<DisplaySnapshot> list = new ArrayList<>(displays.size());
        for (X11ServerEngine eng : displays.values()) {
            list.add(eng.snapshot());
        }
        return Collections.unmodifiableList(list);
    }

    public synchronized boolean hasAnyActiveGuiWindows() {
        for (X11ServerEngine eng : displays.values()) {
            if (eng.snapshot().hasGuiContent()) return true;
        }
        return false;
    }

    public void requestShowDisplay(int displayNumber) {
        synchronized (this) {
            createOrGetDisplay(displayNumber, DEFAULT_WIDTH, DEFAULT_HEIGHT);
            activeDisplayNumber = displayNumber;
        }
        emitUpdated();
        for (HostListener l : hostListeners) {
            l.onGuiDisplayNeeded(displayNumber);
        }
    }

    private void emitUpdated() {
        List<DisplaySnapshot> snaps = getDisplaySnapshots();
        int active = activeDisplayNumber;
        for (HostListener l : hostListeners) {
            l.onDisplaysUpdated(snaps, active);
        }
    }

    @Override
    public void onFrameDirty(int displayNumber) {
        // Handled directly by attached LorieView instances
    }

    @Override
    public void onDisplayStateChanged(DisplaySnapshot snapshot, boolean newlyMappedWindow) {
        if (newlyMappedWindow) {
            activeDisplayNumber = snapshot.displayNumber;
        }
        emitUpdated();
        if (newlyMappedWindow) {
            for (HostListener l : hostListeners) {
                l.onGuiDisplayNeeded(snapshot.displayNumber);
            }
        }
    }

    private void startControlBridge() {
        if (!controlRunning.compareAndSet(false, true)) return;
        Thread t = new Thread(() -> {
            try {
                controlSocket = new ServerSocket(CONTROL_PORT, 16, InetAddress.getByName("127.0.0.1"));
                controlSocket.setReuseAddress(true);
                while (controlRunning.get()) {
                    try (Socket client = controlSocket.accept();
                         BufferedReader reader = new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
                         PrintWriter writer = new PrintWriter(new OutputStreamWriter(client.getOutputStream(), StandardCharsets.UTF_8), true)) {
                        String line = reader.readLine();
                        String resp = handleControlCommand(line != null ? line.trim() : "");
                        writer.println(resp);
                    } catch (IOException ignored) {}
                }
            } catch (IOException e) {
                controlRunning.set(false);
                Log.w(TAG, "Termux:X11 control bridge unavailable on port " + CONTROL_PORT + ": " + e.getMessage());
            }
        }, "TermuxX11-Control");
        t.setDaemon(true);
        t.start();
    }

    private String handleControlCommand(String cmd) {
        if (cmd.isEmpty() || "LIST".equalsIgnoreCase(cmd)) {
            StringBuilder sb = new StringBuilder();
            for (DisplaySnapshot d : getDisplaySnapshots()) {
                if (sb.length() > 0) sb.append(" | ");
                sb.append(d.getDisplayName())
                        .append(" (127.0.0.1:").append(d.displayNumber)
                        .append(", ").append(d.width).append("x").append(d.height)
                        .append(", windows=").append(d.mappedWindows).append(")");
            }
            return sb.length() > 0 ? sb.toString() : "No active X11 displays";
        }
        String[] parts = cmd.split("\\s+");
        String verb = parts[0].toUpperCase();
        int disp = parts.length > 1 ? parseDisplayNum(parts[1]) : 0;
        switch (verb) {
            case "START": {
                X11ServerEngine eng = createOrGetDisplay(disp, DEFAULT_WIDTH, DEFAULT_HEIGHT);
                return "OK DISPLAY=127.0.0.1:" + eng.displayNumber + " (port " + eng.port + ")";
            }
            case "SHOW": {
                requestShowDisplay(disp);
                return "OK SHOW :" + disp;
            }
            case "STOP": {
                stopDisplay(disp);
                return "OK STOPPED :" + disp;
            }
            case "RESIZE": {
                if (parts.length >= 4) {
                    int w = safeInt(parts[2], DEFAULT_WIDTH);
                    int h = safeInt(parts[3], DEFAULT_HEIGHT);
                    resizeDisplay(disp, w, h);
                    return "OK RESIZED :" + disp + " " + w + "x" + h;
                }
                return "ERR USAGE: RESIZE <display> <w> <h>";
            }
            default:
                return "ERR UNKNOWN COMMAND: " + cmd;
        }
    }

    public static int parseDisplayNum(String raw) {
        if (raw == null || raw.isEmpty()) return 0;
        String cleaned = raw.trim();
        if (cleaned.startsWith("127.0.0.1:")) cleaned = cleaned.substring("127.0.0.1:".length());
        if (cleaned.startsWith(":")) cleaned = cleaned.substring(1);
        int dot = cleaned.indexOf('.');
        if (dot >= 0) cleaned = cleaned.substring(0, dot);
        return Math.max(0, Math.min(15, safeInt(cleaned, 0)));
    }

    private static int safeInt(String s, int fallback) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public synchronized void shutdownAll() {
        controlRunning.set(false);
        try {
            if (controlSocket != null) controlSocket.close();
        } catch (IOException ignored) {}
        for (X11ServerEngine eng : displays.values()) {
            eng.removeListener(this);
            eng.stop();
        }
        displays.clear();
    }
}
