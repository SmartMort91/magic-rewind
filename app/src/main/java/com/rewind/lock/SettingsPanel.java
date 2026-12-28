package com.rewind.lock;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.widget.ImageView;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import java.util.EnumMap;
import java.util.Map;
import android.os.Build;
import android.widget.Toast;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/** The hidden settings screen. Every change is saved as it is made. */
final class SettingsPanel extends LinearLayout {
    interface Host {
        Status status();
        String time();
        void preview();
        void done();
        void cueChanged();
        void pick(String file);
    }

    private static final int BACK = 0xFF0B0B10, CARD = 0xFF17171F, CHIP = 0xFF23232E,
            ACCENT = 0xFF8B7CFF, MUTED = 0xFF9A9AAB;
    private static final String[] TABS = {"Clock", "Screen", "Trick"};

    private final SharedPreferences prefs;
    private final Host host;
    private final LockView mini;
    private final ScrollView scroll;
    private final TextView[] tabs = new TextView[TABS.length];
    private final TextView hint;
    private LinearLayout list, card;
    private int tab;
    private final FaceTile[] faces = new FaceTile[ClockArt.FACES.length];

    SettingsPanel(Context context, SharedPreferences prefs, Host host) {
        super(context);
        this.prefs = prefs;
        this.host = host;
        setOrientation(VERTICAL);
        setBackgroundColor(BACK);
        setClickable(true);   // nothing falls through to the lock screen behind
        setPadding(dp(16), dp(40), dp(16), dp(16));

        LinearLayout header = row();
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("Rewind", 26, Color.WHITE);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        header.addView(title, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView done = chip("Done", host::done);
        select(done, true);
        header.addView(done, new LayoutParams(dp(84), dp(38)));
        addView(header);

        // Live miniature of the lock screen
        mini = LockView.preview(context);
        int height = Math.round(getResources().getDisplayMetrics().heightPixels * 0.34f);
        FrameLayout frame = new FrameLayout(context);
        frame.setPadding(dp(1), dp(1), dp(1), dp(1));
        frame.setBackground(box(0xFF33333F, 19));
        mini.setClipToOutline(true);
        mini.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline outline) {
                outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(18));
            }
        });
        mini.setOnTouchListener(this::drag);
        frame.addView(mini, new FrameLayout.LayoutParams(height * 1080 / 2340, height));
        LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.topMargin = dp(10);
        addView(frame, lp);
        hint = text("", 12, MUTED);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(6), 0, dp(8));
        addView(hint);

        LinearLayout bar = row();
        bar.setBackground(box(CARD, 22));
        bar.setPadding(dp(4), dp(4), dp(4), dp(4));
        for (int i = 0; i < TABS.length; i++) {
            final int which = i;
            tabs[i] = chip(TABS[i], () -> {
                tab = which;
                toTop();
                build();
            });
            bar.addView(tabs[i], new LayoutParams(0, dp(36), 1));
        }
        addView(bar);

        scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        addView(scroll, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        TextView play = chip("▶  Play a 5-minute rewind", host::preview);
        select(play, true);
        LayoutParams pl = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50));
        pl.topMargin = dp(10);
        addView(play, pl);
    }

    private void toTop() {
        scroll.scrollTo(0, 0);
    }

    /** Called each time the panel is shown. */
    void open() {
        build();
    }

    int style() {
        return prefs.getInt("style", 0);
    }

    int curve() {
        return prefs.getInt("curve", 0);
    }

    long waitMs() {
        return prefs.getInt("wait", (int) (Rewind.WAIT_MS / 1000)) * 1000L;
    }

    long stepMs() {
        return prefs.getInt("step", (int) Rewind.STEP_MS);
    }

    boolean future() {
        return prefs.getBoolean("future", false);
    }

    boolean undo() {
        return prefs.getBoolean("undo", true);
    }

    boolean cue() {
        return prefs.getBoolean("cue", false);
    }

    boolean buzz() {
        return prefs.getBoolean("buzz", false);
    }

    private void refreshMini() {
        mini.reload();
        mini.setStatus(host.status());
        mini.setTime(host.time());
    }

    /** Drag on the miniature to place the clock. */
    private boolean drag(View v, MotionEvent e) {
        if (tab != 0 || v.getWidth() == 0) return true;
        v.getParent().requestDisallowInterceptTouchEvent(true);
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            float[] size = mini.clockSize();
            float x = e.getX() * 1080 / v.getWidth() - size[0] / 2;
            float y = e.getY() * 2340 / v.getHeight() - size[1] / 2;
            x = Math.max(0, Math.min(1080 - size[0], x));
            y = Math.max(80, Math.min(2340 - size[1], y));
            if (Math.abs(x + size[0] / 2 - 540) < 30) x = 540 - size[0] / 2;   // snaps to centre
            int face = prefs.getInt("face", 0);
            prefs.edit().putFloat(Look.keyX(face), x).putFloat(Look.keyY(face), y).apply();
            mini.reload();
        } else if (action == MotionEvent.ACTION_UP) {
            build();
        }
        return true;
    }

    private void build() {
        int y = scroll.getScrollY();
        scroll.removeAllViews();
        list = new LinearLayout(getContext());
        list.setOrientation(VERTICAL);
        scroll.addView(list);
        for (int i = 0; i < tabs.length; i++) select(tabs[i], i == tab);
        hint.setText(tab == 0 ? "Drag on the preview to move the clock" : "Live preview");
        if (tab == 0) clockTab();
        else if (tab == 1) screenTab();
        else trickTab();
        refreshMini();
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    private void clockTab() {
        Look look = Look.load(prefs);
        final int face = look.face;
        card("Clock face");
        faceGrid(face);
        card("Font");
        chips(Look.FONTS.length, i -> Look.FONTS[i], prefs.getInt("font", 0), i -> {
            if (i == Look.MY_FONT && !exists(Look.FONT_FILE)) {
                host.pick(Look.FONT_FILE);
                return;
            }
            prefs.edit().putInt("font", i).apply();
            build();
        });
        action("Upload a font file (.ttf or .otf)", () -> host.pick(Look.FONT_FILE));

        card("Finish");
        chips(Look.STYLES.length, i -> Look.STYLES[i], look.style, i -> {
            prefs.edit().putInt("look", i).apply();
            build();
        });
        swatches(look.color);
        toggle("Echo shadow", "echo", true);

        card("Size and position");
        slider(150, Math.round(look.size * 100) - 50, v -> "Size  " + (v + 50) + "%",
                v -> prefs.edit().putInt("size", v + 50).apply());
        slider(90, Math.round(look.thickness * 10) - 10,
                v -> String.format(Locale.US, "Line thickness  %.1f", (v + 10) / 10f),
                v -> prefs.edit().putInt("thick", v + 10).apply());
        float left = Float.isNaN(look.x) ? 540 - mini.clockSize()[0] / 2 : look.x;
        slider(1000, Math.round(left), v -> "Left to right  " + v,
                v -> prefs.edit().putFloat(Look.keyX(face), v).apply());
        slider(2100, Math.round(look.y) - 80, v -> "Top to bottom  " + (v + 80),
                v -> prefs.edit().putFloat(Look.keyY(face), v + 80).apply());
        action("Center horizontally", () -> {
            prefs.edit().putFloat(Look.keyX(face), 540 - mini.clockSize()[0] / 2).apply();
            build();
        });
        action("Restore original clock", () -> remove(Look.KEYS));
    }

    /** A picture of each face, three to a row. */
    private void faceGrid(int selected) {
        LinearLayout r = null;
        for (int i = 0; i < faces.length || i % 3 != 0; i++) {
            if (i % 3 == 0) {
                r = row();
                card.addView(r);
            }
            LayoutParams lp = new LayoutParams(0, dp(108), 1);
            lp.setMargins(dp(3), dp(3), dp(3), dp(3));
            if (i >= faces.length) {
                r.addView(new View(getContext()), lp);
                continue;
            }
            final int value = i;
            if (faces[i] == null) faces[i] = new FaceTile(getContext(), i);
            if (faces[i].getParent() != null) ((ViewGroup) faces[i].getParent()).removeView(faces[i]);

            LinearLayout cell = new LinearLayout(getContext());
            cell.setOrientation(VERTICAL);
            cell.setPadding(dp(4), dp(4), dp(4), dp(6));
            GradientDrawable back = box(0xFF07070A, 14);
            back.setStroke(dp(i == selected ? 2 : 1), i == selected ? ACCENT : 0xFF2C2C38);
            cell.setBackground(back);
            cell.addView(faces[i], new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
            TextView name = text(ClockArt.FACES[i], 12, i == selected ? Color.WHITE : MUTED);
            name.setGravity(Gravity.CENTER);
            cell.addView(name);
            cell.setOnClickListener(v -> {
                prefs.edit().putInt("face", value).apply();
                build();
            });
            r.addView(cell, lp);
        }
    }

    private void screenTab() {
        card("Wallpaper");
        image(Look.WALLPAPER, "Choose image");
        card("Bottom left button");
        image(Look.LEFT, "Upload icon");
        card("Bottom right button");
        image(Look.RIGHT, "Upload icon");
    }

    private void trickTab() {
        card("Options");
        toggle("Future mode (start in the past)", "future", false);
        toggle("Volume down undoes a press", "undo", true);
        toggle("Silent confirmation buzz", "buzz", false);

        card("Fake screen off");
        note("Double tap the bottom right to turn the screen black. Double tap anywhere to "
                + "wake it. The countdown starts when it wakes.");

        card("Remote cue");
        toggle("Start the rewind from another device", "cue", false);
        if (cue()) {
            note("1. Turn on this phone's Mobile Hotspot.\n"
                    + "2. Join it from the other phone or tablet.\n"
                    + "3. Open this address there and tap once to go full screen:");
            List<String> addresses = Remote.addresses();
            if (addresses.isEmpty()) {
                note("No Wi-Fi or hotspot found yet.");
            } else {
                qr(addresses.get(0));
                note("Or scan this with the other device's camera.");
                for (String a : addresses) {
                    TextView link = text(a, 19, Color.WHITE);
                    link.setPadding(0, dp(6), 0, dp(6));
                    link.setOnClickListener(v -> copy(a));
                    card.addView(link);
                }
                note("Tap the address to copy it.");
            }
            note("After your volume presses, tap the black page to start. There's no timer "
                    + "while this is on. Tap it now to test.");
            action("Refresh address", this::build);
        }

        card("Animation");
        chips(ClockArt.NAMES.length, i -> ClockArt.NAMES[i], style(), i -> {
            prefs.edit().putInt("style", i).apply();
            build();
            demo(i);
        });

        card("Speed curve");
        chips(Rewind.CURVES.length, i -> Rewind.CURVES[i], curve(), i -> {
            prefs.edit().putInt("curve", i).apply();
            build();
        });

        card("Timing");
        slider(27, (int) (waitMs() / 1000) - 3, v -> "Wait before rewind  " + (v + 3) + " s",
                v -> prefs.edit().putInt("wait", v + 3).apply());
        slider(36, (int) (stepMs() - 200) / 50,
                v -> String.format(Locale.US, "Seconds per minute  %.2f", (200 + v * 50) / 1000f),
                v -> prefs.edit().putInt("step", 200 + v * 50).apply());
        action("Restore original trick", () -> remove(new String[] {
                "style", "curve", "wait", "step", "future", "undo", "buzz", "cue"}));
    }

    /** Shows the chosen animation once on the miniature. */
    private void demo(int style) {
        mini.setTime("04.51");
        mini.postDelayed(() -> mini.animateTo("04.50", style, 800, false), 150);
    }

    private void remove(String[] keys) {
        SharedPreferences.Editor e = prefs.edit();
        for (String key : keys) e.remove(key);
        e.apply();
        build();
    }

    private boolean exists(String name) {
        return new File(getContext().getFilesDir(), name).exists();
    }

    private void image(String file, String label) {
        TextView state = text(exists(file) ? "Using your image" : "Using the original",
                13, MUTED);
        state.setPadding(0, 0, 0, dp(4));
        card.addView(state);
        action(label, () -> host.pick(file));
        if (exists(file)) {
            action("Use the original", () -> {
                new File(getContext().getFilesDir(), file).delete();
                build();
            });
        }
    }

    // ---- building blocks ----

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable box(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(getContext());
        r.setOrientation(HORIZONTAL);
        return r;
    }

    private TextView text(String s, int size, int color) {
        TextView t = new TextView(getContext());
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private TextView chip(String s, Runnable action) {
        TextView t = text(s, 14, Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setOnClickListener(v -> action.run());
        select(t, false);
        return t;
    }

    private void select(TextView t, boolean on) {
        t.setBackground(box(on ? ACCENT : CHIP, 18));
    }

    private void card(String title) {
        card = new LinearLayout(getContext());
        card.setOrientation(VERTICAL);
        card.setBackground(box(CARD, 18));
        card.setPadding(dp(14), dp(12), dp(14), dp(14));
        TextView t = text(title.toUpperCase(Locale.US), 12, MUTED);
        t.setLetterSpacing(0.12f);
        t.setPadding(0, 0, 0, dp(8));
        card.addView(t);
        LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        list.addView(card, lp);
    }

    private void chips(int count, IntFunction<String> name, int selected, IntConsumer pick) {
        LinearLayout r = null;
        for (int i = 0; i < count || i % 3 != 0; i++) {
            if (i % 3 == 0) {
                r = row();
                card.addView(r);
            }
            LayoutParams lp = new LayoutParams(0, dp(38), 1);
            lp.setMargins(dp(3), dp(3), dp(3), dp(3));
            if (i >= count) {
                r.addView(new View(getContext()), lp);
                continue;
            }
            final int value = i;
            TextView t = chip(name.apply(i), () -> pick.accept(value));
            select(t, i == selected);
            r.addView(t, lp);
        }
    }

    private void swatches(int selected) {
        LinearLayout r = row();
        r.setPadding(0, dp(8), 0, dp(4));
        for (int color : Look.COLORS) {
            GradientDrawable dot = box(color, 16);
            dot.setStroke(dp(color == selected ? 3 : 1), color == selected ? ACCENT : 0xFF55555F);
            View v = new View(getContext());
            v.setBackground(dot);
            v.setOnClickListener(x -> {
                prefs.edit().putInt("color", color).apply();
                build();
            });
            FrameLayout cell = new FrameLayout(getContext());
            cell.addView(v, new FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER));
            r.addView(cell, new LayoutParams(0, dp(36), 1));
        }
        card.addView(r);
    }

    private void copy(String words) {
        getContext().getSystemService(ClipboardManager.class)
                .setPrimaryClip(ClipData.newPlainText("Rewind address", words));
        if (Build.VERSION.SDK_INT < 33) {   // newer phones show their own confirmation
            Toast.makeText(getContext(), "Copied", Toast.LENGTH_SHORT).show();
        }
    }

    /** A scannable code for the address. */
    private void qr(String words) {
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.MARGIN, 4);   // the white border scanners need
            BitMatrix m = new QRCodeWriter().encode(words, BarcodeFormat.QR_CODE, 0, 0, hints);
            Bitmap b = Bitmap.createBitmap(m.getWidth(), m.getHeight(), Bitmap.Config.ARGB_8888);
            for (int y = 0; y < m.getHeight(); y++) {
                for (int x = 0; x < m.getWidth(); x++) {
                    b.setPixel(x, y, m.get(x, y) ? Color.BLACK : Color.WHITE);
                }
            }
            BitmapDrawable sharp = new BitmapDrawable(getResources(), b);
            sharp.setFilterBitmap(false);   // keeps the squares crisp when enlarged
            ImageView picture = new ImageView(getContext());
            picture.setImageDrawable(sharp);
            picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LayoutParams lp = new LayoutParams(dp(200), dp(200));
            lp.gravity = Gravity.CENTER_HORIZONTAL;
            lp.setMargins(0, dp(8), 0, dp(4));
            card.addView(picture, lp);
        } catch (WriterException e) {
            // the address is still shown as text
        }
    }

    private void note(String words) {
        TextView t = text(words, 13, MUTED);
        t.setPadding(0, dp(4), 0, dp(6));
        card.addView(t);
    }

    private void toggle(String label, String key, boolean fallback) {
        Switch s = new Switch(getContext());
        s.setText(label);
        s.setTextColor(Color.WHITE);
        s.setTextSize(15);
        s.setChecked(prefs.getBoolean(key, fallback));
        int[][] states = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new ColorStateList(states, new int[] {ACCENT, 0xFFCCCCD6}));
        s.setTrackTintList(new ColorStateList(states, new int[] {ACCENT, 0xFF55555F}));
        s.setOnCheckedChangeListener((v, checked) -> {
            prefs.edit().putBoolean(key, checked).apply();
            refreshMini();
            if (key.equals("cue")) {
                host.cueChanged();
                post(this::build);   // shows or hides the instructions
            }
        });
        card.addView(s, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
    }

    private void slider(int max, int value, IntFunction<String> title, IntConsumer save) {
        int start = Math.max(0, Math.min(max, value));
        TextView label = text(title.apply(start), 14, Color.WHITE);
        label.setPadding(0, dp(6), 0, 0);
        card.addView(label);
        SeekBar bar = new SeekBar(getContext());
        bar.setMax(max);
        bar.setProgress(start);
        bar.setProgressTintList(ColorStateList.valueOf(ACCENT));
        bar.setThumbTintList(ColorStateList.valueOf(ACCENT));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int v, boolean fromUser) {
                label.setText(title.apply(v));
                if (fromUser) {
                    save.accept(v);
                    mini.reload();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
            }
        });
        card.addView(bar, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)));
    }

    private void action(String label, Runnable run) {
        TextView t = chip(label, run);
        LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42));
        lp.topMargin = dp(8);
        card.addView(t, lp);
    }
}
