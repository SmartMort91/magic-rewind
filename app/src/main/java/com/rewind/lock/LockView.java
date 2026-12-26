package com.rewind.lock;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import java.io.File;
import java.util.Collections;

/** Draws the fake lock screen and watches for the hidden exit hold. */
final class LockView extends View {
    // All positions are in pixels of the original 1080x2340 screenshot
    private static final float W = 1080, H = 2340;
    private static final long EXIT_HOLD_MS = 3000;

    private final Bitmap background;
    private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final ClockArt art = new ClockArt();
    private final Rect full = new Rect();
    private final Runnable exit;
    private final Runnable update;
    private final Runnable settings;
    private String text = "", from = "";
    private long startedAt, duration;
    private int style;
    private boolean forward;
    private final Paint icon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Status status;
    private String statusKey = "";
    private float downX, downY;
    private static final long DOUBLE_TAP_MS = 450;
    private boolean dark;          // pretending the screen is off
    private long lastTap;
    private static final long FADE_MS = 350;   // the screen coming on
    private long wokeAt;
    private Runnable darkChanged;
    private final Bitmap carrier, glyphLeft, glyphRight;
    private Bitmap wallpaper, left, right;
    private boolean live = true;   // false for the small preview in settings

    LockView(Context context, Runnable exit, Runnable update, Runnable settings) {
        super(context);
        this.exit = exit;
        this.update = update;
        this.settings = settings;
        background = resource(R.drawable.bg);
        carrier = resource(R.drawable.carrier);
        glyphLeft = resource(R.drawable.glyph_left);
        glyphRight = resource(R.drawable.glyph_right);
        reload();
        setHapticFeedbackEnabled(false);
        setSoundEffectsEnabled(false);
    }

    boolean dark() {
        return dark;
    }

    void onDarkChanged(Runnable run) {
        darkChanged = run;
    }

    void setDark(boolean on) {
        if (dark == on) return;
        dark = on;
        wokeAt = on ? 0 : SystemClock.uptimeMillis();
        lastTap = 0;
        cancelHolds();
        invalidate();
        if (darkChanged != null) darkChanged.run();
    }

    /**
     * Two quick taps in the bottom right turn the screen black; two quick taps anywhere
     * bring it back.
     */
    private void tap(float x, float y) {
        if (!dark && !(x > getWidth() * 0.70f && y > getHeight() * 0.85f)) {
            lastTap = 0;
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (lastTap != 0 && now - lastTap < DOUBLE_TAP_MS) {
            setDark(!dark);
        } else {
            lastTap = now;
        }
    }

    /** A look-only copy for the settings screen: no hidden holds. */
    static LockView preview(Context context) {
        LockView v = new LockView(context, null, null, null);
        v.live = false;
        return v;
    }

    /** Picks up changed settings and images. */
    void reload() {
        SharedPreferences prefs = getContext().getSharedPreferences("trick", Context.MODE_PRIVATE);
        Look look = Look.load(prefs);
        art.setLook(getContext(), look);
        wallpaper = file(Look.WALLPAPER);
        left = file(Look.LEFT);
        right = file(Look.RIGHT);
        invalidate();
    }

    private Bitmap resource(int id) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        return BitmapFactory.decodeResource(getResources(), id, o);
    }

    private Bitmap file(String name) {
        File f = new File(getContext().getFilesDir(), name);
        return f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null;
    }

    /** Screenshot coordinates of the clock's middle, for dragging it. */
    float[] clockSize() {
        return new float[] {art.width(text.isEmpty() ? "10.09" : text), art.height()};
    }

    private void drawWallpaper(Canvas c) {
        full.set(0, 0, getWidth(), getHeight());
        if (wallpaper == null) {
            c.drawBitmap(background, null, full, bitmapPaint);
        } else {
            // fill the screen, cropping whatever sticks out
            float k = Math.max(getWidth() / (float) wallpaper.getWidth(),
                    getHeight() / (float) wallpaper.getHeight());
            int w = Math.round(getWidth() / k), h = Math.round(getHeight() / k);
            int x = (wallpaper.getWidth() - w) / 2, y = (wallpaper.getHeight() - h) / 2;
            c.drawBitmap(wallpaper, new Rect(x, y, x + w, y + h), full, bitmapPaint);
        }
    }

    /** The parts of the lock screen that sit on top of the wallpaper. */
    private void drawFurniture(Canvas c) {
        if (wallpaper != null) {
            c.drawBitmap(carrier, 50, 25, bitmapPaint);
            icon.setStyle(Paint.Style.FILL);
            icon.setColor(0x40FFFFFF);
            c.drawRoundRect(281, 2318, 799, 2360, 21, 21, icon);
        }
        drawButton(c, 81, left, glyphLeft);
        drawButton(c, 867, right, glyphRight);
    }

    private void drawButton(Canvas c, float x, Bitmap custom, Bitmap glyph) {
        // With the original wallpaper and icon, the picture already has the button
        if (custom == null && wallpaper == null) return;
        RectF box = new RectF(x, 2118, x + 132, 2250);
        icon.setStyle(Paint.Style.FILL);
        icon.setColor(0xFF131313);
        c.drawRoundRect(box, 46, 46, icon);
        if (custom == null) {
            c.drawBitmap(glyph, x, 2118, bitmapPaint);
            return;
        }
        Path round = new Path();
        round.addRoundRect(box, 46, 46, Path.Direction.CW);
        c.save();
        c.clipPath(round);
        float k = Math.max(132f / custom.getWidth(), 132f / custom.getHeight());
        float w = custom.getWidth() * k, h = custom.getHeight() * k;
        c.drawBitmap(custom, null, new RectF(x + 66 - w / 2, 2184 - h / 2,
                x + 66 + w / 2, 2184 + h / 2), bitmapPaint);
        c.restore();
    }

    void setTime(String time) {
        if (time.equals(text)) return;
        animateTo(time, 0, 0, false);
    }

    void animateTo(String time, int style, long ms, boolean forward) {
        this.forward = forward;
        from = ms > 0 && !text.isEmpty() ? text : time;
        text = time;
        this.style = style;
        duration = ms;
        startedAt = SystemClock.uptimeMillis();
        invalidate();
    }

    void setStatus(Status s) {
        status = s;
        if (s.key().equals(statusKey)) return;
        statusKey = s.key();
        invalidate();
    }

    private static final int LIT = 0xFFF0F0F0, DIM = 0x61FFFFFF;

    private void drawStatus(Canvas c) {
        if (status == null) return;

        if (status.wifiBars > 0) {
            icon.setStyle(Paint.Style.FILL);
            icon.setColor(LIT);
            c.drawCircle(875.5f, 58.8f, 3.3f, icon);
            icon.setStyle(Paint.Style.STROKE);
            icon.setStrokeWidth(3.9f);
            icon.setStrokeCap(Paint.Cap.ROUND);
            float[] radius = {9f, 16.8f, 24f};
            float[] sweep = {100, 100, 87};   // outer arc stops short of the badge
            for (int i = 0; i < 3; i++) {
                float r = radius[i];
                icon.setColor(status.wifiBars >= i + 2 ? LIT : DIM);
                c.drawArc(new RectF(875.5f - r, 58.8f - r, 875.5f + r, 58.8f + r),
                        220, sweep[i], false, icon);
            }
            boolean wide = status.wifiBadge.length() > 1;   // "6E" sits further right
            label(c, status.wifiBadge, wide ? 892 : 898.5f, 47, wide ? 16 : 20,
                    wide ? Paint.Align.LEFT : Paint.Align.CENTER, LIT, Typeface.BOLD);
        } else {
            drawData(c, status.data);
        }

        icon.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 5; i++) {
            float x = 916.5f + 7 * i;
            icon.setColor(i < status.cellBars ? LIT : DIM);
            c.drawRoundRect(x - 2.5f, 57 - 6 * i, x + 2.5f, 66, 2.5f, 2.5f, icon);
        }

        icon.setColor(0xFF8A8A8A);
        c.drawRoundRect(960, 31, 1024, 67, 18, 18, icon);
        icon.setColor(status.charging ? 0xFF4CD964
                : status.battery <= 15 ? 0xFFFF453A : 0xFFFFFFFF);
        c.save();
        c.clipRect(960, 31, 960 + 64 * status.battery / 100f, 67);
        c.drawRoundRect(960, 31, 1024, 67, 18, 18, icon);
        c.restore();
        label(c, String.valueOf(status.battery), 992, 59, 28.5f,
                Paint.Align.CENTER, 0xFF505054, Typeface.NORMAL);
    }

    /** Mobile data badge, sized from a Samsung status bar screenshot. */
    private void drawData(Canvas c, String data) {
        if (data.equals("5G UW")) {
            fit(c, "5G", 849.5f, 37, 888, 62);
            fit(c, "U", 893, 37, 903.5f, 48.8f);
            fit(c, "W", 892, 50.8f, 904.5f, 62);
        } else if (data.equals("5G")) {
            fit(c, "5G", 866, 37, 904.5f, 62);
        } else if (data.equals("LTE")) {
            draw4gLte(c);
        }
    }

    /** Verizon's 4G LTE badge, traced in tenths of a screenshot pixel. */
    private void draw4gLte(Canvas c) {
        float[] four = {65,140, 120,140, 120,245, 210,245, 210,140, 262,140, 262,350,
                210,350, 210,295, 80,295, 65,280};
        float[] g = {280,155, 295,140, 478,140, 492,155, 492,195, 440,195, 440,183,
                333,183, 333,307, 440,307, 440,272, 388,272, 388,237, 492,237,
                492,335, 478,350, 295,350, 280,335};
        polygon(c, four);
        polygon(c, g);
        c.save();
        c.rotate(-90, 894.5f, 49.5f);   // "LTE" reads bottom to top
        fit(c, "LTE", 884, 45, 905, 54);
        c.restore();
    }

    private void polygon(Canvas c, float[] points) {
        Path p = new Path();
        for (int i = 0; i < points.length; i += 2) {
            float x = 839 + points[i] / 10f, y = 25 + points[i + 1] / 10f;
            if (i == 0) p.moveTo(x, y);
            else p.lineTo(x, y);
        }
        p.close();
        icon.setStyle(Paint.Style.FILL);
        icon.setColor(LIT);
        c.drawPath(p, icon);
    }

    /** Draws text stretched to exactly fill a box, whatever the font metrics. */
    private void fit(Canvas c, String s, float left, float top, float right, float bottom) {
        icon.setStyle(Paint.Style.FILL);
        icon.setColor(LIT);
        icon.setTextSize(100);
        icon.setTextAlign(Paint.Align.LEFT);
        icon.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        Path p = new Path();
        icon.getTextPath(s, 0, s.length(), 0, 0, p);
        RectF from = new RectF();
        p.computeBounds(from, true);
        Matrix m = new Matrix();
        m.setRectToRect(from, new RectF(left, top, right, bottom), Matrix.ScaleToFit.FILL);
        p.transform(m);
        c.drawPath(p, icon);
    }

    private void label(Canvas c, String s, float x, float y, float size,
                       Paint.Align align, int color, int style) {
        icon.setStyle(Paint.Style.FILL);
        icon.setColor(color);
        icon.setTextSize(size);
        icon.setTextAlign(align);
        icon.setTypeface(Typeface.create(Typeface.create("sans-serif-medium", Typeface.NORMAL), style));
        c.drawText(s, x, y, icon);
    }

    @Override
    protected void onDraw(Canvas c) {
        if (dark) {
            c.drawColor(0xFF000000);
            return;
        }
        drawWallpaper(c);
        c.scale(getWidth() / W, getHeight() / H);
        drawFurniture(c);
        float p = duration <= 0 ? 1
                : Math.min(1f, (SystemClock.uptimeMillis() - startedAt) / (float) duration);
        art.draw(c, from, text, p, style, forward);
        if (p < 1) postInvalidateOnAnimation();
        drawStatus(c);
        long awake = SystemClock.uptimeMillis() - wokeAt;
        if (wokeAt != 0 && awake < FADE_MS) {
            float left = 1 - awake / (float) FADE_MS;
            c.drawColor(Math.round(255 * left * left) << 24);   // black, thinning out
            postInvalidateOnAnimation();
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (!live) return;
        // Stops side swipes from acting as "back"
        setSystemGestureExclusionRects(Collections.singletonList(new Rect(0, 0, r - l, b - t)));
    }

    /** Every touch is swallowed. Only a still 3 second hold works: top left exits, top right updates,
     *  bottom left opens settings. Double taps fake the screen turning off. */
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!live) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                cancelHolds();
                tap(downX, downY);
                if (dark) break;
                if (downY < getHeight() * 0.11f) {
                    if (downX < getWidth() * 0.28f) postDelayed(exit, EXIT_HOLD_MS);
                    else if (downX > getWidth() * 0.72f) postDelayed(update, EXIT_HOLD_MS);
                } else if (downY > getHeight() * 0.88f && downX < getWidth() * 0.28f) {
                    postDelayed(settings, EXIT_HOLD_MS);
                }
                break;
            case MotionEvent.ACTION_MOVE:
                float slop = getWidth() * 0.06f;
                if (Math.hypot(e.getX() - downX, e.getY() - downY) > slop) cancelHolds();
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                cancelHolds();
                break;
        }
        return true;
    }

    private void cancelHolds() {
        removeCallbacks(exit);
        removeCallbacks(update);
        removeCallbacks(settings);
    }
}
