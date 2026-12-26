package com.rewind.lock;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;

import java.io.File;

/** How the clock looks and where it sits. */
final class Look {
    static final String[] FONTS = {"Original", "Thin", "Light", "Bold", "Condensed",
            "Serif", "Mono", "Casual", "Script", "My font"};
    static final int MY_FONT = 9;
    static final String[] STYLES = {"Outline", "Solid", "Glow"};
    static final int[] COLORS = {0xFFFFFFFF, 0xFF000000, 0xFFFF4D4D, 0xFFFFC857,
            0xFF4DA3FF, 0xFF4CD964, 0xFFFF7AC6, 0xFF8B7CFF};
    // Top left of the clock in screenshot pixels, matching the original
    static final float DEFAULT_X = 113.75f, DEFAULT_Y = 346;
    static final String[] KEYS = {"face", "font", "look", "color", "echo", "size", "thick",
            "cx", "cy", "cx1", "cy1", "cx2", "cy2", "cx3", "cy3", "cx4", "cy4", "cx5", "cy5",
            "cx6", "cy6", "cx7", "cy7", "cx8", "cy8", "cx9", "cy9", "cx10", "cy10"};
    // Starting heights for each face; faces other than the first start centred
    private static final float[] TOP = {DEFAULT_Y, 380, 380, 380, 420, 250, 340, 340, 340, 420, 340};

    /** Every face remembers its own position. */
    static String keyX(int face) {
        return face == 0 ? "cx" : "cx" + face;
    }

    static String keyY(int face) {
        return face == 0 ? "cy" : "cy" + face;
    }

    static final String WALLPAPER = "wallpaper.png", LEFT = "icon_left.png",
            RIGHT = "icon_right.png", FONT_FILE = "font.ttf";

    int face, font, style, color;
    boolean echo;
    float size, thickness, x, y;

    static Look load(SharedPreferences p) {
        Look l = new Look();
        l.face = p.getInt("face", 0);
        l.font = p.getInt("font", 0);
        l.style = p.getInt("look", 0);
        l.color = p.getInt("color", COLORS[0]);
        l.echo = p.getBoolean("echo", true);
        l.size = p.getInt("size", 100) / 100f;
        l.thickness = p.getInt("thick", 31) / 10f;
        l.x = p.getFloat(keyX(l.face), l.face == 0 ? DEFAULT_X : Float.NaN);   // NaN: centred
        l.y = p.getFloat(keyY(l.face), TOP[l.face]);
        return l;
    }

    /** Null means the outlines traced from the screenshot. */
    static Typeface face(Context context, int font) {
        switch (font) {
            case 1: return Typeface.create("sans-serif-thin", Typeface.NORMAL);
            case 2: return Typeface.create("sans-serif-light", Typeface.NORMAL);
            case 3: return Typeface.create("sans-serif-black", Typeface.NORMAL);
            case 4: return Typeface.create("sans-serif-condensed", Typeface.BOLD);
            case 5: return Typeface.create("serif", Typeface.NORMAL);
            case 6: return Typeface.create("monospace", Typeface.NORMAL);
            case 7: return Typeface.create("casual", Typeface.NORMAL);
            case 8: return Typeface.create("cursive", Typeface.BOLD);
            case MY_FONT:
                File file = new File(context.getFilesDir(), FONT_FILE);
                if (!file.exists()) return null;
                try {
                    return new Typeface.Builder(file).build();
                } catch (RuntimeException e) {
                    return null;
                }
            default: return null;
        }
    }
}
