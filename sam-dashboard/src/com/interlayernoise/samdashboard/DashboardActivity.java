package com.interlayernoise.samdashboard;

import org.json.JSONObject;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.view.Menu;
import android.view.MenuItem;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Full-screen E-Ink dashboard activity.
 *
 * - refreshes every 30 minutes via AlarmManager (ELAPSED_REALTIME_WAKEUP ->
 *   RefreshAlarmReceiver -> RefreshService), also while the device sleeps
 * - "절전 모드 (딥슬립 허용)" (default ON): no FLAG_KEEP_SCREEN_ON, the screen
 *   may sleep; turning it OFF keeps the screen on (fallback for sam firmware
 *   screensavers)
 * - "갱신 때만 와이파이 켜기" (default ON): RefreshService briefly turns Wi-Fi
 *   on for each refresh and off again when done
 * - manual refresh: tap the 새로고침 button (or MENU -> 지금 새로고침) - same
 *   RefreshService path
 * - tap the date/title area (or MENU) for the hidden settings dialog:
 *   the two checkboxes above + optional PC relay URL
 * - last good values are cached in SharedPreferences; onResume always reloads
 *   the latest cache, and RefreshService's broadcast redraws while visible.
 */
public class DashboardActivity extends Activity implements DashboardView.Listener {

    private static final String PREFS = RefreshService.PREFS;
    private static final String KEY_CACHE = RefreshService.KEY_CACHE;
    private static final String KEY_RELAY = RefreshService.KEY_RELAY;
    private static final String KEY_ERRORS = RefreshService.KEY_ERRORS;
    private static final String KEY_LAST_ERROR_DETAIL = RefreshService.KEY_LAST_ERROR_DETAIL;
    private static final String KEY_ATTEMPT = RefreshService.KEY_ATTEMPT;
    private static final String KEY_DEEP_SLEEP = RefreshService.KEY_DEEP_SLEEP;
    private static final String KEY_AUTO_WIFI = RefreshService.KEY_AUTO_WIFI;

    private DashboardView view;
    private SharedPreferences prefs;

    private JSONObject cacheJson = new JSONObject();
    private boolean hasCache;
    private boolean receiverRegistered;

    // v1.7: battery icon + % left of the 새로고침 button (sticky battery broadcast)
    private BatteryInfo battery = BatteryInfo.UNKNOWN;
    private boolean batteryReceiverRegistered;

    private String lastErrors = "";

    private final BroadcastReceiver refreshedReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            loadCache();
        }
    };

    /** v1.7: plugging / unplugging the charger (or a level change) redraws right away. */
    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            BatteryInfo b = BatteryInfo.fromIntent(intent);
            if (!b.sameAs(battery)) {
                battery = b;
                refreshUi();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);

        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        applyScreenFlag();

        view = new DashboardView(this);
        view.setListener(this);
        setContentView(view);

        loadCache(); // also reads the sticky battery state (v1.7)
        RefreshService.start(this, RefreshService.TRIGGER_LAUNCH);
        refreshUi(); // show the "불러오는 중…" / "갱신 중…" note right away
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!receiverRegistered) {
            try {
                registerReceiver(refreshedReceiver, new IntentFilter(RefreshService.ACTION_REFRESHED));
                receiverRegistered = true;
            } catch (Throwable ignore) {
                receiverRegistered = false;
            }
        }
        if (!batteryReceiverRegistered) {
            try {
                registerReceiver(batteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                batteryReceiverRegistered = true;
            } catch (Throwable ignore) {
                batteryReceiverRegistered = false;
            }
        }
        // v1.4: a leftover "refresh running" marker (process killed mid-refresh)
        // must not leave "갱신 중…" on screen if nothing is actually running.
        try {
            RefreshService.clearStaleRunningMarker(prefs);
        } catch (Throwable ignore) {
            // ignore
        }
        // Always redraw the latest cached values: the alarm may have refreshed
        // while the screen was asleep.
        loadCache();
        RefreshAlarmReceiver.ensureScheduled(this);
    }

    @Override
    protected void onPause() {
        if (receiverRegistered) {
            try {
                unregisterReceiver(refreshedReceiver);
            } catch (Throwable ignore) {
                // ignore
            }
            receiverRegistered = false;
        }
        if (batteryReceiverRegistered) {
            try {
                unregisterReceiver(batteryReceiver);
            } catch (Throwable ignore) {
                // ignore
            }
            batteryReceiverRegistered = false;
        }
        super.onPause();
    }

    // ------------------------------------------------------------- menu

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, 1, 0, "지금 새로고침");
        menu.add(0, 2, 1, "설정 (절전 · PC 중계)");
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == 1) {
            startRefresh();
            return true;
        }
        if (item.getItemId() == 2) {
            showSettingsDialog();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    // ----------------------------------------------------- view callbacks

    public void onRefreshTap() {
        startRefresh();
    }

    public void onTitleTap() {
        showSettingsDialog();
    }

    // --------------------------------------------------------- cache/ui

    private void loadCache() {
        // v1.7: the battery state is a sticky broadcast - read the latest on
        // every cache load (onResume, launch and after RefreshService finishes).
        battery = readBattery();
        String s = prefs.getString(KEY_CACHE, "");
        if (s.length() > 0) {
            try {
                cacheJson = new JSONObject(s);
                hasCache = true;
            } catch (Exception e) {
                cacheJson = new JSONObject();
                hasCache = false;
            }
        }
        lastErrors = prefs.getString(KEY_ERRORS, "");
        refreshUi();
    }

    private void refreshUi() {
        DashboardData d = new DashboardData();
        d.load(cacheJson);
        d.batteryPercent = battery.percent;
        d.batteryCharging = battery.charging;
        view.setDashboardData(d);
        view.setStatusSuffix(statusSuffix());
    }

    /** v1.7: sticky battery broadcast, falling back to the snapshot RefreshService saved. */
    private BatteryInfo readBattery() {
        BatteryInfo b = BatteryInfo.read(this);
        if (b.percent < 0) {
            int p = prefs.getInt(RefreshService.KEY_BATTERY_PERCENT, -1);
            boolean c = prefs.getBoolean(RefreshService.KEY_BATTERY_CHARGING, false);
            if (p >= 0) {
                return new BatteryInfo(p, c);
            }
        }
        return b;
    }

    private String statusSuffix() {
        // RefreshService.isRunning() (v1.4) is false for a stale in-progress
        // flag (older than STALE_RUN_MS), so "갱신 중…" can never stick.
        if (RefreshService.isRunning()) {
            return hasCache ? "갱신 중…" : "불러오는 중…";
        }
        if (lastErrors.length() == 0) {
            return "";
        }
        if (lastErrors.equals("ALL")) {
            return hasCache ? "오프라인 · 이전 값" : "연결 실패";
        }
        return "일부 오류";
    }

    // --------------------------------------------------------- refresh

    private void startRefresh() {
        RefreshService.start(this, RefreshService.TRIGGER_MANUAL);
        refreshUi();
    }

    private void applyScreenFlag() {
        boolean deepSleep = prefs.getBoolean(KEY_DEEP_SLEEP, true);
        if (deepSleep) {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    // --------------------------------------------------------- settings

    private void showSettingsDialog() {
        final EditText et = new EditText(this);
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        et.setHint("http://192.168.0.10:8080/data.json");
        et.setText(prefs.getString(KEY_RELAY, ""));

        String state;
        if (lastErrors.length() == 0) {
            state = "정상";
        } else if (lastErrors.equals("ALL")) {
            state = "모두 실패 (이전 값 표시)";
        } else {
            state = "일부 실패: " + lastErrors;
        }

        TextView info = new TextView(this);
        String detail = prefs.getString(KEY_LAST_ERROR_DETAIL, "");
        info.setText("30분마다 깨어나 새로고침합니다.\n\n"
                + "PC 중계 주소를 넣으면 기기 대신 PC가 시세를 받아 옵니다.\n"
                + "비워 두면 기기에서 직접 https 로 연결합니다.\n\n"
                + "마지막 시도: " + prefs.getString(KEY_ATTEMPT, "-") + "\n"
                + "상태: " + state
                + (detail.length() > 0 ? "\n상세: " + detail : ""));
        info.setTextSize(12);

        final CheckBox cbDeepSleep = new CheckBox(this);
        cbDeepSleep.setText("절전 모드 (딥슬립 허용)");
        cbDeepSleep.setChecked(prefs.getBoolean(KEY_DEEP_SLEEP, true));

        final CheckBox cbAutoWifi = new CheckBox(this);
        cbAutoWifi.setText("갱신 때만 와이파이 켜기");
        cbAutoWifi.setChecked(prefs.getBoolean(KEY_AUTO_WIFI, true));

        TextView hint = new TextView(this);
        hint.setText("절전 모드가 켜지면 화면이 꺼져도 30분마다 깨어나 갱신합니다.\n"
                + "sam 기본 화면보호기가 대시보드 위에 덮이면 절전 모드를 끄세요(화면 항상 켜짐).");
        hint.setTextSize(11);

        int pad = (int) (14 * getResources().getDisplayMetrics().density);
        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setPadding(pad, pad / 2, pad, 0);
        ll.addView(info);
        ll.addView(cbDeepSleep);
        ll.addView(cbAutoWifi);
        ll.addView(hint);
        ll.addView(et);

        new AlertDialog.Builder(this)
                .setTitle("설정 · 절전 · PC 중계")
                .setView(ll)
                .setPositiveButton("저장", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {
                        String url = et.getText().toString().trim();
                        if (url.length() > 0) {
                            if (url.indexOf("://") < 0) {
                                url = "http://" + url;
                            }
                            int schemeEnd = url.indexOf("://") + 3;
                            if (url.indexOf('/', schemeEnd) < 0) {
                                url = url + "/data.json";
                            }
                        }
                        saveSettings(url, cbDeepSleep.isChecked(), cbAutoWifi.isChecked());
                        startRefresh();
                    }
                })
                .setNeutralButton("지우기", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {
                        saveSettings("", cbDeepSleep.isChecked(), cbAutoWifi.isChecked());
                        startRefresh();
                    }
                })
                .setNegativeButton("닫기", null)
                .show();
    }

    private void saveSettings(String relayUrl, boolean deepSleep, boolean autoWifi) {
        boolean wasDeepSleep = prefs.getBoolean(KEY_DEEP_SLEEP, true);
        prefs.edit()
                .putString(KEY_RELAY, relayUrl)
                .putBoolean(KEY_DEEP_SLEEP, deepSleep)
                .putBoolean(KEY_AUTO_WIFI, autoWifi)
                .commit();
        if (wasDeepSleep != deepSleep) {
            applyScreenFlag();
        }
        // The alarm is used in both modes; just make sure one is pending.
        RefreshAlarmReceiver.ensureScheduled(this);
    }
}
