package io.github.kelebao.colorosclockseconds.settings;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/** 耗电测试会话的纯逻辑：无 Android 依赖，便于 JVM 单测。 */
public final class BatteryTestRecorder {
    public static final String PHASE_TINTED = "tinted";
    public static final String PHASE_PLAIN = "plain";
    public static final long DEFAULT_IDLE_MINUTES = 30L;
    public static final long DEFAULT_USAGE_MINUTES = 120L;
    public static final long MIN_MINUTES = 5L;
    public static final long MAX_MINUTES = 240L;
    private static final long STEP_MS = 10L * 60L * 1000L;
    private static final String[] USAGE_PROMPTS = {
            "下拉通知栏停留 5 秒，再收起",
            "切到常用应用浏览约 2 分钟",
            "回到桌面，保持亮屏静止约 1 分钟",
            "下拉控制中心停留 5 秒，再收起",
            "切到另一常用应用浏览约 2 分钟",
            "回到桌面，保持亮屏静止约 1 分钟"
    };

    private BatteryTestRecorder() {}

    public static long defaultMinutes(String mode) {
        return "usage".equals(mode) ? DEFAULT_USAGE_MINUTES : DEFAULT_IDLE_MINUTES;
    }

    public static long clampMinutes(String raw, long fallback) {
        if (raw == null) return fallback;
        try {
            long v = Long.parseLong(raw.trim());
            if (v < MIN_MINUTES || v > MAX_MINUTES) return fallback;
            return v;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public static String formatElapsed(long ms) {
        if (ms < 0) ms = 0;
        long total = ms / 1000L;
        long h = total / 3600L;
        long m = (total % 3600L) / 60L;
        long s = total % 60L;
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s);
    }

    public static String phaseLabel(String phase) {
        return PHASE_TINTED.equals(phase) ? "上色段" : "不上色段";
    }

    public static String otherPhase(String phase) {
        return PHASE_TINTED.equals(phase) ? PHASE_PLAIN : PHASE_TINTED;
    }

    public static int usageStepIndex(long elapsedInPhaseMs) {
        if (elapsedInPhaseMs <= 0) return 0;
        return (int) ((elapsedInPhaseMs / STEP_MS) % USAGE_PROMPTS.length);
    }

    public static String usagePrompt(int stepIndex) {
        int i = stepIndex % USAGE_PROMPTS.length;
        if (i < 0) i = 0;
        return USAGE_PROMPTS[i];
    }

    public static String line(String event, String detail) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        f.setTimeZone(TimeZone.getDefault());
        String d = detail == null ? "" : detail.replace("\n", " ");
        return f.format(new Date()) + " | " + event + " | " + d;
    }

    public static String header(String sessionId, String mode, long minutes,
                                String device, String version) {
        StringBuilder b = new StringBuilder();
        b.append("ClockSeconds 耗电测试记录\n");
        b.append("session_id=").append(sessionId).append('\n');
        b.append("mode=").append(mode).append('\n');
        b.append("segment_minutes=").append(minutes).append('\n');
        b.append("device=").append(device).append('\n');
        b.append("module_version=").append(version).append('\n');
        b.append("history_policy=只读取 batterystats，不执行 --reset、不清空系统电池历史\n");
        b.append("after_test=adb shell dumpsys batterystats --checkin > battery-checkin.txt\n");
        b.append("---\n");
        return b.toString();
    }

    public static String conditions(Map<String, String> conditions) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, String> e : conditions.entrySet()) {
            b.append("CONDITION ").append(e.getKey()).append('=').append(e.getValue()).append('\n');
        }
        return b.toString();
    }

    public static String summary(Map<String, String> fields) {
        StringBuilder b = new StringBuilder("\n=== 会话摘要 ===\n");
        for (Map.Entry<String, String> e : fields.entrySet()) {
            b.append(e.getKey()).append('=').append(e.getValue()).append('\n');
        }
        return b.toString();
    }

    /** 方便单测与去重：只保留变化后的使用提示。 */
    public static Map<String, String> guideEntry(int stepIndex) {
        Map<String, String> m = new LinkedHashMap<String, String>();
        m.put("step", String.valueOf(stepIndex));
        m.put("prompt", usagePrompt(stepIndex));
        return m;
    }
}
