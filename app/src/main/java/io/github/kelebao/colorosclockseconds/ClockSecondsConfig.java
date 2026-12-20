package io.github.kelebao.colorosclockseconds;

import android.content.ContentResolver;
import android.graphics.Color;
import android.provider.Settings;
import java.util.Locale;

/**
 * 模块配置与状态读写。
 *
 * <p>重写后模块只 hook {@code com.android.systemui} 一个进程（legacy Xposed API）。
 * 所有状态存放在 {@link Settings.Secure}——它是跨进程共享的唯一稳定通道，模块自身
 * 的 SharedPreferences 不跨进程、也读不到 SystemUI 内的值。</p>
 *
 * <p>写入 Secure 设置需要 {@code WRITE_SECURE_SETTINGS} 权限。该权限在 SystemUI 进程内
 * 天然具备（系统应用），因此「点击时钟切换显秒」由 SystemUI 内的 hook 完成；
 * 模块自身的设置页属于普通应用进程，若无该权限则只能读取状态、无法写入（页面会给出提示）。</p>
 *
 * <p>设计要点：彻底移除旧版的原生路径（ColorOS 17+ 去时限 hook）。那条路径在 ColorOS 15
 * 上同名类行为不同，hook 后会让 SystemUI 反复崩溃、触发 LSPosed 安全模式。新版统一用
 * 「hook TextView.setText / onDraw，在系统设完文本后覆写显示」的稳妥方式，绝不破坏系统内部状态。</p>
 */
public final class ClockSecondsConfig {

    public static final String SYSTEM_UI_PACKAGE = "com.android.systemui";

    /**
     * 模块自身（设置页）包名，用于 SystemUI → 设置页的回传广播定向发送。
     * 必须取构建期 APPLICATION_ID：modern flavor 带 ".modern" 后缀，硬编码会让 PONG 发给
     * 不存在的旧包名，设置页永远显示「未激活」。
     */
    public static final String MODULE_PACKAGE = BuildConfig.APPLICATION_ID;

    /**
     * 配置广播的 signature 级自定义权限（安全加固 F1）。
     *
     * <p>SystemUI 进程内注册的配置接收器以此作为 {@code broadcastPermission}，
     * 要求<b>发送方</b>持有该权限。设置页与磁贴和模块同签名，天然持有；其它已安装 App
     * 无本模块签名 → 无法广播代写 {@code Settings.Secure/Global}。</p>
     */
    public static final String CONFIG_PERMISSION =
            "io.github.kelebao.colorosclockseconds.permission.CONFIG";

    /**
     * 模块自有显秒开关（唯一主状态）。由于已无原生路径，所有版本都使用本键，
     * 由 SystemUI 内的 hook 在「进程内首次遇到时钟」与「用户点击切换」时读写。
     */
    public static final String MODULE_SECONDS_KEY = "coloros_clock_seconds_enabled";

    /**
     * 切换手势：0 = 单击时钟，2 = 双击时钟。长按固定用于弹出浮窗预览时钟，不再作为切换手势。
     * 历史值 1（旧版「长按切换」）读取时归一为单击。
     */
    public static final String TOGGLE_GESTURE_KEY = "coloros_clock_seconds_gesture";
    public static final int GESTURE_CLICK = 0;
    /** @deprecated 旧版长按切换手势，已废弃；读取时归一为 {@link #GESTURE_CLICK}。 */
    @Deprecated
    public static final int GESTURE_LONG_PRESS_LEGACY = 1;
    public static final int GESTURE_DOUBLE_TAP = 2;

    /** 小时十位数字颜色（ARGB）。默认 Material Red 500。 */
    public static final String HOUR_COLOR_KEY = "coloros_clock_seconds_hour_color";
    public static final int HOUR_COLOR_DEFAULT = 0xFFF44336;

    /** 自定义任务列表（JSON 数组，元素见 {@link ClockTask}）。设置页经广播写入，SystemUI 侧读取。 */
    public static final String TASKS_KEY = "coloros_clock_seconds_tasks";

/** 「此刻状态栏是否真的在显秒」（1=是，0=否）。任务窗口会临时覆盖总开关，设置页预览据此决定显不显秒。 */
public static final String EFFECTIVE_SECONDS_KEY = "coloros_clock_seconds_effective";

    /** 小时颜色总开关（1 = 启用，0 = 关闭并恢复系统默认样式）。默认启用。 */
    public static final String HOUR_COLOR_ENABLED_KEY =
            "coloros_clock_seconds_hour_color_enabled";

    /** 长按状态栏时间显示悬浮窗时间（1 = 启用，默认启用）。 */
    public static final String FLOAT_PREVIEW_ENABLED_KEY =
            "coloros_clock_seconds_float_preview_enabled";

    /** 时钟数字字形模式：0=默认 tnum，1=tnum 且关闭斜杠零，2=关闭 tnum 恢复比例数字。 */
    public static final String FONT_FEATURE_MODE_KEY =
            "coloros_clock_seconds_font_feature_mode";
    public static final int FONT_FEATURE_MODE_TNUM = 0;
    public static final int FONT_FEATURE_MODE_ZERO_OFF = 1;
    public static final int FONT_FEATURE_MODE_PROPORTIONAL = 2;

    /**
     * 网络时间相对系统时间的偏移（毫秒，网络 - 系统），由设置页测得后写入。
     * SystemUI 内的浮窗用它显示网络时间，无需自己发网络请求。
     */
    public static final String NET_OFFSET_KEY = "coloros_clock_seconds_net_offset";

    /**
     * 浮窗几何记忆（左上角坐标与尺寸），由 SystemUI 内浮窗读写（系统进程天然具备写入权限）。
     * 缺省值为 -1，表示「未记忆」，浮窗按默认尺寸/位置显示。
     */
    public static final String FLOAT_X_KEY = "coloros_clock_seconds_float_x";
    public static final String FLOAT_Y_KEY = "coloros_clock_seconds_float_y";
    public static final String FLOAT_W_KEY = "coloros_clock_seconds_float_w";
    public static final String FLOAT_H_KEY = "coloros_clock_seconds_float_h";
    /** 浮窗几何记忆缺省值（未记忆）。 */
    public static final int FLOAT_GEOMETRY_DEFAULT = -1;

    /**
     * 测试卡片（诊断用）：模块检测到的候选时钟清单（JSON 数组
     * {@code [{"k":key,"l":label}, ...]}），由 SystemUI 写入、设置页读取展示。
     * key = 类名|资源名|父容器类名，label = 资源名 · 简类名。
     */
    public static final String CLOCK_TEST_LIST_KEY = "coloros_clock_seconds_clock_list";

    /**
     * 测试卡片：用户对候选时钟的启用/停用选择（JSON 对象 {@code {key:bool}}）。
     * 由 SystemUI 经广播写入；模块据此决定是否接管该时钟（缺省视为启用）。
     */
    public static final String CLOCK_TEST_ENABLED_KEY = "coloros_clock_seconds_clock_enabled";

    /** 设置页 → SystemUI：切换某个候选时钟的启用状态（配合 {@link #EXTRA_CLOCK_KEY} / {@link #EXTRA_CLOCK_ENABLED}）。 */
    public static final String ACTION_SET_CLOCK_TEST =
            "io.github.kelebao.colorosclockseconds.action.SET_CLOCK_TEST";
    /** String extra：候选时钟的稳定 key（类名|资源名|父容器类名）。 */
    public static final String EXTRA_CLOCK_KEY = "clock_key";
    /** int extra：1 = 启用（接管显秒/标红），0 = 停用。 */
    public static final String EXTRA_CLOCK_ENABLED = "clock_enabled";
    /**
     * String extra：设置页写入的「全部候选时钟启用选择」JSON 对象 {@code {key:bool}}。
     * 与单键 {@link #EXTRA_CLOCK_KEY} / {@link #EXTRA_CLOCK_ENABLED} 并存：SystemUI 优先采用本
     * extra 作为权威全量映射（避免「设置页无 WRITE_SECURE_SETTINGS 时只发单键、丢失其它勾选状态」）。
     */
    public static final String EXTRA_CLOCK_ENABLED_MAP = "clock_enabled_map";

    /**
     * 设置页 → SystemUI 的配置广播。
     *
     * <p>设置页运行在普通应用进程，没有 {@code WRITE_SECURE_SETTINGS}；而模块在 SystemUI
     * 进程内天然具备该权限（点击切换显秒就是在这里写的）。所以设置页写入失败时改发广播，
     * 由 SystemUI 内的接收器完成写入——用户无需 adb 授权。</p>
     */
    public static final String ACTION_SET_ENABLED =
            "io.github.kelebao.colorosclockseconds.action.SET_ENABLED";
    /**
     * 设置页 → SystemUI：仅重新扫描并发布候选时钟清单（测试卡片「刷新列表」用）。
     *
     * <p>与配置广播分离，避免刷新列表时误触发规则写入。模块收到后强制重发
     * {@link #CLOCK_TEST_LIST_KEY}（忽略节流），
     * 再以 {@link #ACTION_REFRESH_CLOCK_LIST_RESULT} 回传，设置页据此重读并刷新 UI。</p>
     */
    public static final String ACTION_REFRESH_CLOCK_LIST =
            "io.github.kelebao.colorosclockseconds.action.REFRESH_CLOCK_LIST";
    /** SystemUI → 设置页：候选清单已重新发布到 Secure，可重读。 */
    public static final String ACTION_REFRESH_CLOCK_LIST_RESULT =
            "io.github.kelebao.colorosclockseconds.action.REFRESH_CLOCK_LIST_RESULT";

    /** 设置页 → SystemUI 写入小时颜色。 */
    public static final String ACTION_SET_HOUR_COLOR =
            "io.github.kelebao.colorosclockseconds.action.SET_HOUR_COLOR";
    public static final String ACTION_SET_GESTURE =
            "io.github.kelebao.colorosclockseconds.action.SET_GESTURE";
    public static final String ACTION_SET_HOUR_COLOR_ENABLED =
            "io.github.kelebao.colorosclockseconds.action.SET_HOUR_COLOR_ENABLED";
    /** 设置页 → SystemUI：开关长按悬浮窗时间。 */
    public static final String ACTION_SET_FLOAT_PREVIEW_ENABLED =
            "io.github.kelebao.colorosclockseconds.action.SET_FLOAT_PREVIEW_ENABLED";
    /** 设置页 → SystemUI：切换数字字形模式（见 FONT_FEATURE_MODE_*）。 */
    public static final String ACTION_SET_FONT_FEATURE_MODE =
            "io.github.kelebao.colorosclockseconds.action.SET_FONT_FEATURE_MODE";
    /** Int extra：目标字形模式。 */
    public static final String EXTRA_FONT_FEATURE_MODE = "fontFeatureMode";
    /** 设置页 → SystemUI 写入某一位数字颜色（含 {@link #EXTRA_COLOR} 与 {@link #EXTRA_SLOT}）。 */
    public static final String ACTION_SET_DIGIT_COLOR =
            "io.github.kelebao.colorosclockseconds.action.SET_DIGIT_COLOR";
    /** 设置页 → SystemUI 整套写入六位数字颜色（{@link #EXTRA_COLORS}，逗号分隔 ARGB；-1 = 跟随系统）。
     *  高级设置页「我的预设」整组应用时用：避免六次单写广播带来的中途闪烁。 */
    public static final String ACTION_SET_DIGIT_COLORS_BATCH =
            "io.github.kelebao.colorosclockseconds.action.SET_DIGIT_COLORS_BATCH";
    /** 设置页 → SystemUI 整套写入六位数字颜色「浅色副键」（U-20261117a：浅色页签应用预设；
     *  {@link #EXTRA_COLORS} 逗号分隔 ARGB；0 = 浅色下跟随系统文字色）。 */
    public static final String ACTION_SET_DIGIT_LIGHT_COLORS_BATCH =
            "io.github.kelebao.colorosclockseconds.action.SET_DIGIT_LIGHT_COLORS_BATCH";
    /** String extra：六位颜色 CSV（"RRGGBB 形式的 int,…"，用 {@link Integer#parseInt} 解析）。 */
    public static final String EXTRA_COLORS = "colors";
    /** 设置页 → SystemUI 写入明暗自适应开关（{@link #EXTRA_ENABLED}）。 */
    public static final String ACTION_SET_ADAPTIVE_COLOR =
            "io.github.kelebao.colorosclockseconds.action.SET_ADAPTIVE_COLOR";
   /** 设置页 → SystemUI 写入某一位「浅色背景用」颜色（{@link #EXTRA_SLOT} + {@link #EXTRA_COLOR}；FOLLOW = 清除副键）。 */
    public static final String ACTION_SET_DIGIT_LIGHT_COLOR =
            "io.github.kelebao.colorosclockseconds.action.SET_DIGIT_LIGHT_COLOR";
    /** 设置页 → SystemUI 写入渐变端点「浅色背景用」颜色（{@link #EXTRA_SLOT} 0/1 + {@link #EXTRA_COLOR}；AUTO = 清除副键）。 */
    public static final String ACTION_SET_GRADIENT_LIGHT_COLOR =
            "io.github.kelebao.colorosclockseconds.action.SET_GRADIENT_LIGHT_COLOR";
    /** int extra：数字位 slot（0..5，见 {@link #slotOfChar}）。 */
    public static final String EXTRA_SLOT = "slot";

    /** 设置页 → SystemUI 切换手机系统深色/浅色主题（t28；{@link #EXTRA_NIGHT}）。 */
    public static final String ACTION_SWITCH_THEME =
            "io.github.kelebao.colorosclockseconds.action.SWITCH_THEME";
    /** boolean extra：true = 切到深色（MODE_NIGHT_YES），false = 浅色（MODE_NIGHT_NO）。 */
    public static final String EXTRA_NIGHT = "night_mode";

    /** 设置页 → SystemUI 写入渐变开关（{@link #EXTRA_ENABLED}）。 */
    public static final String ACTION_SET_GRADIENT =
            "io.github.kelebao.colorosclockseconds.action.SET_GRADIENT";

    /** 设置页 → SystemUI 写入渐变端点色（{@link #EXTRA_SLOT} 0=起点 1=终点，{@link #EXTRA_COLOR}）。 */
    public static final String ACTION_SET_GRADIENT_COLOR =
            "io.github.kelebao.colorosclockseconds.action.SET_GRADIENT_COLOR";

    /** 设置页 → SystemUI 写入渐变方向（{@link #EXTRA_DIRECTION} 0/1/2）。 */
    public static final String ACTION_SET_GRADIENT_DIRECTION =
            "io.github.kelebao.colorosclockseconds.action.SET_GRADIENT_DIRECTION";

    /** int extra：渐变方向（0 水平 / 1 竖直 / 2 对角）。 */
    public static final String EXTRA_DIRECTION = "direction";

    /** 设置页 → SystemUI 写入「通知栏（下拉面板）时间」开关（{@link #EXTRA_ENABLED}）。 */
    public static final String ACTION_SET_QS_CLOCK =
            "io.github.kelebao.colorosclockseconds.action.SET_QS_CLOCK";

    /** vc401：设置页 → SystemUI 写入「状态栏图标跟随时间颜色」开关（{@link #EXTRA_ENABLED}）。 */
    public static final String ACTION_SET_STATUS_ICON_GRADIENT =
            "io.github.kelebao.colorosclockseconds.action.SET_STATUS_ICON_GRADIENT";

    /** vc448：设置页 → SystemUI 写入「状态栏时间加粗」开关（{@link #EXTRA_ENABLED}）。 */
    public static final String ACTION_SET_CLOCK_BOLD =
            "io.github.kelebao.colorosclockseconds.action.SET_CLOCK_BOLD";

    /** 设置页 → SystemUI 写入「时间前后缀」配置（时段 / 周几 / 年月日 / 自定义），
     *  附带 {@link #EXTRA_ENABLED}、{@link #EXTRA_MODE}、{@link #EXTRA_MARK_POSITION}、
     *  {@link #EXTRA_MARK_SIZE}、{@link #EXTRA_MARK_PERIODS} 与 {@link #EXTRA_MARK_TEXT}。 */
    public static final String ACTION_SET_MARK =
            "io.github.kelebao.colorosclockseconds.action.SET_MARK";
    /** int extra：内容模式（{@link #MARK_MODE_WEEKDAY} / {@link #MARK_MODE_PERIOD} /
     *  {@link #MARK_MODE_DATE} / {@link #MARK_MODE_LUNAR} / {@link #MARK_MODE_CUSTOM}）。 */
    public static final String EXTRA_MODE = "mode";
    /** int extra：前缀槽位绑定的内容模式（-1=无，0..3）。 */
    public static final String EXTRA_MARK_PREFIX_MODE = "markPrefixMode";
    /** int extra：后缀槽位绑定的内容模式。 */
    public static final String EXTRA_MARK_SUFFIX_MODE = "markSuffixMode";
    /** @deprecated 旧三选一位置 extra。 */
    public static final String EXTRA_MARK_POSITION = "markPosition";
    /** int extra：字号百分比（100 = 与状态栏时间同大，见 {@link #MARK_SIZE_PERCENT_DEFAULT}）。 */
    public static final String EXTRA_MARK_SIZE = "markSize";
    /** String extra：7 档时段文案，逗号分隔（凌晨,早上,上午,中午,下午,晚上,深夜）。 */
    public static final String EXTRA_MARK_PERIODS = "markPeriods";
    /** String extra：自定义文字。 */
    public static final String EXTRA_MARK_TEXT = "markText";
    /** String extra：自定义文字（时间「前面」那套，vc599）。 */
    public static final String EXTRA_MARK_TEXT_BEFORE = "markTextBefore";
    /** int extra：前后缀是否跟随时间颜色（0=关闭，1=开启）。 */
    public static final String EXTRA_MARK_COLOR = "markColor";
    /** int extra：显秒关闭时是否隐藏时间前后缀内容页（0=关闭，1=开启）。 */
    public static final String EXTRA_MARK_HIDE_WHEN_SECONDS_OFF = "markHideWhenSecondsOff";

    /** 设置页 → SystemUI 写入整份自定义任务列表（{@link #EXTRA_TASKS}）。 */
    /** 设置页把「任务进行中」提示文案推给模块（模块在 SystemUI 进程里弹 toast，用当前系统语言）。 */
    public static final String ACTION_SET_TOAST_TEXT =
            "io.github.kelebao.colorosclockseconds.action.SET_TOAST_TEXT";
    public static final String EXTRA_TOAST_TEXT = "toastText";

    public static final String ACTION_SET_TASKS =
            "io.github.kelebao.colorosclockseconds.action.SET_TASKS";
    /** String extra：自定义任务列表 JSON。 */
    public static final String EXTRA_TASKS = "tasks";
    /** 一键对时：让 SystemUI 打开系统「自动设置时间」。 */
    public static final String ACTION_SYNC_TIME =
            "io.github.kelebao.colorosclockseconds.action.SYNC_TIME";
    /** 设置页 → SystemUI 写入网络时间偏移（浮窗显示网络时间用）。 */
    public static final String ACTION_SET_NET_OFFSET =
            "io.github.kelebao.colorosclockseconds.action.SET_NET_OFFSET";
    /** long extra：网络 - 系统的偏移（毫秒）。 */
    public static final String EXTRA_NET_OFFSET =
            "io.github.kelebao.colorosclockseconds.extra.NET_OFFSET";
    public static final String EXTRA_COLOR = "color";
    public static final String EXTRA_GESTURE = "gesture";
    public static final String EXTRA_ENABLED = "enabled";

    /** 设置页 → SystemUI 重启自身（免 adb 重新加载模块）。 */
    public static final String ACTION_RESTART_SYSTEMUI =
            "io.github.kelebao.colorosclockseconds.action.RESTART_SYSTEMUI";
    /** 设置页 → SystemUI 跑一次性全量诊断（候选时钟 / 命中区 / 上次触摸结论）。 */
    public static final String ACTION_RUN_DIAGNOSTIC =
            "io.github.kelebao.colorosclockseconds.action.RUN_DIAGNOSTIC";
    /** vc638: debug 专用无界面自动诊断：跑两轮并把结果写入 Download/ClockSeconds。 */
    public static final String ACTION_AUTO_DIAG =
            "io.github.kelebao.colorosclockseconds.action.AUTO_DIAG";
    /** vc639: debug 专用、无 signature 权限的诊断触发（仅 SystemUI 内部 receiver 使用）。 */
    public static final String ACTION_AUTO_DIAG_TRIGGER =
            "io.github.kelebao.colorosclockseconds.action.AUTO_DIAG_TRIGGER";
    /** SystemUI → 设置页：回传诊断结果 JSON。 */
    public static final String ACTION_DIAG_RESULT =
            "io.github.kelebao.colorosclockseconds.action.DIAG_RESULT";
    /** Secure 键：SystemUI 写入的诊断快照 JSON（双保险，app 也可回读）。 */
    public static final String CLOCK_DIAG_KEY = "coloros_clock_seconds_diag";
    /** String extra：诊断结果 JSON（随 {@link #ACTION_DIAG_RESULT} 回传 / 或读者从 Secure 读取）。 */
    public static final String EXTRA_DIAG_JSON = "diag_json";

    /**
     * 设置页 → SystemUI：探测模块是否「已激活」（已注入 SystemUI 且正在运行）。
     * 模块收到后回传 {@link #ACTION_PONG_MODULE} 证明存活。
     */
    public static final String ACTION_PING_MODULE =
            "io.github.kelebao.colorosclockseconds.action.PING_MODULE";
    /** SystemUI → 设置页：回应 {@link #ACTION_PING_MODULE}，证明模块已激活。 */
    public static final String ACTION_PONG_MODULE =
            "io.github.kelebao.colorosclockseconds.action.PONG_MODULE";
    /** Secure 键：模块注入 SystemUI 时写入心跳（格式 `时间戳|versionName|versionCode`），供设置页兜底判定。 */
    public static final String MODULE_ACTIVE_KEY = "coloros_clock_seconds_active";
    /** Secure key: legacy hook detected LSPosed/libxposed API level (>=102 means API 102 support; -1 = unknown). */
    public static final String LSPOSED_API_LEVEL_KEY = "coloros_clock_seconds_lsposed_api_level";
    /** String extra：PONG 回传的模块版本名。 */
    public static final String EXTRA_MODULE_VERSION = "module_version";
    /** int extra：PONG 回传的模块 versionCode。 */
    public static final String EXTRA_MODULE_VERSION_CODE = "module_version_code";
    /** String extra：PONG 回传的模块包名（区分 legacy/modern 或已卸载的旧包）。 */
    public static final String EXTRA_MODULE_PACKAGE = "module_package";
    /** long extra：PONG 回传的心跳时间戳（毫秒）。 */
    public static final String EXTRA_ACTIVE_TS = "active_ts";
    /** int extra：PONG 回传的当前显秒开关（1 = 开启，0 = 关闭）。 */
    public static final String EXTRA_SECONDS_ON = "seconds_on";

    /** 开关「开启」取值。 */
    public static final int MODE_ENABLED = 1;

    private ClockSecondsConfig() {
    }

    /**
     * 读取当前是否开启显秒。默认返回开启（1），使模块装上即生效、状态栏时钟直接显示秒；
     * 用户点击时钟即可关闭。
     */
    public static boolean isEnabled(ContentResolver resolver) {
        return Settings.Secure.getInt(resolver, MODULE_SECONDS_KEY, MODE_ENABLED) == MODE_ENABLED;
    }

    /** 切换显秒开关（仅写入模块键）。运行在 SystemUI 进程内时具备写入权限。 */
    public static void setEnabled(ContentResolver resolver, boolean enabled) {
        Settings.Secure.putInt(resolver, MODULE_SECONDS_KEY, enabled ? MODE_ENABLED : 0);
    }

    // ------------------------------------------------------------------
    // 模块激活心跳（模块注入 SystemUI 时写入，设置页据此兜底判定是否激活）
    // 格式：时间戳(毫秒)|versionName|versionCode
    // ------------------------------------------------------------------

    /** 写入心跳（仅 SystemUI 进程内调用，具备写入权限）。 */
    public static void writeActiveHeartbeat(ContentResolver resolver, String versionName, int versionCode) {
        String hb = System.currentTimeMillis() + "|" + versionName + "|" + versionCode;
        Settings.Secure.putString(resolver, MODULE_ACTIVE_KEY, hb);
    }

    /** 读取心跳原始串（无则返回空串）。 */
    public static String readActiveHeartbeat(ContentResolver resolver) {
        String v = Settings.Secure.getString(resolver, MODULE_ACTIVE_KEY);
        return v == null ? "" : v;
    }

    /** 读取 hook 检测到的 LSPosed API level；未写入或读取失败返回 -1。 */
    public static int getLsposedApiLevel(ContentResolver resolver) {
        if (resolver == null) {
            return -1;
        }
        try {
            return Settings.Secure.getInt(resolver, LSPOSED_API_LEVEL_KEY, -1);
        } catch (Throwable ignored) {
            return -1;
        }
    }

    /** 由 SystemUI 进程内的 hook 发布检测到的 API level（SystemUI 持有写入权限）。 */
    public static void setLsposedApiLevel(ContentResolver resolver, int apiLevel) {
        if (resolver == null) {
            return;
        }
        try {
            Settings.Secure.putInt(resolver, LSPOSED_API_LEVEL_KEY, apiLevel);
        } catch (Throwable ignored) {
            // 非 SystemUI 进程无写入权限，忽略。
        }
    }

    /**
     * 解析心跳串的第二段版本名（格式 时间戳|versionName|versionCode）；缺失返回空串。
     * vc614：激活判定用它对比安装版本，识别「更新后未重启 SystemUI」的旧代码场景。
     */
    public static String parseActiveVersion(String heartbeat) {
        if (heartbeat == null || heartbeat.isEmpty()) return "";
        String[] parts = heartbeat.split(java.util.regex.Pattern.quote("|"), 3);
        return parts.length >= 2 ? parts[1] : "";
    }

    /**
     * vc614 激活自检（纯函数，便于单测）：综合 PONG/PONG 与心跳得出结论。
     *
     * <p>心跳只在模块注入 SystemUI 时写一次，所以不能用「最近 30 秒」判断存活；
     * 改为对比本机本次开机时间：心跳落在本次开机之后，说明本 boot 里模块确实注入过。</p>
     *
     * @param pong           PING 后是否收到 PONG
     * @param heartbeat      心跳原始串（可能为空）
     * @param now            当前时间（毫秒）
     * @param bootTime       本次开机时刻（毫秒，= now - elapsedRealtime）
     * @param installedCode  当前安装包的 versionCode
     * @param installedName  当前安装包的 versionName
     * @return 0=激活 1=本次开机从未注入 2=本次开机注入过但 PING 无响应 3=版本不匹配（更新后未重启 SystemUI）
     */
    public static int activationVerdict(boolean pong, String heartbeat, long now, long bootTime,
                                        int installedCode, String installedName) {
        long ts = parseActiveTs(heartbeat);
        String hbVer = parseActiveVersion(heartbeat);
        boolean mismatch = installedCode > 0 && !hbVer.isEmpty()
                && !hbVer.equals(installedName)
                && !hbVer.equals("vc" + installedCode);
        if (pong) return mismatch ? 3 : 0;
        if (mismatch) return 3;
        boolean fromThisBoot = ts > 0 && ts >= bootTime;
        return fromThisBoot ? 2 : 1;
    }

    /** vc614：激活结论的中文一句话（设置页直接显示；纯函数便于单测）。 */
    public static String activationMessage(int verdict) {
        switch (verdict) {
            case 0: return "模块已激活";
            case 2: return "模块本次开机后注入过（心跳已确认），但本次 PING 无响应：SystemUI 可能刚重启/正忙，或广播被系统拦截。请点「重新检测」；仍不行用「重启 SystemUI」";
            case 3: return "模块在运行，但运行的是旧版本（更新后未重启 SystemUI）——请重启 SystemUI 或手机";
            default: return "未检测到模块运行：① 临时 root 重启后 LSPosed 未生效；② LSPosed 未勾选「系统界面」作用域；"
                    + "③ LSPosed 处于安全模式（需重启手机）；④ modern/legacy 包装反了。请逐一检查后再重新检测";
        }
    }

    /** 解析心跳时间戳（毫秒）；格式错误或为空返回 0。 */
    public static long parseActiveTs(String heartbeat) {
        if (heartbeat == null || heartbeat.isEmpty()) {
            return 0;
        }
        int i = heartbeat.indexOf('|');
        if (i <= 0) {
            return 0;
        }
        try {
            return Long.parseLong(heartbeat.substring(0, i));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** 读取切换手势偏好（默认单击；旧版「长按切换」值归一为单击）。 */
    public static int getGesture(ContentResolver resolver) {
        int g = Settings.Secure.getInt(resolver, TOGGLE_GESTURE_KEY, GESTURE_CLICK);
        return (g == GESTURE_DOUBLE_TAP) ? GESTURE_DOUBLE_TAP : GESTURE_CLICK;
    }

    /** 写入切换手势偏好。 */
    public static void setGesture(ContentResolver resolver, int gesture) {
        Settings.Secure.putInt(resolver, TOGGLE_GESTURE_KEY, gesture);
    }

    /** 读取小时十位数字颜色（默认红色）。 */
    public static int getHourColor(ContentResolver resolver) {
        return Settings.Secure.getInt(resolver, HOUR_COLOR_KEY, HOUR_COLOR_DEFAULT);
    }

    /** 写入小时十位数字颜色（ARGB）。 */
    public static void setHourColor(ContentResolver resolver, int color) {
        Settings.Secure.putInt(resolver, HOUR_COLOR_KEY, color);
    }

    /** 小时颜色开关是否启用（默认启用）。关闭后时钟恢复系统默认样式。 */
    public static boolean isHourColorEnabled(ContentResolver resolver) {
        return Settings.Secure.getInt(resolver, HOUR_COLOR_ENABLED_KEY, 1) == 1;
    }

    /** 写入小时颜色开关。 */
    public static void setHourColorEnabled(ContentResolver resolver, boolean enabled) {
        Settings.Secure.putInt(resolver, HOUR_COLOR_ENABLED_KEY, enabled ? 1 : 0);
    }

    /** 长按状态栏时间是否允许弹出悬浮窗，默认开启。 */
    public static boolean isFloatPreviewEnabled(ContentResolver resolver) {
        return Settings.Secure.getInt(resolver, FLOAT_PREVIEW_ENABLED_KEY, 1) == 1;
    }

    /** 写入长按悬浮窗开关。 */
    public static void setFloatPreviewEnabled(ContentResolver resolver, boolean enabled) {
        Settings.Secure.putInt(resolver, FLOAT_PREVIEW_ENABLED_KEY, enabled ? 1 : 0);
    }

    /** 读取数字字形模式，越界值归一为默认 tnum。 */
    public static int getFontFeatureMode(ContentResolver resolver) {
        int v = Settings.Secure.getInt(resolver, FONT_FEATURE_MODE_KEY, FONT_FEATURE_MODE_TNUM);
        if (v < FONT_FEATURE_MODE_TNUM || v > FONT_FEATURE_MODE_PROPORTIONAL) {
            return FONT_FEATURE_MODE_TNUM;
        }
        return v;
    }

    /** 写入数字字形模式。 */
    public static void setFontFeatureMode(ContentResolver resolver, int mode) {
        Settings.Secure.putInt(resolver, FONT_FEATURE_MODE_KEY,
                mode < FONT_FEATURE_MODE_TNUM || mode > FONT_FEATURE_MODE_PROPORTIONAL
                        ? FONT_FEATURE_MODE_TNUM : mode);
    }

    /**
     * 按字形模式生成 Paint.fontFeatureSettings，保留视图原有的其它字体特性。
     * 模式 1 用 OpenType {@code 'zero' 0} 显式关闭斜杠零；模式 2 去掉 tnum 恢复比例数字。
     */
    public static String fontFeaturesForMode(int mode, String existing) {
        String base = existing == null ? "" : existing.trim();
        if (mode == FONT_FEATURE_MODE_PROPORTIONAL) {
            if (base.isEmpty()) return null;
            StringBuilder out = new StringBuilder();
            for (String part : base.split(",")) {
                String token = part.trim();
                if (token.isEmpty() || token.contains("tnum")) continue;
                if (out.length() > 0) out.append(',');
                out.append(token);
            }
            return out.length() == 0 ? null : out.toString();
        }
        if (!base.contains("tnum")) {
            base = base.isEmpty() ? "tnum" : base + ",tnum";
        }
        if (mode == FONT_FEATURE_MODE_ZERO_OFF && !base.contains("zero")) {
            base = base + ",'zero' 0";
        }
        return base;
    }

    /** 读取自定义任务列表 JSON（空串表示没有任务）。 */
    public static String getTasksJson(ContentResolver resolver) {
        String v = Settings.Secure.getString(resolver, TASKS_KEY);
        return v == null ? "" : v;
    }

    /** 写入自定义任务列表 JSON（null 归一为空串）。 */
    public static void setTasksJson(ContentResolver resolver, String json) {
        Settings.Secure.putString(resolver, TASKS_KEY, json == null ? "" : json);
    }

/** 读「此刻是否显秒」；未写过返回 -1（调用方应回落到总开关）。 */
public static int getEffectiveSeconds(ContentResolver resolver) {
    return Settings.Secure.getInt(resolver, EFFECTIVE_SECONDS_KEY, -1);
}

    /**
     * 由 SystemUI 侧的模块写「任务窗口对显秒的覆盖值」：-1 = 没有任务命中（跟随总开关），
     * 1 = 窗口强制显秒，0 = 窗口强制关秒。设置页预览据此覆盖总开关。
     */
    public static void setEffectiveSeconds(ContentResolver resolver, int override) {
        if (resolver == null) {
            return;
        }
        Settings.Secure.putInt(resolver, EFFECTIVE_SECONDS_KEY, override);
    }

    // ==================================================================
    // 渐变（默认关闭）
    // ==================================================================

    /** 渐变总开关（1 = 启用，0 = 关闭）。默认关闭。 */
    public static final String GRADIENT_ENABLED_KEY =
            "coloros_clock_seconds_gradient_enabled";


    /** 渐变起点色（ARGB）。{@link #GRADIENT_COLOR_AUTO} = 跟随首位数字的颜色。 */
    public static final String GRADIENT_START_KEY = "coloros_clock_seconds_gradient_start";
    /** 渐变终点色（ARGB）。{@link #GRADIENT_COLOR_AUTO} = 跟随末位数字的颜色。 */
    public static final String GRADIENT_END_KEY = "coloros_clock_seconds_gradient_end";

    /**
     * 存「渐变中间色 2」的 Secure 键（ARGB，t6 四色渐变）。
     * 命名刻意避开旧试做版（vc217）的 {@code gradient_mid1/mid2}：Secure 里若残留旧键，读取一律忽略。
     * {@link #GRADIENT_COLOR_AUTO} = 未设置，渲染时回落起点 → 终点的线性插值。
     */
    public static final String GRADIENT_STOP_2_KEY = "coloros_clock_seconds_gradient_stop2";
    /** 存「渐变中间色 3」的 Secure 键（ARGB，t6 四色渐变）。语义同 {@link #GRADIENT_STOP_2_KEY}。 */
    public static final String GRADIENT_STOP_3_KEY = "coloros_clock_seconds_gradient_stop3";

    /** 四色渐变的色标数：起点、中间 2、中间 3、终点。 */
    public static final int GRADIENT_STOP_COUNT = 4;

    /**
     * 渐变色标下标 → Secure 键：0=起点、1=中间 2、2=中间 3、3=终点（t6 统一寻址）。
     * 旧广播 EXTRA_SLOT 0=起点 / 1=终点 语义不变，2/3 新增。
     */
    public static String gradientStopKey(int index) {
        switch (index) {
            case 1:
                return GRADIENT_STOP_2_KEY;
            case 2:
                return GRADIENT_STOP_3_KEY;
            case 3:
                return GRADIENT_END_KEY;
            default:
                return GRADIENT_START_KEY;
        }
    }

    /** 渐变色标「浅色背景用」副键：0=起点、1=中间 2、2=中间 3、3=终点。 */
    public static String gradientStopLightKey(int index) {
        return gradientStopKey(index) + LIGHT_KEY_SUFFIX;
    }

    /** 读取渐变色标（0..3；{@link #GRADIENT_COLOR_AUTO} = 未设置 / 跟随数字）。 */
    public static int getGradientStopColor(ContentResolver resolver, int index) {
        if (resolver == null) {
            return GRADIENT_COLOR_AUTO;
        }
        return Settings.Secure.getInt(resolver, gradientStopKey(index), GRADIENT_COLOR_AUTO);
    }

    /** 写入渐变色标（0..3）。 */
    public static void setGradientStopColor(ContentResolver resolver, int index, int color) {
        if (resolver == null) {
            return;
        }
        Settings.Secure.putInt(resolver, gradientStopKey(index), color);
    }

    /** 读取渐变色标「浅色背景用」颜色；未设置返回 {@code null}（回落常规键 / AUTO 语义）。 */
    public static Integer getGradientStopLightColor(ContentResolver resolver, int index) {
        if (resolver == null) {
            return null;
        }
        String v = Settings.Secure.getString(resolver, gradientStopLightKey(index));
        if (v == null) {
            return null;
        }
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 写入渐变色标「浅色背景用」颜色；传 {@code null} 清除。 */
    public static void setGradientStopLightColor(ContentResolver resolver, int index, Integer color) {
        if (resolver == null) {
            return;
        }
        Settings.Secure.putString(resolver, gradientStopLightKey(index),
                color == null ? null : String.valueOf(color));
    }

    /** 渐变端点色「未自定义」：取首位 / 末位数字的颜色。 */
    public static final int GRADIENT_COLOR_AUTO = -1;

    /** 渐变方向：水平（左 → 右，默认）。 */
    public static final int GRADIENT_DIRECTION_HORIZONTAL = 0;
    /** 渐变方向：竖直（上 → 下）。 */
    public static final int GRADIENT_DIRECTION_VERTICAL = 1;
    /** 渐变方向：对角（左上 → 右下）。 */
    public static final int GRADIENT_DIRECTION_DIAGONAL = 2;
    /** 渐变方向：右 → 左（t6 十方向扩展；0..2 语义与旧版一致，3..9 为新增）。 */
    public static final int GRADIENT_DIRECTION_RTL = 3;
    /** 渐变方向：下 → 上。 */
    public static final int GRADIENT_DIRECTION_BTT = 4;
    /** 渐变方向：右下 → 左上。 */
    public static final int GRADIENT_DIRECTION_BRTL = 5;
    /** 渐变方向：右上 → 左下。 */
    public static final int GRADIENT_DIRECTION_TRBL = 6;
    /** 渐变方向：左下 → 右上。 */
    public static final int GRADIENT_DIRECTION_BLTR = 7;
    /** 渐变方向：径向（自文字中心向外，{@code RadialGradient}）。 */
    public static final int GRADIENT_DIRECTION_RADIAL = 8;
    /** 渐变方向：扫掠（围绕文字中心旋转一圈，{@code SweepGradient}）。 */
    public static final int GRADIENT_DIRECTION_SWEEP = 9;

    /** 渐变方向：径向光晕 Mesh（U-20261118①：横向线性底 + 中心径向光晕叠加）。 */
    public static final int GRADIENT_DIRECTION_MESH_RADIAL = 10;
    /** 渐变方向：象限光晕 Mesh（对角双光晕叠加）。 */
    public static final int GRADIENT_DIRECTION_MESH_QUADRANT = 11;
    /** 渐变方向：锥形 Conic（{@code SweepGradient} 绕中心一圈）。 */
    public static final int GRADIENT_DIRECTION_CONIC = 12;
    /** 渐变方向：液态流光 Liquid（对角流光高光叠加）。 */
    public static final int GRADIENT_DIRECTION_LIQUID = 13;
    /** 渐变方向：色散霓虹 Chromatic（R/G/B 三通道错位 ADD 合成）。 */
    public static final int GRADIENT_DIRECTION_CHROMATIC = 14;
    /** 渐变方向：全息亮带 Holographic（对角亮条叠加）。 */
    public static final int GRADIENT_DIRECTION_HOLOGRAPHIC = 15;
    /** 渐变方向：颗粒噪点 Grain（线性底 + 静态细噪点贴图）。 */
    public static final int GRADIENT_DIRECTION_GRAIN = 16;
    /** 渐变方向：液态融合 Gooey（多团软边色斑叠加）。 */
    public static final int GRADIENT_DIRECTION_GOOEY = 17;
    /** 渐变方向：霓虹辉光 Glow（线性底 + 中心强光晕）。 */
    public static final int GRADIENT_DIRECTION_GLOW = 18;

    /** U-20261118③：镀铬金属 Chrome（垂直多段金属带，固定铬色序）。 */
    public static final int GRADIENT_DIRECTION_CHROME = 19;

    /** U-20261118③：斜纹糖果 Stripes（45° 四色循环条纹）。 */
    public static final int GRADIENT_DIRECTION_STRIPES = 20;

    /** U-20261118③：波浪切割 Wave-Slice（正弦波浪线分割的双渐变）。 */
    public static final int GRADIENT_DIRECTION_WAVE_SLICE = 21;

    /** U-20261118④：低多边形晶格 Low-Poly（不规则三角切面，逐面独立明暗）。 */
    public static final int GRADIENT_DIRECTION_LOW_POLY = 22;

    /** U-20261118⑤：水磨石 Terrazzo（碎石片密铺）。 */
    public static final int GRADIENT_DIRECTION_TERRAZZO = 23;

    /** U-20261118⑤：二维码 QR Code（方块矩阵 + 定位角）。 */
    public static final int GRADIENT_DIRECTION_QR_CODE = 24;

    /** U-20261118⑥：液态水银 Liquid Mercury（跟随用户两端色的铬色带 + 分形噪声位移）。 */
    public static final int GRADIENT_DIRECTION_MERCURY = 25;

    /** 渐变方向总数（t6 十方向 + U-20261118① 九特效方向 = 19）。 */
    public static final int GRADIENT_DIRECTION_COUNT = 26;

    /** 存「渐变方向」的 Secure 键（int 0..25，默认水平）。 */
    public static final String GRADIENT_DIRECTION_KEY =
            "coloros_clock_seconds_gradient_direction";

    /** 读取渐变方向（越界/异常回落水平）。 */
    public static int getGradientDirection(ContentResolver resolver) {
        if (resolver == null) {
            return GRADIENT_DIRECTION_HORIZONTAL;
        }
        try {
            int d = Settings.Secure.getInt(resolver, GRADIENT_DIRECTION_KEY,
                    GRADIENT_DIRECTION_HORIZONTAL);
            if (d < GRADIENT_DIRECTION_HORIZONTAL || d >= GRADIENT_DIRECTION_COUNT) {
                d = GRADIENT_DIRECTION_HORIZONTAL;
            }
            return d;
        } catch (Throwable t) {
            return GRADIENT_DIRECTION_HORIZONTAL;
        }
    }

    /** 写入渐变方向（越界钳回水平）。 */
    public static void setGradientDirection(ContentResolver resolver, int direction) {
        if (resolver == null) {
            return;
        }
        try {
            int d = direction < GRADIENT_DIRECTION_HORIZONTAL
                    || direction >= GRADIENT_DIRECTION_COUNT
                    ? GRADIENT_DIRECTION_HORIZONTAL : direction;
            Settings.Secure.putInt(resolver, GRADIENT_DIRECTION_KEY, d);
        } catch (Throwable ignored) {
        }
    }

    /** 读取渐变起点色（{@link #GRADIENT_COLOR_AUTO} 表示跟随首位数字）。 */
    public static int getGradientStartColor(ContentResolver resolver) {
        return resolver == null ? GRADIENT_COLOR_AUTO
                : Settings.Secure.getInt(resolver, GRADIENT_START_KEY, GRADIENT_COLOR_AUTO);
    }

    /** 读取渐变终点色（{@link #GRADIENT_COLOR_AUTO} 表示跟随末位数字）。 */
    public static int getGradientEndColor(ContentResolver resolver) {
        return resolver == null ? GRADIENT_COLOR_AUTO
                : Settings.Secure.getInt(resolver, GRADIENT_END_KEY, GRADIENT_COLOR_AUTO);
    }

    /** 写入渐变端点色。 */
    public static void setGradientEdgeColor(ContentResolver resolver, boolean start, int color) {
        if (resolver == null) {
            return;
        }
        Settings.Secure.putInt(resolver, start ? GRADIENT_START_KEY : GRADIENT_END_KEY, color);
    }

    // ------------------------------------------------------------------
    // 明暗自适应取色（issue #11）：浅色/暗色背景分别取色
    // ------------------------------------------------------------------

    /** 明暗自适应总开关键（1 = 开启，0 = 关闭）。t4 起默认开启且开关已移除，键值仅作兼容保留。 */
    public static final String ADAPTIVE_COLOR_KEY =
            "coloros_clock_seconds_adaptive_color";

    /** 浅色背景副键后缀：浅色背景（系统文字偏暗）时改用 digit_color_x_light。 */
    public static final String LIGHT_KEY_SUFFIX = "_light";

    /**
     * 系统模式自适应（t4）：默认开启；开关已移除，故常驻开启。
     * 兼容旧数据：旧版显式写入的 0（关闭）不再生效，统一按开启处理，
     * 否则会出现「高级页暗/浅页签恒可见、模块却仍按关闭渲染」的两套状态。
     * 键值与 setAdaptiveColorEnabled 仅保留给旧广播 ACTION_SET_ADAPTIVE_COLOR 写入兼容。
     */
    public static boolean isAdaptiveColorEnabled(ContentResolver resolver) {
        return true;
    }

    /** 写入明暗自适应总开关。 */
    public static void setAdaptiveColorEnabled(ContentResolver resolver, boolean on) {
        if (resolver != null) {
            Settings.Secure.putInt(resolver, ADAPTIVE_COLOR_KEY, on ? 1 : 0);
        }
    }

    /** 浅色背景副键：digit_color_x_light。 */
    public static String digitLightKey(int slot) {
        return DIGIT_COLOR_KEYS[slot] + LIGHT_KEY_SUFFIX;
    }

    /** 渐变端点浅色副键（true = 起点）。 */
    public static String gradientLightKey(boolean start) {
        return (start ? GRADIENT_START_KEY : GRADIENT_END_KEY) + LIGHT_KEY_SUFFIX;
    }

    /**
     * U-20261115⑩：浅色副键调色板启用标记。仅当用户在高级设置浅色页签主动设置过颜色
     * （模块收到非 FOLLOW/AUTO 的浅色副键写入）时置位；未置位时模块忽略所有 *_light 副键，
     * 避免旧版本/测试残留的副键在浅色系统下遮蔽常规键（改色「不生效」的根因）。
     */
    public static final String LIGHT_PALETTE_USED_KEY =
            "coloros_clock_seconds_light_palette_used";

    /** 浅色副键调色板是否已被用户主动启用。 */
    public static boolean isLightPaletteUsed(ContentResolver resolver) {
        return resolver != null
                && Settings.Secure.getInt(resolver, LIGHT_PALETTE_USED_KEY, 0) == 1;
    }

    /** 置位/清除浅色副键调色板启用标记（模块在收到浅色副键写入广播时调用）。 */
    public static void setLightPaletteUsed(ContentResolver resolver, boolean used) {
        if (resolver != null) {
            Settings.Secure.putInt(resolver, LIGHT_PALETTE_USED_KEY, used ? 1 : 0);
        }
    }
    // ==================================================================
    // 状态栏当前文字色（由 SystemUI 侧模块采样写入）
    // ==================================================================

    /**
     * 状态栏时钟**当前**的系统文字色：模块每秒采样、只在变化时写一次；0 = 还没采样过。
     *
     * <p>状态栏会按背景明暗自适应颜色（背景偏亮就把过亮的颜色压暗）。设置页预览要
     * 「和状态栏一模一样」，就必须拿到这个值，否则预览按白卡算、状态栏按壁纸算，
     * 亮度大于 0.55 的那些颜色（黄、青、lime）就会有色差。</p>
     */
    public static final String SYS_TEXT_COLOR_KEY = "coloros_clock_seconds_sys_text_color";

    /** 读取状态栏当前文字色；没采样过时返回 def。 */
    public static int getSystemTextColor(ContentResolver resolver, int def) {
        return resolver == null ? def
                : Settings.Secure.getInt(resolver, SYS_TEXT_COLOR_KEY, def);
    }

    /** 写入状态栏当前文字色（仅 SystemUI 侧模块调用）。 */
    public static void setSystemTextColor(ContentResolver resolver, int color) {
        if (resolver == null) {
            return;
        }
        try {
            Settings.Secure.putInt(resolver, SYS_TEXT_COLOR_KEY, color);
        } catch (Throwable ignored) {
        }
    }

    /**
     * U-20261115⑭：系统深浅色模式（secure ui_night_mode：1=浅色/day，2=深色/night）。
     * 「系统模式自适应」以它为准——SystemUI 进程 Resources uiMode 恒 NIGHT_YES 不可用
     * （U-20261115 修复教训），壁纸亮度（状态栏文字色）只反映壁纸明暗、不反映系统模式。
     * 读不到该键时回落 fallback（调用方自行选择：页面用自身 Resources，模块用亮度判据）。
     */
    public static final String UI_NIGHT_MODE_KEY = "ui_night_mode";

    /** 系统当前是否浅色模式；键不存在时返回 fallback。 */
    public static boolean isSystemLightMode(ContentResolver resolver, boolean fallback) {
        if (resolver == null) {
            return fallback;
        }
        int mode = Settings.Secure.getInt(resolver, UI_NIGHT_MODE_KEY, -1);
        return mode == -1 ? fallback : mode != 2;
    }

    /**
     * 状态栏配色规则（**唯一实现**，模块与设置页共用，两边不要各写一份）。
     *
     * <p>U-20261124 方案B：WCAG 对比度校正。背景深浅由系统文字色反推（深字=浅底、浅字=深底），
     * 浅底近似纯白、深底近似纯黑；颜色与该背景对比度不足 3:1 时，沿原色相向黑（浅底）/白（深底）
     * 逐步靠近到达标。颜色会变，但保证在撞色页面上看得清——纯计算、零额外线程/唤醒。</p>
     */
    public static int adaptColorForBackground(int color, int systemTextColor) {
        final boolean lightBackground = relativeLuminance(systemTextColor) < 0.5f;
        // 浅底≈纯白(1.0)、深底≈纯黑(0.0)
        return adaptColorAgainst(color, lightBackground ? 0xFFFFFFFF : 0xFF000000, 3.0f);
    }

    /**
     * 按**任意指定背景色**做 WCAG 对比度校正（vc480）。
     *
     * <p>天气组件卡片是深紫渐变（#241D63→#6D3FBE），既非纯黑也非纯白，套不了
     * {@link #adaptColorForBackground} 的黑白近似。此前组件自己另写了一份
     * 「亮度&lt;0.55 就推到 0.75」的一刀切提亮，把纯蓝 #0000FF 推成 #B7B7FF
     * （对卡片 5.83:1，远超 3:1 的需要），表现为组件数字发白、与状态栏不同色。
     * 这里以卡片中位色为基准跑同一套迭代：只提到刚好达标，色相与饱和度尽量保留。</p>
     *
     * <p>纯位运算实现，不依赖 android.graphics.Color，可直接在 JVM 单测。</p>
     */
    public static int adaptColorAgainst(int color, int background, float minContrast) {
        final float bgL = relativeLuminance(background);
        final boolean lightBackground = bgL >= 0.5f;
        final int alpha = color & 0xFF000000;
        int c = color;
        for (int i = 0; i < 40; i++) {
            final float l = relativeLuminance(c);
            final float contrast = (Math.max(bgL, l) + 0.05f) / (Math.min(bgL, l) + 0.05f);
            if (contrast >= minContrast) {
                break;
            }
            int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
            if (lightBackground) {
                r = (int) (r * 0.92f);
                g = (int) (g * 0.92f);
                b = (int) (b * 0.92f);
            } else {
                r = (int) (r + (255 - r) * 0.10f);
                g = (int) (g + (255 - g) * 0.10f);
                b = (int) (b + (255 - b) * 0.10f);
            }
            final int next = alpha | (r << 16) | (g << 8) | b;
            if (next == c) {
                break;
            }
            c = next;
        }
        return c;
    }

    /** WCAG 相对亮度（sRGB 线性化，0..1）。纯位运算，不依赖 android.graphics.Color。 */
    public static float relativeLuminance(int color) {
        return 0.2126f * wcagChannel((color >> 16) & 0xFF)
                + 0.7152f * wcagChannel((color >> 8) & 0xFF)
                + 0.0722f * wcagChannel(color & 0xFF);
    }

    private static float wcagChannel(int v) {
        final float c = v / 255f;
        return c <= 0.03928f ? c / 12.92f : (float) Math.pow((c + 0.055) / 1.055, 2.4);
    }

    /** 渐变是否启用（默认关闭）。 */
    public static boolean isGradientEnabled(ContentResolver resolver) {
        return resolver != null
                && Settings.Secure.getInt(resolver, GRADIENT_ENABLED_KEY, 0) == 1;
    }

    /** 写入渐变开关。 */
    public static void setGradientEnabled(ContentResolver resolver, boolean enabled) {
        if (resolver == null) {
            return;
        }
        Settings.Secure.putInt(resolver, GRADIENT_ENABLED_KEY, enabled ? 1 : 0);
    }


    // ==================================================================
    // 时间前后缀：时段 / 周几 / 年月日 / 农历 / 自定义（默认关闭）
    // ==================================================================

    /**
     * 时间后缀开关（1 = 在时间后面显示周几或时段，0 = 关闭）。默认关闭。
     *
     * <p>后缀拼在「时间」之后、零宽空格之前：{@code 10:23:45 周六\u200B}。
     * 顺序不能变——零宽空格必须在整串最末尾（见 ClockSecondsModule#writeTime 注释），
     * 放到中文中间就丢了「末尾零宽空格」那层防护，ColorOS 会按 HH:mm 模式重建文本剥掉颜色。</p>
     */
    public static final String MARK_ENABLED_KEY = "coloros_clock_seconds_mark_enabled";

    /** 附加内容：周几（文案由系统按当前语言给出）。 */
    public static final int MARK_MODE_WEEKDAY = 0;
    /** 附加内容：7 档时段（凌晨 / 早上 / 上午 / 中午 / 下午 / 晚上 / 深夜）。 */
    public static final int MARK_MODE_PERIOD = 1;

    /** 附加内容：当前语言的完整年月日（中文为 2025年12月5日）。 */
    public static final int MARK_MODE_DATE = 2;
    /** 附加内容：用户自定义文字。 */
    public static final int MARK_MODE_CUSTOM = 3;
    /** 附加内容：中文农历月日（如 腊月廿六，闰月为 闰六月廿三）。 */
    public static final int MARK_MODE_LUNAR = 4;
    /** 内容选项个数（五选一）。 */
    public static final int MARK_MODE_COUNT = 5;

    /** 附加内容存储键。 */
    public static final String MARK_MODE_KEY = "coloros_clock_seconds_mark_mode";

    /** 位置：文字在时间前面（周六 10:23:45）。 */
    public static final int MARK_POSITION_BEFORE = 0;
    /** 位置：文字在时间后面（10:23:45 周六），默认，保持旧版观感。 */
    public static final int MARK_POSITION_AFTER = 1;
    /**
     * vc600: 位置：前后都有（自定义文字一套放前面、一套放后面）。
     * 其它内容模式在这个档位只显示一次（放在后面），不重复。
     */
    public static final int MARK_POSITION_BOTH = 2;
    public static final String MARK_POSITION_KEY = "coloros_clock_seconds_mark_position";
    /** vc709: 前缀 / 后缀各一个槽位；同侧后设置覆盖前一个。 */
    public static final int MARK_SLOT_NONE = -1;
    public static final String MARK_PREFIX_MODE_KEY = "coloros_clock_seconds_mark_prefix_mode";
    public static final String MARK_SUFFIX_MODE_KEY = "coloros_clock_seconds_mark_suffix_mode";

    /** 字号（vc596 起的滑块口径）：与状态栏时间同大 = 100，按百分比存。 */
    public static final int MARK_SIZE_PERCENT_MIN = 40;
    public static final int MARK_SIZE_PERCENT_MAX = 140;
    /** 默认字号 = 状态栏时间的字号（滑块停在 100%）。 */
    public static final int MARK_SIZE_PERCENT_DEFAULT = 100;
    /** 旧版「较小」档 = 时间的 0.62 倍，仅用于把历史值迁移成百分比。 */
    public static final int MARK_SIZE_PERCENT_LEGACY_SMALL = 62;

    /** vc596 之前存的旧值：0 = 正常（与时间同大），1 = 较小。 */
    public static final int MARK_SIZE_NORMAL = 0;
    public static final int MARK_SIZE_SMALL = 1;
    public static final String MARK_SIZE_KEY = "coloros_clock_seconds_mark_size";

    /** 自定义文字存储键与长度上限（状态栏空间有限，超长会挤掉右侧图标）。 */
    public static final String MARK_CUSTOM_KEY = "coloros_clock_seconds_mark_custom";
    /** vc599: 时间「前面」位置的自定义文字（旧键继续作为「后面」/历史值）。 */
    public static final String MARK_CUSTOM_BEFORE_KEY =
            "coloros_clock_seconds_mark_custom_before";
    public static final int MARK_CUSTOM_MAX = 24;

    /** 前后缀是否跟随时间颜色：渐变时整排一起渐变，单色时取时间颜色；默认关闭。 */
    public static final String MARK_COLOR_KEY = "coloros_clock_seconds_mark_color";

    /** 显秒关闭时是否隐藏时间前后缀内容页：默认关闭，沿用旧行为。 */
    public static final String MARK_HIDE_WHEN_SECONDS_OFF_KEY =
            "coloros_clock_seconds_mark_hide_when_seconds_off";

    /** 时间前后缀排版：0=普通空格（默认），1=固定槽位内右贴后缀（实验性，仅后缀位置生效）。 */
    public static final String MARK_LAYOUT_KEY = "coloros_clock_seconds_mark_layout";

    public static final int MARK_LAYOUT_CLASSIC = 0;
    public static final int MARK_LAYOUT_RIGHT = 1;

    /** 读取后缀排版模式；默认经典空格——vc557 的日期填充被用户否决（挤占图标空间），vc558 回退。 */
    public static int getMarkLayout(ContentResolver resolver) {
        try {
            return resolver == null ? MARK_LAYOUT_CLASSIC
                    : Settings.Secure.getInt(resolver, MARK_LAYOUT_KEY, MARK_LAYOUT_CLASSIC);
        } catch (Throwable t) {
            return MARK_LAYOUT_CLASSIC;
        }
    }

    /**
     * 7 档时段文案存储键（逗号分隔，顺序 = 凌晨,早上,上午,中午,下午,晚上,深夜）。
     *
     * <p>模块跑在 SystemUI 进程里、拿不到设置页的资源，所以文案必须由设置页按当前语言
     * 推给模块（随 {@link #ACTION_SET_MARK} 的 {@link #EXTRA_MARK_PERIODS}），再落到这里。</p>
     */
    public static final String MARK_PERIODS_KEY = "coloros_clock_seconds_mark_periods";

    /** 时段文案兜底（设置页还没推过时用：简化中文，正常路径不会走到）。 */
    public static final String MARK_PERIODS_FALLBACK = "凌晨,早上,上午,中午,下午,晚上,深夜";

    /** 时段个数：固定 7 档。 */
    public static final int MARK_PERIOD_COUNT = 7;

    /**
     * 通知栏（下拉通知面板）时间是否跟随状态栏：显秒 + 同样的逐位颜色 / 渐变。
     *
     * <p>默认关闭：面板时钟与状态栏时钟是不同控件（ColorOS 上是 qs_footer_clock / oplus_qs_clock），
     * 有些用户只想要状态栏显秒、不希望通知栏也跟着变，所以单独给一个开关。</p>
     */
    public static final String QS_CLOCK_ENABLED_KEY = "coloros_clock_seconds_qs_clock_enabled";

    /** 通知栏时间是否跟随状态栏（默认关闭）。 */
    public static boolean isQsClockEnabled(ContentResolver resolver) {
        try {
            return resolver != null
                    && Settings.Secure.getInt(resolver, QS_CLOCK_ENABLED_KEY, 0) == 1;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 写入「通知栏时间跟随状态栏」开关。 */
    public static void setQsClockEnabled(ContentResolver resolver, boolean enabled) {
        if (resolver == null) {
            return;
        }
        try {
            Settings.Secure.putInt(resolver, QS_CLOCK_ENABLED_KEY, enabled ? 1 : 0);
        } catch (Throwable ignored) {
        }
    }

    // ==================================================================
    // 状态栏图标整排渐变（vc401，默认关闭）
    // ==================================================================

    /**
     * 状态栏右侧图标是否跟随时间颜色：默认关闭。
     *
     * <p>开启后不是把每个图标内部画成渐变，而是按当前可见元素从左到右排在同一条时间色渐变上，
     * 每个元素取自身中心点对应的纯色；闹钟、网速文字、Wi-Fi、信号、电池增减时自动重排。</p>
     */
    public static final String STATUS_ICON_GRADIENT_KEY =
            "coloros_clock_seconds_status_icon_gradient";

    /** 状态栏图标整排渐变是否开启（默认关闭）。 */
    public static boolean isStatusIconGradientEnabled(ContentResolver resolver) {
        try {
            return resolver != null
                    && Settings.Secure.getInt(resolver, STATUS_ICON_GRADIENT_KEY, 0) == 1;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 写入「状态栏图标跟随时间颜色」开关。 */
    public static void setStatusIconGradientEnabled(ContentResolver resolver, boolean enabled) {
        if (resolver == null) {
            return;
        }
        try {
            Settings.Secure.putInt(resolver, STATUS_ICON_GRADIENT_KEY, enabled ? 1 : 0);
        } catch (Throwable ignored) {
        }
    }

    /** vc550：状态栏时间是否加粗：默认关闭（getInt(key,0)==0）。 */
    public static final String CLOCK_BOLD_KEY = "coloros_clock_seconds_clock_bold";

    public static boolean isClockBoldEnabled(ContentResolver resolver) {
        try {
            return resolver == null
                    || Settings.Secure.getInt(resolver, CLOCK_BOLD_KEY, 0) == 1;
        } catch (Throwable t) {
            return true;
        }
    }

    /** 写入「状态栏时间加粗」开关。 */
    public static void setClockBoldEnabled(ContentResolver resolver, boolean enabled) {
        if (resolver == null) {
            return;
        }
        try {
            Settings.Secure.putInt(resolver, CLOCK_BOLD_KEY, enabled ? 1 : 0);
        } catch (Throwable ignored) {
        }
    }

    /** 后缀是否开启（默认关闭）。 */
    public static boolean isMarkEnabled(ContentResolver resolver) {
        try {
            return resolver != null
                    && Settings.Secure.getInt(resolver, MARK_ENABLED_KEY, 0) == 1;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 写入后缀开关。 */
    public static void setMarkEnabled(ContentResolver resolver, boolean enabled) {
        if (resolver == null) {
            return;
        }
        try {
            Settings.Secure.putInt(resolver, MARK_ENABLED_KEY, enabled ? 1 : 0);
        } catch (Throwable ignored) {
        }
    }

    /** 读取附加内容模式；非法值回落到「时段」。 */
    public static int getMarkMode(ContentResolver resolver) {
        int mode;
        try {
            mode = resolver == null ? MARK_MODE_PERIOD
                    : Settings.Secure.getInt(resolver, MARK_MODE_KEY, MARK_MODE_PERIOD);
        } catch (Throwable t) {
            mode = MARK_MODE_PERIOD;
        }
        return mode >= 0 && mode < MARK_MODE_COUNT ? mode : MARK_MODE_PERIOD;
    }

    /** 写入附加内容模式（四选一）。 */
    public static void setMarkMode(ContentResolver resolver, int mode) {
        if (resolver == null) {
            return;
        }
        if (mode < 0 || mode >= MARK_MODE_COUNT) {
            mode = MARK_MODE_PERIOD;
        }
        try {
            Settings.Secure.putInt(resolver, MARK_MODE_KEY, mode);
        } catch (Throwable ignored) {
        }
    }

    /** vc709: 读取槽位；默认前缀空、后缀空（vc796: 不再把旧版时段默认带出来）。 */
    private static int readMarkSlot(ContentResolver resolver, String key, int fallback) {
        if (resolver == null) return fallback;
        try {
            int v = Settings.Secure.getInt(resolver, key, fallback);
            return v >= MARK_MODE_WEEKDAY && v < MARK_MODE_COUNT ? v : fallback;
        } catch (Throwable t) { return fallback; }
    }

    private static void writeMarkSlot(ContentResolver resolver, String key, int mode) {
        if (resolver == null) return;
        try {
            Settings.Secure.putInt(resolver, key,
                    mode >= MARK_MODE_WEEKDAY && mode < MARK_MODE_COUNT ? mode : MARK_SLOT_NONE);
        } catch (Throwable ignored) { }
    }

    public static int getMarkPrefixMode(ContentResolver resolver) {
        return readMarkSlot(resolver, MARK_PREFIX_MODE_KEY, MARK_SLOT_NONE);
    }

    public static int getMarkSuffixMode(ContentResolver resolver) {
        return readMarkSlot(resolver, MARK_SUFFIX_MODE_KEY, MARK_SLOT_NONE);
    }

    public static void setMarkPrefixMode(ContentResolver resolver, int mode) {
        writeMarkSlot(resolver, MARK_PREFIX_MODE_KEY, mode);
    }

    public static void setMarkSuffixMode(ContentResolver resolver, int mode) {
        writeMarkSlot(resolver, MARK_SUFFIX_MODE_KEY, mode);
    }

    /** 仅在新键不存在时迁移旧设置，绝不覆盖用户新设置；无任何旧配置时不默认时段。 */
    public static void migrateMarkSlots(ContentResolver resolver) {
        if (resolver == null) return;
        try {
            if (Settings.Secure.getInt(resolver, MARK_PREFIX_MODE_KEY, -999) != -999
                    && Settings.Secure.getInt(resolver, MARK_SUFFIX_MODE_KEY, -999) != -999) return;
        } catch (Throwable ignored) { }
        int prefix = MARK_SLOT_NONE, suffix = MARK_SLOT_NONE;
        try {
            int rawMode = Settings.Secure.getInt(resolver, MARK_MODE_KEY, -999);
            int rawPos = Settings.Secure.getInt(resolver, MARK_POSITION_KEY, -999);
            if (rawMode == -999 && rawPos == -999) {
                setMarkPrefixMode(resolver, MARK_SLOT_NONE);
                setMarkSuffixMode(resolver, MARK_SLOT_NONE);
                return;
            }
            int oldPos = rawPos == -999 ? MARK_POSITION_AFTER : rawPos;
            int oldMode = rawMode == -999 ? MARK_MODE_PERIOD : rawMode;
            if (oldMode < MARK_MODE_WEEKDAY || oldMode >= MARK_MODE_COUNT) oldMode = MARK_MODE_PERIOD;
            if (oldPos == MARK_POSITION_BEFORE) prefix = oldMode;
            else if (oldPos == MARK_POSITION_BOTH) { prefix = oldMode; suffix = oldMode; }
            else suffix = oldMode;
        } catch (Throwable t) { suffix = MARK_SLOT_NONE; }
        setMarkPrefixMode(resolver, prefix);
        setMarkSuffixMode(resolver, suffix);
    }

    /** 读取位置；默认在时间后面。 */
    public static int getMarkPosition(ContentResolver resolver) {
        try {
            int pos = resolver == null ? MARK_POSITION_AFTER
                    : Settings.Secure.getInt(resolver, MARK_POSITION_KEY, MARK_POSITION_AFTER);
            if (pos == MARK_POSITION_BEFORE) {
                return MARK_POSITION_BEFORE;
            }
            return pos == MARK_POSITION_BOTH ? MARK_POSITION_BOTH : MARK_POSITION_AFTER;
        } catch (Throwable t) {
            return MARK_POSITION_AFTER;
        }
    }

    /** 写入位置。 */
    public static void setMarkPosition(ContentResolver resolver, int position) {
        if (resolver == null) {
            return;
        }
        try {
            int value = position == MARK_POSITION_BEFORE ? MARK_POSITION_BEFORE
                    : (position == MARK_POSITION_BOTH ? MARK_POSITION_BOTH : MARK_POSITION_AFTER);
            Settings.Secure.putInt(resolver, MARK_POSITION_KEY, value);
        } catch (Throwable ignored) {
        }
    }

    /** 把滑块百分比夹到合法区间。 */
    public static int clampMarkSizePercent(int percent) {
        if (percent < MARK_SIZE_PERCENT_MIN) return MARK_SIZE_PERCENT_MIN;
        if (percent > MARK_SIZE_PERCENT_MAX) return MARK_SIZE_PERCENT_MAX;
        return percent;
    }

    /**
     * 存储值 → 百分比。vc596 之前的键只存 0（正常）/1（较小），这里把历史值迁移成
     * 100 / 62，老用户升级后观感不变；缺省值是新默认 100（与状态栏时间同大）。
     */
    public static int markSizePercentFromStored(int stored) {
        if (stored == MARK_SIZE_NORMAL) return MARK_SIZE_PERCENT_DEFAULT;
        if (stored == MARK_SIZE_SMALL) return MARK_SIZE_PERCENT_LEGACY_SMALL;
        return clampMarkSizePercent(stored);
    }

    /** 读取字号百分比；默认 100%（与状态栏时间同大）。 */
    public static int getMarkSizePercent(ContentResolver resolver) {
        try {
            int stored = resolver == null ? MARK_SIZE_PERCENT_DEFAULT
                    : Settings.Secure.getInt(resolver, MARK_SIZE_KEY, MARK_SIZE_PERCENT_DEFAULT);
            return markSizePercentFromStored(stored);
        } catch (Throwable t) {
            return MARK_SIZE_PERCENT_DEFAULT;
        }
    }

    /** 写入字号百分比（自动夹到 40..140）。 */
    public static void setMarkSizePercent(ContentResolver resolver, int percent) {
        if (resolver == null) {
            return;
        }
        try {
            Settings.Secure.putInt(resolver, MARK_SIZE_KEY, clampMarkSizePercent(percent));
        } catch (Throwable ignored) {
        }
    }

    /** 读取自定义文字（已去除首尾空白，最多 {@link #MARK_CUSTOM_MAX} 个字符）。 */
    /**
     * vc599: 时间前面位置的自定义文字；没单独设过就沿用旧键（升级前只有一套文案，
     * 当时选的是「前面」的用户不该突然变成空）。
     */
    public static String getMarkCustomTextBefore(ContentResolver resolver) {
        String text = null;
        try {
            text = resolver == null ? null
                    : Settings.Secure.getString(resolver, MARK_CUSTOM_BEFORE_KEY);
        } catch (Throwable ignored) {
            text = null;
        }
        String normalized = normalizeMarkCustomText(text);
        if (!normalized.isEmpty()) {
            return normalized;
        }
        return getMarkCustomText(resolver);
    }

    /** vc599: 写入时间前面位置的自定义文字。 */
    public static void setMarkCustomTextBefore(ContentResolver resolver, String text) {
        if (resolver == null) {
            return;
        }
        try {
            Settings.Secure.putString(resolver, MARK_CUSTOM_BEFORE_KEY,
                    normalizeMarkCustomText(text));
        } catch (Throwable ignored) {
        }
    }

    public static String getMarkCustomText(ContentResolver resolver) {
        String text = null;
        try {
            text = resolver == null ? null
                    : Settings.Secure.getString(resolver, MARK_CUSTOM_KEY);
        } catch (Throwable ignored) {
        }
        return normalizeMarkCustomText(text);
    }

    /** 清洗自定义文字：去换行/零宽字符/分隔符/数字，按 code point 截断，避免切裂 emoji。 */
    public static String normalizeMarkCustomText(String text) {
        if (text == null) {
            return "";
        }
        String cleaned = text.replace((char) 10, ' ').replace((char) 13, ' ').trim();
        StringBuilder sb = new StringBuilder(cleaned.length());
        for (int i = 0; i < cleaned.length();) {
            int cp = cleaned.codePointAt(i);
            i += Character.charCount(cp);
            if (cp == 0x200B || cp == 0xFEFF || cp == 0x200C || cp == 0x200D
                    || cp == 0x200E || cp == 0x200F) {
                continue;
            }
            if (cp == ':' || cp == '：' || Character.isDigit(cp)) {
                continue;
            }
            sb.appendCodePoint(cp);
        }
        String out = sb.toString().trim();
        int count = out.codePointCount(0, out.length());
        if (count <= MARK_CUSTOM_MAX) {
            return out;
        }
        return out.substring(0, out.offsetByCodePoints(0, MARK_CUSTOM_MAX));
    }

    /** 前后缀是否跟随时间颜色（默认关闭）。 */
    public static boolean isMarkColorEnabled(ContentResolver resolver) {
        try {
            return resolver != null
                    && Settings.Secure.getInt(resolver, MARK_COLOR_KEY, 0) == 1;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 写入前后缀颜色开关。 */
    public static void setMarkColorEnabled(ContentResolver resolver, boolean enabled) {
        if (resolver == null) {
            return;
        }
        try {
            Settings.Secure.putInt(resolver, MARK_COLOR_KEY, enabled ? 1 : 0);
        } catch (Throwable ignored) {
        }
    }

    /** 显秒关闭时是否隐藏时间前后缀内容页（默认关闭）。 */
    public static boolean isMarkHiddenWhenSecondsOff(ContentResolver resolver) {
        try {
            return resolver != null
                    && Settings.Secure.getInt(resolver, MARK_HIDE_WHEN_SECONDS_OFF_KEY, 0) == 1;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 写入「显秒关闭时隐藏内容页」开关。 */
    public static void setMarkHiddenWhenSecondsOff(ContentResolver resolver, boolean enabled) {
        if (resolver == null) {
            return;
        }
        try {
            Settings.Secure.putInt(resolver, MARK_HIDE_WHEN_SECONDS_OFF_KEY, enabled ? 1 : 0);
        } catch (Throwable ignored) {
        }
    }

    /** 纯函数：显秒主开关关闭且用户打开跟随开关时，前后缀内容页必须隐藏。 */
    public static boolean shouldHideMarkWhenSecondsOff(boolean hideWhenSecondsOff,
            boolean secondsEnabled) {
        return hideWhenSecondsOff && !secondsEnabled;
    }

    /** 年月日显示格式：2026/12/5（两行日期绘制的原始文本）。 */
    public static String formatMarkDate(java.util.Date date) {
        if (date == null) {
            return "";
        }
        return new java.text.SimpleDateFormat("yyyy/M/d", Locale.ROOT).format(date);
    }

    /** 写入自定义文字。 */
    public static void setMarkCustomText(ContentResolver resolver, String text) {
        if (resolver == null) {
            return;
        }
        try {
            Settings.Secure.putString(resolver, MARK_CUSTOM_KEY,
                    normalizeMarkCustomText(text));
        } catch (Throwable ignored) {
        }
    }

    /** 读取 7 档时段文案原始串（可能为空）。 */
    public static String getMarkPeriodsCsv(ContentResolver resolver) {
        String csv = null;
        try {
            csv = resolver == null ? null
                    : Settings.Secure.getString(resolver, MARK_PERIODS_KEY);
        } catch (Throwable ignored) {
        }
        return csv == null ? "" : csv;
    }

    /** 写入 7 档时段文案（设置页按当前语言生成）。 */
    public static void setMarkPeriods(ContentResolver resolver, String csv) {
        if (resolver == null || csv == null) {
            return;
        }
        try {
            Settings.Secure.putString(resolver, MARK_PERIODS_KEY, csv);
        } catch (Throwable ignored) {
        }
    }

    /**
     * 把时段文案串拆成固定长度 7 的数组；缺项 / 非法串用兜底文案补齐。
     * 不能只做 split 后直接用下标 —— 老版本写过的值可能只有 6 段，越界会崩在每秒渲染路径上。
     */
    public static String[] splitMarkPeriods(String csv) {
        String[] raw = (csv == null ? "" : csv).split(",");
        String[] fallback = MARK_PERIODS_FALLBACK.split(",");
        String[] out = new String[MARK_PERIOD_COUNT];
        for (int i = 0; i < MARK_PERIOD_COUNT; i++) {
            String v = i < raw.length ? raw[i].trim() : "";
            out[i] = v.isEmpty() ? fallback[i] : v;
        }
        return out;
    }

    /**
     * 小时（0~23）→ 时段下标。
     * <p>凌晨 0–4 / 早上 5–7 / 上午 8–10 / 中午 11–12 / 下午 13–17 / 晚上 18–22 / 深夜 23。</p>
     */
    public static int periodIndexForHour(int hour24) {
        if (hour24 < 0) {
            return 0;
        }
        if (hour24 < 5) {
            return 0;
        }
        if (hour24 < 8) {
            return 1;
        }
        if (hour24 < 11) {
            return 2;
        }
        if (hour24 < 13) {
            return 3;
        }
        if (hour24 < 18) {
            return 4;
        }
        if (hour24 < 23) {
            return 5;
        }
        return 6;
    }

    // ==================================================================
    // 六个数字位独立取色（时十 / 时个 / 分十 / 分个 / 秒十 / 秒个）
    // ==================================================================

    /** 可独立取色的数字位个数：时(2) + 分(2) + 秒(2)。 */
    public static final int DIGIT_COUNT = 6;

    /**
     * 哨兵值：该位「跟随系统」（不上色，继承系统时钟文字色）。
     *
     * <p>必须是 0 而不是 -1：预设里的纯白 {@code 0xFFFFFFFF} 在 int 上就是 -1，
     * 用 -1 当哨兵会让「跟随系统」与「纯白」再也分不开（设置页白色色块永远显示为选中）。</p>
     */
    public static final int DIGIT_COLOR_FOLLOW = 0;

    /** 每一位的颜色键（下标即 slot，见 {@link #slotOfChar}）。 */
    public static final String[] DIGIT_COLOR_KEYS = {
            "coloros_clock_seconds_digit_color_0",
            "coloros_clock_seconds_digit_color_1",
            "coloros_clock_seconds_digit_color_2",
            "coloros_clock_seconds_digit_color_3",
            "coloros_clock_seconds_digit_color_4",
            "coloros_clock_seconds_digit_color_5",
    };

    /** 六位颜色的中文位名（用于设置页摘要，如「时十」「秒个」）。 */
    public static final String[] DIGIT_LABELS = {"时十", "时个", "分十", "分个", "秒十", "秒个"};

    /**
     * 读取某一位的颜色。
     *
     * <p>兼容旧版：老用户只存过「小时颜色」单色键（{@link #HOUR_COLOR_KEY}），
     * 未写新的分位键时 0 号位（时十）回落到旧键，其余位默认「跟随系统」。</p>
     */
    public static int getDigitColor(ContentResolver resolver, int slot) {
        if (resolver == null || slot < 0 || slot >= DIGIT_COUNT) {
            return DIGIT_COLOR_FOLLOW;
        }
        if (Settings.Secure.getString(resolver, DIGIT_COLOR_KEYS[slot]) == null) {
            return slot == 0 ? getHourColor(resolver) : DIGIT_COLOR_FOLLOW;
        }
        return Settings.Secure.getInt(resolver, DIGIT_COLOR_KEYS[slot], DIGIT_COLOR_FOLLOW);
    }

    /** 写入某一位的颜色。0 号位同时写旧键，兼容浮窗/诊断等仍读 {@link #HOUR_COLOR_KEY} 的路径。 */
    public static void setDigitColor(ContentResolver resolver, int slot, int color) {
        if (resolver == null || slot < 0 || slot >= DIGIT_COUNT) {
            return;
        }
        Settings.Secure.putInt(resolver, DIGIT_COLOR_KEYS[slot], color);
        if (slot == 0) {
            setHourColor(resolver, color);
        }
    }

    /** 整套写入六位颜色（高级设置「我的预设」整组应用）。0 号位同步旧键，逐位规则同 {@link #setDigitColor}。 */
    public static void setDigitColorsBatch(ContentResolver resolver, int[] colors) {
        if (resolver == null || colors == null) {
            return;
        }
        for (int i = 0; i < DIGIT_COUNT && i < colors.length; i++) {
            setDigitColor(resolver, i, colors[i]);
        }
    }

    /** U-20261117a：整套写入六位「浅色副键」（浅色页签「我的预设」整组应用）。 */
    public static void setDigitLightColorsBatch(ContentResolver resolver, int[] colors) {
        if (resolver == null || colors == null) {
            return;
        }
        for (int i = 0; i < DIGIT_COUNT && i < colors.length; i++) {
            setDigitLightColor(resolver, i, colors[i]);
        }
    }

    /** 一次读出六位颜色（下标即 slot；-1 = 跟随系统）。 */
    public static int[] getDigitColors(ContentResolver resolver) {
        int[] colors = new int[DIGIT_COUNT];
        for (int i = 0; i < DIGIT_COUNT; i++) {
            colors[i] = getDigitColor(resolver, i);
        }
        return colors;
    }

    /**
     * 读取某一位「浅色背景用」的颜色。未设置（null）返回 {@code null}，调用方回落常规键
     * —— 老版本没有副键，回落即完全兼容。
     */
    public static Integer getDigitLightColor(ContentResolver resolver, int slot) {
        if (resolver == null || slot < 0 || slot >= DIGIT_COUNT) {
            return null;
        }
        String v = Settings.Secure.getString(resolver, digitLightKey(slot));
        if (v == null) {
            return null;
        }
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 写入某一位「浅色背景用」的颜色；传 {@code null} 清除该位副键（回落常规键）。 */
    public static void setDigitLightColor(ContentResolver resolver, int slot, Integer color) {
        if (resolver == null || slot < 0 || slot >= DIGIT_COUNT) {
            return;
        }
        Settings.Secure.putString(resolver, digitLightKey(slot),
                color == null ? null : String.valueOf(color));
    }

    /** 读取渐变端点「浅色背景用」颜色；未设置返回 {@code null}（回落常规键 / AUTO 语义）。 */
    public static Integer getGradientLightColor(ContentResolver resolver, boolean start) {
        if (resolver == null) {
            return null;
        }
        String v = Settings.Secure.getString(resolver, gradientLightKey(start));
        if (v == null) {
            return null;
        }
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 写入渐变端点「浅色背景用」颜色；传 {@code null} 清除。 */
    public static void setGradientLightColor(ContentResolver resolver, boolean start, Integer color) {
        if (resolver == null) {
            return;
        }
        Settings.Secure.putString(resolver, gradientLightKey(start),
                color == null ? null : String.valueOf(color));
    }

    /** 是否有任意一位配置了颜色（用于设置页摘要与诊断）。 */
    public static boolean hasAnyDigitColor(ContentResolver resolver) {
        for (int c : getDigitColors(resolver)) {
            if (c != DIGIT_COLOR_FOLLOW) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // 呼吸强度（用于选中色块的荧光呼吸光晕；6s 一个平滑明暗周期）
    // ------------------------------------------------------------------

    /** 呼吸周期（毫秒）：约 3 秒一次完整明暗往返（用户要求快一些）。 */
    public static final long BREATH_PERIOD_MS = 3_000L;

    /** 当前时刻的呼吸强度（0..1）：平滑余弦，明 → 暗 → 明。 */
    public static float breathIntensity(long nowMs) {
        double p = Math.floorMod(nowMs, BREATH_PERIOD_MS) / (double) BREATH_PERIOD_MS;
        return (float) ((1 - Math.cos(p * 2 * Math.PI)) / 2);
    }

    /** 秒级视图统一刷新相位：整秒后 20ms，避免浮窗 / 状态栏 / 预览互相差半拍。 */
    public static final long SECOND_TICK_GRACE_MS = 20L;

    /** 距下一次整秒刷新还应等待的毫秒数（恒 >= {@link #SECOND_TICK_GRACE_MS}）。 */
    public static long delayToNextSecond(long nowMillis) {
        long remain = 1000L - Math.floorMod(nowMillis, 1000L);
        return Math.max(SECOND_TICK_GRACE_MS, remain + SECOND_TICK_GRACE_MS);
    }

    /** 读取网络时间偏移（毫秒，网络 - 系统）。无记录时为 0（按系统时间显示）。 */
    public static long getNetOffset(ContentResolver resolver) {
        return Settings.Secure.getLong(resolver, NET_OFFSET_KEY, 0L);
    }

    /** 写入网络时间偏移（毫秒，网络 - 系统）。 */
    public static void setNetOffset(ContentResolver resolver, long offsetMs) {
        Settings.Secure.putLong(resolver, NET_OFFSET_KEY, offsetMs);
    }

    // ==================================================================
    // 浮窗几何记忆（SystemUI 进程内读写；普通应用进程读不到也写不进，需经广播）
    // ==================================================================

    /** 读取浮窗左上角 X（px）。未记忆返回 {@link #FLOAT_GEOMETRY_DEFAULT}。 */
    public static int getFloatX(ContentResolver resolver) {
        return Settings.Secure.getInt(resolver, FLOAT_X_KEY, FLOAT_GEOMETRY_DEFAULT);
    }

    /** 读取浮窗左上角 Y（px）。 */
    public static int getFloatY(ContentResolver resolver) {
        return Settings.Secure.getInt(resolver, FLOAT_Y_KEY, FLOAT_GEOMETRY_DEFAULT);
    }

    /** 读取浮窗宽（px）。 */
    public static int getFloatW(ContentResolver resolver) {
        return Settings.Secure.getInt(resolver, FLOAT_W_KEY, FLOAT_GEOMETRY_DEFAULT);
    }

    /** 读取浮窗高（px）。 */
    public static int getFloatH(ContentResolver resolver) {
        return Settings.Secure.getInt(resolver, FLOAT_H_KEY, FLOAT_GEOMETRY_DEFAULT);
    }

    /** 写入浮窗几何记忆（仅在 SystemUI 进程内调用，具备写入权限）。 */
    public static void setFloatGeometry(ContentResolver resolver,
                                        int x, int y, int w, int h) {
        Settings.Secure.putInt(resolver, FLOAT_X_KEY, x);
        Settings.Secure.putInt(resolver, FLOAT_Y_KEY, y);
        Settings.Secure.putInt(resolver, FLOAT_W_KEY, w);
        Settings.Secure.putInt(resolver, FLOAT_H_KEY, h);
    }

    /** 清除浮窗几何记忆（恢复默认尺寸/位置）。 */
    public static void clearFloatGeometry(ContentResolver resolver) {
        Settings.Secure.putInt(resolver, FLOAT_X_KEY, FLOAT_GEOMETRY_DEFAULT);
        Settings.Secure.putInt(resolver, FLOAT_Y_KEY, FLOAT_GEOMETRY_DEFAULT);
        Settings.Secure.putInt(resolver, FLOAT_W_KEY, FLOAT_GEOMETRY_DEFAULT);
        Settings.Secure.putInt(resolver, FLOAT_H_KEY, FLOAT_GEOMETRY_DEFAULT);
    }

    // ==================================================================
    // 纯函数（可单元测试，不依赖 Android 运行时）
    // ==================================================================

    /** 归一化切换手势：旧版「长按切换」(1) 与任何非法值统一归为单击 (0)。 */
    public static int normalizeGesture(int gesture) {
        return (gesture == GESTURE_DOUBLE_TAP) ? GESTURE_DOUBLE_TAP : GESTURE_CLICK;
    }

    /** 秒数补零后缀：例如 7 → ":07"；越界值按 0 处理。 */
    public static String secondsSuffix(int second) {
        int s = second;
        if (s < 0 || s > 59) {
            s = 0;
        }
        return String.format(Locale.US, ":%02d", s);
    }

    private static final java.util.regex.Pattern CLOCK_SPAN =
            java.util.regex.Pattern.compile("\\d{1,2}[:：]\\d{2}(?:[:：]\\d{2})?");

    /**
     * 文本下标 → 数字位 slot（0 时十 / 1 时个 / 2 分十 / 3 分个 / 4 秒十 / 5 秒个）。
     *
     * <p>vc791 H7: 先在整串中定位 HH:mm(:ss) 时间段，再只在该段里按冒号分三个字段；
     * 时间后的日期占位、自定义数字不再把秒位顶成「秒十」。没有时间段时退回旧算法。</p>
     *
     * @param text  时钟文本（可带时间前缀/后缀）
     * @param index 字符下标
     * @return 0..5；非数字字符、冒号或不在时间段内时返回 -1
     */
    public static int slotOfChar(CharSequence text, int index) {
        if (text == null || index < 0 || index >= text.length()) {
            return -1;
        }
        java.util.regex.Matcher m = CLOCK_SPAN.matcher(text);
        int timeStart = -1;
        int timeEnd = -1;
        while (m.find()) {
            if (index >= m.start() && index < m.end()) {
                timeStart = m.start();
                timeEnd = m.end();
                break;
            }
            if (timeStart < 0) {
                timeStart = m.start();
                timeEnd = m.end();
            }
        }
        if (timeStart >= 0) {
            return slotOfChar(text, index, timeStart, timeEnd);
        }
        return slotOfChar(text, index, 0, text.length());
    }

    /** vc791 H7: 在已知时间区间 timeStart..timeEnd 内计算 slot；区间外一律 -1。 */
    public static int slotOfChar(CharSequence text, int index, int timeStart, int timeEnd) {
        if (text == null || index < 0 || index >= text.length()) {
            return -1;
        }
        int from = Math.max(0, timeStart);
        int to = Math.min(text.length(), timeEnd);
        if (index < from || index >= to || to <= from) {
            return -1;
        }
        if (!Character.isDigit(text.charAt(index))) {
            return -1;
        }
        int field = 0;
        for (int i = from; i < index; i++) {
            if (isFieldSeparator(text.charAt(i))) {
                field++;
            }
        }
        if (field > 2) {
            return -1;
        }
        int start = index;
        while (start > from && !isFieldSeparator(text.charAt(start - 1))) {
            start--;
        }
        int end = index;
        while (end + 1 < to && !isFieldSeparator(text.charAt(end + 1))) {
            end++;
        }
        int digits = 0;
        int posInField = -1;
        for (int i = start; i <= end; i++) {
            if (Character.isDigit(text.charAt(i))) {
                if (i == index) {
                    posInField = digits;
                }
                digits++;
            }
        }
        if (posInField < 0) {
            return -1;
        }
        // 单位数小时（如 9:41）没有十位，那一位置就是「时个位」。
        int effective = (field == 0 && digits == 1) ? 1 : Math.min(Math.max(posInField, 0), 1);
        return field * 2 + effective;
    }

    /** 字段分隔符：半角与全角冒号。 */
    private static boolean isFieldSeparator(char c) {
        return c == ':' || c == '：';
    }

}
