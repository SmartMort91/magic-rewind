package com.rewind.lock;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.provider.Settings;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Rewind rewind = new Rewind();
    private LockView view;
    private boolean askedDnd;
    private boolean awaitingReturn;
    private Status status;
    private Updater updater;
    private int ticks;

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
            boolean more = rewind.step(nowMinute());
            refresh();
            if (more) handler.postDelayed(this, Rewind.STEP_MS);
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
        view = new LockView(this, this::leave, updater::check);
        setContentView(view);
        status = new Status(this);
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
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                rewind.press(nowMinute());
                handler.removeCallbacks(step);
                handler.postDelayed(step, Rewind.WAIT_MS);
                refresh();
            }
            return true;
        }
        if (key == KeyEvent.KEYCODE_VOLUME_DOWN || key == KeyEvent.KEYCODE_VOLUME_MUTE) {
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        // ignored on purpose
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
        long minute = rewind.display(nowMinute());
        view.setTime(new SimpleDateFormat("hh.mm", Locale.US).format(new Date(minute * 60_000)));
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
