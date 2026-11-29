package io.github.kelebao.colorosclockseconds.widget;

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
import android.os.Build;
import android.os.Bundle;
import android.text.TextPaint;
import android.util.Log;
import android.widget.RemoteViews;
import android.widget.TextView;

import io.github.kelebao.colorosclockseconds.ClockSecondsConfig;
import io.github.kelebao.colorosclockseconds.GradientTextSpan;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;

import io.github.kelebao.colorosclockseconds.BuildConfig;
import io.github.kelebao.colorosclockseconds.R;

/**
 * vc483 海岸票组件：票券造型的天气时钟。
 *
 * <p>设计源：deliverables/weather-widget-soft-ticket-v23/02-cn-src（画布 1152x540，
 * 票券 724x295 = 主券 557 + 撕口 + 副券 167，圆角 30，缺口半径 12）。
 * 本类把设计稿的 px 按 widthDp/724 等比换算成 dp，再乘密度画成位图；
 * 背景渐变与圆角交给 XML shape，位图只承载文字与线稿，整帧体积可控。</p>
 */
public class CoastTicketWidgetProvider extends AppWidgetProvider {

    private static final String TAG = "ColorOSClockSeconds";
    static final String ACTION_TICK =
            "io.github.kelebao.colorosclockseconds.widget.COAST_TICK";
    private static final int RC_TICK = 2401;

    /* 设计稿取色 */
    private static final int PAPER = 0xFFF1E4CB;
    private static final int NAVY = 0xFF182A44;
    private static final int INK = 0xFF42525B;
    private static final int INK2 = 0xFF5F727C;
    private static final int INK3 = 0xFF93A4AD;
    private static final int CORAL = 0xFFC55440;
    private static final int SAND = 0xFFF3DABC;
    private static final int BADGE = 0xFFC2D0D7;

    /** 位图缓存：按尺寸+内容签名复用，最多 24 张。 */
    private static final Object LOCK = new Object();
    private static final LinkedHashMap<String, Bitmap> CACHE =
            new LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
                @Override protected boolean removeEldestEntry(
                        java.util.Map.Entry<String, Bitmap> eldest) {
                    return size() > 24;
                }
            };

    private static volatile long sLastFrameKb = -1;
    /** vc485：海岸票底色（浅蓝），用于把状态栏配色压到票面上仍看得清。 */
    private static final int TICKET_REF_COLOR = 0xFFDFE9EC;

    private static void wlog(String msg) {
        if (BuildConfig.ENABLE_DIAGNOSTICS) {
            Log.i(TAG, msg);
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for (int id : ids) updateOne(context, manager, id);
        scheduleTick(context);
    }

    @Override
    public void onEnabled(Context context) {
        scheduleTick(context);
    }

    @Override
    public void onDisabled(Context context) {
        cancelTick(context);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String action = intent == null ? null : intent.getAction();
        if (ACTION_TICK.equals(action)) {
            if (!hasWidgets(context)) { cancelTick(context); return; }
            refreshAll(context);
            scheduleTick(context);
        } else if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                || Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_USER_UNLOCKED.equals(action)
                || Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
            refreshAll(context);
            scheduleTick(context);
        }
    }

    public static void refreshAll(Context context) {
        AppWidgetManager m = AppWidgetManager.getInstance(context);
        if (m == null) return;
        for (int id : ids(context)) updateOne(context, m, id);
    }

    private static void updateOne(Context context, AppWidgetManager m, int id) {
        try {
            int[] wh = sizeDp(m, id);
            RemoteViews v = buildViews(context, wh[0], wh[1]);
            m.updateAppWidget(id, v);
            wlog("SIC-COAST-PUT id=" + id + " " + wh[0] + "x" + wh[1] + " ok=1");
        } catch (Throwable t) {
            wlog("SIC-COAST-FAIL id=" + id + " " + t.getClass().getSimpleName()
                    + ": " + t.getMessage());
        }
    }

    private static int[] sizeDp(AppWidgetManager m, int id) {
        Bundle o = null;
        try { o = m.getAppWidgetOptions(id); } catch (Throwable ignored) {}
        int w = 320, h = 150;
        if (o != null) {
            w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w);
            h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, h);
        }
        return new int[]{Math.max(280, w), Math.max(110, h)};
    }

    private static int[] ids(Context context) {
        AppWidgetManager m = AppWidgetManager.getInstance(context);
        if (m == null) return new int[0];
        return m.getAppWidgetIds(new ComponentName(context, CoastTicketWidgetProvider.class));
    }

    private static boolean hasWidgets(Context context) {
        return ids(context).length > 0;
    }

    /* ---------------- 渲染 ---------------- */

    public static RemoteViews buildViews(Context context, int widthDp, int heightDp) {
        RemoteViews v = new RemoteViews(context.getPackageName(), R.layout.widget_coast_ticket);
        float density = context.getResources().getDisplayMetrics().density;
        DesktopClockWidgetProvider.Look look = DesktopClockWidgetProvider.buildLook(context);
        String lookSig = lookSignature(look);
        float s = Math.max(0.30f, (widthDp - 16f) / 724f);   // 设计 px → dp
        int mainWpx = Math.round((widthDp - 16f) * 557f / 724f * density);
        int innerHpx = Math.round((heightDp - 16f) * density);

        long now = System.currentTimeMillis();
        Date d = new Date(now);
        JSONObject cache = WeatherFetcher.cache(context);

        // 时钟
        String hms = new SimpleDateFormat("HH:mm:ss", Locale.US).format(d);
        Bitmap clock = put("clock|" + s + "|" + lookSig + "|" + hms,
                clockBitmap(context, hms, 48f * s * density, look));
        v.setImageViewBitmap(R.id.coast_clock, clock);
        v.setContentDescription(R.id.coast_clock, hms);

        // 徽章：地点
        String place = cache == null ? "" : cache.optString("place", "").trim();
        String district = cache == null ? "" : cache.optString("district", "").trim();
        String badgeText = place.isEmpty() ? "定位中"
                : (district.isEmpty() ? place : place + " · " + district);
        Bitmap badge = put("badge|" + s + "|" + badgeText, badgeBitmap(badgeText, s, density));
        v.setImageViewBitmap(R.id.coast_badge, badge);
        v.setContentDescription(R.id.coast_badge, badgeText);

        // 日期 + 明日
        String dateText = new SimpleDateFormat("yyyy.MM.dd", Locale.US).format(d)
                + "  " + new SimpleDateFormat("EEE", Locale.getDefault()).format(d);
        Bitmap date = put("date|" + s + "|" + lookSig + "|" + dateText,
                lookTextBitmap(context, dateText, 13f * s * density, look, 0.06f));
        v.setImageViewBitmap(R.id.coast_date, date);
        v.setContentDescription(R.id.coast_date, dateText);

        String tomorrow = tomorrowText(context, now);
        Bitmap tmr = put("tmr|" + s + "|" + tomorrow,
                textBitmap("明日 " + tomorrow, 12f * s * density,
                        inkPaint(12f * s * density), 0.06f));
        v.setImageViewBitmap(R.id.coast_tomorrow, tmr);

        // 中部小波浪点缀
        int waveW = Math.round(72f * density), waveH = Math.round(12f * density);
        Bitmap waves = put("waves|" + waveW + "x" + waveH,
                squiggleBitmap(waveW, waveH, density));
        v.setImageViewBitmap(R.id.coast_waves, waves);

        // 指标：湿度 / 风速
        int humidity = cache == null ? -1 : cache.optInt("humidity", -1);
        double wind = cache == null ? -1 : cache.optDouble("wind", -1);
        Bitmap m1 = put("m1|" + s + "|" + humidity,
                metricBitmap("湿度", humidity >= 0 ? String.valueOf(humidity) : "--", "%", s, density));
        v.setImageViewBitmap(R.id.coast_m1, m1);
        String windText = wind >= 0
                ? String.format(Locale.US, "%.1f", wind / 3.6d) : "--";   // km/h → m/s
        Bitmap m2 = put("m2|" + s + "|" + windText,
                metricBitmap("风速", windText, "m/s", s, density));
        v.setImageViewBitmap(R.id.coast_m2, m2);

        // 副券：当前天气
        int code = cache == null ? -1 : cache.optInt("code", -1);
        double temp = cache == null ? Double.NaN : cache.optDouble("temp", Double.NaN);
        String cond = WeatherCodes.label(code);
        String tempText = Double.isNaN(temp) ? "--°" : Math.round(temp) + "°";
        int iconKind = WeatherCodes.iconKind(code);
        Bitmap sun = put("stubicon|" + s + "|" + iconKind,
                stubIconBitmap(iconKind, 16f * s * density, density));
        v.setImageViewBitmap(R.id.coast_sun, sun);
        Bitmap st = put("st|" + s + "|" + tempText + cond,
                textBitmap(tempText + " " + cond, 16f * s * density, navyPaint(16f * s * density), 0f));
        v.setImageViewBitmap(R.id.coast_stubtemp, st);
        v.setContentDescription(R.id.coast_stubtemp, tempText + " " + cond);

        // 三小时预报
        int[] hid = {R.id.coast_h1, R.id.coast_h2, R.id.coast_h3};
        JSONArray hourly = cache == null ? null : cache.optJSONArray("hourly");
        // cache.hourly[0] 是当前小时、之后逐小时递增（WeatherFetcher 按 time>=now 取起点），
        // 所以取 hourly[i+1] 正好是「下一个小时起」的第 i+1 小时，标签必须由当前小时推。
        int hourNow = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        for (int i = 0; i < 3; i++) {
            String label = ((hourNow + 1 + i) % 24) + "时";
            String t = "--°";
            if (hourly != null && hourly.length() > i + 1) {
                t = Math.round(hourly.optDouble(i + 1, Double.NaN)) + "°";
            }
            int hourOfRow = (hourNow + 1 + i) % 24;
            boolean night = hourOfRow < 6 || hourOfRow >= 18;
            Bitmap row = put("h|" + s + "|" + label + t + "|" + night,
                    hourlyBitmap(label, t, night, s, density));
            v.setImageViewBitmap(hid[i], row);
        }

        // 装饰：沙滩、灯塔、条码、撕口虚线
        Bitmap beach = put("beach|" + mainWpx,
                beachBitmap(mainWpx, Math.round(16f * density), density));
        v.setImageViewBitmap(R.id.coast_beach, beach);
        int lhW = Math.round(40f * density), lhH = Math.round(46f * density);
        Bitmap lh = put("lh|" + lhW, lighthouseBitmap(lhW, lhH, density));
        v.setImageViewBitmap(R.id.coast_lighthouse, lh);
        Bitmap bc = put("bc|" + mainWpx,
                barcodeBitmap(Math.round((widthDp - 16f) * 167f / 724f * density),
                        Math.round(18f * density)));
        v.setImageViewBitmap(R.id.coast_barcode, bc);
        Bitmap perf = put("perf|" + innerHpx, perforationBitmap(innerHpx, density));
        v.setImageViewBitmap(R.id.coast_perf, perf);

        long total = 0;
        for (Bitmap b : new Bitmap[]{clock, badge, date, tmr, waves, m1, m2, sun, st,
                beach, lh, bc, perf}) {
            if (b != null) total += b.getAllocationByteCount();
        }
        sLastFrameKb = total / 1024;
        wlog("SIC-COAST-RAW total=" + sLastFrameKb + "k over1m=" + (total > 1048576L ? 1 : 0));
        return v;
    }

    /* ---------------- 绘制 ---------------- */

    private static Paint base(float sizePx, int color, boolean bold) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Typeface.create("sans-serif-condensed", bold ? Typeface.BOLD : Typeface.NORMAL));
        p.setTextSize(sizePx);
        p.setColor(color);
        return p;
    }

    private static Paint inkPaint(float sizePx) { return base(sizePx, INK, true); }
    private static Paint navyPaint(float sizePx) { return base(sizePx, NAVY, true); }

    private static Bitmap textBitmap(String text, float sizePx, Paint p, float letterSpacing) {
        p.setLetterSpacing(letterSpacing);
        Paint.FontMetrics fm = p.getFontMetrics();
        int w = Math.max(2, (int) Math.ceil(p.measureText(text)) + 2);
        int h = Math.max(2, (int) Math.ceil(fm.descent - fm.ascent));
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        new Canvas(b).drawText(text, 0f, -fm.ascent, p);
        return b;
    }

    /** vc486：HH:mm:ss 整串同尺寸、同状态栏渐变；秒数不再缩小或改成珊瑚色。 */
    private static Bitmap clockBitmap(Context context, String hms, float px,
                                      DesktopClockWidgetProvider.Look look) {
        Paint p = lookPaint(context, hms, px, look);
        Paint.FontMetrics fm = p.getFontMetrics();
        int w = Math.max(2, (int) Math.ceil(p.measureText(hms)) + 2);
        int h = Math.max(2, (int) Math.ceil(fm.descent - fm.ascent));
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        new Canvas(b).drawText(hms, 0f, -fm.ascent, p);
        return b;
    }

    /** 与状态栏 buildLook 同一套色，但按浅色票面再校一次对比度。 */
    private static Paint lookPaint(Context context, String text, float sizePx,
                                   DesktopClockWidgetProvider.Look look) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        p.setTextSize(sizePx);
        if (look.gradient && look.stops != null && look.stops.length >= 2) {
            int[] stops = new int[look.stops.length];
            for (int i = 0; i < stops.length; i++) {
                stops[i] = ClockSecondsConfig.adaptColorAgainst(
                        look.stops[i], TICKET_REF_COLOR, 3.0f);
            }
            TextView dummy = new TextView(context);
            TextPaint tp = new TextPaint(p);
            new GradientTextSpan(dummy, text, stops, 0f, look.dir).updateDrawState(tp);
            p.setShader(tp.getShader());
            if (p.getShader() == null) p.setColor(stops[0]);
        } else {
            int c = look.mono != null && look.mono.length > 0 ? look.mono[0] : NAVY;
            p.setColor(ClockSecondsConfig.adaptColorAgainst(c, TICKET_REF_COLOR, 3.0f));
        }
        return p;
    }

    private static Bitmap lookTextBitmap(Context context, String text, float sizePx,
                                         DesktopClockWidgetProvider.Look look,
                                         float letterSpacing) {
        Paint p = lookPaint(context, text, sizePx, look);
        p.setLetterSpacing(letterSpacing);
        Paint.FontMetrics fm = p.getFontMetrics();
        int w = Math.max(2, (int) Math.ceil(p.measureText(text)) + 2);
        int h = Math.max(2, (int) Math.ceil(fm.descent - fm.ascent));
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        new Canvas(b).drawText(text, 0f, -fm.ascent, p);
        return b;
    }

    private static String lookSignature(DesktopClockWidgetProvider.Look look) {
        StringBuilder sb = new StringBuilder();
        sb.append(look.gradient ? 'g' : 'm').append(look.dir);
        if (look.gradient && look.stops != null) {
            for (int c : look.stops) sb.append('/').append(Integer.toHexString(c));
        }
        if (look.mono != null) {
            for (int c : look.mono) sb.append('/').append(Integer.toHexString(c));
        }
        return sb.toString();
    }

    private static Bitmap badgeBitmap(String text, float s, float density) {
        float fs = 11f * s * density;
        Paint p = base(fs, NAVY, true);
        p.setLetterSpacing(0.10f);
        float padH = 12f * s * density, padV = 6f * s * density;
        Paint.FontMetrics fm = p.getFontMetrics();
        float tw = p.measureText(text);
        int w = Math.max(2, (int) Math.ceil(tw + padH * 2f));
        int h = Math.max(2, (int) Math.ceil(fm.descent - fm.ascent + padV * 2f));
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(BADGE);
        float r = h / 2f;
        c.drawRoundRect(new RectF(0f, 0f, w, h), r, r, bg);
        c.drawText(text, padH, padV - fm.ascent, p);
        return b;
    }

    private static Bitmap metricBitmap(String label, String value, String unit,
                                       float s, float density) {
        float fsL = 11f * s * density, fsV = 21f * s * density, fsU = 10f * s * density;
        Paint pl = base(fsL, INK, true);
        Paint pv = base(fsV, NAVY, true);
        Paint pu = base(fsU, INK2, false);
        Paint.FontMetrics fl = pl.getFontMetrics(), fv = pv.getFontMetrics();
        float lh = fl.descent - fl.ascent, vh = fv.descent - fv.ascent;
        float gap = 2f * density;
        float w = Math.max(pv.measureText(value) + pu.measureText(unit) + 2f * density,
                pl.measureText(label)) + 2f;
        int iw = Math.max(2, (int) Math.ceil(w));
        // 高度必须容纳「标签行 + 数值行」的完整字形，否则数值下沿会被位图裁断
        int ih = Math.max(2, (int) Math.ceil(lh + gap + vh));
        Bitmap b = Bitmap.createBitmap(iw, ih, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawText(label, 0f, -fl.ascent, pl);
        float vy = lh + gap - fv.ascent;
        c.drawText(value, 0f, vy, pv);
        // 设计稿里单位紧贴数值且更淡，这里把间距收到 0.6dp、透明度降到 70%
        pu.setAlpha(180);
        c.drawText(unit, pv.measureText(value) + 0.6f * density, vy - vh * 0.22f, pu);
        return b;
    }

    private static Bitmap hourlyBitmap(String label, String temp, boolean night,
                                       float s, float density) {
        float fsL = 10f * s * density, fsT = 13f * s * density;
        Paint pl = base(fsL, INK, true), pt = base(fsT, NAVY, true);
        Paint.FontMetrics fl = pl.getFontMetrics(), ft = pt.getFontMetrics();
        float lh = fl.descent - fl.ascent, th = ft.descent - ft.ascent;
        float icon = 4.6f * s * density;
        float gap = 4f * s * density;
        float w = icon * 2f + gap + pl.measureText(label) + gap + pt.measureText(temp) + 2f;
        int iw = Math.max(2, (int) Math.ceil(w));
        int ih = Math.max(2, (int) Math.ceil(Math.max(Math.max(lh, th), icon * 2.2f)));
        Bitmap b = Bitmap.createBitmap(iw, ih, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint ps = new Paint(Paint.ANTI_ALIAS_FLAG);
        ps.setStyle(Paint.Style.STROKE);
        ps.setStrokeWidth(Math.max(0.8f, 0.85f * density));
        ps.setColor(INK2);
        float cx = icon, cy = ih / 2f, r = icon * 0.52f;
        if (night) {
            // 夜间：实心圆挖掉一块成月牙
            Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            fill.setColor(INK2);
            c.drawCircle(cx, cy, r, fill);
            Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);
            clear.setXfermode(new android.graphics.PorterDuffXfermode(
                    android.graphics.PorterDuff.Mode.CLEAR));
            c.drawCircle(cx + r * 0.62f, cy - r * 0.34f, r * 0.86f, clear);
        } else {
            c.drawCircle(cx, cy, r, ps);
            for (int k = 0; k < 8; k++) {
                double a = k * Math.PI / 4;
                float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
                c.drawLine(cx + dx * r * 1.35f, cy + dy * r * 1.35f,
                        cx + dx * r * 1.95f, cy + dy * r * 1.95f, ps);
            }
        }
        c.drawText(label, icon * 2f + gap, ih / 2f + lh * 0.32f, pl);
        c.drawText(temp, icon * 2f + gap + pl.measureText(label) + gap,
                ih / 2f + th * 0.32f, pt);
        return b;
    }

    private static Bitmap sunBitmap(float sizePx, float density) {
        int n = Math.max(8, Math.round(sizePx));
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(0.9f, 0.9f * density));
        p.setColor(INK2);
        float cx = n / 2f, cy = n / 2f, r = n * 0.22f;
        c.drawCircle(cx, cy, r, p);
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4;
            float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
            c.drawLine(cx + dx * r * 1.5f, cy + dy * r * 1.5f,
                    cx + dx * r * 2.1f, cy + dy * r * 2.1f, p);
        }
        return b;
    }

    /** vc484：副券天气图标跟随 WMO code，不再写死太阳。纯 Canvas 绘制。 */
    private static Bitmap stubIconBitmap(int kind, float sizePx, float density) {
        int n = Math.max(10, Math.round(sizePx));
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float cx = n * 0.5f, cy = n * 0.5f;

        if (kind == WeatherCodes.ICON_PARTLY_CLOUD) {
            // 少云：小太阳在左上，云在前遮住右下
            p.setStyle(Paint.Style.STROKE);
            p.setColor(INK2);
            p.setStrokeWidth(Math.max(0.9f, 0.8f * density));
            float sx = n * 0.31f, sy = n * 0.31f, sr = n * 0.13f;
            c.drawCircle(sx, sy, sr, p);
            for (int k = 0; k < 8; k++) {
                double a = k * Math.PI / 4;
                float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
                c.drawLine(sx + dx * sr * 1.45f, sy + dy * sr * 1.45f,
                        sx + dx * sr * 2.0f, sy + dy * sr * 2.0f, p);
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(INK3);
            c.drawCircle(n * 0.50f, n * 0.62f, n * 0.16f, p);
            c.drawCircle(n * 0.68f, n * 0.55f, n * 0.20f, p);
            c.drawRect(n * 0.46f, n * 0.60f, n * 0.86f, n * 0.74f, p);
            return b;
        }

        if (kind == WeatherCodes.ICON_SUN) {
            p.setStyle(Paint.Style.STROKE);
            p.setColor(INK2);
            p.setStrokeWidth(Math.max(0.9f, 0.85f * density));
            float r = n * 0.20f;
            c.drawCircle(cx, cy, r, p);
            for (int k = 0; k < 8; k++) {
                double a = k * Math.PI / 4;
                float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
                c.drawLine(cx + dx * r * 1.4f, cy + dy * r * 1.4f,
                        cx + dx * r * 2.0f, cy + dy * r * 2.0f, p);
            }
            return b;
        }

        // 云底
        p.setStyle(Paint.Style.FILL);
        p.setColor(INK3);
        c.drawCircle(n * 0.34f, n * 0.54f, n * 0.17f, p);
        c.drawCircle(n * 0.56f, n * 0.44f, n * 0.22f, p);
        c.drawCircle(n * 0.74f, n * 0.55f, n * 0.15f, p);
        c.drawRect(n * 0.32f, n * 0.52f, n * 0.76f, n * 0.70f, p);

        if (kind == WeatherCodes.ICON_RAIN || kind == WeatherCodes.ICON_SNOW
                || kind == WeatherCodes.ICON_STORM) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.0f, 0.9f * density));
            p.setStrokeCap(Paint.Cap.ROUND);
            if (kind == WeatherCodes.ICON_RAIN) {
                p.setColor(0xFF7FD3FF);
                for (int i = 0; i < 3; i++) {
                    float x = n * (0.38f + 0.14f * i);
                    c.drawLine(x, n * 0.76f, x - n * 0.05f, n * 0.90f, p);
                }
            } else if (kind == WeatherCodes.ICON_SNOW) {
                p.setColor(0xFFFFFFFF);
                float r = n * 0.07f;
                for (int i = 0; i < 2; i++) {
                    float fx = n * (0.42f + 0.20f * i), fy = n * 0.82f;
                    for (int k = 0; k < 3; k++) {
                        double a = Math.PI / 3.0 * k + Math.PI / 6.0;
                        float dx = (float) Math.cos(a) * r, dy = (float) Math.sin(a) * r;
                        c.drawLine(fx - dx, fy - dy, fx + dx, fy + dy, p);
                    }
                }
            } else {
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFFFD23F);
                Path bolt = new Path();
                bolt.moveTo(n * 0.56f, n * 0.72f);
                bolt.lineTo(n * 0.40f, n * 0.86f);
                bolt.lineTo(n * 0.50f, n * 0.86f);
                bolt.lineTo(n * 0.44f, n * 0.98f);
                bolt.lineTo(n * 0.64f, n * 0.82f);
                bolt.lineTo(n * 0.54f, n * 0.82f);
                bolt.close();
                c.drawPath(bolt, p);
            }
        }
        return b;
    }

    private static Bitmap perforationBitmap(int heightPx, float density) {
        int w = Math.max(2, Math.round(1.5f * density));
        int h = Math.max(8, heightPx);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(INK);
        p.setAlpha(118);
        float dash = 4f * density, gap = 6f * density;
        for (float y = 0f; y < h; y += dash + gap) {
            c.drawRect(0f, y, w, Math.min(h, y + dash), p);
        }
        return b;
    }

    private static Bitmap beachBitmap(int w, int h, float density) {
        int iw = Math.max(8, w), ih = Math.max(4, h);
        Bitmap b = Bitmap.createBitmap(iw, ih, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(SAND);
        Path path = new Path();
        path.moveTo(0f, ih);
        int steps = 96;
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            float x = t * iw;
            float y = ih * (0.45f + 0.28f * (float) Math.sin(t * 7.0 + 0.6)
                    + 0.12f * (float) Math.sin(t * 17.0));
            path.lineTo(x, y);
        }
        path.lineTo(iw, ih);
        path.close();
        c.drawPath(path, p);
        return b;
    }

    /**
     * vc483：灯塔重画。原来的梯形 + 两笔弧线在 46dp 下会被读成「塔 + 风」，
     * 现在补上灯笼室与圆顶、塔身分节、基座石台，海鸥改成左右对称的两段弧。
     */
    private static Bitmap lighthouseBitmap(int w, int h, float density) {
        int iw = Math.max(12, w), ih = Math.max(12, h);
        Bitmap b = Bitmap.createBitmap(iw, ih, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, 0.9f * density));
        p.setColor(INK3);

        float cx = iw * 0.52f;
        float topW = iw * 0.28f, botW = iw * 0.46f;
        float topY = ih * 0.40f, botY = ih * 0.80f;

        // 塔身：上窄下宽
        Path tower = new Path();
        tower.moveTo(cx - topW / 2f, topY);
        tower.lineTo(cx + topW / 2f, topY);
        tower.lineTo(cx + botW / 2f, botY);
        tower.lineTo(cx - botW / 2f, botY);
        tower.close();
        c.drawPath(tower, p);

        // 塔身分节横线
        for (int i = 1; i <= 2; i++) {
            float t = i / 3f;
            float y = topY + (botY - topY) * t;
            float halfW = (topW + (botW - topW) * t) / 2f;
            c.drawLine(cx - halfW, y, cx + halfW, y, p);
        }

        // 灯笼室 + 圆顶 + 灯窗
        float lW = iw * 0.32f, lH = ih * 0.13f, lY = topY - lH;
        c.drawRect(cx - lW / 2f, lY, cx + lW / 2f, topY, p);
        c.drawArc(new RectF(cx - lW / 2f, lY - lH * 0.9f, cx + lW / 2f, lY + lH * 0.2f),
                180f, 180f, false, p);
        c.drawCircle(cx, lY + lH * 0.5f, lH * 0.24f, p);

        // 基座石台
        c.drawRect(cx - botW * 0.72f, botY, cx + botW * 0.72f, botY + ih * 0.06f, p);

        // 两只海鸥
        gull(c, iw * 0.10f, ih * 0.16f, iw * 0.26f, p);
        gull(c, iw * 0.06f, ih * 0.34f, iw * 0.18f, p);
        return b;
    }

    /** 一只海鸥：左右两段下弯的弧，拼成一个展翅的形状。 */
    private static void gull(Canvas c, float x, float y, float w, Paint p) {
        float half = w / 2f, h = w * 0.42f;
        c.drawArc(new RectF(x, y, x + half, y + h), 190f, 130f, false, p);
        c.drawArc(new RectF(x + half, y, x + w, y + h), 220f, 130f, false, p);
    }

    /** vc483：主券中部的两道小波浪点缀，避免日期与指标之间太空。 */
    private static Bitmap squiggleBitmap(int w, int h, float density) {
        int iw = Math.max(8, w), ih = Math.max(6, h);
        Bitmap b = Bitmap.createBitmap(iw, ih, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(0.9f, 0.85f * density));
        p.setColor(INK3);
        p.setAlpha(150);
        float amp = ih * 0.20f;
        for (int row = 0; row < 2; row++) {
            float baseY = ih * (0.32f + row * 0.38f);
            Path path = new Path();
            int steps = 48;
            for (int i = 0; i <= steps; i++) {
                float t = i / (float) steps;
                float x = t * iw;
                float y = baseY + (float) Math.sin(t * Math.PI * 4.0 + row * 1.4) * amp;
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            c.drawPath(path, p);
        }
        return b;
    }

    private static Bitmap barcodeBitmap(int w, int h) {
        int iw = Math.max(16, w), ih = Math.max(6, h);
        Bitmap b = Bitmap.createBitmap(iw, ih, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint();
        p.setColor(NAVY);
        java.util.Random rnd = new java.util.Random(48211L);
        float x = 0f;
        while (x < iw - 2f) {
            int bar = 1 + rnd.nextInt(3);
            if (rnd.nextInt(100) > 32) c.drawRect(x, 0f, Math.min(iw, x + bar), ih, p);
            x += bar + 1 + rnd.nextInt(2);
        }
        return b;
    }

    /** 明天：优先节日，其次农历日期。 */
    static String tomorrowText(Context context, long now) {
        try {
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(now);
            cal.add(Calendar.DAY_OF_MONTH, 1);
            int month = cal.get(Calendar.MONTH) + 1;
            int day = cal.get(Calendar.DAY_OF_MONTH);
            int dow = cal.get(Calendar.DAY_OF_WEEK);
            android.icu.util.ChineseCalendar lunar = new android.icu.util.ChineseCalendar();
            lunar.setTimeInMillis(cal.getTimeInMillis());
            int lm = lunar.get(android.icu.util.ChineseCalendar.MONTH) + 1;
            int ld = lunar.get(android.icu.util.ChineseCalendar.DAY_OF_MONTH);
            boolean leap = lunar.get(android.icu.util.ChineseCalendar.IS_LEAP_MONTH) != 0;
            String t = HolidayCalendar.tomorrowText(month, day, dow, lm, ld, leap);
            if (t == null || t.isEmpty()) return "";
            // 无节日时前缀「农历」，与设计稿的「明日 某节日」区分开
            boolean isHoliday = HolidayCalendar.of(month, day, dow, lm, ld, leap) != null;
            return isHoliday ? t : "农历" + t;
        } catch (Throwable t) {
            return "";
        }
    }

    private static synchronized Bitmap put(String key, Bitmap bmp) {
        synchronized (LOCK) { CACHE.put(key, bmp); }
        return bmp;
    }

    private static PendingIntent tickPending(Context context) {
        Intent i = new Intent(context, CoastTicketWidgetProvider.class).setAction(ACTION_TICK);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(context, RC_TICK, i, flags);
    }

    private static void scheduleTick(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        long at = System.currentTimeMillis() + 1000L;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.set(AlarmManager.RTC, at, tickPending(context));
            } else {
                am.setExact(AlarmManager.RTC, at, tickPending(context));
            }
        } catch (Throwable ignored) {}
    }

    private static void cancelTick(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(tickPending(context));
    }
}
