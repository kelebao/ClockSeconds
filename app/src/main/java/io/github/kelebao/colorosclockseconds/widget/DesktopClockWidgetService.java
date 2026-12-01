package io.github.kelebao.colorosclockseconds.widget;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import io.github.kelebao.colorosclockseconds.ClockSecondsConfig;
import io.github.kelebao.colorosclockseconds.R;
import io.github.kelebao.colorosclockseconds.settings.ModuleSettingsActivity;

/** 桌面组件秒刷新服务：简单组件开关打开，或桌面上存在天气组件时运行。 */
public class DesktopClockWidgetService extends Service {
    private static final String CHANNEL_ID = "clockseconds_desktop_widget";
    private static final int NOTIFICATION_ID = 3901;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private android.content.BroadcastReceiver screenReceiver;
    private int tickCount = 0;
    private long serviceStartedAt = 0;

    /**
     * vc427: 心跳分三部分记录——本次会话 tick、跨重启累计 tick、服务启动时间。
     * 旧实现 tickCount 每次服务重建都会从 0 开始，诊断看到的数字无法区分
     * “服务刚启动”与“服务一直正常”，容易把停摆误判成正常。
     */
    private void beatHeart() {
        if (!io.github.kelebao.colorosclockseconds.BuildConfig.ENABLE_DIAGNOSTICS) return;
        tickCount++;
        android.content.SharedPreferences sp =
                getSharedPreferences(DesktopClockWidgetProvider.PREFS_NAME, MODE_PRIVATE);
        long total = sp.getLong(DesktopClockWidgetProvider.KEY_TICK_COUNT_TOTAL,
                sp.getLong("widget_tick_count", 0)) + 1;
        sp.edit()
                .putLong("widget_service_alive_at", System.currentTimeMillis())
                .putLong(DesktopClockWidgetProvider.KEY_TICK_COUNT_SESSION, tickCount)
                .putLong(DesktopClockWidgetProvider.KEY_TICK_COUNT_TOTAL, total)
                .putLong(DesktopClockWidgetProvider.KEY_SERVICE_STARTED_AT, serviceStartedAt)
                .apply();
    }
    private boolean screenOn() {
        try {
            android.os.PowerManager pm =
                    (android.os.PowerManager) getSystemService(Context.POWER_SERVICE);
            return pm == null || pm.isInteractive();
        } catch (Throwable ignored) {
            return true;
        }
    }

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            // vc443: 息屏时不继续每秒唤醒；亮屏广播会重新挂上 ticker。
            if (!screenOn()) {
                beatHeart();
                handler.postDelayed(this, 60_000L);
                return;
            }
            boolean simpleActive = DesktopClockWidgetProvider.isEnabled(DesktopClockWidgetService.this)
                    && DesktopClockWidgetProvider.hasWidgets(DesktopClockWidgetService.this);
            boolean weatherActive = WeatherClockWidgetProvider.hasWidgets(DesktopClockWidgetService.this);
            boolean coastActive = CoastTicketWidgetProvider.hasWidgets(DesktopClockWidgetService.this);
            boolean limeActive = LimeWeatherClockWidgetProvider.hasWidgets(DesktopClockWidgetService.this);
            boolean treeActive = AutumnTreeClockWidgetProvider.hasWidgets(DesktopClockWidgetService.this);
            if (!simpleActive && !weatherActive && !coastActive && !limeActive && !treeActive) {
                stopSelf();
                return;
            }
            beatHeart();
            if (simpleActive) DesktopClockWidgetProvider.refreshTime(DesktopClockWidgetService.this);
            if (weatherActive) WeatherClockWidgetProvider.refreshTime(DesktopClockWidgetService.this);
            if (coastActive) CoastTicketWidgetProvider.refreshTime(DesktopClockWidgetService.this);
            if (limeActive) LimeWeatherClockWidgetProvider.refreshTime(DesktopClockWidgetService.this);
            if (treeActive) AutumnTreeClockWidgetProvider.refreshTime(DesktopClockWidgetService.this);
            handler.postDelayed(this,
                    ClockSecondsConfig.delayToNextSecond(System.currentTimeMillis()));
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        serviceStartedAt = System.currentTimeMillis();
        // vc427: 记录本次服务实例启动时间与累计重启次数，供诊断区分“持续运行”和“反复被回收”。
        android.content.SharedPreferences sp =
                getSharedPreferences(DesktopClockWidgetProvider.PREFS_NAME, MODE_PRIVATE);
        long restarts = sp.getLong(DesktopClockWidgetProvider.KEY_SERVICE_RESTARTS, 0) + 1;
        sp.edit()
                .putLong(DesktopClockWidgetProvider.KEY_SERVICE_STARTED_AT, serviceStartedAt)
                .putLong(DesktopClockWidgetProvider.KEY_SERVICE_RESTARTS, restarts)
                .apply();
        createChannel();
        startForeground(NOTIFICATION_ID, notification());
        DesktopClockWatchdogReceiver.schedule(this);
        // vc423: 屏幕点亮/解锁时立刻补一次刷新，避免息屏期间暂停后时间停住。
        try {
            screenReceiver = new android.content.BroadcastReceiver() {
                @Override public void onReceive(Context c, Intent i) {
                    String action = i == null ? null : i.getAction();
                    if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                        handler.removeCallbacks(ticker);
                    } else if (Intent.ACTION_SCREEN_ON.equals(action)
                            || Intent.ACTION_USER_PRESENT.equals(action)) {
                        handler.removeCallbacks(ticker);
                        handler.post(ticker);
                        // 两个组件的 1 秒兜底闹钟在息屏时会取消，亮屏必须重新挂回。
                        WeatherClockWidgetProvider.resumeFastTick(DesktopClockWidgetService.this);
                        CoastTicketWidgetProvider.resumeFastTick(DesktopClockWidgetService.this);
                        LimeWeatherClockWidgetProvider.resumeFastTick(DesktopClockWidgetService.this);
                        AutumnTreeClockWidgetProvider.resumeFastTick(DesktopClockWidgetService.this);
                    }
                }
            };
            android.content.IntentFilter f = new android.content.IntentFilter();
            f.addAction(Intent.ACTION_SCREEN_OFF);
            f.addAction(Intent.ACTION_SCREEN_ON);
            f.addAction(Intent.ACTION_USER_PRESENT);
            registerReceiver(screenReceiver, f);
        } catch (Throwable ignored) {
        }
        beatHeart();
        handler.postDelayed(ticker,
                ClockSecondsConfig.delayToNextSecond(System.currentTimeMillis()));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && DesktopClockWatchdogReceiver.SERVICE_ACTION.equals(intent.getAction())) {
            DesktopClockWatchdogReceiver.recover(this);
        }
        boolean simpleActive = DesktopClockWidgetProvider.isEnabled(this)
                && DesktopClockWidgetProvider.hasWidgets(this);
        boolean weatherActive = WeatherClockWidgetProvider.hasWidgets(this);
        boolean coastActive = CoastTicketWidgetProvider.hasWidgets(this);
        boolean limeActive = LimeWeatherClockWidgetProvider.hasWidgets(this);
        boolean treeActive = AutumnTreeClockWidgetProvider.hasWidgets(this);
        if (!simpleActive && !weatherActive && !coastActive && !limeActive && !treeActive) {
            stopSelf();
            return START_STICKY;
        }
        // vc437 回归修复：组件被移除后套餐可能已停掉 ticker；再次添加时重新挂上秒刷新。
        handler.removeCallbacks(ticker);
        if (screenOn()) handler.post(ticker);
        else handler.postDelayed(ticker, 60_000L);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(ticker);
        try {
            if (screenReceiver != null) unregisterReceiver(screenReceiver);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null || nm.getNotificationChannel(CHANNEL_ID) != null) return;
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                "ClockSeconds desktop widget", NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("Keeps the home-screen clock updating every second");
        channel.setShowBadge(false);
        nm.createNotificationChannel(channel);
    }

    private Notification notification() {
        Intent open = new Intent(this, ModuleSettingsActivity.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(this, 1, open, flags);
        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        return b.setSmallIcon(R.drawable.ic_tile_seconds)
                .setContentTitle("ClockSeconds")
                .setContentText("Desktop time widget is on")
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
    }
}
