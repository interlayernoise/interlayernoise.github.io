package com.interlayernoise.samdashboard;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

import org.json.JSONObject;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.text.InputType;
import android.view.Menu;
import android.view.MenuItem;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Full-screen E-Ink dashboard activity.
 *
 * - refreshes every 15 minutes while in the foreground (Handler)
 * - manual refresh: tap the 새로고침 button (or MENU -> 지금 새로고침)
 * - tap the date/title area (or MENU -> PC 중계 주소 설정) to enter an
 *   optional PC relay URL, e.g. http://192.168.0.10:8080/data.json
 * - last good values are cached in SharedPreferences; a failed source keeps
 *   the previous value and the header shows a small status note.
 */
public class DashboardActivity extends Activity implements DashboardView.Listener {

    private static final long AUTO_REFRESH_MS = 15L * 60L * 1000L; // 15 minutes

    private static final String PREFS = "sam_dashboard";
    private static final String KEY_CACHE = "cache_json";
    private static final String KEY_RELAY = "relay_url";
    private static final String KEY_ERRORS = "last_errors";
    private static final String KEY_ATTEMPT = "last_attempt";

    /** Direct sources: 날씨, 미세먼지, 환율, 코스피, S&P 500, 업비트, 바이낸스, 공포탐욕 */
    private static final int DIRECT_SOURCES = 8;

    private DashboardView view;
    private final Handler ui = new Handler();
    private SharedPreferences prefs;

    private JSONObject cacheJson = new JSONObject();
    private boolean hasCache;
    private volatile boolean refreshing;
    private boolean resumed;

    private String lastErrors = "";
    private String lastErrorDetail = "";

    private final Runnable autoRefreshTask = new Runnable() {
        public void run() {
            startRefresh();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);

        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        view = new DashboardView(this);
        view.setListener(this);
        setContentView(view);

        loadCache();
        refreshUi();
        startRefresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        ui.removeCallbacks(autoRefreshTask);
        ui.postDelayed(autoRefreshTask, AUTO_REFRESH_MS);
    }

    @Override
    protected void onPause() {
        resumed = false;
        ui.removeCallbacks(autoRefreshTask);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacks(autoRefreshTask);
        super.onDestroy();
    }

    // ------------------------------------------------------------- menu

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, 1, 0, "지금 새로고침");
        menu.add(0, 2, 1, "PC 중계 주소 설정");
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
        lastErrorDetail = lastErrors;
        refreshUi();
    }

    private void refreshUi() {
        DashboardData d = new DashboardData();
        d.load(cacheJson);
        view.setDashboardData(d);
        view.setStatusSuffix(statusSuffix());
    }

    private String statusSuffix() {
        if (refreshing) {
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

    private synchronized void startRefresh() {
        if (refreshing) {
            return;
        }
        refreshing = true;
        ui.post(new Runnable() {
            public void run() {
                refreshUi();
            }
        });
        Thread t = new Thread(new Runnable() {
            public void run() {
                doRefresh();
            }
        }, "sam-refresh");
        t.start();
    }

    private void doRefresh() {
        JSONObject base = JsonUtil.copy(cacheJson);
        List<String> errors = new ArrayList<String>();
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
            }
        }
        if (!relayOk) {
            result = Fetcher.refreshDirect(base, errors);
        }

        int attempted = relayUrl.length() > 0 ? DIRECT_SOURCES + 1 : DIRECT_SOURCES;
        boolean anySuccess = errors.size() < attempted;
        final String errorCode;
        if (errors.size() == 0) {
            errorCode = "";
        } else if (!anySuccess) {
            errorCode = "ALL";
        } else {
            errorCode = join(errors, ",");
        }

        long now = System.currentTimeMillis();
        final String attemptText = hhmm(now);
        if (anySuccess) {
            try {
                result.put("updated", attemptText);
            } catch (Exception ignore) {
                // ignore
            }
            prefs.edit()
                    .putString(KEY_CACHE, result.toString())
                    .putString(KEY_ERRORS, errorCode)
                    .putString(KEY_ATTEMPT, attemptText)
                    .commit();
        } else {
            prefs.edit()
                    .putString(KEY_ERRORS, "ALL")
                    .putString(KEY_ATTEMPT, attemptText)
                    .commit();
        }

        final JSONObject finalResult = result;
        final boolean finalSuccess = anySuccess;
        ui.post(new Runnable() {
            public void run() {
                if (finalSuccess) {
                    cacheJson = finalResult;
                    hasCache = true;
                }
                lastErrors = errorCode;
                lastErrorDetail = errorCode;
                refreshing = false;
                refreshUi();
                ui.removeCallbacks(autoRefreshTask);
                if (resumed) {
                    ui.postDelayed(autoRefreshTask, AUTO_REFRESH_MS);
                }
            }
        });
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
            state = "일부 실패: " + lastErrorDetail;
        }

        TextView info = new TextView(this);
        info.setText("PC 중계 주소를 넣으면 기기 대신 PC가 시세를 받아 옵니다.\n"
                + "비워 두면 기기에서 직접 https 로 연결합니다.\n\n"
                + "마지막 시도: " + prefs.getString(KEY_ATTEMPT, "-") + "\n"
                + "상태: " + state);
        info.setTextSize(12);

        int pad = (int) (14 * getResources().getDisplayMetrics().density);
        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setPadding(pad, pad / 2, pad, 0);
        ll.addView(info);
        ll.addView(et);

        new AlertDialog.Builder(this)
                .setTitle("설정 · PC 중계")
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
                        prefs.edit().putString(KEY_RELAY, url).commit();
                        startRefresh();
                    }
                })
                .setNeutralButton("지우기", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {
                        prefs.edit().putString(KEY_RELAY, "").commit();
                        startRefresh();
                    }
                })
                .setNegativeButton("닫기", null)
                .show();
    }
}
