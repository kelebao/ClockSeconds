package io.github.kelebao.colorosclockseconds;

/**
 * vc806: single source of truth for lunar month/day labels.
 * Conversion stays in android.icu.util.ChineseCalendar; this class stores only text.
 */
public final class LunarText {
    public static final String[] MONTHS_FULL = {
            "正月", "二月", "三月", "四月", "五月", "六月",
            "七月", "八月", "九月", "十月", "冬月", "腊月"
    };
    public static final String[] MONTHS_SHORT = {
            "正", "二", "三", "四", "五", "六",
            "七", "八", "九", "十", "冬", "腊"
    };
    /** Weather widgets intentionally use 十一月/十二月 instead of 冬月/腊月. */
    public static final String[] MONTHS_WEATHER = {
            "正", "二", "三", "四", "五", "六",
            "七", "八", "九", "十", "十一", "十二"
    };
    public static final String[] DAYS = {
            "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
            "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
            "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十"
    };

    private LunarText() {}

    public static String monthFull(int month) {
        return month >= 1 && month <= 12 ? MONTHS_FULL[month - 1] : "";
    }

    public static String monthShort(int month) {
        return month >= 1 && month <= 12 ? MONTHS_SHORT[month - 1] : "";
    }

    public static String monthWeather(int month) {
        return month >= 1 && month <= 12 ? MONTHS_WEATHER[month - 1] : "";
    }

    public static String day(int day) {
        return day >= 1 && day <= 30 ? DAYS[day - 1] : "";
    }
}
