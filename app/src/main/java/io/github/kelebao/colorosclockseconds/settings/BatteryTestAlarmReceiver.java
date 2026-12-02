package io.github.kelebao.colorosclockseconds.settings;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

import io.github.kelebao.colorosclockseconds.BuildConfig;
import io.github.kelebao.colorosclockseconds.ClockSecondsConfig;

/** vc547：息屏待机耗电测试的阶段闹钟与屏幕状态记录器（仅 debug 启用）。 */
public final class BatteryTestAlarmReceiver extends BroadcastReceiver {
    public static final String ACTION_PHASE =
            "io.github.kelebao.colorosclockseconds.action.BATTERY_TEST_PHASE";
    public static final String EXTRA_STEP = "step";
    public static final int STEP_SWITCH_TO_PLAIN = 1;
    public static final int STEP_STOP = 2;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!BuildConfig.ENABLE_DIAGNOSTICS || context == null || intent == null) return;
        String action = intent.getAction();
        SharedPreferences sp = context.getSharedPreferences(
                BatteryTestRecorder.PREFS_NAME, Context.MODE_PRIVATE);
        if (!sp.getBoolean(BatteryTestRecorder.KEY_SESSION_RUNNING, false)) return;
        String mode = sp.getString(BatteryTestRecorder.KEY_SESSION_MODE, BatteryTestRecorder.MODE_IDLE);
        if (!BatteryTestRecorder.isStandby(mode)) return;

        if (Intent.ACTION_SCREEN_OFF.equals(action)) {
            sp.edit().putBoolean(BatteryTestRecorder.KEY_SESSION_SCREEN_OFF_SEEN, true).apply();
            append(sp, "SCREEN_OFF", snapshotWithEvidence(context, sp));
            return;
        }
        if (Intent.ACTION_SCREEN_ON.equals(action)) {
            append(sp, "SCREEN_ON", snapshotWithEvidence(context, sp));
            return;
        }
        if (!ACTION_PHASE.equals(action)) return;

        int step = intent.getIntExtra(EXTRA_STEP, 0);
        long now = System.currentTimeMillis();
        long phaseStart = sp.getLong(BatteryTestRecorder.KEY_SESSION_PHASE_START_MS, now);
        long seg = segmentMillis(sp);
        long due = phaseStart + seg;
        if (now < due - 1000L) {
            scheduleAt(context, due, step);
            return;
        }
        if (step == STEP_SWITCH_TO_PLAIN) {
            switchToPlain(context, sp, due, seg);
            scheduleNext(context, sp);
        } else if (step == STEP_STOP) {
            stop(context, sp, due, seg);
        }
    }

    private static long segmentMillis(SharedPreferences sp) {
        int minutes = sp.getInt(BatteryTestRecorder.KEY_SEGMENT_MIN,
                (int) BatteryTestRecorder.DEFAULT_STANDBY_MINUTES);
        if (minutes < BatteryTestRecorder.MIN_MINUTES || minutes > BatteryTestRecorder.MAX_MINUTES) {
            minutes = (int) BatteryTestRecorder.DEFAULT_STANDBY_MINUTES;
        }
        return minutes * 60_000L;
    }

    private static void switchToPlain(Context context, SharedPreferences sp, long due, long seg) {
        String phase = sp.getString(BatteryTestRecorder.KEY_SESSION_PHASE,
                BatteryTestRecorder.PHASE_TINTED);
        if (!BatteryTestRecorder.PHASE_TINTED.equals(phase)) {
            append(sp, "PHASE_SWITCH_SKIPPED", "phase=plain already source=alarm "
                    + snapshotWithEvidence(context, sp));
            return;
        }
        long onMs = sp.getLong(BatteryTestRecorder.KEY_SESSION_ON_MS, 0L)
                + seg;
        long offMs = sp.getLong(BatteryTestRecorder.KEY_SESSION_OFF_MS, 0L);
        sp.edit()
                .putString(BatteryTestRecorder.KEY_SESSION_PHASE, BatteryTestRecorder.PHASE_PLAIN)
                .putLong(BatteryTestRecorder.KEY_SESSION_PHASE_START_MS, due)
                .putLong(BatteryTestRecorder.KEY_SESSION_ON_MS, onMs)
                .putLong(BatteryTestRecorder.KEY_SESSION_OFF_MS, offMs)
                .apply();
        String snap = snapshotWithEvidence(context, sp);
        applyTint(context, false);
        boolean actual = isTintOn(context);
        if (actual) {
            sp.edit().putBoolean(BatteryTestRecorder.KEY_SESSION_TINT_APPLY_FAILED, true).apply();
        }
        append(sp, "PHASE_SWITCH", "phase=" + BatteryTestRecorder.PHASE_PLAIN
                + " auto=true reconciled=false source=alarm " + snap);
        append(sp, "PHASE_APPLY", "phase=" + BatteryTestRecorder.PHASE_PLAIN
                + " requested=0 actual=" + (actual ? 1 : 0));
    }

    private static void stop(Context context, SharedPreferences sp, long due, long seg) {
        String phase = sp.getString(BatteryTestRecorder.KEY_SESSION_PHASE,
                BatteryTestRecorder.PHASE_TINTED);
        long onMs = sp.getLong(BatteryTestRecorder.KEY_SESSION_ON_MS, 0L);
        long offMs = sp.getLong(BatteryTestRecorder.KEY_SESSION_OFF_MS, 0L);
        if (BatteryTestRecorder.PHASE_TINTED.equals(phase)) onMs += seg;
        else offMs += seg;
        applyTint(context, false);

        String endSnapshot = snapshotWithEvidence(context, sp);
        boolean startPlugged = sp.getBoolean(BatteryTestRecorder.KEY_SESSION_START_PLUGGED, false);
        boolean endPlugged = plugged(context) > 0;
        boolean screenOffSeen = sp.getBoolean(BatteryTestRecorder.KEY_SESSION_SCREEN_OFF_SEEN, false);
        boolean tintApplyFailed = sp.getBoolean(BatteryTestRecorder.KEY_SESSION_TINT_APPLY_FAILED, false);
        boolean checkedUnplugged = sp.getBoolean(
                BatteryTestRecorder.KEY_SESSION_START_UNPLUGGED_CHECK, false);
        boolean checkedHotspot = sp.getBoolean(
                BatteryTestRecorder.KEY_SESSION_START_HOTSPOT_CHECK, false);
        boolean tintAtEnd = isTintOn(context);
        long startMs = sp.getLong(BatteryTestRecorder.KEY_SESSION_START_MS, due);
        long minMs = seg * 80L / 100L;
        java.util.List<String> invalid = BatteryTestRecorder.standbyInvalidReasons(
                startPlugged, endPlugged, checkedUnplugged, checkedHotspot,
                screenOffSeen, tintAtEnd, tintApplyFailed, onMs, offMs, minMs);
        append(sp, "END", "reason=auto_complete source=alarm " + endSnapshot
                + " total_ms=" + (due - startMs) + " on_ms=" + onMs + " off_ms=" + offMs
                + " tint_at_end=" + (tintAtEnd ? 1 : 0));
        java.util.LinkedHashMap<String, String> summary = new java.util.LinkedHashMap<>();
        summary.put("conclusion", invalid.isEmpty() ? "有效" : "无效");
        summary.put("invalid_reasons", invalid.isEmpty() ? "无"
                : joinInvalid(invalid));
        summary.put("reason", "auto_complete");
        summary.put("mode", BatteryTestRecorder.MODE_STANDBY);
        summary.put("segment_minutes", String.valueOf(seg / 60_000L));
        summary.put("total_elapsed", BatteryTestRecorder.formatElapsed(due - startMs));
        summary.put("tinted_elapsed", BatteryTestRecorder.formatElapsed(onMs));
        summary.put("plain_elapsed", BatteryTestRecorder.formatElapsed(offMs));
        summary.put("start_plugged", String.valueOf(startPlugged));
        summary.put("end_plugged", String.valueOf(endPlugged));
        summary.put("screen_off_seen", String.valueOf(screenOffSeen));
        summary.put("tint_apply_failed", String.valueOf(tintApplyFailed));
        summary.put("start_snapshot", sp.getString(
                BatteryTestRecorder.KEY_SESSION_START_SNAPSHOT, ""));
        summary.put("end_snapshot", endSnapshot);
        summary.put("history_policy", "只读取 batterystats；未执行 --reset");
        String oldLog = sp.getString(BatteryTestRecorder.KEY_SESSION_LOG, "");
        sp.edit()
                .putBoolean(BatteryTestRecorder.KEY_SESSION_RUNNING, false)
                .putLong(BatteryTestRecorder.KEY_SESSION_ON_MS, onMs)
                .putLong(BatteryTestRecorder.KEY_SESSION_OFF_MS, offMs)
                .putString(BatteryTestRecorder.KEY_SESSION_LOG,
                        oldLog + BatteryTestRecorder.summary(summary))
                .apply();
        cancel(context);
    }

    private static String joinInvalid(java.util.List<String> values) {
        StringBuilder b = new StringBuilder();
        for (String value : values) {
            if (b.length() > 0) b.append("；");
            b.append(value);
        }
        return b.toString();
    }

    private static void applyTint(Context context, boolean on) {
        int value = on ? 1 : 0;
        try {
            Settings.Secure.putInt(context.getContentResolver(),
                    ClockSecondsConfig.STATUS_ICON_GRADIENT_KEY, value);
        } catch (Throwable ignored) {
        }
        try {
            Intent intent = new Intent(ClockSecondsConfig.ACTION_SET_STATUS_ICON_GRADIENT)
                    .putExtra(ClockSecondsConfig.EXTRA_ENABLED, value);
            intent.setPackage(ClockSecondsConfig.SYSTEM_UI_PACKAGE);
            intent.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
            context.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
    }

    private static boolean isTintOn(Context context) {
        return ClockSecondsConfig.isStatusIconGradientEnabled(context.getContentResolver());
    }

    public static boolean isInteractive(Context context) {
        PowerManager pm = context == null ? null
                : (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isInteractive();
    }

    public static int plugged(Context context) {
        if (context == null) return -1;
        Intent battery = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return battery == null ? -1 : battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1);
    }

    public static String snapshot(Context context) {
        Intent battery = context == null ? null
                : context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int level = battery == null ? -1 : battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = battery == null ? -1 : battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        int status = battery == null ? -1 : battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        int plug = battery == null ? -1 : battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1);
        int temp = battery == null ? -1 : battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
        int voltage = battery == null ? -1 : battery.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
        int brightness = -1;
        try {
            brightness = Settings.System.getInt(context.getContentResolver(),
                    Settings.System.SCREEN_BRIGHTNESS, -1);
        } catch (Throwable ignored) {
        }
        return "plugged=" + plug + " status=" + status + " level=" + level + "/" + scale
                + " tempC=" + (temp < 0 ? "?" : String.format(java.util.Locale.US, "%.1f", temp / 10f))
                + " voltage=" + voltage + " interactive=" + isInteractive(context)
                + " brightness=" + brightness
                + " tint=" + (isTintOn(context) ? 1 : 0);
    }

    private static String snapshotWithEvidence(Context context, SharedPreferences sp) {
        String snap = snapshot(context);
        if (snap.contains("interactive=false")) {
            sp.edit().putBoolean(BatteryTestRecorder.KEY_SESSION_SCREEN_OFF_SEEN, true).apply();
        }
        return snap;
    }

    private static void append(SharedPreferences sp, String event, String detail) {
        String old = sp.getString(BatteryTestRecorder.KEY_SESSION_LOG, "");
        sp.edit().putString(BatteryTestRecorder.KEY_SESSION_LOG,
                old + BatteryTestRecorder.line(event, detail) + "\n").apply();
    }

    public static void scheduleAt(Context context, long timeMs, int step) {
        Intent intent = new Intent(context, BatteryTestAlarmReceiver.class)
                .setAction(ACTION_PHASE)
                .putExtra(EXTRA_STEP, step);
        PendingIntent pi = PendingIntent.getBroadcast(context, 5470 + step, intent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        AlarmManager alarm = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarm == null) return;
        try {
            alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, timeMs, pi);
        } catch (SecurityException ignored) {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, timeMs, pi);
        }
    }

    public static void scheduleNext(Context context) {
        scheduleNext(context, context.getSharedPreferences(
                BatteryTestRecorder.PREFS_NAME, Context.MODE_PRIVATE));
    }

    public static void scheduleNext(Context context, SharedPreferences sp) {
        cancel(context);
        String phase = sp.getString(BatteryTestRecorder.KEY_SESSION_PHASE,
                BatteryTestRecorder.PHASE_TINTED);
        long phaseStart = sp.getLong(BatteryTestRecorder.KEY_SESSION_PHASE_START_MS,
                System.currentTimeMillis());
        long seg = segmentMillis(sp);
        if (BatteryTestRecorder.PHASE_TINTED.equals(phase)) {
            scheduleAt(context, phaseStart + seg, STEP_SWITCH_TO_PLAIN);
        } else {
            scheduleAt(context, phaseStart + seg, STEP_STOP);
        }
    }

    public static void scheduleStandbySession(Context context, long startMs, long segmentMs) {
        cancel(context);
        scheduleAt(context, startMs + segmentMs, STEP_SWITCH_TO_PLAIN);
    }

    public static void cancel(Context context) {
        AlarmManager alarm = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarm == null) return;
        for (int step : new int[]{STEP_SWITCH_TO_PLAIN, STEP_STOP}) {
            Intent intent = new Intent(context, BatteryTestAlarmReceiver.class)
                    .setAction(ACTION_PHASE)
                    .putExtra(EXTRA_STEP, step);
            PendingIntent pi = PendingIntent.getBroadcast(context, 5470 + step, intent,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            alarm.cancel(pi);
        }
    }
}
