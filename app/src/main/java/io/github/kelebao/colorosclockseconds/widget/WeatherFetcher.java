package io.github.kelebao.colorosclockseconds.widget;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * vc435：Open-Meteo 天气 / 空气质量抓取。
 *
 * 只使用 Two endpoints（forecast + air-quality），全部按经纬度查询，不做城市手选。
 * 网络一律在单线程后台执行；成功写 weather_cache，失败只写 weather_error 并保留旧缓存，
 * 因此断网时组件仍显示最后一次成功的结果。
 */
public final class WeatherFetcher {
    public static final String PREFS = "clock_seconds_weather";
    public static final String KEY_LAT = "weather_lat";
    public static final String KEY_LON = "weather_lon";
    public static final String KEY_LOCATED_AT = "weather_located_at";
    public static final String KEY_CACHE = "weather_cache";
    public static final String KEY_ERROR = "weather_error";
    public static final String KEY_LAST_FETCH = "weather_last_fetch";

    /** 自动刷新最小间隔：60 分钟。 */
    public static final long MIN_INTERVAL_MS = 60L * 60L * 1000L;
    private static final int TIMEOUT_MS = 8000;
    private static final String FORECAST =
            "https://api.open-meteo.com/v1/forecast?latitude=%s&longitude=%s"
                    + "&current=temperature_2m,relative_humidity_2m,weather_code"
                    + "&hourly=temperature_2m&forecast_days=2&timezone=auto";
    private static final String AIR =
            "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=%s&longitude=%s"
                    + "&current=pm2_5,us_aqi,european_aqi";
    private static final String PLACE =
            "https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=%s&longitude=%s"
                    + "&localityLanguage=zh";

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "clockseconds-weather");
        t.setDaemon(true);
        return t;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private WeatherFetcher() {}

    public static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean hasLocation(Context context) {
        SharedPreferences sp = prefs(context);
        String lat = sp.getString(KEY_LAT, null);
        String lon = sp.getString(KEY_LON, null);
        if (lat == null || lon == null) return false;
        try {
            Double.parseDouble(lat);
            Double.parseDouble(lon);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static JSONObject cache(Context context) {
        String raw = prefs(context).getString(KEY_CACHE, null);
        if (raw == null) return null;
        try {
            return new JSONObject(raw);
        } catch (Throwable t) {
            return null;
        }
    }

    public static String error(Context context) {
        return prefs(context).getString(KEY_ERROR, null);
    }

    /** 主流程入口：无坐标或未到 30 分钟直接跳过，force=true 时忽略间隔。 */
    public static void fetchIfNeeded(Context context, boolean force) {
        fetchIfNeeded(context, force, null);
    }

    /** 带完成回调的版本（设置页预览需要刷新 UI）；回调保证在主线程。 */
    public static void fetchIfNeeded(Context context, boolean force, final Runnable onDone) {
        final Context app = context.getApplicationContext();
        final SharedPreferences sp = prefs(app);
        String lat = sp.getString(KEY_LAT, null);
        String lon = sp.getString(KEY_LON, null);
        if (lat == null || lon == null) {
            dispatch(onDone);
            return;
        }
        long last = sp.getLong(KEY_LAST_FETCH, 0L);
        if (!force && last > 0L && System.currentTimeMillis() - last < MIN_INTERVAL_MS) {
            dispatch(onDone);
            return;
        }
        final String fLat = lat, fLon = lon;
        EXEC.execute(() -> {
            boolean ok = false;
            try {
                JSONObject forecast = new JSONObject(http(String.format(FORECAST, fLat, fLon)));
                JSONObject air = null;
                try {
                    air = new JSONObject(http(String.format(AIR, fLat, fLon)));
                } catch (Throwable ignoredAir) {
                    // 空气质量失败不影响温度缓存：保留 pm25 = -1，UI 自动省略空气质量文字。
                }
                JSONObject compact = buildCache(forecast, air);
                // vc436：反地理名称失败不能影响天气本身；失败时沿用旧缓存里的 place。
                String place = "";
                try {
                    place = reverseGeocode(fLat, fLon);
                } catch (Throwable ignoredPlace) {
                }
                if (place != null && place.length() > 0) {
                    compact.put("place", place);
                } else {
                    JSONObject old = cache(app);
                    String oldPlace = old == null ? "" : old.optString("place", "");
                    if (oldPlace != null && oldPlace.length() > 0) compact.put("place", oldPlace);
                }
                sp.edit()
                        .putString(KEY_CACHE, compact.toString())
                        .putLong(KEY_LAST_FETCH, System.currentTimeMillis())
                        .remove(KEY_ERROR)
                        .apply();
                ok = true;
            } catch (Throwable t) {
                String msg = String.valueOf(t.getMessage() == null ? t : t.getMessage());
                if (msg.length() > 160) msg = msg.substring(0, 160);
                sp.edit().putString(KEY_ERROR, msg).apply();
            }
            WeatherClockWidgetProvider.refreshAll(app);
            if (onDone != null) MAIN.post(onDone);
            if (!ok) {
                // 失败也刷新一次：无缓存时组件应显示「天气暂不可用，点击重试」。
                WeatherClockWidgetProvider.refreshAll(app);
            }
        });
    }

    private static void dispatch(final Runnable r) {
        if (r != null) MAIN.post(r);
    }

    private static String http(String urlString) throws Exception {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlString).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(TIMEOUT_MS);
            conn.setReadTimeout(TIMEOUT_MS);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent", "ClockSeconds/1.3.8 (Android widget)");
            int code = conn.getResponseCode();
            if (code != 200) throw new IllegalStateException("HTTP " + code);
            InputStream in = conn.getInputStream();
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8), 4096);
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
                if (sb.length() > 262144) break;
            }
            reader.close();
            return sb.toString();
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** BigDataCloud 反地理：城市 → 一级行政区 → 街区，全部为空则返回空串。 */
    private static String reverseGeocode(String lat, String lon) throws Exception {
        JSONObject j = new JSONObject(http(String.format(PLACE, lat, lon)));
        String place = j.optString("city", "").trim();
        if (place.isEmpty()) place = j.optString("principalSubdivision", "").trim();
        if (place.isEmpty()) place = j.optString("locality", "").trim();
        return place;
    }

    /** 把两份 API 响应压成一份紧凑缓存：当前值 + 未来 12 小时温度 + 未来 24 小时范围。 */
    private static JSONObject buildCache(JSONObject forecast, JSONObject air) throws Exception {
        JSONObject out = new JSONObject();
        JSONObject current = forecast.optJSONObject("current");
        if (current != null) {
            out.put("temp", current.optDouble("temperature_2m", Double.NaN));
            out.put("humidity", current.optInt("relative_humidity_2m", -1));
            out.put("code", current.optInt("weather_code", -1));
        }
        out.put("pm25", -1.0);
        if (air != null) {
            JSONObject curAir = air.optJSONObject("current");
            if (curAir != null) out.put("pm25", curAir.optDouble("pm2_5", -1.0));
        }

        JSONObject hourly = forecast.optJSONObject("hourly");
        JSONArray times = hourly == null ? null : hourly.optJSONArray("time");
        JSONArray temps = hourly == null ? null : hourly.optJSONArray("temperature_2m");
        JSONArray next = new JSONArray();
        double lo = Double.NaN, hi = Double.NaN;
        if (times != null && temps != null && times.length() > 0) {
            String now = current == null ? "" : current.optString("time", "");
            int start = 0;
            for (int i = 0; i < times.length(); i++) {
                String t = times.optString(i, "");
                if (t.compareTo(now) >= 0) { start = i; break; }
                start = i;
            }
            int n12 = Math.min(12, times.length() - start);
            for (int i = 0; i < n12; i++) {
                next.put(round1(temps.optDouble(start + i, 0.0)));
            }
            int n24 = Math.min(24, times.length() - start);
            for (int i = 0; i < n24; i++) {
                double v = temps.optDouble(start + i, 0.0);
                if (Double.isNaN(lo) || v < lo) lo = v;
                if (Double.isNaN(hi) || v > hi) hi = v;
            }
        }
        out.put("hourly", next);
        out.put("lo", Double.isNaN(lo) ? 0 : round1(lo));
        out.put("hi", Double.isNaN(hi) ? 0 : round1(hi));
        out.put("fetchedAt", System.currentTimeMillis());
        return out;
    }

    private static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    /** WMO weather code → 中文短标签（需求指定的映射）。 */
    public static String conditionLabel(int code) {
        if (code == 0) return "晴";
        if (code == 1) return "少云";
        if (code == 2) return "多云";
        if (code == 3) return "阴";
        if (code == 45 || code == 48) return "雾";
        if (code >= 51 && code <= 57) return "毛毛雨";
        if (code >= 61 && code <= 67) return "雨";
        if (code >= 71 && code <= 77) return "雪";
        if (code >= 80 && code <= 82) return "阵雨";
        if (code >= 95 && code <= 99) return "雷阵雨";
        return "未知";
    }
}
