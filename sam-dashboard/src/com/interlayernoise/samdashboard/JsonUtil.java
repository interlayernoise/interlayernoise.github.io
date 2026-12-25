package com.interlayernoise.samdashboard;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Small null-safe helpers around org.json (the copy bundled with Android since API 1).
 */
final class JsonUtil {

    private JsonUtil() {
    }

    static double num(JSONObject o, String key, double def) {
        if (o == null || !o.has(key) || o.isNull(key)) {
            return def;
        }
        return toDouble(o.opt(key), def);
    }

    static double num(JSONArray a, int index, double def) {
        if (a == null || index < 0 || index >= a.length() || a.isNull(index)) {
            return def;
        }
        return toDouble(a.opt(index), def);
    }

    private static double toDouble(Object v, double def) {
        if (v instanceof Number) {
            return ((Number) v).doubleValue();
        }
        if (v instanceof String) {
            try {
                return Double.parseDouble(((String) v).trim());
            } catch (NumberFormatException e) {
                return def;
            }
        }
        return def;
    }

    static String str(JSONObject o, String key, String def) {
        if (o == null || !o.has(key) || o.isNull(key)) {
            return def;
        }
        Object v = o.opt(key);
        return v == null ? def : String.valueOf(v);
    }

    static JSONObject obj(JSONObject o, String key) {
        if (o == null || !o.has(key) || o.isNull(key)) {
            return null;
        }
        Object v = o.opt(key);
        return (v instanceof JSONObject) ? (JSONObject) v : null;
    }

    static JSONArray arr(JSONObject o, String key) {
        if (o == null || !o.has(key) || o.isNull(key)) {
            return null;
        }
        Object v = o.opt(key);
        return (v instanceof JSONArray) ? (JSONArray) v : null;
    }

    static boolean finite(double v) {
        return !Double.isNaN(v) && !Double.isInfinite(v);
    }

    /** put a JSON number only when it is finite (org.json rejects NaN/Infinity). */
    static void putNum(JSONObject o, String key, double v) throws org.json.JSONException {
        if (finite(v)) {
            o.put(key, v);
        }
    }

    /** Recursively merge {@code part} into {@code base}: objects merge, everything else replaces. */
    static void merge(JSONObject base, JSONObject part) {
        if (base == null || part == null) {
            return;
        }
        JSONArray names = part.names();
        if (names == null) {
            return;
        }
        for (int i = 0; i < names.length(); i++) {
            String k = names.optString(i, "");
            if (k.length() == 0) {
                continue;
            }
            Object pv = part.opt(k);
            if (pv == null) {
                continue;
            }
            Object bv = base.has(k) ? base.opt(k) : null;
            if (pv instanceof JSONObject && bv instanceof JSONObject) {
                merge((JSONObject) bv, (JSONObject) pv);
            } else {
                try {
                    base.put(k, pv);
                } catch (org.json.JSONException ignore) {
                    // ignore malformed key
                }
            }
        }
    }

    static JSONObject copy(JSONObject src) {
        JSONObject out = new JSONObject();
        merge(out, src);
        return out;
    }
}
