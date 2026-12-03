package io.github.kelebao.colorosclockseconds.widget;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.text.TextPaint;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.TextView;

import io.github.kelebao.colorosclockseconds.BuildConfig;
import io.github.kelebao.colorosclockseconds.ClockSecondsConfig;
import io.github.kelebao.colorosclockseconds.GradientTextSpan;
import io.github.kelebao.colorosclockseconds.R;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;

/**
 * vc489 海岸票：按 deliverables/.../orig-layout/v5a.html + orig.css 的绝对坐标复刻。
 * 用户明确保留的偏离：系统字体、时间/日期走状态栏 buildLook 渐变、秒数与主时间同色同尺寸。
 */
public class CoastTicketWidgetProvider extends AppWidgetProvider {

    private static final String TAG = "ColorOSClockSeconds";
    /** 15 分钟看门狗：服务/秒级闹钟被 ROM 杀掉后用于恢复。 */
    static final String ACTION_TICK =
            "io.github.kelebao.colorosclockseconds.widget.COAST_TICK";
    public static final String ACTION_FAST_TICK =
            "io.github.kelebao.colorosclockseconds.widget.COAST_FAST_TICK";
    public static final String ACTION_WEATHER_FETCH =
            "io.github.kelebao.colorosclockseconds.widget.COAST_WEATHER_FETCH";
    public static final String EXTRA_FORCE_FETCH =
            "io.github.kelebao.colorosclockseconds.widget.EXTRA_FORCE_FETCH";
    private static final int RC_TICK = 2401;
    private static final int RC_FETCH = 2402;
    private static final int RC_FAST_TICK = 2407;
    private static final long FETCH_INTERVAL_MS = 60L * 60L * 1000L;
    private static final long WATCHDOG_INTERVAL_MS = 15L * 60L * 1000L;
    private static volatile long sLastFastRefreshAt = 0L;

    private static final float DESIGN_W = 724f;
    private static final float DESIGN_H = 295f;
    private static final float PANEL_W = 559f;
    private static final float STUB_W = 165f;

    private static final int PAPER = 0xFFF1E4CB;
    private static final int NAVY = 0xFF182A44;
    private static final int INK = 0xFF3E4E58;
    private static final int INK2 = 0xFF5F727C;
    private static final int INK3 = 0xFF93A4AD;
    private static final int BADGE = 0xFFC2D0D7;
    private static final int SUN_FILL = 0xFFC2CFD4;
    private static final int SAND = 0xFFF3DABC;
    private static final int FOAM = 0xFFFCFAF3;
    private static final int SHADOW = 0xFFE7C49C;
    private static final int TICKET_REF_COLOR = 0xFFD9E4E7;

    private static final Object LOCK = new Object();
    private static final LinkedHashMap<String, Bitmap> CACHE =
            new LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
                @Override protected boolean removeEldestEntry(
                        java.util.Map.Entry<String, Bitmap> eldest) {
                    return size() > 32;
                }
            };

    private static void wlog(String msg) {
        if (BuildConfig.ENABLE_DIAGNOSTICS) Log.i(TAG, msg);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for (int id : ids) updateOne(context, manager, id);
        if (hasWidgets(context)) {
            ensureService(context);
            nudgeRefresh(context);
            scheduleFastTick(context);
            scheduleWatchdog(context);
            scheduleFetch(context);
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager,
                                          int appWidgetId, Bundle newOptions) {
        // 尺寸变化立即按 newOptions 重绘，不等下一次 tick。
        updateOne(context, manager, appWidgetId, newOptions);
    }

    @Override
    public void onEnabled(Context context) {
        super.onEnabled(context);
        if (!hasWidgets(context)) return;
        WeatherFetcher.fetchIfNeeded(context, false);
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
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String action = intent == null ? null : intent.getAction();
        if (ACTION_FAST_TICK.equals(action)) {
            if (!screenOn(context)) { cancelFastTick(context); return; }
            if (!hasWidgets(context)) { cancelAll(context); return; }
            refreshTime(context);
            scheduleFastTick(context);
        } else if (ACTION_TICK.equals(action)) {
            if (!hasWidgets(context)) { cancelAll(context); return; }
            refreshAll(context);
            ensureService(context);
            nudgeRefresh(context);
            scheduleFastTick(context);
            scheduleWatchdog(context);
            scheduleFetch(context);
        } else if (ACTION_WEATHER_FETCH.equals(action)) {
            if (!hasWidgets(context)) { cancelAll(context); return; }
            WeatherFetcher.fetchIfNeeded(context,
                    intent != null && intent.getBooleanExtra(EXTRA_FORCE_FETCH, false));
            scheduleFetch(context);
        } else if (Intent.ACTION_SCREEN_ON.equals(action)
                || Intent.ACTION_USER_PRESENT.equals(action)) {
            resumeFastTick(context);
        } else if (Intent.ACTION_SCREEN_OFF.equals(action)) {
            cancelFastTick(context);
        } else if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                || Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_USER_UNLOCKED.equals(action)
                || Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
            if (!hasWidgets(context)) return;
            refreshAll(context);
            WeatherFetcher.fetchIfNeeded(context, false);
            ensureService(context);
            scheduleFastTick(context);
            scheduleWatchdog(context);
            scheduleFetch(context);
        }
    }

    public static void refreshAll(Context context) {
        if (context == null) return;
        AppWidgetManager m = AppWidgetManager.getInstance(context);
        if (m == null) return;
        for (int id : ids(context)) updateOne(context, m, id);
        if (ids(context).length == 0) cancelAll(context);
    }

    /** 秒级路径：只重画时间位图，其余位图走缓存；服务与闹钟同秒去重。 */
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
                int[] wh = sizeDp(m, id);
                m.updateAppWidget(id, buildViews(context, wh[0], wh[1], hms));
            } catch (Throwable ignored) {
                // 单个组件失败不影响其余组件；下一次 tick 会重试。
            }
        }
        sLastFastRefreshAt = now;
    }

    public static boolean hasWidgets(Context context) {
        return ids(context).length > 0;
    }

    private static void updateOne(Context context, AppWidgetManager m, int id) {
        updateOne(context, m, id, null);
    }

    private static void updateOne(Context context, AppWidgetManager m, int id, Bundle options) {
        try {
            int[] wh = sizeDp(m, id, options);
            RemoteViews v = buildViews(context, wh[0], wh[1]);
            m.updateAppWidget(id, v);
            wlog("SIC-COAST-PUT id=" + id + " " + wh[0] + "x" + wh[1] + " ok=1");
        } catch (Throwable t) {
            wlog("SIC-COAST-FAIL id=" + id + " " + t.getClass().getSimpleName()
                    + ": " + t.getMessage());
        }
    }

    private static int[] sizeDp(AppWidgetManager m, int id) {
        return sizeDp(m, id, null);
    }

    private static int[] sizeDp(AppWidgetManager m, int id, Bundle provided) {
        Bundle o = provided;
        if (o == null) {
            try { o = m.getAppWidgetOptions(id); } catch (Throwable ignored) {}
        }
        int w = 320, h = 150;
        if (o != null) {
            w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w);
            h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, h);
        }
        return new int[]{Math.max(280, w), Math.max(120, h)};
    }

    private static int[] ids(Context context) {
        AppWidgetManager m = AppWidgetManager.getInstance(context);
        if (m == null) return new int[0];
        return m.getAppWidgetIds(new ComponentName(context, CoastTicketWidgetProvider.class));
    }

    public static RemoteViews buildViews(Context context, int widthDp, int heightDp) {
        return buildViews(context, widthDp, heightDp, null);
    }

    private static RemoteViews buildViews(Context context, int widthDp, int heightDp,
                                          String forcedHms) {
        float density = context.getResources().getDisplayMetrics().density;
        // vc559: 宽高使用同一个比例；vc571 起纵向富余按 verticalBoost 等比放大整票，
        // 高大槽位不再上下留白；横向宽度约束不变。
        float sx = WidgetScaling.uniform(widthDp, heightDp, DESIGN_W, DESIGN_H);
        float boost = WidgetScaling.verticalBoost(widthDp, heightDp, DESIGN_W, DESIGN_H);
        float sy = sx * boost;
        String bk = "v571|b" + Math.round(boost * 100f) + "|";
        RemoteViews v = new RemoteViews(context.getPackageName(), R.layout.widget_coast_ticket);
        int padX = WidgetScaling.centerOffsetPx(widthDp, DESIGN_W, sx, density);
        int padY = WidgetScaling.centerOffsetPx(heightDp, DESIGN_H * boost, sx, density);
        v.setViewPadding(R.id.coast_root, padX, padY, padX, padY);

        int panelHpx = Math.max(8, WidgetScaling.px(DESIGN_H * sy, density));
        int mainWpx = Math.max(8, WidgetScaling.px(PANEL_W * sx, density));
        int stubWpx = Math.max(8, WidgetScaling.px(STUB_W * sx, density));
        Bitmap mainBg = cached(bk + "mainbg|" + sx,
                () -> panelBackgroundBitmap(mainWpx, panelHpx, true, sx, sx, density));
        Bitmap stubBg = cached(bk + "stubbg|" + sx,
                () -> panelBackgroundBitmap(stubWpx, panelHpx, false, sx, sx, density));
        v.setImageViewBitmap(R.id.coast_main_bg, mainBg);
        v.setImageViewBitmap(R.id.coast_stub_bg, stubBg);
        v.setViewVisibility(R.id.coast_notch_top, View.GONE);
        v.setViewVisibility(R.id.coast_notch_bottom, View.GONE);

        DesktopClockWidgetProvider.Look look = DesktopClockWidgetProvider.buildLook(context);
        String lookSig = lookSignature(look);
        JSONObject cache = WeatherFetcher.cache(context);
        long now = System.currentTimeMillis();
        Date d = new Date(now);

        String hms = forcedHms == null
                ? new SimpleDateFormat("HH:mm:ss", Locale.US).format(d) : forcedHms;
        Bitmap clock = clockBitmap(context, hms, 104f * sy * density, look, density);
        v.setImageViewBitmap(R.id.coast_clock, clock);
        v.setContentDescription(R.id.coast_clock, hms);
        place(v, R.id.coast_clock, 37f * sx, 70f * sy, density);

        String place = toSimplifiedChinese(
                cache == null ? "" : cache.optString("place", "").trim());
        String district = toSimplifiedChinese(
                cache == null ? "" : cache.optString("district", "").trim());
        String badgeText = place.isEmpty() ? "定位中"
                : (district.isEmpty() ? place : place + " · " + district);
        Bitmap badge = cached(bk + "badge|" + sx + "|" + sy + "|" + badgeText,
                () -> badgeBitmap(badgeText, sx, sy, density));
        v.setImageViewBitmap(R.id.coast_badge, badge);
        v.setContentDescription(R.id.coast_badge, badgeText);
        place(v, R.id.coast_badge, 40f * sx, 26f * sy, density);

        String dateText = new SimpleDateFormat("yyyy.MM.dd", Locale.US).format(d)
                + " " + new SimpleDateFormat("EEE", Locale.getDefault()).format(d);
        Bitmap date = cached(bk + "date|" + sx + "|" + lookSig + "|" + dateText,
                        () -> {
                            // vc560: 日期行从 43dp 起到主票面右缘，超出按实测缩字号。
                            Paint dp = base(28f * sx * density, NAVY, true);
                            WidgetTextFit.fitText(dp, dateText,
                                    Math.max(28f * sx * density, (PANEL_W - 43f - 12f) * sx * density));
                            dp.setLetterSpacing(0.02f);
                            return applyLookAndDraw(context, dateText, dp, look);
                        });
        v.setImageViewBitmap(R.id.coast_date, date);
        v.setContentDescription(R.id.coast_date, dateText);
        place(v, R.id.coast_date, 43f * sx, 181f * sy, density);

        String tomorrow = tomorrowText(context, now);
        Bitmap tmr = cached(bk + "fest|" + sx + "|" + tomorrow,
                () -> festBitmap(tomorrow, sx, sy, density));
        v.setImageViewBitmap(R.id.coast_tomorrow, tmr);
        place(v, R.id.coast_tomorrow, 271f * sx, 180f * sy, density);

        int humidity = cache == null ? -1 : cache.optInt("humidity", -1);
        double wind = cache == null ? -1 : cache.optDouble("wind", -1);
        Bitmap m1 = cached(bk + "m1|" + sx + "|" + humidity,
                () -> metricBitmap("湿度·", humidity >= 0 ? String.valueOf(humidity) : "--",
                        "%", sx, density));
        v.setImageViewBitmap(R.id.coast_m1, m1);
        place(v, R.id.coast_m1, 43f * sx, 224f * sy, density);
        String windText = wind >= 0
                ? String.format(Locale.US, "%.1f", wind / 3.6d) : "--";
        Bitmap m2 = cached(bk + "m2|" + sx + "|" + windText,
                () -> metricBitmap("风速·", windText, "m/s", sx, density));
        v.setImageViewBitmap(R.id.coast_m2, m2);
        place(v, R.id.coast_m2, 271f * sx, 224f * sy, density);

        Bitmap art = cached(bk + "art|" + sx + "|" + sy,
                () -> artBitmap(Math.round(96f * sx * density), Math.round(59f * sy * density)));
        v.setImageViewBitmap(R.id.coast_lighthouse, art);
        place(v, R.id.coast_lighthouse, (PANEL_W - 38f - 96f) * sx, 24f * sy, density);

        Bitmap beach = cached(bk + "beach|" + sx + "|" + sy,
                () -> beachBitmap(Math.round(PANEL_W * sx * density), Math.round(100f * sy * density)));
        v.setImageViewBitmap(R.id.coast_beach, beach);
        place(v, R.id.coast_beach, 0f, 195f * sy, density);

        int code = cache == null ? -1 : cache.optInt("code", -1);
        double temp = cache == null ? Double.NaN : cache.optDouble("temp", Double.NaN);
        String cond = WeatherCodes.label(code);
        String tempText = Double.isNaN(temp) ? "--°" : Math.round(temp) + "°";
        int iconKind = WeatherCodes.iconKind(code);
        Bitmap sun = cached(bk + "stubicon|" + sx + "|" + iconKind,
                () -> stubIconBitmap(iconKind, Math.round(70f * sx * density), density));
        v.setImageViewBitmap(R.id.coast_sun, sun);
        topPadding(v, R.id.coast_sun, 19f * sy, density);

        Bitmap st = cached(bk + "stubtemp|" + sx + "|" + tempText + cond,
                () -> stubTempBitmap(tempText, cond, sx, density));
        v.setImageViewBitmap(R.id.coast_stubtemp, st);
        v.setContentDescription(R.id.coast_stubtemp, tempText + " " + cond);
        topPadding(v, R.id.coast_stubtemp, 85f * sy, density);

        JSONArray hourly = cache == null ? null : cache.optJSONArray("hourly");
        JSONArray hourlyCodes = cache == null ? null : cache.optJSONArray("hourlyCodes");
        int hourNow = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        Bitmap hours = cached(bk + "hours|" + sx + "|" + sy + "|" + hourNow + "|"
                + code + "|" + hourly + "|" + hourlyCodes,
                () -> hourlyRowsBitmap(hourly, hourlyCodes, code, hourNow, sx, sy, density));
        v.setImageViewBitmap(R.id.coast_hours, hours);
        topPadding(v, R.id.coast_hours, 148f * sy, density);

        Bitmap barcode = cached(bk + "barcode|" + sx + "|" + sy,
                () -> barcodeBitmap(Math.round(74f * sx * density), Math.round(24f * sy * density)));
        v.setImageViewBitmap(R.id.coast_barcode, barcode);
        topPadding(v, R.id.coast_barcode, 260f * sy, density);

        Bitmap perf = cached(bk + "perf|" + sx + "|" + sy,
                () -> perforationBitmap(Math.round(259f * sy * density), sx, sy, density));
        v.setImageViewBitmap(R.id.coast_perf, perf);
        topPadding(v, R.id.coast_perf, 16f * sx, density);

        // vc559: 缺口由票面背景自己挖洞，两个额外视图保持 GONE，不再用 API31 margin。

        return v;
    }

    /* ---------------- 定位辅助 ---------------- */

    // vc559: setViewPadding 自 API16 可用；定位不再依赖 API31 的 setViewLayoutMargin。
    private static void place(RemoteViews v, int id, float leftDp, float topDp, float density) {
        v.setViewPadding(id, WidgetScaling.px(leftDp, density),
                WidgetScaling.px(topDp, density), 0, 0);
    }

    private static void topPadding(RemoteViews v, int id, float topDp, float density) {
        v.setViewPadding(id, 0, WidgetScaling.px(topDp, density), 0, 0);
    }

    /* ---------------- 绘制辅助 ---------------- */

    private static Paint base(float sizePx, int color, boolean bold) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Typeface.create("sans-serif-condensed",
                bold ? Typeface.BOLD : Typeface.NORMAL));
        p.setTextSize(sizePx);
        p.setColor(color);
        return p;
    }

    private static Paint inkPaint(float sizePx) { return base(sizePx, INK, true); }
    private static Paint navyPaint(float sizePx) { return base(sizePx, NAVY, true); }

    private static float centerBaseline(Paint.FontMetrics fm, float h) {
        return h / 2f - (fm.ascent + fm.descent) / 2f;
    }

    private static Bitmap textBitmap(String text, float sizePx, Paint p, float letterSpacing) {
        p.setLetterSpacing(letterSpacing);
        Paint.FontMetrics fm = p.getFontMetrics();
        int w = Math.max(2, (int) Math.ceil(p.measureText(text)) + 2);
        int h = Math.max(2, (int) Math.ceil(fm.descent - fm.ascent));
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        new Canvas(b).drawText(text, 0f, -fm.ascent, p);
        return b;
    }

    /** vc560: 在已按槽位缩好字号的 paint 上套 look（渐变/单色）并绘出位图。 */
    private static Bitmap applyLookAndDraw(Context context, String text, Paint p,
                                           DesktopClockWidgetProvider.Look look) {
        Paint q = lookPaint(context, text, p.getTextSize(), look);
        q.setLetterSpacing(p.getLetterSpacing());
        Paint.FontMetrics fm = q.getFontMetrics();
        int w = Math.max(2, (int) Math.ceil(q.measureText(text)) + 2);
        int h = Math.max(2, (int) Math.ceil(fm.descent - fm.ascent));
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        new Canvas(b).drawText(text, 0f, -fm.ascent, q);
        return b;
    }

    private static Paint lookPaint(Context context, String text, float sizePx,
                                   DesktopClockWidgetProvider.Look look) {
        Paint p = base(sizePx, NAVY, true);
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

    private static Bitmap clockBitmap(Context context, String hms, float px,
                                      DesktopClockWidgetProvider.Look look, float density) {
        Paint p = lookPaint(context, hms, px, look);
        // vc560: 大时间不超过主票面可用宽（37dp 起点 + 38dp 右缘留白）。
        WidgetTextFit.fitText(p, hms, Math.max(px * 0.6f, (PANEL_W - 75f) * density));
        Paint.FontMetrics fm = p.getFontMetrics();
        int w = Math.max(2, (int) Math.ceil(p.measureText(hms)) + 2);
        int h = Math.max(2, (int) Math.ceil(fm.descent - fm.ascent));
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        new Canvas(b).drawText(hms, 0f, -fm.ascent, p);
        return b;
    }

    private static Bitmap lookTextBitmap(Context context, String text, float px,
                                         DesktopClockWidgetProvider.Look look,
                                         float letterSpacing) {
        Paint p = lookPaint(context, text, px, look);
        p.setLetterSpacing(letterSpacing);
        return textBitmap(text, px, p, letterSpacing);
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

    /** 反地理结果可能是繁体，统一转简体；失败时按常见字形兜底。 */
    private static String toSimplifiedChinese(String text) {
        if (text == null || text.isEmpty()) return "";
        try {
            android.icu.text.Transliterator t =
                    android.icu.text.Transliterator.getInstance("Traditional-Simplified");
            String out = t.transliterate(text);
            if (out != null && !out.isEmpty()) return out;
        } catch (Throwable ignored) {}
        return text.replace("龍", "龙").replace("華", "华").replace("區", "区")
                .replace("寶", "宝").replace("長", "长").replace("國", "国")
                .replace("陽", "阳").replace("東", "东").replace("門", "门")
                .replace("馬", "马").replace("鳥", "鸟").replace("風", "风")
                .replace("雲", "云").replace("電", "电").replace("視", "视")
                .replace("現", "现").replace("縣", "县").replace("鎮", "镇")
                .replace("鄉", "乡").replace("開", "开").replace("關", "关")
                .replace("樓", "楼").replace("總", "总").replace("數", "数");
    }

    private static Bitmap badgeBitmap(String text, float sx, float sy, float density) {
        float fs = 36f * sx * density;
        Paint p = base(fs, NAVY, true);
        p.setLetterSpacing(0.12f);
        float pad = 12f * sx * density;
        // vc560: 徽章总宽（含左右内边距）不超过主票面可用宽，字体变宽时缩字号。
        WidgetTextFit.fitText(p, text,
                Math.max(fs, (PANEL_W - 80f) * sx * density - pad * 2f));
        int w = Math.max(2, (int) Math.ceil(p.measureText(text) + pad * 2f));
        int h = Math.max(8, Math.round(42f * sy * density));
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(BADGE);
        c.drawRoundRect(new RectF(0f, 0f, w, h), h / 2f, h / 2f, bg);
        c.drawText(text, pad, centerBaseline(p.getFontMetrics(), h), p);
        return b;
    }

    private static Bitmap festBitmap(String text, float sx, float sy, float density) {
            Paint p = navyPaint(29f * sx * density);
            p.setLetterSpacing(0.02f);
            // vc560: 节日行从 271dp 起到主票面右缘，超出按实测缩字号。
            WidgetTextFit.fitText(p, text,
                    Math.max(29f * sx * density, (PANEL_W - 271f - 12f) * sx * density));
        Paint.FontMetrics fm = p.getFontMetrics();
        int w = Math.max(2, (int) Math.ceil(p.measureText(text)) + 2);
        int h = Math.max(2, (int) Math.ceil(fm.descent - fm.ascent));
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        new Canvas(b).drawText(text, 0f, -fm.ascent, p);
        return b;
    }

    private static Bitmap metricBitmap(String label, String value, String unit,
                                       float sx, float density) {
        float fsV = 30f * sx * density;
        float fsL = fsV;
        float fsU = fsV * 0.56f;
        Paint pl = inkPaint(fsL);
        Paint pv = navyPaint(fsV);
        Paint pu = base(fsU, INK2, false);
        pu.setAlpha(180);
                float gap = 7f * sx * density;
                // vc560: 气象行（湿度/风速）占主票面一半，超出按实测整体缩字号。
                float maxW = Math.max(fsV, (PANEL_W / 2f - 43f - 12f) * sx * density);
                float naturalM = pl.measureText(label) + gap + pv.measureText(value) + pu.measureText(unit);
                float mf = WidgetTextFit.shrinkFactor(naturalM, maxW, WidgetTextFit.MIN_FACTOR);
                if (mf < 1f) {
                    pl.setTextSize(pl.getTextSize() * mf);
                    pv.setTextSize(pv.getTextSize() * mf);
                    pu.setTextSize(pu.getTextSize() * mf);
                }
        Paint.FontMetrics fl = pl.getFontMetrics(), fv = pv.getFontMetrics();
        float w = pl.measureText(label) + gap + pv.measureText(value) + pu.measureText(unit);
        int h = Math.max(2, (int) Math.ceil(Math.max(fl.descent - fl.ascent,
                fv.descent - fv.ascent)));
        Bitmap b = Bitmap.createBitmap(Math.max(2, (int) Math.ceil(w) + 2), h,
                Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float y = centerBaseline(fv, h);
        c.drawText(label, 0f, centerBaseline(fl, h), pl);
        c.drawText(value, pl.measureText(label) + gap, y, pv);
        c.drawText(unit, pl.measureText(label) + gap + pv.measureText(value) + 0.6f * density,
                y, pu);
        return b;
    }

    /** v5a 里的 96x59 灯塔 SVG，用 Canvas Path 1:1 重画。 */
    private static Bitmap artBitmap(int w, int h) {
        int iw = Math.max(8, w), ih = Math.max(8, h);
        Bitmap b = Bitmap.createBitmap(iw, ih, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.scale(iw / 98f, ih / 60f);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.25f);
        p.setColor(INK2);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeCap(Paint.Cap.ROUND);
        Path path = new Path();
        path.moveTo(36.5f, 45f); path.lineTo(40f, 17f); path.lineTo(49f, 17f);
        path.lineTo(52.5f, 45f); path.close();
        path.moveTo(39.2f, 30.5f); path.lineTo(54.8f, 30.5f);
        path.moveTo(38.4f, 38f); path.lineTo(55.6f, 38f);
        path.moveTo(40.5f, 17f); path.lineTo(40.5f, 13.5f);
        path.lineTo(48.5f, 13.5f); path.lineTo(48.5f, 17f);
        path.moveTo(39.5f, 13.5f); path.lineTo(44.5f, 8f); path.lineTo(49.5f, 13.5f);
        path.moveTo(44.5f, 8f); path.lineTo(44.5f, 5f);
        path.moveTo(49.5f, 10.5f); path.lineTo(54f, 7.5f);
        path.moveTo(49.8f, 14f); path.lineTo(54.8f, 14.8f);
        path.moveTo(39.5f, 10.5f); path.lineTo(35f, 7.5f);
        path.moveTo(39.2f, 14f); path.lineTo(34.2f, 14.8f);
        path.moveTo(6f, 45f); path.lineTo(27f, 45f);
        path.moveTo(60f, 45f); path.lineTo(92f, 45f);
        path.moveTo(14f, 24f); path.quadTo(18.5f, 19.5f, 23f, 24f);
        path.moveTo(26f, 17.5f); path.quadTo(29.4f, 14.1f, 32.8f, 17.5f);
        path.moveTo(30f, 45f);
        path.cubicTo(36f, 40.5f, 44f, 38.5f, 52f, 40.5f);
        path.cubicTo(58f, 42f, 62f, 44.5f, 64.5f, 45f);
        c.drawPath(path, p);
        return b;
    }

    private static Path beachPath() {
        Path path = new Path();
        path.moveTo(325f, 97f);
        path.cubicTo(325.8f, 95.4f, 321.2f, 90.8f, 330f, 87.5f);
        path.cubicTo(338.8f, 84.2f, 366f, 78.8f, 378f, 77f);
        path.cubicTo(390f, 75.2f, 395.3f, 77.3f, 402f, 76.5f);
        path.cubicTo(408.7f, 75.7f, 412.7f, 74.3f, 418f, 72f);
        path.cubicTo(423.3f, 69.8f, 428.7f, 66.4f, 434f, 63f);
        path.cubicTo(439.3f, 59.6f, 444.7f, 54.2f, 450f, 51.5f);
        path.cubicTo(455.3f, 48.8f, 460.7f, 47.7f, 466f, 47f);
        path.cubicTo(471.3f, 46.3f, 476.7f, 47.5f, 482f, 47.5f);
        path.cubicTo(487.3f, 47.5f, 494f, 47.3f, 498f, 47f);
        path.cubicTo(502f, 46.7f, 503.2f, 46.5f, 506f, 45.5f);
        path.cubicTo(508.8f, 44.5f, 512.2f, 43.7f, 515f, 41f);
        path.cubicTo(517.8f, 38.3f, 520.3f, 32.5f, 523f, 29.5f);
        path.cubicTo(525.7f, 26.5f, 528.3f, 24.4f, 531f, 23f);
        path.cubicTo(533.7f, 21.6f, 534.3f, 22f, 539f, 21f);
        path.cubicTo(543.7f, 20f, 555.7f, 17.7f, 559f, 17f);
        path.lineTo(559f, 100f);
        path.lineTo(325f, 100f);
        path.close();
        return path;
    }

    private static Path beachLine() {
        Path path = new Path();
        path.moveTo(325f, 97f);
        path.cubicTo(325.8f, 95.4f, 321.2f, 90.8f, 330f, 87.5f);
        path.cubicTo(338.8f, 84.2f, 366f, 78.8f, 378f, 77f);
        path.cubicTo(390f, 75.2f, 395.3f, 77.3f, 402f, 76.5f);
        path.cubicTo(408.7f, 75.7f, 412.7f, 74.3f, 418f, 72f);
        path.cubicTo(423.3f, 69.8f, 428.7f, 66.4f, 434f, 63f);
        path.cubicTo(439.3f, 59.6f, 444.7f, 54.2f, 450f, 51.5f);
        path.cubicTo(455.3f, 48.8f, 460.7f, 47.7f, 466f, 47f);
        path.cubicTo(471.3f, 46.3f, 476.7f, 47.5f, 482f, 47.5f);
        path.cubicTo(487.3f, 47.5f, 494f, 47.3f, 498f, 47f);
        path.cubicTo(502f, 46.7f, 503.2f, 46.5f, 506f, 45.5f);
        path.cubicTo(508.8f, 44.5f, 512.2f, 43.7f, 515f, 41f);
        path.cubicTo(517.8f, 38.3f, 520.3f, 32.5f, 523f, 29.5f);
        path.cubicTo(525.7f, 26.5f, 528.3f, 24.4f, 531f, 23f);
        path.cubicTo(533.7f, 21.6f, 534.3f, 22f, 539f, 21f);
        path.cubicTo(543.7f, 20f, 555.7f, 17.7f, 559f, 17f);
        return path;
    }

    private static Bitmap beachBitmap(int w, int h) {
        int iw = Math.max(8, w), ih = Math.max(4, h);
        Bitmap b = Bitmap.createBitmap(iw, ih, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(SAND);
        c.save();
        c.scale(iw / 559f, ih / 100f);
        c.drawPath(beachPath(), fill);
        c.restore();

        Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        shadow.setStyle(Paint.Style.STROKE);
        shadow.setStrokeWidth(5.2f);
        shadow.setColor(SHADOW);
        c.save();
        c.scale(iw / 559f, ih / 100f);
        c.translate(0f, 5f);
        c.drawPath(beachLine(), shadow);
        c.restore();

        Paint foam = new Paint(Paint.ANTI_ALIAS_FLAG);
        foam.setStyle(Paint.Style.STROKE);
        foam.setStrokeWidth(4.4f);
        foam.setColor(FOAM);
        c.save();
        c.scale(iw / 559f, ih / 100f);
        c.drawPath(beachLine(), foam);
        c.restore();

        // vc492：沙滩覆盖在主券底部，必须同步挖掉下缺口左半边，
        // 否则下方只露出副券侧的 1/4 圆，看起来不是半圆。
        Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);
        clear.setXfermode(new android.graphics.PorterDuffXfermode(
                android.graphics.PorterDuff.Mode.CLEAR));
        float holeR = 12f * iw / PANEL_W;
        c.drawCircle(iw, ih, holeR, clear);
        return b;
    }

    /** v520: 海岸票三瓣云形，沿用现有配色：INK3 填充、INK2 描边。 */
    private static void drawCoastCloudShape(Canvas c, float left, float top, float n) {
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
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(INK3);
        fill.setStyle(Paint.Style.FILL);
        c.drawPath(path, fill);
        Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
        outline.setColor(INK2);
        outline.setStyle(Paint.Style.STROKE);
        outline.setStrokeWidth(Math.max(0.8f, n * 0.035f));
        outline.setStrokeJoin(Paint.Join.ROUND);
        outline.setStrokeCap(Paint.Cap.ROUND);
        c.drawPath(path, outline);
    }

    /** vc516: 按真实天气形态画小时图标；晴/少云再按昼夜区分太阳与月亮。 */
    private static Bitmap smallWeatherIconKind(int kind, float sizePx, float density) {
        int n = Math.max(8, Math.round(sizePx));
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(INK2);
        float cx = n / 2f, cy = n / 2f, r = n * 0.26f;
        if (kind == WeatherCodes.ICON_MOON) {
            p.setStyle(Paint.Style.FILL);
            c.drawCircle(cx, cy, r, p);
            Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);
            clear.setXfermode(new android.graphics.PorterDuffXfermode(
                    android.graphics.PorterDuff.Mode.CLEAR));
            c.drawCircle(cx + r * 0.55f, cy - r * 0.32f, r * 0.88f, clear);
            return b;
        }
        if (kind == WeatherCodes.ICON_SUN) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(0.8f, n * 0.045f));
            c.drawCircle(cx, cy, r, p);
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
                c.drawLine(cx + dx * r * 1.35f, cy + dy * r * 1.35f,
                        cx + dx * r * 1.85f, cy + dy * r * 1.85f, p);
            }
            return b;
        }
        if (kind == WeatherCodes.ICON_PARTLY_CLOUD_NIGHT) {
            p.setStyle(Paint.Style.FILL);
            c.drawCircle(n * 0.28f, n * 0.30f, n * 0.12f, p);
            Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);
            clear.setXfermode(new android.graphics.PorterDuffXfermode(
                    android.graphics.PorterDuff.Mode.CLEAR));
            float mr = n * 0.12f;
            c.drawCircle(n * 0.28f + mr * 0.55f, n * 0.30f - mr * 0.32f, mr * 0.88f, clear);
            Paint cloud = new Paint(Paint.ANTI_ALIAS_FLAG);
            drawCoastCloudShape(c, n * 0.18f, n * 0.18f, n * 0.78f);
            return b;
        }
        return stubIconBitmap(kind, n, density);
    }

    private static Bitmap hourlyRowsBitmap(JSONArray hourly, JSONArray hourlyCodes,
                                           int currentCode, int hourNow,
                                           float sx, float sy, float density) {
        int iw = Math.max(16, Math.round((STUB_W - 28f) * sx * density));
        int rowH = Math.max(12, Math.round(36f * sy * density));
        Bitmap b = Bitmap.createBitmap(iw, rowH * 3, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setColor(INK);
        line.setAlpha(Math.round(0.18f * 255f));
        line.setStrokeWidth(Math.max(1f, density));
        Paint label = base(27f * sx * density, INK, true);
        Paint temp = base(27f * sx * density, NAVY, true);
        float iconSize = 27f * sx * density;
        // vc560: 行内容 = 标签+温度+图标+两个间隙，超出槽位(iw)按实测整体缩字号。
        float rowNatural = label.measureText("23 时") + temp.measureText("88°")
                + iconSize + 2 * 7f * sx * density;
        float rf = WidgetTextFit.shrinkFactor(rowNatural, iw, WidgetTextFit.MIN_FACTOR);
        if (rf < 1f) {
            label.setTextSize(label.getTextSize() * rf);
            temp.setTextSize(temp.getTextSize() * rf);
            iconSize *= rf;
        }
        for (int i = 0; i < 3; i++) {
            float y = i * rowH;
            c.drawLine(0f, y, iw, y, line);
            String l = ((hourNow + 1 + i) % 24) + " 时";
            String t = "--°";
            if (hourly != null && hourly.length() > i + 1) {
                t = Math.round(hourly.optDouble(i + 1, Double.NaN)) + "°";
            }
            Paint.FontMetrics fl = label.getFontMetrics(), ft = temp.getFontMetrics();
            c.drawText(l, 0f, y + centerBaseline(fl, rowH), label);
            float tw = temp.measureText(t);
            float ix = iw - tw - iconSize - 7f * sx * density;
            int hour = (hourNow + 1 + i) % 24;
            int hourCode = hourlyCodes == null || i + 1 >= hourlyCodes.length()
                    ? currentCode : hourlyCodes.optInt(i + 1, currentCode);
            Bitmap icon = smallWeatherIconKind(
                    WeatherCodes.hourlyIconKind(hourCode, hour), iconSize, density);
            c.drawBitmap(icon, ix, y + (rowH - icon.getHeight()) / 2f, null);
            c.drawText(t, ix + iconSize + 7f * sx * density,
                    y + centerBaseline(ft, rowH), temp);
        }
        return b;
    }

    private static Bitmap stubIconBitmap(int kind, int n, float density) {
        n = Math.max(10, n);
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(INK2);
        if (kind == WeatherCodes.ICON_SUN) {
            float r = n * 12.6f / 70f;
            Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            fill.setColor(SUN_FILL);
            c.drawCircle(n / 2f, n / 2f, r, fill);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(n * 2.5f / 70f);
            c.drawCircle(n / 2f, n / 2f, r, p);
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
                float inner = r * 1.36f, outer = r * 1.95f;
                c.drawLine(n / 2f + dx * inner, n / 2f + dy * inner,
                        n / 2f + dx * outer, n / 2f + dy * outer, p);
            }
            return b;
        }
        if (kind == WeatherCodes.ICON_PARTLY_CLOUD) {
            float sx0 = n * 0.30f, sy0 = n * 0.30f, sr = n * 0.12f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(0.9f, n * 0.045f));
            c.drawCircle(sx0, sy0, sr, p);
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
                c.drawLine(sx0 + dx * sr * 1.4f, sy0 + dy * sr * 1.4f,
                        sx0 + dx * sr * 1.9f, sy0 + dy * sr * 1.9f, p);
            }
            p.setStyle(Paint.Style.FILL);
            drawCoastCloudShape(c, n * 0.18f, n * 0.18f, n * 0.78f);
            return b;
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(INK3);
        drawCoastCloudShape(c, 0, 0, n);
        if (kind == WeatherCodes.ICON_RAIN || kind == WeatherCodes.ICON_SNOW
                || kind == WeatherCodes.ICON_STORM) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, n * 0.04f));
            p.setStrokeCap(Paint.Cap.ROUND);
            if (kind == WeatherCodes.ICON_RAIN) {
                p.setColor(0xFF7FD3FF);
                for (int i = 0; i < 3; i++) {
                    float x = n * (0.40f + 0.14f * i);
                    c.drawLine(x, n * 0.74f, x - n * 0.05f, n * 0.90f, p);
                }
            } else if (kind == WeatherCodes.ICON_SNOW) {
                p.setColor(0xFFFFFFFF);
                float r = n * 0.06f;
                for (int i = 0; i < 2; i++) {
                    float fx = n * (0.44f + 0.18f * i), fy = n * 0.82f;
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

    private static Bitmap stubTempBitmap(String temp, String cond,
                float sx, float density) {
            float big = 34f * sx * density;
            float small = 20f * sx * density;
            Paint pb = navyPaint(big);
            Paint ps = navyPaint(small);
            ps.setLetterSpacing(0.12f);
            float gap = 9f * sx * density;
            // vc560: 整行温度+天气不超过副券可用宽 (STUB_W-20dp)；字体变宽按实测缩字号。
            float maxW = Math.max(big, (STUB_W - 20f) * sx * density);
            WidgetTextFit.fitText(pb, temp,
                    Math.max(big * 0.6f, maxW - gap - ps.measureText(cond)));
            WidgetTextFit.fitText(ps, cond,
                    Math.max(small * 0.6f, maxW - gap - pb.measureText(temp)));
        float wb = pb.measureText(temp);
        float ws = ps.measureText(cond);
        Paint.FontMetrics fb = pb.getFontMetrics(), fs = ps.getFontMetrics();
        int w = Math.max(2, (int) Math.ceil(wb + gap + ws) + 2);
        int h = Math.max(2, (int) Math.ceil(Math.max(fb.descent - fb.ascent,
                fs.descent - fs.ascent)));
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawText(temp, 0f, centerBaseline(fb, h), pb);
        c.drawText(cond, wb + gap, centerBaseline(fs, h), ps);
        return b;
    }

    private static final float[] BARCODE_X = {
            0f, 4.74f, 11.07f, 16.75f, 20.51f, 28.38f, 33.85f,
            38.97f, 46.15f, 50.94f, 56.75f, 63.93f, 68.72f, 75.21f
    };
    private static final float[] BARCODE_W = {
            2.85f, 1.58f, 1.58f, 1.90f, 5.38f, 1.58f, 1.90f,
            1.58f, 1.58f, 3.79f, 1.90f, 1.58f, 1.90f, 1.58f
    };

    private static Bitmap barcodeBitmap(int w, int h) {
        int iw = Math.max(16, w), ih = Math.max(4, h);
        Bitmap b = Bitmap.createBitmap(iw, ih, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint();
        p.setColor(NAVY);
        float scale = iw / 74f;
        for (int i = 0; i < BARCODE_X.length; i++) {
            float x0 = BARCODE_X[i] * scale;
            float x1 = (BARCODE_X[i] + BARCODE_W[i]) * scale;
            c.drawRect(x0, 0f, x1, ih, p);
        }
        return b;
    }

    private static Bitmap perforationBitmap(int h, float sx, float sy, float density) {
        int w = Math.max(2, Math.round(1.5f * sx * density));
        int ih = Math.max(8, h);
        Bitmap b = Bitmap.createBitmap(w, ih, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint();
        p.setColor(INK);
        p.setAlpha(Math.round(0.44f * 255f));
        float dash = 4f * sy * density;
        float gap = 6f * sy * density;
        for (float y = 0f; y < ih; y += dash + gap) {
            c.drawRect(0f, y, w, Math.min(ih, y + dash), p);
        }
        return b;
    }

    private static Bitmap notchBitmap(int size) {
        int n = Math.max(8, size);
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(PAPER);
        c.drawCircle(n / 2f, n / 2f, n / 2f, fill);
        Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(Math.max(0.8f, n * 0.04f));
        edge.setColor(INK);
        edge.setAlpha(32);
        c.drawCircle(n / 2f, n / 2f, n / 2f - edge.getStrokeWidth() / 2f, edge);
        return b;
    }

    static String tomorrowText(Context context, long now) {
        try {
            Calendar today = Calendar.getInstance();
            today.setTimeInMillis(now);
            android.icu.util.ChineseCalendar lunar = new android.icu.util.ChineseCalendar();

            String todayHoliday = holidayOf(today, lunar);
            if (todayHoliday != null) return "距离 " + todayHoliday + " 今天";

            Calendar tomorrow = Calendar.getInstance();
            tomorrow.setTimeInMillis(now);
            tomorrow.add(Calendar.DAY_OF_MONTH, 1);
            String tomorrowHoliday = holidayOf(tomorrow, lunar);
            if (tomorrowHoliday != null) return "距离 " + tomorrowHoliday + " 明天";

            // 今天和明天都不是节日时，显示距离下一个真实节日的天数；两天内隐藏天数。
            Calendar scan = Calendar.getInstance();
            scan.setTimeInMillis(tomorrow.getTimeInMillis());
            for (int days = 2; days <= 400; days++) {
                scan.add(Calendar.DAY_OF_MONTH, 1);
                String next = holidayOf(scan, lunar);
                if (next == null) continue;
                String when = days == 2 ? "后天" : days + "天";
                return "距离 " + next + " " + when;
            }
            return "";
        } catch (Throwable t) {
            return "";
        }
    }

    private static String holidayOf(Calendar cal, android.icu.util.ChineseCalendar lunar) {
        int month = cal.get(Calendar.MONTH) + 1;
        int day = cal.get(Calendar.DAY_OF_MONTH);
        int dow = cal.get(Calendar.DAY_OF_WEEK);
        lunar.setTimeInMillis(cal.getTimeInMillis());
        int lm = lunar.get(android.icu.util.ChineseCalendar.MONTH) + 1;
        int ld = lunar.get(android.icu.util.ChineseCalendar.DAY_OF_MONTH);
        boolean leap = lunar.get(android.icu.util.ChineseCalendar.IS_LEAP_MONTH) != 0;
        return HolidayCalendar.of(month, day, dow, lm, ld, leap);
    }

    /** vc490：把票面画成位图，并在撕口位置真正挖透明孔，让桌面壁纸透出来。 */
    private static Bitmap panelBackgroundBitmap(int w, int h, boolean main,
                                                float sx, float sy, float density) {
        int iw = Math.max(8, w), ih = Math.max(8, h);
        Bitmap b = Bitmap.createBitmap(iw, ih, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        int[] colors = main
                ? new int[]{0xFFE9F2F1, 0xFFD9E4E7, 0xFFC7D8DF}
                : new int[]{0xFFFEFAEC, 0xFFFDF8E6, 0xFFFBF2DB};
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new LinearGradient(0f, 0f, 0f, ih, colors, null, Shader.TileMode.CLAMP));
        float rx = 30f * sx * density;
        float ry = 30f * sy * density;
        Path shape = new Path();
        RectF rect = new RectF(0f, 0f, iw, ih);
        if (main) {
            shape.addRoundRect(rect, new float[]{rx, ry, 0f, 0f, 0f, 0f, rx, ry},
                    Path.Direction.CW);
        } else {
            shape.addRoundRect(rect, new float[]{0f, 0f, rx, ry, rx, ry, 0f, 0f},
                    Path.Direction.CW);
        }
        c.drawPath(shape, paint);

        Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);
        clear.setXfermode(new android.graphics.PorterDuffXfermode(
                android.graphics.PorterDuff.Mode.CLEAR));
        float holeX = main ? iw : 0f;
        // 参考图缺口是边缘咬入的半圆：圆心在票边，半径 12 设计 px。
        float holeR = 12f * sx * density;
        c.drawCircle(holeX, 0f, holeR, clear);
        c.drawCircle(holeX, ih, holeR, clear);
        return b;
    }

    /**
     * 缓存生成结果，但每次交给 RemoteViews 前复制一份。
     * launcher 异步 inflation 可能回收/改写上一次提交的 Bitmap；直接复用缓存实例会导致空白。
     */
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

    private static int flags() {
        int f = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) f |= PendingIntent.FLAG_IMMUTABLE;
        return f;
    }

    private static PendingIntent fastTickPending(Context context) {
        Intent i = new Intent(context, CoastTicketWidgetProvider.class)
                .setAction(ACTION_FAST_TICK);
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
        long at = now + ClockSecondsConfig.delayToNextSecond(now);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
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
        Intent i = new Intent(context, CoastTicketWidgetProvider.class).setAction(ACTION_TICK);
        return PendingIntent.getBroadcast(context, RC_TICK, i, flags());
    }

    private static void scheduleWatchdog(Context context) {
        if (ids(context).length == 0) return;
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        am.set(AlarmManager.RTC, System.currentTimeMillis() + WATCHDOG_INTERVAL_MS,
                watchdogPending(context));
    }

    private static void cancelWatchdog(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(watchdogPending(context));
    }

    private static PendingIntent fetchPending(Context context) {
        Intent i = new Intent(context, CoastTicketWidgetProvider.class)
                .setAction(ACTION_WEATHER_FETCH);
        return PendingIntent.getBroadcast(context, RC_FETCH, i, flags());
    }

    private static void scheduleFetch(Context context) {
        if (ids(context).length == 0) return;
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        long at = System.currentTimeMillis() + FETCH_INTERVAL_MS;
        am.setInexactRepeating(AlarmManager.RTC, at, FETCH_INTERVAL_MS, fetchPending(context));
    }

    private static void cancelFetch(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(fetchPending(context));
    }

    private static void cancelAll(Context context) {
        cancelFastTick(context);
        cancelWatchdog(context);
        cancelFetch(context);
    }

    /** 与天气组件共用同一个前台服务，不为海岸票再起第二个常驻服务。 */
    public static void ensureService(Context context) {
        try {
            Intent i = new Intent(context, DesktopClockWidgetService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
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
            final android.os.Handler h =
                    new android.os.Handler(android.os.Looper.getMainLooper());
            h.postDelayed(() -> { refreshAll(context); ensureService(context); }, 700L);
            h.postDelayed(() -> { refreshAll(context); ensureService(context); }, 2200L);
        } catch (Throwable ignored) {
        }
    }
}
