package io.github.kelebao.colorosclockseconds.settings;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/** 耗电测试会话的纯逻辑：无 Android 依赖，便于 JVM 单测。 */
public final class BatteryTestRecorder {
    public static final String MODE_IDLE = "idle";
    public static final String MODE_USAGE = "usage";
    public static final String MODE_STANDBY = "standby";
    public static final String PREFS_NAME = "clock_seconds_settings";
    public static final String KEY_ENABLED = "battery_test_enabled";
    public static final String KEY_MODE = "battery_test_mode";
    public static final String KEY_SEGMENT_MIN = "battery_test_segment_min";
    public static final String KEY_SESSION_RUNNING = "battery_test_session_running";
    public static final String KEY_SESSION_ID = "battery_test_session_id";
    public static final String KEY_SESSION_MODE = "battery_test_session_mode";
    public static final String KEY_SESSION_START_MS = "battery_test_session_start_ms";
    public static final String KEY_SESSION_PHASE = "battery_test_session_phase";
    public static final String KEY_SESSION_PHASE_START_MS = "battery_test_session_phase_start_ms";
    public static final String KEY_SESSION_ON_MS = "battery_test_session_on_ms";
    public static final String KEY_SESSION_OFF_MS = "battery_test_session_off_ms";
    public static final String KEY_SESSION_LOG = "battery_test_session_log";
    public static final String KEY_SESSION_PATH = "battery_test_session_path";
    public static final String KEY_SESSION_START_PLUGGED = "battery_test_session_start_plugged";
    public static final String KEY_SESSION_START_INTERACTIVE = "battery_test_session_start_interactive";
    public static final String KEY_SESSION_START_UNPLUGGED_CHECK = "battery_test_session_start_unplugged_check";
    public static final String KEY_SESSION_START_HOTSPOT_CHECK = "battery_test_session_start_hotspot_check";
    public static final String KEY_SESSION_START_SCREEN_CHECK = "battery_test_session_start_screen_check";
    public static final String KEY_SESSION_START_SNAPSHOT = "battery_test_session_start_snapshot";
    public static final String KEY_SESSION_SCREEN_OFF_SEEN = "battery_test_session_screen_off_seen";
    public static final String KEY_SESSION_TINT_APPLY_FAILED = "battery_test_session_tint_apply_failed";
    public static final String PHASE_TINTED = "tinted";
    public static final String PHASE_PLAIN = "plain";
    public static final long DEFAULT_IDLE_MINUTES = 30L;
    public static final long DEFAULT_USAGE_MINUTES = 120L;
    public static final long DEFAULT_STANDBY_MINUTES = 240L;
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
        if (MODE_USAGE.equals(mode)) return DEFAULT_USAGE_MINUTES;
        if (MODE_STANDBY.equals(mode)) return DEFAULT_STANDBY_MINUTES;
        return DEFAULT_IDLE_MINUTES;
    }

    public static boolean isStandby(String mode) {
        return MODE_STANDBY.equals(mode);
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

    /** 息屏待机模式专用有效性判定：不要求亮屏，但必须有真实息屏证据。 */
    public static List<String> standbyInvalidReasons(boolean startPlugged, boolean endPlugged,
                                                      boolean checkedUnplugged, boolean checkedHotspot,
                                                      boolean screenOffSeen, boolean tintAtEnd,
                                                      boolean tintApplyFailed,
                                                      long onMs, long offMs, long minMs) {
        List<String> invalid = new ArrayList<>();
        if (startPlugged || endPlugged) invalid.add("充电状态不符");
        if (!checkedUnplugged) invalid.add("开始前未确认断开充电");
        if (!checkedHotspot) invalid.add("未确认关闭个人热点");
        if (!screenOffSeen) invalid.add("未观察到息屏");
        if (onMs < minMs) invalid.add("上色段不足计划时长");
        if (offMs < minMs) invalid.add("不上色段不足计划时长");
        if (tintAtEnd) invalid.add("结束时仍处于上色状态");
        if (tintApplyFailed) invalid.add("上色关闭失败");
        return invalid;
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
