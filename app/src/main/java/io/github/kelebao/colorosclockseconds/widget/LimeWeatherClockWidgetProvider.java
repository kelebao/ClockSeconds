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
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.icu.text.Transliterator;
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

    private static final int W = 2560;
    private static final int H = 1080;
    private static final int BG = 0xFFE9FDB3;
    private static final int DARK = 0xFF18442E;
    private static final int YELLOW = 0xFFF4C84A;
    private static final int CREAM = 0xFFFBF9EA;
    private static final int LINE = 0xFFC1DA97;

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        Context app = context == null ? null : context.getApplicationContext();
        if (app == null) return;
        if (ACTION_FETCH.equals(action)) {
            WeatherFetcher.fetchIfNeeded(app, false, () -> refreshAll(app));
            return;
        }
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                || Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_USER_UNLOCKED.equals(action)) {
            refreshAll(app);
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
            return;
        }
        super.onReceive(context, intent);
        refreshAll(app);
        scheduleFetch(app);
        DesktopClockWidgetProvider.startRefresh(app);
        WeatherFetcher.fetchIfNeeded(app, false, () -> refreshAll(app));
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

    static void refreshTime(Context context) {
        refreshAll(context);
    }

    private static void updateOne(Context context, AppWidgetManager manager, int id, Bundle options) {
        if (context == null || manager == null) return;
        int[] size = sizeDp(manager, id, options);
        float density = Math.max(1f, context.getResources().getDisplayMetrics().density);
        int w = Math.max(16, Math.round(size[0] * density));
        int h = Math.max(16, Math.round(size[1] * density));
        RemoteViews views = buildViews(context);
        views.setImageViewBitmap(R.id.lime_art, render(context, w, h));
        manager.updateAppWidget(id, views);
    }

    public static RemoteViews buildPreviewViews(Context context, int widthDp, int heightDp) {
        RemoteViews views = buildViews(context);
        float density = Math.max(1f, context.getResources().getDisplayMetrics().density);
        int w = Math.max(16, Math.round(widthDp * density));
        int h = Math.max(16, Math.round(heightDp * density));
        views.setImageViewBitmap(R.id.lime_art, render(context, w, h));
        return views;
    }

    private static RemoteViews buildViews(Context context) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_lime_weather);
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
        return new int[]{w, h};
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

    private static Bitmap render(Context context, int w, int h) {
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        float sx = (float) w / W;
        float sy = (float) h / H;
        c.save();
        c.scale(sx, sy);

        Paint bg = paint(BG);
        c.drawRoundRect(new RectF(0, 0, W, H), 44, 44, bg);

        Paint dark = paint(DARK);
        dark.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        c.drawRect(new RectF(0, 80, 125, 126), dark);

        JSONObject cache = WeatherFetcher.cache(context);
        String place = simplify(cache == null ? "" : cache.optString("place", ""));
        String district = simplify(cache == null ? "" : cache.optString("district", ""));
        String area = place.isEmpty() ? "定位中" : (district.isEmpty() ? place : place + " · " + district);

        drawPin(c, 280, 110, dark);
        text(c, area, 370, 130, 62, DARK, true, Paint.Align.LEFT);
        text(c, area, 2400, 112, 58, DARK, true, Paint.Align.RIGHT);

        Date now = new Date();
        String date = new SimpleDateFormat("yyyy.MM.dd", Locale.CHINA).format(now);
        String weekday = new SimpleDateFormat("EEE", Locale.CHINA).format(now);
        text(c, date + " / " + weekday, 2400, 196, 62, DARK, true, Paint.Align.RIGHT);
        Paint line = paint(DARK);
        line.setStrokeWidth(5);
        c.drawLine(1940, 236, 2490, 236, line);

        String hms = new SimpleDateFormat("HH:mm:ss", Locale.US).format(now);
        TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        tp.setTextSize(320);
        tp.setColor(DARK);
        float timeWidth = tp.measureText(hms);
        float timeScale = Math.min(1f, 1740f / Math.max(1f, timeWidth));
        if (timeScale < 1f) {
            c.save();
            c.scale(timeScale, 1f);
            text(c, hms, 140 / timeScale, 500, 320, DARK, true, Paint.Align.LEFT);
            c.restore();
        } else {
            text(c, hms, 140, 500, 320, DARK, true, Paint.Align.LEFT);
        }
        Paint slash = paint(DARK);
        slash.setStrokeWidth(12);
        for (int i = 0; i < 4; i++) {
            float x = 1350 + i * 125;
            c.drawLine(x, 570, x + 42, 530, slash);
        }

        int code = cache == null ? -1 : cache.optInt("code", -1);
        String cond = WeatherCodes.label(code);
        double tempV = cache == null ? Double.NaN : cache.optDouble("temp", Double.NaN);
        String temp = Double.isNaN(tempV) ? "--°C" : Math.round(tempV) + "°C";
        text(c, cond, 1980, 330, 46, DARK, true, Paint.Align.LEFT);
        text(c, temp, 1980, 420, 104, DARK, true, Paint.Align.LEFT);
        drawWeatherIcon(c, 2280, 470, 95, code);

        Paint timeline = paint(DARK);
        timeline.setStrokeWidth(6);
        c.drawLine(390, 750, 2260, 750, timeline);

        JSONArray hourly = cache == null ? null : cache.optJSONArray("hourly");
        Calendar cal = Calendar.getInstance();
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        float[] xs = {282, 745, 1208, 1671, 2134};
        for (int i = 0; i < xs.length; i++) {
            float x = xs[i];
            Paint circle = paint(BG);
            circle.setStyle(Paint.Style.FILL);
            c.drawCircle(x, 744, 108, circle);
            Paint ring = paint(DARK);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(3);
            c.drawCircle(x, 744, 108, ring);
            drawWeatherIcon(c, x, 690, 44, code);
            int hh = (hour + 1 + i) % 24;
            text(c, String.format(Locale.US, "%02d:00", hh), x, 786, 38, DARK, true, Paint.Align.CENTER);
            double tv = Double.NaN;
            if (hourly != null && i + 1 < hourly.length()) tv = hourly.optDouble(i + 1, Double.NaN);
            String tt = Double.isNaN(tv) ? "--°" : Math.round(tv) + "°";
            text(c, tt, x, 831, 44, DARK, true, Paint.Align.CENTER);
            Paint dots = paint(DARK);
            dots.setStrokeWidth(7);
            for (int d = 0; d < 8; d++) c.drawPoint(x, 885 + d * 22, dots);
        }
        drawCat(c, 2360, 690);
        c.restore();
        out.setHasAlpha(true);
        return out;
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

    private static void drawWeatherIcon(Canvas c, float x, float y, float r, int code) {
        Paint yellow = paint(YELLOW);
        c.drawCircle(x - r * 0.18f, y - r * 0.18f, r * 0.48f, yellow);
        Paint ray = paint(YELLOW);
        ray.setStrokeWidth(Math.max(3f, r * 0.09f));
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            float x1 = x - r * 0.18f + (float) Math.cos(a) * r * 0.68f;
            float y1 = y - r * 0.18f + (float) Math.sin(a) * r * 0.68f;
            float x2 = x - r * 0.18f + (float) Math.cos(a) * r * 0.92f;
            float y2 = y - r * 0.18f + (float) Math.sin(a) * r * 0.92f;
            c.drawLine(x1, y1, x2, y2, ray);
        }
        Paint cream = paint(CREAM);
        c.drawRoundRect(new RectF(x - r, y - r * 0.12f, x + r * 0.82f, y + r * 0.72f), r * 0.42f, r * 0.42f, cream);
        c.drawCircle(x - r * 0.35f, y + r * 0.12f, r * 0.42f, cream);
        c.drawCircle(x + r * 0.16f, y - r * 0.05f, r * 0.5f, cream);
    }

    private static void drawCat(Canvas c, float x, float y) {
        Paint cream = paint(CREAM);
        c.drawRoundRect(new RectF(x - 110, y + 10, x + 150, y + 105), 46, 46, cream);
        c.drawCircle(x - 58, y + 22, 54, cream);
        c.drawCircle(x + 20, y + 6, 62, cream);
        c.drawCircle(x + 94, y + 34, 48, cream);
        Paint black = paint(DARK);
        Path body = new Path();
        body.moveTo(x - 58, y - 34);
        body.lineTo(x - 52, y - 96);
        body.lineTo(x - 18, y - 52);
        body.quadTo(x + 10, y - 66, x + 38, y - 45);
        body.lineTo(x + 72, y - 92);
        body.lineTo(x + 68, y - 30);
        body.quadTo(x + 96, y + 12, x + 46, y + 34);
        body.lineTo(x - 42, y + 34);
        body.quadTo(x - 82, y + 2, x - 58, y - 34);
        c.drawPath(body, black);
        c.drawCircle(x - 16, y - 12, 5, paint(CREAM));
        c.drawCircle(x + 32, y - 12, 5, paint(CREAM));
        Paint tail = paint(DARK);
        tail.setStyle(Paint.Style.STROKE);
        tail.setStrokeWidth(16);
        Path tp = new Path();
        tp.moveTo(x + 56, y + 20);
        tp.quadTo(x + 126, y - 6, x + 116, y - 70);
        c.drawPath(tp, tail);
    }

    private static String simplify(String s) {
        if (s == null || s.isEmpty()) return "";
        try {
            return Transliterator.getInstance("Traditional-Simplified").transliterate(s);
        } catch (Throwable t) {
            return s.replace("臺", "台").replace("縣", "县").replace("區", "区").replace("市", "市");
        }
    }
}
