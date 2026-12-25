package com.rewind.lock;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Installs the newest APK from the GitHub release. Only runs when asked. */
final class Updater {
    private static final String RELEASE =
            "https://api.github.com/repos/SmartMort91/magic-rewind/releases/tags/latest";
    private static final String RESULT = "com.rewind.lock.INSTALL_RESULT";

    private final Activity activity;
    private volatile boolean busy;

    private final BroadcastReceiver result = new BroadcastReceiver() {
        @Override
        @SuppressWarnings("deprecation")
        public void onReceive(Context context, Intent intent) {
            int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS,
                    PackageInstaller.STATUS_FAILURE);
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm != null) activity.startActivity(confirm);
            } else if (status != PackageInstaller.STATUS_SUCCESS) {
                say("Update not installed");
            }
            busy = false;
        }
    };

    Updater(Activity activity) {
        this.activity = activity;
        IntentFilter filter = new IntentFilter(RESULT);
        if (Build.VERSION.SDK_INT >= 33) {
            activity.registerReceiver(result, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            activity.registerReceiver(result, filter);
        }
    }

    void close() {
        activity.unregisterReceiver(result);
    }

    void check() {
        if (busy) return;
        if (!activity.getPackageManager().canRequestPackageInstalls()) {
            say("Allow installs, then hold again");
            activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + activity.getPackageName())));
            return;
        }
        busy = true;
        say("Checking for update");
        new Thread(() -> {
            try {
                download();
            } catch (Exception e) {
                busy = false;
                say("Update failed. Check your connection");
            }
        }).start();
    }

    private void download() throws Exception {
        JSONObject release;
        try (InputStream in = open(RELEASE)) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            in.transferTo(bytes);
            release = new JSONObject(new String(bytes.toByteArray(), StandardCharsets.UTF_8));
        }
        long newest = Long.parseLong(release.getString("name").replaceAll("[^0-9]", ""));
        long mine = activity.getPackageManager()
                .getPackageInfo(activity.getPackageName(), 0).getLongVersionCode();
        if (newest <= mine) {
            busy = false;
            say("Already up to date");
            return;
        }
        say("Downloading update");
        String apk = release.getJSONArray("assets").getJSONObject(0)
                .getString("browser_download_url");

        PackageInstaller installer = activity.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(activity.getPackageName());
        params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        int id = installer.createSession(params);
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (InputStream in = open(apk);
                 OutputStream out = session.openWrite("rewind.apk", 0, -1)) {
                in.transferTo(out);
                session.fsync(out);
            }
            Intent done = new Intent(RESULT).setPackage(activity.getPackageName());
            session.commit(PendingIntent.getBroadcast(activity, id, done,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE)
                    .getIntentSender());
        } catch (IOException e) {
            installer.abandonSession(id);
            throw e;
        }
    }

    private static InputStream open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15_000);
        c.setReadTimeout(30_000);
        return c.getInputStream();
    }

    private void say(String message) {
        activity.runOnUiThread(() ->
                Toast.makeText(activity, message, Toast.LENGTH_SHORT).show());
    }
}
