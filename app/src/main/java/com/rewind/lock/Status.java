package com.rewind.lock;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.telephony.SignalStrength;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyDisplayInfo;
import android.telephony.TelephonyManager;
import android.content.Intent;
import android.content.IntentFilter;

/** Live battery, Wi-Fi and cell readings for the fake status bar. */
final class Status {
    int battery = 100;
    boolean charging;
    int wifiBars = -1;          // 1-4, or -1 when not on Wi-Fi
    String wifiBadge = "";      // "6", "6E", "7"
    int cellBars;               // 0-5
    String data = "";           // "5G UW", "5G", "LTE" when on mobile data

    private String network = "";

    /** 5G or LTE, kept up to date by Android. */
    private final class Display extends TelephonyCallback
            implements TelephonyCallback.DisplayInfoListener {
        @Override
        public void onDisplayInfoChanged(TelephonyDisplayInfo info) {
            int extra = info.getOverrideNetworkType();
            if (extra == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED) network = "5G UW";
            else if (extra == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA
                    || info.getNetworkType() == TelephonyManager.NETWORK_TYPE_NR) network = "5G";
            else if (info.getNetworkType() == TelephonyManager.NETWORK_TYPE_LTE) network = "LTE";
            else network = "";
        }
    }

    Status(Context context) {
        try {
            context.getSystemService(TelephonyManager.class)
                    .registerTelephonyCallback(context.getMainExecutor(), new Display());
        } catch (RuntimeException e) {
            // no label rather than a crash
        }
    }

    @SuppressWarnings("deprecation")
    void read(Context context) {
        Intent b = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b != null) {
            int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, battery);
            int scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            battery = level * 100 / Math.max(1, scale);
            charging = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        }

        wifiBars = -1;
        wifiBadge = "";
        data = "";
        try {
            ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
            NetworkCapabilities caps = cm.getNetworkCapabilities(cm.getActiveNetwork());
            if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                WifiManager wm = context.getSystemService(WifiManager.class);
                WifiInfo info = wm.getConnectionInfo();
                wifiBars = Math.max(1, Math.min(4, wm.calculateSignalLevel(info.getRssi())));
                if (info.getWifiStandard() == ScanResult.WIFI_STANDARD_11AX) {
                    wifiBadge = info.getFrequency() >= 5925 ? "6E" : "6";
                } else if (info.getWifiStandard() == 8) {
                    wifiBadge = "7";
                }
            } else if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                data = network;
            }
            SignalStrength s = context.getSystemService(TelephonyManager.class).getSignalStrength();
            int level = s == null ? 0 : s.getLevel();
            cellBars = level == 0 ? 0 : level + 1;
        } catch (RuntimeException e) {
            cellBars = 0;
        }
    }

    String key() {
        return battery + " " + charging + " " + wifiBars + wifiBadge + " " + cellBars + " " + data;
    }
}
