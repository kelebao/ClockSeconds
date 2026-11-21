package io.github.kelebao.colorosclockseconds.widget;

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

    /** 开关变化或安装后调用：按当前启用态启动/停止秒刷新，并立即重绘所有已有组件。 */
    public static void sync(Context context) {
        if (context == null) return;
        ComponentName cn = new ComponentName(context, DesktopClockWidgetProvider.class);
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager == null ? new int[0] : manager.getAppWidgetIds(cn);
        if (ids.length == 0) {
            context.stopService(new Intent(context, DesktopClockWidgetService.class));
            return;
        }
        for (int id : ids) updateOne(context, manager, id);
        if (isEnabled(context)) {
            Intent service = new Intent(context, DesktopClockWidgetService.class);
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(service);
                } else {
                    context.startService(service);
                }
            } catch (RuntimeException ignored) {
                // 部分 ROM 限制后台启动；组件仍显示静态时间，用户可重新打开开关触发刷新。
            }
        } else {
            context.stopService(new Intent(context, DesktopClockWidgetService.class));
        }
    }

    @Override
    public void onEnabled(Context context) {
        super.onEnabled(context);
        sync(context);
    }

    @Override
    public void onDisabled(Context context) {
        context.stopService(new Intent(context, DesktopClockWidgetService.class));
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
