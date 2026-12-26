package com.rewind.lock;

import android.app.Activity;
import android.app.NotificationManager;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.graphics.Typeface;
import android.net.Uri;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.provider.Settings;
import android.os.Bundle;
import android.os.Handler;
import android.os.Build;
import android.os.Looper;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity implements SettingsPanel.Host {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Rewind rewind = new Rewind();
    private SettingsPanel panel;
    private boolean demo;
    private int stepIndex, stepTotal;
    private LockView view;
    private boolean askedDnd;
    private boolean awaitingReturn;
    private Status status;
    private Updater updater;
    private int ticks;
    private Remote remote;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refresh();
            if (ticks++ % 5 == 0) refreshStatus();   // once a second
            handler.postDelayed(this, 200);
        }
    };

    private final Runnable step = new Runnable() {
        @Override
        public void run() {
            long now = nowMinute();
            if (!rewind.rewinding()) {
                stepIndex = 0;
                stepTotal = (int) (rewind.display(now) - now);
            }
            boolean more = rewind.step(now);
            long base = panel.stepMs();
            long gap = more ? Rewind.delay(panel.curve(), stepIndex++, stepTotal, base) : base;
            view.animateTo(timeText(), panel.style(), Math.min(700, gap * 9 / 10),
                    panel.future());
            if (more) {
                handler.postDelayed(this, gap);
            } else if (demo) {
                demo = false;
                handler.postDelayed(MainActivity.this::openSettings, 1500);
            }
        }
    };

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        registerAsGame();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        getWindow().setAttributes(lp);
        getWindow().setDecorFitsSystemWindows(false);
        updater = new Updater(this);
        view = new LockView(this, this::leave, updater::check, this::openSettings);
        status = new Status(this);
        view.onDarkChanged(this::darkChanged);
        remote = new Remote(() -> handler.post(this::cue));
        panel = new SettingsPanel(this, getSharedPreferences("trick", MODE_PRIVATE), this);
        panel.setVisibility(View.GONE);
        FrameLayout root = new FrameLayout(this);
        root.addView(view);
        root.addView(panel);
        rewind = new Rewind(panel.future());
        setContentView(root);
        refresh();
        refreshStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        awaitingReturn = false;
        hideBars();
        quiet(true);
        refreshStatus();
        handler.post(tick);
        cueChanged();
    }

    @Override
    protected void onStop() {
        quiet(false);   // your own Do Not Disturb setting comes back
        super.onStop();
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
        remote.stop();
    }

    @Override
    protected void onDestroy() {
        updater.close();
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) return;
        hideBars();
        if (awaitingReturn) return;
        // First launch only: the one-time Do Not Disturb permission
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (!nm.isNotificationPolicyAccessGranted() && !askedDnd) {
            askedDnd = true;
            awaitingReturn = true;
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
            return;
        }
        quiet(true);
    }

    /** Volume keys are captured completely, so no volume slider ever appears. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int key = e.getKeyCode();
        if (key == KeyEvent.KEYCODE_VOLUME_UP) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0
                    && panel.getVisibility() != View.VISIBLE) {
                demo = false;
                rewind.press(nowMinute());
                restartWait();
                buzz(1);
            }
            return true;
        }
        if (key == KeyEvent.KEYCODE_VOLUME_DOWN && e.getAction() == KeyEvent.ACTION_DOWN
                && e.getRepeatCount() == 0 && panel.getVisibility() != View.VISIBLE
                && panel.undo() && rewind.undo()) {
            restartWait();
            buzz(2);
        }
        if (key == KeyEvent.KEYCODE_VOLUME_DOWN || key == KeyEvent.KEYCODE_VOLUME_MUTE) {
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        // only closes settings; otherwise ignored on purpose
        if (panel.getVisibility() == View.VISIBLE) closeSettings();
    }

    private void restartWait() {
        handler.removeCallbacks(step);
        // while the screen is "off", or with the remote cue on, the countdown doesn't run
        if (rewind.waiting() && !view.dark() && !panel.cue()) {
            handler.postDelayed(step, panel.waitMs());
        }
        refresh();
    }

    /** Waking the screen starts the countdown; turning it off holds it. */
    private void darkChanged() {
        if (rewind.waiting()) restartWait();
    }

    /** A tap on the other device starts the rewind at once. */
    private void cue() {
        if (!panel.cue()) return;
        if (panel.getVisibility() == View.VISIBLE) {
            Toast.makeText(this, "Remote tap received", Toast.LENGTH_SHORT).show();
        } else if (!view.dark() && rewind.waiting()) {
            handler.removeCallbacks(step);
            handler.post(step);
        }
    }

    @Override
    public void cueChanged() {
        if (panel.cue()) remote.start();
        else remote.stop();
    }

    /** One short tick for a press, two for an undo. */
    @SuppressWarnings("deprecation")
    private void buzz(int times) {
        if (!panel.buzz()) return;
        Vibrator v = getSystemService(Vibrator.class);
        VibrationEffect effect = times == 1
                ? VibrationEffect.createOneShot(30, 90)
                : VibrationEffect.createWaveform(new long[] {0, 30, 90, 30}, -1);
        if (Build.VERSION.SDK_INT >= 33) {
            // Counted as an alarm so Do Not Disturb doesn't swallow it
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM));
        } else {
            v.vibrate(effect);
        }
    }

    /** Turns Do Not Disturb on, or puts back what was there before. */
    private void quiet(boolean on) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (!nm.isNotificationPolicyAccessGranted()) return;
        SharedPreferences saved = getPreferences(MODE_PRIVATE);
        if (on) {
            if (!saved.contains("dnd")) {
                int before = nm.getCurrentInterruptionFilter();
                // Already on by your choice: leave it alone
                if (before != NotificationManager.INTERRUPTION_FILTER_ALL) return;
                saved.edit().putInt("dnd", before).apply();
            }
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS);
        } else if (saved.contains("dnd")) {
            nm.setInterruptionFilter(
                    saved.getInt("dnd", NotificationManager.INTERRUPTION_FILTER_ALL));
            saved.edit().remove("dnd").apply();
        }
    }

    private void refreshStatus() {
        status.read(this);
        view.setStatus(status);
    }

    /**
     * Samsung's Game Booster may ignore the manifest's game label, so also set it here.
     * Android only allows this once the app has installed an update of itself.
     */
    private void registerAsGame() {
        try {
            getPackageManager().setApplicationCategoryHint(
                    getPackageName(), ApplicationInfo.CATEGORY_GAME);
        } catch (SecurityException | IllegalArgumentException e) {
            // not our own installer yet
        }
    }

    private static long nowMinute() {
        return System.currentTimeMillis() / 60_000;
    }

    private void refresh() {
        view.setTime(timeText());
    }

    private String timeText() {
        long minute = rewind.display(nowMinute());
        return new SimpleDateFormat("hh.mm", Locale.US).format(new Date(minute * 60_000));
    }

    /** Stops any rewind in progress and goes back to the real time. */
    private void reset() {
        handler.removeCallbacks(step);
        rewind = new Rewind(panel.future());
        demo = false;
        refresh();
    }

    private void openSettings() {
        reset();
        view.setDark(false);
        panel.open();
        panel.setVisibility(View.VISIBLE);
    }

    private void closeSettings() {
        view.reload();
        panel.setVisibility(View.GONE);
        hideBars();
        reset();   // picks up a change of direction
        cueChanged();
    }

    @Override
    public Status status() {
        status.read(this);
        return status;
    }

    @Override
    public String time() {
        return new SimpleDateFormat("hh.mm", Locale.US).format(new Date());
    }

    @Override
    public void done() {
        closeSettings();
    }

    /** Opens the phone's file picker for a wallpaper, icon or font. */
    @Override
    @SuppressWarnings("deprecation")
    public void pick(String name) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(name.equals(Look.FONT_FILE) ? "*/*" : "image/*");
        getPreferences(MODE_PRIVATE).edit().putString("picking", name).apply();
        try {
            startActivityForResult(intent, 1);
        } catch (RuntimeException e) {
            Toast.makeText(this, "No file picker found", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int request, int code, Intent data) {
        super.onActivityResult(request, code, data);
        String name = getPreferences(MODE_PRIVATE).getString("picking", null);
        if (code != RESULT_OK || data == null || data.getData() == null || name == null) return;
        File temp = new File(getFilesDir(), "incoming");
        try {
            if (name.equals(Look.FONT_FILE)) {
                copyFont(data.getData(), temp);
            } else {
                copyImage(data.getData(), temp, name.equals(Look.WALLPAPER) ? 2400 : 400);
            }
            if (!temp.renameTo(new File(getFilesDir(), name))) throw new Exception("rename");
            if (name.equals(Look.FONT_FILE)) {
                getSharedPreferences("trick", MODE_PRIVATE).edit()
                        .putInt("font", Look.MY_FONT).apply();
            }
        } catch (Exception | OutOfMemoryError e) {
            temp.delete();
            Toast.makeText(this, "Couldn't use that file", Toast.LENGTH_SHORT).show();
        }
        view.reload();
        panel.open();
    }

    private void copyImage(Uri from, File to, int longest) throws Exception {
        Bitmap b = ImageDecoder.decodeBitmap(
                ImageDecoder.createSource(getContentResolver(), from), (decoder, info, source) -> {
                    int big = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    if (big > longest) {
                        decoder.setTargetSize(
                                Math.max(1, info.getSize().getWidth() * longest / big),
                                Math.max(1, info.getSize().getHeight() * longest / big));
                    }
                });
        try (OutputStream out = new FileOutputStream(to)) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    private void copyFont(Uri from, File to) throws Exception {
        try (InputStream in = getContentResolver().openInputStream(from);
             OutputStream out = new FileOutputStream(to)) {
            in.transferTo(out);
        }
        Typeface face = new Typeface.Builder(to).build();
        if (face == null) throw new Exception("not a font");
    }

    /** Plays a five minute rewind, then returns to settings. */
    @Override
    public void preview() {
        closeSettings();
        for (int i = 0; i < 5; i++) rewind.press(nowMinute());
        demo = true;
        refresh();
        handler.postDelayed(step, 1000);
    }

    private void hideBars() {
        WindowInsetsController c = getWindow().getInsetsController();
        if (c == null) return;
        c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        c.hide(WindowInsets.Type.systemBars());
    }

    private void leave() {
        finishAndRemoveTask();
    }
}
