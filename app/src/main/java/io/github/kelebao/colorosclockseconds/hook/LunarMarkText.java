package io.github.kelebao.colorosclockseconds.hook;

import io.github.kelebao.colorosclockseconds.LunarText;

/** vc780: 状态栏前后缀「农历」模式的纯文本格式化；不含 Android ICU，便于 JVM 单测。 */
final class LunarMarkText {
    private LunarMarkText() {}

    /** 格式化农历月日：腊月廿六 / 闰六月廿三 / 正月初一。非法输入返回空串。 */
    static String format(int month, int day, boolean leap) {
        if (month < 1 || month > 12 || day < 1 || day > 30) return "";
        String m = LunarText.monthShort(month);
        String d = LunarText.day(day);
        if (m.isEmpty() || d.isEmpty()) return "";
        return (leap ? "闰" : "") + m + "月" + d;
    }
}
