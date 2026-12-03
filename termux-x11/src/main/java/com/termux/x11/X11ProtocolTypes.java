package com.termux.x11;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Core X11R6 resource models (Drawable, Window, Pixmap, GC, Font, Property, Display snapshot)
 * and named color table for the embedded Termux:X11 server engine.
 */
public final class X11ProtocolTypes {

    public static final int VISUAL_ID = 0x21;
    public static final int COLORMAP_ID = 0x20;
    public static final int ROOT_WINDOW_ID = 0x01;

    public static final class DisplaySnapshot {
        public final int displayNumber;
        public final int port;
        public final int width;
        public final int height;
        public final boolean running;
        public final int connectedClients;
        public final int mappedWindows;
        public final String activeWindowTitle;

        public DisplaySnapshot(
                int displayNumber,
                int port,
                int width,
                int height,
                boolean running,
                int connectedClients,
                int mappedWindows,
                String activeWindowTitle
        ) {
            this.displayNumber = displayNumber;
            this.port = port;
            this.width = width;
            this.height = height;
            this.running = running;
            this.connectedClients = connectedClients;
            this.mappedWindows = mappedWindows;
            this.activeWindowTitle = activeWindowTitle;
        }

        public String getDisplayName() {
            return ":" + displayNumber;
        }

        public String getEnvValue() {
            return "127.0.0.1:" + displayNumber;
        }

        public boolean hasGuiContent() {
            return mappedWindows > 0;
        }
    }

    public abstract static class Drawable {
        public final int id;
        public int width;
        public int height;
        public int depth;
        public Bitmap bitmap;
        public Canvas canvas;

        protected Drawable(int id, int width, int height, int depth) {
            this.id = id;
            this.width = Math.max(1, Math.min(width, 4096));
            this.height = Math.max(1, Math.min(height, 4096));
            this.depth = depth;
        }

        public synchronized void ensureBitmap(int fillColor) {
            if (bitmap == null || bitmap.isRecycled() || bitmap.getWidth() != width || bitmap.getHeight() != height) {
                Bitmap old = bitmap;
                Bitmap next = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(next);
                c.drawColor(fillColor);
                if (old != null && !old.isRecycled()) {
                    c.drawBitmap(old, 0f, 0f, null);
                    old.recycle();
                }
                bitmap = next;
                canvas = c;
            }
        }

        public synchronized void resize(int newWidth, int newHeight, int fillColor) {
            int w = Math.max(1, Math.min(newWidth, 4096));
            int h = Math.max(1, Math.min(newHeight, 4096));
            if (w == width && h == height && bitmap != null && !bitmap.isRecycled()) return;
            this.width = w;
            this.height = h;
            ensureBitmap(fillColor);
        }

        public synchronized void dispose() {
            if (bitmap != null && !bitmap.isRecycled()) {
                bitmap.recycle();
            }
            bitmap = null;
            canvas = null;
        }
    }

    public static final class X11Pixmap extends Drawable {
        public X11Pixmap(int id, int width, int height, int depth) {
            super(id, width, height, depth);
            ensureBitmap(Color.TRANSPARENT);
        }
    }

    public static final class X11Window extends Drawable {
        public int parentId;
        public int x;
        public int y;
        public int borderWidth;
        public int windowClass; // 1 = InputOutput, 2 = InputOnly
        public int backgroundPixel = 0xFF1E222B;
        public boolean hasBackgroundPixel = false;
        public boolean mapped = false;
        public boolean overrideRedirect = false;
        public int eventMask = 0;
        public int ownerClientId = 0;
        public String title = "";
        public final CopyOnWriteArrayList<Integer> children = new CopyOnWriteArrayList<>();
        public final Map<Integer, X11Property> properties = new HashMap<>();

        public X11Window(int id, int parentId, int x, int y, int width, int height, int borderWidth, int depth, int windowClass) {
            super(id, width, height, depth);
            this.parentId = parentId;
            this.x = x;
            this.y = y;
            this.borderWidth = borderWidth;
            this.windowClass = windowClass;
            if (windowClass != 2) {
                ensureBitmap(backgroundPixel);
            }
        }
    }

    public static final class X11Property {
        public final int atom;
        public int type;
        public int format; // 8, 16, or 32
        public byte[] data;

        public X11Property(int atom, int type, int format, byte[] data) {
            this.atom = atom;
            this.type = type;
            this.format = format;
            this.data = data;
        }
    }

    public static final class X11GC {
        public final int id;
        public int function = 3; // GXcopy
        public int foreground = 0xFFFFFFFF;
        public int background = 0xFF000000;
        public int lineWidth = 1;
        public int lineStyle = 0;
        public int capStyle = 1;
        public int joinStyle = 0;
        public int fillStyle = 0;
        public int fontId = 0;
        public int tilePixmap = 0;
        public int stipplePixmap = 0;
        public int clipXOrigin = 0;
        public int clipYOrigin = 0;
        public List<int[]> clipRects = null;

        public X11GC(int id) {
            this.id = id;
        }

        public Paint buildStrokePaint() {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xFF000000 | (foreground & 0x00FFFFFF));
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, lineWidth));
            return p;
        }

        public Paint buildFillPaint() {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xFF000000 | (foreground & 0x00FFFFFF));
            p.setStyle(Paint.Style.FILL);
            return p;
        }
    }

    public static final class X11Font {
        public final int id;
        public final String name;
        public final float textSizePx;
        public final Paint paint;
        public final int ascent;
        public final int descent;
        public final int charWidth;

        public X11Font(int id, String name) {
            this.id = id;
            this.name = name != null ? name : "fixed";
            float size = parsePointSize(this.name);
            this.textSizePx = size;
            this.paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            boolean mono = this.name.contains("fixed") || this.name.contains("mono") || this.name.contains("courier") || this.name.contains("misc");
            boolean bold = this.name.contains("bold");
            int style = bold ? Typeface.BOLD : Typeface.NORMAL;
            this.paint.setTypeface(Typeface.create(mono ? Typeface.MONOSPACE : Typeface.SANS_SERIF, style));
            this.paint.setTextSize(size);
            Paint.FontMetrics fm = this.paint.getFontMetrics();
            this.ascent = Math.max(8, (int) Math.ceil(-fm.ascent));
            this.descent = Math.max(2, (int) Math.ceil(fm.descent));
            this.charWidth = Math.max(6, (int) Math.ceil(this.paint.measureText("M")));
        }

        private static float parsePointSize(String xlfd) {
            if (xlfd == null || xlfd.isEmpty()) return 14f;
            String[] parts = xlfd.split("-");
            if (parts.length > 7) {
                try {
                    int px = Integer.parseInt(parts[7]);
                    if (px >= 8 && px <= 72) return px;
                } catch (NumberFormatException ignored) {}
            }
            if (xlfd.contains("24") || xlfd.contains("large")) return 20f;
            if (xlfd.contains("18")) return 18f;
            if (xlfd.contains("10") || xlfd.contains("small")) return 11f;
            return 14f;
        }
    }

    private static final Map<String, Integer> NAMED_COLORS = new HashMap<>();

    static {
        NAMED_COLORS.put("black", 0x000000);
        NAMED_COLORS.put("white", 0xFFFFFF);
        NAMED_COLORS.put("red", 0xFF0000);
        NAMED_COLORS.put("green", 0x00FF00);
        NAMED_COLORS.put("blue", 0x0000FF);
        NAMED_COLORS.put("yellow", 0xFFFF00);
        NAMED_COLORS.put("cyan", 0x00FFFF);
        NAMED_COLORS.put("magenta", 0xFF00FF);
        NAMED_COLORS.put("gray", 0xBEBEBE);
        NAMED_COLORS.put("grey", 0xBEBEBE);
        NAMED_COLORS.put("darkgray", 0xA9A9A9);
        NAMED_COLORS.put("darkgrey", 0xA9A9A9);
        NAMED_COLORS.put("lightgray", 0xD3D3D3);
        NAMED_COLORS.put("lightgrey", 0xD3D3D3);
        NAMED_COLORS.put("gray85", 0xD9D9D9);
        NAMED_COLORS.put("grey85", 0xD9D9D9);
        NAMED_COLORS.put("gray90", 0xE5E5E5);
        NAMED_COLORS.put("grey90", 0xE5E5E5);
        NAMED_COLORS.put("gray75", 0xBFBFBF);
        NAMED_COLORS.put("gray50", 0x7F7F7F);
        NAMED_COLORS.put("gray25", 0x404040);
        NAMED_COLORS.put("navy", 0x000080);
        NAMED_COLORS.put("orange", 0xFFA500);
        NAMED_COLORS.put("purple", 0xA020F0);
        NAMED_COLORS.put("pink", 0xFFC0CB);
        NAMED_COLORS.put("brown", 0xA52A2A);
        NAMED_COLORS.put("gold", 0xFFD700);
        NAMED_COLORS.put("silver", 0xC0C0C0);
        NAMED_COLORS.put("teal", 0x008080);
        NAMED_COLORS.put("maroon", 0x800000);
        NAMED_COLORS.put("olive", 0x808000);
        NAMED_COLORS.put("skyblue", 0x87CEEB);
        NAMED_COLORS.put("steelblue", 0x4682B4);
        NAMED_COLORS.put("dodgerblue", 0x1E90FF);
        NAMED_COLORS.put("forestgreen", 0x228B22);
        NAMED_COLORS.put("crimson", 0xDC143C);
        NAMED_COLORS.put("indigo", 0x4B0082);
        NAMED_COLORS.put("violet", 0xEE82EE);
        NAMED_COLORS.put("turquoise", 0x40E0D0);
        NAMED_COLORS.put("beige", 0xF5F5DC);
        NAMED_COLORS.put("ivory", 0xFFFFF0);
        NAMED_COLORS.put("snow", 0xFFFAFA);
        NAMED_COLORS.put("wheat", 0xF5DEB3);
        NAMED_COLORS.put("tan", 0xD2B48C);
        NAMED_COLORS.put("salmon", 0xFA8072);
        NAMED_COLORS.put("coral", 0xFF7F50);
        NAMED_COLORS.put("khaki", 0xF0E68C);
        NAMED_COLORS.put("plum", 0xDDA0DD);
        NAMED_COLORS.put("orchid", 0xDA70D6);
        NAMED_COLORS.put("lavender", 0xE6E6FA);
        NAMED_COLORS.put("slate gray", 0x708090);
        NAMED_COLORS.put("slategray", 0x708090);
        NAMED_COLORS.put("darkslategray", 0x2F4F4F);
        NAMED_COLORS.put("lightsteelblue", 0xB0C4DE);
        NAMED_COLORS.put("cornflowerblue", 0x6495ED);
    }

    public static int resolveColorName(String rawName) {
        if (rawName == null || rawName.isEmpty()) return 0xFFFFFF;
        String s = rawName.trim().toLowerCase(Locale.ROOT);
        if (s.startsWith("#")) {
            String hex = s.substring(1);
            try {
                if (hex.length() == 6) {
                    return Integer.parseInt(hex, 16) & 0xFFFFFF;
                } else if (hex.length() == 12) {
                    int r = Integer.parseInt(hex.substring(0, 2), 16);
                    int g = Integer.parseInt(hex.substring(4, 6), 16);
                    int b = Integer.parseInt(hex.substring(8, 10), 16);
                    return (r << 16) | (g << 8) | b;
                } else if (hex.length() == 3) {
                    int r = Integer.parseInt(hex.substring(0, 1), 16) * 17;
                    int g = Integer.parseInt(hex.substring(1, 2), 16) * 17;
                    int b = Integer.parseInt(hex.substring(2, 3), 16) * 17;
                    return (r << 16) | (g << 8) | b;
                }
            } catch (NumberFormatException ignored) {}
        }
        if (s.startsWith("rgb:")) {
            String[] parts = s.substring(4).split("/");
            if (parts.length == 3) {
                try {
                    int r = parseRgbPart(parts[0]);
                    int g = parseRgbPart(parts[1]);
                    int b = parseRgbPart(parts[2]);
                    return (r << 16) | (g << 8) | b;
                } catch (NumberFormatException ignored) {}
            }
        }
        String compact = s.replace(" ", "");
        Integer found = NAMED_COLORS.get(compact);
        if (found != null) return found;
        if (compact.startsWith("gray") || compact.startsWith("grey")) {
            try {
                int pct = Integer.parseInt(compact.substring(4));
                int v = Math.max(0, Math.min(255, (pct * 255) / 100));
                return (v << 16) | (v << 8) | v;
            } catch (NumberFormatException ignored) {}
        }
        return 0xD9D9D9;
    }

    private static int parseRgbPart(String hex) {
        int val = Integer.parseInt(hex, 16);
        if (hex.length() == 1) return val * 17;
        if (hex.length() == 2) return val & 0xFF;
        if (hex.length() == 3) return (val >> 4) & 0xFF;
        return (val >> 8) & 0xFF;
    }

    public static List<String> defaultFontNames() {
        List<String> list = new ArrayList<>();
        list.add("fixed");
        list.add("6x13");
        list.add("-misc-fixed-medium-r-normal--13-120-75-75-c-70-iso8859-1");
        list.add("-misc-fixed-medium-r-normal--14-130-75-75-c-70-iso8859-1");
        list.add("-misc-fixed-bold-r-normal--14-130-75-75-c-70-iso8859-1");
        list.add("-adobe-helvetica-medium-r-normal--12-120-75-75-p-67-iso8859-1");
        list.add("-adobe-helvetica-bold-r-normal--14-140-75-75-p-82-iso8859-1");
        list.add("-adobe-courier-medium-r-normal--14-140-75-75-m-90-iso8859-1");
        return list;
    }

    private X11ProtocolTypes() {}
}
