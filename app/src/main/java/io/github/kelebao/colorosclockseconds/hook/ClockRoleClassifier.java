package io.github.kelebao.colorosclockseconds.hook;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * 时钟角色分类器（纯 Java，可单元测试）。
 *
 * <p>分类顺序：锁屏/AOD → 通知行 → 状态栏窗口 → 下拉面板 → 资源/类名兜底。
 * 窗口类型是最强信号；资源名/类名只做加分项，避免每换一个 ROM 就补一次白名单。
 */
public final class ClockRoleClassifier {

    public enum Role {
        STATUS_BAR,
        QS,
        NOTIFICATION_HEADER,
        DATE,
        NONE;

        public boolean isStatusBar() {
            return this == STATUS_BAR || this == DATE;
        }

        public boolean isShade() {
            return this == QS || this == NOTIFICATION_HEADER;
        }

        public boolean isManaged() {
            return this != NONE;
        }
    }

    public static final class Result {
        public final Role role;
        public final int score;
        public final boolean writable;
        public final List<String> reasons;

        private Result(Role role, int score, boolean writable, List<String> reasons) {
            this.role = role;
            this.score = score;
            this.writable = writable;
            this.reasons = Collections.unmodifiableList(new ArrayList<>(reasons));
        }

        public String reasonText() {
            return join(reasons, ",");
        }
    }

    private ClockRoleClassifier() {
    }

    public static Result classify(ClockViewFacts f, ClockTextParser.Parsed p,
            boolean dateAdaptationEnabled) {
        List<String> reasons = new ArrayList<>();
        if (f == null) {
            reasons.add("no-facts");
            return none(reasons);
        }
        if (p == null || !p.hasTime()) {
            reasons.add("no-time-text");
            return none(reasons);
        }

        boolean live = f.live();
        if (!live) {
            reasons.add("not-live");
        }
        if (f.insideKeyguard || f.keyguardWindow || f.aodWindow) {
            reasons.add(f.insideKeyguard || f.keyguardWindow ? "keyguard" : "aod");
            return result(Role.NONE, 0, false, reasons);
        }
        boolean shade = f.insideShade || f.shadeWindow;
        String chain = lower(f.parentChain);
        boolean notifHeaderCandidate = containsAny(chain, "notificationheader", "headerclock")
                || "header_clock".equals(f.resourceName);
        // vc793 M22: notification header clock sits inside a notification row; allow it
        // when the shade window confirms the role, but still reject ordinary row timestamps.
        if (f.insideNotificationRow && !(shade && notifHeaderCandidate)) {
            reasons.add("notification-row");
            return result(Role.NONE, 0, false, reasons);
        }

        if (f.statusBarWindow && !shade) {
            reasons.add("window:status-bar");
            if (dateAdaptationEnabled && p.hasDate) {
                reasons.add("date-suffix");
                return result(Role.DATE, 100, live, reasons);
            }
            // 手机默认不接管「时间 + 日历日期」文本；纯「周X」仍按普通时钟处理。
            if (!dateAdaptationEnabled && containsCalendarDate(p.suffix)) {
                reasons.add("date-disabled");
                return result(Role.NONE, 0, false, reasons);
            }
            return result(Role.STATUS_BAR, 100, live, reasons);
        }

        // vc815: 媒体进度/时长/seek 控件绝不是时钟，直接排除（避免 MM:SS 被追加当前秒）。
        if (containsAny(chain, "media", "seek", "progress", "duration", "elapsed",
                "playback", "media_session", "player", "music", "audio")
                || containsAny(lower(f.resourceName), "media", "seek", "progress",
                        "duration", "elapsed", "playback", "player", "music", "audio")) {
            reasons.add("media-control");
            return result(Role.NONE, 0, false, reasons);
        }

        if (shade) {
            boolean qsStrong = f.hasQsName || f.textSizeSp >= 20f
                    || containsAny(chain, "qs", "controlcenter", "quick", "notificationheader");
            boolean notifHeader = notifHeaderCandidate;
            int score = 40;
            if (f.hasQsName) score += 30;
            if (f.textSizeSp >= 20f) score += 20;
            if (containsAny(chain, "controlcenter", "qs", "quick")) score += 10;
            if (qsStrong) {
                reasons.add("window:shade");
                reasons.add(f.hasQsName ? "name:qs" : "size/ancestor:qs");
                return result(notifHeader ? Role.NOTIFICATION_HEADER : Role.QS,
                        score, live, reasons);
            }
            reasons.add("window:shade");
            reasons.add("shade-ambiguous");
            return result(Role.NONE, 0, false, reasons);
        }

        // 窗口类型拿不到（部分 ROM/自定义 SystemUI）：退回资源名/类名/顶部位置。
        if (f.hasStatusBarName) {
            reasons.add("name:status-bar");
            if (dateAdaptationEnabled && p.hasDate) {
                reasons.add("date-suffix");
                return result(Role.DATE, 90, live, reasons);
            }
            if (!dateAdaptationEnabled && containsCalendarDate(p.suffix)) {
                reasons.add("date-disabled");
                return result(Role.NONE, 0, false, reasons);
            }
            return result(Role.STATUS_BAR, 85, live, reasons);
        }
        if (f.hasQsName) {
            reasons.add("name:qs");
            return result(Role.QS, 70, live, reasons);
        }
        if (dateAdaptationEnabled && p.hasDate && f.hasDateName) {
            reasons.add("name:date");
            reasons.add("date-suffix");
            return result(Role.DATE, 65, live, reasons);
        }
        if (f.hasClockName && f.inTopBarArea()) {
            reasons.add("name:clock");
            reasons.add("top-area");
            return result(Role.STATUS_BAR, 60, live, reasons);
        }
        reasons.add("unknown");
        return result(Role.NONE, 0, false, reasons);
    }

    private static Result none(List<String> reasons) {
        return result(Role.NONE, 0, false, reasons);
    }

    /** 供调用方在异常路径上返回一个安全的 NONE 结果。 */
    public static Result noneResult(String reason) {
        List<String> reasons = new ArrayList<>();
        reasons.add(reason == null || reason.isEmpty() ? "error" : reason);
        return none(reasons);
    }

    private static Result result(Role role, int score, boolean live, List<String> reasons) {
        return new Result(role, score, live && role.isManaged(), reasons);
    }

    private static String lower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }

    /** 后缀是否含「月/日/年」或数字日期；纯「周X/星期X」不算日历日期。 */
    private static boolean containsCalendarDate(String suffix) {
        if (suffix == null || suffix.isEmpty()) {
            return false;
        }
        // vc793 M16: "周日/星期四" is a weekday, not a calendar date. Strip weekday tokens first.
        String rest = suffix.replaceAll("(?:周|星期)[一二三四五六日天]", "").trim();
        if (rest.isEmpty()) return false;
        return rest.contains("月") || rest.contains("日") || rest.contains("年")
                || rest.matches(".*\\d{1,4}[-/]\\d{1,2}.*");
    }

    private static boolean containsAny(String haystack, String... needles) {
        for (String n : needles) {
            if (haystack.contains(n)) {
                return true;
            }
        }
        return false;
    }

    private static String join(List<String> values, String sep) {
        StringBuilder sb = new StringBuilder();
        for (String v : values) {
            if (sb.length() > 0) {
                sb.append(sep);
            }
            sb.append(v);
        }
        return sb.toString();
    }
}
