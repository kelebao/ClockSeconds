package io.github.kelebao.colorosclockseconds.widget;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.util.SizeF;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * vc577: 设备与桌面槽位参数采集（跨机型排版排查用）。
 * vc581: 增强原始数据——不再只取 4 个固定 key，改为 dump 全部 Bundle 键值，
 * 并补读 OPTION_APPWIDGET_SIZES（launcher 上报的完整尺寸列表）、
 * AppWidgetProviderInfo 的 min/targetCell/resizeMode、launcher 包名、
 * getRealMetrics/getCurrentWindowMetrics，用来交叉验证「上报槽位」是否可信。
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
        /** vc581: 全部 options 原始键值（每行 key=value），用于核对上报是否可信。 */
        public final String optionDump;
        /** vc581: OPTION_APPWIDGET_SIZES 上报的尺寸列表（如 "349x108,651x201"），无则空串。 */
        public final String sizesDump;
        /** vc581: AppWidgetProviderInfo 的 minWidth/minHeight（组件声明的最小值）。 */
        public final int infoMinWidthDp;
        public final int infoMinHeightDp;
        /** vc581: resizeMode / targetCellWidth / targetCellHeight。 */
        public final int resizeMode;
        public final int targetCellWidth;
        public final int targetCellHeight;

        WidgetRow(String name, int id, int minWidthDp, int minHeightDp,
                  int maxWidthDp, int maxHeightDp,
                  float scale, float boost, float verticalScale, float[] design,
                  String optionDump, String sizesDump,
                  int infoMinWidthDp, int infoMinHeightDp,
                  int resizeMode, int targetCellWidth, int targetCellHeight) {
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
            this.optionDump = optionDump;
            this.sizesDump = sizesDump;
            this.infoMinWidthDp = infoMinWidthDp;
            this.infoMinHeightDp = infoMinHeightDp;
            this.resizeMode = resizeMode;
            this.targetCellWidth = targetCellWidth;
            this.targetCellHeight = targetCellHeight;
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

    /** vc581: 把 Bundle 全部键值按 key 排序输出，便于发现 launcher 私有的额外 key。 */
    public static String dumpBundle(Bundle options) {
        if (options == null) return "(null options)";
        StringBuilder sb = new StringBuilder();
        List<String> keys = new ArrayList<>();
        for (String key : options.keySet()) keys.add(key);
        Collections.sort(keys);
        for (String key : keys) {
            Object v;
            try { v = options.get(key); } catch (Throwable t) { v = "<get failed>"; }
            String text = String.valueOf(v);
            if (text.length() > 160) text = text.substring(0, 160) + "...(len=" + text.length() + ")";
            sb.append(key).append('=').append(text).append('\n');
        }
        return sb.toString();
    }

    /** vc581: 把 OPTION_APPWIDGET_SIZES 的 SizeF 列表格式化成 "宽x高,宽x高"。 */
    public static String formatSizes(List<SizeF> sizes) {
        if (sizes == null || sizes.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (SizeF s : sizes) {
            if (s == null) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(Math.round(s.getWidth())).append('x').append(Math.round(s.getHeight()));
        }
        return sb.toString();
    }

    /** vc581: 从原始 dump 中挑出关键槽位行（纯字符串处理，便于单测）。 */
    public static String filterSlotLines(String dump) {
        if (dump == null || dump.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (String line : dump.split("\n")) {
            String t = line.trim();
            if (t.startsWith("appWidget") || t.startsWith("OPTION_")
                    || t.contains("SIZE") || t.contains("size")) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(t);
            }
        }
        return sb.toString();
    }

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
                String sizesDump = "";
                if (options != null) {
                    minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
                    minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0);
                    maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0);
                    maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
                    // vc581: API 31+ 的官方完整尺寸列表，比 MIN/MAX 更能反映 launcher 真实布局。
                    if (Build.VERSION.SDK_INT >= 31) {
                        try {
                            List<SizeF> sizes = options.getParcelableArrayList(
                                    AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF.class);
                            sizesDump = formatSizes(sizes);
                        } catch (Throwable ignored) {
                            sizesDump = "<sizes read failed>";
                        }
                    } else {
                        sizesDump = "<API<31 unsupported>";
                    }
                }
                int infoMinW = 0, infoMinH = 0, resizeMode = 0, cellW = 0, cellH = 0;
                try {
                    AppWidgetProviderInfo info = manager.getAppWidgetInfo(id);
                    if (info != null) {
                        infoMinW = info.minWidth;
                        infoMinH = info.minHeight;
                        resizeMode = info.resizeMode;
                        if (Build.VERSION.SDK_INT >= 31) {
                            cellW = info.targetCellWidth;
                            cellH = info.targetCellHeight;
                        }
                    }
                } catch (Throwable ignored) {
                }
                float scale = WidgetScaling.uniform(minW, minH, design[0], design[1]);
                float boost = WidgetScaling.verticalBoost(minW, minH, design[0], design[1]);
                out.add(new WidgetRow(LABELS[p], id, minW, minH, maxW, maxH,
                        scale, boost, scale * boost, design,
                        dumpBundle(options), sizesDump,
                        infoMinW, infoMinH, resizeMode, cellW, cellH));
            }
        }
        return out;
    }

    /** vc581: 找到当前默认桌面（launcher）的包名与版本。 */
    public static String launcherInfo(Context context) {
        try {
            PackageManager pm = context.getPackageManager();
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo ri = pm.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
            if (ri == null || ri.activityInfo == null) return "(unavailable)";
            String pkg = ri.activityInfo.packageName;
            String ver = "(unknown)";
            try { ver = pm.getPackageInfo(pkg, 0).versionName; } catch (Throwable ignored) {}
            return pkg + "  " + ver;
        } catch (Throwable t) {
            return "(failed: " + t.getMessage() + ")";
        }
    }

    /** 屏幕与字体的关键参数。 */
    public static String deviceInfo(Context context) {
        StringBuilder sb = new StringBuilder();
        try {
            DisplayMetrics dm = context.getResources().getDisplayMetrics();
            sb.append("屏幕 ").append(dm.widthPixels).append("×").append(dm.heightPixels)
                    .append("px  密度 ").append(String.format(Locale.US, "%.2f", dm.density))
                    .append(" (").append(dm.densityDpi).append("dpi)");
            sb.append("\n  xdpi=").append(String.format(Locale.US, "%.1f", dm.xdpi))
                    .append(" ydpi=").append(String.format(Locale.US, "%.1f", dm.ydpi))
                    .append(" scaledDensity=").append(String.format(Locale.US, "%.2f", dm.scaledDensity));
        } catch (Throwable t) {
            sb.append("屏幕参数读取失败：").append(t.getMessage());
        }
        // vc581: realMetrics 含状态栏/导航栏之外的真实物理像素，与上面 current 口径对照。
        try {
            DisplayMetrics real = new DisplayMetrics();
            android.view.WindowManager wm =
                    (android.view.WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Rect bounds = wm.getCurrentWindowMetrics().getBounds();
                sb.append("\n  当前窗口 ").append(bounds.width()).append("×").append(bounds.height())
                        .append("px（getCurrentWindowMetrics）");
            } else {
                wm.getDefaultDisplay().getRealMetrics(real);
                sb.append("\n  真实屏幕 ").append(real.widthPixels).append("×").append(real.heightPixels)
                        .append("px（getRealMetrics）");
            }
        } catch (Throwable ignored) {
        }
        try {
            Configuration cfg = context.getResources().getConfiguration();
            boolean dark = (cfg.uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
            sb.append("\n主题 ").append(dark ? "深色" : "浅色")
                    .append("  语言 ").append(Locale.getDefault().getLanguage())
                    .append("  字体缩放 ").append(String.format(Locale.US, "%.2f",
                            context.getResources().getConfiguration().fontScale));
        } catch (Throwable ignored) {
        }
        try {
            sb.append("\n机型 ").append(Build.MANUFACTURER).append('/').append(Build.MODEL)
                    .append('/').append(Build.DEVICE).append("  SDK ").append(Build.VERSION.SDK_INT);
            sb.append("\n桌面 ").append(launcherInfo(context));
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
        sb.append("  上报槽位 ").append(r.minWidthDp).append("×").append(r.minHeightDp)
                .append("dp  比例 ").append(String.format(Locale.US, "%.2f", r.aspect()));
        if (r.maxWidthDp > 0 || r.maxHeightDp > 0) {
            sb.append("  上限 ").append(r.maxWidthDp).append("×").append(r.maxHeightDp).append("dp");
        }
        sb.append("\n  声明最小 ").append(r.infoMinWidthDp).append("×").append(r.infoMinHeightDp)
                .append("dp  resizeMode=").append(r.resizeMode)
                .append("  targetCell=").append(r.targetCellWidth).append('x').append(r.targetCellHeight);
        if (r.sizesDump != null && !r.sizesDump.isEmpty()) {
            sb.append("\n  官方尺寸列表(SIZES) ").append(r.sizesDump);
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
        String slot = filterSlotLines(r.optionDump);
        if (!slot.isEmpty()) {
            sb.append("\n  原始槽位键值:\n    ").append(slot.replace("\n", "\n    "));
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
                o.put("sizesDump", r.sizesDump);
                o.put("optionDump", r.optionDump);
                o.put("infoMinWidthDp", r.infoMinWidthDp);
                o.put("infoMinHeightDp", r.infoMinHeightDp);
                o.put("resizeMode", r.resizeMode);
                o.put("targetCellWidth", r.targetCellWidth);
                o.put("targetCellHeight", r.targetCellHeight);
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
