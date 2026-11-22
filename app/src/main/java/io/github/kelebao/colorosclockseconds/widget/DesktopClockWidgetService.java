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

/** 桌面组件秒刷新服务：只在开关打开且桌面上确有组件时运行。 */
public class DesktopClockWidgetService extends Service {
    private static final String CHANNEL_ID = "clockseconds_desktop_widget";
    private static final int NOTIFICATION_ID = 3901;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private android.content.BroadcastReceiver screenReceiver;
    private int tickCount = 0;

    /** vc423: 记一次心跳，供设置页自检判断服务是否还活着。 */
    private void beatHeart() {
        if (!io.github.kelebao.colorosclockseconds.BuildConfig.ENABLE_DIAGNOSTICS) return;
        tickCount++;
        getSharedPreferences(DesktopClockWidgetProvider.PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putLong("widget_service_alive_at", System.currentTimeMillis())
                .putLong("widget_tick_count", tickCount)
                .apply();
    }
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (!DesktopClockWidgetProvider.isEnabled(DesktopClockWidgetService.this)) {
                stopSelf();
                return;
            }
            beatHeart();
            DesktopClockWidgetProvider.refreshTime(DesktopClockWidgetService.this);
            handler.postDelayed(this,
                    ClockSecondsConfig.delayToNextSecond(System.currentTimeMillis()));
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        startForeground(NOTIFICATION_ID, notification());
        // vc423: 屏幕点亮/解锁时立刻补一次刷新，避免息屏期间暂停后时间停住。
        try {
            screenReceiver = new android.content.BroadcastReceiver() {
                @Override public void onReceive(Context c, Intent i) {
                    handler.removeCallbacks(ticker);
                    handler.post(ticker);
                }
            };
            android.content.IntentFilter f = new android.content.IntentFilter();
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
        if (!DesktopClockWidgetProvider.isEnabled(this)) stopSelf();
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
