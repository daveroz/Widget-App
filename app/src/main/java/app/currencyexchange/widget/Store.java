package app.currencyexchange.widget;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

/** Settings + cached network data, all in one SharedPreferences file. */
final class Store {
    private Store() {}

    static final String[] DEF_CITIES = {"Mexico City", "Bucharest", "Brussels", "Charlotte", "Tokyo", "London",
            "New York", "Sydney"};
    static final String[] DEF_FROM = {"USD", "EUR", "GBP", "CHF", "CNY", "JPY"};

    static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }

    // ---- settings ----
    static String city(Context c, int i) { return sp(c).getString("city" + i, DEF_CITIES[i]); }

    /** How many world clocks the World clocks widget shows (2.26): one of {@link ClockView#COUNTS}, four at first. */
    static int clockCount(Context c) {
        int n = sp(c).getInt("clockCount", 4);
        for (int k : ClockView.COUNTS) if (k == n) return n;
        return 4;
    }

    static void setClockCount(Context c, int n) { sp(c).edit().putInt("clockCount", n).apply(); }
    /** How many currency rows are configured (4 by default, up to 6). The widget shows as many as fit. */
    static int count(Context c) { return Math.max(1, Math.min(DEF_FROM.length, sp(c).getInt("fxCount", 4))); }
    static void setCount(Context c, int n) { sp(c).edit().putInt("fxCount", Math.max(1, Math.min(DEF_FROM.length, n))).apply(); }

    static String from(Context c, int i) { return sp(c).getString("fx" + i, DEF_FROM[i]); }
    static String to(Context c) { return sp(c).getString("to", "COP"); }
    /** Visa fee as plain text, never with a trailing ".0" ("2", not "2.0"). */
    static String feeText(Context c) { return Util.cleanNum(sp(c).getString("feeTxt", "2")); }
    static double fee(Context c) {
        double v = Util.parseNum(feeText(c));
        return Double.isNaN(v) ? 2.0 : v;
    }
    /** SBB clock second hand: "smooth" (about 10 pictures a second), "second" (1 a second) or "minute" (none). */
    static String sbbMode(Context c) { return sp(c).getString("sbbMode", "smooth"); }
    /** Calendar widget: which of the next 5 events is shown. */
    static int calIdx(Context c) { return sp(c).getInt("calIdx", 0); }
    static void setCalIdx(Context c, int i) { sp(c).edit().putInt("calIdx", i).apply(); }

    /** Since 2.51 the app doesn't use where you are: the location and its weather saved before are erased. */
    static void forgetLocation(Context c) {
        if (sp(c).contains("devLat") || sp(c).contains("wx"))
            sp(c).edit().remove("devLat").remove("devLon").remove("wx").remove("wxTs").remove("wxErr").apply();
    }

    // ---- cache ----
    /** Last clock update result, shown in the app's Status card. */
    static void diag(Context c, String key, long when, String who, String err) {
        sp(c).edit().putLong(key + "At", when).putString(key + "Who", who).putString(key + "Msg", err == null ? "" : err).apply();
    }

    static long lastFetch(Context c) { return sp(c).getLong("lastFetch", 0L); }
    static void setLastFetch(Context c) { sp(c).edit().putLong("lastFetch", System.currentTimeMillis()).apply(); }

    /** When the market rates were last fetched (0 = never), which the converter shows as "updated". */
    static long marketAt(Context c) { return sp(c).getLong("mktTs", 0L); }
    static void setMarketAt(Context c) { sp(c).edit().putLong("mktTs", System.currentTimeMillis()).apply(); }

    private static String key(String s) { return s.trim().toLowerCase(Locale.ROOT); }

    static JSONObject geo(Context c, String city) {
        String s = sp(c).getString("geo_" + key(city), null);
        if (s == null) return null;
        try { return new JSONObject(s); } catch (Exception e) { return null; }
    }
    static void putGeo(Context c, String city, JSONObject o) {
        sp(c).edit().putString("geo_" + key(city), o.toString()).apply();
    }

    static double rate(Context c, String from, String to) {
        return Double.longBitsToDouble(sp(c).getLong("rate_" + key(from) + "_" + key(to), Double.doubleToLongBits(Double.NaN)));
    }
    static void putRate(Context c, String from, String to, double v) {
        sp(c).edit().putLong("rate_" + key(from) + "_" + key(to), Double.doubleToLongBits(v)).apply();
    }

    static double visa(Context c, String from, String to) {
        return Double.longBitsToDouble(sp(c).getLong("visa_" + key(from) + "_" + key(to), Double.doubleToLongBits(Double.NaN)));
    }
    static void putVisa(Context c, String from, String to, double v) {
        sp(c).edit().putLong("visa_" + key(from) + "_" + key(to), Double.doubleToLongBits(v)).apply();
    }

    /**
     * Daily market rates into the target currency, for the trend behind each row:
     * {"yyyy-MM-dd": {"usd": 3921.4, "eur": 4410.2, ...}, ...}; 0 marks a currency the source had no rate for.
     */
    static JSONObject hist(Context c, String to) {
        String s = sp(c).getString("hist_" + key(to), null);
        if (s != null) {
            try { return new JSONObject(s); } catch (Exception ignored) { }
        }
        return new JSONObject();
    }
    /** Saves the history for the target currency and drops histories of earlier targets. */
    static void putHist(Context c, String to, JSONObject o) {
        String k = "hist_" + key(to);
        SharedPreferences.Editor e = sp(c).edit();
        for (String old : sp(c).getAll().keySet()) if (old.startsWith("hist_") && !old.equals(k)) e.remove(old);
        e.putString(k, o.toString()).apply();
    }


    /** A clock city's sky as last fetched: {cloud cover %, WMO weather code}; null if never fetched. */
    static int[] sky(Context c, String city) {
        String s = sp(c).getString("sky|" + city, null);
        if (s == null) return null;
        try {
            JSONObject o = new JSONObject(s);
            return new int[]{o.optInt("cover", -1), o.optInt("code", -1), o.optInt("wind", -1)};
        } catch (Exception e) { return null; }
    }

    /** A city's sky now: {@code cover} % cloud, WMO weather {@code code}, {@code wind} km/h (-1 each when unknown). */
    static void putSky(Context c, String city, int cover, int code, int wind) {
        try {
            sp(c).edit().putString("sky|" + city, new JSONObject().put("cover", cover).put("code", code)
                    .put("wind", wind).toString()).apply();
        } catch (Exception ignored) { }
    }

    /** Whether the world clocks' skies move (stars, clouds, trees, planes): on unless turned off in the settings. */
    static boolean animateSkies(Context c) { return sp(c).getBoolean("animateSkies", true); }

    static void setAnimateSkies(Context c, boolean on) { sp(c).edit().putBoolean("animateSkies", on).apply(); }

}
