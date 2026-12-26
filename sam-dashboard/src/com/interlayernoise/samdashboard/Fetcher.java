package com.interlayernoise.samdashboard;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Fetches dashboard data and returns JSON fragments in the canonical schema
 * (the same schema the PC relay script serves).
 *
 * Plain http:// (Open-Meteo weather/air, Floatrates FX fallback) goes through
 * HttpURLConnection. https:// (Yahoo Finance, Upbit, Binance, alternative.me)
 * goes through TlsHttpClient (BouncyCastle TLS 1.2 over a raw socket).
 */
public final class Fetcher {

    public static final String OPEN_METEO_URL =
            "http://api.open-meteo.com/v1/forecast?latitude=37.526&longitude=126.866"
            + "&current=temperature_2m,relative_humidity_2m,weather_code"
            + "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max,weather_code"
            + "&timezone=Asia%2FSeoul&forecast_days=5";
    public static final String AIR_URL =
            "http://air-quality-api.open-meteo.com/v1/air-quality?latitude=37.526&longitude=126.866"
            + "&current=pm10,pm2_5&timezone=Asia%2FSeoul";
    public static final String FLOATRATES_URL = "http://www.floatrates.com/daily/usd.json";
    public static final String UPBIT_URL = "https://api.upbit.com/v1/ticker?markets=KRW-BTC";
    public static final String BINANCE_URL =
            "https://data-api.binance.vision/api/v3/ticker/24hr?symbol=BTCUSDT";
    public static final String FNG_URL = "https://api.alternative.me/fng/?limit=2";
    public static final String YAHOO_HOST = "query1.finance.yahoo.com";

    static final int TIMEOUT_MS = 12000;
    /** 공포탐욕 (api.alternative.me): 12s timeout (v1.4, was 20s) + 1 retry max. */
    static final int FNG_TIMEOUT_MS = 12000;

    private Fetcher() {
    }

    // ---------------------------------------------------------------- plain HTTP

    public static String httpGet(String urlStr) throws IOException {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(TIMEOUT_MS);
            conn.setReadTimeout(TIMEOUT_MS);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", TlsHttpClient.USER_AGENT);
            conn.setRequestProperty("Accept", "application/json, text/plain, */*");
            conn.setRequestProperty("Accept-Encoding", "identity");
            conn.setRequestProperty("Connection", "close");
            int code = conn.getResponseCode();
            InputStream is = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String text = is == null ? "" : readAll(is);
            if (code != 200) {
                throw new IOException("HTTP " + code + " for " + urlStr);
            }
            return text;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String readAll(InputStream is) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] tmp = new byte[4096];
        int n;
        try {
            while ((n = is.read(tmp, 0, tmp.length)) > 0) {
                b.write(tmp, 0, n);
            }
        } finally {
            try {
                is.close();
            } catch (IOException ignore) {
                // ignore
            }
        }
        return new String(b.toByteArray(), "UTF-8");
    }

    // -------------------------------------------------------------- weather / air

    public static JSONObject fetchWeather() throws Exception {
        JSONObject root = new JSONObject(httpGet(OPEN_METEO_URL));
        JSONObject cur = root.getJSONObject("current");
        JSONObject daily = root.getJSONObject("daily");

        double temp = JsonUtil.num(cur, "temperature_2m", Double.NaN);
        if (!JsonUtil.finite(temp)) {
            throw new IOException("weather: missing temperature");
        }
        int hum = (int) Math.round(JsonUtil.num(cur, "relative_humidity_2m", Double.NaN));
        int code = (int) Math.round(JsonUtil.num(cur, "weather_code", 0));

        double[] tmax = numArray(daily, "temperature_2m_max");
        double[] tmin = numArray(daily, "temperature_2m_min");
        double[] pop = numArray(daily, "precipitation_probability_max");
        double[] wcode = numArray(daily, "weather_code");
        JSONArray times = daily.getJSONArray("time");
        if (tmax.length == 0 || tmin.length == 0 || times.length() == 0) {
            throw new IOException("weather: missing daily data");
        }

        JSONObject w = new JSONObject();
        w.put("temp", temp);
        if (JsonUtil.finite(JsonUtil.num(cur, "relative_humidity_2m", Double.NaN))) {
            w.put("humidity", hum);
        }
        w.put("precip", pop.length > 0 && JsonUtil.finite(pop[0]) ? (int) Math.round(pop[0]) : 0);
        w.put("code", code);
        w.put("sky", wmoText(code));
        w.put("tmin", (int) Math.round(tmin[0]));
        w.put("tmax", (int) Math.round(tmax[0]));

        JSONArray forecast = new JSONArray();
        int n = Math.min(4, Math.min(times.length() - 1, Math.min(tmin.length - 1, tmax.length - 1)));
        for (int i = 1; i <= n; i++) {
            JSONObject day = new JSONObject();
            day.put("date", forecastDate(times.optString(i, "")));
            int c = (int) Math.round(wcode.length > i && JsonUtil.finite(wcode[i]) ? wcode[i] : 3);
            day.put("sky", truncate(wmoText(c), 4));
            day.put("tmin", (int) Math.round(tmin[i]));
            day.put("tmax", (int) Math.round(tmax[i]));
            forecast.put(day);
        }

        JSONObject out = new JSONObject();
        out.put("weather", w);
        out.put("forecast", forecast);
        return out;
    }

    public static JSONObject fetchAir() throws Exception {
        JSONObject root = new JSONObject(httpGet(AIR_URL));
        JSONObject cur = root.getJSONObject("current");
        double pm10 = JsonUtil.num(cur, "pm10", Double.NaN);
        double pm25 = JsonUtil.num(cur, "pm2_5", Double.NaN);
        if (!JsonUtil.finite(pm10) && !JsonUtil.finite(pm25)) {
            throw new IOException("air: empty");
        }
        JSONObject air = new JSONObject();
        if (JsonUtil.finite(pm10)) {
            air.put("pm10", pm10);
            air.put("grade10", pm10Grade(pm10));
        }
        if (JsonUtil.finite(pm25)) {
            air.put("pm25", pm25);
            air.put("grade25", pm25Grade(pm25));
        }
        JSONObject out = new JSONObject();
        out.put("air", air);
        return out;
    }

    private static double[] numArray(JSONObject o, String key) {
        JSONArray a = JsonUtil.arr(o, key);
        if (a == null) {
            return new double[0];
        }
        double[] out = new double[a.length()];
        for (int i = 0; i < a.length(); i++) {
            out[i] = JsonUtil.num(a, i, Double.NaN);
        }
        return out;
    }

    /** "2026-12-27" -> "12/27(일)" */
    static String forecastDate(String isoDate) {
        try {
            String[] p = isoDate.split("-");
            int y = Integer.parseInt(p[0]);
            int m = Integer.parseInt(p[1]);
            int d = Integer.parseInt(p[2]);
            java.util.Calendar cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Seoul"));
            cal.set(y, m - 1, d, 12, 0, 0);
            cal.set(java.util.Calendar.MILLISECOND, 0);
            String[] dow = new String[] {"일", "월", "화", "수", "목", "금", "토"};
            return m + "/" + d + "(" + dow[cal.get(java.util.Calendar.DAY_OF_WEEK) - 1] + ")";
        } catch (Exception e) {
            return isoDate;
        }
    }

    static String truncate(String s, int maxChars) {
        if (s == null) {
            return "";
        }
        if (s.length() <= maxChars) {
            return s;
        }
        return s.substring(0, maxChars);
    }

    static String wmoText(int code) {
        switch (code) {
            case 0: return "맑음";
            case 1: return "대체로 맑음";
            case 2: return "구름 조금";
            case 3: return "흐림";
            case 45: return "안개";
            case 48: return "짙은 안개";
            case 51: return "이슬비";
            case 53: return "이슬비";
            case 55: return "강한 이슬비";
            case 56: return "어는 이슬비";
            case 57: return "어는 이슬비";
            case 61: return "약한 비";
            case 63: return "비";
            case 65: return "강한 비";
            case 66: return "어는 비";
            case 67: return "어는 비";
            case 71: return "약한 눈";
            case 73: return "눈";
            case 75: return "많은 눈";
            case 77: return "싸락눈";
            case 80: return "소나기";
            case 81: return "소나기";
            case 82: return "강한 소나기";
            case 85: return "소낙눈";
            case 86: return "소낙눈";
            case 95: return "뇌우";
            case 96: return "뇌우";
            case 99: return "뇌우";
            default: return "흐림";
        }
    }

    static String pm10Grade(double v) {
        return v <= 30 ? "좋음" : (v <= 80 ? "보통" : (v <= 150 ? "나쁨" : "매우나쁨"));
    }

    static String pm25Grade(double v) {
        return v <= 15 ? "좋음" : (v <= 35 ? "보통" : (v <= 75 ? "나쁨" : "매우나쁨"));
    }

    // --------------------------------------------------------------------- FX

    /** 4 FX pairs + daily % from Yahoo Finance (one keep-alive TLS session). */
    public static JSONObject fetchYahooFx(TlsHttpClient yahoo) throws Exception {
        double[] usd = yahooQuote(yahoo, "KRW=X");
        double[] gbpkrw = yahooQuote(yahoo, "GBPKRW=X");
        double[] gbpusd = yahooQuote(yahoo, "GBPUSD=X");
        double[] jpykrw = yahooQuote(yahoo, "JPYKRW=X");
        if (!JsonUtil.finite(usd[0]) || !JsonUtil.finite(gbpkrw[0])
                || !JsonUtil.finite(gbpusd[0]) || !JsonUtil.finite(jpykrw[0])) {
            throw new IOException("yahoo fx: missing quote");
        }
        JSONObject fx = new JSONObject();
        JsonUtil.putNum(fx, "usd_krw", usd[0]);
        JsonUtil.putNum(fx, "usd_chg", usd[1]);
        JsonUtil.putNum(fx, "gbp_krw", gbpkrw[0]);
        JsonUtil.putNum(fx, "gbp_krw_chg", gbpkrw[1]);
        JsonUtil.putNum(fx, "gbp_usd", gbpusd[0]);
        JsonUtil.putNum(fx, "gbp_usd_chg", gbpusd[1]);
        JsonUtil.putNum(fx, "jpy_krw_100", jpykrw[0] * 100.0);
        JsonUtil.putNum(fx, "jpy_chg", jpykrw[1]);
        fx.put("source", "yahoo");
        JSONObject out = new JSONObject();
        out.put("fx", fx);
        return out;
    }

    /** Fallback FX from floatrates (plain HTTP, daily file, no % change). */
    public static JSONObject fetchFloatratesFx() throws Exception {
        JSONObject root = new JSONObject(httpGet(FLOATRATES_URL));
        double krw = JsonUtil.num(root.getJSONObject("krw"), "rate", Double.NaN);
        double gbp = JsonUtil.num(root.getJSONObject("gbp"), "rate", Double.NaN);
        double jpy = JsonUtil.num(root.getJSONObject("jpy"), "rate", Double.NaN);
        if (!JsonUtil.finite(krw) || !JsonUtil.finite(gbp) || !JsonUtil.finite(jpy)
                || gbp == 0.0 || jpy == 0.0) {
            throw new IOException("floatrates: missing rate");
        }
        JSONObject fx = new JSONObject();
        JsonUtil.putNum(fx, "usd_krw", krw);
        JsonUtil.putNum(fx, "gbp_krw", krw / gbp);
        JsonUtil.putNum(fx, "gbp_usd", 1.0 / gbp);
        JsonUtil.putNum(fx, "jpy_krw_100", krw / jpy * 100.0);
        fx.put("source", "floatrates");
        JSONObject out = new JSONObject();
        out.put("fx", fx);
        return out;
    }

    // ------------------------------------------------------------------ Yahoo

    /** Returns {price, changePercent} where changePercent is vs the previous daily close. */
    public static double[] yahooQuote(TlsHttpClient client, String symbol) throws Exception {
        String enc = URLEncoder.encode(symbol, "UTF-8");
        String body = client.get("/v8/finance/chart/" + enc + "?interval=1d&range=5d");
        JSONObject root = new JSONObject(body);
        JSONObject chart = JsonUtil.obj(root, "chart");
        JSONArray result = JsonUtil.arr(chart, "result");
        if (result == null || result.length() == 0) {
            throw new IOException("yahoo: no result for " + symbol);
        }
        JSONObject r0 = result.getJSONObject(0);
        JSONObject meta = JsonUtil.obj(r0, "meta");
        double price = JsonUtil.num(meta, "regularMarketPrice", Double.NaN);

        ArrayList<Double> closes = new ArrayList<Double>();
        JSONObject indicators = JsonUtil.obj(r0, "indicators");
        JSONArray quotes = JsonUtil.arr(indicators, "quote");
        if (quotes != null && quotes.length() > 0) {
            JSONArray close = JsonUtil.arr(quotes.getJSONObject(0), "close");
            if (close != null) {
                for (int i = 0; i < close.length(); i++) {
                    double c = JsonUtil.num(close, i, Double.NaN);
                    if (JsonUtil.finite(c)) {
                        closes.add(Double.valueOf(c));
                    }
                }
            }
        }
        if (!JsonUtil.finite(price) && closes.size() > 0) {
            price = closes.get(closes.size() - 1).doubleValue();
        }
        double prev = Double.NaN;
        if (closes.size() >= 2) {
            prev = closes.get(closes.size() - 2).doubleValue();
        } else {
            prev = JsonUtil.num(meta, "chartPreviousClose", Double.NaN);
        }
        double chg = (JsonUtil.finite(prev) && prev != 0.0 && JsonUtil.finite(price))
                ? (price / prev - 1.0) * 100.0 : Double.NaN;
        return new double[] {price, chg};
    }

    // ------------------------------------------------------------------ crypto

    public static JSONObject fetchUpbit() throws Exception {
        String body = TlsHttpClient.getOnce(UPBIT_URL, TIMEOUT_MS);
        JSONArray arr = new JSONArray(body);
        if (arr.length() == 0) {
            throw new IOException("upbit: empty");
        }
        JSONObject t = arr.getJSONObject(0);
        double price = JsonUtil.num(t, "trade_price", Double.NaN);
        if (!JsonUtil.finite(price)) {
            throw new IOException("upbit: missing trade_price");
        }
        double rate = JsonUtil.num(t, "signed_change_rate", Double.NaN);
        JSONObject crypto = new JSONObject();
        JsonUtil.putNum(crypto, "upbit_krw", price);
        JsonUtil.putNum(crypto, "upbit_chg", rate * 100.0);
        JSONObject out = new JSONObject();
        out.put("crypto", crypto);
        return out;
    }

    public static JSONObject fetchBinance() throws Exception {
        String body = TlsHttpClient.getOnce(BINANCE_URL, TIMEOUT_MS);
        JSONObject t = new JSONObject(body);
        double price = JsonUtil.num(t, "lastPrice", Double.NaN);
        if (!JsonUtil.finite(price)) {
            throw new IOException("binance: missing lastPrice");
        }
        JSONObject crypto = new JSONObject();
        JsonUtil.putNum(crypto, "binance_usd", price);
        JsonUtil.putNum(crypto, "binance_chg", JsonUtil.num(t, "priceChangePercent", Double.NaN));
        JSONObject out = new JSONObject();
        out.put("crypto", crypto);
        return out;
    }

    /**
     * Fear & Greed: at most 1 retry (2 attempts total) on a transient failure.
     *
     * v1.4: TlsHttpClient already retries bad_record_mac(20) / internal_error(80)
     * once on a fresh connection, so those alerts are NOT retried again here
     * (that would be up to 4 connections). Timeouts and other transient errors
     * still get the one retry.
     */
    public static JSONObject fetchFng() throws Exception {
        Exception first = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                return fetchFngOnce();
            } catch (Exception e) {
                if (first == null) {
                    first = e;
                }
                if (e instanceof IOException && TlsHttpClient.isRetryableAlert((IOException) e)) {
                    break; // already retried once inside TlsHttpClient
                }
                if (attempt == 0) {
                    try {
                        Thread.sleep(400L);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
        throw first;
    }

    private static JSONObject fetchFngOnce() throws Exception {
        String body = TlsHttpClient.getOnce(FNG_URL, FNG_TIMEOUT_MS);
        JSONObject root = new JSONObject(body);
        JSONArray data = root.getJSONArray("data");
        if (data.length() == 0) {
            throw new IOException("fng: empty");
        }
        JSONObject now = data.getJSONObject(0);
        double v = JsonUtil.num(now, "value", Double.NaN);
        if (!JsonUtil.finite(v)) {
            throw new IOException("fng: missing value");
        }
        JSONObject fng = new JSONObject();
        fng.put("now", (int) Math.round(v));
        fng.put("label", fngKo(JsonUtil.str(now, "value_classification", "")));
        if (data.length() > 1) {
            double y = JsonUtil.num(data.getJSONObject(1), "value", Double.NaN);
            if (JsonUtil.finite(y)) {
                fng.put("yesterday", (int) Math.round(y));
            }
        }
        JSONObject out = new JSONObject();
        out.put("fng", fng);
        return out;
    }

    static String fngKo(String en) {
        if (en == null) {
            return "";
        }
        if (en.equals("Extreme Fear")) {
            return "극단적 공포";
        }
        if (en.equals("Fear")) {
            return "공포";
        }
        if (en.equals("Neutral")) {
            return "중립";
        }
        if (en.equals("Greed")) {
            return "탐욕";
        }
        if (en.equals("Extreme Greed")) {
            return "극단적 탐욕";
        }
        return en;
    }

    // ------------------------------------------------------------- orchestration

    /**
     * Fetch everything directly from the device. Existing sections in
     * {@code base} are kept when a source fails; failed source labels are
     * appended to {@code errors}, and (when {@code errorDetails} is not null)
     * one short "label: Exception: message" line per failed source is appended
     * to {@code errorDetails} so the user can see the exact reason on the sam.
     */
    public static JSONObject refreshDirect(JSONObject base, List<String> errors) {
        return refreshDirect(base, errors, null);
    }

    public static JSONObject refreshDirect(JSONObject base, List<String> errors,
            List<String> errorDetails) {
        JSONObject merged = JsonUtil.copy(base);

        try {
            JsonUtil.merge(merged, fetchWeather());
        } catch (Exception e) {
            addError(errors, errorDetails, "날씨", e);
        }
        try {
            JsonUtil.merge(merged, fetchAir());
        } catch (Exception e) {
            addError(errors, errorDetails, "미세먼지", e);
        }

        boolean fxDone = false;
        Exception yahooFxError = null;
        TlsHttpClient yahoo = new TlsHttpClient(YAHOO_HOST, 443, TIMEOUT_MS);
        try {
            try {
                JsonUtil.merge(merged, fetchYahooFx(yahoo));
                fxDone = true;
            } catch (Exception e) {
                // fall through to floatrates below
                yahooFxError = e;
            }
            JSONObject stocks = new JSONObject();
            try {
                double[] q = yahooQuote(yahoo, "^KS11");
                if (JsonUtil.finite(q[0])) {
                    JsonUtil.putNum(stocks, "kospi", q[0]);
                    JsonUtil.putNum(stocks, "kospi_chg", q[1]);
                }
            } catch (Exception e) {
                addError(errors, errorDetails, "코스피", e);
            }
            try {
                double[] q = yahooQuote(yahoo, "^GSPC");
                if (JsonUtil.finite(q[0])) {
                    JsonUtil.putNum(stocks, "sp500", q[0]);
                    JsonUtil.putNum(stocks, "sp500_chg", q[1]);
                }
            } catch (Exception e) {
                addError(errors, errorDetails, "S&P 500", e);
            }
            if (stocks.length() > 0) {
                try {
                    JSONObject part = new JSONObject();
                    part.put("stocks", stocks);
                    JsonUtil.merge(merged, part);
                } catch (JSONException ignore) {
                    // cannot happen for a fresh object
                }
            }
        } finally {
            yahoo.close();
        }

        if (!fxDone) {
            try {
                JsonUtil.merge(merged, fetchFloatratesFx());
            } catch (Exception e) {
                errors.add("환율");
                if (errorDetails != null) {
                    String detail = "환율: " + describeError(e);
                    if (yahooFxError != null) {
                        detail += " (Yahoo: " + describeError(yahooFxError) + ")";
                    }
                    errorDetails.add(detail);
                }
            }
        }
        try {
            JsonUtil.merge(merged, fetchUpbit());
        } catch (Exception e) {
            addError(errors, errorDetails, "업비트", e);
        }
        try {
            JsonUtil.merge(merged, fetchBinance());
        } catch (Exception e) {
            addError(errors, errorDetails, "바이낸스", e);
        }
        try {
            JsonUtil.merge(merged, fetchFng());
        } catch (Exception e) {
            addError(errors, errorDetails, "공포탐욕", e);
        }
        return merged;
    }

    static void addError(List<String> errors, List<String> errorDetails, String label, Throwable e) {
        errors.add(label);
        if (errorDetails != null) {
            errorDetails.add(label + ": " + describeError(e));
        }
    }

    /**
     * Short single-line description for the settings dialog.
     *
     * v1.3: the v1.2 line only printed the outermost exception name + message
     * (e.g. {@code TlsFatalAlert: internal_error(80)}). BouncyCastle wraps the
     * real failure (a RuntimeException inside the handshake/record layer) as
     * the {@code cause}, so the message alone never told us what went wrong.
     * Now the full cause chain is printed, each link with its top stack frame:
     *
     *   TlsFatalAlert: internal_error(80) [sam.bc.tls.TlsProtocol.safeReadRecord]
     *     <- IllegalArgumentException: msg [sam.bc...X.y]
     *
     * BC classes are compiled without line numbers, so the frame shows only
     * Class.method for them; our own classes also show :line.
     */
    static String describeError(Throwable e) {
        if (e == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        Throwable t = e;
        int depth = 0;
        while (t != null && depth < 4) {
            if (depth > 0) {
                sb.append(" <- ");
            }
            String name = t.getClass().getSimpleName();
            if (name == null || name.length() == 0) {
                name = t.getClass().getName();
            }
            sb.append(name);
            String msg = t.getMessage();
            if (msg != null) {
                msg = msg.replace('\r', ' ').replace('\n', ' ').trim();
                if (msg.length() > 90) {
                    msg = msg.substring(0, 90) + "...";
                }
                if (msg.length() > 0) {
                    sb.append(": ").append(msg);
                }
            }
            StackTraceElement[] trace = t.getStackTrace();
            if (trace != null && trace.length > 0) {
                StackTraceElement f = trace[0];
                sb.append(" [").append(f.getClassName()).append('.').append(f.getMethodName());
                if (f.getLineNumber() > 0) {
                    sb.append(':').append(f.getLineNumber());
                }
                sb.append(']');
            }
            Throwable cause = t.getCause();
            if (cause == t) {
                break;
            }
            t = cause;
            depth++;
        }
        String out = sb.toString();
        if (out.length() > 240) {
            out = out.substring(0, 240) + "...";
        }
        return out;
    }
}
