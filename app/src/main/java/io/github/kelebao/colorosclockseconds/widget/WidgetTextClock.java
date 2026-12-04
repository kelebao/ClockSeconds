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

    /** vc583: sizeSp 必须是 sp；px 场景请先走 {@link #pxToSp(float, float)}。 */
    public static void apply(RemoteViews views, int id, float sizeSp, int color) {
        if (views == null) return;
        views.setCharSequence(id, "setFormat24Hour", FORMAT_24);
        views.setCharSequence(id, "setFormat12Hour", FORMAT_12);
        views.setTextColor(id, color);
        views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, Math.max(6f, sizeSp));
    }

    /** vc583: 设计像素转 sp，fontScale=1 时尺寸不变，0.85 时自然缩到 85%。 */
    public static float pxToSp(float px, float density) {
        float d = density > 0f && Float.isFinite(density) ? density : 1f;
        return px / d;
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
