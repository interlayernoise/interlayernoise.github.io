package com.interlayernoise.samdashboard;

import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Parsed dashboard values (canonical JSON schema shared with relay/sam_relay.py)
 * plus every display string used by DashboardView.
 */
public final class DashboardData {

    /** 500-day rule baseline: Upbit KRW-BTC close on 2026-11-28. */
    public static final double BASE_PRICE = 80795000.0;
    public static final String BASE_LABEL = "₩80,795,000";
    public static final String FOOTER_NOTE = "과거 3·4차 저점: +23~32일 (약 -9.5% · 7,310만 원대)";

    // header
    public String updated = "";

    // battery (v1.7, not part of the cached JSON - filled in by DashboardActivity)
    public int batteryPercent = -1;
    public boolean batteryCharging;

    // weather
    public boolean hasWeather;
    public double temp = Double.NaN;
    public int humidity;
    public int precip;
    public int weatherCode;
    public String sky = "";
    public int tmin;
    public int tmax;

    // 4-day forecast
    public int forecastCount;
    public String[] fcDate = new String[] {"", "", "", ""};
    public String[] fcSky = new String[] {"", "", "", ""};
    public int[] fcMin = new int[4];
    public int[] fcMax = new int[4];

    // air
    public boolean hasAir;
    public double pm10 = Double.NaN;
    public double pm25 = Double.NaN;
    public String grade10 = "";
    public String grade25 = "";

    // fx
    public boolean hasFx;
    public double usdKrw = Double.NaN;
    public double usdChg = Double.NaN;
    public double gbpKrw = Double.NaN;
    public double gbpKrwChg = Double.NaN;
    public double gbpUsd = Double.NaN;
    public double gbpUsdChg = Double.NaN;
    public double jpy100 = Double.NaN;
    public double jpyChg = Double.NaN;

    // stocks
    public double kospi = Double.NaN;
    public double kospiChg = Double.NaN;
    public double sp500 = Double.NaN;
    public double sp500Chg = Double.NaN;

    // crypto
    public double upbitKrw = Double.NaN;
    public double upbitChg = Double.NaN;
    public double binanceUsd = Double.NaN;
    public double binanceChg = Double.NaN;

    // fear & greed
    public boolean hasFng;
    public int fngNow = -1;
    public String fngLabel = "";
    public int fngYesterday = -1;

    public void load(JSONObject root) {
        if (root == null) {
            return;
        }
        updated = JsonUtil.str(root, "updated", "");

        JSONObject w = JsonUtil.obj(root, "weather");
        if (w != null && JsonUtil.finite(JsonUtil.num(w, "temp", Double.NaN))) {
            hasWeather = true;
            temp = JsonUtil.num(w, "temp", Double.NaN);
            humidity = (int) Math.round(JsonUtil.num(w, "humidity", Double.NaN));
            precip = (int) Math.round(JsonUtil.num(w, "precip", 0));
            weatherCode = (int) Math.round(JsonUtil.num(w, "code", 0));
            sky = JsonUtil.str(w, "sky", "");
            tmin = (int) Math.round(JsonUtil.num(w, "tmin", Double.NaN));
            tmax = (int) Math.round(JsonUtil.num(w, "tmax", Double.NaN));
        }

        JSONArray fc = JsonUtil.arr(root, "forecast");
        forecastCount = 0;
        if (fc != null) {
            int n = Math.min(4, fc.length());
            for (int i = 0; i < n; i++) {
                JSONObject d = fc.optJSONObject(i);
                if (d == null) {
                    continue;
                }
                fcDate[forecastCount] = JsonUtil.str(d, "date", "");
                fcSky[forecastCount] = JsonUtil.str(d, "sky", "");
                fcMin[forecastCount] = (int) Math.round(JsonUtil.num(d, "tmin", Double.NaN));
                fcMax[forecastCount] = (int) Math.round(JsonUtil.num(d, "tmax", Double.NaN));
                forecastCount++;
            }
        }

        JSONObject a = JsonUtil.obj(root, "air");
        if (a != null) {
            pm10 = JsonUtil.num(a, "pm10", Double.NaN);
            pm25 = JsonUtil.num(a, "pm25", Double.NaN);
            grade10 = JsonUtil.str(a, "grade10", "");
            grade25 = JsonUtil.str(a, "grade25", "");
            if (grade10.length() == 0 && JsonUtil.finite(pm10)) {
                grade10 = Fetcher.pm10Grade(pm10);
            }
            if (grade25.length() == 0 && JsonUtil.finite(pm25)) {
                grade25 = Fetcher.pm25Grade(pm25);
            }
            hasAir = JsonUtil.finite(pm10) || JsonUtil.finite(pm25);
        }

        JSONObject fx = JsonUtil.obj(root, "fx");
        if (fx != null) {
            usdKrw = JsonUtil.num(fx, "usd_krw", Double.NaN);
            usdChg = JsonUtil.num(fx, "usd_chg", Double.NaN);
            gbpKrw = JsonUtil.num(fx, "gbp_krw", Double.NaN);
            gbpKrwChg = JsonUtil.num(fx, "gbp_krw_chg", Double.NaN);
            gbpUsd = JsonUtil.num(fx, "gbp_usd", Double.NaN);
            gbpUsdChg = JsonUtil.num(fx, "gbp_usd_chg", Double.NaN);
            jpy100 = JsonUtil.num(fx, "jpy_krw_100", Double.NaN);
            jpyChg = JsonUtil.num(fx, "jpy_chg", Double.NaN);
            hasFx = JsonUtil.finite(usdKrw) || JsonUtil.finite(gbpKrw)
                    || JsonUtil.finite(gbpUsd) || JsonUtil.finite(jpy100);
        }

        JSONObject s = JsonUtil.obj(root, "stocks");
        if (s != null) {
            kospi = JsonUtil.num(s, "kospi", Double.NaN);
            kospiChg = JsonUtil.num(s, "kospi_chg", Double.NaN);
            sp500 = JsonUtil.num(s, "sp500", Double.NaN);
            sp500Chg = JsonUtil.num(s, "sp500_chg", Double.NaN);
        }

        JSONObject c = JsonUtil.obj(root, "crypto");
        if (c != null) {
            upbitKrw = JsonUtil.num(c, "upbit_krw", Double.NaN);
            upbitChg = JsonUtil.num(c, "upbit_chg", Double.NaN);
            binanceUsd = JsonUtil.num(c, "binance_usd", Double.NaN);
            binanceChg = JsonUtil.num(c, "binance_chg", Double.NaN);
        }

        JSONObject f = JsonUtil.obj(root, "fng");
        if (f != null && JsonUtil.finite(JsonUtil.num(f, "now", Double.NaN))) {
            hasFng = true;
            fngNow = (int) Math.round(JsonUtil.num(f, "now", Double.NaN));
            fngLabel = JsonUtil.str(f, "label", "");
            fngYesterday = (int) Math.round(JsonUtil.num(f, "yesterday", Double.NaN));
        }
    }

    // ------------------------------------------------------------- derived

    /** Kimchi premium % = (Upbit KRW / (Binance USDT * USD/KRW) - 1) * 100 */
    public double kimp() {
        if (!JsonUtil.finite(upbitKrw) || !JsonUtil.finite(binanceUsd) || !JsonUtil.finite(usdKrw)
                || binanceUsd <= 0.0 || usdKrw <= 0.0) {
            return Double.NaN;
        }
        return ((upbitKrw / usdKrw) / binanceUsd - 1.0) * 100.0;
    }

    /** % vs the 500-day-rule baseline (Upbit KRW-BTC). */
    public double pctVsBase() {
        if (!JsonUtil.finite(upbitKrw)) {
            return Double.NaN;
        }
        return (upbitKrw / BASE_PRICE - 1.0) * 100.0;
    }

    public static int daysSinceBase(int year, int month, int day) {
        Calendar base = Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul"));
        base.clear();
        base.set(2026, Calendar.NOVEMBER, 28);
        Calendar now = Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul"));
        now.clear();
        now.set(year, month - 1, day);
        long diff = now.getTimeInMillis() - base.getTimeInMillis();
        return (int) Math.round(diff / 86400000.0);
    }

    // ---------------------------------------------------------- display text

    static final String DASH = "—";

    static String f2(double v) {
        return JsonUtil.finite(v) ? String.format(Locale.US, "%.2f", v) : DASH;
    }

    public String dateLine(int year, int month, int day, int dayOfWeek) {
        String[] dow = new String[] {"일", "월", "화", "수", "목", "금", "토"};
        return year + "년 " + month + "월 " + day + "일 (" + dow[dayOfWeek] + ")";
    }

    public String subtitle(String statusSuffix) {
        String t = updated.length() > 0 ? updated : "--:--";
        // v1.5: "30분 주기 갱신" label right of the update time (refresh runs every 30 min)
        String s = "서울 목동  ·  업데이트 " + t + "  ·  30분 주기 갱신";
        if (statusSuffix != null && statusSuffix.length() > 0) {
            s = s + "  ·  " + statusSuffix;
        }
        return s;
    }

    /** v1.7: "84%" (or "—%" until the sticky battery broadcast has been read). */
    public String batteryText() {
        if (batteryPercent < 0) {
            return "—%";
        }
        return Math.min(batteryPercent, 100) + "%";
    }

    public String tempText() {
        return hasWeather ? String.format(Locale.US, "%.1f°", temp) : DASH;
    }

    public String skyText() {
        return hasWeather && sky.length() > 0 ? sky : DASH;
    }

    public String humidityText() {
        if (!hasWeather) {
            return "습도 —% · 강수 —%";
        }
        return "습도 " + humidity + "% · 강수 " + precip + "%";
    }

    public String minMaxText() {
        if (!hasWeather) {
            return "최저 —°  /  최고 —°";
        }
        return "최저 " + tmin + "°  /  최고 " + tmax + "°";
    }

    public String pmText(double v) {
        return JsonUtil.finite(v) ? String.format(Locale.US, "%.0f", v) : DASH;
    }

    public String gradeText(String g) {
        return g != null && g.length() > 0 ? g : DASH;
    }

    public String fxUsdText() {
        return JsonUtil.finite(usdKrw) ? String.format(Locale.US, "₩%,.2f", usdKrw) : DASH;
    }

    public String fxGbpKrwText() {
        return JsonUtil.finite(gbpKrw) ? String.format(Locale.US, "₩%,.2f", gbpKrw) : DASH;
    }

    public String fxGbpUsdText() {
        return JsonUtil.finite(gbpUsd) ? String.format(Locale.US, "$%,.4f", gbpUsd) : DASH;
    }

    public String fxJpyText() {
        return JsonUtil.finite(jpy100) ? String.format(Locale.US, "₩%,.2f", jpy100) : DASH;
    }

    public static String pctText(double v) {
        return JsonUtil.finite(v) ? String.format(Locale.US, "%+.2f%%", v) : DASH;
    }

    public String kospiText() {
        return JsonUtil.finite(kospi) ? String.format(Locale.US, "%,.2f", kospi) : DASH;
    }

    public String sp500Text() {
        return JsonUtil.finite(sp500) ? String.format(Locale.US, "%,.2f", sp500) : DASH;
    }

    public String upbitText() {
        return JsonUtil.finite(upbitKrw) ? String.format(Locale.US, "₩%,.0f", upbitKrw) : DASH;
    }

    public String binanceText() {
        return JsonUtil.finite(binanceUsd) ? String.format(Locale.US, "$%,.2f", binanceUsd) : DASH;
    }

    public String kimpText() {
        double k = kimp();
        return JsonUtil.finite(k) ? String.format(Locale.US, "김프 %+.2f%%", k) : "김프 —";
    }

    public String fngNowText() {
        if (!hasFng) {
            return DASH;
        }
        return fngNow + "  " + fngLabel;
    }

    /** v2.0 landscape: the big number and its label are drawn separately. */
    public String fngNowNumText() {
        return hasFng ? String.valueOf(fngNow) : DASH;
    }

    public String fngLabelText() {
        return fngLabel != null ? fngLabel : "";
    }

    /** v2.0 landscape forecast card line: "-10° / 2°". */
    public String fcRangeText(int i) {
        return fcMin[i] + "° / " + fcMax[i] + "°";
    }

    public String fngYesterdayText() {
        return fngYesterday >= 0 ? "어제 " + fngYesterday : "어제 —";
    }

    public String baseLineText(int daysSinceBase) {
        String cur = JsonUtil.finite(upbitKrw) ? String.format(Locale.US, "₩%,.0f", upbitKrw) : DASH;
        return "500일 룰 (+" + daysSinceBase + "일째)  ·  기준 " + BASE_LABEL + " → " + cur;
    }

    /** v2.0 landscape: "비트코인 500일 룰 (+28일째)" heading above the rule box. */
    public String baseHeadText(int daysSinceBase) {
        return "비트코인 500일 룰 (+" + daysSinceBase + "일째)";
    }

    /** v2.0 landscape: "₩80,795,000 → ₩67,650,000" baseline -> current line. */
    public String baseNowText() {
        String cur = JsonUtil.finite(upbitKrw) ? String.format(Locale.US, "₩%,.0f", upbitKrw) : DASH;
        return BASE_LABEL + " → " + cur;
    }

    public String basePctText() {
        return JsonUtil.finite(pctVsBase()) ? String.format(Locale.US, "%+.2f%%", pctVsBase()) : DASH;
    }

    public String baseSubText() {
        double p = pctVsBase();
        return (JsonUtil.finite(p) && p < -9.5) ? "저점 구간 하회" : "기준 대비";
    }
}
