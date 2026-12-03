package io.github.kelebao.colorosclockseconds.widget;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint.FontMetrics;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.app.WallpaperManager;
import android.os.Build;
import android.os.Bundle;
import android.text.TextPaint;
import android.widget.TextView;
import android.view.View;
import android.widget.RemoteViews;

import io.github.kelebao.colorosclockseconds.ClockSecondsConfig;
import io.github.kelebao.colorosclockseconds.GradientShaderFactory;
import io.github.kelebao.colorosclockseconds.GradientTextSpan;
import io.github.kelebao.colorosclockseconds.R;
import io.github.kelebao.colorosclockseconds.settings.WeatherWidgetActivity;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 桌面时钟小组件：默认开启；由 {@link DesktopClockWidgetService} 每秒刷新逐位颜色。 */
public class DesktopClockWidgetProvider extends AppWidgetProvider {
    public static final String PREFS_NAME = "clock_seconds_settings";
    public static final String PREF_ENABLED = "desktop_widget_enabled";

    private static final int[] DIGIT_FLIPS = {
            R.id.widget_h0_flip, R.id.widget_h1_flip, R.id.widget_m0_flip,
            R.id.widget_m1_flip, R.id.widget_s0_flip, R.id.widget_s1_flip
    };
    private static final int[][] DIGIT_CHILDREN = {
            {R.id.widget_h0_a, R.id.widget_h0_b},
            {R.id.widget_h1_a, R.id.widget_h1_b},
            {R.id.widget_m0_a, R.id.widget_m0_b},
            {R.id.widget_m1_a, R.id.widget_m1_b},
            {R.id.widget_s0_a, R.id.widget_s0_b},
            {R.id.widget_s1_a, R.id.widget_s1_b}
    };
    private static final int DEFAULT_TEXT = 0xFFFFFFFF;
    private static final int COLON_TEXT = 0xB3FFFFFF;
    // vc559: design canvas from desktop_clock_widget_info.xml (250x90dp).
    private static final float DESIGN_W = 250f;
    private static final float DESIGN_H = 90f;
    private static final float DESIGN_DIGIT_SP = (DESIGN_W - 12f) / 4.9f;
    private static final String ACTION_PINNED = "io.github.kelebao.colorosclockseconds.widget.WIDGET_PINNED";
    private static final String ACTION_TICK = "io.github.kelebao.colorosclockseconds.widget.TICK";
    private static final int ALARM_REQUEST_CODE = 1002;
    private static final int PREVIEW_WIDGET_ID = -1;
    private static final String KEY_LAST_HMS = "last_hms";
    private static final String KEY_FLIP_IDXS = "flip_idxs";
    // vc423: self-check heartbeat keys.
    private static final String KEY_LAST_TICK_AT = "widget_last_tick_at";
    private static final String KEY_LAST_TICK_HMS = "widget_last_tick_hms";
    private static final String KEY_TICK_COUNT = "widget_tick_count";
    private static final String KEY_SERVICE_ALIVE_AT = "widget_service_alive_at";
    private static final String KEY_DISPLAY_AT = "widget_display_at";
    private static final String KEY_DISPLAY_HMS = "widget_display_hms";
    // vc427: 服务存活/重启/累计 tick，用来区分“服务真的停了”和“只是本轮诊断刚好补刷”。
    static final String KEY_TICK_COUNT_TOTAL = "widget_tick_count_total";
    static final String KEY_TICK_COUNT_SESSION = "widget_tick_count_session";
    static final String KEY_SERVICE_STARTED_AT = "widget_service_started_at";
    static final String KEY_SERVICE_RESTARTS = "widget_service_restart_count";
    private static final String KEY_DIAG_PREV_AT = "widget_diag_prev_at";
    private static final String KEY_DIAG_PREV_TOTAL = "widget_diag_prev_total";
    private static final String ACTION_WATCHDOG =
            "io.github.kelebao.colorosclockseconds.widget.WATCHDOG";
    private static final int WATCHDOG_REQUEST_CODE = 1003;

    /** vc437: 默认开启且忽略旧开关值，老用户升级后也保持开启。 */
    public static boolean isEnabled(Context context) {
        return context != null;
    }

    public static void setEnabled(Context context, boolean enabled) {
        if (context == null) return;
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putBoolean(PREF_ENABLED, enabled).apply();
        sync(context);
    }

    /** 当前桌面是否已有本组件；已有则不再重复弹系统添加确认。 */
    public static boolean hasWidgets(Context context) {
        if (context == null) return false;
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        if (manager == null) return false;
        return manager.getAppWidgetIds(new ComponentName(context, DesktopClockWidgetProvider.class)).length > 0;
    }

    /** 开关打开时请求 Launcher 把组件固定到主屏；Android 不允许应用无确认静默添加。 */
    public static boolean requestPin(Context context) {
        if (context == null) return false;
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        if (manager == null || !manager.isRequestPinAppWidgetSupported()) return false;
        Intent callback = new Intent(context, DesktopClockWidgetProvider.class).setAction(ACTION_PINNED);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pending = PendingIntent.getBroadcast(context, 1001, callback, flags);
        ComponentName cn = new ComponentName(context, DesktopClockWidgetProvider.class);
        return manager.requestPinAppWidget(cn, null, pending);
    }

    /** 开关变化或安装后调用：立即重绘并按启用态安排/取消秒刷新。 */
    public static void sync(Context context) {
        if (context == null) return;
        ComponentName cn = new ComponentName(context, DesktopClockWidgetProvider.class);
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager == null ? new int[0] : manager.getAppWidgetIds(cn);
        for (int id : ids) updateOne(context, manager, id);
        boolean simpleActive = isEnabled(context) && ids.length > 0;
        boolean weatherActive = WeatherClockWidgetProvider.hasWidgets(context);
        boolean coastActive = CoastTicketWidgetProvider.hasWidgets(context);
        boolean limeActive = LimeWeatherClockWidgetProvider.hasWidgets(context);
        boolean treeActive = AutumnTreeClockWidgetProvider.hasWidgets(context);
        if (simpleActive) {
            scheduleTick(context);
        } else {
            cancelTick(context);
        }
        if (simpleActive || weatherActive || coastActive || limeActive || treeActive) {
            scheduleWatchdog(context);
            startRefresh(context);
        } else {
            cancelWatchdog(context);
            context.stopService(new Intent(context, DesktopClockWidgetService.class));
        }
    }

    /** 数字、天气、海岸票、绿意天气五者任一存在即启动公共服务；都没有时不驻留。 */
    public static void startRefresh(Context context) {
        if (context == null) return;
        boolean simpleActive = isEnabled(context) && hasWidgets(context);
        boolean weatherActive = WeatherClockWidgetProvider.hasWidgets(context);
        boolean coastActive = CoastTicketWidgetProvider.hasWidgets(context);
        boolean limeActive = LimeWeatherClockWidgetProvider.hasWidgets(context);
        boolean treeActive = AutumnTreeClockWidgetProvider.hasWidgets(context);
        if (!simpleActive && !weatherActive && !coastActive && !limeActive && !treeActive) return;
        Intent service = new Intent(context, DesktopClockWidgetService.class);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(service);
            else context.startService(service);
        } catch (RuntimeException ignored) {
            // 部分 ROM 拒绝前台服务时仍由精确闹钟兜底刷新。
        }
    }

    /** vc443: 屏灭时停掉 1 秒闹钟，只留低频看门狗；亮屏广播会立即恢复秒刷新。 */
    private static boolean screenOn(Context context) {
        try {
            android.os.PowerManager pm =
                    (android.os.PowerManager) context.getSystemService(Context.POWER_SERVICE);
            return pm == null || pm.isInteractive();
        } catch (Throwable ignored) {
            return true;
        }
    }

    /** 用 AlarmManager 直接唤醒本接收器刷新组件，避免后台启动前台服务被 ROM 限制。 */
    private static void scheduleTick(Context context) {
        if (!screenOn(context)) {
            cancelTick(context);
            scheduleWatchdog(context);
            return;
        }
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) return;
        long now = System.currentTimeMillis();
        long triggerAt = now + ClockSecondsConfig.delayToNextSecond(now);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarms.canScheduleExactAlarms()) {
                alarms.set(AlarmManager.RTC, triggerAt, tickPending(context));
            } else {
                alarms.setExact(AlarmManager.RTC, triggerAt, tickPending(context));
            }
        } catch (SecurityException ignored) {
            alarms.set(AlarmManager.RTC, triggerAt, tickPending(context));
        }
    }

    private static void cancelTick(Context context) {
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms != null) alarms.cancel(tickPending(context));
    }

    /** vc423: 60s 非唤醒看门狗，服务被杀 / tick 链断掉时自动把秒刷新拉起来；息屏不唤醒 CPU。 */
    private static void scheduleWatchdog(Context context) {
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) return;
        long triggerAt = System.currentTimeMillis() + 60_000L;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarms.canScheduleExactAlarms()) {
                alarms.set(AlarmManager.RTC, triggerAt, watchdogPending(context));
            } else {
                alarms.setExact(AlarmManager.RTC, triggerAt, watchdogPending(context));
            }
        } catch (SecurityException ignored) {
            alarms.set(AlarmManager.RTC, triggerAt, watchdogPending(context));
        }
    }

    private static void cancelWatchdog(Context context) {
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms != null) alarms.cancel(watchdogPending(context));
    }

    private static PendingIntent watchdogPending(Context context) {
        Intent w = new Intent(context, DesktopClockWidgetProvider.class).setAction(ACTION_WATCHDOG);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(context, WATCHDOG_REQUEST_CODE, w, flags);
    }

    private static PendingIntent tickPending(Context context) {
        Intent tick = new Intent(context, DesktopClockWidgetProvider.class).setAction(ACTION_TICK);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(context, ALARM_REQUEST_CODE, tick, flags);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_PINNED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                || Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_USER_UNLOCKED.equals(action)) {
            sync(context);
        } else if (ACTION_WATCHDOG.equals(action)) {
            boolean simpleActive = isEnabled(context) && hasWidgets(context);
            boolean weatherActive = WeatherClockWidgetProvider.hasWidgets(context);
            boolean coastActive = CoastTicketWidgetProvider.hasWidgets(context);
        boolean limeActive = LimeWeatherClockWidgetProvider.hasWidgets(context);
        boolean treeActive = AutumnTreeClockWidgetProvider.hasWidgets(context);
            if (!simpleActive && !weatherActive && !coastActive && !limeActive && !treeActive) {
                cancelTick(context);
                cancelWatchdog(context);
                context.stopService(new Intent(context, DesktopClockWidgetService.class));
                return;
            }
            if (simpleActive) {
                refreshTime(context);
                if (screenOn(context)) scheduleTick(context);
            }
            startRefresh(context);
            if (!screenOn(context)) scheduleWatchdog(context);
        } else if (Intent.ACTION_SCREEN_ON.equals(action)
                || Intent.ACTION_USER_PRESENT.equals(action)) {
            // vc443: 亮屏立刻补一帧并重新挂上 1 秒闹钟，不必等看门狗。
            if (isEnabled(context) && hasWidgets(context)) {
                refreshTime(context);
                scheduleTick(context);
            }
            if (WeatherClockWidgetProvider.hasWidgets(context)) {
                WeatherClockWidgetProvider.refreshTime(context);
            }
        } else if (ACTION_TICK.equals(action)) {
            if (isEnabled(context) && hasWidgets(context)) {
                refreshTime(context);
                if (screenOn(context)) scheduleTick(context);
                else scheduleWatchdog(context);
            } else {
                cancelTick(context);
                cancelWatchdog(context);
                boolean weatherActive = WeatherClockWidgetProvider.hasWidgets(context);
                boolean coastActive = CoastTicketWidgetProvider.hasWidgets(context);
        boolean limeActive = LimeWeatherClockWidgetProvider.hasWidgets(context);
        boolean treeActive = AutumnTreeClockWidgetProvider.hasWidgets(context);
                if (weatherActive || coastActive || limeActive || treeActive) startRefresh(context);
                else context.stopService(new Intent(context, DesktopClockWidgetService.class));
            }
        }
        super.onReceive(context, intent);
    }

    @Override
    public void onEnabled(Context context) {
        super.onEnabled(context);
        sync(context);
    }

    @Override
    public void onDisabled(Context context) {
        sync(context);
        super.onDisabled(context);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        for (int id : appWidgetIds) updateOne(context, manager, id);
        sync(context);
    }

    /** vc399: 用户拉伸组件或 Launcher 重建尺寸时，按新的 options 立即重排，不等下一秒 tick。 */
    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager,
                                          int appWidgetId, Bundle newOptions) {
        updateOne(context, manager, appWidgetId, newOptions);
    }

    /** 由秒刷新服务调用，只更新时间和日期，不重复触发服务调度。 */
    static void refreshTime(Context context) {
        if (!isEnabled(context)) return;
        ComponentName cn = new ComponentName(context, DesktopClockWidgetProvider.class);
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        if (manager == null) return;
        int[] ids = manager.getAppWidgetIds(cn);
        for (int id : ids) updateOne(context, manager, id);
        // vc423: heartbeat is diagnostics-only (test build). Formal build skips the per-second
        // SharedPreferences write entirely — R8 also strips this block.
        if (io.github.kelebao.colorosclockseconds.BuildConfig.ENABLE_DIAGNOSTICS && ids.length > 0) {
            SharedPreferences sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            long now = System.currentTimeMillis();
            // vc427: 这里只记“最后一次 tick 时间”，累计次数由服务 beatHeart 维护，
            // 避免服务被杀后 refreshTime 的旧计数把“服务早已停”伪装成“还在增长”。
            sp.edit()
                    .putLong(KEY_LAST_TICK_AT, now)
                    .putString(KEY_LAST_TICK_HMS,
                            new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(now)))
                    .apply();
        }
    }

    private static void updateOne(Context context, AppWidgetManager manager, int id) {
        updateOne(context, manager, id, null);
    }

    private static void updateOne(Context context, AppWidgetManager manager, int id, Bundle options) {
        RemoteViews views = buildBaseViews(context);
        boolean enabled = isEnabled(context);
        int[] size = widgetSizeDp(manager, id, options);
        float scale = applyCanvas(context, views, size[0], size[1]);
        applyGlassBackground(context, views,
                Math.round(DESIGN_W * scale), Math.round(DESIGN_H * scale));
        views.setViewVisibility(R.id.widget_time_row, enabled ? View.VISIBLE : View.GONE);
        views.setViewVisibility(R.id.widget_date, enabled ? View.VISIBLE : View.GONE);
        views.setViewVisibility(R.id.widget_off_hint, enabled ? View.GONE : View.VISIBLE);
        if (!enabled) {
            views.setTextViewText(R.id.widget_off_hint,
                    context.getString(R.string.widget_off_hint));
            manager.updateAppWidget(id, views);
            return;
        }
        float boost = WidgetScaling.verticalBoost(size[0], size[1], DESIGN_W, DESIGN_H);
        String shownHms = applyTime(context, views, id, scale, boost);
        manager.updateAppWidget(id, views);
        // vc426: display heartbeat is written only after RemoteViews were submitted.
        if (io.github.kelebao.colorosclockseconds.BuildConfig.ENABLE_DIAGNOSTICS) {
            SharedPreferences sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            sp.edit().putLong(KEY_DISPLAY_AT, System.currentTimeMillis())
                    .putString(KEY_DISPLAY_HMS, shownHms).apply();
        }
    }

    /** SwiftUI glassEffect 风格的静态近似：壁纸折射 + 轻模糊 + 透明叠层 + 边缘高光。 */
    private static void applyGlassBackground(Context context, RemoteViews views) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] wh = new int[]{250, 90};
        try {
            Bundle o = manager.getAppWidgetOptions(PREVIEW_WIDGET_ID);
            if (o != null) {
                wh[0] = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, wh[0]);
                wh[1] = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, wh[1]);
            }
        } catch (Throwable ignored) {}
        applyGlassBackground(context, views, wh[0], wh[1]);
    }

    private static void applyGlassBackground(Context context, RemoteViews views,
                                             int widthDp, int heightDp) {
        if (context == null || views == null) return;
        try {
            float density = Math.max(1f, context.getResources().getDisplayMetrics().density);
            int w = Math.max(16, Math.round(widthDp * density));
            int h = Math.max(16, Math.round(heightDp * density));
            long wallpaperId = -1L;
            try {
                wallpaperId = WallpaperManager.getInstance(context)
                        .getWallpaperId(WallpaperManager.FLAG_SYSTEM);
            } catch (Throwable ignored) {}
            String key = w + "x" + h + "|" + wallpaperId;
            Bitmap source;
            synchronized (DesktopClockWidgetProvider.class) {
                source = key.equals(sGlassKey) ? sGlassBitmap : null;
            }
            if (source == null) {
                source = buildGlassBitmap(context, w, h, density);
                synchronized (DesktopClockWidgetProvider.class) {
                    sGlassKey = key;
                    sGlassBitmap = source;
                }
            }
            // 不把缓存实例直接交给 RemoteViews：launcher 异步 inflation 可能改写它。
            views.setImageViewBitmap(R.id.widget_glass_bg, Bitmap.createBitmap(source));
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putString("glass_error", "").apply();
        } catch (Throwable t) {
            try {
                views.setViewVisibility(R.id.widget_glass_bg, View.GONE);
            } catch (Throwable ignored) {}
            try {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit().putString("glass_error", String.valueOf(t)).apply();
            } catch (Throwable ignored) {}
        }
    }

    private static Bitmap buildGlassBitmap(Context context, int w, int h, float density) {
        Bitmap wall = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        boolean hasWallpaper = false;
        try {
            WallpaperManager wm = WallpaperManager.getInstance(context);
            Drawable d = wm == null ? null : wm.getDrawable();
            if (d == null && wm != null) d = wm.peekDrawable();
            if (d != null) {
                int iw = Math.max(1, d.getIntrinsicWidth());
                int ih = Math.max(1, d.getIntrinsicHeight());
                float scale = Math.max((float) w / iw, (float) h / ih);
                int dw = Math.max(1, Math.round(iw * scale));
                int dh = Math.max(1, Math.round(ih * scale));
                int left = (w - dw) / 2, top = (h - dh) / 2;
                d.setBounds(left, top, left + dw, top + dh);
                d.draw(new Canvas(wall));
                hasWallpaper = true;
            }
        } catch (Throwable ignored) {}

        int[] px = new int[w * h];
        if (hasWallpaper) {
            int sw = Math.max(2, w / 10), sh = Math.max(2, h / 10);
            Bitmap small = Bitmap.createScaledBitmap(wall, sw, sh, true);
            Bitmap blurred = Bitmap.createScaledBitmap(small, w, h, true);
            blurred.getPixels(px, 0, w, 0, 0, w, h);
            small.recycle();
            blurred.recycle();
        } else {
            java.util.Arrays.fill(px, 0xFFB8C8D0);
        }
        wall.recycle();

        int[] out = new int[w * h];
        float radius = 24f * density;
        float cx = (w - 1) / 2f, cy = (h - 1) / 2f;
        float rx = w / 2f - radius, ry = h / 2f - radius;
        float edgeBand = Math.max(8f, 22f * density);
        float shiftMax = 9f * density;
        for (int y = 0; y < h; y++) {
            float ay = Math.abs(y - cy);
            float qy = Math.max(0f, ay - ry);
            for (int x = 0; x < w; x++) {
                float ax = Math.abs(x - cx);
                float qx = Math.max(0f, ax - rx);
                float outside = (float) Math.sqrt(qx * qx + qy * qy);
                float inside = Math.min(Math.max(ax - rx, ay - ry), 0f);
                float sdf = outside + inside - radius;
                if (sdf > 0.8f) { out[y * w + x] = 0; continue; }

                float nx = 0f, ny = 0f;
                if (qx > 0f || qy > 0f) {
                    float len = Math.max(0.001f, outside);
                    nx = (x < cx ? -1f : 1f) * qx / len;
                    ny = (y < cy ? -1f : 1f) * qy / len;
                } else if (ax - rx > ay - ry) {
                    nx = x < cx ? -1f : 1f;
                } else {
                    ny = y < cy ? -1f : 1f;
                }
                float depth = Math.max(0f, -sdf);
                float band = (float) Math.exp(-depth / edgeBand);
                float shift = shiftMax * band;
                int sx = Math.max(0, Math.min(w - 1, Math.round(x + nx * shift)));
                int sy = Math.max(0, Math.min(h - 1, Math.round(y + ny * shift)));
                int c = px[sy * w + sx];
                float mix = 0.06f + 0.20f * band;
                int r = (int) Math.min(255, Color.red(c) * (1f - mix) + 255f * mix);
                int g = (int) Math.min(255, Color.green(c) * (1f - mix) + 255f * mix);
                int b = (int) Math.min(255, Color.blue(c) * (1f - mix) + 255f * mix);
                float alpha = 10f + 185f * band;
                if (sdf > -0.8f) alpha = Math.min(alpha, 255f * (0.8f - sdf) / 1.6f);
                out[y * w + x] = Color.argb(Math.max(0, Math.min(255, (int) alpha)), r, g, b);
            }
        }

        Bitmap result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        result.setPixels(out, 0, w, 0, 0, w, h);
        Canvas c = new Canvas(result);
        Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(Math.max(1f, 1.1f * density));
        border.setColor(0xCCFFFFFF);
        RectF rect = new RectF(1f, 1f, w - 1f, h - 1f);
        c.drawRoundRect(rect, radius, radius, border);
        Paint inner = new Paint(Paint.ANTI_ALIAS_FLAG);
        inner.setStyle(Paint.Style.STROKE);
        inner.setStrokeWidth(Math.max(1f, 0.6f * density));
        inner.setColor(0x44FFFFFF);
        RectF innerRect = new RectF(3f, 3f, w - 3f, h - 3f);
        c.drawRoundRect(innerRect, Math.max(1f, radius - 2f), Math.max(1f, radius - 2f), inner);
        return result;
    }

    /** vc437: 预览与实际组件共用同一套 RemoteViews 与点击意图。 */
    private static RemoteViews buildBaseViews(Context context) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_desktop_clock);
        Intent open = new Intent(context, WeatherWidgetActivity.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 0, open, flags));
        return views;
    }

    /** vc559: one uniform factor; root padding centers the 250x90 design canvas (API16+). */
    private static float applyCanvas(Context context, RemoteViews views,
                                     int widthDp, int heightDp) {
        float density = context.getResources().getDisplayMetrics().density;
        float scale = WidgetScaling.uniform(widthDp, heightDp, DESIGN_W, DESIGN_H);
        int padX = WidgetScaling.centerOffsetPx(widthDp, DESIGN_W, scale, density);
        int padY = WidgetScaling.centerOffsetPx(heightDp, DESIGN_H, scale, density);
        views.setViewPadding(R.id.widget_root, padX, padY, padX, padY);
        int pL = WidgetScaling.px(6f * scale, density);
        int pT = WidgetScaling.px(4f * scale, density);
        views.setViewPadding(R.id.widget_content, pL, pT, pL, pT);
        return scale;
    }

    /** vc437: 渲染与真实组件同源的静态预览，供设置页与桌面点击入口复用。 */
    public static RemoteViews buildPreviewViews(Context context, int widthDp, int heightDp) {
        RemoteViews views = buildBaseViews(context);
        float scale = applyCanvas(context, views, widthDp, heightDp);
        applyGlassBackground(context, views,
                Math.round(DESIGN_W * scale), Math.round(DESIGN_H * scale));
        views.setViewVisibility(R.id.widget_time_row, View.VISIBLE);
        views.setViewVisibility(R.id.widget_date, View.VISIBLE);
        views.setViewVisibility(R.id.widget_off_hint, View.GONE);
        context.getSharedPreferences("clock_seconds_widget_" + PREVIEW_WIDGET_ID, Context.MODE_PRIVATE)
                .edit().clear().apply();
        applyTime(context, views, PREVIEW_WIDGET_ID, scale,
                WidgetScaling.verticalBoost(widthDp, heightDp, DESIGN_W, DESIGN_H));
        return views;
    }

    /**
     * vc394：逐位翻滚 + 渐变形式跟随状态栏。
     * 老实现六个数字共用一个 flip index，任何一位变化都会把其余五位也 setDisplayedChild，
     * 于是每整秒「整块跳一下」。现在每位独立记住自己的 displayed child，只有值真的变的位才翻。
     * 渐变同理：状态栏用 GradientTextSpan（含 10..25 特效方向）画整串时间，RemoteViews
     * 不能挂自定义 shader，所以这里用同一套 GradientTextSpan 把整串渲染到位图，再按字符裁开，
     * 每颗数字 ImageView 拿自己的那一小块——方向 / 波浪切割 / 低多边形等特效与状态栏一致。
     */
    private static String applyTime(Context context, RemoteViews views, int id, float scale, float boost) {
        // vc396: 与状态栏时钟严格同秒——状态栏用系统时间，网络时间偏移只作用于浮窗预览；
        // 组件若再叠加偏移会出现「组件慢一秒」（本机实测 net_offset=-691ms）。
        long now = System.currentTimeMillis();
        String hms = new SimpleDateFormat("HHmmss", Locale.US).format(new Date(now));
        if (hms.length() < 6) hms = "000000";
        float digitSp = digitTextSize(scale) * boost;
        Look look = buildLook(context);
        WidgetBox box = widgetBox(scale);
        Glyphs glyphs = getGlyphs(context, hms, digitSp, look, box);

        SharedPreferences state = context.getSharedPreferences("clock_seconds_widget_" + id, Context.MODE_PRIVATE);
        String last = state.getString(KEY_LAST_HMS, null);
        String idxs = state.getString(KEY_FLIP_IDXS, "000000");
        if (idxs == null || idxs.length() != DIGIT_FLIPS.length) idxs = "000000";
        StringBuilder nextIdxs = new StringBuilder(idxs);
        if (last == null || last.length() != 6) {
            for (int i = 0; i < DIGIT_FLIPS.length; i++) {
                views.setImageViewBitmap(DIGIT_CHILDREN[i][0], glyphs.digits[i]);
                views.setImageViewBitmap(DIGIT_CHILDREN[i][1], glyphs.digits[i]);
                views.setDisplayedChild(DIGIT_FLIPS[i], 0);
                nextIdxs.setCharAt(i, '0');
            }
        } else {
            for (int i = 0; i < DIGIT_FLIPS.length; i++) {
                int own = idxs.charAt(i) == '1' ? 1 : 0;
                boolean changed = hms.charAt(i) != last.charAt(i);
                if (changed) {
                    int next = 1 - own;
                    // 当前显示的子 View 保留上一帧的旧字形，翻转动画自然从旧数字滚到新数字；
                    // 只给隐藏的子 View 装新字形，其余位完全不碰 setDisplayedChild。
                    views.setImageViewBitmap(DIGIT_CHILDREN[i][next], glyphs.digits[i]);
                    views.setDisplayedChild(DIGIT_FLIPS[i], next);
                    own = next;
                } else {
                    // 未变化的位：两个子 View 都刷新为当前字形（配置改色时立即生效），但不翻页。
                    views.setImageViewBitmap(DIGIT_CHILDREN[i][0], glyphs.digits[i]);
                    views.setImageViewBitmap(DIGIT_CHILDREN[i][1], glyphs.digits[i]);
                }
                nextIdxs.setCharAt(i, (char) ('0' + own));
            }
        }
        for (int c = 0; c < 2; c++) {
            views.setImageViewBitmap(c == 0 ? R.id.widget_colon1 : R.id.widget_colon2, glyphs.colons[c]);
        }
        state.edit().putString(KEY_LAST_HMS, hms).putString(KEY_FLIP_IDXS, nextIdxs.toString()).apply();
        String dateText = new SimpleDateFormat("M月d日 EEEE", Locale.getDefault()).format(new Date(now));
        views.setImageViewBitmap(R.id.widget_date,
                getDateBitmap(context, dateText, look, box.availablePx, scale));
        return hms;
    }

    /** 渲染参数：渐变端点与方向严格照模块侧解析，避免组件与状态栏各算一套。 */
    static final class Look {
        boolean gradient;
        int[] stops;
        int dir;
        int[] mono;
    }

    static Look buildLook(Context context) {
        Look look = new Look();
        android.content.ContentResolver cr = context.getContentResolver();
        int sysText = ClockSecondsConfig.getSystemTextColor(cr, DEFAULT_TEXT);
        boolean light = ClockSecondsConfig.isSystemLightMode(cr, false)
                && ClockSecondsConfig.isAdaptiveColorEnabled(cr)
                && ClockSecondsConfig.isLightPaletteUsed(cr);
        int[] normal = ClockSecondsConfig.getDigitColors(cr);
        int[] effective = normal.clone();
        if (light) {
            for (int i = 0; i < effective.length; i++) {
                Integer v = ClockSecondsConfig.getDigitLightColor(cr, i);
                if (v != null) effective[i] = v;
            }
        }
        boolean hourOn = ClockSecondsConfig.isHourColorEnabled(cr);
        boolean gradient = hourOn && ClockSecondsConfig.isGradientEnabled(cr);
        if (gradient) {
            int start = ClockSecondsConfig.getGradientStartColor(cr);
            int end = ClockSecondsConfig.getGradientEndColor(cr);
            if (light) {
                Integer ls = ClockSecondsConfig.getGradientLightColor(cr, true);
                Integer le = ClockSecondsConfig.getGradientLightColor(cr, false);
                if (ls != null) start = ls;
                if (le != null) end = le;
            }
            if (start == ClockSecondsConfig.GRADIENT_COLOR_AUTO) start = effective[0];
            if (end == ClockSecondsConfig.GRADIENT_COLOR_AUTO) end = effective[effective.length - 1];
            look.gradient = true;
            look.stops = new int[]{edge(start, sysText), edge(end, sysText)};
            look.dir = ClockSecondsConfig.getGradientDirection(cr);
        }
        look.mono = new int[6];
        for (int i = 0; i < 6; i++) {
            int c = effective[Math.min(i, effective.length - 1)];
            if (c == ClockSecondsConfig.DIGIT_COLOR_FOLLOW || !hourOn) c = sysText;
            look.mono[i] = c;
        }
        return look;
    }

    /** 与模块 gradientEdgeColor 一致：FOLLOW 取系统文字色，再按背景明暗压暗。 */
    private static int edge(int color, int sysText) {
        int base = color == ClockSecondsConfig.DIGIT_COLOR_FOLLOW ? sysText : color;
        return ClockSecondsConfig.adaptColorForBackground(base, sysText);
    }

    /** vc399: 组件当前可用像素宽，以及按这个宽反算出的数字/冒号格子宽。 */
    private static final class WidgetBox {
        float availablePx;
        int digitW;
        int colonW;
    }

    /** 整串渐变位图按字符裁片：6 颗数字 + 2 个冒号。 */
    private static final class Glyphs {
        Bitmap[] digits = new Bitmap[6];
        Bitmap[] colons = new Bitmap[2];
    }

    /** vc444: 同一套颜色/尺寸下，位置×字符的字形是固定的，预渲染一次后整秒只做查表。 */
    private static final class GlyphTable {
        String sig;
        Bitmap[][] digits = new Bitmap[10][6];
        Bitmap[] colons = new Bitmap[2];
    }
    private static final java.util.LinkedHashMap<String, GlyphTable> sGlyphCache =
            new java.util.LinkedHashMap<String, GlyphTable>(8, 0.75f, true) {
                @Override protected boolean removeEldestEntry(
                        java.util.Map.Entry<String, GlyphTable> eldest) { return size() > 4; }
            };
    private static String sDateSig = null;
    private static String sDateText = null;
    private static Bitmap sDateBitmap = null;
    private static String sGlassKey = null;
    private static Bitmap sGlassBitmap = null;

    private static String lookSig(float digitSp, Look look, WidgetBox box, float density) {
        StringBuilder b = new StringBuilder();
        b.append(look.gradient ? "g" : "m").append('|').append(digitSp).append('|')
                .append('|').append(WidgetTextFit.fontSignature())
                .append(box.digitW).append('|').append(box.colonW).append('|').append(density);
        if (look.gradient) b.append('|').append(look.dir).append('|')
                .append(java.util.Arrays.toString(look.stops));
        else b.append('|').append(java.util.Arrays.toString(look.mono));
        return b.toString();
    }

    private static Glyphs getGlyphs(Context context, String hms, float digitSp,
                                    Look look, WidgetBox box) {
        float density = context.getResources().getDisplayMetrics().density;
        String sig = lookSig(digitSp, look, box, density);
        GlyphTable table = sGlyphCache.get(sig);
        if (table == null) {
            table = buildGlyphTable(context, digitSp, look, box, density, sig);
            sGlyphCache.put(sig, table);
        }
        if (table != null) {
            Glyphs out = new Glyphs();
            for (int i = 0; i < 6; i++) {
                int d = hms.charAt(i) - '0';
                out.digits[i] = (d >= 0 && d < 10 && table.digits[d][i] != null)
                        ? table.digits[d][i] : solid(DEFAULT_TEXT, hms.charAt(i), 0f, 60, new Paint(Paint.ANTI_ALIAS_FLAG), box.digitW);
            }
            out.colons[0] = table.colons[0];
            out.colons[1] = table.colons[1];
            if (out.colons[0] != null && out.colons[1] != null) return out;
        }
        return renderGlyphs(context, hms, digitSp, look, box.digitW, box.colonW);
    }

    /** 渐变：用一份 shader 渲染 10 张 “dd:dd:dd”，按位置裁出 10×6 字形；单色：直接 solid。 */
    private static GlyphTable buildGlyphTable(Context context, float digitSp, Look look,
                                              WidgetBox box, float density, String sig) {
        GlyphTable t = new GlyphTable();
        t.sig = sig;
        try {
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            paint.setTextSize(Math.max(10f, digitSp * density));
            paint.setTextAlign(Paint.Align.LEFT);
            float natural = 0f;
            for (char d : "0123456789".toCharArray()) natural = Math.max(natural, paint.measureText(String.valueOf(d)));
            float scaleX = natural > 0f ? box.digitW * 0.90f / natural : 1f;
            paint.setTextScaleX(Math.max(1f, Math.min(1.9f, scaleX)));
            FontMetrics fm = paint.getFontMetrics();
            float baseline = -fm.ascent;
            int h = (int) Math.ceil(fm.descent - fm.ascent) + 6;
            int[] digitIdx = {0, 1, 3, 4, 6, 7};
            if (look.gradient) {
                TextView dummy = new TextView(context);
                TextPaint tp = new TextPaint(paint);
                new GradientTextSpan(dummy, "00:00:00", look.stops, 0f, look.dir).updateDrawState(tp);
                Shader shader = tp.getShader();
                if (shader == null) return null;
                paint.setShader(shader);
                for (int d = 0; d < 10; d++) {
                    String text = "" + d + d + ":" + d + d + ":" + d + d;
                    int w = (int) Math.ceil(paint.measureText(text)) + 8;
                    Bitmap full = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    Canvas cv = new Canvas(full);
                    cv.drawText(text, 4f, baseline + 3f, paint);
                    float[] widths = new float[text.length()];
                    for (int i = 0; i < text.length(); i++) widths[i] = paint.measureText(text, i, i + 1);
                    for (int i = 0; i < 6; i++)
                        t.digits[d][i] = fitWidth(crop(full, widths, digitIdx[i]), box.digitW, h);
                    if (d == 0) {
                        t.colons[0] = fitWidth(crop(full, widths, 2), box.colonW, h);
                        t.colons[1] = fitWidth(crop(full, widths, 5), box.colonW, h);
                    }
                }
            } else {
                for (int d = 0; d < 10; d++) {
                    char ch = (char) ('0' + d);
                    for (int i = 0; i < 6; i++)
                        t.digits[d][i] = solid(look.mono[i], ch, baseline, h, paint, box.digitW);
                }
                t.colons[0] = solid(COLON_TEXT, ':', baseline, h, paint, box.colonW);
                t.colons[1] = t.colons[0];
            }
            return t;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Bitmap getDateBitmap(Context context, String date, Look look,
                                        float maxWidthPx, float scale) {
        String sig = "v560|" + lookSig(0f, look, new WidgetBox(), 0f)
                + "|" + date + "|" + maxWidthPx + "|" + scale;
        if (sig.equals(sDateSig) && date.equals(sDateText) && sDateBitmap != null) return sDateBitmap;
        Bitmap b = renderDateBitmap(context, date, look, maxWidthPx, scale);
        sDateSig = sig; sDateText = date; sDateBitmap = b;
        return b;
    }

    private static Glyphs renderGlyphs(Context context, String hms, float digitSp, Look look,
                                       int digitW, int colonW) {
        Glyphs out = new Glyphs();
        try {
            float density = context.getResources().getDisplayMetrics().density;
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            paint.setTextSize(Math.max(10f, digitSp * density));
            paint.setTextAlign(Paint.Align.LEFT);
            // vc399: digitW/colonW 由外层按组件「当前实际宽」反算并保证总和<=可用宽，
            // 这里只负责把字形横向撑进已经算好的格子。
            float natural = 0f;
            for (char d : "0123456789".toCharArray()) natural = Math.max(natural, paint.measureText(String.valueOf(d)));
            float scaleX = natural > 0f ? digitW * 0.90f / natural : 1f;
            scaleX = Math.max(1f, Math.min(1.9f, scaleX));
            paint.setTextScaleX(scaleX);
            FontMetrics fm = paint.getFontMetrics();
            float baseline = -fm.ascent;
            int h = (int) Math.ceil(fm.descent - fm.ascent) + 6;
            String text = hms.substring(0, 2) + ":" + hms.substring(2, 4) + ":" + hms.substring(4, 6);
            if (look.gradient) {
                TextView dummy = new TextView(context);
                TextPaint tp = new TextPaint(paint);
                new GradientTextSpan(dummy, text, look.stops, 0f, look.dir).updateDrawState(tp);
                Shader shader = tp.getShader();
                if (shader != null) paint.setShader(shader);
                int w = (int) Math.ceil(paint.measureText(text)) + 8;
                Bitmap full = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                Canvas cv = new Canvas(full);
                cv.drawText(text, 4f, baseline + 3f, paint);
                float[] widths = new float[text.length()];
                for (int i = 0; i < text.length(); i++) widths[i] = paint.measureText(text, i, i + 1);
                int[] digitIdx = {0, 1, 3, 4, 6, 7};
                for (int i = 0; i < 6; i++) out.digits[i] = fitWidth(crop(full, widths, digitIdx[i]), digitW, h);
                out.colons[0] = fitWidth(crop(full, widths, 2), colonW, h);
                out.colons[1] = fitWidth(crop(full, widths, 5), colonW, h);
            } else {
                for (int i = 0; i < 6; i++) out.digits[i] = solid(look.mono[i], hms.charAt(i), baseline, h, paint, digitW);
                out.colons[0] = solid(COLON_TEXT, ':', baseline, h, paint, colonW);
                out.colons[1] = out.colons[0];
            }
        } catch (Throwable t) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            p.setTextSize(40f * context.getResources().getDisplayMetrics().density);
            int dw = (int) Math.ceil(p.measureText("0")) + 6;
            for (int i = 0; i < 6; i++) out.digits[i] = solid(DEFAULT_TEXT, hms.charAt(i), 40f, 60, p, dw);
            out.colons[0] = solid(COLON_TEXT, ':', 40f, 60, p, (int) Math.ceil(p.measureText(":")) + 6);
            out.colons[1] = out.colons[0];
        }
        return out;
    }

    /** vc395: 日期与时间用同一套色带和方向，字号从 14sp 提到 20sp 并加粗。 */
    private static Bitmap renderDateBitmap(Context context, String date, Look look,
                                           float maxWidthPx, float scale) {
        float density = context.getResources().getDisplayMetrics().density;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        p.setTextAlign(Paint.Align.LEFT);
        // vc399: 日期 20sp 起，测完按组件可用宽自动降到最低 14sp，长日期不再撑出组件。
        float sp = 20f * scale;
        p.setTextSize(sp * density);
        int w = (int) Math.ceil(p.measureText(date)) + 8;
        if (maxWidthPx > 0f && w > maxWidthPx) {
            sp = Math.max(14f * scale, sp * maxWidthPx / w);
            p.setTextSize(sp * density);
            w = (int) Math.ceil(p.measureText(date)) + 8;
        }
        FontMetrics fm = p.getFontMetrics();
        float baseline = -fm.ascent;
        int h = (int) Math.ceil(fm.descent - fm.ascent) + 6;
        if (look.gradient) {
            TextView dummy = new TextView(context);
            TextPaint tp = new TextPaint(p);
            new GradientTextSpan(dummy, date, look.stops, 0f, look.dir).updateDrawState(tp);
            Shader shader = tp.getShader();
            if (shader != null) p.setShader(shader);
        } else {
            p.setColor(look.mono[0]);
        }
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        new Canvas(b).drawText(date, 4f, baseline + 3f, p);
        return b;
    }

    private static Bitmap fitWidth(Bitmap src, int targetW, int h) {
        int tw = Math.max(1, targetW), th = Math.max(1, h);
        if (src == null) return Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888);
        if (src.getWidth() > tw) {
            // vc399: 实测字形宽大于格子时压回格子，绝不把右侧秒数顶出组件。
            return Bitmap.createScaledBitmap(src, tw, th, true);
        }
        if (src.getWidth() == tw) return src;
        Bitmap out = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888);
        new Canvas(out).drawBitmap(src, (tw - src.getWidth()) / 2f, 0f, null);
        return out;
    }

    private static Bitmap crop(Bitmap full, float[] widths, int charIdx) {
        float start = 0f;
        for (int i = 0; i < charIdx; i++) start += widths[i];
        int x = Math.max(0, (int) Math.floor(start));
        int w = Math.min(full.getWidth() - x, (int) Math.ceil(widths[charIdx]) + 4);
        if (w < 1) w = 1;
        return Bitmap.createBitmap(full, x, 0, w, full.getHeight());
    }

    private static Bitmap solid(int color, char ch, float baseline, int h, Paint proto, int fixedW) {
        Paint p = new Paint(proto);
        p.setShader(null);
        p.setColor(color);
        String s = String.valueOf(ch);
        int w = fixedW > 0 ? fixedW : (int) Math.ceil(p.measureText(s)) + 6;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        new Canvas(b).drawText(s, (w - p.measureText(s)) / 2f, baseline + 3f, p);
        return b;
    }

    /** vc399: 实际布局以 minW/minH 为准，max 只做上限；不再用 maxW 高估宽度裁掉秒数。 */
    private static Bundle widgetOptions(AppWidgetManager manager, int id, Bundle provided) {
        if (provided != null) return provided;
        return manager == null ? null : manager.getAppWidgetOptions(id);
    }

    private static int[] widgetSizeDp(AppWidgetManager manager, int id, Bundle provided) {
        int minW = 250, minH = 90, maxW = 0, maxH = 0;
        Bundle options = widgetOptions(manager, id, provided);
        if (options != null) {
            minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, minW);
            minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, minH);
            maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0);
            maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
        }
        int w = minW > 0 ? minW : (maxW > 0 ? maxW : 250);
        int h = minH > 0 ? minH : (maxH > 0 ? maxH : 90);
        if (maxW > 0) w = Math.min(w, maxW);
        if (maxH > 0) h = Math.min(h, maxH);
        return new int[]{w, h};
    }

    private static float digitTextSize(float scale) {
        return DESIGN_DIGIT_SP * scale;
    }

    /** vc559: 6 digits + 2 colons share one grid driven by the same factor. */
    private static WidgetBox widgetBox(float scale) {
        float density = android.util.TypedValue.applyDimension(
                android.util.TypedValue.COMPLEX_UNIT_DIP, 1f,
                android.content.res.Resources.getSystem().getDisplayMetrics());
        WidgetBox box = new WidgetBox();
        box.availablePx = Math.max(120f, (DESIGN_W - 12f) * scale) * density;
        float slot = box.availablePx / (6f + 2f * 0.42f);
        float digitW = Math.max(18f * density * scale, slot * 0.96f);
        float colonW = Math.max(9f * density * scale, slot * 0.42f);
        float total = 6f * digitW + 2f * colonW;
        if (total > box.availablePx) {
            float k = box.availablePx / total;
            digitW *= k;
            colonW *= k;
        }
        box.digitW = Math.max(1, Math.round(digitW));
        box.colonW = Math.max(1, Math.round(colonW));
        return box;
    }

    private static int hmsSeconds(String s) {
        try {
            if (s == null || s.length() != 6) return -1;
            int d = Integer.parseInt(s);
            return (d / 10000) * 3600 + ((d / 100) % 100) * 60 + (d % 100);
        } catch (Throwable ignored) {
            return -1;
        }
    }

    /** vc423: 桌面组件自检——给设置页诊断用。 */
    public static org.json.JSONObject healthJson(Context context) {
        org.json.JSONObject o = new org.json.JSONObject();
        try {
            SharedPreferences sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            boolean enabled = isEnabled(context);
            int widgets = countWidgets(context);
            long now = System.currentTimeMillis();
            long lastTick = sp.getLong(KEY_LAST_TICK_AT, 0);
            long aliveAt = sp.getLong(KEY_SERVICE_ALIVE_AT, 0);
            long startedAt = sp.getLong(KEY_SERVICE_STARTED_AT, 0);
            long restarts = sp.getLong(KEY_SERVICE_RESTARTS, 0);
            // vc427: 累计计数不随服务重启清零；旧键只作首次升级后的起点。
            long tickTotal = sp.getLong(KEY_TICK_COUNT_TOTAL, sp.getLong(KEY_TICK_COUNT, 0));
            long tickSession = sp.getLong(KEY_TICK_COUNT_SESSION, 0);
            long displayAt = sp.getLong(KEY_DISPLAY_AT, 0);
            String displayHms = sp.getString(KEY_DISPLAY_HMS, "");
            long lastTickAgo = lastTick > 0 ? (now - lastTick) / 1000 : -1;
            long aliveAgo = aliveAt > 0 ? (now - aliveAt) / 1000 : -1;
            long startedAgo = startedAt > 0 ? (now - startedAt) / 1000 : -1;
            long serviceUptimeSec = startedAt > 0 ? (now - startedAt) / 1000 : -1;
            long displayAgo = displayAt > 0 ? (now - displayAt) / 1000 : -1;
            // 两次诊断之间累计 tick 是否还在增长：这是“服务是否真的停了”的直接证据。
            long prevAt = sp.getLong(KEY_DIAG_PREV_AT, 0);
            long prevTotal = sp.getLong(KEY_DIAG_PREV_TOTAL, -1);
            long diagPrevAgo = prevAt > 0 ? (now - prevAt) / 1000 : -1;
            long tickDelta = -1;
            if (prevAt > 0 && prevTotal >= 0) tickDelta = tickTotal - prevTotal;
            int nowSec = hmsSeconds(new SimpleDateFormat("HHmmss", Locale.US).format(new Date(now)));
            int dispSec = hmsSeconds(displayHms);
            int displayLagSec = -1;
            if (nowSec >= 0 && dispSec >= 0) {
                displayLagSec = nowSec - dispSec;
                if (displayLagSec < 0) displayLagSec += 86400;
            }
            boolean exact = true;
            try {
                AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && am != null) exact = am.canScheduleExactAlarms();
            } catch (Throwable ignored) {}
            boolean ignoring = false, screenOn = true;
            try {
                android.os.PowerManager pm = (android.os.PowerManager) context.getSystemService(Context.POWER_SERVICE);
                if (pm != null) screenOn = pm.isInteractive();
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && pm != null) {
                    ignoring = pm.isIgnoringBatteryOptimizations(context.getPackageName());
                }
            } catch (Throwable ignored) {}
            String verdict, hint;
            if (!enabled) { verdict = "disabled"; hint = "组件开关未打开"; }
            else if (widgets == 0) { verdict = "no-widget"; hint = "开关已开，但桌面还没有添加组件"; }
            else if (!screenOn) { verdict = "screen-off"; hint = "屏幕熄灭时不刷新属正常省电行为"; }
            else if (lastTickAgo < 0) { verdict = "no-tick"; hint = "还没有收到刷新 tick：点一次「运行诊断」后等 5 秒，再点一次看累计 tick 是否增长"; }
            else if (lastTickAgo > 10) { verdict = "frozen"; hint = "刷新服务已 " + lastTickAgo + " 秒没有 tick：后台可能被系统冻结/杀掉；请把本应用加入电池白名单/允许后台活动，再重启一次组件开关"; }
            else if (aliveAgo > 10) { verdict = "service-stale"; hint = "服务心跳已 " + aliveAgo + " 秒没更新：刷新线程可能卡住，请重启组件开关"; }
            else if (diagPrevAgo >= 15 && tickDelta == 0) { verdict = "tick-not-growing"; hint = "两次诊断之间累计 tick 没有增长：服务显示“活着”但实际已停止刷新；请回传这份诊断"; }
            else if (serviceUptimeSec >= 0 && serviceUptimeSec < 20 && restarts > 1) { verdict = "just-restarted"; hint = "刷新服务最近刚重启（累计重启 " + restarts + " 次）：后台可能反复被系统回收，请允许后台活动"; }
            else if (!exact) { verdict = "no-exact-alarm"; hint = "未授予精确闹钟权限，秒刷新会被系统延迟；请在系统设置里允许本应用「闹钟和提醒」"; }
            else { verdict = "ok"; hint = "刷新正常：累计 tick 在增长，最后一次 tick 在 10 秒内"; }
            o.put("enabled", enabled);
            o.put("widgets", widgets);
            o.put("lastTickAgo", lastTickAgo);
            o.put("lastTickHms", sp.getString(KEY_LAST_TICK_HMS, ""));
            o.put("startedAgo", startedAgo);
            o.put("serviceUptimeSec", serviceUptimeSec);
            o.put("serviceRestarts", restarts);
            o.put("tickSession", tickSession);
            o.put("tickTotal", tickTotal);
            o.put("diagPrevAgo", diagPrevAgo);
            o.put("tickDelta", tickDelta);
            o.put("tickGrew", tickDelta > 0);
            o.put("displayAgo", displayAgo);
            o.put("displayHms", displayHms);
            o.put("displayLagSec", displayLagSec);
            o.put("aliveAgo", aliveAgo);
            o.put("exactAlarm", exact);
            o.put("ignoreBattery", ignoring);
            o.put("screenOn", screenOn);
            o.put("verdict", verdict);
            o.put("hint", hint);
            o.put("displayNote", "displayHms/displayLagSec 只代表模块最后一次提交给 AppWidgetManager 的时间，不代表 Launcher 实际显示；桌面时间不动请截屏对照");
            // 保存本次采样，供下一次诊断对比 tick 是否继续增长。
            sp.edit().putLong(KEY_DIAG_PREV_AT, now)
                    .putLong(KEY_DIAG_PREV_TOTAL, tickTotal).apply();
        } catch (Throwable t) {
            try { o.put("error", String.valueOf(t)); } catch (Throwable ignored) {}
        }
        return o;
    }

    private static int countWidgets(Context context) {
        AppWidgetManager m = AppWidgetManager.getInstance(context);
        if (m == null) return 0;
        return m.getAppWidgetIds(new ComponentName(context, DesktopClockWidgetProvider.class)).length;
    }

}