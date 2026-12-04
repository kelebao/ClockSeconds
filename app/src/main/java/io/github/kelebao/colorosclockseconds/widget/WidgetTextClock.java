package io.github.kelebao.colorosclockseconds.widget;

import android.content.Context;
import android.graphics.Color;
import android.util.TypedValue;
import android.widget.RemoteViews;

import io.github.kelebao.colorosclockseconds.ClockSecondsConfig;

/** vc582: 桌面自走时钟时间层——纯色 TextClock，App 不再每秒推送位图。 */
public final class WidgetTextClock {
    private WidgetTextClock() {}

    public static final String FORMAT_24 = "HH:mm:ss";
    public static final String FORMAT_12 = "h:mm:ss a";
    /** vc584: 秋树小时位只显示小时。 */
    public static final String FORMAT_HOUR_24 = "HH";
    public static final String FORMAT_HOUR_12 = "hh";
    /** vc584: 秋树分钟位只显示分钟。 */
    public static final String FORMAT_MINUTE_24 = "mm";
    public static final String FORMAT_MINUTE_12 = "mm";

    /** vc584: 字号单位口径。 */
    public enum Mode {
        /** 排印字号：按 sp 交给系统字体缩放。 */
        TYPOGRAPHIC,
        /** 设计像素字号：按槽位像素算出的值，直接用 px 不再被缩放。 */
        DESIGN_PX
    }

    /** 供单测锁定的单位口径。 */
    public static int unitOf(Mode mode) {
        return mode == Mode.DESIGN_PX
                ? TypedValue.COMPLEX_UNIT_PX
                : TypedValue.COMPLEX_UNIT_SP;
    }

    /** vc583: 排印字号用 sp，跟随系统字体缩放。 */
    public static void apply(RemoteViews views, int id, float sizeSp, int color) {
        applyInternal(views, id, TypedValue.COMPLEX_UNIT_SP, sizeSp, color);
    }

    /** vc584: 按槽位像素算出的设计字号必须用 px，避免被系统字体缩放二次缩小。 */
    public static void applyPx(RemoteViews views, int id, float sizePx, int color) {
        applyInternal(views, id, TypedValue.COMPLEX_UNIT_PX, sizePx, color);
    }

    /** vc584: 按槽位像素算出的设计字号用 px，并单独指定 24/12 小时制格式。 */
    public static void applyPx(RemoteViews views, int id, float sizePx, int color,
                                String format24, String format12) {
        applyInternal(views, id, TypedValue.COMPLEX_UNIT_PX, sizePx, color, format24, format12);
    }

    private static void applyInternal(RemoteViews views, int id, int unit, float size, int color) {
        applyInternal(views, id, unit, size, color, FORMAT_24, FORMAT_12);
    }

    /** vc584: 部分组件要单独显示小时/分钟，必须允许覆盖默认的完整时间格式。 */
    private static void applyInternal(RemoteViews views, int id, int unit, float size, int color,
                                      String format24, String format12) {
        if (views == null) return;
        views.setCharSequence(id, "setFormat24Hour", format24);
        views.setCharSequence(id, "setFormat12Hour", format12);
        views.setTextColor(id, color);
        views.setTextViewTextSize(id, unit, Math.max(6f, size));
    }

    /** 取整串时间的一种纯色：单色配置取主色，渐变取中点，再按卡片底色做对比度校正。 */
    public static int solidColor(Context context, int background) {
        int raw = Color.WHITE;
        try {
            DesktopClockWidgetProvider.Look look = DesktopClockWidgetProvider.buildLook(context);
            if (look.gradient && look.stops != null && look.stops.length > 0) {
                raw = look.stops[look.stops.length / 2];
            } else if (look.mono != null && look.mono.length > 0) {
                raw = look.mono[0];
            }
        } catch (Throwable ignored) {}
        return ClockSecondsConfig.adaptColorAgainst(raw, background, 3.0f);
    }

    /** 按设计稿实测字宽把字号缩到最大宽度内，返回可用字号。 */
    public static float fitSize(Context context, float designSize, String probe, float maxWidthPx) {
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        p.setTextSize(designSize);
        return designSize * WidgetTextFit.shrinkFactor(p.measureText(probe), maxWidthPx, WidgetTextFit.MIN_FACTOR);
    }
}
