package com.rewind.lock;

import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.Rect;
import android.graphics.Typeface;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Draws the outlined clock, including the change-of-minute animations. */
final class ClockArt {
    static final String[] NAMES = {"Classic", "Morph", "Shatter", "Roll", "Flip", "Glitch", "Vortex"};
    private static final int CLASSIC = 0, MORPH = 1, SHATTER = 2, ROLL = 3, FLIP = 4, GLITCH = 5;
    private static final int N = 72;          // points per outline
    private static final int SHARD = 6;       // points per broken piece

    private static final class Piece {
        final Path path;
        final float alpha;
        final boolean open;   // a loose line that must never be filled
        Piece(Path path, float alpha) {
            this(path, alpha, false);
        }
        Piece(Path path, float alpha, boolean open) {
            this.path = path;
            this.alpha = alpha;
            this.open = open;
        }
    }

    private final Path[] glyphs = new Path[11];
    private final List<List<float[]>> outlines = new ArrayList<>();
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Piece> pieces = new ArrayList<>();

    private final float[] widths = new float[11];
    private Look look;
    private int font = -1;
    private Typeface face;

    ClockArt() {
        line.setStrokeJoin(Paint.Join.MITER);
    }

    /** face is null for the original outlines. */
    void setLook(Look look, Typeface face) {
        this.look = look;
        if (look.font == font && face == this.face && look.font != Look.MY_FONT) return;
        font = look.font;
        this.face = face;
        outlines.clear();
        for (int i = 0; i < glyphs.length; i++) {
            if (face == null) {
                glyphs[i] = Glyphs.path(i);
                widths[i] = Glyphs.WIDTH[i];
            } else {
                fromFont(i, face);
            }
            outlines.add(sample(glyphs[i]));
        }
    }

    /** Scales a font's character so its digits are as tall as the original ones. */
    private void fromFont(int i, Typeface face) {
        Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        text.setTypeface(face);
        text.setTextSize(1000);
        Rect zero = new Rect();
        text.getTextBounds("0", 0, 1, zero);
        float k = 349f / Math.max(1, zero.height());
        String ch = i == 10 ? "." : String.valueOf(i);
        Path path = new Path();
        text.getTextPath(ch, 0, 1, 0, 0, path);
        path.op(new Path(), Path.Op.UNION);   // removes overlaps inside the letter
        android.graphics.RectF b = new android.graphics.RectF();
        path.computeBounds(b, true);
        Matrix m = new Matrix();
        m.setScale(k, k);
        m.postTranslate(-b.left * k, 349);
        path.transform(m);
        glyphs[i] = path;
        widths[i] = b.width() * k;
    }

    /** Size of the clock in screenshot pixels, for dragging. */
    float width(String text) {
        float[] left = layout(text);
        int last = text.length() - 1;
        return (left[last] + widths[index(text.charAt(last))] - 135) / 4f * look.size;
    }

    float height() {
        return 87 * look.size;
    }

    /** p runs from 0 (showing "from") to 1 (showing "to"). */
    void draw(Canvas c, String from, String to, float p, int style, boolean forward) {
        int way = forward ? -1 : 1;
        pieces.clear();
        if (to.isEmpty()) return;        float[] a = layout(from), b = layout(to);
        for (int i = 0; i < to.length(); i++) {
            int old = index(from.charAt(i)), now = index(to.charAt(i));
            float x = a[i] + (b[i] - a[i]) * p;
            if (p >= 1 || old == now || style == CLASSIC) {
                whole(now, p >= 1 ? b[i] : x, 0, 1, 1, 0, 1);
                continue;
            }
            switch (style) {
                case MORPH:
                    morph(old, now, x, ease(p));
                    break;
                case SHATTER:
                    shatter(old, a[i], p, i);
                    if (p > 0.4f) whole(now, b[i], 0, 1, 1, 0, (p - 0.4f) / 0.6f);
                    break;
                case ROLL:
                    whole(old, x, way * ease(p) * 115, 1, 1, 0, 1 - ease(p));
                    whole(now, x, way * (ease(p) - 1) * 115, 1, 1, 0, ease(p));
                    break;
                case FLIP:
                    if (p < 0.5f) whole(old, x, 0, 1, 1 - p * 2, 0, 1);
                    else whole(now, x, 0, 1, p * 2 - 1, 0, 1);
                    break;
                case GLITCH:
                    glitch(p < 0.5f ? old : now, x, p, i);
                    break;
                default:   // vortex: anticlockwise going back, clockwise going forward
                    float e = ease(p);
                    whole(old, x, 0, 1 - e, 1 - e, way * -270 * e, 1 - e);
                    whole(now, x, 0, e, e, way * 270 * (1 - e), e);
            }
        }
        c.save();
        c.translate(look.x, look.y);
        c.scale(look.size, look.size);
        c.translate(-Look.DEFAULT_X, -Look.DEFAULT_Y);
        if (look.echo) {
            paint(c, 46, 77);    // faint echo
            paint(c, 23, 102);   // brighter echo
        }
        paint(c, 0, 255);        // the time
        c.restore();
    }

    private void paint(Canvas c, float down, int alpha) {
        c.save();
        c.translate(0, down);
        line.setColor(look.color);
        line.setStrokeWidth(look.thickness);
        for (Piece piece : pieces) {
            line.setStyle(look.style == 1 && !piece.open ? Paint.Style.FILL : Paint.Style.STROKE);
            if (look.style == 2 && down == 0) line.setShadowLayer(18, 0, 0, look.color);
            else line.clearShadowLayer();
            line.setAlpha(Math.round(alpha * Math.max(0, Math.min(1, piece.alpha))));
            c.drawPath(piece.path, line);
        }
        c.restore();
    }

    private static int index(char ch) {
        return ch == '.' ? 10 : ch - '0';
    }

    private static float ease(float p) {
        return p * p * (3 - 2 * p);
    }

    /** Left edge of every character, matching the screenshot's spacing. */
    private float[] layout(String text) {
        float[] left = new float[text.length()];
        float x = 135;
        char prev = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (prev != 0) {
                if (face != null) x += 48;
                else if (ch == '.') x += 62;
                else if (prev == '.') x += 83;
                else if (ch == '1') x += 59;
                else x += 64;
            }
            left[i] = x;
            x += widths[index(ch)];
            prev = ch;
        }
        return left;
    }

    /** Glyph units (quarter pixels) to screenshot pixels. */
    private static Matrix place(float x) {
        Matrix m = new Matrix();
        m.setScale(0.25f, 0.25f);
        m.postTranslate(80 + x / 4f, 320 + 104 / 4f);
        return m;
    }

    private float centerX(int g, float x) {
        return 80 + (x + widths[g] / 2) / 4f;
    }

    private static final float CENTER_Y = 320 + (104 + 174.5f) / 4f;

    private void whole(int g, float x, float dy, float sx, float sy, float turn, float alpha) {
        Matrix m = place(x);
        m.postScale(sx, sy, centerX(g, x), CENTER_Y);
        m.postRotate(turn, centerX(g, x), CENTER_Y);
        m.postTranslate(0, dy);
        Path path = new Path();
        glyphs[g].transform(m, path);
        path.setFillType(Path.FillType.EVEN_ODD);
        pieces.add(new Piece(path, alpha));
    }

    private void morph(int old, int now, float x, float p) {
        List<float[]> from = outlines.get(old), to = outlines.get(now);
        Path path = new Path();
        for (int k = 0; k < Math.max(from.size(), to.size()); k++) {
            // A missing outline grows out of, or shrinks into, the middle of the other one
            float[] a = k < from.size() ? from.get(k) : middle(to.get(k));
            float[] b = k < to.size() ? to.get(k) : middle(from.get(k));
            int shift = bestShift(a, b);
            for (int i = 0; i < N; i++) {
                int j = (i + shift) % N;
                float px = a[2 * i] + (b[2 * j] - a[2 * i]) * p;
                float py = a[2 * i + 1] + (b[2 * j + 1] - a[2 * i + 1]) * p;
                if (i == 0) path.moveTo(px, py);
                else path.lineTo(px, py);
            }
            path.close();
        }
        path.transform(place(x));
        path.setFillType(Path.FillType.EVEN_ODD);
        pieces.add(new Piece(path, 1));
    }

    /** A solid piece: the part of a character inside one rectangle. */
    private Path cut(int g, float left, float top, float right, float bottom) {
        Path cell = new Path();
        cell.addRect(left, top, right, bottom, Path.Direction.CW);
        Path part = new Path(glyphs[g]);
        part.setFillType(Path.FillType.EVEN_ODD);
        part.op(cell, Path.Op.INTERSECT);
        return part;
    }

    private void shatterSolid(int g, float x, float p, int slot) {
        Random random = new Random(31L * slot + g);
        float w = widths[g] / 3, h = 400 / 5f;
        for (int col = 0; col < 3; col++) {
            for (int row = 0; row < 5; row++) {
                float left = col * w, top = row * h - 20;
                Path path = cut(g, left, top, left + w, top + h);
                if (path.isEmpty()) continue;
                path.transform(place(x));
                float cx = 80 + (x + left + w / 2) / 4f;
                float cy = 320 + (104 + top + h / 2) / 4f;
                float vx = (cx - centerX(g, x)) * 3 + random.nextFloat() * 120 - 60;
                float vy = (cy - CENTER_Y) * 2 - random.nextFloat() * 90;
                Matrix m = new Matrix();
                m.setRotate((random.nextFloat() * 500 - 250) * p, cx, cy);
                m.postTranslate(vx * p, vy * p + 260 * p * p);
                path.transform(m);
                pieces.add(new Piece(path, 1 - p));
            }
        }
    }

    private void glitchSolid(int g, float x, float p, int slot) {
        float strength = (float) Math.sin(Math.PI * p);
        long frame = (long) (p * 12);
        for (int band = -1; band < 6; band++) {
            Path path = cut(g, -50, band * 70, widths[g] + 50, (band + 1) * 70);
            if (path.isEmpty()) continue;
            path.transform(place(x));
            Random random = new Random(frame * 997 + band * 31L + slot);
            path.offset((random.nextFloat() * 50 - 25) * strength, 0);
            pieces.add(new Piece(path, random.nextFloat() < 0.15f * strength ? 0.2f : 1));
        }
    }

    private void shatter(int g, float x, float p, int slot) {
        if (look.style == 1) {
            shatterSolid(g, x, p, slot);
            return;
        }
        Random random = new Random(31L * slot + g);
        for (float[] o : outlines.get(g)) {
            for (int start = 0; start < N; start += SHARD) {
                Path path = chunk(o, start);
                path.transform(place(x));
                int mid = (start + SHARD / 2) % N;
                float cx = 80 + (x + o[2 * mid]) / 4f;
                float cy = 320 + (104 + o[2 * mid + 1]) / 4f;
                float vx = (cx - centerX(g, x)) * 3 + random.nextFloat() * 120 - 60;
                float vy = (cy - CENTER_Y) * 2 - random.nextFloat() * 90;
                Matrix m = new Matrix();
                m.setRotate((random.nextFloat() * 500 - 250) * p, cx, cy);
                m.postTranslate(vx * p, vy * p + 260 * p * p);
                path.transform(m);
                pieces.add(new Piece(path, 1 - p, true));
            }
        }
    }

    private void glitch(int g, float x, float p, int slot) {
        if (look.style == 1) {
            glitchSolid(g, x, p, slot);
            return;
        }
        float strength = (float) Math.sin(Math.PI * p);
        long frame = (long) (p * 12);
        for (float[] o : outlines.get(g)) {
            for (int start = 0; start < N; start += SHARD) {
                Path path = chunk(o, start);
                path.transform(place(x));
                int band = (int) (o[2 * start + 1] / 70);
                Random random = new Random(frame * 997 + band * 31L + slot);
                path.offset((random.nextFloat() * 50 - 25) * strength, 0);
                pieces.add(new Piece(path, random.nextFloat() < 0.15f * strength ? 0.2f : 1, true));
            }
        }
    }

    private static Path chunk(float[] o, int start) {
        Path path = new Path();
        path.moveTo(o[2 * start], o[2 * start + 1]);
        for (int i = 1; i <= SHARD; i++) {
            int j = (start + i) % N;
            path.lineTo(o[2 * j], o[2 * j + 1]);
        }
        return path;
    }

    private static List<float[]> sample(Path path) {
        List<float[]> result = new ArrayList<>();
        PathMeasure measure = new PathMeasure(path, false);
        float[] point = new float[2];
        do {
            float length = measure.getLength();
            if (length <= 0) continue;
            float[] o = new float[2 * N];
            for (int i = 0; i < N; i++) {
                measure.getPosTan(length * i / N, point, null);
                o[2 * i] = point[0];
                o[2 * i + 1] = point[1];
            }
            clockwise(o);
            result.add(o);
        } while (measure.nextContour());
        return result;
    }

    /** Same winding for every outline, so morphs don't twist inside out. */
    private static void clockwise(float[] o) {
        float area = 0;
        for (int i = 0; i < N; i++) {
            int j = (i + 1) % N;
            area += o[2 * i] * o[2 * j + 1] - o[2 * j] * o[2 * i + 1];
        }
        if (area >= 0) return;
        for (int i = 0, j = N - 1; i < j; i++, j--) {
            float x = o[2 * i], y = o[2 * i + 1];
            o[2 * i] = o[2 * j];
            o[2 * i + 1] = o[2 * j + 1];
            o[2 * j] = x;
            o[2 * j + 1] = y;
        }
    }

    private static float[] middle(float[] o) {
        float x = 0, y = 0;
        for (int i = 0; i < N; i++) {
            x += o[2 * i];
            y += o[2 * i + 1];
        }
        float[] m = new float[2 * N];
        for (int i = 0; i < N; i++) {
            m[2 * i] = x / N;
            m[2 * i + 1] = y / N;
        }
        return m;
    }

    /** Which starting point makes the two outlines travel the least. */
    private static int bestShift(float[] a, float[] b) {
        int best = 0;
        float least = Float.MAX_VALUE;
        for (int s = 0; s < N; s++) {
            float total = 0;
            for (int i = 0; i < N; i += 3) {
                int j = (i + s) % N;
                float dx = a[2 * i] - b[2 * j], dy = a[2 * i + 1] - b[2 * j + 1];
                total += dx * dx + dy * dy;
            }
            if (total < least) {
                least = total;
                best = s;
            }
        }
        return best;
    }
}
