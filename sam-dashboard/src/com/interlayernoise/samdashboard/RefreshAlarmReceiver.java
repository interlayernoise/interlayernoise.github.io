package com.interlayernoise.samdashboard;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;

/**
 * Receives the 30-minute wake-up alarm and starts {@link RefreshService}.
 *
 * The alarm is chained: every refresh completion calls {@link #scheduleNext}
 * (AlarmManager.set with ELAPSED_REALTIME_WAKEUP - API 10 safe; never
 * setExact / setWindow / setAndAllowWhileIdle, which do not exist on 2.3).
 */
public class RefreshAlarmReceiver extends BroadcastReceiver {

    private static final int REQUEST_CODE = 1001;
    private static final String ACTION_ALARM = "com.interlayernoise.samdashboard.ALARM";

    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            RefreshService.start(context, RefreshService.TRIGGER_ALARM);
        } catch (Throwable t) {
            // Never let the receiver fail; keep the chain alive.
            try {
                scheduleNext(context);
            } catch (Throwable ignore) {
                // ignore
            }
        }
    }

    private static PendingIntent alarmIntent(Context context) {
        Intent i = new Intent(context, RefreshAlarmReceiver.class);
        i.setAction(ACTION_ALARM);
        return PendingIntent.getBroadcast(context, REQUEST_CODE, i, PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** Chain the next wake-up alarm 30 minutes from now. */
    public static void scheduleNext(Context context) {
        scheduleIn(context, RefreshService.REFRESH_INTERVAL_MS);
    }

    public static void scheduleIn(Context context, long delayMs) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        long delay = Math.max(1000L, delayMs);
        long at = SystemClock.elapsedRealtime() + delay;
        am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, alarmIntent(context));
        SharedPreferences prefs = context.getSharedPreferences(RefreshService.PREFS, Context.MODE_PRIVATE);
        prefs.edit().putLong(RefreshService.KEY_NEXT_ALARM, System.currentTimeMillis() + delay).commit();
    }

    public static void cancel(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am != null) {
            am.cancel(alarmIntent(context));
        }
        SharedPreferences prefs = context.getSharedPreferences(RefreshService.PREFS, Context.MODE_PRIVATE);
        prefs.edit().putLong(RefreshService.KEY_NEXT_ALARM, 0L).commit();
    }

    /**
     * Called when the dashboard comes to the foreground: keeps the chain alive
     * if no alarm is pending (first run, app update, reboot, missed alarm...).
     */
    public static void ensureScheduled(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(RefreshService.PREFS, Context.MODE_PRIVATE);
        long next = prefs.getLong(RefreshService.KEY_NEXT_ALARM, 0L);
        long now = System.currentTimeMillis();
        if (next <= now || next > now + RefreshService.REFRESH_INTERVAL_MS + 60L * 1000L) {
            scheduleNext(context);
        }
    }
}
