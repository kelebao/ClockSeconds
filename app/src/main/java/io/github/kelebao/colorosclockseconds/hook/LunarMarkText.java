package io.github.kelebao.colorosclockseconds.hook;

/** vc780: 状态栏前后缀「农历」模式的纯文本格式化；不含 Android ICU，便于 JVM 单测。 */
final class LunarMarkText {
    private static final String[] MONTHS = {
            "", "正", "二", "三", "四", "五", "六", "七", "八", "九", "十", "冬", "腊"
    };
    private static final String[] DIGITS = {
            "", "一", "二", "三", "四", "五", "六", "七", "八", "九"
    };

    private LunarMarkText() {}

    /** 格式化农历月日：腊月廿六 / 闰六月廿三 / 正月初一。非法输入返回空串。 */
    static String format(int month, int day, boolean leap) {
        if (month < 1 || month > 12 || day < 1 || day > 30) return "";
        String m = MONTHS[month] + "月";
        String d;
        if (day <= 10) {
            d = "初" + DIGITS[day];
        } else if (day < 20) {
            d = "十" + (day == 10 ? "" : DIGITS[day - 10]);
        } else if (day == 20) {
            d = "二十";
        } else if (day < 30) {
            d = "廿" + DIGITS[day - 20];
        } else {
            d = "三十";
        }
        return (leap ? "闰" : "") + m + d;
    }
}
