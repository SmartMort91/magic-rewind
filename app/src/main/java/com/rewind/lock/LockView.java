package com.rewind.lock;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import java.util.Collections;

/** Draws the fake lock screen and watches for the hidden exit hold. */
final class LockView extends View {
    // All positions are in pixels of the original 1080x2340 screenshot
    private static final float W = 1080, H = 2340;
    private static final long EXIT_HOLD_MS = 3000;

    private final Bitmap background;
    private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path[] glyphs = new Path[11];
    private final Path clock = new Path();
    private final Rect full = new Rect();
    private final Runnable exit;
    private final Runnable update;
    private String text = "";
    private final Paint icon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Status status;
    private String statusKey = "";
    private float downX, downY;

    LockView(Context context, Runnable exit, Runnable update) {
        super(context);
        this.exit = exit;
        this.update = update;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        background = BitmapFactory.decodeResource(getResources(), R.drawable.bg, o);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(3.1f);
        line.setStrokeJoin(Paint.Join.MITER);
        line.setColor(Color.WHITE);
        for (int i = 0; i < glyphs.length; i++) glyphs[i] = Glyphs.path(i);
        setHapticFeedbackEnabled(false);
        setSoundEffectsEnabled(false);
    }

    void setTime(String time) {
        if (time.equals(text)) return;
        text = time;
        buildClock();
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

    private void buildClock() {
        clock.reset();
        float x = 135;          // left edge of the first digit
        char prev = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            int g = ch == '.' ? 10 : ch - '0';
            if (prev != 0) {
                if (ch == '.') x += 62;
                else if (prev == '.') x += 83;
                else if (ch == '1') x += 59;
                else x += 64;
            }
            Matrix m = new Matrix();
            m.setScale(0.25f, 0.25f);
            m.postTranslate(80 + x / 4f, 320 + 104 / 4f);
            clock.addPath(glyphs[g], m);
            x += Glyphs.WIDTH[g];
            prev = ch;
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        full.set(0, 0, getWidth(), getHeight());
        c.drawBitmap(background, null, full, bitmapPaint);
        c.scale(getWidth() / W, getHeight() / H);
        drawClock(c, 46, 77);   // faint echo
        drawClock(c, 23, 102);  // brighter echo
        drawClock(c, 0, 255);   // the time
        drawStatus(c);
    }

    private void drawClock(Canvas c, float down, int alpha) {
        line.setAlpha(alpha);
        c.save();
        c.translate(0, down);
        c.drawPath(clock, line);
        c.restore();
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        // Stops side swipes from acting as "back"
        setSystemGestureExclusionRects(Collections.singletonList(new Rect(0, 0, r - l, b - t)));
    }

    /** Every touch is swallowed. Only a still 3 second hold works: top left exits, top right updates. */
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                cancelHolds();
                if (downY < getHeight() * 0.11f) {
                    if (downX < getWidth() * 0.28f) postDelayed(exit, EXIT_HOLD_MS);
                    else if (downX > getWidth() * 0.72f) postDelayed(update, EXIT_HOLD_MS);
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
    }
}
