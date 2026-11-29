package io.github.kelebao.colorosclockseconds.widget;

/**
 * 节假日判定（vc483）。
 *
 * <p>不依赖网络、不依赖每年手工维护的调休表：公历固定节日、农历节日、以及「某月第 n 个星期几」
 * 这类可计算的节日全部由规则算出。农历部分只做「农历月日 → 节日名」的映射，农历换算由调用方
 * 用 android.icu.util.ChineseCalendar 提供，因此本类全部是纯函数，可在 JVM 单测。</p>
 *
 * <p>农历节日优先于按星期计算的节日，再优先于公历固定节日：这样 中秋 撞上 国庆 时报中秋。</p>
 */
public final class HolidayCalendar {

    /** 星期日。与 java.util.Calendar.SUNDAY 等值。 */
    public static final int SUN = 1;
    public static final int MON = 2;
    public static final int TUE = 3;
    public static final int WED = 4;
    public static final int THU = 5;
    public static final int FRI = 6;
    public static final int SAT = 7;

    public static final String[] LUNAR_MONTH_NAMES = {
            "正月", "二月", "三月", "四月", "五月", "六月",
            "七月", "八月", "九月", "十月", "冬月", "腊月"};
    public static final String[] LUNAR_DAY_NAMES = {
            "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
            "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
            "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十"};

    private HolidayCalendar() {}

    /** 公历固定节日；month 与 day 都从 1 开始。没有对应节日返回 null。 */
    public static String fixed(int month, int day) {
        if (month == 1 && day == 1) return "元旦";
        if (month == 2 && day == 14) return "情人节";
        if (month == 3 && day == 8) return "妇女节";
        if (month == 5 && day == 1) return "劳动节";
        if (month == 6 && day == 1) return "儿童节";
        if (month == 9 && day == 10) return "教师节";
        if (month == 10 && day == 1) return "国庆节";
        if (month == 10 && day == 31) return "万圣夜";
        if (month == 12 && day == 24) return "平安夜";
        if (month == 12 && day == 25) return "圣诞节";
        return null;
    }

    /**
     * 农历节日。month 与 day 为农历月日（从 1 开始），leap 表示是否闰月。
     * 闰月不算节日（例如闰五月初五不是端午），与日历惯例一致。
     */
    public static String lunar(int month, int day, boolean leap) {
        if (leap) return null;
        if (month == 1 && day == 1) return "春节";
        if (month == 1 && day == 15) return "元宵节";
        if (month == 5 && day == 5) return "端午节";
        if (month == 7 && day == 7) return "七夕";
        if (month == 7 && day == 15) return "中元节";
        if (month == 8 && day == 15) return "中秋节";
        if (month == 9 && day == 9) return "重阳节";
        if (month == 12 && day == 8) return "腊八节";
        return null;
    }

    /**
     * 按「某月第 n 个星期几」定义的节日。dow 取 {@link #SUN} 到 {@link #SAT}。
     * 第几个由 day 反推：1 到 7 日是第一个，8 到 14 日第二个，依此类推。
     */
    public static String weekdayBased(int month, int day, int dow) {
        final int nth = (day - 1) / 7 + 1;
        if (month == 5 && dow == SUN && nth == 2) return "母亲节";
        if (month == 6 && dow == SUN && nth == 3) return "父亲节";
        if (month == 11 && dow == THU && nth == 4) return "感恩节";
        return null;
    }

    /** 农历日期文本，如「十月十八」；用于当天没有节日时的兜底。 */
    public static String lunarDateText(int month, int day, boolean leap) {
        if (month < 1 || month > 12 || day < 1 || day > 30) return "";
        return (leap ? "闰" : "") + LUNAR_MONTH_NAMES[month - 1] + LUNAR_DAY_NAMES[day - 1];
    }

    /** 综合判定，优先级：农历节日 &gt; 按星期计算的节日 &gt; 公历固定节日。都没有返回 null。 */
    public static String of(int month, int day, int dow, int lunarMonth, int lunarDay, boolean leap) {
        String h = lunar(lunarMonth, lunarDay, leap);
        if (h != null) return h;
        h = weekdayBased(month, day, dow);
        if (h != null) return h;
        return fixed(month, day);
    }

    /** 明天的展示文案：有节日给节日，否则给农历日期。永不为空。 */
    public static String tomorrowText(int month, int day, int dow,
                                      int lunarMonth, int lunarDay, boolean leap) {
        String h = of(month, day, dow, lunarMonth, lunarDay, leap);
        if (h != null) return h;
        return lunarDateText(lunarMonth, lunarDay, leap);
    }
}