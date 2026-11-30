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
    private static Bitmap sCatBitmap = null;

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

        drawPin(c, 300, 112, dark);
        text(c, area, 390, 132, 90, DARK, true, Paint.Align.LEFT);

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
        tp.setTextSize(420);
        tp.setColor(DARK);
        float timeWidth = tp.measureText("00:00:00");
        float timeScale = Math.min(1f, 1740f / Math.max(1f, timeWidth));
        if (timeScale < 1f) {
            c.save();
            c.scale(timeScale, 1f);
            text(c, hms, 140 / timeScale, 500, 420, DARK, true, Paint.Align.LEFT);
            c.restore();
        } else {
            text(c, hms, 140, 500, 420, DARK, true, Paint.Align.LEFT);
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
        Paint condPaint = paint(DARK);
        condPaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        condPaint.setTextSize(104);
        float condWidth = condPaint.measureText(cond);
        Paint tempPaint = paint(DARK);
        tempPaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        tempPaint.setTextSize(104);
        float tempWidth = tempPaint.measureText(temp);
        float tempX = 1980 + condWidth + 24f;
        text(c, cond, 1980, 330, 104, DARK, true, Paint.Align.LEFT);
        text(c, temp, tempX, 330, 104, DARK, true, Paint.Align.LEFT);
        drawWeatherIcon(c, tempX + tempWidth / 2f, 445, 150, code);

        Paint timeline = paint(DARK);
        timeline.setStrokeWidth(6);
        c.drawLine(150, 750, 2428, 750, timeline);

        JSONArray hourly = cache == null ? null : cache.optJSONArray("hourly");
        Calendar cal = Calendar.getInstance();
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        float[] xs = {290, 880, 1470, 2060};
        for (int i = 0; i < xs.length; i++) {
            float x = xs[i];
            Paint circle = paint(BG);
            circle.setStyle(Paint.Style.FILL);
            c.drawCircle(x, 750, 140, circle);
            Paint ring = paint(DARK);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(4);
            c.drawCircle(x, 750, 140, ring);
            drawWeatherIcon(c, x, 690, 96, code);
            int hh = (hour + 1 + i) % 24;
            text(c, String.format(Locale.US, "%02d:00", hh), x, 805, 54, DARK, true, Paint.Align.CENTER);
            double tv = Double.NaN;
            if (hourly != null && i + 1 < hourly.length()) tv = hourly.optDouble(i + 1, Double.NaN);
            String tt = Double.isNaN(tv) ? "--°" : Math.round(tv) + "°";
            text(c, tt, x, 865, 68, DARK, true, Paint.Align.CENTER);
            Paint dots = paint(DARK);
            dots.setStrokeWidth(7);
            for (int d = 0; d < 7; d++) c.drawPoint(x, 920 + d * 24, dots);
        }
        if (sCatBitmap == null) {
            sCatBitmap = BitmapFactory.decodeResource(context.getResources(), R.drawable.lime_cat_ref);
        }
        if (sCatBitmap != null) c.drawBitmap(sCatBitmap, 2240f, 650f, null);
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

    private static void drawWeatherIcon(Canvas c, float cx, float cy, float n, int code) {
        int kind = WeatherCodes.iconKind(code);
        Paint dark = paint(DARK);
        if (kind == WeatherCodes.ICON_SUN) {
            Paint yellow = paint(YELLOW);
            float r = n * 0.26f;
            c.drawCircle(cx, cy, r, yellow);
            dark.setStyle(Paint.Style.STROKE);
            dark.setStrokeWidth(Math.max(2f, n * 0.045f));
            c.drawCircle(cx, cy, r, dark);
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
                c.drawLine(cx + dx * r * 1.36f, cy + dy * r * 1.36f,
                        cx + dx * r * 1.95f, cy + dy * r * 1.95f, dark);
            }
            return;
        }
        float sx0 = cx - n * 0.20f, sy0 = cy - n * 0.20f, sr = n * 0.12f;
        dark.setStyle(Paint.Style.STROKE);
        dark.setStrokeWidth(Math.max(1.5f, n * 0.045f));
        c.drawCircle(sx0, sy0, sr, dark);
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
            c.drawLine(sx0 + dx * sr * 1.4f, sy0 + dy * sr * 1.4f,
                    sx0 + dx * sr * 1.9f, sy0 + dy * sr * 1.9f, dark);
        }
        Paint cloud = paint(CREAM);
        cloud.setStyle(Paint.Style.FILL);
        c.drawCircle(cx - n * 0.08f, cy + n * 0.08f, n * 0.16f, cloud);
        c.drawCircle(cx + n * 0.12f, cy - n * 0.02f, n * 0.20f, cloud);
        c.drawRoundRect(new RectF(cx - n * 0.10f, cy + n * 0.05f,
                cx + n * 0.26f, cy + n * 0.20f), n * 0.08f, n * 0.08f, cloud);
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

    private static String simplify(String s) {
        if (s == null || s.isEmpty()) return "";
        try {
            return Transliterator.getInstance("Traditional-Simplified").transliterate(s);
        } catch (Throwable t) {
            return s.replace("臺", "台").replace("縣", "县").replace("區", "区").replace("市", "市");
        }
    }
}
