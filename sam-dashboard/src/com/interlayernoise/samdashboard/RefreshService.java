package com.interlayernoise.samdashboard;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

import org.json.JSONObject;

import android.app.IntentService;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.wifi.WifiManager;
import android.os.PowerManager;
import android.os.PowerManager.WakeLock;
import android.os.SystemClock;

/**
 * Background refresh worker (Android 2.3 / API 10 safe).
 *
 * Every refresh goes through this service - the 30-minute AlarmManager
 * wake-up alarm ({@link RefreshAlarmReceiver}), the 새로고침 button / menu and
 * app launch:
 *
 *  1. acquires a PARTIAL_WAKE_LOCK with a hard 90 second safety timeout
 *  2. if "갱신 때만 와이파이 켜기" (autoWifi, default ON): when Wi-Fi is off,
 *     remembers that this run enabled it, calls setWifiEnabled(true) and
 *     polls ConnectivityManager up to 25 seconds for an active network;
 *     after that it waits ~1.5 s for the route/DNS to settle and verifies
 *     with a real TCP connect (v1.3 - "Network is unreachable" fix)
 *  3. runs Fetcher (PC relay URL first, direct fallback), writes the updated
 *     cache + error state + attempt time to SharedPreferences and broadcasts
 *     {@link #ACTION_REFRESHED} so the dashboard can redraw
 *  4. in finally: turns Wi-Fi back off (when we enabled it, or when deep sleep
 *     mode is ON and autoWifi is ON), chains the next alarm 30 minutes later
 *     and releases the wake lock.
 */
public class RefreshService extends IntentService {

    public static final String PREFS = "sam_dashboard";
    public static final String KEY_CACHE = "cache_json";
    public static final String KEY_RELAY = "relay_url";
    public static final String KEY_ERRORS = "last_errors";
    /** Short per-source failure reason, shown in the settings dialog (v1.2). */
    public static final String KEY_LAST_ERROR_DETAIL = "last_error_detail";
    public static final String KEY_ATTEMPT = "last_attempt";
    public static final String KEY_DEEP_SLEEP = "deep_sleep";
    public static final String KEY_AUTO_WIFI = "auto_wifi";
    public static final String KEY_NEXT_ALARM = "next_alarm_wall";

    public static final String ACTION_REFRESHED = "com.interlayernoise.samdashboard.REFRESHED";
    public static final String EXTRA_TRIGGER = "trigger";
    public static final String TRIGGER_ALARM = "alarm";
    public static final String TRIGGER_MANUAL = "manual";
    public static final String TRIGGER_LAUNCH = "launch";

    /** 30 minutes between automatic refreshes. */
    public static final long REFRESH_INTERVAL_MS = 30L * 60L * 1000L;

    /** Hard safety timeout so a stuck socket can never hold the wake lock. */
    private static final long WAKE_LOCK_TIMEOUT_MS = 90L * 1000L;

    /** How long to wait for Wi-Fi to associate and get an active network. */
    private static final long WIFI_WAIT_MS = 25L * 1000L;

    /**
     * v1.3: after Wi-Fi reports "connected" the routing table / DNS can still
     * be a moment late on the 2013 sam (the 08:52 run failed every request with
     * "Network is unreachable"). Wait this long, then verify with a TCP connect.
     */
    private static final long WIFI_SETTLE_MS = 1500L;

    /** Host used only for the plain-TCP reachability probe (same host as 날씨). */
    static final String PROBE_HOST = "api.open-meteo.com";
    static final int PROBE_PORT = 80;
    static final int PROBE_TIMEOUT_MS = 4000;

    /** Package-private test hook: replaces the real TCP reachability probe. */
    static Probe probe = new Probe() {
        public boolean probe(String host, int port, int timeoutMs) {
            return tcpProbe(host, port, timeoutMs);
        }
    };

    interface Probe {
        boolean probe(String host, int port, int timeoutMs);
    }

    /** Direct sources: 날씨, 미세먼지, 환율, 코스피, S&P 500, 업비트, 바이낸스, 공포탐욕 */
    private static final int DIRECT_SOURCES = 8;

    /** True from the moment a refresh is requested until the worker finishes. */
    private static volatile boolean running;

    public RefreshService() {
        super("sam-refresh");
    }

    public static boolean isRunning() {
        return running;
    }

    /** Queues a refresh in this service (same path for alarm, button and launch). */
    public static void start(Context context, String trigger) {
        running = true;
        try {
            Intent i = new Intent(context, RefreshService.class);
            i.putExtra(EXTRA_TRIGGER, trigger);
            context.startService(i);
        } catch (Throwable t) {
            running = false;
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
    }

    @Override
    public void onDestroy() {
        running = false;
        super.onDestroy();
    }

    @Override
    protected void onHandleIntent(Intent intent) {
        running = true;
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        WifiManager wm = (WifiManager) getSystemService(WIFI_SERVICE);
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);

        WakeLock wakeLock = null;
        if (pm != null) {
            try {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "sam:refresh");
                wakeLock.setReferenceCounted(false);
                wakeLock.acquire(WAKE_LOCK_TIMEOUT_MS);
            } catch (Throwable t) {
                wakeLock = null;
            }
        }

        boolean deepSleep = prefs.getBoolean(KEY_DEEP_SLEEP, true);
        boolean autoWifi = prefs.getBoolean(KEY_AUTO_WIFI, true);
        boolean weEnabledWifi = false;

        sendRefreshedBroadcast(); // let a visible dashboard show "갱신 중…"

        try {
            if (autoWifi && wm != null) {
                boolean wifiOn = true;
                try {
                    wifiOn = wm.isWifiEnabled();
                } catch (Throwable ignore) {
                    wifiOn = true; // cannot query - leave Wi-Fi alone
                }
                if (!wifiOn) {
                    try {
                        weEnabledWifi = wm.setWifiEnabled(true);
                    } catch (Throwable ignore) {
                        weEnabledWifi = false;
                    }
                }
                long deadline = SystemClock.elapsedRealtime() + WIFI_WAIT_MS;
                boolean hadToWait = !isNetworkConnected(cm);
                if (hadToWait) {
                    waitForNetwork(cm, deadline);
                }
                if (weEnabledWifi || hadToWait) {
                    // v1.3: "connected" can be true before DHCP/DNS routing works.
                    waitForInternet(cm, deadline);
                }
            }
            refreshData(prefs);
        } catch (Throwable t) {
            // Never let a failed refresh break the alarm chain / wake lock release,
            // but leave the reason in the settings dialog (v1.3).
            try {
                String detail = "내부: " + Fetcher.describeError(t);
                if (detail.length() > 700) {
                    detail = detail.substring(0, 700) + "...";
                }
                prefs.edit()
                        .putString(KEY_ERRORS, "ALL")
                        .putString(KEY_LAST_ERROR_DETAIL, detail)
                        .putString(KEY_ATTEMPT, hhmm(System.currentTimeMillis()))
                        .commit();
            } catch (Throwable ignore) {
                // ignore
            }
        } finally {
            if (autoWifi && wm != null && (weEnabledWifi || deepSleep)) {
                try {
                    wm.setWifiEnabled(false);
                } catch (Throwable ignore) {
                    // ignore
                }
            }
            try {
                RefreshAlarmReceiver.scheduleNext(this);
            } catch (Throwable ignore) {
                // ignore
            }
            if (wakeLock != null) {
                try {
                    if (wakeLock.isHeld()) {
                        wakeLock.release();
                    }
                } catch (Throwable ignore) {
                    // ignore
                }
            }
            running = false;
            sendRefreshedBroadcast();
        }
    }

    private void sendRefreshedBroadcast() {
        try {
            Intent done = new Intent(ACTION_REFRESHED);
            done.setPackage(getPackageName());
            sendBroadcast(done);
        } catch (Throwable ignore) {
            // ignore
        }
    }

    // ------------------------------------------------------------- network

    private static boolean isNetworkConnected(ConnectivityManager cm) {
        if (cm == null) {
            return false;
        }
        try {
            NetworkInfo ni = cm.getActiveNetworkInfo();
            return ni != null && ni.isConnected();
        } catch (Throwable t) {
            return false;
        }
    }

    /** Polls ConnectivityManager until connected or the absolute deadline passes. */
    private static boolean waitForNetwork(ConnectivityManager cm, long deadline) {
        while (true) {
            if (isNetworkConnected(cm)) {
                return true;
            }
            long remaining = deadline - SystemClock.elapsedRealtime();
            if (remaining <= 0) {
                return false;
            }
            SystemClock.sleep(Math.min(500L, remaining));
        }
    }

    /**
     * v1.3: give the fresh Wi-Fi route a short settle, then make sure a TCP
     * connection really opens before we start the 8 data requests.
     */
    private static void waitForInternet(ConnectivityManager cm, long deadline) {
        long remaining = deadline - SystemClock.elapsedRealtime();
        if (remaining <= 0) {
            return;
        }
        SystemClock.sleep(Math.min(WIFI_SETTLE_MS, remaining));
        while (true) {
            remaining = deadline - SystemClock.elapsedRealtime();
            if (remaining <= 0) {
                return;
            }
            if (isNetworkConnected(cm) && probeReady()) {
                return;
            }
            SystemClock.sleep(Math.min(500L, remaining));
        }
    }

    private static boolean probeReady() {
        try {
            Probe p = probe;
            return p != null && p.probe(PROBE_HOST, PROBE_PORT, PROBE_TIMEOUT_MS);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean tcpProbe(String host, int port, int timeoutMs) {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(host, port), timeoutMs);
            return true;
        } catch (Throwable t) {
            return false;
        } finally {
            try {
                s.close();
            } catch (Throwable ignore) {
                // ignore
            }
        }
    }

    // ------------------------------------------------------------- fetch

    private void refreshData(SharedPreferences prefs) {
        JSONObject base = new JSONObject();
        String cached = prefs.getString(KEY_CACHE, "");
        if (cached.length() > 0) {
            try {
                base = new JSONObject(cached);
            } catch (Exception e) {
                base = new JSONObject();
            }
        }

        List<String> errors = new ArrayList<String>();
        List<String> errorDetails = new ArrayList<String>();
        JSONObject result = base;

        String relayUrl = prefs.getString(KEY_RELAY, "").trim();
        boolean relayOk = false;
        if (relayUrl.length() > 0) {
            try {
                String body = Fetcher.httpGet(relayUrl);
                JSONObject rj = new JSONObject(body);
                JSONObject merged = JsonUtil.copy(base);
                JsonUtil.merge(merged, rj);
                result = merged;
                relayOk = true;
            } catch (Exception e) {
                errors.add("PC 중계");
                errorDetails.add("PC 중계: " + Fetcher.describeError(e));
            }
        }
        if (!relayOk) {
            result = Fetcher.refreshDirect(base, errors, errorDetails);
        }

        int attempted = relayUrl.length() > 0 ? DIRECT_SOURCES + 1 : DIRECT_SOURCES;
        boolean anySuccess = errors.size() < attempted;
        String errorCode;
        if (errors.size() == 0) {
            errorCode = "";
        } else if (!anySuccess) {
            errorCode = "ALL";
        } else {
            errorCode = join(errors, ",");
        }

        String detailText = join(errorDetails, "\n");
        if (detailText.length() > 700) {
            detailText = detailText.substring(0, 700) + "...";
        }

        String attemptText = hhmm(System.currentTimeMillis());
        if (anySuccess) {
            try {
                result.put("updated", attemptText);
            } catch (Exception ignore) {
                // ignore
            }
            prefs.edit()
                    .putString(KEY_CACHE, result.toString())
                    .putString(KEY_ERRORS, errorCode)
                    .putString(KEY_LAST_ERROR_DETAIL, detailText)
                    .putString(KEY_ATTEMPT, attemptText)
                    .commit();
        } else {
            prefs.edit()
                    .putString(KEY_ERRORS, "ALL")
                    .putString(KEY_LAST_ERROR_DETAIL, detailText)
                    .putString(KEY_ATTEMPT, attemptText)
                    .commit();
        }
    }

    private static String join(List<String> items, String sep) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) {
                sb.append(sep);
            }
            sb.append(items.get(i));
        }
        return sb.toString();
    }

    private static String hhmm(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return String.format(Locale.US, "%02d:%02d",
                Integer.valueOf(c.get(Calendar.HOUR_OF_DAY)), Integer.valueOf(c.get(Calendar.MINUTE)));
    }
}
