package io.github.kelebao.colorosclockseconds.widget;

import io.github.kelebao.colorosclockseconds.R;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.TextPaint;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** vc509: 浅黄绿复古天气时钟，一比一按 2560x1080 设计稿坐标绘制，数据实时。 */
public final class LimeWeatherClockWidgetProvider extends AppWidgetProvider {
    private static final String ACTION_FETCH =
            "io.github.kelebao.colorosclockseconds.widget.LIME_WEATHER_FETCH";
    private static final int REQ_FETCH = 2501;
    private static final long FETCH_INTERVAL = 60L * 60L * 1000L;
    static final String ACTION_TICK =
            "io.github.kelebao.colorosclockseconds.widget.LIME_TICK";
    public static final String ACTION_FAST_TICK =
            "io.github.kelebao.colorosclockseconds.widget.LIME_FAST_TICK";
    private static final int RC_TICK = 2511;
    private static final int RC_FAST_TICK = 2512;
    private static final long WATCHDOG_INTERVAL_MS = 15L * 60L * 1000L;
    private static volatile long sLastFastRefreshAt = 0L;
    private static final Object LOCK = new Object();
    private static final java.util.HashMap<String, Bitmap> CACHE = new java.util.HashMap<>();

    private static final int W = 2560;
    private static final int H = 1080;
    private static final int BG = 0xFFE9FDB3;
    private static final int DARK = 0xFF18442E;
    private static final int YELLOW = 0xFFF4C84A;
    private static final int CREAM = 0xFFFBF9EA;
    private static final int CLOUD = 0xFF8CC9E8;
    private static final int LINE = 0xFFC1DA97;
    private static Bitmap sCatBitmap = null;

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String action = intent == null ? null : intent.getAction();
        Context app = context == null ? null : context.getApplicationContext();
        if (app == null) return;
        if (ACTION_FAST_TICK.equals(action)) {
            if (!screenOn(app)) { cancelFastTick(app); return; }
            if (!hasWidgets(app)) { cancelAll(app); return; }
            refreshTime(app);
            scheduleFastTick(app);
            return;
        }
        if (ACTION_TICK.equals(action)) {
            if (!hasWidgets(app)) { cancelAll(app); return; }
            refreshAll(app);
            ensureService(app);
            nudgeRefresh(app);
            scheduleFastTick(app);
            scheduleWatchdog(app);
            scheduleFetch(app);
            return;
        }
        if (ACTION_FETCH.equals(action)) {
            if (!hasWidgets(app)) { cancelAll(app); return; }
            WeatherFetcher.fetchIfNeeded(app, false, () -> refreshAll(app));
            return;
        }
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                || Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_USER_UNLOCKED.equals(action)) {
            refreshAll(app);
            ensureService(app);
            nudgeRefresh(app);
            scheduleFastTick(app);
            scheduleWatchdog(app);
            scheduleFetch(app);
            WeatherFetcher.fetchIfNeeded(app, false, () -> refreshAll(app));
            return;
        }
        if (Intent.ACTION_SCREEN_ON.equals(action)
                || Intent.ACTION_USER_PRESENT.equals(action)
                || Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
            refreshAll(app);
            DesktopClockWidgetProvider.startRefresh(app);
            resumeFastTick(app);
            return;
        }
        refreshAll(app);
        ensureService(app);
        scheduleFastTick(app);
        scheduleWatchdog(app);
        scheduleFetch(app);
        DesktopClockWidgetProvider.startRefresh(app);
        WeatherFetcher.fetchIfNeeded(app, false, () -> refreshAll(app));
    }

    @Override
    public void onEnabled(Context context) {
        super.onEnabled(context);
        if (!hasWidgets(context)) return;
        WeatherFetcher.fetchIfNeeded(context, false, () -> refreshAll(context));
        ensureService(context);
        nudgeRefresh(context);
        scheduleFastTick(context);
        scheduleWatchdog(context);
        scheduleFetch(context);
    }

    @Override
    public void onDisabled(Context context) {
        cancelFastTick(context);
        cancelWatchdog(context);
        cancelFetch(context);
        super.onDisabled(context);
    }

    @Override
    public void onDeleted(Context context, int[] appWidgetIds) {
        super.onDeleted(context, appWidgetIds);
        if (ids(context).length == 0) {
            cancelFastTick(context);
            cancelWatchdog(context);
            cancelFetch(context);
        }
    }

        @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager,
                                          int appWidgetId, Bundle newOptions) {
        updateOne(context, manager, appWidgetId, newOptions);
    }

    public static boolean hasWidgets(Context context) {
        if (context == null) return false;
        AppWidgetManager m = AppWidgetManager.getInstance(context);
        if (m == null) return false;
        return m.getAppWidgetIds(new ComponentName(context, LimeWeatherClockWidgetProvider.class)).length > 0;
    }

    public static void refreshAll(Context context) {
        if (context == null) return;
        AppWidgetManager m = AppWidgetManager.getInstance(context);
        if (m == null) return;
        int[] ids = m.getAppWidgetIds(new ComponentName(context, LimeWeatherClockWidgetProvider.class));
        for (int id : ids) updateOne(context, m, id, null);
        if (ids.length == 0) cancelFetch(context);
    }

    /** 秒级路径：静态层走缓存，仅复制并重画时间文字；同秒去重。 */
    public static void refreshTime(Context context) {
        if (context == null) return;
        long now = System.currentTimeMillis();
        if (now - sLastFastRefreshAt < 700L) return;
        AppWidgetManager m = AppWidgetManager.getInstance(context);
        if (m == null) return;
        int[] all = ids(context);
        if (all.length == 0) return;
        String hms = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(now));
        for (int id : all) {
            try {
                int[] size = sizeDp(m, id, null);
                float density = Math.max(1f, context.getResources().getDisplayMetrics().density);
                int w = Math.max(16, Math.round(size[0] * density));
                int h = Math.max(16, Math.round(size[1] * density));
                RemoteViews views = buildViews(context, w, h);
                views.setImageViewBitmap(R.id.lime_art, render(context, w, h, hms));
                m.updateAppWidget(id, views);
            } catch (Throwable ignored) {
                // 单个组件失败不影响其余组件；下一次 tick 会重试。
            }
        }
        sLastFastRefreshAt = now;
    }

    private static void updateOne(Context context, AppWidgetManager manager, int id, Bundle options) {
        if (context == null || manager == null) return;
        int[] size = sizeDp(manager, id, options);
        float density = Math.max(1f, context.getResources().getDisplayMetrics().density);
        int w = Math.max(16, Math.round(size[0] * density));
        int h = Math.max(16, Math.round(size[1] * density));
        RemoteViews views = buildViews(context, w, h);
        views.setImageViewBitmap(R.id.lime_art, render(context, w, h, null));
        manager.updateAppWidget(id, views);
    }

        public static RemoteViews buildPreviewViews(Context context, int widthDp, int heightDp) {
        float density = Math.max(1f, context.getResources().getDisplayMetrics().density);
        int w = Math.max(16, Math.round(widthDp * density));
        int h = Math.max(16, Math.round(heightDp * density));
        RemoteViews views = buildViews(context, w, h);
        views.setImageViewBitmap(R.id.lime_art, render(context, w, h, null));
        return views;
    }

    private static RemoteViews buildViews(Context context, int w, int h) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_lime_weather);
        int[] f = frame(w, h);
        views.setViewPadding(R.id.lime_root, 0, 0, 0, 0);
        Intent open = new Intent(context, io.github.kelebao.colorosclockseconds.settings.WeatherWidgetActivity.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        views.setOnClickPendingIntent(R.id.lime_root, PendingIntent.getActivity(context, 2502, open, flags));
        return views;
    }


    private static int[] sizeDp(AppWidgetManager manager, int id, Bundle provided) {
        int minW = 300, minH = 130, maxW = 0, maxH = 0;
        Bundle o = provided != null ? provided : (manager == null ? null : manager.getAppWidgetOptions(id));
        if (o != null) {
            minW = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, minW);
            minH = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, minH);
            maxW = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0);
            maxH = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
        }
        int w = minW > 0 ? minW : (maxW > 0 ? maxW : 300);
        int h = minH > 0 ? minH : (maxH > 0 ? maxH : 130);
        if (maxW > 0) w = Math.min(w, maxW);
        if (maxH > 0) h = Math.min(h, maxH);
        return new int[]{w, WidgetScaling.correctedHeight(w, h)};
    }

    /** 统一画布：设计稿等比缩放后居中，剩余空间由根布局 padding 留白。
     *  vc578: 扁格子（槽位明显比设计稿宽）时内容横向拉开铺满，左缘贴边不留白。 */
    private static int[] frame(int w, int h) {
        float s = WidgetScaling.uniform(w, h, W, H);
        int cw = Math.max(16, Math.round(W * s));
        int ch = Math.max(16, Math.round(H * s));
        int px = WidgetScaling.centerOffsetPx(w, W, s, 1f);
        if (WidgetWideSlot.isWideSlot(w, h, W, H)) px = 0;
        int py = WidgetScaling.centerOffsetPx(h, H, s, 1f);
        return new int[]{cw, ch, px, py};
    }

    private static int[] ids(Context context) {
        AppWidgetManager m = AppWidgetManager.getInstance(context);
        if (m == null) return new int[0];
        return m.getAppWidgetIds(new ComponentName(context, LimeWeatherClockWidgetProvider.class));
    }

    private static int flags() {
        int f = PendingIntent.FLAG_UPDATE_CURRENT;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) f |= PendingIntent.FLAG_IMMUTABLE;
        return f;
    }

    private static PendingIntent fastTickPending(Context context) {
        Intent i = new Intent(context, LimeWeatherClockWidgetProvider.class).setAction(ACTION_FAST_TICK);
        return PendingIntent.getBroadcast(context, RC_FAST_TICK, i, flags());
    }

    private static boolean screenOn(Context context) {
        try {
            android.os.PowerManager pm = (android.os.PowerManager)
                    context.getSystemService(Context.POWER_SERVICE);
            return pm == null || pm.isInteractive();
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static void scheduleFastTick(Context context) {
        if (!screenOn(context)) { cancelFastTick(context); return; }
        if (ids(context).length == 0) return;
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        long now = System.currentTimeMillis();
        long at = now + io.github.kelebao.colorosclockseconds.ClockSecondsConfig.delayToNextSecond(now);
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.set(AlarmManager.RTC, at, fastTickPending(context));
            } else {
                am.setExact(AlarmManager.RTC, at, fastTickPending(context));
            }
        } catch (Throwable ignored) {
            try { am.set(AlarmManager.RTC, at, fastTickPending(context)); } catch (Throwable ignored2) {}
        }
    }

    private static void cancelFastTick(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(fastTickPending(context));
    }

    private static PendingIntent watchdogPending(Context context) {
        Intent i = new Intent(context, LimeWeatherClockWidgetProvider.class).setAction(ACTION_TICK);
        return PendingIntent.getBroadcast(context, RC_TICK, i, flags());
    }

    private static void scheduleWatchdog(Context context) {
        if (ids(context).length == 0) return;
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        am.set(AlarmManager.RTC, System.currentTimeMillis() + WATCHDOG_INTERVAL_MS, watchdogPending(context));
    }

    private static void cancelWatchdog(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(watchdogPending(context));
    }

    private static void cancelAll(Context context) {
        cancelFastTick(context);
        cancelWatchdog(context);
        cancelFetch(context);
    }

    /** 与天气/海岸票/数字组件共用同一个前台服务，不为绿意组件再起第二个常驻服务。 */
    public static void ensureService(Context context) {
        try {
            Intent i = new Intent(context, DesktopClockWidgetService.class);
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                context.startForegroundService(i);
            } else {
                context.startService(i);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 亮屏时服务/静态广播都可调用：立刻补刷并把秒级闹钟挂回去。 */
    public static void resumeFastTick(Context context) {
        if (!hasWidgets(context)) return;
        ensureService(context);
        nudgeRefresh(context);
        scheduleFastTick(context);
    }

    private static void nudgeRefresh(final Context context) {
        try {
            final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
            h.postDelayed(() -> { refreshAll(context); ensureService(context); }, 700L);
            h.postDelayed(() -> { refreshAll(context); ensureService(context); }, 2200L);
        } catch (Throwable ignored) {
        }
    }

        private static void scheduleFetch(Context context) {
        if (!hasWidgets(context)) return;
        Intent i = new Intent(ACTION_FETCH).setComponent(
                new ComponentName(context, LimeWeatherClockWidgetProvider.class));
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getBroadcast(context, REQ_FETCH, i, flags);
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        try {
            am.setInexactRepeating(AlarmManager.RTC, System.currentTimeMillis() + FETCH_INTERVAL,
                    FETCH_INTERVAL, pi);
        } catch (Throwable ignored) {}
    }

    private static void cancelFetch(Context context) {
        Intent i = new Intent(ACTION_FETCH).setComponent(
                new ComponentName(context, LimeWeatherClockWidgetProvider.class));
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getBroadcast(context, REQ_FETCH, i, flags);
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(pi);
    }

    /** 组合影响静态层的所有数据为缓存键：尺寸/地点/日期/星期/小时/天气/逐小时温度。 */
    private static String baseKey(Context context, int w, int h, JSONObject cache) {
            String[] placeNames = PlaceNames.fromCache(
                    cache == null ? "" : cache.optString("place", ""),
                    cache == null ? "" : cache.optString("district", ""));
            String place = placeNames[0];
        String district = placeNames[1];
        Date now = new Date();
        String date = new SimpleDateFormat("yyyy.MM.dd", Locale.CHINA).format(now);
        String weekday = new SimpleDateFormat("EEE", Locale.CHINA).format(now);
        int hourNow = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        int code = cache == null ? -1 : cache.optInt("code", -1);
        double tempV = cache == null ? Double.NaN : cache.optDouble("temp", Double.NaN);
        String temp = Double.isNaN(tempV) ? "--°C" : Math.round(tempV) + "°C";
        StringBuilder hs = new StringBuilder();
        JSONArray hourly = cache == null ? null : cache.optJSONArray("hourly");
        JSONArray hourlyCodes = cache == null ? null : cache.optJSONArray("hourlyCodes");
        if (hourly != null) {
            for (int i = 0; i < Math.min(5, hourly.length()); i++) {
                hs.append(hourly.optDouble(i, Double.NaN)).append(',');
                hs.append(hourlyCodes == null ? -1 : hourlyCodes.optInt(i, -1)).append(',');
            }
        }
        return "v578|base|" + w + "|" + h + "|" + WidgetTextFit.fontSignature() + "|" + place + "|" + district + "|"
                + date + "|" + weekday + "|" + hourNow + "|" + code + "|" + temp + "|" + hs;
    }

    /** 静态层：除时间文字外的全部内容，按 baseKey 缓存。 */
    private static Bitmap baseBitmap(Context context, int w, int h, JSONObject cache) {
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        float s = WidgetScaling.uniform(w, h, W, H);
        int[] f = frame(w, h);
        // vc578: 扁格子横向重排系数——内容坐标按 kx 线性拉开铺满槽位宽，字形不变形。
        float kx = WidgetWideSlot.isWideSlot(w, h, W, H)
                ? WidgetWideSlot.spreadFactor(WidgetWideSlot.wideFactor(w, h, W, H)) : 1f;
        // vc568: 背景铺满真实槽位，设计内容仍按原比例居中，消除底部留白导致虚线到不了边。
        Paint bg = paint(BG);
        c.drawRoundRect(new RectF(0, 0, w, h), 44f * s, 44f * s, bg);
        c.save();
        c.translate(f[2], f[3]);
        c.scale(s, s);

        Paint dark = paint(DARK);
        dark.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        c.drawRect(new RectF(0, 80, 125 * kx, 126), dark);

        String[] placeNames = PlaceNames.fromCache(
                    cache == null ? "" : cache.optString("place", ""),
                    cache == null ? "" : cache.optString("district", ""));
            String place = placeNames[0];
        String district = placeNames[1];
        String area = place.isEmpty() ? "定位中" : (district.isEmpty() ? place : place + " · " + district);

        drawPin(c, 300 * kx, 112, dark);
        text(c, area, 390 * kx, 132, 90, DARK, true, Paint.Align.LEFT);

        Date now = new Date();
        String date = new SimpleDateFormat("yyyy.MM.dd", Locale.CHINA).format(now);
        String weekday = new SimpleDateFormat("EEE", Locale.CHINA).format(now);
        text(c, date + " / " + weekday, 2490 * kx, 200, 84, DARK, true, Paint.Align.RIGHT);
        Paint line = paint(DARK);
        line.setStrokeWidth(5);
        c.drawLine(1940 * kx, 246, 2490 * kx, 246, line);

        Paint slash = paint(DARK);
        slash.setStrokeWidth(12);
        for (int i = 0; i < 3; i++) {
            float x = (1420 + i * 125) * kx;
            c.drawLine(x, 570, x + 42, 530, slash);
        }

        int code = cache == null ? -1 : cache.optInt("code", -1);
        double tempV = cache == null ? Double.NaN : cache.optDouble("temp", Double.NaN);
        String temp = Double.isNaN(tempV) ? "--°C" : Math.round(tempV) + "°C";
        String cond = WeatherCodes.label(code);
        Paint weatherPaint = paint(DARK);
        weatherPaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        weatherPaint.setTextSize(104);
        float condWidth = weatherPaint.measureText(cond);
        float tempWidth = weatherPaint.measureText(temp);
        Paint probe = paint(DARK);
        probe.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        probe.setTextSize(104);
        float tempStart = 2490f * kx - tempWidth;
        android.graphics.Rect ink = new android.graphics.Rect();
        probe.getTextBounds(temp, 0, temp.length(), ink);
        float inkCenter = tempStart + (ink.left + ink.right) / 2f;
        float condStart = tempStart - 40f - condWidth;
        // vc560: 温度+天气行右对齐到画布右缘；字体变宽时整体缩字号防溢出左边界。
        float condNatural = tempWidth + 40f + condWidth;
        float condMax = 2490f * kx - 150f; // vc578: 右对齐终点随 kx 拉开，左边界留 150
        float condScale = WidgetTextFit.shrinkFactor(condNatural, condMax, WidgetTextFit.MIN_FACTOR);
        if (condScale < 1f) {
            weatherPaint.setTextSize(104f * condScale);
            condWidth = weatherPaint.measureText(cond);
            tempWidth = weatherPaint.measureText(temp);
        }
        text(c, cond, condStart, 330, 104, DARK, true, Paint.Align.LEFT);
        text(c, temp, tempStart, 330, 104, DARK, true, Paint.Align.LEFT);
        drawWeatherIcon(c, inkCenter - 69f, 445, 180, WeatherCodes.iconKind(code));

        Paint timeline = paint(DARK);
        timeline.setStrokeWidth(7);
        c.drawLine(150 * kx, 750, 2200 * kx, 750, timeline);

        JSONArray hourly = cache == null ? null : cache.optJSONArray("hourly");
        JSONArray hourlyCodes = cache == null ? null : cache.optJSONArray("hourlyCodes");
        Calendar cal = Calendar.getInstance();
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        // vc571: 槽位纵向富余时逐小时行绕圆心等比放大（构图不变，内容铺满）。
        float boost = WidgetScaling.verticalBoost(w, h, W, H);
        float k = 1f + (boost - 1f) * 0.85f;
        float cy = 750f;
        float[] xs = {290, 880, 1470, 2060};
// vc560: 圆圈内逐小时文字按圆圈直径 280 的 90% 约束基准宽度；字体变宽自动缩字号。
        float hourSize = fixedBasisTextSize("00:00", 60f, 284f);
        float tempSize = fixedBasisTextSize("88°", 74f, 284f);
        for (int i = 0; i < xs.length; i++) {
            float x = xs[i] * kx;
            Paint circle = paint(BG);
            circle.setStyle(Paint.Style.FILL);
            c.drawCircle(x, cy, 158f * k, circle);
            Paint ring = paint(DARK);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(4);
            c.drawCircle(x, cy, 140f * k, ring);
            int hh = (hour + 1 + i) % 24;
            int hourCode = hourlyCodes == null || i + 1 >= hourlyCodes.length()
                    ? code : hourlyCodes.optInt(i + 1, code);
            drawWeatherIconKind(c, x, cy - 75f * k, 170f * k,
                    WeatherCodes.hourlyIconKind(hourCode, hh));
            textInkCenter(c, String.format(Locale.US, "%02d:00", hh), x, cy + 50f * k, hourSize * k, DARK);
            // vc560: 实际实现——按圆圈直径 280 的 90% 约束两种文字的基准宽度。
            double tv = Double.NaN;
            if (hourly != null && i + 1 < hourly.length()) tv = hourly.optDouble(i + 1, Double.NaN);
            String tt = Double.isNaN(tv) ? "--°" : Math.round(tv) + "°";
            textInkCenter(c, tt, x, cy + 120f * k, tempSize * k, DARK);
            Paint dots = paint(DARK);
            dots.setStrokeWidth(7);
            float bottomY = (h - f[3]) / s - 6f;
            float dotStart = cy + 170f * k;
            int dotCount = Math.max(3, Math.round((bottomY - dotStart) / 20f) + 1);
            for (int d = 0; d < dotCount; d++) {
                float y = Math.min(dotStart + d * 20f, bottomY);
                c.drawPoint(x, y, dots);
            }
        }
        if (sCatBitmap == null) {
            sCatBitmap = BitmapFactory.decodeResource(context.getResources(), R.drawable.lime_cat_ref);
        }
        if (sCatBitmap != null) c.drawBitmap(sCatBitmap, 2240f * kx, 650f, null);
        c.restore();
        out.setHasAlpha(true);
        return out;
    }

    /** 每次交付前从缓存复制：静态层命中缓存，仅时间文字重画（与海岸票同机制）。 */
    private static Bitmap render(Context context, int w, int h, String forcedHms) {
        JSONObject cache = WeatherFetcher.cache(context);
        int[] f = frame(w, h);
        int cw = f[0], ch = f[1];
        Bitmap base = cached(baseKey(context, w, h, cache), () -> baseBitmap(context, w, h, cache));
        Bitmap out = Bitmap.createBitmap(base);
        Canvas c = new Canvas(out);
        float s = WidgetScaling.uniform(w, h, W, H);
        // vc578: 与 baseBitmap 同一套横向重排系数，保证两层坐标一致。
        float kx = WidgetWideSlot.isWideSlot(w, h, W, H)
                ? WidgetWideSlot.spreadFactor(WidgetWideSlot.wideFactor(w, h, W, H)) : 1f;
        c.save();
        c.translate(f[2], f[3]);
        c.scale(s, s);
        Date now = new Date();
        String hms = forcedHms == null
                ? new SimpleDateFormat("HH:mm:ss", Locale.US).format(now) : forcedHms;
        // v517: 用固定基准 "00:00:00" 等比缩小字号；不再只压横向。
        // 同时抵消 sx/sy 不一致造成的纵向拉伸，保证字形宽高比例自然且位置稳定。
        TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        tp.setTextSize(420);
        float timeWidth = tp.measureText("00:00:00"); // vc560: 基准宽度随字体实测，见下
        float timeScale = WidgetTextFit.shrinkFactor(timeWidth, 1740f, WidgetTextFit.MIN_FACTOR);
        float timeSize = 420f * timeScale;
        text(c, hms, 140 * kx, 500, timeSize, DARK, true, Paint.Align.LEFT);
        c.restore();
        out.setHasAlpha(true);
        return out;
    }

    private static Bitmap cached(String key, java.util.function.Supplier<Bitmap> maker) {
        Bitmap source;
        synchronized (LOCK) {
            source = CACHE.get(key);
        }
        if (source == null) {
            source = maker.get();
            synchronized (LOCK) { CACHE.put(key, source); }
        }
        return Bitmap.createBitmap(source);
    }

    /**
     * vc560: 按默认字体基准约束文字宽度；当前字体实测更宽时等比缩小字号，
     * 实测更窄时保持原字号（不放大），保证不同字体样式下槽位不被撑破。
     */
    private static float fixedBasisTextSize(String probe, float baseSize, float maxWidth) {
        Paint probePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        probePaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        probePaint.setTextSize(baseSize);
        return baseSize * WidgetTextFit.shrinkFactor(
                probePaint.measureText(probe), maxWidth, WidgetTextFit.MIN_FACTOR);
    }

        private static Paint paint(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        return p;
    }

    private static void text(Canvas c, String s, float x, float y, float size,
                             int color, boolean bold, Paint.Align align) {
        Paint p = paint(color);
        p.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        p.setTextSize(size);
        p.setTextAlign(align);
        c.drawText(s == null ? "" : s, x, y, p);
    }

    /** vc567: 按实际墨迹中心对齐逐小时文字，避免“24°”因度数符号显得不居中。 */
    private static void textInkCenter(Canvas c, String s, float cx, float y, float size, int color) {
        Paint p = paint(color);
        p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        p.setTextSize(size);
        p.setTextAlign(Paint.Align.LEFT);
        String v = s == null ? "" : s;
        android.graphics.Rect b = new android.graphics.Rect();
        p.getTextBounds(v, 0, v.length(), b);
        c.drawText(v, cx - (b.left + b.right) / 2f, y, p);
    }

    private static void drawPin(Canvas c, float x, float y, Paint p) {
        Path path = new Path();
        path.moveTo(x, y - 40);
        path.cubicTo(x - 28, y - 40, x - 32, y - 10, x - 16, y + 8);
        path.lineTo(x, y + 26);
        path.lineTo(x + 16, y + 8);
        path.cubicTo(x + 32, y - 10, x + 28, y - 40, x, y - 40);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(8);
        c.drawPath(path, p);
        c.drawCircle(x, y - 12, 10, p);
    }

    /** v518: 统一的三瓣云形，浅蓝填充 + 墨绿描边，缩小后仍清晰。 */
    private static void drawCloudShape(Canvas c, float left, float top, float n) {
        float bottom = top + n * 0.70f;
        Path path = new Path();
        path.moveTo(left + n * 0.14f, bottom);
        path.lineTo(left + n * 0.86f, bottom);
        path.cubicTo(left + n * 0.98f, bottom, left + n * 1.00f, top + n * 0.50f,
                left + n * 0.86f, top + n * 0.46f);
        path.cubicTo(left + n * 0.80f, top + n * 0.24f, left + n * 0.50f, top + n * 0.22f,
                left + n * 0.42f, top + n * 0.44f);
        path.cubicTo(left + n * 0.28f, top + n * 0.30f, left + n * 0.06f, top + n * 0.42f,
                left + n * 0.12f, top + n * 0.60f);
        path.cubicTo(left + n * 0.02f, top + n * 0.62f, left + n * 0.04f, bottom,
                left + n * 0.14f, bottom);
        path.close();
        Paint fill = paint(CLOUD);
        fill.setStyle(Paint.Style.FILL);
        c.drawPath(path, fill);
        Paint outline = paint(DARK);
        outline.setStyle(Paint.Style.STROKE);
        outline.setStrokeWidth(Math.max(1f, n * 0.035f));
        outline.setStrokeJoin(Paint.Join.ROUND);
        outline.setStrokeCap(Paint.Cap.ROUND);
        c.drawPath(path, outline);
    }

    /** vc516: 直接按图标形态绘制，支持夜间月亮和逐小时真实天气。 */
    private static void drawWeatherIconKind(Canvas c, float cx, float cy, float n, int kind) {
        float left = cx - n / 2f, top = cy - n / 2f;
        Paint p = paint(DARK);
        if (kind == WeatherCodes.ICON_MOON) {
            float r = n * 12.6f / 70f;
            p.setStyle(Paint.Style.FILL);
            c.drawCircle(left + n / 2f, top + n / 2f, r, p);
            Paint cut = paint(BG);
            cut.setStyle(Paint.Style.FILL);
            c.drawCircle(left + n / 2f + r * 0.55f, top + n / 2f - r * 0.32f,
                    r * 0.88f, cut);
            return;
        }
        if (kind == WeatherCodes.ICON_PARTLY_CLOUD_NIGHT) {
            float sx0 = left + n * 0.30f, sy0 = top + n * 0.30f, sr = n * 0.12f;
            p.setStyle(Paint.Style.FILL);
            c.drawCircle(sx0, sy0, sr, p);
            Paint cut = paint(BG);
            cut.setStyle(Paint.Style.FILL);
            c.drawCircle(sx0 + sr * 0.55f, sy0 - sr * 0.32f, sr * 0.88f, cut);
            drawCloudShape(c, left + n * 0.18f, top + n * 0.18f, n * 0.78f);
            return;
        }
        drawWeatherIcon(c, cx, cy, n, kind);
    }

    private static void drawWeatherIcon(Canvas c, float cx, float cy, float n, int code) {
        // vc515: 几何与海岸票 stubIconBitmap 完全一致，配色沿用绿意主题
        // （线条=墨绿 DARK、太阳填充=黄 YELLOW、云朵=浅蓝 CLOUD + 深绿描边）。
        // vc516: 入参是直接绘制的图标形态，不再把形态值当天气码二次映射。
        int kind = code;
        float left = cx - n / 2f, top = cy - n / 2f;
        Paint p = paint(DARK);
        if (kind == WeatherCodes.ICON_SUN) {
            float r = n * 12.6f / 70f;
            Paint fill = paint(YELLOW);
            c.drawCircle(left + n / 2f, top + n / 2f, r, fill);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(n * 2.5f / 70f);
            c.drawCircle(left + n / 2f, top + n / 2f, r, p);
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
                float inner = r * 1.36f, outer = r * 1.95f;
                c.drawLine(left + n / 2f + dx * inner, top + n / 2f + dy * inner,
                        left + n / 2f + dx * outer, top + n / 2f + dy * outer, p);
            }
            return;
        }
        if (kind == WeatherCodes.ICON_PARTLY_CLOUD) {
            float sx0 = left + n * 0.30f, sy0 = top + n * 0.30f, sr = n * 0.12f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(0.9f, n * 0.045f));
            c.drawCircle(sx0, sy0, sr, p);
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
                c.drawLine(sx0 + dx * sr * 1.4f, sy0 + dy * sr * 1.4f,
                        sx0 + dx * sr * 1.9f, sy0 + dy * sr * 1.9f, p);
            }
            drawCloudShape(c, left + n * 0.18f, top + n * 0.18f, n * 0.78f);
            return;
        }
        drawCloudShape(c, left, top, n);
        if (kind == WeatherCodes.ICON_RAIN || kind == WeatherCodes.ICON_SNOW
                || kind == WeatherCodes.ICON_STORM) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, n * 0.04f));
            p.setStrokeCap(Paint.Cap.ROUND);
            if (kind == WeatherCodes.ICON_RAIN) {
                p.setColor(DARK);
                for (int i = 0; i < 3; i++) {
                    float x = left + n * (0.40f + 0.14f * i);
                    c.drawLine(x, top + n * 0.74f, x - n * 0.05f, top + n * 0.90f, p);
                }
            } else if (kind == WeatherCodes.ICON_SNOW) {
                p.setColor(DARK);
                float r = n * 0.06f;
                for (int i = 0; i < 2; i++) {
                    float fx = left + n * (0.44f + 0.18f * i), fy = top + n * 0.82f;
                    for (int k = 0; k < 3; k++) {
                        double a = Math.PI / 3 * k + Math.PI / 6;
                        float dx = (float) Math.cos(a) * r, dy = (float) Math.sin(a) * r;
                        c.drawLine(fx - dx, fy - dy, fx + dx, fy + dy, p);
                    }
                }
            } else {
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFFFD23F);
                Path bolt = new Path();
                bolt.moveTo(left + n * 0.56f, top + n * 0.72f);
                bolt.lineTo(left + n * 0.40f, top + n * 0.86f);
                bolt.lineTo(left + n * 0.50f, top + n * 0.86f);
                bolt.lineTo(left + n * 0.44f, top + n * 0.98f);
                bolt.lineTo(left + n * 0.64f, top + n * 0.82f);
                bolt.lineTo(left + n * 0.54f, top + n * 0.82f);
                bolt.close();
                c.drawPath(bolt, p);
            }
        }
    }

private static void drawCat(Canvas c, float x, float y) {
        Paint cream = paint(CREAM);
        c.drawCircle(x - 78, y + 52, 38, cream);
        c.drawCircle(x - 18, y + 34, 54, cream);
        c.drawCircle(x + 54, y + 50, 42, cream);

        Paint black = paint(DARK);
        black.setStyle(Paint.Style.FILL);
        c.drawOval(new RectF(x - 38, y - 4, x + 38, y + 52), black);
        Path earL = new Path();
        earL.moveTo(x - 44, y - 30);
        earL.lineTo(x - 48, y - 86);
        earL.lineTo(x - 12, y - 50);
        earL.close();
        c.drawPath(earL, black);
        Path earR = new Path();
        earR.moveTo(x + 12, y - 50);
        earR.lineTo(x + 48, y - 86);
        earR.lineTo(x + 44, y - 30);
        earR.close();
        c.drawPath(earR, black);
        c.drawOval(new RectF(x - 48, y - 60, x + 48, y + 6), black);

        Paint eye = paint(CREAM);
        c.drawCircle(x - 18, y - 30, 6, eye);
        c.drawCircle(x + 18, y - 30, 6, eye);

        Paint tail = paint(DARK);
        tail.setStyle(Paint.Style.STROKE);
        tail.setStrokeWidth(12);
        tail.setStrokeCap(Paint.Cap.ROUND);
        Path tp = new Path();
        tp.moveTo(x + 32, y + 24);
        tp.quadTo(x + 96, y + 18, x + 88, y - 52);
        c.drawPath(tp, tail);
    }
}
