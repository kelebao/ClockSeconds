package io.github.kelebao.colorosclockseconds.hook;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 时钟文本的严格解析器（纯 Java，可单元测试）。
 *
 * <p>只接受「时间开头 + 可选日期/星期后缀」的文本：
 * <ul>
 *   <li>{@code 12:34}</li>
 *   <li>{@code 12:34:56}</li>
 *   <li>{@code 上午 12:34}</li>
 *   <li>{@code 12:34 周六}</li>
 *   <li>{@code 18:33 11月20日 周五}</li>
 *   <li>{@code 18:33 2026年11月20日 星期五}</li>
 *   <li>{@code 18:33 11/20 周五}</li>
 * </ul>
 *
 * <p>拒绝「预计13:01送达」「13:01 会议」「11月20日 周五」这类业务文本/纯日期文本。
 * 这样任何 ROM 的空占位时钟、通知时间戳、日期行都不会被当成时钟追加秒数。
 */
public final class ClockTextParser {

    /** 解析结果；{@code null} 表示不是时钟文本。 */
    public static final class Parsed {
        public final String original;
        /** 保留原始小时写法与分隔符的 HH:mm（可带上午/下午前缀），不含秒。 */
        public final String timePrefix;
        /** 时间之后的日期/星期后缀；没有则为空串。 */
        public final String suffix;
        public final int hour;
        public final int minute;
        /** 文本自带秒时为其值，否则 -1。 */
        public final int second;
        public final boolean hasSeconds;
        public final boolean hasDate;
        public final String period;

        private Parsed(String original, String timePrefix, String suffix, int hour, int minute,
                int second, boolean hasSeconds, boolean hasDate, String period) {
            this.original = original;
            this.timePrefix = timePrefix;
            this.suffix = suffix;
            this.hour = hour;
            this.minute = minute;
            this.second = second;
            this.hasSeconds = hasSeconds;
            this.hasDate = hasDate;
            this.period = period;
        }

        public boolean hasTime() {
            return true;
        }
    }

    private static final Pattern CLOCK = Pattern.compile(
            "^\\s*(?:(上午|下午|早上|晚上|凌晨|中午|深夜|AM|PM|am|pm)\\s*)?"
                    + "(\\d{1,2})[:：](\\d{2})(?:[:：](\\d{2}))?"
                    + "(?:\\s*(.+?))?\\s*$");

    /**
     * vc605: 前后缀放在时间前面时，系统看到的文本形如「2026/12/5 18:01」。
     * 原解析器要求开头就是 HH:mm，导致这种文本被判成非时钟、模块停止回写，
     * 用户看到的就是「选年月日之后前后缀直接消失」。这里只把前置日期剥掉再匹配时间，
     * Parsed.original 仍保留完整原文（供 buildClockText 重建前后缀）。
     */
    private static final Pattern LEADING_DATE = Pattern.compile(
            "^\\s*(?:\\d{4}[-/]\\d{1,2}[-/]\\d{1,2}|\\d{1,2}[-/]\\d{1,2}"
                    + "|\\d{4}年\\d{1,2}月\\d{1,2}日|\\d{1,2}月\\d{1,2}日)\\s+");

    private static final Pattern DATE_SUFFIX = Pattern.compile(
            "^(?:"
                    // 11月20日 / 2026年11月20日，后面可跟周X
                    + "(?:\\d{4}年)?\\d{1,2}月\\d{1,2}日(?:\\s*(?:周[一二三四五六日天]|星期[一二三四五六日天]))?"
                    // 11/20 或 2026-11-20，后面可跟周X
                    + "|(?:\\d{4}[-/])?\\d{1,2}[-/]\\d{1,2}(?:\\s*(?:周[一二三四五六日天]|星期[一二三四五六日天]))?"
                    // 只有周X
                    + "|周[一二三四五六日天]|星期[一二三四五六日天]"
                    // 周X 在前、日期在后（少数 ROM 的顺序）
                    + "|(?:周[一二三四五六日天]|星期[一二三四五六日天])\\s*(?:(?:\\d{4}年)?\\d{1,2}月\\d{1,2}日)?"
                    + ")$");

    private ClockTextParser() {
    }

    /** 去掉零宽标记与首尾空白；不会改动正常字符。 */
    public static String clean(CharSequence text) {
        if (text == null) {
            return "";
        }
        return text.toString()
                .replace("\u200B", "")
                .replace("\u200C", "")
                .replace("\u200D", "")
                .replace("\u200E", "")
                .replace("\u200F", "")
                .replace("\uFEFF", "")
                .trim();
    }

    /** 严格解析；不是时钟文本时返回 {@code null}。 */
    public static Parsed parse(CharSequence text) {
        String s = clean(text);
        if (s.length() < 4 || s.length() > 64) {
            return null;
        }
        String original = s;
        Matcher leading = LEADING_DATE.matcher(s);
        if (leading.find()) {
            s = s.substring(leading.end());
        }
        Matcher m = CLOCK.matcher(s);
        if (!m.matches()) {
            return null;
        }
        try {
            int hour = Integer.parseInt(m.group(2));
            int minute = Integer.parseInt(m.group(3));
            int second = m.group(4) == null ? -1 : Integer.parseInt(m.group(4));
            if (hour < 0 || hour > 23 || minute < 0 || minute > 59
                    || (second >= 0 && second > 59)) {
                return null;
            }
            String suffix = m.group(5) == null ? "" : m.group(5).trim();
            boolean hasDate = !suffix.isEmpty();
            if (hasDate && !DATE_SUFFIX.matcher(suffix).matches()) {
                return null;
            }
            int start = m.group(1) != null ? m.start(1) : m.start(2);
            String timePrefix = s.substring(start, m.end(3)).trim();
            String period = m.group(1) == null ? "" : m.group(1);
            return new Parsed(original, timePrefix, suffix, hour, minute, second,
                    m.group(4) != null, hasDate, period);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    /** 便捷判断：是否是可接管的时钟文本。 */
    public static boolean isClockText(CharSequence text) {
        return parse(text) != null;
    }

    /** 诊断用：角色/解析摘要。 */
    public static String describe(CharSequence text) {
        Parsed p = parse(text);
        if (p == null) {
            return "none";
        }
        return String.format(Locale.ROOT, "%02d:%02d%s%s",
                p.hour, p.minute,
                p.hasSeconds ? ":" + String.format(Locale.ROOT, "%02d", p.second) : "",
                p.suffix.isEmpty() ? "" : " " + p.suffix);
    }
}
