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
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.text.TextPaint;
import android.util.Log;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.TextView;

import io.github.kelebao.colorosclockseconds.BuildConfig;
import io.github.kelebao.colorosclockseconds.ClockSecondsConfig;
import io.github.kelebao.colorosclockseconds.GradientTextSpan;
import io.github.kelebao.colorosclockseconds.R;
import io.github.kelebao.colorosclockseconds.settings.WeatherWidgetActivity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * vc435：04「状态栏渐变联动 · 虚线版」天气时钟组件。
 *
 * 时间/日期位图走状态栏同一套 {@code DesktopClockWidgetProvider.buildLook} + GradientTextSpan；
 * 没有 ViewFlipper、没有整行动画（Nubia 整行被顶飞的根因）。虚线用 DashPathEffect 画到位图，
 * 右侧 24 小时曲线同样画到位图，RemoteViews 只负责安放。
 */
public class WeatherClockWidgetProvider extends AppWidgetProvider {
    public static final String ACTION_TICK =
            "io.github.kelebao.colorosclockseconds.widget.WEATHER_TICK";
    /** vc439: 1 秒闹钟兜底。前台服务在部分 ROM 后台被拒，天气组件秒数改由自己的闹钟驱动。 */
    public static final String ACTION_FAST_TICK =
            "io.github.kelebao.colorosclockseconds.widget.WEATHER_FAST_TICK";
    public static final String ACTION_WEATHER_FETCH =
            "io.github.kelebao.colorosclockseconds.widget.WEATHER_FETCH";
    /** vc483：手动刷新时置 true，跳过 fetchIfNeeded 的 60 分钟最小间隔。 */
    public static final String EXTRA_FORCE_FETCH =
            "io.github.kelebao.colorosclockseconds.widget.EXTRA_FORCE_FETCH";
    public static final String EXTRA_REQUEST_LOCATION =
            "io.github.kelebao.colorosclockseconds.widget.EXTRA_REQUEST_LOCATION";
    private static final String ACTION_PINNED =
            "io.github.kelebao.colorosclockseconds.widget.WEATHER_WIDGET_PINNED";

    private static final int RC_TICK = 2101;
    private static final int RC_FETCH = 2102;
    private static final int RC_FAST_TICK = 2107;
    private static final int RC_OPEN = 2103;
    /** vc479：天气组件上刷新箭头的手动刷新入口。 */
    private static final int RC_REFRESH = 2110;
    private static final long FETCH_INTERVAL_MS = 60L * 60L * 1000L;
    // vc559: design canvas from weather_clock_widget_info.xml (320x150dp).
    private static final float DESIGN_W = 320f;
    private static final float DESIGN_H = 150f;
    private static final float DESIGN_ROOT_PAD_DP = 12f;
    /** vc440: 防止前台服务与 1 秒闹钟在同一秒重复提交 RemoteViews。 */
    private static volatile long sLastFullRefreshAt = 0L;
    /** vc441: 非时间元素按分钟缓存，避免每秒重绘整卡；最多保留 12 张。 */
    private static final Object sBitsLock = new Object();
    private static final java.util.LinkedHashMap<String, Bitmap> sBits =
            new java.util.LinkedHashMap<String, Bitmap>(8, 0.75f, true) {
                @Override protected boolean removeEldestEntry(
                        java.util.Map.Entry<String, Bitmap> eldest) {
                    return size() > 12;
                }
            };
    /** vc436：秒针交给前台服务，AlarmManager 只做 15 分钟看门狗。 */
    private static final long WATCHDOG_INTERVAL_MS = 15L * 60L * 1000L;

    private static final String[] LUNAR_MONTHS = {
            "正", "二", "三", "四", "五", "六", "七", "八", "九", "十", "十一", "十二"
    };
    private static final String[] LUNAR_DAYS = {
            "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
            "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
            "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十"
    };

    private static ComponentName component(Context context) {
        return new ComponentName(context, WeatherClockWidgetProvider.class);
    }

    private static int[] ids(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        return manager == null ? new int[0] : manager.getAppWidgetIds(component(context));
    }

    /** 桌面上是否仍存在天气组件；服务与闹钟的存续判断都靠它。 */
    public static boolean hasWidgets(Context context) {
        return ids(context).length > 0;
    }

    /** 预览页深链请求 Launcher 把天气组件固定到主屏；Android 不允许静默添加。 */
    public static boolean requestPin(Context context) {
        if (context == null) return false;
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        if (manager == null || !manager.isRequestPinAppWidgetSupported()) return false;
        Intent callback = new Intent(context, WeatherClockWidgetProvider.class).setAction(ACTION_PINNED);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pending = PendingIntent.getBroadcast(context, 2104, callback, flags);
        return manager.requestPinAppWidget(component(context), null, pending);
    }

    /** 秒刷新交给前台服务：AlarmManager 的 1 秒自续会被系统节流。 */
    public static void ensureService(Context context) {
        try {
            Intent i = new Intent(context, DesktopClockWidgetService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(i);
            } else {
                context.startService(i);
            }
        } catch (Throwable ignored) {
            // 部分 ROM 在后台禁止启动前台服务；15 分钟看门狗会再试。
        }
    }

    private static void stopService(Context context) {
        try {
            context.stopService(new Intent(context, DesktopClockWidgetService.class));
        } catch (Throwable ignored) {
        }
    }

    /** 组件被 Launcher 添加、尺寸变化、系统广播或闹钟到点，都走同一条渲染路径。 */
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        wlog("SIC-WIDGET-IN ids=" + (appWidgetIds == null ? 0 : appWidgetIds.length));
        for (int id : appWidgetIds) updateOne(context, manager, id, null);
        if (hasWidgets(context)) {
            ensureService(context);
            nudgeRefresh(context);
            scheduleFastTick(context);
            scheduleWatchdog(context);
            scheduleFetch(context);
        } else {
            cancelWatchdog(context);
            cancelFetch(context);
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager,
                                          int appWidgetId, Bundle newOptions) {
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
        cancelWatchdog(context);
        cancelFastTick(context);
        cancelFetch(context);
        // vc439: 天气组件秒数走自己的 1 秒闹钟，不依赖前台服务；这里不再停公共组件服务。
        super.onDisabled(context);
    }

    @Override
    public void onDeleted(Context context, int[] appWidgetIds) {
        super.onDeleted(context, appWidgetIds);
        if (ids(context).length == 0) {
            // vc439: 天气组件秒数走自己的 1 秒闹钟，移除时只清自己的闹钟，不动数字组件服务。
            cancelWatchdog(context);
            cancelFastTick(context);
            cancelFetch(context);
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_FAST_TICK.equals(action)) {
            if (!screenOn(context)) {
                cancelFastTick(context);
                return;
            }
            if (!hasWidgets(context)) {
                cancelFastTick(context);
                return;
            }
            refreshTime(context);
            scheduleFastTick(context);
        } else if (ACTION_TICK.equals(action)) {
            if (!hasWidgets(context)) {
                cancelWatchdog(context);
                cancelFetch(context);
                return;
            }
            refreshAll(context);
            ensureService(context);
            nudgeRefresh(context);
            scheduleFastTick(context);
            scheduleWatchdog(context);
        } else if (ACTION_WEATHER_FETCH.equals(action)) {
            if (!hasWidgets(context)) {
                cancelWatchdog(context);
                cancelFetch(context);
                return;
            }
            WeatherFetcher.fetchIfNeeded(context,
                    intent != null && intent.getBooleanExtra(EXTRA_FORCE_FETCH, false));
            scheduleFetch(context);
        } else if (ACTION_PINNED.equals(action)) {
            refreshAll(context);
            ensureService(context);
            scheduleWatchdog(context);
            scheduleFetch(context);
        } else if (Intent.ACTION_SCREEN_ON.equals(action)
                || Intent.ACTION_USER_PRESENT.equals(action)) {
            // 亮屏只恢复一次快刷：resumeFastTick 内部已含 scheduleFastTick，不再重复挂闹钟。
            resumeFastTick(context);
        } else if (Intent.ACTION_SCREEN_OFF.equals(action)) {
            cancelFastTick(context);
        } else if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                || Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_USER_UNLOCKED.equals(action)) {
            if (!hasWidgets(context)) return;
            refreshAll(context);
            WeatherFetcher.fetchIfNeeded(context, false);
            ensureService(context);
            scheduleWatchdog(context);
            scheduleFetch(context);
        }
        super.onReceive(context, intent);
    }

    /** 抓取成功 / 定位保存后由外部调用：重绘当前所有天气组件。 */
    public static void refreshAll(Context context) {
        if (context == null) return;
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        if (manager == null) return;
        int[] all = ids(context);
        for (int id : all) updateOne(context, manager, id, null);
        if (all.length == 0) {
            cancelWatchdog(context);
            cancelFetch(context);
        }
    }

    /**
     * vc440：时间和日期统一走完整 RemoteViews 更新。ColorOS/部分 Launcher 会延迟或合并
     * partiallyUpdateAppWidget，导致闹钟已经在跑但桌面秒数滞后；数字组件一直用全量更新，
     * 所以天气组件也改成同一条路径，保证与状态栏同秒。
     */
    public static void refreshTime(Context context) {
        if (context == null) return;
        long now = System.currentTimeMillis();
        // 前台服务和 1 秒闹钟可能同时触发；同一秒内只提交一次，避免双倍绘制耗电。
        if (now - sLastFullRefreshAt < 700L) return;
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        if (manager == null) return;
        int[] all = ids(context);
        if (all.length == 0) return;
        float density = context.getResources().getDisplayMetrics().density;
        DesktopClockWidgetProvider.Look look = DesktopClockWidgetProvider.buildLook(context);
        String hms = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(now));
        Map<String, Bitmap> timeBitmaps = new HashMap<>();
        for (int id : all) {
            try {
                int[] size = sizeDp(manager, id, null);
                wlog("SIC-WIDGET-SIZE fast id=" + id + " dp=" + size[0] + "x" + size[1]);
                float scale = WidgetScaling.uniform(size[0], size[1], DESIGN_W, DESIGN_H);
                float vBoost = verticalBoost(size[0], size[1]);
                // vc578: fast tick 与完整 buildViews 同一套扁格子字号系数。
                float wideF = WidgetWideSlot.spreadTextFactor(
                        WidgetWideSlot.wideFactor(size[0], size[1], DESIGN_W, DESIGN_H));
                String key = "v578|" + size[0] + "x" + size[1] + "|b" + Math.round(vBoost * 100f)
                        + "|w" + Math.round(wideF * 100f);
                Bitmap timeBitmap = timeBitmaps.get(key);
                if (timeBitmap == null) {
                    int innerWpx = Math.max(120,
                            WidgetScaling.px((DESIGN_W - 34f) * scale, density));
                    float timeSize = 26f * scale * density * vBoost * wideF;
                    timeBitmap = textBitmap(context, hms, timeSize, look, innerWpx);
                    timeBitmaps.put(key, timeBitmap);
                }
                putViews(manager, id, buildViews(context, size[0], size[1], timeBitmap), "fast");
            } catch (Throwable ignored) {
                // 单个组件渲染失败不能拖垮其余组件；下一次 tick 或定时刷新会重试。
            }
        }
        sLastFullRefreshAt = now;
    }

    // ---------------- 闹钟：15 分钟看门狗 + 天气 RTC 60 分钟 ----------------
    // 秒针不再用 AlarmManager（1 秒闹钟会被系统节流），改由 DesktopClockWidgetService 的 Handler 驱动。

    /** vc437 兜底：Launcher 刚添加组件时先放静态快照，服务可能晚 1~2 秒才挂上 ticker；
     * 这里在 0.7s / 2.2s 各主动补刷一次，避免用户刚添加时误以为时间不走。 */
    private static void nudgeRefresh(final Context context) {
        try {
            final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
            h.postDelayed(new Runnable() { public void run() { refreshAll(context); ensureService(context); } }, 700L);
            h.postDelayed(new Runnable() { public void run() { refreshAll(context); ensureService(context); } }, 2200L);
        } catch (Throwable ignored) {
        }
    }

    private static PendingIntent fastTickPending(Context context) {
        Intent i = new Intent(context, WeatherClockWidgetProvider.class).setAction(ACTION_FAST_TICK);
        return PendingIntent.getBroadcast(context, RC_FAST_TICK, i, flags());
    }

    /**
     * vc439: FGS 在 ColorOS 后台常被拒，1 秒 AlarmManager 兜底保证天气组件秒数不冻结。
     * vc441: 息屏撤掉 1 秒兜底闹钟，亮屏再挂回；Doze 下系统仍可进一步节流。
     */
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
        if (!screenOn(context)) {
            cancelFastTick(context);
            return;
        }
        if (ids(context).length == 0) return;
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) return;
        long at = System.currentTimeMillis() + 1000L;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarms.canScheduleExactAlarms()) {
                alarms.set(AlarmManager.RTC, at, fastTickPending(context));
            } else {
                alarms.setExact(AlarmManager.RTC, at, fastTickPending(context));
            }
        } catch (SecurityException ignored) {
            alarms.set(AlarmManager.RTC, at, fastTickPending(context));
        }
    }

    private static void cancelFastTick(Context context) {
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms != null) alarms.cancel(fastTickPending(context));
    }

    /** 亮屏时由公共服务静态广播调用：补刷并把 1 秒兜底闹钟挂回去。 */
    public static void resumeFastTick(Context context) {
        if (!hasWidgets(context) || !screenOn(context)) return;
        ensureService(context);
        nudgeRefresh(context);
        scheduleFastTick(context);
    }

    private static PendingIntent watchdogPending(Context context) {
        Intent i = new Intent(context, WeatherClockWidgetProvider.class).setAction(ACTION_TICK);
        return PendingIntent.getBroadcast(context, RC_TICK, i, flags());
    }

    private static int flags() {
        int f = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) f |= PendingIntent.FLAG_IMMUTABLE;
        return f;
    }

    private static void scheduleWatchdog(Context context) {
        if (ids(context).length == 0) return;
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) return;
        long at = System.currentTimeMillis() + WATCHDOG_INTERVAL_MS;
        alarms.set(AlarmManager.RTC, at, watchdogPending(context));
    }

    private static void cancelWatchdog(Context context) {
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms != null) alarms.cancel(watchdogPending(context));
    }

    private static PendingIntent fetchPending(Context context) {
        Intent i = new Intent(context, WeatherClockWidgetProvider.class).setAction(ACTION_WEATHER_FETCH);
        return PendingIntent.getBroadcast(context, RC_FETCH, i, flags());
    }

    private static void scheduleFetch(Context context) {
        if (ids(context).length == 0) return;
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) return;
        long at = System.currentTimeMillis() + FETCH_INTERVAL_MS;
        alarms.setInexactRepeating(AlarmManager.RTC, at, FETCH_INTERVAL_MS, fetchPending(context));
    }

    private static void cancelFetch(Context context) {
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms != null) alarms.cancel(fetchPending(context));
    }

    private static final String WIDGET_TAG = "ColorOSClockSeconds";

    /** 诊断缓冲区：只保留最近若干行，供「天气组件」设置页一键导出给支持方。 */
    private static final int WIDGET_TRACE_MAX = 120;
    private static final java.util.ArrayDeque<String> sWidgetTrace =
            new java.util.ArrayDeque<String>();
    private static final Object sWidgetTraceLock = new Object();

    private static void trace(String line) {
        synchronized (sWidgetTraceLock) {
            while (sWidgetTrace.size() >= WIDGET_TRACE_MAX) sWidgetTrace.pollFirst();
            sWidgetTrace.addLast(line);
        }
    }

    /** 设置页「诊断」用：返回最近若干条诊断记录，每行以换行结尾。 */
    public static String dumpWidgetTrace() {
        return buildWidgetReport();
    }

    /**
     * 把一次空白排查需要的事实全部收集成纯文本：设备参数、组件注册与实例、
     * 最近几帧的几何与体积、以及超过 1MB 的结论。用户在本机即可取，不需要 adb。
     */
    public static String buildWidgetReport() {
        if (!BuildConfig.ENABLE_DIAGNOSTICS) {
            return "=== ClockSeconds 天气组件诊断 ===\n"
                    + "当前是 release 包，逐帧诊断已被裁掉，无法判定 W1~W4。\n"
                    + "请安装带 -test.clockprobe 的 debug 包后再点「运行诊断」。\n";
        }
        StringBuilder sb = new StringBuilder(4096);
        try {
            Context ctx = sReportContext;
            sb.append("=== ClockSeconds 天气组件诊断 ===\n");
            sb.append("time=").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                    .format(new Date())).append("\n");
            sb.append("build=DEBUG (diagnostics only; release has none)\n");
            if (ctx != null) {
                android.content.pm.PackageInfo pi =
                        ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
                sb.append("APP_PKG=").append(ctx.getPackageName())
                  .append(" vc=").append(pi.versionCode)
                  .append(" vn=").append(pi.versionName).append("\n");
                android.util.DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
                sb.append("DENSITY=").append(dm.density).append(" dpi=").append(dm.densityDpi)
                  .append(" screen=").append(dm.widthPixels).append("x").append(dm.heightPixels)
                  .append("\n");
                sb.append("ANDROID=").append(Build.VERSION.RELEASE)
                  .append(" sdk=").append(Build.VERSION.SDK_INT).append("\n");
                sb.append("DEVICE=").append(Build.BRAND).append("/").append(Build.MODEL)
                  .append("/").append(Build.DEVICE).append("\n");
                AppWidgetManager m = AppWidgetManager.getInstance(ctx);
                ComponentName me = new ComponentName(ctx, WeatherClockWidgetProvider.class);
                int[] ids = m.getAppWidgetIds(me);
                sb.append("WIDGET_IDS=").append(ids == null ? 0 : ids.length).append("\n");
                if (ids != null) {
                    for (int id : ids) {
                        Bundle o = m.getAppWidgetOptions(id);
                        int w = o == null ? -1
                                : o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, -1);
                        int h = o == null ? -1
                                : o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, -1);
                        sb.append("WIDGET id=").append(id)
                          .append(" minWidth=").append(w)
                          .append(" minHeight=").append(h).append("\n");
                        int[] sz = sizeDp(m, id, null);
                        sb.append("WIDGET id=").append(id)
                          .append(" sizeDp=").append(sz[0]).append("x").append(sz[1])
                          .append(" (>=240x110 clamps)\n");
                    }
                }
            } else {
                sb.append("APP_PKG=<unavailable: provider never ran>\n");
            }
            sb.append("--- 自动判定 ---\n");
            if (sReportContext == null) {
                sb.append("VERDICT=W1 组件从未被调用：应用可能处于 stopped/被冻结，先手动打开一次 App\n");
            } else if (sLastFrameKb < 0) {
                sb.append("VERDICT=W2/W1 组件被调用但没有任何一帧完成渲染（看下面记录里有没有失败行）\n");
            } else if (sLastFrameOver1m == 1) {
                sb.append("VERDICT=W3 单帧超过 1MB Binder 预算，RemoteViews 会被系统丢弃\n");
            } else if (!sLastFrameDrawnOk) {
                sb.append("VERDICT=W3/W4 帧已生成但提交失败，请看 FAIL 行\n");
            } else {
                sb.append("VERDICT=OK 本机提交成功（").append(sLastFrameKb)
                  .append("k / over1m=0）；若屏幕仍空白则是 Launcher 侧问题 W4\n");
            }
            sb.append("--- 最近渲染记录（新→旧）---\n");
            synchronized (sWidgetTraceLock) {
                if (sWidgetTrace.isEmpty()) {
                    sb.append("(empty) provider was never entered on this device\n");
                }
                java.util.Iterator<String> it = sWidgetTrace.descendingIterator();
                int n = 0;
                while (it.hasNext() && n++ < WIDGET_TRACE_MAX) {
                    sb.append(it.next()).append("\n");
                }
            }
        } catch (Throwable t) {
            sb.append("REPORT_ERROR=").append(t.getClass().getSimpleName())
              .append(": ").append(t.getMessage()).append("\n");
        }
        return sb.toString();
    }

    /** 渲染时记住 context，供诊断报告读取包信息与密度；不持有 Activity。 */
    private static volatile Context sReportContext;
    private static volatile long sLastFrameKb = -1;
    private static volatile int sLastFrameOver1m = -1;
    private static volatile boolean sLastFrameDrawnOk;
    /** vc480：上次打印的颜色签名，只在颜色变化时打一行，避免每秒刷日志。 */
    private static volatile String sLastColorSig;

    private static void wlog(String msg) {
        if (BuildConfig.ENABLE_DIAGNOSTICS) {
            Log.i(WIDGET_TAG, msg);
            trace(msg);
        }
    }

    private static void logBit(String name, Bitmap bmp) {
        if (bmp == null) {
            wlog("SIC-WIDGET-BMP " + name + " null=1");
            return;
        }
        wlog("SIC-WIDGET-BMP " + name + " px=" + bmp.getWidth() + "x" + bmp.getHeight()
                + " kb=" + (bmp.getAllocationByteCount() / 1024));
    }

    private static void logRaw(String where, Bitmap... bits) {
        long bytes = 0;
        for (Bitmap b : bits) if (b != null) bytes += b.getAllocationByteCount();
        boolean over = bytes > 1048576L;
        sLastFrameKb = bytes / 1024;
        sLastFrameOver1m = over ? 1 : 0;
        sLastFrameDrawnOk = false;
        wlog("SIC-WIDGET-RAW " + where + " total=" + (bytes / 1024) + "k"
                + " over1m=" + (over ? 1 : 0));
    }

    private static void putViews(AppWidgetManager manager, int id, RemoteViews views, String path) {
        try {
            manager.updateAppWidget(id, views);
            sLastFrameDrawnOk = true;
            wlog("SIC-WIDGET-PUT id=" + id + " path=" + path + " ok=1");
        } catch (Throwable t) {
            wlog("SIC-WIDGET-FAIL id=" + id + " path=" + path + " "
                    + t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }

    // ---------------- 渲染 ----------------

    private static void updateOne(Context context, AppWidgetManager manager, int id, Bundle options) {
        sReportContext = context.getApplicationContext();
        wlog("SIC-WIDGET-UPDATE id=" + id
                + " opts=" + (options == null ? 0 : options.keySet().size()));
        try {
            int[] size = sizeDp(manager, id, options);
            wlog("SIC-WIDGET-SIZE id=" + id + " dp=" + size[0] + "x" + size[1]
                    + " density=" + context.getResources().getDisplayMetrics().density);
            RemoteViews views = buildViews(context, size[0], size[1]);
            putViews(manager, id, views, "update");
        } catch (Throwable t) {
            wlog("SIC-WIDGET-FAIL id=" + id + " render "
                    + t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }

    public static RemoteViews buildViews(Context context, int widthDp, int heightDp) {
        return buildViews(context, widthDp, heightDp, null);
    }

    /**
     * vc559/vc570: 卡片铺满真实槽位；字号不再只按宽度定标。
     * vc570 机型自适应：按槽位纵横比算纵向放大系数，槽位越高内容越大，
     * 消除“宽屏横条设计塞进近方形槽位导致的大留白”。横向约束不变，超宽仍按宽度缩。
     */
    private static float applyCanvas(Context context, RemoteViews views,
                                     int widthDp, int heightDp) {
        float density = context.getResources().getDisplayMetrics().density;
        float scaleW = widthDp / DESIGN_W;
        float scaleH = heightDp / DESIGN_H;
        float scale = Math.min(scaleW, scaleH);
        float vBoost = verticalBoost(widthDp, heightDp);
        sVerticalBoost = vBoost;
        // vc578: 扁格子时时间字号按宽度富余放大（阈值内恒 1，封顶 1.3），列宽收缩保护仍生效。
        sWideTextFactor = WidgetWideSlot.spreadTextFactor(
                WidgetWideSlot.wideFactor(widthDp, heightDp, DESIGN_W, DESIGN_H));
        int base = WidgetScaling.px(DESIGN_ROOT_PAD_DP * Math.max(1f, Math.min(scale, 1.2f)), density);
        // vc579: 卡片铺满整个槽位（子 ImageView），内衬改由内容层承担。
        views.setViewPadding(R.id.widget_weather_content, base, base, base, base);
        views.setImageViewBitmap(R.id.widget_weather_card,
                cardBitmap(context, widthDp, heightDp));
        return scale;
    }

    /** vc579: 卡片位图缓存（尺寸 + 密度为键）。 */
    private static Bitmap sCardBitmap;
    private static String sCardKey;

    /** vc579: 深紫渐变圆角卡片——原来靠布局根节点 background，努比亚桌面不绘制，改画成位图。 */
    private static Bitmap cardBitmap(Context context, int widthDp, int heightDp) {
        float density = Math.max(1f, context.getResources().getDisplayMetrics().density);
        int w = Math.max(16, Math.round(widthDp * density));
        int h = Math.max(16, Math.round(heightDp * density));
        String key = "vc579|" + w + "x" + h;
        synchronized (WeatherClockWidgetProvider.class) {
            if (!key.equals(sCardKey) || sCardBitmap == null) {
                sCardBitmap = buildCardBitmap(w, h, density);
                sCardKey = key;
            }
            // RemoteViews 由 launcher 异步解析，别把缓存实例直接交出去。
            return Bitmap.createBitmap(sCardBitmap);
        }
    }

    private static Bitmap buildCardBitmap(int w, int h, float density) {
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        float radius = 22f * density;
        RectF box = new RectF(0f, 0f, w, h);
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setShader(new LinearGradient(0f, 0f, w, h,
                new int[]{0xFF241D63, 0xFF3B2A91, 0xFF6D3FBE},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawRoundRect(box, radius, radius, fill);
        Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Math.max(1f, density));
        stroke.setColor(0x38FFFFFF);
        float inset = stroke.getStrokeWidth() / 2f;
        c.drawRoundRect(new RectF(inset, inset, w - inset, h - inset), radius, radius, stroke);
        return out;
    }

    /** vc570: 本轮 buildViews 的纵向放大系数，1 表示槽位较扁维持原排版。 */
    private static float sVerticalBoost = 1f;

    /** vc578: 本轮扁格子时间字号系数，阈值内恒 1；由 applyCanvas 每轮写入。 */
    private static float sWideTextFactor = 1f;

    /** vc570: 按槽位纵横比计算纵向放大系数（纯函数，供 buildViews 与 fast tick 共用）。 */
    static float verticalBoost(int widthDp, int heightDp) {
        return WidgetScaling.verticalBoost(widthDp, heightDp, DESIGN_W, DESIGN_H);
    }

    public static RemoteViews buildViews(Context context, int widthDp, int heightDp,
                                         Bitmap timeBitmapOverride) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_weather_clock);
        Intent open = new Intent(context, WeatherWidgetActivity.class);
        views.setOnClickPendingIntent(R.id.widget_weather_root,
                PendingIntent.getActivity(context, RC_OPEN, open, flags()));
        Intent locate = new Intent(context, WeatherWidgetActivity.class)
                .putExtra(EXTRA_REQUEST_LOCATION, true);
        views.setOnClickPendingIntent(R.id.widget_weather_hint,
                PendingIntent.getActivity(context, RC_OPEN + 1, locate, flags()));

        float density = context.getResources().getDisplayMetrics().density;
        float scale = applyCanvas(context, views, widthDp, heightDp);
        DesktopClockWidgetProvider.Look look = DesktopClockWidgetProvider.buildLook(context);
        // vc480：把组件实际采用的最终色打进诊断，色差问题不再靠肉眼/截图判断。
        // 蓝色端应打印 ffff8282（旧的一刀切实现是 ffffb7b7）。
        if (BuildConfig.ENABLE_DIAGNOSTICS) {
            int probeEnd = look.gradient ? look.stops[look.stops.length - 1]
                    : (look.mono != null && look.mono.length > 0 ? look.mono[0] : 0xFFFFFFFF);
            int probeStart = look.gradient && look.stops.length > 0
                    ? look.stops[0] : probeEnd;
            String colorSig = (look.gradient ? "grad" : "mono")
                    + " start=" + Integer.toHexString(readable(probeStart))
                    + " end=" + Integer.toHexString(readable(probeEnd))
                    + " card=" + Integer.toHexString(CARD_REF_COLOR);
            if (!colorSig.equals(sLastColorSig)) {
                sLastColorSig = colorSig;
                wlog("SIC-WIDGET-COLOR " + colorSig);
            }
        }

        long now = System.currentTimeMillis();
        Date date = new Date(now);
        JSONObject cache = WeatherFetcher.cache(context);
        int cachedCode = cache == null ? -999 : cache.optInt("code", -1);
        long cachedAt = cache == null ? 0L : cache.optLong("fetchedAt", 0L);
        String bitsKey = "v578|" + widthDp + "x" + heightDp + "|"
                + Math.round(sWideTextFactor * 100f) + "|"
                + new SimpleDateFormat("yyyyMMddHHmm", Locale.US).format(date)
                + "|" + cachedCode + "|" + cachedAt;
        String monthText = new SimpleDateFormat("yyyy年M月", Locale.getDefault()).format(date);
        String hms = new SimpleDateFormat("HH:mm:ss", Locale.US).format(date);
        String dayText = new SimpleDateFormat("d", Locale.US).format(date);
        String weekday = new SimpleDateFormat("EEE", Locale.getDefault()).format(date);
        String lunar = lunarText(now);

        int innerWpx = Math.max(120,
                WidgetScaling.px((DESIGN_W - 34f) * scale, density));
        int innerHpx = Math.max(80,
                WidgetScaling.px((DESIGN_H - 28f) * scale, density));
        float vBoost = sVerticalBoost;
        float monthSize = 15f * scale * density * vBoost;
        float daySize = 48f * scale * density * vBoost;
        float timeSize = 26f * scale * density * sWideTextFactor;
        Bitmap monthBmp = cachedBit(bitsKey + "|month");
        if (monthBmp == null) monthBmp = putBit(bitsKey + "|month",
                textBitmap(context, monthText, monthSize, look, innerWpx));
        logBit("month", monthBmp);
        views.setImageViewBitmap(R.id.widget_weather_month, monthBmp);
        Bitmap dayBmp = cachedBit(bitsKey + "|day");
        if (dayBmp == null) dayBmp = putBit(bitsKey + "|day",
                textBitmap(context, dayText, daySize, look, Math.round(innerWpx * 0.68f)));
        logBit("day", dayBmp);
        views.setImageViewBitmap(R.id.widget_weather_day, dayBmp);
        Bitmap timeBmp = timeBitmapOverride != null ? timeBitmapOverride
                : textBitmap(context, hms, timeSize, look, innerWpx);
        logBit("time", timeBmp);
        views.setImageViewBitmap(R.id.widget_weather_time, timeBmp);
        views.setTextViewText(R.id.widget_weather_weekday, weekday);
        if (lunar == null || lunar.isEmpty()) {
            views.setTextViewText(R.id.widget_weather_lunar, "");
            views.setViewVisibility(R.id.widget_weather_lunar, View.GONE);
        } else {
            views.setTextViewText(R.id.widget_weather_lunar,
                    context.getString(R.string.weather_widget_lunar, lunar));
            views.setViewVisibility(R.id.widget_weather_lunar, View.VISIBLE);
        }
        views.setTextViewTextSize(R.id.widget_weather_weekday, TypedValue.COMPLEX_UNIT_SP, 13f * scale * vBoost);
        views.setTextViewTextSize(R.id.widget_weather_lunar, TypedValue.COMPLEX_UNIT_SP, 12f * scale * vBoost);
        Bitmap divBmp = cachedBit(bitsKey + "|divider");
        if (divBmp == null) divBmp = putBit(bitsKey + "|divider", dashedDivider(density, innerHpx));
        logBit("divider", divBmp);
        views.setImageViewBitmap(R.id.widget_weather_divider, divBmp);

        boolean located = WeatherFetcher.hasLocation(context);
        if (cache == null) {
            views.setViewVisibility(R.id.widget_weather_body, View.GONE);
            views.setViewVisibility(R.id.widget_weather_hint, View.VISIBLE);
            views.setTextViewText(R.id.widget_weather_hint, context.getString(
                    located ? R.string.weather_widget_failed : R.string.weather_widget_get_location));
            views.setTextViewTextSize(R.id.widget_weather_hint,
                    TypedValue.COMPLEX_UNIT_SP, 12f * scale);
            logRaw("hint", monthBmp, dayBmp, timeBmp, divBmp);
            return views;
        }
        views.setViewVisibility(R.id.widget_weather_body, View.VISIBLE);
        views.setViewVisibility(R.id.widget_weather_hint, View.GONE);
        String[] placeNames = PlaceNames.fromCache(
                cache == null ? "" : cache.optString("place", ""),
                cache == null ? "" : cache.optString("district", ""));
        String place = placeNames[0];
        views.setTextViewText(R.id.widget_weather_today,
                place.length() > 0
                        ? place + " · " + context.getString(R.string.weather_widget_today)
                        : context.getString(R.string.weather_widget_today));
        views.setTextViewTextSize(R.id.widget_weather_today, TypedValue.COMPLEX_UNIT_SP,
                place.length() > 0 ? 10.5f * scale : 13f * scale);

        double temp = cache.optDouble("temp", Double.NaN);
        int humidity = cache.optInt("humidity", -1);
        int code = cache.optInt("code", -1);
        double pm25 = cache.optDouble("pm25", -1);
        views.setTextViewText(R.id.widget_weather_temp,
                Double.isNaN(temp) ? "--°" : Math.round(temp) + "°");
        views.setTextViewText(R.id.widget_weather_humidity,
                humidity >= 0 ? humidity + "%" : "");
        String condition = WeatherFetcher.conditionLabel(code);
        if (pm25 >= 0) condition += " · PM2.5 " + Math.round(pm25);
        views.setTextViewText(R.id.widget_weather_cond, condition);
        views.setTextViewTextSize(R.id.widget_weather_temp, TypedValue.COMPLEX_UNIT_SP, 18f * scale * vBoost);
        views.setTextViewTextSize(R.id.widget_weather_cond, TypedValue.COMPLEX_UNIT_SP, 9f * scale * vBoost);
        views.setTextViewTextSize(R.id.widget_weather_humidity, TypedValue.COMPLEX_UNIT_SP, 11f * scale * vBoost);

        double lo = cache.optDouble("lo", Double.NaN);
        double hi = cache.optDouble("hi", Double.NaN);
        views.setTextViewText(R.id.widget_weather_range,
                Double.isNaN(lo) || Double.isNaN(hi) ? "--°"
                        : Math.round(lo) + "–" + Math.round(hi) + "°");
        long fetchedAt = cache.optLong("fetchedAt", 0L);
        // vc479：时间文字 → 代码绘制的刷新箭头（零图片资源，APK 体积不增）。
        // 原「更新于 HH:mm」退到无障碍描述，读屏仍能播报；点箭头立即拉一次天气。
        int refreshPx = Math.max(12, Math.round(12f * density * scale));
        String refreshKey = "v570|refresh|" + refreshPx;
        Bitmap refreshBmp = cachedBit(refreshKey);
        if (refreshBmp == null) refreshBmp = putBit(refreshKey,
                refreshGlyph(refreshPx));
        logBit("refresh", refreshBmp);
        views.setImageViewBitmap(R.id.widget_weather_updated, refreshBmp);
        views.setContentDescription(R.id.widget_weather_updated, context.getString(
                R.string.weather_widget_updated,
                new SimpleDateFormat("HH:mm", Locale.US).format(new Date(fetchedAt))));
        // vc483：手动点刷新必须真的去抓，不能被 60 分钟最小间隔挡掉（否则按钮点了没反应）
        Intent manualFetch = new Intent(context, WeatherClockWidgetProvider.class)
                .setAction(ACTION_WEATHER_FETCH)
                .putExtra(EXTRA_FORCE_FETCH, true);
        views.setOnClickPendingIntent(R.id.widget_weather_updated,
                PendingIntent.getBroadcast(context, RC_REFRESH, manualFetch, flags()));
        views.setTextViewTextSize(R.id.widget_weather_range, TypedValue.COMPLEX_UNIT_SP, 10f * scale * vBoost);

        int iconPx = Math.max(16, Math.round(18f * density * scale * vBoost));
        Bitmap iconBmp = cachedBit(bitsKey + "|icon");
        if (iconBmp == null) iconBmp = putBit(bitsKey + "|icon", weatherIcon(code, iconPx, density));
        logBit("icon", iconBmp);
        views.setImageViewBitmap(R.id.widget_weather_icon, iconBmp);
        int chartW = Math.max(60,
                WidgetScaling.px(DESIGN_W * 0.43f * scale, density));
        int chartH = Math.max(24,
                WidgetScaling.px(26f * scale, density));
        Bitmap chart = cachedBit(bitsKey + "|chart");
        if (chart == null) chart = putBit(bitsKey + "|chart",
                chartBitmap(cache.optJSONArray("hourly"), chartW, chartH, density));
        logBit("chart", chart);
        views.setImageViewBitmap(R.id.widget_weather_chart, chart);
        logRaw("full", monthBmp, dayBmp, timeBmp, divBmp, iconBmp, chart, refreshBmp);
        return views;
    }

    /** 缓存里的位图不直接交给 RemoteViews，交付前复制，与海岸票/绿意/秋树一致。 */
    private static Bitmap cachedBit(String key) {
        synchronized (sBitsLock) {
            Bitmap cached = sBits.get(key);
            return cached == null ? null : Bitmap.createBitmap(cached);
        }
    }

    private static Bitmap putBit(String key, Bitmap bitmap) {
        synchronized (sBitsLock) { sBits.put(key, bitmap); }
        return bitmap == null ? null : Bitmap.createBitmap(bitmap);
    }

    private static int[] sizeDp(AppWidgetManager manager, int id, Bundle provided) {
        Bundle o = provided != null ? provided : manager.getAppWidgetOptions(id);
        int w = 320, h = 150;
        if (o != null) {
            w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w);
            h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, h);
        }
        int cw = Math.max(240, w), ch = Math.max(110, h);
        return new int[]{cw, WidgetScaling.correctedHeight(cw, ch)};
    }

    /** 天气卡片渐变中位色（#241D63→#6D3FBE 的中点），作为对比度校正的基准底。 */
    private static final int CARD_REF_COLOR = 0xFF3B2A91;

    /**
     * vc480：与状态栏共用同一套 WCAG 校正，只把基准底从「纯黑」换成卡片中位色。
     *
     * <p>旧实现按固定亮度一刀切（&lt;0.55 就推到 0.75），把纯蓝 #0000FF 推成
     * #B7B7FF——对卡片 5.83:1，远超 3:1 的需要，表现为组件数字发白、与状态栏
     * 不同色。改用 {@link ClockSecondsConfig#adaptColorAgainst} 后只提到刚好达标：
     * 同一条蓝色得到 #8282FF（3.42:1），黄绿端亮度本就够、保持原样。</p>
     */
    private static int readable(int color) {
        return ClockSecondsConfig.adaptColorAgainst(color, CARD_REF_COLOR, 3.0f);
    }

    private static Bitmap textBitmap(Context context, String text, float sizePx,
                                     DesktopClockWidgetProvider.Look look, int maxWidthPx) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        paint.setTextSize(sizePx);
        paint.setTextAlign(Paint.Align.LEFT);
        if (maxWidthPx > 0) {
            float natural = paint.measureText(text);
            if (natural > maxWidthPx) paint.setTextSize(sizePx * maxWidthPx / natural);
        }
        if (look.gradient && look.stops != null && look.stops.length >= 2) {
            TextView dummy = new TextView(context);
            int[] stops = new int[look.stops.length];
            for (int i = 0; i < stops.length; i++) stops[i] = readable(look.stops[i]);
            TextPaint tp = new TextPaint(paint);
            new GradientTextSpan(dummy, text, stops, 0f, look.dir).updateDrawState(tp);
            Shader shader = tp.getShader();
            if (shader != null) paint.setShader(shader);
            else paint.setColor(readable(look.mono != null && look.mono.length > 0
                    ? look.mono[0] : Color.WHITE));
        } else {
            paint.setColor(readable(look.mono != null && look.mono.length > 0
                    ? look.mono[0] : Color.WHITE));
        }
        Paint.FontMetrics fm = paint.getFontMetrics();
        int w = Math.max(2, (int) Math.ceil(paint.measureText(text)) + 8);
        int h = Math.max(2, (int) Math.ceil(fm.descent - fm.ascent) + 2);
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        new Canvas(bitmap).drawText(text, 4f, -fm.ascent + 1f, paint);
        return bitmap;
    }

    private static Bitmap dashedDivider(float density, int heightPx) {
        int h = Math.max(16, heightPx);
        int w = Math.max(2, Math.round(3f * density));
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(0x6BFFFFFF);
        paint.setStrokeWidth(Math.max(1f, 1.2f * density));
        paint.setStyle(Paint.Style.STROKE);
        paint.setPathEffect(new DashPathEffect(
                new float[]{4f * density, 4f * density}, 0f));
        canvas.drawLine(w / 2f, 1f, w / 2f, h - 1f, paint);
        return bitmap;
    }

    /**
     * vc479：刷新箭头（顺时针环形箭头）纯 Canvas/Path 代码绘制，不打包任何图片资源。
     * 12dp 约 36px 的 ARGB_8888 小位图（≈5KB），按尺寸缓存复用；整帧体积仍远低于 1MB 上限。
     */
    private static Bitmap refreshGlyph(int size) {
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(0xE6FFFFFF);
        float cx = size / 2f, cy = size / 2f;
        float r = size * 0.33f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1.4f, size * 0.13f));
        paint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawArc(new RectF(cx - r, cy - r, cx + r, cy + r), -55f, 290f, false, paint);
        // 箭头贴在圆弧末端（235°），沿顺时针切线方向，缺口留在正上方
        double end = Math.toRadians(235.0);
        float ex = cx + (float) (Math.cos(end) * r);
        float ey = cy + (float) (Math.sin(end) * r);
        float dx = (float) -Math.sin(end), dy = (float) Math.cos(end);
        float head = Math.max(2.6f, size * 0.30f);
        float bx = ex - dx * head, by = ey - dy * head;
        float nx = -dy, ny = dx;
        float halfW = head * 0.60f;
        Path tri = new Path();
        tri.moveTo(ex + dx * head * 0.30f, ey + dy * head * 0.30f);
        tri.lineTo(bx + nx * halfW, by + ny * halfW);
        tri.lineTo(bx - nx * halfW, by - ny * halfW);
        tri.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setStrokeCap(Paint.Cap.BUTT);
        canvas.drawPath(tri, paint);
        return bitmap;
    }

    private static Bitmap weatherIcon(int code, int size, float density) {
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bitmap);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float cx = size * 0.46f, cy = size * 0.5f, r = size * 0.17f;
        // vc481：形态判定收敛到 WeatherFetcher.iconKind（纯函数、有单测），避免与文字映射口径分叉。
        final int kind = WeatherCodes.iconKind(code);
        // vc481：只在图标位图重建时打一行（weatherIcon 仅在缓存未命中时调用），便于核对形态。
        if (BuildConfig.ENABLE_DIAGNOSTICS) {
            wlog("SIC-WIDGET-ICON code=" + code + " kind=" + kind
                    + " label=" + WeatherCodes.label(code));
        }
        boolean rain = kind == WeatherCodes.ICON_RAIN;
        boolean snow = kind == WeatherCodes.ICON_SNOW;
        boolean storm = kind == WeatherCodes.ICON_STORM;
        boolean partly = kind == WeatherCodes.ICON_PARTLY_CLOUD;
        boolean cloud = kind != WeatherCodes.ICON_SUN;
        // vc487：少云必须先画太阳再叠云，不能因为 iconKind 改了就退化成纯云。
        if (!cloud || partly) {
            float sx = partly ? size * 0.28f : cx;
            float sy = partly ? size * 0.31f : cy;
            float sr = partly ? size * 0.12f : r;
            p.setColor(0xFFFFD23F);
            p.setStyle(Paint.Style.FILL);
            c.drawCircle(sx, sy, sr, p);
            p.setStrokeWidth(Math.max(1f, density * 1.3f));
            p.setStyle(Paint.Style.STROKE);
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                float x1 = sx + (float) (Math.cos(a) * sr * 1.35);
                float y1 = sy + (float) (Math.sin(a) * sr * 1.35);
                float x2 = sx + (float) (Math.cos(a) * sr * 1.85);
                float y2 = sy + (float) (Math.sin(a) * sr * 1.85);
                c.drawLine(x1, y1, x2, y2, p);
            }
            if (!cloud) return bitmap;
        }
        p.setColor(0xFFDCD6F5);
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(size * 0.36f, size * 0.56f, size * 0.17f, p);
        c.drawCircle(size * 0.58f, size * 0.48f, size * 0.22f, p);
        c.drawCircle(size * 0.76f, size * 0.58f, size * 0.15f, p);
        c.drawRect(size * 0.33f, size * 0.55f, size * 0.76f, size * 0.73f, p);
        if (rain || snow || storm) {
            // vc482：三种降水改成各自可辨认的形状（仍是纯 Canvas，零图片资源）。
            // 之前三者都是「三条斜线只换颜色」，68px 下根本分不出雪和雨。
            if (storm) {
                // 雷：折线闪电（多边形）
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFFFD23F);
                Path bolt = new Path();
                bolt.moveTo(size * 0.55f, size * 0.72f);
                bolt.lineTo(size * 0.37f, size * 0.86f);
                bolt.lineTo(size * 0.47f, size * 0.86f);
                bolt.lineTo(size * 0.43f, size * 0.98f);
                bolt.lineTo(size * 0.63f, size * 0.82f);
                bolt.lineTo(size * 0.52f, size * 0.82f);
                bolt.close();
                c.drawPath(bolt, p);
            } else if (snow) {
                // 雪：三朵六辐雪花（3 条直径线 = 6 道辐条）
                p.setStyle(Paint.Style.STROKE);
                p.setColor(0xFFFFFFFF);
                p.setStrokeWidth(Math.max(1.2f, size * 0.032f));
                p.setStrokeCap(Paint.Cap.ROUND);
                final float fr = size * 0.075f;
                for (int i = 0; i < 3; i++) {
                    float fx = size * (0.34f + 0.16f * i);
                    float fy = size * 0.85f;
                    for (int k = 0; k < 3; k++) {
                        double a = Math.PI / 3.0 * k + Math.PI / 6.0;
                        float dx = (float) Math.cos(a) * fr;
                        float dy = (float) Math.sin(a) * fr;
                        c.drawLine(fx - dx, fy - dy, fx + dx, fy + dy, p);
                    }
                }
            } else {
                // 雨：三条斜向雨丝（保持原样）
                p.setStyle(Paint.Style.STROKE);
                p.setColor(0xFF7FD3FF);
                p.setStrokeWidth(Math.max(1.5f, density * 1.8f));
                p.setStrokeCap(Paint.Cap.ROUND);
                for (int i = 0; i < 3; i++) {
                    float x = size * (0.34f + 0.16f * i);
                    c.drawLine(x, size * 0.78f, x - size * 0.04f, size * 0.92f, p);
                }
            }
        }
        return bitmap;
    }

    private static Bitmap chartBitmap(JSONArray hourly, int w, int h, float density) {
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bitmap);
        if (hourly == null || hourly.length() < 2) return bitmap;
        int n = hourly.length();
        float[] v = new float[n];
        float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            v[i] = (float) hourly.optDouble(i, 0.0);
            if (v[i] < lo) lo = v[i];
            if (v[i] > hi) hi = v[i];
        }
        if (hi - lo < 1f) hi = lo + 1f;
        float pad = h * 0.14f;
        float usable = h - pad * 2f;
        float[] xs = new float[n], ys = new float[n];
        for (int i = 0; i < n; i++) {
            xs[i] = (w - 2f) * i / (n - 1) + 1f;
            ys[i] = pad + (hi - v[i]) / (hi - lo) * usable;
        }
        Path area = new Path();
        area.moveTo(xs[0], h);
        area.lineTo(xs[0], ys[0]);
        for (int i = 1; i < n; i++) area.lineTo(xs[i], ys[i]);
        area.lineTo(xs[n - 1], h);
        area.close();
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setStyle(Paint.Style.FILL);
        fill.setShader(new LinearGradient(0f, 0f, 0f, h, 0x663CE6A8, 0x003CE6A8, Shader.TileMode.CLAMP));
        c.drawPath(area, fill);
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setColor(0xFF3CE6A8);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(Math.max(1.5f, 2f * density));
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        Path path = new Path();
        path.moveTo(xs[0], ys[0]);
        for (int i = 1; i < n; i++) path.lineTo(xs[i], ys[i]);
        c.drawPath(path, line);
        return bitmap;
    }

    /** ICU 农历；没有结果时返回空串，不让组件因地区库差异崩溃。 */
    private static String lunarText(long now) {
        try {
            android.icu.util.ChineseCalendar cal = new android.icu.util.ChineseCalendar();
            cal.setTimeInMillis(now);
            int month = cal.get(android.icu.util.ChineseCalendar.MONTH);
            int day = cal.get(android.icu.util.ChineseCalendar.DAY_OF_MONTH);
            boolean leap = cal.get(android.icu.util.ChineseCalendar.IS_LEAP_MONTH) != 0;
            if (month < 0 || month > 11 || day < 1 || day > 30) return "";
            return (leap ? "闰" : "") + LUNAR_MONTHS[month] + "月" + LUNAR_DAYS[day - 1];
        } catch (Throwable ignored) {
            return "";
        }
    }
}
