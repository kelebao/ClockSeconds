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
import android.graphics.Shader;
import android.graphics.Typeface;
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
import io.github.kelebao.colorosclockseconds.settings.ModuleSettingsActivity;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 桌面时钟小组件：默认关闭；开启后由 {@link DesktopClockWidgetService} 每秒刷新逐位颜色。 */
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
    private static final String ACTION_PINNED = "io.github.kelebao.colorosclockseconds.widget.WIDGET_PINNED";
    private static final String ACTION_TICK = "io.github.kelebao.colorosclockseconds.widget.TICK";
    private static final int ALARM_REQUEST_CODE = 1002;
    private static final String KEY_LAST_HMS = "last_hms";
    private static final String KEY_FLIP_IDXS = "flip_idxs";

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
        applyTime(context, views, manager, id);
        manager.updateAppWidget(id, views);
    }

    /**
     * vc394：逐位翻滚 + 渐变形式跟随状态栏。
     * 老实现六个数字共用一个 flip index，任何一位变化都会把其余五位也 setDisplayedChild，
     * 于是每整秒「整块跳一下」。现在每位独立记住自己的 displayed child，只有值真的变的位才翻。
     * 渐变同理：状态栏用 GradientTextSpan（含 10..25 特效方向）画整串时间，RemoteViews
     * 不能挂自定义 shader，所以这里用同一套 GradientTextSpan 把整串渲染到位图，再按字符裁开，
     * 每颗数字 ImageView 拿自己的那一小块——方向 / 波浪切割 / 低多边形等特效与状态栏一致。
     */
    private static void applyTime(Context context, RemoteViews views, AppWidgetManager manager, int id) {
        // vc396: 与状态栏时钟严格同秒——状态栏用系统时间，网络时间偏移只作用于浮窗预览；
        // 组件若再叠加偏移会出现「组件慢一秒」（本机实测 net_offset=-691ms）。
        long now = System.currentTimeMillis();
        String hms = new SimpleDateFormat("HHmmss", Locale.US).format(new Date(now));
        if (hms.length() < 6) hms = "000000";
        float digitSp = digitTextSize(manager, id);
        Look look = buildLook(context);
        Glyphs glyphs = renderGlyphs(context, hms, digitSp, look, digitSlotPx(manager, id));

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
        views.setImageViewBitmap(R.id.widget_date, renderDateBitmap(context,
                new SimpleDateFormat("M月d日 EEEE", Locale.getDefault()).format(new Date(now)), look));
    }

    /** 渲染参数：渐变端点与方向严格照模块侧解析，避免组件与状态栏各算一套。 */
    private static final class Look {
        boolean gradient;
        int[] stops;
        int dir;
        int[] mono;
    }

    private static Look buildLook(Context context) {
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

    /** 整串渐变位图按字符裁片：6 颗数字 + 2 个冒号。 */
    private static final class Glyphs {
        Bitmap[] digits = new Bitmap[6];
        Bitmap[] colons = new Bitmap[2];
    }

    private static Glyphs renderGlyphs(Context context, String hms, float digitSp, Look look, float slotPx) {
        Glyphs out = new Glyphs();
        try {
            float density = context.getResources().getDisplayMetrics().density;
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            paint.setTextSize(Math.max(10f, digitSp * density));
            paint.setTextAlign(Paint.Align.LEFT);
            // vc395: 按自然字宽算横向拉伸，让每颗数字基本占满自己的格子；纵向不动，避免字形失真。
            float natural = 0f;
            for (char d : "0123456789".toCharArray()) natural = Math.max(natural, paint.measureText(String.valueOf(d)));
            // vc395b: 六位数字统一成同一格宽（每格等宽、冒号按比例），避免 1 这类窄字形两侧留空；
            // 每格宽度由「组件可用宽度 / (6 + 2×冒号比例)」算出，末位不再被上一版撑出组件右边界。
            int digitW = Math.max(24, Math.round(slotPx * 0.96f));
            int colonW = Math.max(12, Math.round(slotPx * 0.42f));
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
    private static Bitmap renderDateBitmap(Context context, String date, Look look) {
        float density = context.getResources().getDisplayMetrics().density;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        p.setTextSize(20f * density);
        p.setTextAlign(Paint.Align.LEFT);
        FontMetrics fm = p.getFontMetrics();
        float baseline = -fm.ascent;
        int h = (int) Math.ceil(fm.descent - fm.ascent) + 6;
        int w = (int) Math.ceil(p.measureText(date)) + 8;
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
        if (src == null || src.getWidth() >= targetW) return src;
        Bitmap out = Bitmap.createBitmap(targetW, h, Bitmap.Config.ARGB_8888);
        new Canvas(out).drawBitmap(src, (targetW - src.getWidth()) / 2f, 0f, null);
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

    /** 根据 Launcher 给的组件尺寸把数字放大到尽量占满可用区域。 */
    private static float digitTextSize(AppWidgetManager manager, int id) {
        int minW = 250, minH = 90, maxW = 0, maxH = 0;
        if (manager != null) {
            Bundle options = manager.getAppWidgetOptions(id);
            if (options != null) {
                minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, minW);
                minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, minH);
                maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0);
                maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
            }
        }
        int w = maxW > 0 ? maxW : minW;
        int h = maxH > 0 ? maxH : minH;
        float byWidth = (w - 12f) / 4.9f;
        float byHeight = (h - 22f) / 1.12f;
        return Math.max(40f, Math.min(96f, Math.min(byWidth, byHeight)));
    }


    /** vc395: 每颗数字可用宽度（px），用于把字形横向撑满格子。 */
    private static float digitSlotPx(AppWidgetManager manager, int id) {
        int minW = 300, maxW = 0;
        if (manager != null) {
            Bundle options = manager.getAppWidgetOptions(id);
            if (options != null) {
                minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, minW);
                maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0);
            }
        }
        float wdp = maxW > 0 ? maxW : minW;
        float density = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_DIP, 1f, android.content.res.Resources.getSystem().getDisplayMetrics());
        // 6 位数字 + 两个冒号（每颗冒号按 0.42 格宽），全部用同一格宽铺满组件可用宽度。
        float usable = Math.max(120f, wdp - 12f) * density;
        return Math.max(24f * density, usable / (6f + 2f * 0.42f));
    }

}