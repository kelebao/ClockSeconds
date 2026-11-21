package io.github.kelebao.colorosclockseconds.widget;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;
import android.text.format.DateFormat;
import android.view.View;
import android.widget.RemoteViews;

import io.github.kelebao.colorosclockseconds.ClockSecondsConfig;
import io.github.kelebao.colorosclockseconds.R;
import io.github.kelebao.colorosclockseconds.settings.ModuleSettingsActivity;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 桌面时钟小组件：默认关闭；开启后由 {@link DesktopClockWidgetService} 每秒刷新逐位颜色。 */
public class DesktopClockWidgetProvider extends AppWidgetProvider {
    public static final String PREFS_NAME = "clock_seconds_settings";
    public static final String PREF_ENABLED = "desktop_widget_enabled";

    private static final int[] DIGIT_VIEWS = {
            R.id.widget_h0, R.id.widget_h1, R.id.widget_m0,
            R.id.widget_m1, R.id.widget_s0, R.id.widget_s1
    };
    private static final int DEFAULT_TEXT = 0xFFFFFFFF;
    private static final int COLON_TEXT = 0xB3FFFFFF;
    private static final String ACTION_PINNED = "io.github.kelebao.colorosclockseconds.widget.WIDGET_PINNED";
    private static final String ACTION_TICK = "io.github.kelebao.colorosclockseconds.widget.TICK";
    private static final int ALARM_REQUEST_CODE = 1002;

    public static boolean isEnabled(Context context) {
        if (context == null) return false;
        SharedPreferences sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return sp.getBoolean(PREF_ENABLED, false);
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
        if (isEnabled(context)) {
            if (ids.length > 0) scheduleTick(context);
            startRefresh(context);
        } else {
            cancelTick(context);
            context.stopService(new Intent(context, DesktopClockWidgetService.class));
        }
    }

    /** 从 Activity 前台启动秒刷新服务；无组件时也保持，添加组件后即可立即走动。 */
    public static void startRefresh(Context context) {
        if (context == null || !isEnabled(context)) return;
        Intent service = new Intent(context, DesktopClockWidgetService.class);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(service);
            else context.startService(service);
        } catch (RuntimeException ignored) {
            // 部分 ROM 拒绝前台服务时仍由精确闹钟兜底刷新。
        }
    }

    /** 用 AlarmManager 直接唤醒本接收器刷新组件，避免后台启动前台服务被 ROM 限制。 */
    private static void scheduleTick(Context context) {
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
        } else if (ACTION_TICK.equals(action)) {
            if (isEnabled(context) && hasWidgets(context)) {
                refreshTime(context);
                scheduleTick(context);
            } else {
                cancelTick(context);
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
        cancelTick(context);
        super.onDisabled(context);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        for (int id : appWidgetIds) updateOne(context, manager, id);
        sync(context);
    }

    /** 由秒刷新服务调用，只更新时间和日期，不重复触发服务调度。 */
    static void refreshTime(Context context) {
        if (!isEnabled(context)) return;
        ComponentName cn = new ComponentName(context, DesktopClockWidgetProvider.class);
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        if (manager == null) return;
        for (int id : manager.getAppWidgetIds(cn)) updateOne(context, manager, id);
    }

    private static void updateOne(Context context, AppWidgetManager manager, int id) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_desktop_clock);
        Intent open = new Intent(context, ModuleSettingsActivity.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 0, open, flags));

        boolean enabled = isEnabled(context);
        views.setViewVisibility(R.id.widget_time_row, enabled ? View.VISIBLE : View.GONE);
        views.setViewVisibility(R.id.widget_date, enabled ? View.VISIBLE : View.GONE);
        views.setViewVisibility(R.id.widget_off_hint, enabled ? View.GONE : View.VISIBLE);
        if (!enabled) {
            views.setTextViewText(R.id.widget_off_hint,
                    context.getString(R.string.widget_off_hint));
            manager.updateAppWidget(id, views);
            return;
        }
        applyTime(context, views);
        manager.updateAppWidget(id, views);
    }

    private static void applyTime(Context context, RemoteViews views) {
        long now = System.currentTimeMillis() + ClockSecondsConfig.getNetOffset(context.getContentResolver());
        String hms = new SimpleDateFormat("HHmmss", Locale.US).format(new Date(now));
        if (hms.length() < 6) hms = "000000";
        int[] colors = widgetColors(context);
        for (int i = 0; i < DIGIT_VIEWS.length; i++) {
            views.setTextViewText(DIGIT_VIEWS[i], hms.substring(i, i + 1));
            views.setTextColor(DIGIT_VIEWS[i], colors[i]);
        }
        views.setTextViewText(R.id.widget_colon1, ":");
        views.setTextViewText(R.id.widget_colon2, ":");
        views.setTextColor(R.id.widget_colon1, COLON_TEXT);
        views.setTextColor(R.id.widget_colon2, COLON_TEXT);
        views.setTextViewText(R.id.widget_date,
                new SimpleDateFormat("M月d日 EEEE", Locale.getDefault()).format(new Date(now)));
    }

    private static int[] widgetColors(Context context) {
        android.content.ContentResolver cr = context.getContentResolver();
        int[] colors = ClockSecondsConfig.getDigitColors(cr);
        boolean systemLight = ClockSecondsConfig.isSystemLightMode(cr, false)
                && ClockSecondsConfig.isAdaptiveColorEnabled(cr)
                && ClockSecondsConfig.isLightPaletteUsed(cr);
        if (systemLight) {
            for (int i = 0; i < colors.length; i++) {
                Integer light = ClockSecondsConfig.getDigitLightColor(cr, i);
                if (light != null && light != ClockSecondsConfig.DIGIT_COLOR_FOLLOW) colors[i] = light;
            }
        }
        if (ClockSecondsConfig.isGradientEnabled(cr)) {
            int start = ClockSecondsConfig.getGradientStartColor(cr);
            int end = ClockSecondsConfig.getGradientEndColor(cr);
            if (start == ClockSecondsConfig.GRADIENT_COLOR_AUTO) start = colors[0];
            if (end == ClockSecondsConfig.GRADIENT_COLOR_AUTO) end = colors[5];
            if (systemLight) {
                Integer ls = ClockSecondsConfig.getGradientLightColor(cr, true);
                Integer le = ClockSecondsConfig.getGradientLightColor(cr, false);
                if (ls != null && ls != ClockSecondsConfig.GRADIENT_COLOR_AUTO) start = ls;
                if (le != null && le != ClockSecondsConfig.GRADIENT_COLOR_AUTO) end = le;
            }
            if (start == ClockSecondsConfig.DIGIT_COLOR_FOLLOW) start = DEFAULT_TEXT;
            if (end == ClockSecondsConfig.DIGIT_COLOR_FOLLOW) end = DEFAULT_TEXT;
            for (int i = 0; i < colors.length; i++) colors[i] = lerp(start, end, i / 5f);
        }
        if (!ClockSecondsConfig.isHourColorEnabled(cr)) {
            java.util.Arrays.fill(colors, DEFAULT_TEXT);
        }
        for (int i = 0; i < colors.length; i++) {
            if (colors[i] == ClockSecondsConfig.DIGIT_COLOR_FOLLOW) colors[i] = DEFAULT_TEXT;
        }
        return colors;
    }

    private static int lerp(int a, int b, float t) {
        return Color.argb(
                (int) (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * t),
                (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }
}
