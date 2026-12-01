package io.github.kelebao.colorosclockseconds.widget;

/**
 * WMO weather_code 的纯映射（vc481）。
 *
 * <p>从 {@link WeatherFetcher} 抽出来：那边有 {@code new Handler(Looper.getMainLooper())}
 * 这类静态初始化，JVM 单测一加载就 ExceptionInInitializerError；而天气码→图标/文案
 * 本身是纯函数，独立成类后可直接单测。WeatherFetcher 保留同名入口转调这里。</p>
 */
public final class WeatherCodes {

    /** 组件天气图标形态。 */
    public static final int ICON_SUN = 0;
    public static final int ICON_CLOUD = 1;
    public static final int ICON_RAIN = 2;
    public static final int ICON_SNOW = 3;
    public static final int ICON_STORM = 4;
    /** vc485：少云（code 1）——太阳被一小片云遮住一角，与晴/多云区分。 */
    public static final int ICON_PARTLY_CLOUD = 5;
    /** vc516：夜间晴天/少云分别用月亮、月亮+云，与白天太阳/太阳+云对应。 */
    public static final int ICON_MOON = 6;
    public static final int ICON_PARTLY_CLOUD_NIGHT = 7;

    private WeatherCodes() {}

    /**
     * WMO weather_code → 图标形态。
     *
     * <p>vc481 修复：85/86（阵雪）原先既不在 snow 也不在 cloud 分支，组件会把它
     * 画成太阳、文字显示「未知」。现在补齐阵雪，图标与文案共用同一份判定。</p>
     */
    public static int iconKind(int code) {
        if (code == 1) return ICON_PARTLY_CLOUD;
        final boolean rain = (code >= 51 && code <= 67) || (code >= 80 && code <= 82);
        final boolean snow = (code >= 71 && code <= 77) || code == 85 || code == 86;
        final boolean storm = code >= 95 && code <= 99;
        final boolean cloud = code == 2 || code == 3 || code == 45 || code == 48
                || rain || snow || storm;
        if (!cloud) return ICON_SUN;
        if (storm) return ICON_STORM;
        if (snow) return ICON_SNOW;
        if (rain) return ICON_RAIN;
        return ICON_CLOUD;
    }

    /** vc516：小时行昼夜判定（沿用海岸票口径，可在设置外独立单测）。 */
    public static boolean isNightHour(int hour) {
        return hour < 6 || hour >= 18;
    }

    /** vc516：把“某小时的天气码 + 小时”映射成组件图标形态。 */
    public static int hourlyIconKind(int code, int hour) {
        int kind = iconKind(code);
        if (!isNightHour(hour)) return kind;
        if (kind == ICON_SUN) return ICON_MOON;
        if (kind == ICON_PARTLY_CLOUD) return ICON_PARTLY_CLOUD_NIGHT;
        return kind;
    }

    /** WMO weather_code → 中文短标签。 */
    public static String label(int code) {
        if (code == 0) return "晴";
        if (code == 1) return "少云";
        if (code == 2) return "多云";
        if (code == 3) return "阴";
        if (code == 45 || code == 48) return "雾";
        if (code >= 51 && code <= 57) return "毛毛雨";
        if (code >= 61 && code <= 67) return "雨";
        if (code >= 71 && code <= 77) return "雪";
        if (code >= 80 && code <= 82) return "阵雨";
        if (code == 85 || code == 86) return "阵雪";
        if (code >= 95 && code <= 99) return "雷阵雨";
        return "未知";
    }
}
