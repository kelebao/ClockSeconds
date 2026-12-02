package io.github.kelebao.colorosclockseconds.widget;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** vc516：独立于公共服务的低频看门狗，服务被 ROM 或自停逻辑停止后恢复桌面组件刷新。 */
public final class DesktopClockWatchdogReceiver extends BroadcastReceiver {
    public static final String ACTION =
            "io.github.kelebao.colorosclockseconds.widget.DESKTOP_WATCHDOG";
    public static final String SERVICE_ACTION =
            "io.github.kelebao.colorosclockseconds.widget.DESKTOP_WATCHDOG_RECOVER";
    private static final int REQ = 3902;
    private static final int REQ_SERVICE = 3903;
    private static final long INTERVAL_MS = 15L * 60L * 1000L;

    @Override
    public void onReceive(Context context, Intent intent) {
        Context app = context == null ? null : context.getApplicationContext();
        if (app == null) return;
        recover(app);
        schedule(app);
    }

    /** 恢复五个组件的重绘、1 秒兜底闹钟和公共服务；广播、直达服务动作共用同一路径。 */
    public static void recover(Context app) {
        if (app == null) return;
        // 直接重绘并挂回 1 秒兜底闹钟，不依赖后台启动前台服务（可能被 ROM 拦截）。
        try {
            DesktopClockWidgetProvider.refreshTime(app);
        } catch (Throwable ignored) {
        }
        try {
            WeatherClockWidgetProvider.refreshAll(app);
        } catch (Throwable ignored) {
        }
        try {
            CoastTicketWidgetProvider.refreshAll(app);
        } catch (Throwable ignored) {
        }
        try {
            LimeWeatherClockWidgetProvider.refreshAll(app);
        } catch (Throwable ignored) {
        }
        try {
            AutumnTreeClockWidgetProvider.refreshAll(app);
        } catch (Throwable treeIgnored) {
        }
        // 数字组件没有 resumeFastTick，走上面的 refreshTime 与下面的 startRefresh；其余四个各自恢复 1 秒兜底。
        try {
            if (CoastTicketWidgetProvider.hasWidgets(app)) {
                CoastTicketWidgetProvider.resumeFastTick(app);
            }
        } catch (Throwable ignored) {
        }
        try {
            if (LimeWeatherClockWidgetProvider.hasWidgets(app)) {
                LimeWeatherClockWidgetProvider.resumeFastTick(app);
            }
        } catch (Throwable ignored) {
        }
        try {
            if (AutumnTreeClockWidgetProvider.hasWidgets(app)) {
                AutumnTreeClockWidgetProvider.resumeFastTick(app);
            }
        } catch (Throwable ignored) {
        }
        try {
            if (WeatherClockWidgetProvider.hasWidgets(app)) {
                WeatherClockWidgetProvider.resumeFastTick(app);
            }
        } catch (Throwable ignored) {
        }
        // 服务仍尝试拉起；失败也不影响上面的兜底链路。
        DesktopClockWidgetProvider.startRefresh(app);
    }

    /** 幂等注册；重复调用会用同一 PendingIntent 覆盖旧闹钟。 */
    public static void schedule(Context context) {
        if (context == null) return;
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        long at = System.currentTimeMillis() + INTERVAL_MS;
        // 广播路径恢复五个组件和 1 秒兜底闹钟。
        Intent broadcast = new Intent(context, DesktopClockWatchdogReceiver.class).setAction(ACTION);
        PendingIntent broadcastPi = PendingIntent.getBroadcast(context, REQ, broadcast, flags);
        try {
            am.setInexactRepeating(AlarmManager.RTC, at, INTERVAL_MS, broadcastPi);
        } catch (Throwable ignored) {
        }
        // 直达服务路径尝试重新拉起公共服务；部分 ROM 拒绝时广播兜底仍可恢复秒数。
        Intent service = new Intent(context, DesktopClockWidgetService.class).setAction(SERVICE_ACTION);
        PendingIntent servicePi = PendingIntent.getForegroundService(context, REQ_SERVICE, service, flags);
        try {
            am.setInexactRepeating(AlarmManager.RTC, at, INTERVAL_MS, servicePi);
        } catch (Throwable ignored) {
        }
    }
}
