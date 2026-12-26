package com.interlayernoise.samdashboard;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;

/**
 * v1.7: battery level and charging state, read from Android's sticky
 * {@code ACTION_BATTERY_CHANGED} broadcast
 * ({@code context.registerReceiver(null, new IntentFilter(...))}).
 * No extra manifest permission is needed for this on Android 2.3.
 */
final class BatteryInfo {

    static final BatteryInfo UNKNOWN = new BatteryInfo(-1, false);

    /** 0..100, or -1 when unknown. */
    final int percent;
    /** true while charging or full (plugged in). */
    final boolean charging;

    BatteryInfo(int percent, boolean charging) {
        this.percent = percent;
        this.charging = charging;
    }

    /** Reads the current sticky battery intent. */
    static BatteryInfo read(Context context) {
        if (context == null) {
            return UNKNOWN;
        }
        try {
            Intent battery = context.registerReceiver(null,
                    new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            return fromIntent(battery);
        } catch (Throwable t) {
            return UNKNOWN;
        }
    }

    /** Parses a battery-changed intent (sticky read or BroadcastReceiver callback). */
    static BatteryInfo fromIntent(Intent battery) {
        if (battery == null) {
            return UNKNOWN;
        }
        try {
            int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                    || status == BatteryManager.BATTERY_STATUS_FULL;
            int percent = (level >= 0 && scale > 0) ? Math.round(level * 100f / scale) : -1;
            if (percent > 100) {
                percent = 100;
            }
            return new BatteryInfo(percent, charging);
        } catch (Throwable t) {
            return UNKNOWN;
        }
    }

    boolean sameAs(BatteryInfo other) {
        return other != null && other.percent == percent && other.charging == charging;
    }
}
