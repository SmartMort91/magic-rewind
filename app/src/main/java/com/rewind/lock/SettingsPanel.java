package com.rewind.lock;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/** The hidden settings screen. Every change is saved as it is made. */
final class SettingsPanel extends ScrollView {
    private final SharedPreferences prefs;
    private final Runnable preview;
    private final Runnable done;
    private LinearLayout list;

    SettingsPanel(Context context, SharedPreferences prefs, Runnable preview, Runnable done) {
        super(context);
        this.prefs = prefs;
        this.preview = preview;
        this.done = done;
        setBackgroundColor(0xFF101010);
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

    boolean buzz() {
        return prefs.getBoolean("buzz", false);
    }

    private void build() {
        removeAllViews();
        list = new LinearLayout(getContext());
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(64, 140, 64, 140);
        addView(list);

        heading("Options");
        toggle("Future mode (start in the past)", "future", future());
        toggle("Volume down undoes a press", "undo", undo());
        toggle("Silent confirmation buzz", "buzz", buzz());
        heading("Animation");
        choices(ClockArt.NAMES, style(), "style");
        heading("Speed curve");
        choices(Rewind.CURVES, curve(), "curve");
        // Slider positions: wait 3-30 s, speed 0.20-2.00 s in 0.05 steps
        slider(27, (int) (waitMs() / 1000) - 3,
                v -> "Wait before rewind: " + (v + 3) + " s",
                v -> prefs.edit().putInt("wait", v + 3).apply());
        slider(36, (int) (stepMs() - 200) / 50,
                v -> String.format(Locale.US, "Seconds per minute: %.2f", (200 + v * 50) / 1000f),
                v -> prefs.edit().putInt("step", 200 + v * 50).apply());

        button("Preview", preview);
        button("Restore defaults", () -> {
            prefs.edit().remove("style").remove("curve").remove("wait").remove("step")
                    .remove("future").remove("undo").remove("buzz").apply();
            build();
        });
        button("Done", done);
    }

    private void heading(String text) {
        TextView t = new TextView(getContext());
        t.setText(text);
        t.setTextColor(Color.WHITE);
        t.setTextSize(18);
        t.setPadding(0, 36, 0, 12);
        list.addView(t);
    }

    private void toggle(String text, String key, boolean on) {
        Switch s = new Switch(getContext());
        s.setText(text);
        s.setTextColor(Color.WHITE);
        s.setTextSize(16);
        s.setChecked(on);
        s.setOnCheckedChangeListener((v, checked) -> prefs.edit().putBoolean(key, checked).apply());
        list.addView(s, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 130));
    }

    private void choices(String[] names, int selected, String key) {
        RadioGroup group = new RadioGroup(getContext());
        for (int i = 0; i < names.length; i++) {
            RadioButton b = new RadioButton(getContext());
            b.setText(names[i]);
            b.setId(generateViewId());
            b.setTextColor(Color.WHITE);
            b.setTextSize(16);
            final int value = i;
            b.setOnClickListener(v -> prefs.edit().putInt(key, value).apply());
            group.addView(b, new RadioGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 120));
            if (i == selected) group.check(b.getId());
        }
        list.addView(group);
    }

    private void slider(int max, int value, IntFunction<String> title, IntConsumer save) {
        heading(title.apply(value));
        TextView label = (TextView) list.getChildAt(list.getChildCount() - 1);
        SeekBar bar = new SeekBar(getContext());
        bar.setMax(max);
        bar.setProgress(value);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int v, boolean fromUser) {
                label.setText(title.apply(v));
                if (fromUser) save.accept(v);
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
            }
        });
        list.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 120));
    }

    private void button(String text, Runnable action) {
        Button b = new Button(getContext());
        b.setText(text);
        b.setOnClickListener(v -> action.run());
        list.addView(b);
    }
}
