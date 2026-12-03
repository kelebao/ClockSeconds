package io.github.kelebao.colorosclockseconds.widget;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.DisplayMetrics;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * vc577: 设备与桌面槽位参数采集（跨机型排版排查用）。
 *
 * <p>排版问题的根因是「桌面给每个组件的槽位尺寸」与「组件设计画布比例」不匹配。
 * 截图只能反推，这里直接读 AppWidgetManager 下发的 OPTION_APPWIDGET_MIN_*，
 * 拿到每个组件在本机的真实槽位，再算出缩放系数，避免靠猜。</p>
 */
public final class DeviceLayoutReport {

    /** 一个组件在本机的槽位与由此推导出的缩放结果。 */
    public static final class WidgetRow {
        public final String name;
        public final int id;
        public final int minWidthDp;
        public final int minHeightDp;
        public final int maxWidthDp;
        public final int maxHeightDp;
        public final float scale;
        public final float boost;
        public final float verticalScale;
        /** 该组件的设计画布尺寸（宽、高），与各 Provider 内常量一致。 */
        public final float[] design;

        WidgetRow(String name, int id, int minWidthDp, int minHeightDp,
                  int maxWidthDp, int maxHeightDp,
                  float scale, float boost, float verticalScale, float[] design) {
            this.name = name;
            this.id = id;
            this.minWidthDp = minWidthDp;
            this.minHeightDp = minHeightDp;
            this.maxWidthDp = maxWidthDp;
            this.maxHeightDp = maxHeightDp;
            this.scale = scale;
            this.boost = boost;
            this.verticalScale = verticalScale;
            this.design = design;
        }

        /** 槽位纵横比（宽/高）。 */
        public float aspect() {
            if (minHeightDp <= 0) return 0f;
            return minWidthDp / (float) minHeightDp;
        }

        /** 缩放后的实际绘制高度（设计高 × 纵向比例），用来发现「内容画不满卡片」。 */
        public float drawnHeight() {
            return design[1] * verticalScale;
        }

        /** 缩放后的实际绘制宽度（设计宽 × 横向比例）。 */
        public float drawnWidth() {
            return design[0] * scale;
        }
    }

    private DeviceLayoutReport() {
    }

    /** 各组件的设计画布尺寸（与各 Provider 内的常量保持一致）。 */
    public static float[] designOf(String providerClass) {
        if (CoastTicketWidgetProvider.class.getName().equals(providerClass)) {
            return new float[]{724f, 295f};
        }
        if (LimeWeatherClockWidgetProvider.class.getName().equals(providerClass)) {
            return new float[]{2560f, 1080f};
        }
        if (AutumnTreeClockWidgetProvider.class.getName().equals(providerClass)) {
            return new float[]{2560f, 1340f};
        }
        if (WeatherClockWidgetProvider.class.getName().equals(providerClass)) {
            return new float[]{320f, 150f};
        }
        // 桌面数字时钟
        return new float[]{250f, 90f};
    }

    private static final String[] PROVIDERS = {
            DesktopClockWidgetProvider.class.getName(),
            WeatherClockWidgetProvider.class.getName(),
            CoastTicketWidgetProvider.class.getName(),
            LimeWeatherClockWidgetProvider.class.getName(),
            AutumnTreeClockWidgetProvider.class.getName(),
    };

    private static final String[] LABELS = {
            "桌面数字时钟", "天气时钟", "海岸票", "绿意天气时钟", "秋树时钟",
    };

    /** 采集全部已添加组件的槽位信息。 */
    public static List<WidgetRow> collect(Context context) {
        List<WidgetRow> out = new ArrayList<>();
        if (context == null) return out;
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        if (manager == null) return out;
        for (int p = 0; p < PROVIDERS.length; p++) {
            float[] design = designOf(PROVIDERS[p]);
            int[] ids;
            try {
                ids = manager.getAppWidgetIds(new ComponentName(context, PROVIDERS[p]));
            } catch (Throwable t) {
                continue;
            }
            if (ids == null || ids.length == 0) continue;
            for (int id : ids) {
                Bundle options = null;
                try {
                    options = manager.getAppWidgetOptions(id);
                } catch (Throwable ignored) {
                }
                int minW = 0, minH = 0, maxW = 0, maxH = 0;
                if (options != null) {
                    minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
                    minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0);
                    maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0);
                    maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
                }
                float scale = WidgetScaling.uniform(minW, minH, design[0], design[1]);
                float boost = WidgetScaling.verticalBoost(minW, minH, design[0], design[1]);
                out.add(new WidgetRow(LABELS[p], id, minW, minH, maxW, maxH,
                        scale, boost, scale * boost, design));
            }
        }
        return out;
    }

    /** 屏幕与字体的关键参数。 */
    public static String deviceInfo(Context context) {
        StringBuilder sb = new StringBuilder();
        try {
            DisplayMetrics dm = context.getResources().getDisplayMetrics();
            sb.append("屏幕 ").append(dm.widthPixels).append("×").append(dm.heightPixels)
                    .append("px  密度 ").append(String.format(Locale.US, "%.2f", dm.density))
                    .append(" (").append(dm.densityDpi).append("dpi)");
        } catch (Throwable t) {
            sb.append("屏幕参数读取失败：").append(t.getMessage());
        }
        try {
            Configuration cfg = context.getResources().getConfiguration();
            boolean dark = (cfg.uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
            sb.append("\n主题 ").append(dark ? "深色" : "浅色")
                    .append("  语言 ").append(Locale.getDefault().getLanguage());
        } catch (Throwable ignored) {
        }
        try {
            sb.append("\n字体「00:00:00」实测宽 ").append(measureFontWidth()).append("px（100px 字号）");
        } catch (Throwable ignored) {
        }
        return sb.toString();
    }

    /** 字体实测宽度：与 WidgetTextFit.fontSignature 同口径（100px 字号下的测量）。 */
    public static int measureFontWidth() {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        p.setTextSize(100f);
        return Math.round(p.measureText("00:00:00"));
    }

    /** 单个组件的可读摘要。 */
    public static String describe(WidgetRow r) {
        StringBuilder sb = new StringBuilder();
        sb.append(r.name).append(" #").append(r.id).append("\n");
        sb.append("  槽位 ").append(r.minWidthDp).append("×").append(r.minHeightDp)
                .append("dp  比例 ").append(String.format(Locale.US, "%.2f", r.aspect()));
        if (r.maxWidthDp > 0 || r.maxHeightDp > 0) {
            sb.append("  上限 ").append(r.maxWidthDp).append("×").append(r.maxHeightDp).append("dp");
        }
        sb.append("\n  缩放 sx=").append(String.format(Locale.US, "%.3f", r.scale))
                .append("  boost=").append(String.format(Locale.US, "%.2f", r.boost))
                .append("  sy=").append(String.format(Locale.US, "%.3f", r.verticalScale));
        sb.append("\n  绘制尺寸 ").append(Math.round(r.drawnWidth()))
                .append("×").append(Math.round(r.drawnHeight())).append("dp");
        float slack = r.minHeightDp - r.drawnHeight();
        if (Math.abs(slack) > 1f) {
            sb.append(slack > 0
                    ? "  纵向留白 " + Math.round(slack) + "dp"
                    : "  纵向超出 " + Math.round(-slack) + "dp");
        }
        return sb.toString();
    }

    /** 汇总成诊断 JSON：设备参数 + 每个组件的槽位与缩放。 */
    public static String toJson(Context context) {
        org.json.JSONObject root = new org.json.JSONObject();
        try {
            root.put("device", deviceInfo(context));
        } catch (Throwable ignored) {
        }
        StringBuilder text = new StringBuilder();
        try {
            org.json.JSONArray arr = new org.json.JSONArray();
            for (WidgetRow r : collect(context)) {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("name", r.name);
                o.put("id", r.id);
                o.put("minWidthDp", r.minWidthDp);
                o.put("minHeightDp", r.minHeightDp);
                o.put("maxWidthDp", r.maxWidthDp);
                o.put("maxHeightDp", r.maxHeightDp);
                o.put("scale", r.scale);
                o.put("boost", r.boost);
                o.put("verticalScale", r.verticalScale);
                o.put("aspect", r.aspect());
                o.put("designWidth", r.design[0]);
                o.put("designHeight", r.design[1]);
                o.put("drawnWidthDp", r.drawnWidth());
                o.put("drawnHeightDp", r.drawnHeight());
                arr.put(o);
                text.append(describe(r)).append("\n");
            }
            root.put("widgetLayouts", arr);
        } catch (Throwable ignored) {
        }
        try {
            root.put("widgets", text.toString());
        } catch (Throwable ignored) {
        }
        return root.toString();
    }
}
