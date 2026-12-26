package com.rewind.lock;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Draws every clock face, including the change-of-minute animations. */
final class ClockArt {
    static final String[] NAMES = {"Classic", "Morph", "Shatter", "Roll", "Flip", "Glitch", "Vortex"};
    static final String[] FACES = {"Classic", "Stacked", "Duo", "Sliced", "Bubble", "Glass",
            "Minimal", "Numbers", "Roman", "Alarm", "Prism"};
    static final int STACKED = 1, DUO = 2, SLICED = 3, BUBBLE = 4, GLASS = 5, MINIMAL = 6,
            NUMBERS = 7, ROMAN = 8, ALARM = 9, PRISM = 10;
    private static final int CLASSIC = 0, MORPH = 1, SHATTER = 2, ROLL = 3, FLIP = 4, GLITCH = 5;
    private static final int N = 72;          // points per outline
    private static final int SHARD = 6;       // points per broken piece
    private static final float DIGIT = 87.25f;   // digit height in screenshot pixels at 100%
    private static final float RADIUS = 270;     // analog dial at 100%

    private static final class Piece {
        final Path path;
        final float alpha;
        final boolean open;   // a loose line that must never be filled
        int slot;             // which character it belongs to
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
    private final float[] widths = new float[11];
    private final List<List<float[]>> outlines = new ArrayList<>();
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Piece> pieces = new ArrayList<>();
    private Look look;
    private String glyphKey = "";
    private boolean traced, filled;

    ClockArt() {
        line.setStrokeJoin(Paint.Join.MITER);
    }

    private static boolean analog(int face) {
        return face >= MINIMAL;
    }

    void setLook(Context context, Look look) {
        this.look = look;
        filled = look.style == 1 || (look.face >= DUO && look.face <= GLASS);
        if (analog(look.face)) return;
        boolean round = look.face == SLICED || look.face == BUBBLE;
        Typeface face = round ? null : Look.face(context, look.font);
        if (face == null && look.face == DUO) face = Typeface.create("sans-serif-black", Typeface.NORMAL);
        if (face == null && look.face == GLASS) face = Typeface.create("sans-serif-condensed", Typeface.NORMAL);
        String key = round ? "round" : face == null ? "traced"
                : look.face + " " + look.font + " " + (look.font == Look.MY_FONT ? System.nanoTime() : 0);
        if (key.equals(glyphKey)) return;
        glyphKey = key;
        traced = !round && face == null;
        outlines.clear();
        for (int i = 0; i < glyphs.length; i++) {
            if (round) {
                normalise(i, rounded(i));
            } else if (face == null) {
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
        Matrix m = new Matrix();
        m.setScale(k, k);
        m.postTranslate(0, 349);
        path.transform(m);
        normalise(i, path);
    }

    /** Moves a character to start at x = 0 and records its width. */
    private void normalise(int i, Path path) {
        RectF b = new RectF();
        path.computeBounds(b, true);
        path.offset(-b.left, 0);
        glyphs[i] = path;
        widths[i] = b.width();
    }

    /** Thick rounded digits, built from centre lines. Same 349 unit height. */
    private static Path rounded(int d) {
        Path p = new Path();
        switch (d) {
            case 0: p.addRoundRect(33, 33, 217, 316, 92, 92, Path.Direction.CW); break;
            case 1: p.moveTo(50, 90); p.lineTo(135, 33); p.lineTo(135, 316); break;
            case 2: p.moveTo(40, 110); p.cubicTo(40, 8, 215, 8, 215, 110);
                p.cubicTo(215, 170, 140, 210, 40, 316); p.lineTo(220, 316); break;
            case 3: p.moveTo(42, 72); p.cubicTo(80, 8, 210, 18, 210, 102);
                p.cubicTo(210, 148, 170, 170, 112, 170); p.cubicTo(175, 170, 220, 190, 220, 245);
                p.cubicTo(220, 334, 80, 345, 35, 280); break;
            case 4: p.moveTo(175, 316); p.lineTo(175, 33); p.lineTo(33, 236); p.lineTo(235, 236); break;
            case 5: p.moveTo(205, 33); p.lineTo(62, 33); p.lineTo(48, 165);
                p.cubicTo(95, 128, 220, 125, 220, 232); p.cubicTo(220, 335, 80, 345, 35, 285); break;
            case 6: p.addCircle(128, 228, 88, Path.Direction.CW);
                p.moveTo(40, 228); p.cubicTo(40, 150, 95, 75, 172, 33); break;
            case 7: p.moveTo(33, 33); p.lineTo(215, 33); p.lineTo(95, 316); break;
            case 8: p.addCircle(125, 99, 66, Path.Direction.CW);
                p.addCircle(125, 241, 76, Path.Direction.CW); break;
            case 9: Path six = new Path();
                six.addCircle(128, 228, 88, Path.Direction.CW);
                six.moveTo(40, 228); six.cubicTo(40, 150, 95, 75, 172, 33);
                Matrix turn = new Matrix();
                turn.setRotate(180, 128, 174.5f);
                six.transform(turn, p); break;
            default: p.moveTo(33, 316); p.lineTo(33.1f, 316);
        }
        Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeWidth(66);
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setStrokeJoin(Paint.Join.ROUND);
        Path out = new Path();
        pen.getFillPath(p, out);
        out.op(new Path(), Path.Op.UNION);
        return out;
    }

    private boolean stacked() {
        return look.face >= STACKED && look.face <= SLICED;
    }

    private boolean colon() {
        return look.face == BUBBLE || look.face == GLASS;
    }

    private float scaleX() {
        return look.size * (stacked() ? 3 : look.face == BUBBLE ? 2.4f : look.face == GLASS ? 2.9f : 1);
    }

    private float scaleY() {
        return look.face == GLASS ? look.size * 6.4f : scaleX();
    }

    private float gap() {
        return traced ? 64 : 48;
    }

    private float widest() {
        float w = 0;
        for (int i = 0; i < 10; i++) w = Math.max(w, widths[i]);
        return w;
    }

    /** Size of the face in screenshot pixels, used for centring and dragging. */
    float width(String text) {
        if (analog(look.face)) return 2 * RADIUS * look.size;
        if (look.face == 0) {
            float[] left = layout(text);
            int last = text.length() - 1;
            return (left[last] + widths[index(text.charAt(last))] - 135) / 4f * look.size;
        }
        float units = stacked() ? 2 * widest() + gap() : 4 * widest() + widths[10] + 4 * gap();
        return units / 4 * scaleX();
    }

    float height() {
        if (analog(look.face)) return 2 * RADIUS * look.size;
        return (stacked() ? 2 * DIGIT + 12 : DIGIT) * scaleY();
    }

    private float left(String text) {
        return Float.isNaN(look.x) ? 540 - width(text) / 2 : look.x;
    }

    /** p runs from 0 (showing "from") to 1 (showing "to"). */
    void draw(Canvas c, String from, String to, float p, int style, boolean forward) {
        if (to.isEmpty()) return;
        if (analog(look.face)) {
            drawAnalog(c, from, to, p);
            return;
        }
        pieces.clear();
        int way = forward ? -1 : 1;
        boolean trim = colon();
        float[] a = layout(from), b = layout(to);
        for (int i = 0; i < to.length(); i++) {
            if (i == 2 && stacked()) continue;          // no separator between the rows
            int old = index(from.charAt(i)), now = index(to.charAt(i));
            if (i == 0 && trim && now == 0) continue;   // 9:41 rather than 09:41
            int first = pieces.size();
            float x = a[i] + (b[i] - a[i]) * p;
            if (p >= 1 || old == now || style == CLASSIC) {
                whole(now, p >= 1 ? b[i] : x, 0, 1, 1, 0, 1);
            } else {
                animate(style, old, now, a[i], b[i], x, p, i, way);
            }
            if (i == 2 && colon()) {
                // two copies of the dot make the colon
                Piece dot = pieces.remove(pieces.size() - 1);
                for (float up : new float[] {-48, -16}) {
                    Path path = new Path(dot.path);
                    path.offset(0, up);
                    pieces.add(new Piece(path, dot.alpha));
                }
            }
            for (int k = first; k < pieces.size(); k++) {
                Piece piece = pieces.get(k);
                piece.slot = i;
                if (stacked() && i > 2) piece.path.offset(0, DIGIT + 12);
            }
        }
        // place the finished shapes on screen
        Matrix m = new Matrix();
        m.setTranslate(-Look.DEFAULT_X, -Look.DEFAULT_Y);
        m.postScale(scaleX(), scaleY());
        m.postTranslate(left(to), look.y);
        for (Piece piece : pieces) piece.path.transform(m);
        if (look.echo && look.face <= STACKED) {
            paint(c, 46 * scaleY(), 77);    // faint echo
            paint(c, 23 * scaleY(), 102);   // brighter echo
        }
        paint(c, 0, 255);                   // the time
    }

    private void animate(int style, int old, int now, float fromX, float toX, float x,
                         float p, int slot, int way) {
        switch (style) {
            case MORPH:
                morph(old, now, x, ease(p));
                break;
            case SHATTER:
                shatter(old, fromX, p, slot);
                if (p > 0.4f) whole(now, toX, 0, 1, 1, 0, (p - 0.4f) / 0.6f);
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
                glitch(p < 0.5f ? old : now, x, p, slot);
                break;
            default:   // vortex: anticlockwise going back, clockwise going forward
                float e = ease(p);
                whole(old, x, 0, 1 - e, 1 - e, way * -270 * e, 1 - e);
                whole(now, x, 0, e, e, way * 270 * (1 - e), e);
        }
    }

    private void paint(Canvas c, float down, int alpha) {
        boolean glass = look.face == GLASS;
        c.save();
        c.translate(0, down);
        for (Piece piece : pieces) {
            float a = Math.max(0, Math.min(1, piece.alpha));
            int color = look.color;
            if (look.face == DUO && (piece.slot == 1 || piece.slot == 3)) {
                color = look.color == 0xFFFFFFFF ? 0xFFF2C08F : 0xFFFFFFFF;
            }
            line.setColor(color);
            line.setStrokeWidth(look.thickness * look.size);
            line.setStyle(filled && !piece.open ? Paint.Style.FILL : Paint.Style.STROKE);
            if (look.style == 2 && down == 0) line.setShadowLayer(18, 0, 0, color);
            else line.clearShadowLayer();
            line.setAlpha(Math.round((glass ? 130 : alpha) * a));
            c.drawPath(piece.path, line);
            if (glass && !piece.open) {          // bright edge around frosted digits
                line.setStyle(Paint.Style.STROKE);
                line.setStrokeWidth(3);
                line.setAlpha(Math.round(230 * a));
                c.drawPath(piece.path, line);
            }
            if (look.face == SLICED && !piece.open) slice(c, piece.path, a);
        }
        c.restore();
    }

    /** Shades the lower diagonal half of a digit. */
    private void slice(Canvas c, Path path, float alpha) {
        RectF b = new RectF();
        path.computeBounds(b, true);
        Path half = new Path();
        half.moveTo(b.left, b.bottom);
        half.lineTo(b.right, b.top);
        half.lineTo(b.right, b.bottom);
        half.close();
        c.save();
        c.clipPath(half);
        line.setStyle(Paint.Style.FILL);
        line.setColor(0xFF6F6F78);
        line.setAlpha(Math.round(150 * alpha));
        c.drawPath(path, line);
        c.restore();
    }

    // ---- analog faces ----

    private static int minutes(String text) {
        return (Integer.parseInt(text.substring(0, 2)) % 12) * 60
                + Integer.parseInt(text.substring(3));
    }

    private void drawAnalog(Canvas c, String from, String to, float p) {
        int a = minutes(from), change = ((minutes(to) - a) % 720 + 1080) % 720 - 360;
        float time = a + change * ease(Math.min(1, p));
        float r = RADIUS * look.size;
        float cx = left(to) + r, cy = look.y + r;
        float t = look.thickness / 3.1f * look.size;
        int face = look.face;
        line.clearShadowLayer();
        if (look.style == 2) line.setShadowLayer(16, 0, 0, look.color);
        line.setStrokeCap(Paint.Cap.ROUND);

        if (face == NUMBERS || face == ROMAN || face == ALARM) {
            ring(c, cx, cy, r, 6 * t);
            if (face == ROMAN) ring(c, cx, cy, r * 0.70f, 3 * t);
        }
        if (face == ALARM) {
            for (int side = -1; side <= 1; side += 2) {
                c.save();
                c.rotate(side * 35, cx, cy);
                c.drawArc(new RectF(cx - r * 0.34f, cy - r * 1.42f, cx + r * 0.34f, cy - r * 0.80f),
                        180, 180, true, stroke(6 * t));
                c.restore();
                c.drawLine(cx + side * r * 0.55f, cy + r * 0.84f,
                        cx + side * r * 0.72f, cy + r * 1.12f, stroke(8 * t));
                fill(c, cx + side * r * 0.28f, cy - r * 0.18f, 11 * look.size);   // eyes
            }
        }
        if (face == PRISM) {
            ring(c, cx, cy, r, 3 * t);
            int[] tints = {0xFFE59AC0, 0xFF7FD8E8, 0xFFB9A7FF};
            for (int i = 0; i < 3; i++) {
                Path tri = new Path();
                tri.moveTo(cx, cy - r);
                tri.lineTo(cx + r * 0.62f, cy + r * (0.5f + i * 0.14f));
                tri.lineTo(cx - r * 0.62f, cy + r * (0.5f + i * 0.14f));
                tri.close();
                Paint s = stroke(2.5f * t);
                s.setColor(tints[i]);
                s.setAlpha(150);
                c.drawPath(tri, s);
            }
        }

        if (face == MINIMAL) {
            for (int i = 0; i < 60; i++) {
                boolean hour = i % 5 == 0;
                tick(c, cx, cy, i * 6, r * (hour ? 0.80f : 0.91f), r, (hour ? 5 : 2.5f) * t,
                        hour ? 255 : 130);
            }
        } else if (face == NUMBERS || face == PRISM) {
            for (int i = 0; i < 12; i++) {
                if (face == PRISM || i % 2 == 1) {
                    tick(c, cx, cy, i * 30, r * 0.84f, r * 0.94f, 8 * t, 255);
                }
            }
        } else if (face == ALARM) {
            for (int i = 0; i < 12; i++) tick(c, cx, cy, i * 30, r * 0.86f, r * 0.96f, 5 * t, 255);
        }
        if (face == NUMBERS || face == ROMAN) {
            String[] roman = {"XII", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI"};
            Paint words = new Paint(Paint.ANTI_ALIAS_FLAG);
            words.setColor(look.color);
            words.setTextAlign(Paint.Align.CENTER);
            words.setTypeface(Typeface.create("serif", Typeface.NORMAL));
            words.setTextSize(r * (face == ROMAN ? 0.15f : 0.20f));
            for (int i = 0; i < 12; i++) {
                if (face == NUMBERS && i % 2 == 1) continue;
                String s = face == ROMAN ? roman[i] : String.valueOf(i == 0 ? 12 : i);
                c.save();
                c.rotate(i * 30, cx, cy);
                float at = cy - r * (face == ROMAN ? 0.85f : 0.74f);
                if (face == NUMBERS) c.rotate(-i * 30, cx, at);   // numbers stay upright
                c.drawText(s, cx, at + words.getTextSize() * 0.35f, words);
                c.restore();
            }
        }

        float hourTurn = time / 720f * 360, minuteTurn = time / 60f * 360;
        if (face == PRISM) {
            blade(c, cx, cy, hourTurn, r * 0.62f, r * 0.07f, 0xC0E59AC0);
            blade(c, cx, cy, minuteTurn, r * 0.88f, r * 0.05f, 0xC07FD8E8);
        } else {
            hand(c, cx, cy, hourTurn, r * 0.50f, 13 * t);
            hand(c, cx, cy, minuteTurn, r * (face == ROMAN ? 0.66f : 0.76f), 8 * t);
        }
        fill(c, cx, cy, 13 * look.size);
        line.setStrokeCap(Paint.Cap.BUTT);
    }

    private Paint stroke(float width) {
        line.setStyle(Paint.Style.STROKE);
        line.setColor(look.color);
        line.setStrokeWidth(width);
        return line;
    }

    private void ring(Canvas c, float cx, float cy, float r, float width) {
        c.drawCircle(cx, cy, r, stroke(width));
    }

    private void fill(Canvas c, float cx, float cy, float r) {
        stroke(1).setStyle(Paint.Style.FILL);
        c.drawCircle(cx, cy, r, line);
    }

    private void tick(Canvas c, float cx, float cy, float turn, float from, float to,
                      float width, int alpha) {
        stroke(width).setAlpha(alpha);
        c.save();
        c.rotate(turn, cx, cy);
        c.drawLine(cx, cy - from, cx, cy - to, line);
        c.restore();
    }

    private void hand(Canvas c, float cx, float cy, float turn, float length, float width) {
        c.save();
        c.rotate(turn, cx, cy);
        c.drawLine(cx, cy + length * 0.18f, cx, cy - length, stroke(width));
        c.restore();
    }

    private void blade(Canvas c, float cx, float cy, float turn, float length, float half, int color) {
        Path p = new Path();
        p.moveTo(cx, cy + length * 0.2f);
        p.lineTo(cx - half, cy - length * 0.55f);
        p.lineTo(cx, cy - length);
        p.lineTo(cx + half, cy - length * 0.55f);
        p.close();
        c.save();
        c.rotate(turn, cx, cy);
        stroke(1).setStyle(Paint.Style.FILL);
        line.setColor(color);
        c.drawPath(p, line);
        c.restore();
    }

    private static int index(char ch) {
        return ch == '.' ? 10 : ch - '0';
    }

    private static float ease(float p) {
        return p * p * (3 - 2 * p);
    }

    /** Left edge of every character, in glyph units. */
    private float[] layout(String text) {
        float[] left = new float[text.length()];
        if (stacked()) {
            float box = 2 * widest() + gap();
            for (int row = 0; row <= 3; row += 3) {
                int one = index(text.charAt(row)), two = index(text.charAt(row + 1));
                float x = 135 + (box - widths[one] - widths[two] - gap()) / 2;
                left[row] = x;
                left[row + 1] = x + widths[one] + gap();
            }
            left[2] = 135;
            return left;
        }
        boolean trim = colon() && text.charAt(0) == '0';
        float x = 135;
        if (colon()) {
            float used = 0;
            for (int i = trim ? 1 : 0; i < text.length(); i++) used += widths[index(text.charAt(i))];
            used += gap() * (text.length() - 1 - (trim ? 1 : 0));
            x += (4 * widest() + widths[10] + 4 * gap() - used) / 2;
        }
        char prev = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (i == 0 && trim) {
                left[i] = x;
                continue;
            }
            if (prev != 0) {
                if (!traced) x += 48;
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
        if (filled) {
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
        if (filled) {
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
