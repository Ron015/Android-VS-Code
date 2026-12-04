package com.termux.x11;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Termux:X11 rendering surface ([LorieView]) that composites an active [X11ServerEngine]
 * display at up to 60fps and translates Android touch, trackpad, mouse, and IME/hardware
 * keyboard events into X11 protocol input events.
 */
public class LorieView extends SurfaceView implements SurfaceHolder.Callback, X11ServerEngine.Listener {

    public enum TouchMode {
        DIRECT_TOUCH,
        TOUCHPAD
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean frameScheduled = new AtomicBoolean(false);
    private final Paint cursorFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cursorStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint();
    private final Path cursorPath = new Path();
    private final RectF clipRectF = new RectF();

    private volatile X11ServerEngine engine;
    private volatile TouchMode touchMode = TouchMode.DIRECT_TOUCH;
    private volatile boolean surfaceReady = false;
    private volatile boolean autoFitDisplaySize = true;
    private volatile long frameIntervalMs = 16L;

    // Viewport transform (surface coords -> X11 coords)
    private float drawScale = 1f;
    private float drawOffsetX = 0f;
    private float drawOffsetY = 0f;

    // Touchpad gesture tracking
    private float lastTouchX = 0f;
    private float lastTouchY = 0f;
    private float downTouchX = 0f;
    private float downTouchY = 0f;
    private long downTimeMs = 0L;
    private boolean movedSinceDown = false;
    private int maxPointerCount = 1;

    private final Runnable renderRunnable = () -> {
        frameScheduled.set(false);
        renderFrameNow();
    };

    public LorieView(Context context) {
        super(context);
        init();
    }

    public LorieView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public LorieView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setFocusable(true);
        setFocusableInTouchMode(true);
        getHolder().addCallback(this);
        bgPaint.setColor(0xFF090D16);
        cursorFillPaint.setColor(Color.WHITE);
        cursorFillPaint.setStyle(Paint.Style.FILL);
        cursorStrokePaint.setColor(0xFF0F172A);
        cursorStrokePaint.setStyle(Paint.Style.STROKE);
        cursorStrokePaint.setStrokeWidth(2f);
    }

    public void attachDisplay(@Nullable X11ServerEngine newEngine) {
        if (this.engine == newEngine) {
            scheduleRender();
            return;
        }
        if (this.engine != null) {
            this.engine.removeListener(this);
        }
        this.engine = newEngine;
        if (this.engine != null) {
            this.engine.addListener(this);
            if (autoFitDisplaySize && getWidth() >= 320 && getHeight() >= 240) {
                this.engine.setScreenSize(getWidth(), getHeight());
            }
        }
        scheduleRender();
    }

    public void setTouchMode(@NonNull TouchMode mode) {
        this.touchMode = mode;
    }

    public TouchMode getTouchMode() {
        return touchMode;
    }

    public void setAutoFitDisplaySize(boolean autoFit) {
        this.autoFitDisplaySize = autoFit;
        X11ServerEngine eng = engine;
        if (autoFit && eng != null && getWidth() >= 320 && getHeight() >= 240) {
            eng.setScreenSize(getWidth(), getHeight());
        }
        scheduleRender();
    }

    public void setFrameIntervalMs(long intervalMs) {
        this.frameIntervalMs = Math.max(16L, Math.min(intervalMs, 66L));
    }

    public void scheduleRender() {
        if (!surfaceReady) return;
        if (frameScheduled.compareAndSet(false, true)) {
            mainHandler.postDelayed(renderRunnable, frameIntervalMs);
        }
    }

    private void renderFrameNow() {
        if (!surfaceReady) return;
        SurfaceHolder holder = getHolder();
        Canvas canvas = null;
        try {
            canvas = holder.lockCanvas();
            if (canvas == null) return;
            int surfW = canvas.getWidth();
            int surfH = canvas.getHeight();
            canvas.drawRect(0f, 0f, surfW, surfH, bgPaint);

            X11ServerEngine eng = engine;
            if (eng == null) return;

            int dispW = Math.max(1, eng.getScreenWidth());
            int dispH = Math.max(1, eng.getScreenHeight());
            float sx = (float) surfW / (float) dispW;
            float sy = (float) surfH / (float) dispH;
            drawScale = Math.min(sx, sy);
            drawOffsetX = (surfW - dispW * drawScale) * 0.5f;
            drawOffsetY = (surfH - dispH * drawScale) * 0.5f;

            canvas.save();
            canvas.translate(drawOffsetX, drawOffsetY);
            canvas.scale(drawScale, drawScale);
            clipRectF.set(0f, 0f, dispW, dispH);
            canvas.clipRect(clipRectF);
            eng.compositeToCanvas(canvas);
            drawCursor(canvas, eng.getPointerX(), eng.getPointerY());
            canvas.restore();
        } catch (Throwable ignored) {
        } finally {
            if (canvas != null) {
                try {
                    holder.unlockCanvasAndPost(canvas);
                } catch (Throwable ignored) {}
            }
        }
    }

    private void drawCursor(Canvas canvas, int px, int py) {
        cursorPath.rewind();
        cursorPath.moveTo(px, py);
        cursorPath.lineTo(px, py + 18f);
        cursorPath.lineTo(px + 5f, py + 13.5f);
        cursorPath.lineTo(px + 9f, py + 21f);
        cursorPath.lineTo(px + 12f, py + 19.5f);
        cursorPath.lineTo(px + 8f, py + 12f);
        cursorPath.lineTo(px + 14f, py + 12f);
        cursorPath.close();
        canvas.drawPath(cursorPath, cursorFillPaint);
        canvas.drawPath(cursorPath, cursorStrokePaint);
    }

    private int surfaceXToDisplayX(float sx) {
        X11ServerEngine eng = engine;
        if (eng == null || drawScale <= 0f) return 0;
        int x = Math.round((sx - drawOffsetX) / drawScale);
        return Math.max(0, Math.min(eng.getScreenWidth() - 1, x));
    }

    private int surfaceYToDisplayY(float sy) {
        X11ServerEngine eng = engine;
        if (eng == null || drawScale <= 0f) return 0;
        int y = Math.round((sy - drawOffsetY) / drawScale);
        return Math.max(0, Math.min(eng.getScreenHeight() - 1, y));
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        X11ServerEngine eng = engine;
        if (eng == null) return false;
        requestFocus();

        int action = event.getActionMasked();
        if (touchMode == TouchMode.DIRECT_TOUCH) {
            int dx = surfaceXToDisplayX(event.getX());
            int dy = surfaceYToDisplayY(event.getY());
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                    eng.injectPointerEvent(dx, dy, 0, false, true);
                    eng.injectPointerEvent(dx, dy, 1, true, false);
                    scheduleRender();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    eng.injectPointerEvent(dx, dy, 0, false, true);
                    scheduleRender();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    eng.injectPointerEvent(dx, dy, 1, false, false);
                    scheduleRender();
                    return true;
                default:
                    return true;
            }
        } else {
            // Relative touchpad mode
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                    lastTouchX = event.getX();
                    lastTouchY = event.getY();
                    downTouchX = lastTouchX;
                    downTouchY = lastTouchY;
                    downTimeMs = System.currentTimeMillis();
                    movedSinceDown = false;
                    maxPointerCount = 1;
                    return true;
                case MotionEvent.ACTION_POINTER_DOWN:
                    maxPointerCount = Math.max(maxPointerCount, event.getPointerCount());
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dxPx = event.getX() - lastTouchX;
                    float dyPx = event.getY() - lastTouchY;
                    lastTouchX = event.getX();
                    lastTouchY = event.getY();
                    if (Math.hypot(event.getX() - downTouchX, event.getY() - downTouchY) > 12f) {
                        movedSinceDown = true;
                    }
                    if (event.getPointerCount() >= 2) {
                        // Two-finger vertical scroll -> X11 buttons 4 (up) / 5 (down)
                        if (Math.abs(dyPx) > 16f) {
                            int scrollBtn = dyPx > 0 ? 4 : 5;
                            eng.injectPointerEvent(eng.getPointerX(), eng.getPointerY(), scrollBtn, true, false);
                            eng.injectPointerEvent(eng.getPointerX(), eng.getPointerY(), scrollBtn, false, false);
                        }
                    } else {
                        int nx = Math.round(eng.getPointerX() + dxPx * 1.4f);
                        int ny = Math.round(eng.getPointerY() + dyPx * 1.4f);
                        eng.injectPointerEvent(nx, ny, 0, false, true);
                    }
                    scheduleRender();
                    return true;
                }
                case MotionEvent.ACTION_UP: {
                    long elapsed = System.currentTimeMillis() - downTimeMs;
                    if (!movedSinceDown && elapsed < 280L) {
                        int btn = maxPointerCount >= 2 ? 3 : 1;
                        eng.injectPointerEvent(eng.getPointerX(), eng.getPointerY(), btn, true, false);
                        eng.injectPointerEvent(eng.getPointerX(), eng.getPointerY(), btn, false, false);
                        scheduleRender();
                    }
                    return true;
                }
                default:
                    return true;
            }
        }
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        X11ServerEngine eng = engine;
        if (eng == null) return super.onGenericMotionEvent(event);
        if (event.getActionMasked() == MotionEvent.ACTION_HOVER_MOVE) {
            int dx = surfaceXToDisplayX(event.getX());
            int dy = surfaceYToDisplayY(event.getY());
            eng.injectPointerEvent(dx, dy, 0, false, true);
            scheduleRender();
            return true;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_SCROLL) {
            float vScroll = event.getAxisValue(MotionEvent.AXIS_VSCROLL);
            if (vScroll != 0f) {
                int btn = vScroll > 0f ? 4 : 5;
                eng.injectPointerEvent(eng.getPointerX(), eng.getPointerY(), btn, true, false);
                eng.injectPointerEvent(eng.getPointerX(), eng.getPointerY(), btn, false, false);
                return true;
            }
        }
        return super.onGenericMotionEvent(event);
    }

    @Override
    public boolean onCheckIsTextEditor() {
        return true;
    }

    @Override
    public InputConnection onCreateInputConnection(EditorInfo outAttrs) {
        outAttrs.inputType = InputType.TYPE_NULL;
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN | EditorInfo.IME_FLAG_NO_EXTRACT_UI;
        return new BaseInputConnection(this, false) {
            @Override
            public boolean commitText(CharSequence text, int newCursorPosition) {
                sendText(text);
                return true;
            }

            @Override
            public boolean deleteSurroundingText(int beforeLength, int afterLength) {
                X11ServerEngine eng = engine;
                if (eng != null) {
                    for (int i = 0; i < Math.max(1, beforeLength); i++) {
                        eng.injectKeySymTap(X11KeySymMapper.XK_BackSpace, false);
                    }
                }
                return true;
            }

            @Override
            public boolean sendKeyEvent(KeyEvent event) {
                return handleAndroidKeyEvent(event);
            }
        };
    }

    public void sendText(@Nullable CharSequence text) {
        X11ServerEngine eng = engine;
        if (eng == null || text == null) return;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '\n') {
                eng.injectKeySymTap(X11KeySymMapper.XK_Return, false);
            } else if (ch == '\t') {
                eng.injectKeySymTap(X11KeySymMapper.XK_Tab, false);
            } else if (ch >= 32 && ch <= 126) {
                boolean needsShift = Character.isUpperCase(ch) || "!@#$%^&*()_+{}|:\"<>?~".indexOf(ch) >= 0;
                eng.injectKeySymTap(ch, needsShift);
            }
        }
    }

    @SuppressWarnings("deprecation")
    @Nullable
    private static String extractLegacyMultipleChars(@NonNull KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_MULTIPLE) {
            return event.getCharacters();
        }
        return null;
    }

    public boolean handleAndroidKeyEvent(KeyEvent event) {
        X11ServerEngine eng = engine;
        if (eng == null) return false;
        String multiChars = extractLegacyMultipleChars(event);
        if (multiChars != null) {
            sendText(multiChars);
            return true;
        }
        int action = event.getAction();
        if (action != KeyEvent.ACTION_DOWN && action != KeyEvent.ACTION_UP) return false;
        boolean down = action == KeyEvent.ACTION_DOWN;
        int unicode = event.getUnicodeChar();
        int xkc = X11KeySymMapper.xKeyCodeFromAndroid(event.getKeyCode(), unicode);
        if (xkc <= 0) return false;
        int modMask = 0;
        if (xkc == 144) modMask = 1;
        else if (xkc == 145) modMask = 4;
        else if (xkc == 146) modMask = 8;
        else if (xkc == 147) modMask = 64;
        eng.injectKeyEvent(xkc, down, modMask);
        return true;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) return super.onKeyDown(keyCode, event);
        return handleAndroidKeyEvent(event) || super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) return super.onKeyUp(keyCode, event);
        return handleAndroidKeyEvent(event) || super.onKeyUp(keyCode, event);
    }

    @Override
    public void surfaceCreated(@NonNull SurfaceHolder holder) {
        surfaceReady = true;
        scheduleRender();
    }

    @Override
    public void surfaceChanged(@NonNull SurfaceHolder holder, int format, int width, int height) {
        surfaceReady = true;
        X11ServerEngine eng = engine;
        if (autoFitDisplaySize && eng != null && width >= 320 && height >= 240) {
            eng.setScreenSize(width, height);
        }
        scheduleRender();
    }

    @Override
    public void surfaceDestroyed(@NonNull SurfaceHolder holder) {
        surfaceReady = false;
        mainHandler.removeCallbacks(renderRunnable);
        frameScheduled.set(false);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (engine != null) {
            engine.removeListener(this);
        }
        mainHandler.removeCallbacks(renderRunnable);
        frameScheduled.set(false);
    }

    @Override
    public void onFrameDirty(int displayNumber) {
        scheduleRender();
    }

    @Override
    public void onDisplayStateChanged(X11ProtocolTypes.DisplaySnapshot snapshot, boolean newlyMappedWindow) {
        scheduleRender();
    }
}
