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
import android.util.Log;
import android.widget.RemoteViews;

import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;

/** vc572：整卡合成后统一圆角裁切（刻度线不再伸出卡外）；背景圆角、左移 166 构图与小时边隙保留。 */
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
    private static final int READ_GOLD = 0xFFFFD896;
    private static final int PALE = 0xFFEDE8FA;
    private static final int TREE = 0xFF1B1118;
    private static final int DIAL_CX = 112;
    private static final int DIAL_CY = 646;
    private static final int INNER_R = 406;
    private static final int OUTER_R = 646;
    private static final float DIAL_INNER_READ_ANGLE = 5f;
    private static final float DIAL_OUTER_READ_ANGLE = -3f;
    /** vc564: 小时数字单独右移留出左缘空隙；刻度盘保持 vc562 一半藏入左缘的构图。 */
    private static final float HOUR_GAP_X = 60f;
    /** vc566: 累计左移量 = vc565 的 108 + 当前 19 左边距 116 的一半 58，取整 166 设计px。 */
    private static final float CLOCK_BLOCK_LEFT_X = 166f;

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

    /** vc585: 外圈秒刻度盘每秒 6°，靠 1 秒 fast tick 逐秒重画卡片位图驱动；
     *  沿用 vc581 的成熟口径：700ms 去重、按 screenOn/ids 判断、逐实例重画。 */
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
                RemoteViews views = buildViews(context, w, h);
                views.setImageViewBitmap(R.id.tree_art, render(context, w, h, now));
                applyLauncherTime(context, views, w, h, now);
                manager.updateAppWidget(id, views);
            } catch (Throwable ignored) {
                // 单次失败不打断其它组件。
            }
        }
        sLastFastRefreshAt = now;
    }

    public static RemoteViews buildPreviewViews(Context context, int widthDp, int heightDp) {
        float density = Math.max(1f, context.getResources().getDisplayMetrics().density);
        int w = Math.max(16, Math.round(widthDp * density));
        int h = Math.max(16, Math.round(heightDp * density));
        RemoteViews views = buildViews(context, w, h);
        views.setImageViewBitmap(R.id.tree_art, render(context, w, h, System.currentTimeMillis()));
        applyLauncherTime(context, views, w, h, System.currentTimeMillis());
        return views;
    }

    private static void updateOne(Context context, AppWidgetManager manager,
                                  int id, Bundle options) {
        if (context == null || manager == null) return;
        int[] size = sizeDp(manager, id, options);
        float density = Math.max(1f, context.getResources().getDisplayMetrics().density);
        int w = Math.max(16, Math.round(size[0] * density));
        int h = Math.max(16, Math.round(size[1] * density));
        RemoteViews views = buildViews(context, w, h);
        long now = System.currentTimeMillis();
        views.setImageViewBitmap(R.id.tree_art, render(context, w, h, now));
        applyLauncherTime(context, views, w, h, now);
        try {
            manager.updateAppWidget(id, views);
        } catch (Throwable t) {
            Log.e("SIC-WIDGET", "autumn update failed id=" + id + ", retry once", t);
            RemoteViews fallback = buildViews(context, w, h);
            fallback.setImageViewBitmap(R.id.tree_art, render(context, w, h, now));
            applyLauncherTime(context, fallback, w, h, now);
            manager.updateAppWidget(id, fallback);
        }
    }

    /** 统一画布：设计稿等比缩放后居中；剩余空间由位图边缘像素延伸填满（vc561），不留深紫黑边。 */
    private static int[] frame(int w, int h) {
        float s = WidgetScaling.uniform(w, h, W, H);
        int cw = Math.max(16, Math.round(W * s));
        int ch = Math.max(16, Math.round(H * s));
        int px = WidgetScaling.centerOffsetPx(w, W, s, 1f);
        int py = WidgetScaling.centerOffsetPx(h, H, s, 1f);
        return new int[]{cw, ch, px, py};
    }

    /** vc584: 分钟盘每分钟一圈；秒针画进卡片位图；数字时间交给 TextClock。 */
    private static void applyLauncherTime(Context context, RemoteViews views, int w, int h, long now) {
        float density = Math.max(1f, context.getResources().getDisplayMetrics().density);
        int[] f = frame(w, h);
        float s = WidgetScaling.uniform(w, h, W, H);
        float px = f[2], py = f[3];
        if (WidgetWideSlot.isWideSlot(w, h, W, H)) px = WidgetWideSlot.leftInsetPx(density);
        float hourSize = WidgetTextClock.fitSize(context, 240f, "00", 700f) * s;
        float minuteSize = WidgetTextClock.fitSize(context, 140f, "00", 300f) * s;
        int readX = Math.round(DIAL_CX + INNER_R * (float) Math.cos(Math.toRadians(DIAL_INNER_READ_ANGLE)));
        // vc584: 位图里的刻度盘先 translate(-CLOCK_BLOCK_LEFT_X) 再画，圆心实际在
        // 设计坐标 (DIAL_CX - CLOCK_BLOCK_LEFT_X)。TextClock 是独立视图不吃这个位移，
        // 这里必须用同一基准，否则数字与表盘错位。
        views.setViewPadding(R.id.tree_hour,
                Math.round(px + (48f + HOUR_GAP_X - CLOCK_BLOCK_LEFT_X) * s),
                Math.round(py + DIAL_CY * s - hourSize * 0.62f), 0, 0);
        // vc584: WidgetTextClock 默认格式是完整 HH:mm:ss，会覆盖布局里的 HH/mm，
        // 导致小时位显示成「20:39:23」、分钟位显示成「39:23」并互相重叠。
        WidgetTextClock.applyPx(views, R.id.tree_hour, hourSize, WHITE, "HH", "hh");
        views.setViewPadding(R.id.tree_minute,
                Math.round(px + (readX - 70f - CLOCK_BLOCK_LEFT_X) * s),
                Math.round(py + DIAL_CY * s - minuteSize * 0.62f), 0, 0);
        WidgetTextClock.applyPx(views, R.id.tree_minute, minuteSize, WHITE, "mm", "mm");
        // vc584: 秒针已画进卡片位图（与刻度盘同一坐标系），这里不再单独下发秒针视图。
    }

    private static RemoteViews buildViews(Context context, int w, int h) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_autumn_tree_clock);
        // vc561: 位图已铺满 w×h（边缘像素延伸），不再用 padding 留白露出根背景。
        Intent open = new Intent(context, io.github.kelebao.colorosclockseconds.settings.WeatherWidgetActivity.class);
        int flags = flags();
        views.setOnClickPendingIntent(R.id.tree_root,
                PendingIntent.getActivity(context, RC_OPEN, open, flags));
        return views;
    }

    private static Bitmap render(Context context, int w, int h, long now) {
        float density = context.getResources().getDisplayMetrics().density;
        Date date = new Date(now);
        Calendar cal = Calendar.getInstance(Locale.CHINA);
        cal.setTime(date);
        String dateText = new java.text.SimpleDateFormat("yyyy年M月d日", Locale.CHINA).format(date);
        String weekday = weekday(cal.get(Calendar.DAY_OF_WEEK));
        int[] f = frame(w, h);
        int cw = f[0], ch = f[1], px = f[2], py = f[3];
        // vc578: 扁格子重排——表盘/时间靠左、日期/星期贴右缘。
        // vc579: 不再贴左缘（用户反馈「14」与刻度盘像被切掉），保留 8dp 左内衬。
        boolean wide = WidgetWideSlot.isWideSlot(w, h, W, H);
        if (wide) px = WidgetWideSlot.leftInsetPx(density);
        // 日期层右移量：把「设计内容右缘 2440*s」推到「槽位右缘 - 右边距(120*s)」。
        float dateShiftPx = wide
                ? Math.max(0f, w - (float) px - 2440f * (cw / (float) W) - 120f * (cw / (float) W))
                : 0f;
        String bgKey = "v570|bg|" + w + "|" + h + "|" + Math.round(100f * density);
        Bitmap bg = cached(bgKey, () -> backgroundBitmap(w, h, density));
        String dateKey = "v566|date|" + cw + "|" + ch + "|" + WidgetTextFit.fontSignature() + "|" + dateText + "|" + weekday;
        Bitmap dateLayer = cached(dateKey, () -> dateBitmap(cw, ch, dateText, weekday));
        Bitmap out = Bitmap.createBitmap(bg);
        Canvas c = new Canvas(out);
        // vc572: 整卡合成后再按同一圆角路径裁切——刻度盘出血刻线不再越过圆角跑到卡外
        // （vc570 只裁了背景，刻度盘叠画未经裁切，用户标注左上/左下角有线伸出）。
        float cardRadius = Math.max(18f, 28f * density);
        Path cardClip = new Path();
        cardClip.addRoundRect(new RectF(0f, 0f, w, h), cardRadius, cardRadius, Path.Direction.CW);
        c.save();
        c.clipPath(cardClip);
        c.drawBitmap(dateLayer, px + Math.round(dateShiftPx), py, null);
        c.save();
        c.translate(px, py);
        applyDesignTransform(c, cw, ch);
        c.translate(-CLOCK_BLOCK_LEFT_X, 0f);
        drawRotatingDial(c, now);
        // vc582: 数字由 TextClock 叠加，静态画布不再画时间。
        c.restore();
        c.restore();
        out.setHasAlpha(true);
        return out;
    }

    /** vc562/vc570: 背景铺满整个槽位；vc570 起自带抗锯齿圆角遮罩，
     *  非遮罩桌面（见用户截图的第三方 launcher）也能圆角显示，ColorOS 再遮罩一次不冲突。 */
    private static Bitmap backgroundBitmap(int w, int h, float density) {
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        float radius = Math.max(18f, 28f * density);
        c.save();
        Path clip = new Path();
        clip.addRoundRect(new RectF(0f, 0f, w, h), radius, radius, Path.Direction.CW);
        c.clipPath(clip);
        c.scale(w / (float) W, h / (float) H);
        drawSky(c);
        drawSnow(c);
        c.restore();
        out.setHasAlpha(true);
        return out;
    }

    /** vc562: 静态日期层单独缓存，仍按设计画布等比缩放后居中。 */
    private static Bitmap dateBitmap(int w, int h, String dateText, String weekday) {
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.save();
        applyDesignTransform(c, w, h);
        drawDate(c, dateText, weekday);
        c.restore();
        out.setHasAlpha(true);
        return out;
    }
    private static void applyDesignTransform(Canvas c, int w, int h) {
        float s = WidgetScaling.uniform(w, h, W, H);
        c.translate(WidgetScaling.centerOffsetPx(w, W, s, 1f),
                WidgetScaling.centerOffsetPx(h, H, s, 1f));
        c.scale(s, s);
    }

    private static void drawSky(Canvas c) {
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setShader(new LinearGradient(0, 0, 0, H,
                new int[]{0xFF241426, 0xFF6B2A28, 0xFFC85B29, 0xFFD9A0A0, 0xFFC9C4E6},
                new float[]{0f, 0.18f, 0.38f, 0.58f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(new RectF(0, 0, W, H), bg);
        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setShader(new RadialGradient(2040f, 180f, 40f, 2040f, 180f, 1150f,
                new long[]{android.graphics.Color.pack(0x66FFB45A), android.graphics.Color.pack(0x00000000)},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(new RectF(0, 0, W, H), glow);
        Paint left = new Paint(Paint.ANTI_ALIAS_FLAG);
        left.setShader(new LinearGradient(0, 0, 1050, 0,
                new int[]{0xD41A1024, 0x701A1024, 0x001A1024},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(new RectF(0, 0, W, H), left);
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
        Paint haze = paint(0x8C3E3B4E);
        c.drawPath(path, haze);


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

    /**
     * v534: 刻度盘恢复原坐标 112/646；直线径向刻线沿同心圆排布，分钟读窗对准内圈当前分钟。
     */
    private static void drawRotatingDial(Canvas c, long now) {
        // vc585: 恢复 vc581 原设计——外圈秒刻度盘按秒角转（每秒 6°、60 秒一圈），
        // 内圈分钟盘按分钟角转。vc582 曾把外圈也改成分钟角，导致外圈 12 分钟才转一圈、
        // 肉眼看起来像静止。内圈数字读窗仍由 TextClock 叠加显示当前分钟。
        drawRing(c, AnalogClockAngles.secondScale(now), DIAL_CX, DIAL_CY, OUTER_R,
                DIAL_OUTER_READ_ANGLE, 0xB3FFFFFF, 0xB3FFFFFF, 48, 12, 28, false, false);
        drawRing(c, AnalogClockAngles.minuteScale(now), DIAL_CX, DIAL_CY, INNER_R,
                DIAL_INNER_READ_ANGLE, WHITE, WHITE, 52, 14, 32, true, true);
        Paint dot = paint(READ_GOLD);
        c.drawCircle(DIAL_CX + INNER_R, DIAL_CY, 7f, dot);
    }

private static void drawRing(Canvas c, float rotation, int cx, int cy, int radius, float readAngle,
                                 int tickColor, int labelColor, float textSize,
                                 float minorLen, float majorLen,
                                 boolean sequentialLabels, boolean gapAtRead) {
        Paint tick = paint(tickColor);
        tick.setStyle(Paint.Style.FILL);
        tick.setStrokeCap(Paint.Cap.ROUND);
        Paint label = paint(labelColor);
        label.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        label.setTextSize(textSize);
        // vc560: 盘面标签不超过半径间隙（75px 向内）；字体变宽按实测缩。
        WidgetTextFit.fitText(label, "55", 90f);
        label.setTextAlign(Paint.Align.CENTER);
        for (int n = 0; n < 60; n++) {
            double a = Math.toRadians(readAngle + rotation - n * 6f);
            float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
            double delta = ((readAngle + rotation - n * 6f + 180f) % 360f + 360f) % 360f - 180f;
            if (gapAtRead && Math.abs(delta) < 14f) continue;
            boolean major = n % 5 == 0;
            float inner = radius - 40;
            float outer = radius + (major ? majorLen : minorLen);
            tick.setStrokeWidth(major ? 12 : 6);
            c.drawLine(cx + dx * inner, cy + dy * inner,
                    cx + dx * outer, cy + dy * outer, tick);
            if (major) {
                String text = sequentialLabels ? String.valueOf(AnalogClockAngles.majorTickLabel(n)) : String.valueOf(n);
                c.drawText(text, cx + dx * (radius - 75),
                        cy + dy * (radius - 75) + textSize * 0.35f, label);
            }
        }
    }

private static void drawDigitalTime(Canvas c, Calendar cal) {
        String hour = String.format(Locale.US, "%02d", cal.get(Calendar.HOUR_OF_DAY));
        String minute = String.format(Locale.US, "%02d", cal.get(Calendar.MINUTE));
        Paint big = paint(WHITE);
        big.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        big.setTextSize(240);
        // vc560/vc564: 小时两位数不超过读窗左界（x=108 到读窗右缘约 48+900）；字体变宽按实测缩。
        WidgetTextFit.fitText(big, hour, 700f);
        Paint.FontMetrics bigMetrics = big.getFontMetrics();
        float centerY = DIAL_CY;
        float bigBaseline = centerY - (bigMetrics.ascent + bigMetrics.descent) / 2f;
        c.drawText(hour, 48 + HOUR_GAP_X, bigBaseline, big);
        int readX = Math.round(DIAL_CX + INNER_R * (float) Math.cos(Math.toRadians(DIAL_INNER_READ_ANGLE)));
        Paint small = paint(WHITE);
        small.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        small.setTextSize(140);
        // vc560: 分钟两位数按读窗宽度约束；字体变宽按实测缩。
        WidgetTextFit.fitText(small, minute, 300f);
        small.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics smallMetrics = small.getFontMetrics();
        float smallBaseline = centerY - (smallMetrics.ascent + smallMetrics.descent) / 2f;
        c.drawText(minute, readX, smallBaseline, small);
    }

private static void drawDate(Canvas c, String dateText, String weekday) {
Paint date = paint(WHITE);
date.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
date.setTextSize(112);
// vc560: 日期/星期从 1520 起、右缘 2440；字体变宽按实测缩字号。
WidgetTextFit.fitText(date, dateText, 920f);
c.drawText(dateText, 1520, 690, date);
Paint day = paint(WHITE);
day.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
day.setTextSize(132);
WidgetTextFit.fitText(day, weekday, 920f);
c.drawText(weekday, 1520, 850, day);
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
        return new int[]{w, WidgetScaling.correctedHeight(w, h)};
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
        // vc585: 外圈秒刻度盘需要 1 秒 tick 驱动，沿用 vc581 的成熟实现：
        // 有精确闹钟权限用 setExact，无权限降级 set(RTC)，并做 screenOn/ids 判断。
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
