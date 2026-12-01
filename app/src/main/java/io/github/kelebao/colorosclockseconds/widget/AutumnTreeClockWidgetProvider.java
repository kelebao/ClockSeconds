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
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Bundle;
import android.widget.RemoteViews;

import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;

/** vc522：晚霞枯树刻度时钟，静态层缓存，刻度圈和数字时间每秒重画。 */
public final class AutumnTreeClockWidgetProvider extends AppWidgetProvider {
    static final String ACTION_TICK =
            "io.github.kelebao.colorosclockseconds.widget.TREE_TICK";
    public static final String ACTION_FAST_TICK =
            "io.github.kelebao.colorosclockseconds.widget.TREE_FAST_TICK";
    private static final int RC_TICK = 2611;
    private static final int RC_FAST_TICK = 2612;
    private static final int RC_OPEN = 2613;
    private static final long WATCHDOG_INTERVAL_MS = 15L * 60L * 1000L;
    private static final Object LOCK = new Object();
    private static final HashMap<String, Bitmap> CACHE = new HashMap<>();
    private static volatile long sLastFastRefreshAt = 0L;

    private static final int W = 2560;
    private static final int H = 1340;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int PALE = 0xFFEDE8FA;
    private static final int TREE = 0xFF1B1118;
    private static final int DIAL_CX = 112;
    private static final int DIAL_CY = 646;
    private static final int INNER_R = 406;
    private static final int OUTER_R = 646;
    private static final float DIAL_INNER_READ_ANGLE = 5f;
    private static final float DIAL_OUTER_READ_ANGLE = -3f;
    private static final int DIAL_BG_R0 = 288;
    private static final int DIAL_BG_R1 = 389;
    private static final int DIAL_BG_R2 = 677;
    private static final int DIAL_BG_R3 = 778;
    private static final int DIAL_TICK = 0xFFFFF6E0;
    private static final int DIAL_TICK_SOFT = 0xE6FFF6E0;
    private static final int DIAL_TICK_OUTLINE = 0xFF1C0C18;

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
        DesktopClockWidgetProvider.startRefresh(app);
    }

    @Override
    public void onEnabled(Context context) {
        super.onEnabled(context);
        if (!hasWidgets(context)) return;
        ensureService(context);
        nudgeRefresh(context);
        scheduleFastTick(context);
        scheduleWatchdog(context);
    }

    @Override
    public void onDisabled(Context context) {
        cancelAll(context);
        super.onDisabled(context);
    }

    @Override
    public void onDeleted(Context context, int[] appWidgetIds) {
        super.onDeleted(context, appWidgetIds);
        if (ids(context).length == 0) cancelAll(context);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager,
                                          int appWidgetId, Bundle newOptions) {
        updateOne(context, manager, appWidgetId, newOptions);
    }

    public static boolean hasWidgets(Context context) {
        if (context == null) return false;
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        return manager != null && manager.getAppWidgetIds(new ComponentName(
                context, AutumnTreeClockWidgetProvider.class)).length > 0;
    }

    public static void refreshAll(Context context) {
        if (context == null) return;
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        if (manager == null) return;
        for (int id : manager.getAppWidgetIds(new ComponentName(
                context, AutumnTreeClockWidgetProvider.class))) {
            updateOne(context, manager, id, null);
        }
    }

    /** 秒级路径：静态背景命中缓存，只重画刻度圈与数字时间；同秒去重。 */
    public static void refreshTime(Context context) {
        if (context == null) return;
        long now = System.currentTimeMillis();
        if (now - sLastFastRefreshAt < 700L) return;
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        if (manager == null) return;
        int[] all = ids(context);
        if (all.length == 0) return;
        for (int id : all) {
            try {
                int[] size = sizeDp(manager, id, null);
                float density = Math.max(1f, context.getResources().getDisplayMetrics().density);
                int w = Math.max(16, Math.round(size[0] * density));
                int h = Math.max(16, Math.round(size[1] * density));
                RemoteViews views = buildViews(context);
                views.setImageViewBitmap(R.id.tree_art, render(context, w, h, now));
                manager.updateAppWidget(id, views);
            } catch (Throwable ignored) {
            }
        }
        sLastFastRefreshAt = now;
    }

    public static RemoteViews buildPreviewViews(Context context, int widthDp, int heightDp) {
        float density = Math.max(1f, context.getResources().getDisplayMetrics().density);
        int w = Math.max(16, Math.round(widthDp * density));
        int h = Math.max(16, Math.round(heightDp * density));
        RemoteViews views = buildViews(context);
        views.setImageViewBitmap(R.id.tree_art, render(context, w, h, System.currentTimeMillis()));
        return views;
    }

    private static void updateOne(Context context, AppWidgetManager manager,
                                  int id, Bundle options) {
        if (context == null || manager == null) return;
        int[] size = sizeDp(manager, id, options);
        float density = Math.max(1f, context.getResources().getDisplayMetrics().density);
        int w = Math.max(16, Math.round(size[0] * density));
        int h = Math.max(16, Math.round(size[1] * density));
        RemoteViews views = buildViews(context);
        views.setImageViewBitmap(R.id.tree_art, render(context, w, h, System.currentTimeMillis()));
        manager.updateAppWidget(id, views);
    }

    private static RemoteViews buildViews(Context context) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_autumn_tree_clock);
        Intent open = new Intent(context, io.github.kelebao.colorosclockseconds.settings.WeatherWidgetActivity.class);
        int flags = flags();
        views.setOnClickPendingIntent(R.id.tree_root,
                PendingIntent.getActivity(context, RC_OPEN, open, flags));
        return views;
    }

    private static Bitmap render(Context context, int w, int h, long now) {
        Date date = new Date(now);
        Calendar cal = Calendar.getInstance(Locale.CHINA);
        cal.setTime(date);
        String dateText = new java.text.SimpleDateFormat("yyyy年M月d日", Locale.CHINA).format(date);
        String weekday = weekday(cal.get(Calendar.DAY_OF_WEEK));
        String key = "v525|base|" + w + "|" + h + "|" + dateText + "|" + weekday;
        Bitmap base = cached(key, () -> baseBitmap(w, h, dateText, weekday));
        Bitmap out = Bitmap.createBitmap(base);
        Canvas c = new Canvas(out);
        float sx = (float) w / W;
        float sy = (float) h / H;
        c.save();
        c.scale(sx, sy);
        drawRotatingDial(c, now);
        drawDigitalTime(c, cal);
        c.restore();
        out.setHasAlpha(true);
        return out;
    }

    private static Bitmap baseBitmap(int w, int h, String dateText, String weekday) {
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        float sx = (float) w / W;
        float sy = (float) h / H;
        c.save();
        c.scale(sx, sy);
        drawSky(c);
        drawSnow(c);
        drawTree(c);
        drawDate(c, dateText, weekday);
        c.restore();
        out.setHasAlpha(true);
        return out;
    }

    private static void drawSky(Canvas c) {
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setShader(new LinearGradient(0, 0, 0, H,
                new int[]{0xFF241426, 0xFF6B2A28, 0xFFC85B29, 0xFFD9A0A0, 0xFFC9C4E6},
                new float[]{0f, 0.18f, 0.38f, 0.58f, 1f}, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(0, 0, W, H), 110, 110, bg);
        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setShader(new RadialGradient(2040f, 180f, 40f, 2040f, 180f, 1150f,
                new long[]{android.graphics.Color.pack(0x66FFB45A), android.graphics.Color.pack(0x00000000)},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(0, 0, W, H), 110, 110, glow);
        Paint left = new Paint(Paint.ANTI_ALIAS_FLAG);
        left.setShader(new LinearGradient(0, 0, 1050, 0,
                new int[]{0xD41A1024, 0x701A1024, 0x001A1024},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(0, 0, W, H), 110, 110, left);
    }

    private static void drawSnow(Canvas c) {
        Paint snow = new Paint(Paint.ANTI_ALIAS_FLAG);
        snow.setShader(new LinearGradient(0, 800, 0, H,
                new int[]{0xFFABA6D2, 0xFFE9E6F3, 0xFFF6F3FA},
                new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        Path path = new Path();
        path.moveTo(0, 840);
        path.quadTo(520, 760, 1080, 845);
        path.quadTo(1700, 925, W, 810);
        path.lineTo(W, H);
        path.lineTo(0, H);
        path.close();
        c.drawPath(path, snow);
    }

    private static void drawTree(Canvas c) {
        Paint trunk = paint(TREE);
        trunk.setStyle(Paint.Style.STROKE);
        trunk.setStrokeCap(Paint.Cap.ROUND);
        trunk.setStrokeJoin(Paint.Join.ROUND);

        // Trunk: tapered curved silhouette instead of a straight stick.
        Path body = new Path();
        body.moveTo(1290, 1240);
        body.cubicTo(1265, 960, 1345, 700, 1300, 360);
        trunk.setStrokeWidth(82);
        c.drawPath(body, trunk);
        Path bodyHighlight = new Path();
        bodyHighlight.moveTo(1335, 1230);
        bodyHighlight.cubicTo(1320, 940, 1385, 690, 1335, 390);
        trunk.setStrokeWidth(34);
        c.drawPath(bodyHighlight, trunk);

        // Major limbs: curved paths with decreasing stroke width.
        drawLimb(c, trunk, 1315, 530, 1120, 420, 1010, 330, 38);
        drawLimb(c, trunk, 1330, 600, 1085, 560, 940, 505, 30);
        drawLimb(c, trunk, 1325, 455, 1510, 300, 1635, 210, 42);
        drawLimb(c, trunk, 1340, 540, 1600, 430, 1750, 380, 30);
        drawLimb(c, trunk, 1338, 660, 1545, 620, 1680, 645, 24);
        drawLimb(c, trunk, 1305, 390, 1215, 240, 1160, 145, 30);
        drawLimb(c, trunk, 1280, 760, 1100, 690, 990, 700, 22);
        drawLimb(c, trunk, 1295, 820, 1490, 770, 1605, 800, 20);

        // Fine twigs.
        trunk.setStrokeWidth(8);
        float[][] twigs = {
                {1120, 420, 1030, 385}, {1120, 420, 1060, 340}, {1010, 330, 960, 280},
                {1085, 560, 975, 555}, {940, 505, 865, 475}, {1510, 300, 1570, 225},
                {1635, 210, 1680, 150}, {1600, 430, 1710, 440}, {1750, 380, 1840, 350},
                {1545, 620, 1650, 590}, {1680, 645, 1770, 630}, {1215, 240, 1180, 170},
                {1160, 145, 1110, 105}, {990, 700, 920, 675}, {1605, 800, 1700, 790},
        };
        for (float[] t : twigs) c.drawLine(t[0], t[1], t[2], t[3], trunk);
    }

    private static void drawLimb(Canvas c, Paint p,
                                 float x0, float y0, float x1, float y1,
                                 float x2, float y2, float width) {
        p.setStrokeWidth(width);
        Path limb = new Path();
        limb.moveTo(x0, y0);
        limb.quadTo(x1, y1, x2, y2);
        c.drawPath(limb, p);
    }

    /** vc525 方案A：固定深紫弧底让刻标在雪地/天空上都清楚，双环仍随时间旋转。 */
    private static void drawDialBackdrop(Canvas c) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(DIAL_CX, DIAL_CY, DIAL_BG_R3,
                new int[]{0x002A1424, 0xC72A1424, 0xC72A1424, 0x002A1424},
                new float[]{(float) DIAL_BG_R0 / DIAL_BG_R3,
                        (float) DIAL_BG_R1 / DIAL_BG_R3,
                        (float) DIAL_BG_R2 / DIAL_BG_R3, 1f},
                Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(0, 0, W, H), 110, 110, p);
    }

    /**
     * v525: 两条同心刻标环绕画面外圆心旋转；奶油白刻标加深色描边，固定圆角读窗覆盖其上。
     */
    private static void drawRotatingDial(Canvas c, long now) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(now);
        float minute = cal.get(Calendar.MINUTE) + cal.get(Calendar.SECOND) / 60f
                + cal.get(Calendar.MILLISECOND) / 60000f;
        drawRing(c, minute, DIAL_CX, DIAL_CY, OUTER_R, DIAL_OUTER_READ_ANGLE,
                DIAL_TICK_SOFT, DIAL_TICK_SOFT, 52, 14, 32);
        drawRing(c, minute, DIAL_CX, DIAL_CY, INNER_R, DIAL_INNER_READ_ANGLE,
                DIAL_TICK, DIAL_TICK, 52, 14, 32);
    }

    private static void drawRing(Canvas c, float minute, int cx, int cy, int radius, float readAngle,
                                 int tickColor, int labelColor, float textSize,
                                 float minorLen, float majorLen) {
        Paint outline = paint(DIAL_TICK_OUTLINE);
        outline.setStrokeCap(Paint.Cap.ROUND);
        Paint tick = paint(tickColor);
        tick.setStrokeCap(Paint.Cap.ROUND);
        Paint labelOutline = paint(DIAL_TICK_OUTLINE);
        labelOutline.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        labelOutline.setTextSize(textSize);
        labelOutline.setTextAlign(Paint.Align.CENTER);
        labelOutline.setStyle(Paint.Style.STROKE);
        labelOutline.setStrokeWidth(5);
        Paint label = paint(labelColor);
        label.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        label.setTextSize(textSize);
        label.setTextAlign(Paint.Align.CENTER);
        for (int n = 0; n < 60; n++) {
            double a = Math.toRadians(readAngle + (minute - n) * 6f);
            float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
            boolean major = n % 5 == 0;
            float inner = radius - 40;
            float outer = radius + (major ? majorLen : minorLen);
            float width = major ? 10 : 5;
            outline.setStrokeWidth(width + 4);
            c.drawLine(cx + dx * inner, cy + dy * inner,
                    cx + dx * outer, cy + dy * outer, outline);
            tick.setStrokeWidth(width);
            c.drawLine(cx + dx * inner, cy + dy * inner,
                    cx + dx * outer, cy + dy * outer, tick);
            if (major) {
                float tx = cx + dx * (radius - 75);
                float ty = cy + dy * (radius - 75) + textSize * 0.35f;
                String text = String.valueOf(n);
                c.drawText(text, tx, ty, labelOutline);
                c.drawText(text, tx, ty, label);
            }
        }
    }

private static void drawDigitalTime(Canvas c, Calendar cal) {
        String hour = String.format(Locale.US, "%02d", cal.get(Calendar.HOUR_OF_DAY));
        String minute = String.format(Locale.US, "%02d", cal.get(Calendar.MINUTE));
        Paint big = paint(WHITE);
        big.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        big.setTextSize(300);
        c.drawText(hour, 120, 880, big);
        Paint pill = paint(0x00000000);
        pill.setStyle(Paint.Style.STROKE);
        pill.setStrokeWidth(6);
        pill.setColor(0xE6FFFFFF);
        c.drawRoundRect(new RectF(525, 690, 890, 885), 95, 95, pill);
        Paint small = paint(WHITE);
        small.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        small.setTextSize(160);
        small.setTextAlign(Paint.Align.CENTER);
        c.drawText(minute, 707, 838, small);
    }

    private static void drawDate(Canvas c, String dateText, String weekday) {
        Paint date = paint(WHITE);
        date.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        date.setTextSize(92);
        c.drawText(dateText, 1580, 690, date);
        Paint day = paint(WHITE);
        day.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        day.setTextSize(132);
        c.drawText(weekday, 1580, 850, day);
    }

    private static String weekday(int day) {
        switch (day) {
            case Calendar.SUNDAY: return "星期日";
            case Calendar.MONDAY: return "星期一";
            case Calendar.TUESDAY: return "星期二";
            case Calendar.WEDNESDAY: return "星期三";
            case Calendar.THURSDAY: return "星期四";
            case Calendar.FRIDAY: return "星期五";
            default: return "星期六";
        }
    }

    private static Bitmap cached(String key, java.util.function.Supplier<Bitmap> maker) {
        Bitmap source;
        synchronized (LOCK) {
            source = CACHE.get(key);
        }
        if (source == null) {
            source = maker.get();
            synchronized (LOCK) {
                if (CACHE.size() > 12) CACHE.clear();
                CACHE.put(key, source);
            }
        }
        return Bitmap.createBitmap(source);
    }

    private static Paint paint(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        return p;
    }

    private static int[] sizeDp(AppWidgetManager manager, int id, Bundle provided) {
        int minW = 300, minH = 160, maxW = 0, maxH = 0;
        Bundle o = provided != null ? provided : (manager == null ? null : manager.getAppWidgetOptions(id));
        if (o != null) {
            minW = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, minW);
            minH = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, minH);
            maxW = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0);
            maxH = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
        }
        int w = minW > 0 ? minW : (maxW > 0 ? maxW : 300);
        int h = minH > 0 ? minH : (maxH > 0 ? maxH : 160);
        if (maxW > 0) w = Math.min(w, maxW);
        if (maxH > 0) h = Math.min(h, maxH);
        return new int[]{w, h};
    }

    private static int[] ids(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        if (manager == null) return new int[0];
        return manager.getAppWidgetIds(new ComponentName(context, AutumnTreeClockWidgetProvider.class));
    }

    private static int flags() {
        int f = PendingIntent.FLAG_UPDATE_CURRENT;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            f |= PendingIntent.FLAG_IMMUTABLE;
        }
        return f;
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

    private static PendingIntent fastTickPending(Context context) {
        Intent i = new Intent(context, AutumnTreeClockWidgetProvider.class).setAction(ACTION_FAST_TICK);
        return PendingIntent.getBroadcast(context, RC_FAST_TICK, i, flags());
    }

    public static void resumeFastTick(Context context) {
        scheduleFastTick(context);
    }

    private static void scheduleFastTick(Context context) {
        if (!screenOn(context)) { cancelFastTick(context); return; }
        if (ids(context).length == 0) return;
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        long now = System.currentTimeMillis();
        long at = now + io.github.kelebao.colorosclockseconds.ClockSecondsConfig.delayToNextSecond(now);
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
                    && !am.canScheduleExactAlarms()) {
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
        Intent i = new Intent(context, AutumnTreeClockWidgetProvider.class).setAction(ACTION_TICK);
        return PendingIntent.getBroadcast(context, RC_TICK, i, flags());
    }

    private static void scheduleWatchdog(Context context) {
        if (ids(context).length == 0) return;
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am != null) {
            am.set(AlarmManager.RTC,
                    System.currentTimeMillis() + WATCHDOG_INTERVAL_MS, watchdogPending(context));
        }
    }

    private static void cancelWatchdog(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(watchdogPending(context));
    }

    private static void ensureService(Context context) {
        DesktopClockWidgetProvider.startRefresh(context);
    }

    private static void nudgeRefresh(Context context) {
        DesktopClockWidgetProvider.startRefresh(context);
    }

    private static void cancelAll(Context context) {
        cancelFastTick(context);
        cancelWatchdog(context);
    }
}
