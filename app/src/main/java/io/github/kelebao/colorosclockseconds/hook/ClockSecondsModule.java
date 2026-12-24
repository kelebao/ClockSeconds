package io.github.kelebao.colorosclockseconds.hook;
import io.github.kelebao.colorosclockseconds.GradientShaderFactory;


import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.CharacterStyle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.text.SimpleDateFormat;
import java.text.DateFormatSymbols;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

import io.github.kelebao.colorosclockseconds.BuildConfig;
import io.github.kelebao.colorosclockseconds.ClockSecondsConfig;
import io.github.kelebao.colorosclockseconds.ColonLiftSpan;
import io.github.kelebao.colorosclockseconds.GradientTextSpan;

/**
 * 状态栏时钟显秒模块（legacy Xposed API，参考 {@code io.github.betterclock} 的稳妥范式）。
 *
 * <p><b>为什么这样写不会让 SystemUI 崩溃：</b>旧版 hook 了 ColorOS 私有的
 * {@code getSmallTime}/{@code updateClock} 并改其返回文本，破坏了系统内部状态，在 ColorOS 15
 * 上反复抛异常、触发 LSPosed 安全模式。本版改为 hook 稳定的 {@link TextView#setText}（after）
 * 与 {@link TextView#onDraw}（before）——在系统<em>已经设好</em>文本之后才覆写显示，绝不改动
 * 系统的渲染流程，因此不会破坏内部状态、不会崩溃。</p>
 *
 * <p><b>小时十位数红色样式：</b>本模块把状态栏时钟「小时的十位数」标红
 * （例如 {@code 13} 的 {@code 1}、{@code 05} 的 {@code 0}），其余文字（分钟、秒）保持系统原色。
 * 实现方式是在覆写后的文本上给十位数那一个字符追加一段红色 {@code ForegroundColorSpan}；
 * 追加的 {@code :ss} 不标红，跟随系统时钟文字色。单位数小时（如 {@code 9:45}）无十位，不标红。</p>
 *
 * <p><b>不阻碍下拉状态栏：</b>切换手势改为 hook 系统全局的 {@link View#dispatchTouchEvent}，
 * 仅当按下点落在已识别时钟的屏幕边界内、且几乎无位移（点击）或按住 500ms（长按）时才切换显秒；
 * 模块<em>不消费</em>任何触摸事件，下拉等滑动手势原样交给系统，正常拉下通知栏。</p>
 *
 * <p><b>识别时钟：</b>不绑定任何厂商私有实现类，只按「资源名 + 类名」判断是否为状态栏时钟，
 * 并排除锁屏 / AOD / 日期 / 分隔符等无关控件。规则经 ColorOS 15 真机验证，同时包含 AOSP
 * 风格类名，可在小米、荣耀、vivo 等其它厂商机型上尝试生效。</p>
 */
public final class ClockSecondsModule implements IXposedHookLoadPackage {

    private static final String SYSTEM_UI = "com.android.systemui";
    private static final String LOG_PREFIX = "ColorOSClockSeconds: ";

    /**
     * ColorOS 17 原生显秒控制器：ColorOS 17 起系统自带「状态栏显示秒」能力，
     * 但默认会在 5 分钟后自动关闭。类名见 ColorOS 17 实机（oplus 私有实现）。
     */
    private static final String NATIVE_SECONDS_CONTROLLER =
            "com.oplus.systemui.statusbar.clock.ClockSecondsController";
    /** ColorOS 17 原生显秒开关（{@code Settings.Secure} 键，1 = 开）。 */
    private static final String NATIVE_SECONDS_SETTING = "oplus_status_bar_clock_seconds_mode";
    /** 是否检测到并挂上了 ColorOS 17 原生显秒控制器（仅 SystemUI 进程内有效）。 */
    private static volatile boolean sNativeSeconds;

    /**
     * ColorOS 16/17 的 Oplus 时钟实现：{@code setTextWithRedOneStyle} 会在每次时钟更新
     * （{@code Clock#updateClock}）和状态栏明暗变化（{@code Clock#onDarkChanged}）时重设文本，
     * 并带上系统自己的「红1」样式。它是覆盖我们自定义小时色的主要来源。
     */
    private static final String OPLUS_CLOCK_EX = "com.oplus.systemui.common.clock.OplusClockExImpl";

    /** 小时十位数颜色：可在设置页自定义，默认 Material Red 500（见 ClockSecondsConfig）。 */
    private static final int HOUR_COLOR_FALLBACK = ClockSecondsConfig.HOUR_COLOR_DEFAULT;

    /**
     * 六位数字颜色缓存（下标 = slot，-1 = 跟随系统）。{@code null} = 尚未加载。
     *
     * <p>每次写时钟都要用颜色，若每帧读 6 个 Secure 键会产生大量 binder 往返；因此进程内缓存，
     * 仅在首次使用与收到 {@code SET_DIGIT_COLOR / SET_HOUR_COLOR} 广播时刷新。</p>
     */
    private static volatile int[] sDigitColors;

    /** 渐变开关缓存（与六位颜色同批重读，避免每秒额外 binder）。 */
    private static volatile boolean sGradientOn;
    /** vc550：状态栏时间加粗开关缓存（默认关，与颜色同批重读）。 */
    private static volatile boolean sClockBoldOn = false;
    /** vc625: 字体能力检测——只有第三方字体数字不等宽时才补偿秒数段。 */
    private static volatile float sFontDigitSpreadPx = -1f;
    private static volatile boolean sFontTnumEffective = true;
    private static volatile int sFontSecondsPadCount;
    private static volatile int sFontFixedAdvanceCount;
    private static volatile int sFontUnstableFrames;
    /** vc627: 显秒开关被谁改变的只读事件环形记录（诊断用）。 */
    private static final int SECONDS_EVENTS_MAX = 80;
    private static final Object SECONDS_EVENT_LOCK = new Object();
    private static final java.util.ArrayDeque<org.json.JSONObject> SECONDS_EVENTS =
            new java.util.ArrayDeque<org.json.JSONObject>();
    /** 渐变端点色缓存（{@code GRADIENT_COLOR_AUTO} = 跟随首位 / 末位数字）。 */
    private static volatile int sGradientStart = ClockSecondsConfig.GRADIENT_COLOR_AUTO;
    private static volatile int sGradientEnd = ClockSecondsConfig.GRADIENT_COLOR_AUTO;
    /** 渐变方向缓存（0..9，t6 十方向；旧 0 水平 / 1 竖直 / 2 对角语义不变）。 */
    private static volatile int sGradientDir;

    /** 明暗自适应开关缓存：开启后浅色背景改用 _light 副键的颜色（issue #11）。 */
    private static volatile boolean sAdaptiveColor;

    /** 六位「浅色背景用」颜色缓存；null = 该位未设浅色（回落常规键）。 */
    private static volatile Integer[] sDigitLightColors;

    /** 渐变端点「浅色背景用」颜色缓存；null = 未设（回落常规键 / AUTO 语义）。 */
    private static volatile Integer sGradStartLight;
    private static volatile Integer sGradEndLight;
    // U-20261115⑩：浅色副键调色板仅在用户于高级设置浅色页签主动设置过颜色后才启用；
    // 未启用时忽略所有 *_light 副键，旧版本/测试残留的副键不再遮蔽常规键（浅色改色不生效根因）。
    private static volatile boolean sLightPaletteUsed;

    /**
     * 「通知栏（下拉面板）时间跟随状态栏」开关缓存（默认关闭）。
     *
     * <p>关闭时面板时钟完全由系统自己画，我们连 setText 都不接管 —— 这是用户可选的独立开关。</p>
     */
    private static volatile boolean sQsClockOn;

    /**
     * 「锁屏时间跟随状态栏」开关缓存（默认关闭）。
     *
     * <p>ColorOS 的锁屏大时钟不是单个 TextView，而是「时十 / 时个 / 冒号 / 分」四个 TextView，
     * 所以这里接管的是这四个视图：给「分」追加秒，四个视图统一上色。</p>
     */

    /** 时间前后缀缓存（内容 / 位置 / 字号 / 文案）：与颜色同批重读，每秒渲染路径零 binder。 */
    private static volatile boolean sMarkLoaded;
    private static volatile boolean sMarkOn;
    private static volatile int sMarkMode = ClockSecondsConfig.MARK_MODE_PERIOD;
    /** vc709: 前缀 / 后缀槽位只读缓存；第一步先记录，不改渲染。 */
    private static volatile int sMarkPrefixMode = ClockSecondsConfig.MARK_SLOT_NONE;
    private static volatile int sMarkSuffixMode = ClockSecondsConfig.MARK_SLOT_NONE;
    private static volatile int sMarkLayout = ClockSecondsConfig.MARK_LAYOUT_CLASSIC;
    private static volatile int sMarkPosition = ClockSecondsConfig.MARK_POSITION_AFTER;
    /** vc598: 最近一次真正应用到状态栏的前后缀字号（运行诊断里核对「有没有生效」）。 */
    private static volatile int sMarkDiagPercent = -1;
    private static volatile int sMarkDiagClockPx = -1;
    private static volatile int sMarkDiagMarkPx = -1;
    private static volatile boolean sMarkDiagFit;
    private static volatile long sMarkDiagAt;
    /** vc608: 解锁/亮屏那次回补的现场证据（用户手机不在身边时靠它远程判断）。 */
    private static volatile long sUnlockAt;
    private static volatile String sUnlockBefore = "";
    private static volatile String sUnlockAfter = "";
    private static volatile boolean sUnlockBar;
    private static volatile boolean sUnlockEnabled;
    private static volatile boolean sUnlockWrote;
    private static volatile int sUnlockCount;

    /** vc596: 附加文字字号百分比（100 = 与状态栏时间同大）。 */
    private static volatile int sMarkPercent = ClockSecondsConfig.MARK_SIZE_PERCENT_DEFAULT;
    private static volatile String sMarkCustom = "";
    /** vc599: 时间「前面」位置的自定义文字（与 sMarkCustom 各自独立）。 */
    private static volatile String sMarkCustomBefore = "";
    private static volatile boolean sMarkColor = false;
    /** vc811: 显秒关闭时隐藏前后缀内容页；默认关闭，保持旧行为。 */
    private static volatile boolean sMarkHideWhenSecondsOff = false;
    /** 年月日文案按天缓存：秒级渲染每秒都调 DateFormat 会产生无谓分配。 */
    private static volatile int sMarkDateKey = -1;
    private static volatile String sMarkDateText = "";
    /** vc780: 农历月日文案按天缓存；非中文语言也固定中文农历。 */
    private static volatile int sMarkLunarKey = -1;
    private static volatile String sMarkLunarText = "";
    private static volatile String[] sMarkPeriods =
            ClockSecondsConfig.MARK_PERIODS_FALLBACK.split(",");
    /** 无上色目标时复用的空数组（避免每帧分配）。 */
    private static final int[] NO_STARTS = new int[0];

    /** 进程内缓存的显秒开关（默认开启）；点击切换与首次遇到时钟时刷新。 */
    private static volatile boolean sSecondsEnabled;

    // ---------------- 自定义任务（定时显秒 / 定时关秒） ----------------

    /** 任务列表（Secure 里的 JSON，见 {@link io.github.kelebao.colorosclockseconds.ClockTask}）。 */
    private static volatile List<io.github.kelebao.colorosclockseconds.ClockTask> sTasks =
            Collections.emptyList();
    /** 当前是否有任务窗口生效（vc250 起只剩「显秒」动作，「关闭显秒」已删除）。 */
    private static volatile boolean sTaskShow;
    /** 应用任务配色需要 Context（reloadDigitColors/refreshClockNow），evaluateTasks 没有现成参数，自存一份。 */
    private static volatile Context sAppContext;
    /** 换配色任务当前窗口内已应用过的任务 id；离开窗口移除标记。SystemUI 重启后窗口内会重应用一次（值相同，无害）。 */
    private static final java.util.HashSet<Long> sColorApplied = new java.util.HashSet<>();
    /** 多套配色方案的轮换计数（按任务 id），内存态即可，SystemUI 重启后从头轮换。 */
    private static final java.util.HashMap<Long, Long> sSchemeTick = new java.util.HashMap<>();
    /** 「任务进行中」提示文案，由设置页按当前系统语言推送（模块自己的资源在 SystemUI 进程里取不到）。 */
    private static volatile String sToastTaskText;
    private static android.os.Handler sTaskHandler;

    /**
     * 生效中的显秒状态 = 总开关 {@link #sSecondsEnabled} 叠加任务窗口。
     * 所有「要不要显示秒」的判断都必须走这里，不要直接读 {@link #sSecondsEnabled}。
     */
    private static boolean secondsOn() {
        if (sTaskShow) {
            return true;
        }
        return sSecondsEnabled;
    }
    private static volatile boolean sStateLoaded;
    /** 配置广播接收器是否已注册（只注册一次）。 */
    private static volatile boolean sConfigReceiverRegistered;
    private static final Object CONFIG_RECEIVER_LOCK = new Object();

    /** 正在接管刷新的时钟视图 -> 其 1 秒定时器（弱键，视图回收后自动消失）。 */
    private static final WeakIdentityMap<TextView, ClockTicker> ACTIVE =
            new WeakIdentityMap<>();

    /** 仅 DEBUG：span 探针节流表（每个时钟最多 ~1 次/秒 dump，避免刷屏）。 */
    private static final Map<TextView, Long> SPAN_DUMP_AT =
            Collections.synchronizedMap(new WeakHashMap<TextView, Long>());
    /** 已做过一次性配置（宽度 + 切换监听）的视图，避免重复配置。 */
    private static final WeakIdentitySet<TextView> CONFIGURED =
            new WeakIdentitySet<>();
    /**
     * 系统给出的「无秒原始文本」。系统时钟文字色（非 Span）让追加的 {@code :ss} 自动同色，
     * 因此红色与 12/24 制都跟随系统，无需自己构造格式化器。
     */
    /** vc610: 每个时钟视图最近一次的系统文字色，用于检测深浅色切换。 */
    private static final WeakIdentityMap<TextView, Integer> LAST_SYS_COLOR =
            new WeakIdentityMap<>();

    private static final WeakIdentityMap<TextView, CharSequence> BASE_TEXT =
            new WeakIdentityMap<>();
    /**
     * 我们上次写入的「可见文本」（去掉零宽空格）。用于区分：
     * 可见文本没变却没颜色 = 真掉色（被洗）；可见文本变了 = 正常分钟跳变。只有前者才续期兜底窗口。
     */
    /** 配置变化后强制重写一次文本（否则幂等短路会让新 span / 新周期不生效）。 */
    private static volatile boolean sForceRewrite;

    private static final Map<TextView, String> LAST_WRITTEN =
            Collections.synchronizedMap(new WeakHashMap<TextView, String>());

    /**
     * 状态栏时钟视图（首次识别后缓存）与其当前屏幕边界。ColorOS 上通知面板会拦截状态栏区域的触摸，
     * 时钟自身的 {@code OnTouchListener} 收不到事件；因此改用「全局 hook {@code View.dispatchTouchEvent} +
     * 边界命中」来检测点击/长按，时钟视图本身不消费触摸，下拉通知栏照常。
     */
    private static volatile TextView sClockView;
    private static final android.graphics.Rect sClockRect = new android.graphics.Rect();
    private static final Object sClockRectLock = new Object();

    // ===== vc401：状态栏右侧图标整排渐变 =====
    /** 设置页开关的模块侧缓存（默认关闭；广播 / 首次 reload 时同步）。 */
    private static volatile boolean sStatusIconGradientOn;
    /** 采集到的状态栏右侧叶子控件（ImageView / TextView），弱引用避免持有系统 View。 */
    private static final WeakIdentitySet<View> STATUS_ICON_VIEWS = new WeakIdentitySet<View>();
    /** vc474: 只有确认属于状态图标行的 View 才允许在面板里上色；通知正文/磁贴标签天然不在集合里。
     *  每轮采集重建一次，绘制层只做 O(1) contains，不再逐帧遍历祖先。 */
    private static final java.util.Set<View> STATUS_ICON_ROW_MEMBERS =
            java.util.Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
    /** 本轮已成功上色的控件，诊断里区分「抓到了但没上色」。 */
    private static final WeakIdentitySet<View> STATUS_ICON_TINTED = new WeakIdentitySet<View>();
    /** vc631: 充电切换像素级只读诊断，不改 View/Paint/Settings。 */
    private static final int BATTERY_TOGGLE_SNAPSHOT_MAX = 30;
    private static final Object BATTERY_TOGGLE_LOCK = new Object();
    private static final java.util.ArrayDeque<org.json.JSONObject> BATTERY_TOGGLE_SNAPSHOTS =
            new java.util.ArrayDeque<org.json.JSONObject>();
    private static int sLastChargingForDiag = -1;
    private static long sLastChargingDiagChangeAt;
    private static int sChargingDiagTransitionCount;
    private static final WeakHashMap<View, Integer> STATUS_ICON_DRAW_COLORS = new WeakHashMap<View, Integer>();
    /** vc457: per-icon draw-hit count. Mapping a colour is NOT proof it reached the screen. */
    private static final WeakHashMap<View, Integer> STATUS_ICON_DRAW_HITS = new WeakHashMap<View, Integer>();
    /** G20: hue class of the LAST actually-drawn composed bitmap per View.
     *  0 = not colourful, 1 = red-dominant, 2 = blue-dominant, 3 = other hue.
     *  Mapping colour drifting back does NOT repaint a static battery View; when the
     *  drawn hue class differs from the newly mapped colour's class the signature must
     *  change so the ticker forces a real invalidate. */
    private static final WeakHashMap<View, Integer> STATUS_ICON_DRAWN_HUE = new WeakHashMap<View, Integer>();
    /** G22: the row members that were actually painted last.  On the switch pass the shade
     *  rebuild empties and refills STATUS_ICON_VIEWS (proved: views=23->6), so the fresh list
     *  is not what is on screen; a repaint has to target these instead. */
    private static volatile List<View> sStatusIconPaintedMembers = new ArrayList<View>();
    /** G21: on-screen rect of the battery container for the current row pass. Any View whose
     *  bitmap overlaps this rect paints the battery the user actually sees; logging its real
     *  hue proves WHO draws the red battery region instead of inferring it from the row list. */
    private static final android.graphics.Rect STATUS_ICON_BATTERY_RECT = new android.graphics.Rect();
    private static volatile boolean sStatusIconBatteryRectValid = false;
    /** vc466: cheap-gate / cached-classification counters for honest performance diagnosis. */
    private static volatile long sStatusIconDrawCheapSkips;
    private static volatile long sStatusIconDrawClassFastHits;
    /** vc433: charging bolt is painted as near-black pixels inside the battery View.
     *  Remember the row colour applied there so the diagnostic can prove the bolt is tinted. */
    private static final WeakHashMap<View, Integer> STATUS_ICON_BOLT_COLORS = new WeakHashMap<View, Integer>();
    /** vc670: 只读记录每次图标行 anchor/成员/宽度，定位 243/91 band 交替。 */
    private static final int SIC_ROW_TRACE_MAX = 120;
    private static final Object SIC_ROW_TRACE_LOCK = new Object();
    private static final java.util.ArrayDeque<org.json.JSONObject> SIC_ROW_TRACE =
            new java.util.ArrayDeque<org.json.JSONObject>();
    /** vc673: 状态栏行边界 2 秒滑动窗口；避免成员采集抖动，也避免启动瞬态被永久锁定。 */
    private static final Object SIC_ROW_BOUNDS_LOCK = new Object();
    private static final long SIC_ROW_WINDOW_MS = 2000L;
    private static final int SIC_ROW_SAMPLE_MAX = 64;
    private static final long[] sRowSampleAt = new long[SIC_ROW_SAMPLE_MAX];
    private static final int[] sRowSampleLeft = new int[SIC_ROW_SAMPLE_MAX];
    private static final int[] sRowSampleRight = new int[SIC_ROW_SAMPLE_MAX];
    private static int sRowSampleCount = 0;
    private static int sStatusIconOrientation = -1;
    /** vc809: just changed orientation -> do not seed the new band with old-orientation screen coords. */
    private static boolean sStatusIconOrientationReset = false;
    /** vc476: 充电态 number/TextView 与电池体分离，单独缓存后在绘制时压暗，恢复数字对比。 */
    private static final WeakIdentitySet<View> STATUS_ICON_BATTERY_NUMBERS = new WeakIdentitySet<View>();
    /** vc805: battery percentage TextViews whose current text colour was set to white by us. */
    private static final WeakIdentitySet<TextView> STATUS_BATTERY_TEXT_FORCED_WHITE =
            new WeakIdentitySet<TextView>();
    /** vc805: original background of battery text views before we made it transparent. */
    private static final WeakHashMap<TextView, android.graphics.drawable.Drawable>
            STATUS_BATTERY_TEXT_ORIG_BG = new WeakHashMap<>();
    /** vc632: 只读记录电池本体/闪电的字形提取分支与像素数，供导出诊断确认数字层未被误判。 */
    private static final WeakHashMap<View, org.json.JSONObject> BATTERY_GLYPH_DIAG =
            new WeakHashMap<View, org.json.JSONObject>();
    /** vc634: 只读记录时钟触摸/clock_tap，定位误关显秒。 */
    private static final int CLOCK_EVENT_TRACE_MAX = 100;
    private static final Object CLOCK_EVENT_LOCK = new Object();
    private static final java.util.ArrayDeque<org.json.JSONObject> CLOCK_EVENT_TRACE =
            new java.util.ArrayDeque<org.json.JSONObject>();
    /** vc659: 同一 MotionEvent 会沿 View 树多次进入 dispatchTouchEvent，诊断只记一次。 */
    private static volatile String sLastClockEventSignature = "";
    private static volatile long sLastClockEventSignatureAt = 0L;
    private static volatile org.json.JSONObject sLastClockMotion = null;
    /** vc662: 只读记录每次时钟写入的视图身份与宽度，定位 10~19 图标抖动。 */
    private static final int CLOCK_WIDTH_TRACE_MAX = 160;
    private static final Object CLOCK_WIDTH_TRACE_LOCK = new Object();
    private static final java.util.ArrayDeque<org.json.JSONObject> CLOCK_WIDTH_TRACE =
            new java.util.ArrayDeque<org.json.JSONObject>();
    /** vc660: App 内部滚动事件日志；远程用户无需 adb，导出诊断时一并带出。 */
    private static final String CLOCK_LOG_DIR = "clockEventLog";
    private static final String CLOCK_LOG_FILE = "events.jsonl";
    private static final int CLOCK_LOG_MAX_BYTES = 1024 * 1024;
    private static final int CLOCK_LOG_DIAG_LINES = 500;
    private static final Paint STATUS_ICON_LAYER_PAINT = new Paint();
    private static final WeakHashMap<View, Integer> STATUS_ICON_ORIG_TEXT_COLORS = new WeakHashMap<View, Integer>();
    /** vc403：整排共享的色带配置；绘制层按各 View 的 canvas 偏移重建 shader，图标内部也是同一条渐变。 */
    private static volatile int[] STATUS_ICON_GRAD_STOPS;
    private static volatile int STATUS_ICON_GRAD_DIR;
    private static volatile int STATUS_ICON_GRAD_LEFT;
    private static volatile int STATUS_ICON_GRAD_TOP;
    private static volatile int STATUS_ICON_GRAD_W;
    private static volatile int STATUS_ICON_GRAD_H;
    /** vc475: 线性渐变时图标色带的「一个完整周期」= 时钟文字实测宽度（与 GradientTextSpan 同口径），
     *  由 MIRROR 平铺整排；0 表示不适用（单色模式 / 径向扫掠特效），回退整排行宽（vc474 行为）。 */
    private static volatile float STATUS_ICON_GRAD_PERIOD;
    /** vc418: cached gradient band bitmap for instant colouring of newly created icons. */
    private static volatile Bitmap STATUS_ICON_GRAD_BAND;
    private static boolean sStatusIconDrawHooked;
    private static int sStatusIconDrawHitCount;
    private static final WeakHashMap<View, ColorStateList> ORIG_STATUS_TEXT_COLORS =
            new WeakHashMap<View, ColorStateList>();
    private static final WeakHashMap<View, ColorFilter> ORIG_STATUS_COLOR_FILTERS =
            new WeakHashMap<View, ColorFilter>();
    private static Handler sStatusIconHandler;
    private static Runnable sStatusIconTicker;
    private static volatile boolean sStatusIconTickerScheduled;
    private static volatile boolean sStatusIconRefreshScheduled;
    private static long sLastStatusIconPanelTouch = 0L;
    private static int sStatusIconNewHits;
    /** vc445: notification icons (user app content) rejected by the blacklist. */
    private static int sStatusIconNotifBlocked;
    /** vc445: notification icons that were tinted by the previous build (diagnostic). */
    private static volatile int sStatusIconNotifTinted;
    /** vc451: strict mode — unknown leaf views are skipped instead of being blindly tinted. */
    private static int sStatusIconUnknownSkipped;
    /** vc452: 横屏通知栏/控制中心顶部复制状态栏的同一排系统图标。 */
    private static volatile boolean sStatusIconPanelMode;
    private static volatile boolean sStatusIconPanelFound;
    private static volatile View sStatusIconPanelRoot;
    /** vc452: 面板关闭后诊断仍能回看最后一次横屏面板图标快照。 */
    private static volatile org.json.JSONObject sStatusIconPanelSnapshot;
    private static volatile long sStatusIconPanelSnapshotAt;
    /** vc628: 远程用户按“运行诊断→锁屏”后延迟抓取的锁屏电池数字只读快照。 */
    private static volatile org.json.JSONObject sLockscreenBatterySnapshot;
    private static volatile long sLockscreenBatterySnapshotAt;
    private static void noteStatusIconStructuralSkip() {
        if (BuildConfig.ENABLE_DIAGNOSTICS) sStatusIconStructuralSkipped++;
    }

    private static void noteStatusIconUnknownSkip() {
        if (BuildConfig.ENABLE_DIAGNOSTICS) sStatusIconUnknownSkipped++;
    }

    private static final WeakHashMap<View, String> STATUS_ICON_SKIP_REASONS =
            new WeakHashMap<View, String>();
    /** vc454: structural classification: icon ROWS are recognised; individual icon names are not. */
    private static volatile String sStatusIconRowHostRes = "";
    private static volatile String sStatusIconRowHostCls = "";
    private static volatile String sStatusIconRowHostBasis = "";
    private static int sStatusIconStructuralSkipped;
    private static int sStatusIconCompositeCount;
    // vc417: views newly created by SystemUI (charging/alarm/battery) that were not
    // returned by the normal leaf scan; force them into the next gradient pass.
    private static final java.util.Set<View> STATUS_ICON_PENDING =
            java.util.Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
    private static volatile String sStatusIconLastSignature;
    /** vc476: 颜色/预设类广播到达后置位，强制下一轮采集即使签名未变也重绘整行（静态电池 View 不会自己 invalidate）。 */
    private static volatile boolean sStatusIconForceRepaint;
    /** vc702: hue-mismatch 的整根 requestLayout 最多 1.5 秒一次，避免每轮 force。 */
    private static long sLastHueForceAt = 0L;
    // 诊断用：记录最近一次按下的坐标、时间与命中结论（供「运行诊断」一次性输出，无需逐条翻 logcat）。
    private static float sLastTouchX = -1, sLastTouchY = -1;
    private static long sLastTouchTime = 0L;
    private static boolean sLastHit = false;
    /** vc791: 同一个 MotionEvent 会沿 View 树多次经过 dispatchTouchEvent，只处理第一次。 */
    private static long sLastHandledTouchEventTime = -1L;
    private static int sLastHandledTouchAction = -1;
    /** vc791: 每次 ACTION_DOWN 读取一次手势设置，后续 MOVE/UP 复用。 */
    private static int sTouchGesture = ClockSecondsConfig.GESTURE_CLICK;

    // ===== vc373：掉色事件环形记录（测试包给明细，正式包只留计数）=====
    /** 小时颜色总开关缓存：渲染热路径与掉色判定共用，不再每次打 binder。 */
    private static volatile boolean sHourColorOn = true;
    /** vc766: 数字字形模式，0=tnum / 1=tnum+'zero' 0 / 2=比例数字。 */
    private static volatile int sFontFeatureMode = ClockSecondsConfig.FONT_FEATURE_MODE_TNUM;
    private static final int LOSS_EVENTS_MAX = 50;
    private static final java.util.ArrayDeque<org.json.JSONObject> LOSS_EVENTS =
            new java.util.ArrayDeque<org.json.JSONObject>();
    private static final Object LOSS_LOCK = new Object();
    private static final java.util.WeakHashMap<TextView, Long> LOSS_AT = new java.util.WeakHashMap<TextView, Long>();
    private static final java.util.WeakHashMap<TextView, Long> LOSS_PENDING = new java.util.WeakHashMap<TextView, Long>();
    private static int sLossCount, sRecoverCount;
    // vc426: distinguish instant self-heal from a real visible color loss.
    private static int sSelfHealed, sTrueLosses, sUnresolvedLosses;
    private static long sMaxLossGapMs;
    private static long sLastLossAt, sLastRecoverAt;
    private static String sLastLossKey = "", sLastLossText = "";
    /** 同一时钟 800ms 内只记一次掉色，避免 onDraw 每帧刷爆缓冲。 */
    private static final long LOSS_EVENT_MIN_GAP_MS = 800L;

    /** 长按弹出浮窗的按住时长（毫秒）。Android 长按标准 500ms。 */
    private static final long LONG_PRESS_MS = 500L;

    /** 单次点击的最长按下时长 / 最大位移（触屏卡顿时放宽；长按 500ms 仍可区分）。 */
    private static final long TAP_MAX_MS = 480L;
    private static final float TAP_SLOP_PX = 24f;
    /** 双击配对的两次点击最大间隔。 */
    private static final long DOUBLE_TAP_MS = 450L;
    /** 单击模式下抑制「顺手双击」造成的连续取反。 */
    private static final long TOGGLE_DEBOUNCE_MS = 220L;

    /** 点击/长按检测状态（全局单次手势，避免重复触发）。 */
    private static volatile boolean sPendingTap;
    private static long sDownTime;
    /** 双击手势：上一次点击的时间戳（0 = 无待配对点击）。 */
    private static long sLastTapTime;
    /** 上一次真正切换显秒的时间戳（单击模式去抖用）。 */
    private static long sLastToggleAt;
    private static float sDownX, sDownY;
    private static android.os.Handler sTouchHandler;
    private static Runnable sLongPressTask;

    /** 长按弹出的预览浮窗（非空表示正在显示）。 */
    private static View sFloatView;
    private static WindowManager.LayoutParams sFloatLp;
    private static Runnable sFloatTicker;
    /** 浮窗用的小时颜色缓存（广播更新，避免每秒跨进程读 Secure）。 */
    private static volatile int sFloatHourColor = ClockSecondsConfig.HOUR_COLOR_DEFAULT;
    private static volatile boolean sFloatHourColorEnabled = true;
    private static volatile boolean sFloatColorLoaded;
    /** 浮窗背景板底色（深色半透明，配合窗口级模糊即毛玻璃效果）。 */
    private static final int FLOAT_BG_BASE = 0x8C111118;

    /** 模块自保护：hook 抛异常计数；短时间过量则自动停用本模块逻辑，避免把 SystemUI 拖崩触发安全模式。 */
    private static final long SELF_PROTECT_WINDOW_MS = 60_000L;
    private static final int SELF_PROTECT_MAX_ERRORS = 60;
    private static volatile boolean sSelfDisabled;
    private static long sErrorWindowStart;
    private static int sErrorCount;

    /** 防递归：本模块调用 {@code setText} 时置位，避免 afterHook 再次进入造成死循环。 */
    private static final AtomicBoolean WRITING_CLOCK = new AtomicBoolean(false);

    /**
     * 本模块正在构造带色文本（{@code applyDigitColors} 内部会 removeSpan 替换旧色 span）。
     * SPAN-THEFT 探针据此排除我们自己的操作，避免误报。
     */
    private static final AtomicBoolean APPLYING_STYLE = new AtomicBoolean(false);

    /** 已打印过的候选控件（按「资源名|类名」去重），仅 DEBUG 构建用于真机排查识别失败。 */
    private static final Set<String> LOGGED_CANDIDATES =
            Collections.synchronizedSet(new HashSet<>());

    /**
     * 候选时钟视图池（弱引用，避免内存泄漏）。
     * 任何正在显示 {@code HH:mm} 时间格式、且不在排除名单里的 TextView 都会被记录，
     * 供诊断候选清单发布使用。
     */
    private static final java.util.List<WeakReference<TextView>> sClockCandidates =
            new java.util.concurrent.CopyOnWriteArrayList<WeakReference<TextView>>();
    private static final int CLOCK_CANDIDATE_MAX = 256;

    /** vc793 M2: weak refs only expire on GC; prune stale refs and cap the list. */
    private static void pruneClockCandidates() {
        for (WeakReference<TextView> ref : sClockCandidates) {
            if (ref != null && ref.get() == null) sClockCandidates.remove(ref);
        }
        while (sClockCandidates.size() > CLOCK_CANDIDATE_MAX) {
            sClockCandidates.remove(0);
        }
    }

    /**
     * vc361：跨 ROM 通知栏时间探针池（弱引用）。只用于诊断兜底：即使白名单没覆盖，
     * 面板里真实可见的时间 TextView 也能出现在体检结果里；绝不参与状态栏点击/上色判定。
     */
    private static final java.util.List<WeakReference<TextView>> QS_TIME_PROBES =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    /**
     * 测试卡片（诊断用）：模块实时检测到的候选时钟清单。
     * key = {@code 类名|资源名|父容器类名}（稳定且能区分状态栏/通知栏同名时钟），
     * value = 给人看的标签（资源名 · 简类名）。由 SystemUI 在检测到时钟时写入 Secure，设置页读取展示。
     */
    private static final java.util.Map<String, String> sClockInfo =
            new java.util.concurrent.ConcurrentHashMap<>();
    /** 用户对候选时钟的启用选择（key -> 是否接管）。缺省视为启用。仅 SystemUI 进程内有效，从 Secure 加载。 */
    private static volatile java.util.Map<String, Boolean> sClockEnabled = new java.util.HashMap<>();
    /**
     * Secure 配置监听：任何途径（App 直写 Secure / 广播 / adb）改了显秒或时钟开关，
     * 都同步到内存并即时应用，防止「App 有 WRITE_SECURE_SETTINGS 直写、不广播」导致的状态漂移。
     */
    private static android.database.ContentObserver sSecureObserver;
    /** 候选清单是否脏（有新增时钟待发布），配合节流避免每次 setText 都写 Secure。 */
    private static final AtomicBoolean sClockListDirty = new AtomicBoolean(false);
    /** 上次发布候选清单的时间戳（uptime 毫秒），用于节流（≥1.5s 才重写一次）。 */
    private static long sLastListPublish;
    /** 低频补色循环的诊断日志节流（DEBUG，~30s 一条）。 */
    private static long sLastKeepaliveLog;
    /** 兜底冷却窗口：连续这么久无掉色就停掉周期补色（自适应省电，不掉色的设备 ticker 基本一直停着）。 */
    private static final long COLOR_COOLDOWN_MS = 5 * 60 * 1000L;
    /** SPAN-THEFT 探针日志节流（DEBUG，1s）。 */
    private static long sLastSpanTheftLog;
    /** vc773: cached View.setMeasuredDimension for the protected StatClock.onMeasure width patch. */
    private static volatile java.lang.reflect.Method sSetMeasuredDimension;
    /** vc777: 每个状态栏时钟实例独立计时；弱引用 + 身份比较，避免厂商覆写 equals 把实例合并。 */
    private static final Object CLOCK_WATCH_LOCK = new Object();
    private static final List<ClockWatchState> sClockWatches = new ArrayList<>();
    private static volatile boolean sClockFreezeWatchdogStarted = false;
    private static volatile boolean sClockMeasureHookEnabled = true;
    /** vc791 MH4: watchdog 自愈时暂时跳过测量补宽，避免与测量 hook 重入；下一次 watchdog 前自动清零。 */
    private static volatile boolean sSkipMeasureHookOnce = false;

    private static final class ClockWatchState {
        final WeakReference<TextView> viewRef;
        long lastSystemWriteAt;

        ClockWatchState(TextView view, long now) {
            viewRef = new WeakReference<TextView>(view);
            lastSystemWriteAt = now;
        }
    }

    // ==================================================================
    // vc773: StatClock measured-width bridge for stacked year/month/day
    // ==================================================================

    private static int stackedDateExtraWidth(TextView view) {
        try {
            if (!sMarkLoaded && view != null && view.getContext() != null) {
                loadMarkConfig(view.getContext());
            }
            if (!StackedDateWidthGate.active(sMarkOn, sMarkHideWhenSecondsOff,
                    sSecondsEnabled, sMarkPrefixMode, sMarkSuffixMode)) return 0;
            if (sMarkDateText == null) return 0;
            String dateText = sMarkDateText;
            int slash = dateText.indexOf('/');
            if (slash <= 0 || slash + 1 >= dateText.length()) return 0;
            int count = (sMarkPrefixMode == ClockSecondsConfig.MARK_MODE_DATE ? 1 : 0)
                    + (sMarkSuffixMode == ClockSecondsConfig.MARK_MODE_DATE ? 1 : 0);
            if (count <= 0) return 0;
            float dateAtBase = StackedDateSpan.measureWidth(view.getPaint(),
                    view.getTextSize() * (sMarkPercent / 100f),
                    dateText.substring(0, slash), dateText.substring(slash + 1));
            float placeholder = view.getPaint().measureText("0");
            return Math.max(0, Math.round((dateAtBase - placeholder) * count));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static void invokeSetMeasuredDimension(View view, int width, int height) {
        try {
            java.lang.reflect.Method method = sSetMeasuredDimension;
            if (method == null) {
                method = View.class.getDeclaredMethod("setMeasuredDimension", int.class, int.class);
                method.setAccessible(true);
                sSetMeasuredDimension = method;
            }
            method.invoke(view, Integer.valueOf(width), Integer.valueOf(height));
        } catch (Throwable ignored) {
            // Reflection failure must never break SystemUI measurement.
        }
    }

    private static int stackedDateTargetWidth(TextView view) {
        try {
            if (!sMarkLoaded && view != null && view.getContext() != null) {
                loadMarkConfig(view.getContext());
            }
            if (!StackedDateWidthGate.active(sMarkOn, sMarkHideWhenSecondsOff,
                    sSecondsEnabled, sMarkPrefixMode, sMarkSuffixMode)) return 0;
            if (sMarkDateText == null) return 0;
            String dateText = sMarkDateText;
            int slash = dateText.indexOf('/');
            if (slash <= 0 || slash + 1 >= dateText.length()) return 0;
            int count = (sMarkPrefixMode == ClockSecondsConfig.MARK_MODE_DATE ? 1 : 0)
                    + (sMarkSuffixMode == ClockSecondsConfig.MARK_MODE_DATE ? 1 : 0);
            if (count <= 0) return 0;
            CharSequence current = view.getText();
            String full = current == null ? "" : current.toString().replace("\u200B", "");
            if (full.isEmpty()) return 0;
            Paint paint = view.getPaint();
            float rawPlaceholder = paint.measureText("0") * count;
            float timeWidth = Math.max(0f, paint.measureText(full) - rawPlaceholder);
            float dateWidth = StackedDateSpan.measureWidth(paint,
                    view.getTextSize() * (sMarkPercent / 100f),
                    dateText.substring(0, slash), dateText.substring(slash + 1)) * count;
            float safety = 16f * view.getResources().getDisplayMetrics().density;
            return Math.max(0, Math.round(timeWidth + dateWidth + safety));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    /** 配置关掉内容页后主动重测，清掉上一次被年月日桥撑大的 measuredWidth。 */
    private static void requestClockLayoutRefresh() {
        List<TextView> targets = new ArrayList<>();
        TextView clock = sClockView;
        if (clock != null) targets.add(clock);
        synchronized (CONFIGURED) {
            for (TextView v : CONFIGURED) {
                if (v != null && !targets.contains(v)) targets.add(v);
            }
        }
        synchronized (QS_CONFIGURED) {
            for (TextView v : QS_CONFIGURED) {
                if (v != null && !targets.contains(v)) targets.add(v);
            }
        }
        for (TextView v : targets) {
            try {
                v.requestLayout();
                v.invalidate();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void adjustClockMeasuredWidth(View view) {
        try {
            if (!sClockMeasureHookEnabled || sSkipMeasureHookOnce) return;
            if (!(view instanceof TextView)) return;
            TextView tv = (TextView) view;
            int targetWidth = stackedDateTargetWidth(tv);
            if (targetWidth <= 0) return;
            int w = Math.max(tv.getMeasuredWidth(), targetWidth);
            int h = tv.getMeasuredHeight();
            if (w > tv.getMeasuredWidth() && h > 0) {
                invokeSetMeasuredDimension(tv, w, h);
            }
        } catch (Throwable ignored) {
            // Never let width bridging break the clock.
        }
    }

    private static final String[] CLOCK_MEASURE_CANDIDATES = new String[]{
            "com.oplus.systemui.statusbar.widget.StatClock",
            "com.android.systemui.statusbar.views.MiuiClock",
            "com.android.systemui.statusbar.policy.Clock"
    };
    private static final java.util.Set<String> sClockMeasureDeclared =
            new java.util.HashSet<>();
    private static final java.util.Set<String> sClockMeasureInherited =
            new java.util.HashSet<>();
    private static final java.util.Set<String> sClockMeasureCandidates =
            new java.util.HashSet<>();

    private static final java.util.WeakHashMap<Class<?>, Boolean> CLOCK_MEASURE_CLASS_CACHE =
            new java.util.WeakHashMap<Class<?>, Boolean>();

    private static boolean isClockMeasureCandidateClass(Class<?> cls) {
        Boolean cached = CLOCK_MEASURE_CLASS_CACHE.get(cls);
        if (cached != null) return cached.booleanValue();
        boolean result = isClockMeasureCandidateClass(cls.getName());
        CLOCK_MEASURE_CLASS_CACHE.put(cls, Boolean.valueOf(result));
        return result;
    }

    private static boolean isClockMeasureCandidateClass(String name) {
        if (name == null) return false;
        return name.endsWith(".StatClock") || name.endsWith(".MiuiClock")
                || name.equals("com.android.systemui.statusbar.policy.Clock");
    }

    private static void installTextViewMeasureWidthOverride() {
        XposedBridge.hookAllMethods(TextView.class, "onMeasure", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    if (!(param.thisObject instanceof TextView) || param.args == null
                            || param.args.length == 0) return;
                    TextView view = (TextView) param.thisObject;
                    if (!sClockMeasureHookEnabled || sSkipMeasureHookOnce) return;
                    if (!isClockMeasureCandidateClass(view.getClass())) return;
                    int target = stackedDateTargetWidth(view);
                    if (target <= 0) return;
                    int oldSpec = ((Integer) param.args[0]).intValue();
                    int oldSize = View.MeasureSpec.getSize(oldSpec);
                    if (target > oldSize) {
                        param.args[0] = View.MeasureSpec.makeMeasureSpec(
                                target, View.MeasureSpec.EXACTLY);
                    }
                } catch (Throwable ignored) {
                    // Never let width bridging break the clock.
                }
            }
        });
    }

    private static void installStatClockMeasureHook(ClassLoader cl) {
        try {
            for (String className : CLOCK_MEASURE_CANDIDATES) {
                Class<?> candidate;
                try {
                    candidate = Class.forName(className, false, cl);
                } catch (Throwable missing) {
                    if (BuildConfig.ENABLE_DIAGNOSTICS) {
                        XposedBridge.log(LOG_PREFIX + "SIC-CLOCK-MEASURE skip missing " + className);
                    }
                    continue;
                }
                boolean declared = false;
                try {
                    for (java.lang.reflect.Method m : candidate.getDeclaredMethods()) {
                        Class<?>[] ps = m.getParameterTypes();
                        if ("onMeasure".equals(m.getName()) && ps.length == 2
                                && ps[0] == int.class && ps[1] == int.class) {
                            declared = true;
                            break;
                        }
                    }
                } catch (Throwable ignored) {
                    // Treat inaccessible/odd class as inherited fallback candidate.
                }
                sClockMeasureCandidates.add(className);
                if (declared) {
                    sClockMeasureDeclared.add(className);
                    XposedBridge.hookAllMethods(candidate, "onMeasure", new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            // Exact class, or a subclass known to inherit this method.
                            if (param.thisObject != null) {
                                String actual = param.thisObject.getClass().getName();
                                if (className.equals(actual) || sClockMeasureInherited.contains(actual)) {
                                    adjustClockMeasuredWidth((View) param.thisObject);
                                }
                            }
                        }
                    });
                    if (BuildConfig.ENABLE_DIAGNOSTICS) {
                        XposedBridge.log(LOG_PREFIX + "SIC-CLOCK-MEASURE hook installed " + className);
                    }
                } else {
                    sClockMeasureInherited.add(className);
                    if (BuildConfig.ENABLE_DIAGNOSTICS) {
                        XposedBridge.log(LOG_PREFIX + "SIC-CLOCK-MEASURE inherited " + className);
                    }
                }
            }
            if (!sClockMeasureInherited.isEmpty()) {
                // Some ROM clocks inherit TextView.onMeasure without overriding it.
                XposedBridge.hookAllMethods(TextView.class, "onMeasure", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            if (param.thisObject instanceof TextView
                                    && sClockMeasureInherited.contains(
                                            param.thisObject.getClass().getName())) {
                                adjustClockMeasuredWidth((View) param.thisObject);
                            }
                        } catch (Throwable ignored) {
                            // Never let width bridging break the clock.
                        }
                    }
                });
            }
        } catch (Throwable t) {
            if (BuildConfig.ENABLE_DIAGNOSTICS) {
                XposedBridge.log(LOG_PREFIX + "SIC-CLOCK-MEASURE setup skipped: " + t);
            }
        }
    }

    /** Find or create an identity-safe watch state; caller holds CLOCK_WATCH_LOCK. */
    private static ClockWatchState findClockWatchLocked(TextView view, boolean addIfMissing, long now) {
        for (java.util.Iterator<ClockWatchState> it = sClockWatches.iterator(); it.hasNext();) {
            ClockWatchState state = it.next();
            TextView watched = state.viewRef.get();
            if (watched == null) {
                it.remove();
                continue;
            }
            if (watched == view) return state;
        }
        if (addIfMissing) {
            ClockWatchState state = new ClockWatchState(view, now);
            sClockWatches.add(state);
            return state;
        }
        return null;
    }

    /** 新识别的时钟从发现时刻开始计时，覆盖“系统从未发出第一次 setText”的启动边界。 */
    private static void noteClockWatchDiscovered(TextView view) {
        if (view == null) return;
        synchronized (CLOCK_WATCH_LOCK) {
            findClockWatchLocked(view, true, android.os.SystemClock.uptimeMillis());
        }
    }

    /** 记录系统真正写入某个状态栏时钟的时刻；模块自己的写回不调用这里。 */
    private static void noteClockSystemWrite(TextView view) {
        if (view == null) return;
        long now = android.os.SystemClock.uptimeMillis();
        synchronized (CLOCK_WATCH_LOCK) {
            ClockWatchState state = findClockWatchLocked(view, true, now);
            if (state != null) state.lastSystemWriteAt = now;
        }
    }

    private static void startClockFreezeWatchdog() {
        if (sClockFreezeWatchdogStarted) return;
        sClockFreezeWatchdogStarted = true;
        final Handler handler = new Handler(Looper.getMainLooper());
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                try {
                    if (!sSelfDisabled) {
                        long now = android.os.SystemClock.uptimeMillis();
                        final List<TextView> stale = new ArrayList<>();
                        synchronized (CLOCK_WATCH_LOCK) {
                            for (java.util.Iterator<ClockWatchState> it = sClockWatches.iterator();
                                 it.hasNext();) {
                                ClockWatchState state = it.next();
                                TextView view = state.viewRef.get();
                                if (view == null) {
                                    it.remove();
                                    continue;
                                }
                                if (now - state.lastSystemWriteAt > 90_000L) stale.add(view);
                            }
                        }
                        int healed = 0;
                        sSkipMeasureHookOnce = true;
                        for (TextView view : stale) {
                            try {
                                CharSequence cur = view.getText();
                                boolean timeLike = looksLikeClockText(cur)
                                        || looksLikeClockText(BASE_TEXT.get(view));
                                if (!isClockEnabled(view) || !isLiveStatusBarClock(view)
                                        || !timeLike) {
                                    continue;
                                }
                                String base = android.text.format.DateFormat.getTimeFormat(
                                        view.getContext()).format(new java.util.Date());
                                if (base == null || base.isEmpty()) continue;
                                BASE_TEXT.put(view, base);
                                if (secondsOn()) writeTime(view); else writeMinuteOnly(view);
                                noteClockSystemWrite(view);
                                healed++;
                            } catch (Throwable ignored) {
                                // One bad clock instance must not block the others.
                            }
                        }
                        sSkipMeasureHookOnce = false;
                        if (healed > 0 && BuildConfig.ENABLE_DIAGNOSTICS) {
                            XposedBridge.log(LOG_PREFIX + "SIC-CLOCK-WATCHDOG self-heal views="
                                    + healed);
                        }
                    }
                } catch (Throwable ignored) {
                    // Watchdog must never crash SystemUI.
                }
                handler.postDelayed(this, 15_000L);
            }
        }, 15_000L);
    }

    // ==================================================================
    // 入口
    // ==================================================================

    @Override
    public void handleLoadPackage(final XC_LoadPackage.LoadPackageParam lpparam) {
        // 只注入 SystemUI 主进程与 ColorOS 的 :ui 子进程（锁屏/状态栏 UI 所在）。
        // 截图、tuner、前台服务等其它 SystemUI 子进程不注入，避免无谓开销与风险。
        if (BuildConfig.DEBUG && SYSTEM_UI.equals(lpparam.packageName)) {
            XposedBridge.log(LOG_PREFIX + "HANDLE SystemUI process=" + lpparam.processName);
        }
        if (!SYSTEM_UI.equals(lpparam.packageName) || !isSystemUiProcess(lpparam.processName)) {
            return;
        }
        // vc773/vc775: candidate hooks are best-effort; this TextView-level filter also
        // catches clocks whose private class is not loadable from this classloader at startup.
        installTextViewMeasureWidthOverride();
        installStatClockMeasureHook(lpparam.classLoader);
        startClockFreezeWatchdog();
        // vc646: 不依赖任何 Application hook；后台轮询 currentApplication，拿到 SystemUI Context
        // 后主动注册配置/诊断 receiver。部分 ROM 的 Application.attach 早于模块加载。
        try {
            Thread receiverBootstrap = new Thread(new Runnable() {
                @Override
                public void run() {
                    for (int i = 0; i < 30; i++) {
                        try {
                            Object appObj = Class.forName("android.app.ActivityThread")
                                    .getMethod("currentApplication").invoke(null);
                            final android.app.Application app = appObj instanceof android.app.Application
                                    ? (android.app.Application) appObj : null;
                            if (app != null) {
                                final android.content.Context c = app.getApplicationContext();
                                if (c != null) {
                                    new android.os.Handler(android.os.Looper.getMainLooper())
                                            .post(new Runnable() {
                                                @Override
                                                public void run() {
                                                    registerConfigReceiver(c);
                                                    if (BuildConfig.DEBUG) XposedBridge.log(
                                                            LOG_PREFIX
                                                                    + "receiver bootstrap registered"
                                                                    + " from currentApplication");
                                                }
                                            });
                                    return;
                                }
                            }
                        } catch (Throwable ignored) {
                        }
                        try {
                            Thread.sleep(500L);
                        } catch (Throwable ignored) {
                            return;
                        }
                    }
                }
            }, "ClockSecondsReceiverBootstrap");
            receiverBootstrap.setDaemon(true);
            receiverBootstrap.start();
        } catch (Throwable ignored) {
        }

        // vc643: 不依赖首次 setText。SystemUI 进程一 attach 就注册配置/诊断 receiver，
        // 否则 ColorOS15 上可能一直没有任何 receiver，RUN_DIAGNOSTIC 全部收不到。
        try {
            XposedBridge.hookAllMethods(android.app.Application.class, "attach",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                if (param.args != null && param.args.length > 0
                                        && param.args[0] instanceof android.content.Context) {
                                    registerConfigReceiver((android.content.Context) param.args[0]);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
        } catch (Throwable ignored) {
        }
        // vc644: Application.attach 在部分 ROM 上早于模块 hook 安装；再挂 Instrumentation.createApplication。
        try {
            XposedBridge.hookAllMethods(android.app.Instrumentation.class, "callApplicationOnCreate",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                if (param.args != null && param.args.length > 0
                                        && param.args[0] instanceof android.app.Application) {
                                    android.content.Context c =
                                            ((android.app.Application) param.args[0]).getApplicationContext();
                                    if (c != null) {
                                        registerConfigReceiver(c);
                                        if (BuildConfig.DEBUG) XposedBridge.log(LOG_PREFIX
                                                + "AUTO/DIAG receiver register from callApplicationOnCreate");
                                    }
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
        } catch (Throwable ignored) {
        }

        XposedBridge.hookAllMethods(TextView.class, "setText", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                if (sSelfDisabled || !(param.thisObject instanceof TextView)) {
                    return;
                }
                TextView view = (TextView) param.thisObject;
                // vc700: 系统转场会用纯文本整份 setText；在这里同步补一次，避免 view.post
                // 被动画消息队列拖慢。WRITING_CLOCK 防递归。
                if (!WRITING_CLOCK.get() && !secondsOn()
                        && view.getClass().getName().contains("StatClock")) {
                    try {
                        // vc776: system just wrote the new minute; refresh BASE_TEXT before
                        // writeMinuteOnly, otherwise the old cached minute is written back.
                        if (param.args != null && param.args.length > 0
                                && param.args[0] instanceof CharSequence
                                && looksLikeClockText((CharSequence) param.args[0])) {
                            BASE_TEXT.put(view, (CharSequence) param.args[0]);
                        }
                        CharSequence stored = view.getText();
                        Spanned storedSp = stored instanceof Spanned ? (Spanned) stored : null;
                        int gs = storedSp == null ? 0 : storedSp.getSpans(0, storedSp.length(),
                                GradientTextSpan.class).length;
                        if (gs == 0 && isStatusBarClock(view) && isClockEnabled(view)) {
                            writeMinuteOnly(view);
                            if (BuildConfig.ENABLE_DIAGNOSTICS) {
                                XposedBridge.log(LOG_PREFIX + "SIC-CLOCK-TEXT-SYNC id="
                                        + System.identityHashCode(view));
                            }
                        }
                    } catch (Throwable ignored) { }
                }
                // 抓凶 A（SETTEXT-STRIP）：我们写入的带色文本被 setText 内部洗掉——arg 带着色
                // span、存入后却没有。「StatClock.setText 覆写重建」「TextView 内部转换」两种
                // 机制都不走 removeSpan（SPAN-THEFT 抓不到），必须在这里前后对比。
                // WRITING_CLOCK=true 即本次写入来自我们；调用栈无用（调用者就是我们），
                // 真凶是 setText 实现本身，故记录 view 类名与前后文本状态即可定位。
                if (BuildConfig.DEBUG && WRITING_CLOCK.get() && param.args != null
                        && param.args.length > 0 && param.args[0] instanceof Spanned) {
                    try {
                        Spanned arg = (Spanned) param.args[0];
                        if (arg.getSpans(0, arg.length(), ForegroundColorSpan.class).length > 0) {
                            CharSequence stored = view.getText();
                            boolean storedHas = stored instanceof Spanned
                                    && ((Spanned) stored).getSpans(0, stored.length(),
                                            ForegroundColorSpan.class).length > 0;
                            if (!storedHas) {
                                XposedBridge.log(LOG_PREFIX + "SETTEXT-STRIP: our spanned ["
                                        + arg + "] lost FCS inside setText; stored=[" + stored
                                        + "] view=" + view.getClass().getName());
                            }
                        }
                    } catch (Throwable ignored) {
                        // 探针绝不影响主流程
                    }
                }
                if (!(param.thisObject instanceof TextView)) {
                    return;
                }
                // vc645: 注册必须发生在 WRITING_CLOCK 判断之前；否则首次 setText 若是模块自己写入，
                // 会一直 return，配置/诊断 receiver 永远不注册。
                try {
                    registerConfigReceiver(view.getContext());
                } catch (Throwable ignored) {
                }
                if (WRITING_CLOCK.get()) {
                    return;
                }
                try {
                    // 状态（显秒 / 通知栏开关 / 识别名）在第一次 setText 前加载好，
                    // 否则面板时钟的接管理由要等状态栏时钟先跑一次 configureClockView 才成立。
                    ensureStateLoaded(view);
                    CharSequence sysArg = (param.args != null && param.args.length > 0
                            && param.args[0] instanceof CharSequence)
                            ? (CharSequence) param.args[0] : null;
                    // vc740: 真正需要接管的文本必然像时钟；通知列表滚动时大量普通文本
                    // 不必再跑日期/角色/候选分类。状态注册和状态加载仍在门槛之前。
                    if (sysArg == null || !looksLikeClockText(sysArg)) {
                        return;
                    }
                    // 缓存系统原始文本（追加的秒继承系统时钟文字色），供 writeTime 在其后追加秒。
                    // 日期行防护（vc357）：小米/澎湃等 ROM 的「11月19日 星期四」日期 TextView 与状态栏
                    // 时钟同类（statusbar.views.MiuiClock），会被内置规则误判成时钟，进而被追加秒数
                    // 变成「周四:41」（用户反馈）。这里按「本次系统写入的文本」再做一次否决：
                    // 含 月/日/周/星期/年 且不是纯时间形态的，一律不当时钟。
                    final boolean dateLike = isDateLikeText(sysArg);
                    final boolean timeLike = looksLikeClockText(sysArg);
                    final boolean dateClock = isStatusBarDateClock(view, sysArg);
                    // vc384：小米通知栏头的 horizontal_time 是「时间 + 日期」混合文本，
                    // 旧逻辑 dateLike=true 把它排掉，导致它不进 QS_CLOCKS、永远不写秒。
                    // 这里按 shade 角色单独放行（纯日期行没有 hasTime，仍会被拒绝）。
                    final boolean shadeDateClock = dateLike && isShadeDateClock(view, sysArg);
                    // 双 48 通用修复：空占位 / 纯秒文本（:48）不是时钟，绝不写秒。
                    // 日期钟例外仅在大屏 + 严格状态栏特征下成立，手机仍沿用 dateLike 排除规则。
                    final boolean barClock = timeLike
                            && (dateClock || (!dateLike && isStatusBarClock(view)));
                    final boolean qsClock = timeLike && !barClock && (!dateLike || shadeDateClock)
                            && sQsClockOn && isQsClock(view);
                    if ((barClock || qsClock) && param.args != null && param.args.length > 0
                            && param.args[0] instanceof CharSequence) {
                        BASE_TEXT.put(view, (CharSequence) param.args[0]);
                    }
                    logCandidate(view);
                    // DEBUG 探针：打印每一次命中状态栏时钟的 setText（含调用者），定位颜色覆盖源。
                    if (barClock) {
                        // vc777: per-view heartbeat; module self-heal writes also count,
                        // so a still-frozen system cannot make the watchdog rewrite every 15s.
                        noteClockSystemWrite(view);
                        logProbeSetText(view, param.args != null && param.args.length > 0
                                ? param.args[0] : null);
                        // 抓凶探针 B：hook 时钟真实运行类的 setText（每类一次）。
                        maybeHookClockViewClass(view);
                        // 生产版：在时钟类 setText(after) 里补色（澎湃3 掉色重补）。
                        installClockClassReapplyHook(view);
                    }
                    // 自动检测：把任何正在显示时间格式、且非排除类的 TextView 收入候选池
                    // （同时登记到测试卡片清单，供设置页逐项勾选定位状态栏时钟）。
                    recordCandidate(view);
                    // vc361：跨 ROM 诊断探针，不受 isClockNameExcluded 限制。
                    if (BuildConfig.ENABLE_DIAGNOSTICS) {
                        rememberQsTimeProbe(view);
                    }
                    // 非状态栏时钟，或用户在测试卡片里停用了该时钟 → 不接管（不显秒、不标红）。
                    if ((!barClock && !qsClock) || !isClockEnabled(view)) {
                        return;
                    }
                    // vc379：MIUI 控制中心展开动画期间，大时钟 setText 时 alpha 可能是 0，
                    // 旧逻辑直接 return 导致 QS_CLOCKS 没登记，后续 onDraw / liveQsClocks 都看不到它。
                    // 先登记再按可见性决定是否装 ticker。
                    if (qsClock) {
                        QS_CLOCKS.add(view);
                        configureQsClockView(view);
                        // vc382：先启动进程级 QS ticker，再按可见性决定是否继续。
                        ensureQsTicker(view);
                        if (!isLiveQsClock(view)) {
                            return;
                        }
                    }
                    // 诊断探针：在系统 setText 之后、我们补色之前 dump Span 状态。
                    // ColorOS 17 的 StatClock 疑似在 setText 层把 CharSequence 洗成非 Spanned
                    // （实测：我们的 setText(sb) 后 getText() 立刻 not Spanned，而 ColorOS 15 正常）。
                    // 此处 dump 用于区分两种根因：
                    //   ① 系统自带「红1」span 也不在 → 系统红1 被我们冲掉 / 系统用非 span 机制画红
                    //   ② 系统红1 span 在 → 我们的补色多余且有害，应跳过补色让系统渲染
                    if (BuildConfig.DEBUG) {
                        logSpans(view, "after-system");
                    }
                    if (barClock) {
                        // 澎湃3 兜底：系统 setText 后立即再补一次颜色，对抗 setText 层重建。
                        forceReapplyColors(view);
                        // 只有状态栏时钟能成为 sClockView（长按热区 / 触摸切换都靠它）
                        // vc380：vc379 改 QS 登记顺序时误删了这行，导致 configureClockView
                        // 不再执行 → ColorOS minWidth / 小米 tnum 没应用 → 秒数变化时旁边图标晃动。
                        configureClockView(view);
                    } else if (qsClock) {
                        // vc379：登记已提前到 live 检查之前，这里不再重复。
                    }
                    if (secondsOn()) {
                        installTicker(view);
                        refreshClock(view);
                        // 系统/第三方主题模块（如 dev.puitheme.StatusBarModule）常在 setText 之后
                        // （同步或 Handler 异步）再重设纯文本、洗掉我们的颜色 span；
                        // 把补色 post 到本次消息之后再执行，保证我们最后写入、不被盖回。
                        scheduleReapply(view);
                    } else {
                        // 不显秒时也要保持小时十位数红色样式（系统每分钟更新 HH:mm 时拦截标红）。
                        // 自适应兜底：本次 setText 若发现颜色缺失（被洗）→ 立即补色并"唤醒/续期"守护窗口；
                        // 若颜色仍在（wrote=false）→ 不强制装 ticker，让它能按冷却窗口自动停（省电）。
                        // scheduleReapply 兜系统/第三方模块异步二次写。
                        int wrote = applyRedToBaseText(view);
                        if (wrote == 2) {
                            // 传感器：异步二次写把颜色洗掉了 → 唤醒/续期本视图守护窗口并装兜底 ticker。
                            installTicker(view);
                        }
                        scheduleReapply(view);
                    }
                } catch (Throwable t) {
                    noteHookError(t);
                }
            }
        });

        XposedBridge.hookAllMethods(TextView.class, "onDraw", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) {
                if (sSelfDisabled || WRITING_CLOCK.get()
                        || !(param.thisObject instanceof TextView)) {
                    return;
                }
                try {
                    TextView view = (TextView) param.thisObject;
                    logClockDrawDiag(view);
                    // vc701: 无显秒时系统会整份替换纯文本，GradientTextSpan 可能暂时不在；
                    // 在绘制前直接给 paint 上同色标 shader，绘制后恢复，避免可见黑帧。
                    // vc756: 无显秒补色兜底必须同时尊重数字颜色总开关；
                    // 否则关色后系统重建纯文本，这里又按 sGradientOn 把 shader 画回去。
                    if (!secondsOn() && sGradientOn && sHourColorOn && isStatusBarClock(view)
                            && isClockEnabled(view) && !isBatteryTextLike(view)) {
                        try {
                            CharSequence ct = view.getText();
                            Spanned csp = ct instanceof Spanned ? (Spanned) ct : null;
                            int cgs = csp == null ? 0 : csp.getSpans(0, csp.length(),
                                    GradientTextSpan.class).length;
                            if (cgs == 0 && looksLikeClockText(ct)) {
                                int[] dcolors = digitColors(view);
                                int sys = view.getCurrentTextColor();
                                int[] stops = gradientStops(
                                        gradientRawStart(dcolors, sys, view),
                                        gradientRawEnd(dcolors, sys, view), sys, view);
                                GradientTextSpan shaderSpan = new GradientTextSpan(view, ct,
                                        stops, 0f, sGradientDir);
                                android.text.TextPaint p = view.getPaint();
                                STATUS_CLOCK_DRAW_SHADER.put(view, p.getShader());
                                shaderSpan.updateDrawState(p);
                                if (BuildConfig.ENABLE_DIAGNOSTICS) {
                                    XposedBridge.log(LOG_PREFIX + "SIC-CLOCK-DRAW-SHADER id="
                                            + System.identityHashCode(view));
                                }
                            }
                        } catch (Throwable ignored) { }
                    }
                    // vc805: this battery-text path used to run even when the icon-colour
                    // switch was off: batteryPercentShader() returned null and we then forced
                    // setTextColor(WHITE) -> the battery percentage became white (user report).
                    if (sStatusIconGradientOn && isBatteryTextLike(view)) {
                        try {
                            if (!STATUS_BATTERY_TEXT_ORIG_BG.containsKey(view)) {
                                STATUS_BATTERY_TEXT_ORIG_BG.put(view, view.getBackground());
                            }
                        } catch (Throwable ignored) { }
                        view.setBackgroundColor(android.graphics.Color.TRANSPARENT);
                        // vc679: 状态栏外部百分比不是独立颜色项，它和整排图标同属一套
                        // 渐变/单色；tintStatusIcon 已经负责上色，这里再强制白/黑会打架。
                        // AOD/锁屏仍保留白字，避免深色 AOD 面板上看不清。
                        boolean aod = isAodBatteryDigit(view);
                        boolean keyguard = isKeyguardWindowView(view);
                        boolean keyguardStatusBar = keyguard && isKeyguardStatusBarBatteryText(view);
                        // vc682: 锁屏状态栏百分比也属于“整排图标”，不能因为 keyguard
                        // 就被强制白字；AOD/锁屏大电池文字仍保留白字。
                        if (!aod && (!keyguard || keyguardStatusBar)) {
                            android.graphics.Shader shader = batteryPercentShader(view);
                            if (shader != null) {
                                android.graphics.Paint p = view.getPaint();
                                STATUS_BATTERY_PERCENT_SHADER.put(view, p.getShader());
                                p.setShader(shader);
                                if (BuildConfig.ENABLE_DIAGNOSTICS && keyguardStatusBar) {
                                    XposedBridge.log(LOG_PREFIX + "SIC-KG-BATT shader res="
                                            + statusIconResName(view) + " chain="
                                            + statusIconParentChain(view));
                                }
                                return;
                            }
                        }
                        int wantedColor = 0xFFFFFFFF;
                        if (view.getCurrentTextColor() != wantedColor) {
                            if (!STATUS_ICON_ORIG_TEXT_COLORS.containsKey(view)) {
                                STATUS_ICON_ORIG_TEXT_COLORS.put(view, view.getCurrentTextColor());
                            }
                            view.setTextColor(wantedColor);
                            STATUS_BATTERY_TEXT_FORCED_WHITE.add(view);
                        }
                    }
                    // vc361：onDraw 时视图已 attach，跨 ROM 探针在这里兜底登记最可靠。
                    if (BuildConfig.ENABLE_DIAGNOSTICS) {
                        rememberQsTimeProbe(view);
                    }
                    // 三星自绘：数字位 onDraw 时必然已布局（可做位置判断），作为安装触发点；
                    // 同时把系统数字位的当前文字色同步给自绘时钟（状态栏明暗切换时跟随）。
                    if (isStatusBarClock(view) && !isDateLikeText(view.getText())) {
                        // vc610: 深浅色切换时系统只改文字色、不重写文本，我们的 Span
                        // 还是旧色 → 前后缀比时间慢一拍。检测到变化就立刻重建。
                        try {
                            int sysNow = view.getCurrentTextColor();
                            Integer sysPrev = LAST_SYS_COLOR.get(view);
                            LAST_SYS_COLOR.put(view, sysNow);
                            if (sysPrev != null && sysPrev != sysNow
                                    && sMarkOn && isClockEnabled(view)) {
                                rebuildMarkNow(view, true);
                            }
                        } catch (Throwable ignored) {
                            // 颜色同步失败不影响时钟显示
                        }
                        // onDraw 时视图必然已布局（width/height > 0），此时刷新边界最可靠：
                        // configureClockView 在 setText 时缓存，彼时视图可能尚未布局，
                        // bounds 全 0 → 长按命中区为空 → 长按无反应（C16 实测复现）。
                        if (view == sClockView) {
                            refreshClockRect(view);
                        }
                        // 绘制前再校准一次，覆盖「锁屏退出动画中系统已准备好但仍是分钟值」的那一帧。
                        if (secondsOn() && shouldRefreshOnDraw(view)) {
                            refreshClock(view);
                        // vc757: 显秒开启时绝不能走 applyRedToBaseText 的无秒重建路径；
                        // 它固定 withSeconds=false，关色且带前后缀时仍会 setText，把秒数洗掉。
                        } else if (!secondsOn() && sMarkOn && isClockEnabled(view)) {
                            // vc606: 解锁后 SystemUI 重建时钟文本但不再 setText；不显秒时
                            // onDraw 只补颜色，前后缀要等触摸触发 refreshClock 才出现。
                            // 这里用幂等回补（文字一致零 setText），解锁首帧即补回前后缀。
                            applyRedToBaseText(view);
                        }
                    } else if (sQsClockOn && !isDateLikeText(view.getText()) && isQsClock(view)) {
                        // 下拉面板时钟：面板展开时系统不一定会再 setText（文本没变），
                        // 所以在绘制时兜一次「首次接管」；ticker 已在跑时什么都不做。
                        // vc361：ACTIVE 只挡重复装 ticker，不能挡 QS_CLOCKS 登记——
                        // 之前「文本已有我们写的零宽标记但诊断看不到」就是这里漏登记。
                        QS_CLOCKS.add(view);
                        // vc382：即使当前帧 alpha=0 / 未 live，也要把 QS ticker 启动起来，
                        // 之后面板真正可见时由 ticker 每秒主动写，不再依赖 onDraw。
                        ensureQsTicker(view);
                        // vc379：可见面板时钟每帧兜底写一次秒。writeTime 自带角色/幂等短路，
                        // 不会重复 setText，但能修「alpha=0 时漏装 ticker、之后只补色不补秒」。
                        if (isClockEnabled(view) && secondsOn() && isLiveQsClock(view)
                                && shouldRefreshOnDraw(view)) {
                            writeTime(view);
                        }
                        if (isClockEnabled(view) && secondsOn()
                                && isLiveQsClock(view) && !ACTIVE.containsKey(view)) {
                            installTicker(view);
                            if (shouldRefreshOnDraw(view)) refreshClock(view);
                        } else if (isClockEnabled(view) && !secondsOn() && isLiveQsClock(view)) {
                            if (countColons(view.getText()) > 1) {
                                // 显秒关掉时面板可能正收着（收着不会 setText），再展开就会残留上一帧
                                // 我们写过的带秒文本。这里一次性改回 HH:mm（带颜色）；改完只有 1 个冒号，
                                // 条件不再命中，不会每帧重写。
                                QS_CLOCKS.add(view);
                                writeMinuteOnly(view);
                            } else {
                                // 面板收起期间系统每分钟的 setText 都在「面板未显示」门控处提前返回
                                // （不补色），重新展开时文本已是 HH:mm、不再触发 setText → 颜色一直
                                // 缺到下一分钟跳变（用户反馈「通知栏时钟颜色有时不生效」即此）。
                                // 绘制时兜底补一次：颜色还在时 applyRedToBaseText 幂等短路（返回 0），
                                // 成本微秒级；真被洗掉（返回 2）时装与状态栏同款的自适应守护 ticker。
                                QS_CLOCKS.add(view);
                                int wrote = applyRedToBaseText(view);
                                if (wrote == 2) {
                                    installTicker(view);
                                }
                            }
                        }
                    }
                    forceReapplyColors(view);
                } catch (Throwable t) {
                    noteHookError(t);
                }
            }

            @Override
            protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                if (!(param.thisObject instanceof TextView)) return;
                TextView view = (TextView) param.thisObject;
                if (STATUS_BATTERY_PERCENT_SHADER.containsKey(view)) {
                    android.graphics.Shader original = STATUS_BATTERY_PERCENT_SHADER.remove(view);
                    try { view.getPaint().setShader(original); } catch (Throwable ignored) { }
                }
                if (STATUS_CLOCK_DRAW_SHADER.containsKey(view)) {
                    android.graphics.Shader original = STATUS_CLOCK_DRAW_SHADER.remove(view);
                    try { view.getPaint().setShader(original); } catch (Throwable ignored) { }
                }
            }
        });

        // 全局触摸监听：ColorOS 通知面板会拦截状态栏区域触摸，时钟自身的 OnTouchListener 收不到。
        // 这里 hook 所有 View 的 dispatchTouchEvent，仅当按下点在已识别时钟的屏幕边界内、且
        // 几乎无位移（点击）或按住 500ms（长按）时才切换显秒；不消费事件，下拉通知栏不受影响。
        XposedBridge.hookAllMethods(android.view.View.class, "dispatchTouchEvent", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) {
                if (sSelfDisabled
                        || !(param.args != null && param.args.length > 0
                        && param.args[0] instanceof MotionEvent)) {
                    return;
                }
                MotionEvent ev = (MotionEvent) param.args[0];
                // vc453: top-edge gesture opens the notification shade / control centre.
                // Recolour once immediately; keep the 1s tick for power saving.
                handleStatusIconPanelTouch(ev);
                if (sClockView == null) return;
                handleClockTouch(ev);
            }
        });

        // ColorOS 17 适配：系统自带状态栏显秒，但 5 分钟后会自动关闭；挂 hook 去掉该限制。
        installNativeSecondsHooks(lpparam.classLoader);

        // vc793 M5: alpha 转场诊断 + 显示帧 span 被洗掉时的修复；写入受 WRITING_CLOCK 保护。
        installClockAlphaDiagHook();
        // vc810: 诊断包专用——debug 源集实现，release 为空 stub。
        ClockVisibilityDiag.install(lpparam.classLoader);
        // vc401：状态栏图标整排渐变——1s 兜底扫描 + 广播即时刷新，不绑定固定图标名。
        installStatusIconDrawHook();
        installLockscreenBatteryTextHook();
        installStatusIconTicker();

        // DEBUG 抓凶探针：若有模块不走 setText 而是直接对时钟文本 removeSpan 洗色，
        // PROBE setText 看不到它。hook SpannableStringBuilder.removeSpan，仅当移除的是
        // ForegroundColorSpan 且文本是时钟格式时打印调用栈（1s 节流），直接定位真凶。
        installSpanTheftProbe();

        // ColorOS 16/17：系统时钟走 OplusClockExImpl#setTextWithRedOneStyle（官方红1样式），
        // 每次更新/变色都会重设文本、冲掉我们的颜色；在它之后再把小时色盖回去。
        installOplusClockStyleHook(lpparam.classLoader);

        // 澎湃OS3 适配：小米状态栏小钟与下拉通知栏大钟都会在我们上色之后，由
        // updateClock / updateTime / updateHeaderColor 再重设一遍文本或重新着色，
        // 把颜色 span 洗掉。挂在这些「系统本轮更新结束」的方法之后补色，比 setText 更晚、更稳。
        installXiaomiClockReapplyHooks(lpparam.classLoader);

        if (BuildConfig.DEBUG) {
            XposedBridge.log(LOG_PREFIX + "hook installed in SystemUI; device="
                    + Build.MANUFACTURER + "/" + Build.BRAND
                    + "; process=" + lpparam.processName + "; format=HH:mm:ss");
        }
    }

    // ==================================================================
    // ColorOS 17 原生显秒适配
    // ==================================================================

    /**
     * ColorOS 17 起系统自带「状态栏显示秒」，但会在 5 分钟后自动关闭。这里 hook 原生
     * {@code ClockSecondsController}，让显秒保持常开（不再 5 分钟自动关闭）：
     * <ul>
     *   <li>{@code isOplusFiveMinutesActive(long)} → true：让系统认为 5 分钟机制仍在生效，
     *       不去走「到期关闭」分支；</li>
     *   <li>{@code scheduleExpiryLocked(int, long)} → null：模式为「开」时跳过到期调度；</li>
     *   <li>{@code onUserOrModeChanged(int, int, long)} → 到期时间强制 0：永不安排自动关闭。</li>
     * </ul>
     * 控制器类不存在（非 ColorOS 17）时静默跳过，完全不影响旧机型。
     */
    private static void installNativeSecondsHooks(ClassLoader classLoader) {
        try {
            Class<?> controller = Class.forName(NATIVE_SECONDS_CONTROLLER, false, classLoader);
            XposedBridge.hookAllMethods(controller, "isOplusFiveMinutesActive", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) {
                    param.setResult(Boolean.TRUE);
                }
            });
            XposedBridge.hookAllMethods(controller, "scheduleExpiryLocked", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) {
                    try {
                        if (param.args != null && param.args.length >= 1
                                && ((Number) param.args[0]).intValue() == 1) {
                            param.setResult(null);
                        }
                    } catch (Throwable ignored) {
                        // 参数异常时交给系统原逻辑
                    }
                }
            });
            XposedBridge.hookAllMethods(controller, "onUserOrModeChanged", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) {
                    try {
                        if (param.args != null && param.args.length >= 3
                                && ((Number) param.args[1]).intValue() == 1) {
                            param.args[2] = 0L;
                        }
                    } catch (Throwable ignored) {
                        // 参数异常时交给系统原逻辑
                    }
                }
            });
            sNativeSeconds = true;
            if (BuildConfig.DEBUG) {
                XposedBridge.log(LOG_PREFIX + "ColorOS 17 native seconds hooks installed");
            }
        } catch (Throwable ignored) {
            // 非 ColorOS 17（无该类）→ 继续走通用的 setText 追加秒路径
            sNativeSeconds = false;
        }
    }

    /**
     * ColorOS 16/17：hook 系统时钟的 {@code OplusClockExImpl#setTextWithRedOneStyle}。
     *
     * <p>系统在每次 {@code Clock#updateClock} / {@code Clock#onDarkChanged} 时都会调用它重设时钟文本，
     * 并可能带上系统自己的「红1」前景色 Span。我们的 setText after-hook 虽然也会跑，但有时会被它
     * 随后应用的样式冲掉 → 表现为「自定义小时色一会儿就变回默认」。</p>
     *
     * <p>这里在它<b>之后</b>再把小时色盖回去（只上色、不追加秒），保证我们的颜色是最后一次写入。
     * 类/方法不存在时静默跳过，不影响旧机型。</p>
     */
    private static void installOplusClockStyleHook(ClassLoader classLoader) {
        try {
            Class<?> clockEx = Class.forName(OPLUS_CLOCK_EX, false, classLoader);
            XposedBridge.hookAllMethods(clockEx, "setTextWithRedOneStyle", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                    try {
                        TextView view = sClockView;
                        if (view != null) {
                            // 系统该方法会 Handler.post 一个异步 Runnable 再 setText 并套「红1」样式，
                            // 这里同样 post 一次补色，排在它之后执行，保证最后写入的是我们的颜色。
                            scheduleReapply(view);
                        }
                    } catch (Throwable ignored) {
                        // 上色失败不影响时钟本身
                    }
                }
            });
            if (BuildConfig.DEBUG) {
                XposedBridge.log(LOG_PREFIX + "OplusClockEx setTextWithRedOneStyle hook installed");
            }
            // 真正的 setText 在 setTextWithRedOneStyle post 出来的异步 Runnable 里执行；
            // 在它「之后」再补色，才能压过系统随后应用的「红1」样式（这是「一秒就掉」的关键）。
            try {
                Class<?> runnable = Class.forName(
                        OPLUS_CLOCK_EX + "$setTextWithRedOneStyle$1", false, classLoader);
                XposedBridge.hookAllMethods(runnable, "run", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                        try {
                            TextView view = sClockView;
                            if (view != null) {
                                scheduleReapply(view);
                            }
                        } catch (Throwable ignored) {
                            // 忽略
                        }
                    }
                });
                if (BuildConfig.DEBUG) {
                    XposedBridge.log(LOG_PREFIX + "OplusClockEx $1#run hook installed");
                }
            } catch (Throwable ignored) {
                // 内部类名随混淆变化 → 跳过
            }
        } catch (Throwable ignored) {
            // 非 Oplus 时钟实现 → 跳过
        }
    }

    /**
     * ColorOS 17：把本模块的显秒开关同步到系统原生显秒键，让系统自身渲染秒。
     * 非 ColorOS 17（{@link #sNativeSeconds} 为假）时直接返回，不影响旧机型。
     */
    private static void mirrorNativeSeconds(ContentResolver cr, boolean enabled) {
        if (!sNativeSeconds || cr == null) {
            return;
        }
        try {
            Settings.Secure.putInt(cr, NATIVE_SECONDS_SETTING, enabled ? 1 : 0);
        } catch (Throwable ignored) {
            // 写入失败不影响我们自己的 setText 显秒
        }
    }

    // ==================================================================
    // 时钟视图配置（一次性）
    // ==================================================================

    /** 首次命中状态栏时钟时做：读状态、固定宽度防移位、挂切换监听。每个视图只做一次。 */
    private static void configureClockView(TextView view) {
        if (!isStatusBarClock(view)) {
            return;
        }
        // vc777: start this instance's watchdog deadline as soon as it is recognized,
        // even if the system never issues a first clock setText on this ROM.
        noteClockWatchDiscovered(view);
        // 缓存时钟视图与其屏幕边界（供全局 dispatchTouchEvent 监听做点击/长按命中判断）。
        // 必须放在 CONFIGURED 去重检查之前：WeakHashMap 依赖 equals/hashCode，而部分厂商时钟
        // （如 Oplus StatClock）覆写了 equals，不同实例会被误判为「已配置」而提前 return，
        // 导致 sClockView 永远赋值不上 → 长按命中区为空 → 长按无反应（C16 实测复现）。
        // 不再给时钟挂 OnTouchListener：ColorOS 通知面板会拦截状态栏区域触摸，时钟自身收不到事件；
        // 全局监听在 dispatchTouchEvent 层命中时钟边界，且不消费事件，下拉通知栏不受影响。
        try {
            // 只在「真的显示在状态栏」时抢占缓存（HyperOS「秒数卡住」的根因就在这里）：
            // 小米 HyperOS 状态栏同时存在 statusbar.policy.Clock / statusbar.views.MiuiClock 等多个实例，
            // 且 AOD、锁屏、下拉面板里的 Clock 也在每秒 setText（尺寸 0x0、不可见）。
            // 旧逻辑无条件 sClockView = view，缓存每秒都被劫持到 0x0 隐藏实例上；用户点一下关显秒时，
            // 文本写进了那个不可见视图，真正显示的时钟停在最后那次带秒的文本上
            // → 用户看到「秒数卡住不动」，要等系统下一次分钟更新（几秒到一分钟）才恢复。
            if (isLiveStatusBarClock(view) || sClockView == null) {
                sClockView = view;
                refreshClockRect(view);
                if (BuildConfig.DEBUG) {
                    XposedBridge.log(LOG_PREFIX + "clock view cached; bounds=" + sClockRect
                            + " gesture=" + ClockSecondsConfig.getGesture(view.getContext().getContentResolver()));
                }
            }
        } catch (Throwable ignored) {
            // 缓存失败不影响显示
        }
        // vc411: the low-power ticker is stopped at module start until SystemUI
        // attaches its clock. Start it as soon as a live clock is configured and
        // the switch is on, so reboot while enabled still restores the colors.
        try {
            if (!sStatusIconGradientOn) {
                sStatusIconGradientOn = ClockSecondsConfig.isStatusIconGradientEnabled(
                        view.getContext().getContentResolver());
            }
            if (BuildConfig.DEBUG) XposedBridge.log(LOG_PREFIX + "icon clock hook on="
                    + sStatusIconGradientOn + " sched=" + sStatusIconTickerScheduled
                    + " self=" + sSelfDisabled);
            if (sStatusIconGradientOn) startStatusIconTicker();
        } catch (Throwable t) {
            if (BuildConfig.DEBUG) XposedBridge.log(LOG_PREFIX + "icon clock hook err=" + t);
        }
        if (BuildConfig.DEBUG) {
            XposedBridge.log(LOG_PREFIX + "CONFIG CLOCK: " + resourceName(view)
                    + " | " + view.getClass().getName()
                    + " | parent=" + (view.getParent() == null ? "null" : view.getParent().getClass().getName())
                    + " lpw=" + (view.getLayoutParams() == null ? -1 : view.getLayoutParams().width));
        }
        synchronized (CONFIGURED) {
            if (!CONFIGURED.add(view)) {
                return;
            }
        }

        ensureStateLoaded(view);

        // 固定占位宽度，避免秒数变化把旁边的日期/图标推动（沿用 betterclock 的稳宽做法）。
        //
        // 只在 ColorOS 系（OPPO / 一加 / realme）启用：
        // 小米 HyperOS 的 MiuiClock 是 wrap_content 且没有重写 onMeasure，锁定宽度会让
        // TextView 在固定宽度内无法完整绘制文本，状态栏时间整块消失（issue #2）。
        //
        // vc316 起改为「只锁容器宽度」：minWidth 与 maxWidth 都钉到最宽字符串 88:88:88 的实测宽度，
        // 容器宽度恒定 → 旁边图标不被推动；文字本身用系统比例数字，保持紧凑。
        if (isOplusDevice()) {
            // vc316：容器宽度钉死到「能出现的最宽字符串」88:88:88 的实测宽度，
            // 这样 Clock 视图宽度恒定，秒数变化不会推挤旁边的图标；
            // 同时不再切 tnum（等宽数字会把每个 1 撑满整格、显得松散），
            // 保留系统比例数字，恢复紧凑观感。
            try {
                // 只设 minWidth：给短字符串一个下限，长字符串不会被裁剪
                // （实测 StatClock 会覆写 getMaxWidth/onMeasure，setMaxWidth 既无效还可能裁剪文本）。
                int width = (int) Math.ceil(view.getPaint().measureText("88:88:88"))
                        + view.getCompoundPaddingLeft() + view.getCompoundPaddingRight();
                view.setMinWidth(width);
                // vc321：等宽数字（tnum）让每个数字格宽度一致 → 文本宽度恒定、图标不再随秒跳；
                // 再把整体横向压缩 8%，把 tnum 比比例数字多出来的宽度收回去，观感接近紧凑版。
                applyTnumKeepingExisting(view);
                view.setTextScaleX(0.92f);
            } catch (Throwable ignored) {
                // 测量失败不影响核心功能
            }
        } else if (isXiaomiDevice()) {
            // 小米 HyperOS（issue #10）：MiuiClock / statusbar.policy.Clock 是 wrap_content，
            // 比例数字宽度随秒数变化 → 时钟每秒左右抖动、推挤旁边图标。
            // 不锁宽度（issue #2 教训：锁宽会让 HyperOS 时钟整块消失），只切等宽数字（tnum）。
            // 注意必须「追加」而不是覆盖：MIUI 自己设置了圆角字形等特性，直接覆盖会让数字不圆润、冒号变方。
            applyTnumKeepingExisting(view);
        }
    }

    /** 刷新时钟视图当前屏幕边界（每次配置时调用，覆盖旋转/状态变化；按下时也会再刷新一次）。 */
    private static void refreshClockRect(View view) {
        try {
            int[] loc = new int[2];
            view.getLocationOnScreen(loc);
            synchronized (sClockRectLock) {
                sClockRect.set(loc[0], loc[1], loc[0] + view.getWidth(), loc[1] + view.getHeight());
            }
            if (BuildConfig.DEBUG) {
                XposedBridge.log(LOG_PREFIX + "refreshClockRect: bounds=" + sClockRect
                        + " size=" + view.getWidth() + "x" + view.getHeight()
                        + " attached=" + view.isAttachedToWindow());
            }
        } catch (Throwable ignored) {
            // 视图未布局时拿不到，等下次配置/按下再刷新
        }
    }

    /**
     * 从已配置的时钟视图里挑一个「真正在状态栏区域、且已布局」的视图。
     *
     * <p>用于修正两种情况：① 首次缓存时视图还没布局（bounds 全 0）；② 误缓存到下拉面板/QS 面板
     * 的时钟（面板关闭时 0 尺寸，命中区永远为空 → 长按没反应）。状态栏时钟在最上方，取 y 最小者。</p>
     */
    private static TextView pickClockView() {
        TextView best = null;
        int bestY = Integer.MAX_VALUE;
        int[] loc = new int[2];
        int total = 0, laid = 0, inBar = 0;
        synchronized (CONFIGURED) {
            for (TextView v : CONFIGURED) {
                total++;
                try {
                    if (!v.isAttachedToWindow() || v.getWidth() <= 0 || v.getHeight() <= 0) {
                        continue;
                    }
                    laid++;
                    v.getLocationOnScreen(loc);
                    if (loc[1] < 0 || loc[1] > 220) {   // 只认状态栏区域（顶部 220px 内）
                        continue;
                    }
                    // 同尺寸但被隐藏的「双胞胎」不能选：HyperOS 有 Clock + MiuiClock 两个实例，
                    // 选错那个会把文本写进看不见的视图（秒数卡住不动的根因）。
                    if (v.getVisibility() != View.VISIBLE || v.getAlpha() < 0.2f) {
                        continue;
                    }
                    inBar++;
                    if (loc[1] < bestY) {
                        bestY = loc[1];
                        best = v;
                    }
                } catch (Throwable ignored) {
                    // 单个视图异常不影响其它
                }
            }
        }
        if (BuildConfig.DEBUG) {
            XposedBridge.log(LOG_PREFIX + "pickClockView: total=" + total + " laid=" + laid
                    + " inBar=" + inBar + " best=" + (best != null ? resourceName(best) + "@y=" + bestY : "null"));
        }
        return best;
    }

    // ==================================================================
    /** 是否「真的显示在状态栏上」：注册表判定可写 + 角色为状态栏/日期钟。 */
    private static boolean isLiveStatusBarClock(TextView v) {
        try {
            if (v == null) {
                return false;
            }
            ClockRoleClassifier.Result role = classifyClock(v, v.getText());
            if (role == null || !role.writable || !role.role.isStatusBar()) {
                return false;
            }
            return v.getVisibility() == View.VISIBLE && v.getAlpha() >= 0.2f;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 当前所有「真的在状态栏上显示」的时钟实例快照。
     *
     * <p>HyperOS（小米）状态栏同时挂着 statusbar.policy.Clock 与 statusbar.views.MiuiClock
     * 等多个实例，只给其中一个写文本，另一个就会停在旧文本上（用户实际看到的是
     * 「点了关显秒，秒数卡住不动」）。所以凡是切换显秒/刷新配置，都要对全部存活实例各写一次。</p>
     */
    private static List<TextView> liveStatusBarClocks() {
        List<TextView> out = new ArrayList<>();
        synchronized (CONFIGURED) {
            for (TextView v : new ArrayList<>(CONFIGURED)) {
                try {
                    CharSequence cur = v.getText();
                    boolean timeLike = looksLikeClockText(cur)
                            || looksLikeClockText(BASE_TEXT.get(v));
                    if (isClockEnabled(v) && isLiveStatusBarClock(v) && timeLike) {
                        out.add(v);
                    }
                } catch (Throwable ignored) {
                    // 单个实例异常不影响其它
                }
            }
        }
        return out;
    }

    /**
     * 下拉通知面板顶部的大时钟（ColorOS：oplus_qs_clock / OplusQSClock）。
     *
     * <p>它和状态栏时钟一样是 TextView，setText 钩子本来就能拿到，但 isClockNameExcluded
     * 刻意排除了 qsclock（三星 QSClockIndicatorView 资源名就是 clock，误中会把 sClockView
     * 指到面板时钟，面板收起时 0 尺寸 → 长按热区为空）。这里单独识别它，只用于
     * 「同样显秒、同样上色」，绝不写 sClockView、绝不参与触摸切换。</p>
     */
    private static boolean isQsClock(TextView view) {
        if (view == null || isAlarmUiView(view)) {
            return false;
        }
        try {
            ClockRoleClassifier.Result role = classifyClock(view, view.getText());
            if (role != null) {
                // vc741: 通知头/通知顶行里的时间不是面板大钟，不能写秒/上色。
                if (role.role == ClockRoleClassifier.Role.NOTIFICATION_HEADER
                        && qsMatchReason(view).isEmpty()) {
                    return false;
                }
                if (role.role.isShade()) {
                    return true;
                }
                if (role.role.isStatusBar()) {
                    return false;
                }
            }
            // ColorOS 16 实测两个都被 setText 覆盖：
            //   qs_footer_clock | SimpleQsClock  → 下拉通知面板顶部那个大时钟
            //   oplus_qs_clock  | OplusQSClock   → 二次下拉的控制中心大时钟
            String name = resourceName(view);
            if ("qs_footer_clock".equals(name) || "oplus_qs_clock".equals(name)) {
                return true;
            }
            String cls = view.getClass().getName().toLowerCase(Locale.ROOT);
            if (cls.contains("qsclock") || isXiaomiShadeClock(view)) {
                return true;
            }
            // vc361：其它 ROM 的面板大钟可能换类名/资源名，用「面板结构 + 时间文本」兜底。
            return !qsGenericMatchReason(view).isEmpty();
        } catch (Throwable t) {
            return false;
        }
    }

    /** vc360/vc361：通知栏时钟识别来源，便于区分「没识别」与「识别了但掉色」。 */
    private static String qsMatchReason(TextView view) {
        try {
            String name = resourceName(view);
            if ("qs_footer_clock".equals(name) || "oplus_qs_clock".equals(name)) {
                return "resource:" + name;
            }
            String cls = view.getClass().getName();
            if (cls.toLowerCase(Locale.ROOT).contains("qsclock")) {
                return "class:" + cls;
            }
            if (isXiaomiShadeClock(view)) {
                return "xiaomi-shade";
            }
            return qsGenericMatchReason(view);
        } catch (Throwable ignored) {
        }
        return "";
    }

    /**
     * vc360：把 TextView 当前文本上的颜色 span 状态整理成诊断 JSON。
     * stage="status" 表示状态栏；stage="qs" 表示通知栏/下拉面板。
     */
    /**
     * vc598：前后缀字号体检。
     *
     * <p>判断「滑动滑块后到底有没有生效」：把 Secure 里的设置值、模块当前使用的百分比、
     * 时间实际字号、真正写进 Span 的字号放在一起比。</p>
     *
     * <ul>
     *   <li>{@code off}：前后缀开关关着，字号本来就不会显示；</li>
     *   <li>{@code no_mark}：还没画过带附加文字的时间（内容为空或时钟没重绘）；</li>
     *   <li>{@code stale}：模块仍在用旧百分比 → 广播/写盘没到；</li>
     *   <li>{@code mismatch}：百分比一致但实际字号对不上 → 时钟没按新字号重绘；</li>
     *   <li>{@code ok_fit}：生效，但被状态栏槽位压缩过（时间字号不变）；</li>
     *   <li>{@code ok}：生效。</li>
     * </ul>
     */
    private static org.json.JSONObject markCheckJson(android.content.ContentResolver cr) {
        org.json.JSONObject o = new org.json.JSONObject();
        try {
            int settingsPercent = ClockSecondsConfig.getMarkSizePercent(cr);
            int loaded = sMarkDiagPercent;
            int clockPx = sMarkDiagClockPx;
            int applied = sMarkDiagMarkPx;
            long at = sMarkDiagAt;
            int expected = clockPx > 0
                    ? Math.round(clockPx * settingsPercent / 100f) : -1;
            String state;
            if (!sMarkOn) {
                state = "off";
            } else if (ClockSecondsConfig.shouldHideMarkWhenSecondsOff(
                    sMarkHideWhenSecondsOff, sSecondsEnabled)) {
                state = "hidden_by_seconds";
            } else if (loaded < 0 || applied < 0 || clockPx <= 0) {
                state = "no_mark";
            } else if (loaded != settingsPercent) {
                state = "stale";
            } else if (expected > 0 && !sMarkDiagFit && Math.abs(applied - expected) > 1) {
                state = "mismatch";
            } else if (sMarkDiagFit) {
                state = "ok_fit";
            } else {
                state = "ok";
            }
            o.put("state", state);
            o.put("on", sMarkOn);
            o.put("hideWhenSecondsOff", sMarkHideWhenSecondsOff);
            o.put("mode", sMarkMode);
            o.put("position", sMarkPosition);
            o.put("prefixMode", sMarkPrefixMode);
            o.put("suffixMode", sMarkSuffixMode);
            o.put("settingsPercent", settingsPercent);
            o.put("loadedPercent", loaded);
            o.put("clockPx", clockPx);
            o.put("appliedPx", applied);
            o.put("expectedPx", expected);
            o.put("fit", sMarkDiagFit);
            o.put("at", at);
            o.put("ageMs", at <= 0 ? -1 : System.currentTimeMillis() - at);
            boolean wrap = false;
            try {
                android.view.ViewGroup.LayoutParams lp = sClockView == null
                        ? null : sClockView.getLayoutParams();
                wrap = lp != null && lp.width == android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
            } catch (Throwable ignored) {
            }
            o.put("wrapClock", wrap);
            o.put("colorOn", sMarkColor);
            o.put("hourColorOn", sHourColorOn);
            o.put("gradientOn", sGradientOn);
            o.put("adaptiveColor", sAdaptiveColor);
            int sysColor = sClockView == null ? -1 : sClockView.getCurrentTextColor();
            o.put("viewTextColor", sysColor);
            o.put("markColor", (sMarkColor && sClockView != null)
                    ? markSolidColor(sClockView) : sysColor);
            o.put("followsSystem", !sMarkColor);
            o.put("unlockAt", sUnlockAt);
            o.put("unlockAgeMs", sUnlockAt <= 0 ? -1 : System.currentTimeMillis() - sUnlockAt);
            o.put("unlockBefore", sUnlockBefore);
            o.put("unlockAfter", sUnlockAfter);
            o.put("unlockBar", sUnlockBar);
            o.put("unlockEnabled", sUnlockEnabled);
            o.put("unlockWrote", sUnlockWrote);
            o.put("unlockCount", sUnlockCount);
        } catch (Throwable ignored) {
            // 诊断字段异常不影响其它体检项
        }
        return o;
    }

    private static org.json.JSONObject colorStateJson(TextView view, ContentResolver cr, String stage) {
        org.json.JSONObject o = new org.json.JSONObject();
        try {
            o.put("stage", stage == null ? "" : stage);
            if (view == null) {
                o.put("applicable", false);
                o.put("state", "no_view");
                return o;
            }
            o.put("applicable", true);
            CharSequence ct = view.getText();
            String text = ct == null ? "" : ct.toString().replace("\u200B", "");
            boolean isSpanned = ct instanceof Spanned;
            boolean hasSpan = false, hasGradientSpan = false;
            int spanColor = -1, spanStart = -1, spanEnd = -1;
            if (isSpanned) {
                Spanned sp = (Spanned) ct;
                ForegroundColorSpan[] fs = sp.getSpans(0, sp.length(), ForegroundColorSpan.class);
                if (fs.length > 0) {
                    hasSpan = true;
                    spanColor = fs[0].getForegroundColor();
                    spanStart = sp.getSpanStart(fs[0]);
                    spanEnd = sp.getSpanEnd(fs[0]);
                }
                GradientTextSpan[] gs = sp.getSpans(0, sp.length(), GradientTextSpan.class);
                if (gs.length > 0) {
                    hasGradientSpan = true;
                    if (!hasSpan) {
                        spanStart = sp.getSpanStart(gs[0]);
                        spanEnd = sp.getSpanEnd(gs[0]);
                    }
                }
            }
            int[] expected = ClockSecondsConfig.getDigitColors(cr);
            boolean needsColor = false;
            if (expected != null) {
                for (int c : expected) {
                    if (c != ClockSecondsConfig.DIGIT_COLOR_FOLLOW) {
                        needsColor = true;
                        break;
                    }
                }
            }
            boolean enabled = isClockEnabled(view);
            boolean hourColorOn = ClockSecondsConfig.isHourColorEnabled(cr);
            boolean qs = "qs".equals(stage);
            String state;
            if (qs && !sQsClockOn) {
                state = "qs_off";
            } else if (!enabled) {
                state = "disabled";
            } else if (!hourColorOn) {
                state = "hour_color_off";
            } else if (!needsColor) {
                state = "follow_only";
            } else if (!isSpanned) {
                state = "stripped";
            } else if (!hasSpan && !hasGradientSpan) {
                state = "no_span";
            } else if (hasGradientSpan) {
                state = "ok_gradient";
            } else {
                state = "ok";
            }
            o.put("state", state);
            o.put("isSpanned", isSpanned);
            o.put("hasColorSpan", hasSpan);
            o.put("hasGradientSpan", hasGradientSpan);
            o.put("spanColor", spanColor);
            o.put("spanStart", spanStart);
            o.put("spanEnd", spanEnd);
            o.put("needsAppliedColor", needsColor);
            o.put("hourColorEnabled", hourColorOn);
            o.put("viewTextColor", view.getCurrentTextColor());
            o.put("expectedColor", expected != null && expected.length > 0 ? expected[0] : -1);
            o.put("expectedDigitColors", java.util.Arrays.toString(expected));
            o.put("text", text.length() > 16 ? text.substring(0, 16) : text);
        } catch (Throwable t) {
            try {
                o.put("error", String.valueOf(t));
            } catch (Throwable ignored) {
            }
        }
        return o;
    }

    // ==================================================================
    // 小米 HyperOS 3 适配：状态栏小钟 + 下拉通知栏大钟
    // ==================================================================

    /**
     * 视图是否位于下拉通知面板（含控制中心）内部。
     *
     * <p>HyperOS 的状态栏时钟（statusbar.views.MiuiClock）与通知面板大钟可能是同一个类，
     * 单看类名分不出来，只能看祖先链：面板里的实例祖先一定含 controlcenter / shade /
     * NotificationPanel 之类的容器。结果按视图缓存（父链在一个窗口生命周期内不变）。</p>
     */
    private static final java.util.WeakHashMap<View, Boolean> SHADE_MEMBERS =
            new java.util.WeakHashMap<>();

    private static boolean isInsideShade(View view) {
        if (view == null) {
            return false;
        }
        Boolean cached = SHADE_MEMBERS.get(view);
        if (cached != null && view.isAttachedToWindow()) {
            return cached;
        }
        if (cached != null) {
            SHADE_MEMBERS.remove(view);   // vc793 M23: reattached views may have a new parent chain
        }
        boolean inside = false;
        try {
            ViewParent parent = view.getParent();
            for (int depth = 0; parent != null && depth < 16; depth++) {
                if (parent instanceof View
                        && isShadeHostClassName(((View) parent).getClass().getName())) {
                    inside = true;
                    break;
                }
                parent = parent.getParent();
            }
        } catch (Throwable ignored) {
            // 取祖先链失败时按「不在面板里」处理，最坏退化成加补丁前的行为
        }
        SHADE_MEMBERS.put(view, inside);
        return inside;
    }

    private static boolean isShadeHostClassName(String className) {
        String cn = className.toLowerCase(Locale.ROOT);
        return cn.contains("controlcenter") || cn.contains("notificationshade")
                || cn.contains("notificationpanel") || cn.contains("notificationstack")
                || cn.contains("shade");
    }

    /**
     * 文本是否像「日期行」而不是时钟：含 年/月/日/周/星期 且不是纯 HH:mm(:ss) 形态。
     *
     * <p>小米 HyperOS / MIUI 通知栏与锁屏的日期行（如「11月19日 星期四」）与状态栏时钟同类，
     * 会被内置识别规则误判成时钟 → 被追加秒数后显示成「周四:41」。真正的时钟文本不会出现
     * 这些中文字，因此按文本否决最稳，且不依赖各版本不同的资源名 / 容器类名。</p>
     */
    private static boolean isDateLikeText(CharSequence text) {
        if (text == null) {
            return false;
        }
        String s = text.toString();
        // U-20261120②：去掉首尾空白与零宽字符再判定。writeTime 会在「周五」后补 \u200B
        // 防 ROM 模式重建；这里不剥的话 rest 会变成「周五\u200B」，精确匹配失败后落到
        // contains("周")，把真实状态栏时钟误判成日期行（onDraw 会跳过热区/秒数刷新）。
        int start = 0, end = s.length();
        while (start < end && isClockPadding(s.charAt(start))) {
            start++;
        }
        while (end > start && isClockPadding(s.charAt(end - 1))) {
            end--;
        }
        s = s.substring(start, end);
        if (s.isEmpty() || s.length() > 48) {
            return false;
        }
        // 没有「数字:数字」时间形态时，按纯日期/星期行判定（11月19日 星期四 / 周五）。
        if (!s.matches(".*\\d{1,2}[:：]\\d{2}.*")) {
            return s.contains("月") || s.contains("日") || s.contains("周")
                    || s.contains("星期") || s.contains("年");
        }
        // 有时间前缀时不能只看「出现过 数字:数字」就放行：小米 horizontal_time 会给
        // 「18:00 11月20日 周五」这种时间+日期混合文本，被误当成时钟后会追加秒变成
        // 「18:00 11月20日 周五:40 周五」。这里剥掉开头的 HH:mm(:ss)，剩余部分只允许
        // 「周X/星期X」后缀（appendMark 的结果）；还残留 月/日/年 或其他日期字段 → 日期行。
        String rest = s.trim().replaceFirst("^\\d{1,2}[:：]\\d{2}([:：]\\d{2})?", "").trim();
        if (rest.isEmpty() || rest.matches("^(周[一二三四五六日天]|星期[一二三四五六日天])$")) {
            return false;
        }
        return rest.contains("月") || rest.contains("日") || rest.contains("周")
                || rest.contains("星期") || rest.contains("年");
    }

    /** 文本是否是可接管的时钟文本：委托严格解析器，拒绝业务文本/纯日期/空占位。 */
    private static boolean looksLikeClockText(CharSequence text) {
        return ClockTextParser.isClockText(text);
    }

    /** vc791 H6: 自产文本（日期占位/右贴垫片/尾部零宽）也可能被守卫看到，回退 BASE_TEXT。 */
    private static boolean isModuleRenderedText(CharSequence text) {
        if (text == null) return false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\u200B' || c == '\uE000' || c == '\uFEFF') return true;
        }
        return false;
    }

    /** vc791 H6: 当前视图文本或 BASE_TEXT 任一可解析即认可。 */
    private static boolean looksLikeClockTextForView(TextView view) {
        if (view == null) return false;
        return looksLikeClockText(view.getText()) || looksLikeClockText(BASE_TEXT.get(view));
    }

    /**
     * 大屏/平板才启用状态栏“时间 + 日期/星期”混合时钟适配。
     *
     * <p>手机用户绝大多数仍是 HH:mm 纯时钟，继续走原有 dateLike 排除规则，零影响。</p>
     */
    private static boolean isLargeScreenClockAdaptationEnabled(Context ctx) {
        try {
            if (ctx == null) {
                return false;
            }
            return ctx.getResources().getConfiguration().smallestScreenWidthDp >= 600;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 严格识别状态栏上的“时间 + 日期/星期”混合时钟（大屏/平板）。 */
    private static boolean isStatusBarDateClock(TextView view, CharSequence text) {
        if (view == null || text == null
                || !isLargeScreenClockAdaptationEnabled(view.getContext())) {
            return false;
        }
        ClockTextParser.Parsed parsed = ClockTextParser.parse(text);
        if (parsed == null || !parsed.hasDate) {
            return false;
        }
        ClockRoleClassifier.Result role = classifyClock(view, text);
        return role != null && role.role == ClockRoleClassifier.Role.DATE;
    }

    /**
     * 下拉面板/通知栏头里的「时间 + 日期」时钟。
     *
     * <p>小米 horizontal_time 的文本是「18:55:25 11月21日 周六」，
     * 旧逻辑只用 isDateLikeText 把它当日期行排掉，导致它 never 进 QS_CLOCKS、
     * 永远不写秒。这里按角色（shade）识别：只要是面板/通知栏头角色，
     * 且同时有时间+日期，就允许接管；纯日期行没有 hasTime，仍会被拒绝。</p>
     */
    private static boolean isShadeDateClock(TextView view, CharSequence text) {
        if (view == null || text == null) {
            return false;
        }
        ClockTextParser.Parsed parsed = ClockTextParser.parse(text);
        if (parsed == null || !parsed.hasTime() || !parsed.hasDate) {
            return false;
        }
        ClockRoleClassifier.Result role = classifyClock(view, text);
        return role != null && role.role.isShade();
    }

    /** vc450: ColorOS 自带字体的 bold 变体与常规等宽，StyleSpan 视觉无效；直接开 TextPaint 合成粗体。 */
    private static final class FakeBoldSpan extends CharacterStyle {
        @Override public void updateDrawState(android.text.TextPaint tp) {
            tp.setFakeBoldText(true);
        }
    }

    /**
     * 统一构造时钟文本：秒插在时间后，日期/星期/自定义附加文字保持原文；
     * 附加文字可放在时间前或后，日期钟不套用前后缀样式。
     *
     * <p>返回的区间都是最终文本里的绝对下标：{@code timeStart..timeEnd} 是时间本身
     * （逐位颜色 / 渐变 / 加粗只作用于此），{@code markStart..markEnd} 是附加文字
     * （小字号 / 弱化色），{@code gapStart} 是实验性右贴垫片的位置（仅后缀模式）。</p>
     */
    private static SpannableStringBuilder buildClockText(TextView view, CharSequence base,
            boolean withSeconds, int[] outTimeStart, int[] outTimeEnd, boolean[] outDateClock,
            int[] outMarkStart, int[] outMarkEnd, int[] outGapStart) {
        ClockTextParser.Parsed parsed = ClockTextParser.parse(base);
        boolean dateClock = parsed != null && parsed.hasDate && isStatusBarDateClock(view, base);
        String hhmm;
        String suffix;
        if (parsed != null) {
            hhmm = padHourIfNeeded(parsed.timePrefix);
            suffix = parsed.suffix;
        } else {
            hhmm = padHourIfNeeded(toHourMinute(base));
            suffix = "";
        }
        String timeText = hhmm + (withSeconds
                ? String.format(Locale.US, ":%02d", (int) ((System.currentTimeMillis() / 1000) % 60))
                : "");
        int timeEnd = timeText.length();
        boolean qs = isQsClock(view);
        int timeStart = 0;
        int gapStart = -1;
        int markStart = -1;
        int markEnd = -1;
        int markStart2 = -1;
        int markEnd2 = -1;
        String text;
        if (!sMarkLoaded) loadMarkConfig(view.getContext());
        boolean markHiddenBySeconds = ClockSecondsConfig.shouldHideMarkWhenSecondsOff(
                sMarkHideWhenSecondsOff, sSecondsEnabled);
        String prefixLabel = suffix.isEmpty() && !dateClock && !qs && sMarkOn
                && !markHiddenBySeconds ? markLabelForMode(sMarkPrefixMode, true) : "";
        String suffixLabel = suffix.isEmpty() && !dateClock && !qs && sMarkOn
                && !markHiddenBySeconds ? markLabelForMode(sMarkSuffixMode, false) : "";
        if (!prefixLabel.isEmpty() || !suffixLabel.isEmpty()) {
            String beforePart = prefixLabel.isEmpty() ? "" : prefixLabel + " ";
            String afterPart = suffixLabel.isEmpty() ? "" : " " + suffixLabel;
            text = beforePart + timeText + afterPart;
            timeStart = beforePart.length();
            if (!beforePart.isEmpty()) {
                markStart = 0;
                markEnd = beforePart.length();
            }
            if (!afterPart.isEmpty()) {
                markStart2 = timeStart + timeText.length();
                markEnd2 = text.length();
            }
        } else if (suffix.isEmpty()) {
            text = timeText;
        } else if (!dateClock && !qs
                && sMarkLayout == ClockSecondsConfig.MARK_LAYOUT_RIGHT) {
            // 槽位内右贴：时间与后缀之间放零绘制垫片（vc556，视觉上把空白移进时间与后缀之间）。
            gapStart = timeEnd;
            markStart = timeEnd + 1;
            text = timeText + "" + suffix;
            markEnd = text.length();
        } else {
            // 旧版：前导空格与后缀一起缩到 0.62，保持历史观感。
            markStart = timeEnd;
            text = timeText + " " + suffix;
            markEnd = text.length();
        }
        // vc793 M19: parser intentionally strips a system leading date; put it back on rebuild.
        String leadingDate = parsed != null ? ClockTextParser.leadingDatePart(base) : "";
        if (!leadingDate.isEmpty()) {
            int shift = leadingDate.length() + 1;
            text = leadingDate + " " + text;
            timeStart += shift;
            if (gapStart >= 0) gapStart += shift;
            if (markStart >= 0) markStart += shift;
            if (markEnd >= 0) markEnd += shift;
            if (markStart2 >= 0) markStart2 += shift;
            if (markEnd2 >= 0) markEnd2 += shift;
        }
        int timeEndAbs = timeStart + timeText.length();
        if (!text.endsWith("​")) {
            text = text + "​";
        }
        if (outTimeStart != null && outTimeStart.length > 0) {
            outTimeStart[0] = timeStart;
        }
        if (outTimeEnd != null && outTimeEnd.length > 0) {
            outTimeEnd[0] = timeEndAbs;
        }
        if (outDateClock != null && outDateClock.length > 0) {
            outDateClock[0] = dateClock;
        }
        if (outMarkStart != null && outMarkStart.length > 0) {
            outMarkStart[0] = markStart >= 0 ? markStart : markStart2;
        }
        if (outMarkEnd != null && outMarkEnd.length > 0) {
            outMarkEnd[0] = markStart >= 0 ? markEnd : markEnd2;
        }
        if (outGapStart != null && outGapStart.length > 0) {
            outGapStart[0] = gapStart;
        }
        SpannableStringBuilder out = new SpannableStringBuilder(text);
        // vc755: 非等宽字体下只给两位秒数套固定 advance，不固定 View/LayoutParams 宽度。
        if (withSeconds && isStatusBarClock(view) && isOplusDevice()) {
            applyFixedAdvanceToSeconds(view, out, timeText);
        }
        // vc719: 前缀 / 后缀各自独立上样式，单后缀也必须走到 applyMarkColor。
        if (markStart >= 0 && markEnd > markStart) {
            styleMarkRanges(out, view, new int[]{markStart}, new int[]{markEnd});
        }
        if (markEnd2 > markStart2) {
            styleMarkRanges(out, view, new int[]{markStart2}, new int[]{markEnd2});
        }
        if (sMarkColor) {
            int directColor = markSolidColor(view);
            if (markStart >= 0 && markEnd > markStart) {
                out.setSpan(new ForegroundColorSpan(directColor), markStart, markEnd,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            if (markEnd2 > markStart2) {
                out.setSpan(new ForegroundColorSpan(directColor), markStart2, markEnd2,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        if (gapStart >= 0) {
            out.setSpan(new SuffixGapSpan(0), gapStart, gapStart + 1,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        // vc448：只给「时间」区间挂粗体 span，前后缀保持原样。
        // FakeBoldSpan 只改绘制粗体，宽度/冒号仍走系统实时测量。
        // 只加粗状态栏时钟，下拉面板（QS）时钟保持原样，避免影响另一处独立设置。
        if (sClockBoldOn && !qs && timeEndAbs > timeStart) {
            out.setSpan(new FakeBoldSpan(), timeStart, timeEndAbs,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return out;
    }

    /**
     * HyperOS 下拉通知面板里的大时钟。
     *
     * <p>已知容器：com.android.systemui.controlcenter.phone.widget.NotificationShadeFakeStatusBarClock
     * （HyperCeiler 的 FixColor 就是 hook 它的 updateHeaderColor 来强制大钟着色）；
     * 大钟本体通常是 statusbar.views.MiuiClock（miuiClockName=big_time）。</p>
     */
    private static boolean isXiaomiShadeClock(TextView view) {
        if (view == null || !isXiaomiDevice()) {
            return false;
        }
        try {
            String cls = view.getClass().getName().toLowerCase(Locale.ROOT);
            String name = resourceName(view);
            // 名字已经是状态栏时钟形态的，一律不当大钟（HyperOS 的 MiuiClock 在状态栏和面板里
            // 是两个实例，靠名字区分最稳，不依赖各版本不同的容器类名）。
            if ("clock".equals(name) || "status_bar_clock".equals(name)) {
                return false;
            }
            // 锁屏 / AOD 的玻璃时钟（com.miui.clock.MiuiTextGlassView，资源名 time_view / colon_view）
            // 也会被判定成「在面板里」——它的祖先链确实经过面板容器，但它其实是锁屏时钟。
            // 用户反馈「锁屏时间被动了」，这里按类名 + 祖先链双重排除，绝不接管。
            if (cls.contains("miuitextglassview") || isInsideKeyguard(view)) {
                return false;
            }
            // 用户日志（2026-11-01，HyperOS 3.0.305.0.WNPCNXM）实测：大钟资源名就是 big_time，
            // 本体类是 com.android.systemui.statusbar.views.MiuiNotificationHeaderClock，
            // 另有一个同名的 MiuiClock 实例。名字足够唯一，直接认定，不再依赖祖先链。
            if ("big_time".equals(name) || cls.contains("notificationheaderclock")) {
                if (BuildConfig.DEBUG && LOGGED_CANDIDATES.add("XMSHADE|" + name + "|" + cls)) {
                    XposedBridge.log(LOG_PREFIX + "XIAOMI shade clock: " + name + " | " + cls);
                }
                return true;
            }
            boolean clockLike = cls.contains("miuiclock")
                    || name.contains("bigtime")
                    || name.contains("shade_clock") || name.contains("notification_clock")
                    || ((cls.contains("clock") || name.contains("clock"))
                            && looksLikeClockTextForView(view));
            if (!clockLike) {
                return false;
            }
            boolean inside = isInsideShade(view);
            if (inside && BuildConfig.DEBUG
                    && LOGGED_CANDIDATES.add("XMSHADE|" + name + "|" + cls)) {
                XposedBridge.log(LOG_PREFIX + "XIAOMI shade clock: " + name + " | " + cls);
            }
            return inside;
        } catch (Throwable t) {
            return false;
        }
    }
    /** 已挂过的小米补色 hook（类名#方法名），避免重复挂载。 */
    private static final Set<String> XIAOMI_REAPPLY_HOOKED = new HashSet<>();

    /**
     * 澎湃OS3 核心补丁：在小米时钟 / 通知面板大钟的「系统本轮更新方法」结束之后补一次颜色。
     *
     * <p>为什么不只靠 setText 钩子：HyperOS 3 的 android.hardware.Pailrk（混淆类）会在
     * TextView.setText 之外再把 CharSequence 重建为纯 String，setText 的 after 仍然太早；
     * updateClock / updateTime / updateHeaderColor 才是「这一轮刷新真正结束」的位置。</p>
     */
    private static void installXiaomiClockReapplyHooks(ClassLoader classLoader) {
        if (!isXiaomiDevice()) {
            return;
        }
        String[] classNames = {
                "com.android.systemui.statusbar.policy.Clock",
                "com.android.systemui.statusbar.views.MiuiClock",
                "com.android.systemui.controlcenter.phone.widget.NotificationShadeFakeStatusBarClock",
                "com.android.systemui.statusbar.phone.NotificationShadeWindowView",
        };
        String[] methodNames = {"updateClock", "updateTime", "updateHeaderColor", "onDarkChanged"};
        for (String className : classNames) {
            Class<?> clazz;
            try {
                clazz = Class.forName(className, false, classLoader);
            } catch (Throwable t) {
                // 类不存在（非 HyperOS 3 / 版本差异）：跳过，并把名字写进日志便于按用户日志补类名。
                if (BuildConfig.DEBUG) {
                    XposedBridge.log(LOG_PREFIX + "XIAOMI class missing: " + className);
                }
                continue;
            }
            for (String methodName : methodNames) {
                String key = className + "#" + methodName;
                if (!XIAOMI_REAPPLY_HOOKED.add(key)) {
                    continue;
                }
                try {
                    XposedBridge.hookAllMethods(clazz, methodName, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                            reapplyClockColorsAfterSystemUpdate(param.thisObject);
                        }
                    });
                    if (BuildConfig.DEBUG) {
                        XposedBridge.log(LOG_PREFIX + "XIAOMI reapply hook: " + key);
                    }
                } catch (Throwable ignored) {
                    // 方法不存在或被内联：跳过，其它路径照常
                }
            }
        }
    }

    /** 系统更新方法跑完后补色：thisObject 可能是时钟本体，也可能是包着大钟的容器。 */
    private static void reapplyClockColorsAfterSystemUpdate(Object target) {
        try {
            if (sSelfDisabled || WRITING_CLOCK.get()) {
                return;
            }
            if (target instanceof TextView) {
                TextView tv = (TextView) target;
                if (isStatusBarClock(tv) || (sQsClockOn && isQsClock(tv))) {
                    forceReapplyColors(tv);
                }
                return;
            }
            if (target instanceof ViewGroup) {
                reapplyInside((ViewGroup) target, 0);
            }
        } catch (Throwable ignored) {
            // 补色失败绝不崩宿主
        }
    }

    /** 递归找容器里的时钟视图并补色（面板大钟在 FakeStatusBarClock 的子树里）。 */
    private static void reapplyInside(ViewGroup root, int depth) {
        if (root == null || depth > 4) {
            return;
        }
        try {
            for (int i = 0; i < root.getChildCount(); i++) {
                View child = root.getChildAt(i);
                if (child instanceof TextView) {
                    TextView tv = (TextView) child;
                    if ((isStatusBarClock(tv) || (sQsClockOn && isQsClock(tv)))
                            && looksLikeClockTextForView(tv)) {
                        forceReapplyColors(tv);
                    }
                } else if (child instanceof ViewGroup) {
                    reapplyInside((ViewGroup) child, depth + 1);
                }
            }
        } catch (Throwable ignored) {
            // 单个子树异常不影响其它
        }
    }

    /** 面板时钟是否真的在显示：注册表判定可写 + 角色为面板/通知栏头。 */
    private static boolean isLiveQsClock(TextView view) {
        try {
            if (view == null) {
                return false;
            }
            ClockRoleClassifier.Result role = classifyClock(view, view.getText());
            return role != null && role.writable && role.role.isShade();
        } catch (Throwable t) {
            return false;
        }
    }

    /** 见过并接管的全部面板时钟实例（弱引用，面板回收后自动消失）。 */
    private static final WeakIdentitySet<TextView> QS_CLOCKS =
            new WeakIdentitySet<>();

    // vc382：面板大钟不能只靠 onDraw 兜底。Redmi 控制中心展开后 onDraw 往往只触发
    // 一次（且可能在 alpha=0 的动画帧），之后就再也不重绘，导致大钟停在 17:54:00。
    // 这里用一个进程级 QS ticker：只要存在可见的面板时钟，就每秒主动写一遍。
    //
    // vc615 关键修复：不能在静态初始化时 new Handler(Looper.getMainLooper())。
    // LSPosed 在 zygote specialize 早期就加载模块类，此时主 Looper 可能还是 null，
    // 会抛 ExceptionInInitializerError，导致整个 ClockSecondsModule 加载失败、
    // SystemUI 里没有任何 hook，设置页只能拿到旧进程的 PONG 或显示未激活。
    private static volatile android.os.Handler sQsHandler;

    private static android.os.Handler qsHandler() {
        android.os.Handler h = sQsHandler;
        if (h != null) return h;
        synchronized (ClockSecondsModule.class) {
            h = sQsHandler;
            if (h == null) {
                android.os.Looper main = android.os.Looper.getMainLooper();
                if (main == null) return null;
                h = new android.os.Handler(main);
                sQsHandler = h;
            }
        }
        return h;
    }
    private static volatile boolean sQsTickerRunning = false;
    private static final Runnable QS_TICKER = new Runnable() {
        @Override
        public void run() {
            runQsTicker();
        }
    };

    private static void ensureQsTicker(TextView view) {
        if (view == null || !sQsClockOn || !secondsOn() || sQsTickerRunning) {
            return;
        }
        android.os.Handler h = qsHandler();
        if (h == null) {
            sQsTickerRunning = false;
            return;
        }
        sQsTickerRunning = true;
        h.postDelayed(QS_TICKER, ClockSecondsConfig.delayToNextSecond(System.currentTimeMillis()));
    }

    private static void runQsTicker() {
        try {
            if (!sQsClockOn || !secondsOn()) {
                sQsTickerRunning = false;
                return;
            }
            // vc385：下拉动画中间，面板时钟可能短暂 isShown()==false 或角色尚未就绪。
            // vc383 在这里用 any（可见且角色合格）决定是否继续 post；Redmi 平板实测会在
            // 动画中途把 ticker 停掉，之后不再重启，直到系统整分钟 setText 才又写一次，
            // 表现为「要等分钟动了秒数才开始动」。只要视图还 attach 着就保持 ticker 活着；
            // 真正写秒仍然只写可见的 shade 角色视图。
            boolean anyAttached = false;
            java.util.List<TextView> snapshot = new java.util.ArrayList<>(QS_CLOCKS);
            for (TextView v : snapshot) {
                if (v == null || !v.isAttachedToWindow()) {
                    continue;
                }
                anyAttached = true;
                if (!v.isShown()) {
                    continue;
                }
                ClockRoleClassifier.Result role = classifyClock(v, v.getText());
                if (role == null || !role.role.isShade()) {
                    continue;
                }
                writeTime(v, true);
            }
            if (anyAttached) {
                android.os.Handler h = qsHandler();
                if (h != null) {
                    h.postDelayed(QS_TICKER,
                            ClockSecondsConfig.delayToNextSecond(System.currentTimeMillis()));
                }
            } else {
                sQsTickerRunning = false;
            }
        } catch (Throwable ignored) {
            sQsTickerRunning = false;
        }
    }

    /**
     * vc360：通知栏时钟最近一次上色后的体检快照。面板收起后 View 可能被回收，
     * 但诊断卡仍需要看到「刚才下拉时到底有没有颜色 span」，故按时钟 key 保留短历史。
     */
    private static final java.util.Map<String, org.json.JSONObject> QS_COLOR_SNAPSHOTS =
            Collections.synchronizedMap(new java.util.LinkedHashMap<String, org.json.JSONObject>());

    /** vc360：记住一次通知栏上色结果，供面板收起后的诊断回传。 */
    private static void rememberQsColorState(TextView view, ContentResolver cr, String stage) {
        if (!BuildConfig.ENABLE_DIAGNOSTICS) {
            return;
        }
        if (view == null || !sQsClockOn) {
            return;
        }
        if (!isQsClock(view) && !isQsTimeProbe(view)) {
            return;
        }
        try {
            org.json.JSONObject snap = colorStateJson(view, cr, "qs");
            snap.put("stage", stage);
            snap.put("at", System.currentTimeMillis());
            String key = clockKey(view);
            snap.put("key", key);
            snap.put("label", clockLabel(view));
            snap.put("res", resourceName(view));
            snap.put("cls", view.getClass().getName());
            snap.put("qsMatch", qsMatchReason(view));
            synchronized (QS_COLOR_SNAPSHOTS) {
                QS_COLOR_SNAPSHOTS.put(key, snap);
                while (QS_COLOR_SNAPSHOTS.size() > 24) {
                    java.util.Iterator<String> it = QS_COLOR_SNAPSHOTS.keySet().iterator();
                    if (!it.hasNext()) {
                        break;
                    }
                    it.next();
                    it.remove();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** vc360：把单个通知栏时钟视图打包成诊断项。 */
    private static org.json.JSONObject qsClockJson(TextView view, ContentResolver cr,
                                                   String source, java.util.Set<TextView> seen) {
        if (view == null || (seen != null && !seen.add(view))) {
            return null;
        }
        try {
            org.json.JSONObject o = new org.json.JSONObject();
            int[] loc = new int[2];
            view.getLocationOnScreen(loc);
            o.put("source", source);
            o.put("key", clockKey(view));
            o.put("label", clockLabel(view));
            o.put("res", resourceName(view));
            o.put("cls", view.getClass().getName());
            ViewParent p = view.getParent();
            o.put("parent", p != null ? p.getClass().getName() : "?");
            o.put("w", view.getWidth());
            o.put("h", view.getHeight());
            o.put("x", loc[0]);
            o.put("y", loc[1]);
            o.put("attached", view.isAttachedToWindow());
            o.put("shown", view.isShown());
            o.put("live", isLiveQsClock(view));
            o.put("enabled", isClockEnabled(view));
            synchronized (QS_CLOCKS) {
                o.put("inQsSet", QS_CLOCKS.contains(view));
            }
            synchronized (QS_CONFIGURED) {
                o.put("configured", QS_CONFIGURED.contains(view));
            }
            String reason = qsMatchReason(view);
            o.put("qsMatch", reason);
            o.put("recognized", !reason.isEmpty());
            CharSequence vt = view.getText();
            String vtext = vt == null ? "" : vt.toString().replace("\u200B", "");
            o.put("text", vtext.length() > 24 ? vtext.substring(0, 24) : vtext);
            Integer misses = GRADIENT_MISSES.get(view);
            o.put("gradientMisses", misses == null ? 0 : misses);
            o.put("gradientUnreliable", GRADIENT_UNRELIABLE.contains(view));
            o.put("colorCheck", colorStateJson(view, cr, "qs"));
            return o;
        } catch (Throwable t) {
            try {
                org.json.JSONObject err = new org.json.JSONObject();
                err.put("error", String.valueOf(t));
                return err;
            } catch (Throwable ignored) {
                return null;
            }
        }
    }

    // ==================================================================
    // 面板大钟（含 HyperOS big_time）的排版稳定处理
    // ==================================================================

    /** 已完成等宽数字设置的时钟视图（每视图一次）。 */
    private static final WeakIdentitySet<TextView> QS_CONFIGURED =
            new WeakIdentitySet<>();

    /**
     * 给下拉面板大钟也切等宽数字（tnum）。
     *
     * <p>用户反馈（2026-11-01，HyperOS 3）：下拉面板收起时大钟缩小飞回状态栏位置的过程中，
     * 时间会「向右抖、变长」。根因与 issue #10 同源：比例字形下一个数字宽度不同（1 窄 8 宽），
     * 秒位每秒变化 → 文本总宽每秒变化 → 动画每一帧都要重新测量布局 → 抖动 + 位移。
     * 状态栏时钟早在 vc302/vc303 已切 tnum，面板大钟此前没有，这里补上。</p>
     */
    private static void configureQsClockView(TextView view) {
        if (view == null || !QS_CONFIGURED.add(view)) {
            return;
        }
        applyTnumKeepingExisting(view);
    }

    /**
     * vc381：必须用对象身份判等。MIUI/ColorOS 部分时钟 View 覆写 equals/hashCode，
     * WeakHashMap 会让不同实例（旋转/面板重建后）互相命中旧条目，导致动画防护永久误判。
     */
    private static final WeakIdentityMap<TextView, int[]> QS_LAST_WIDTH = new WeakIdentityMap<>();
    private static final WeakIdentityMap<TextView, Long> QS_FIRST_SEEN = new WeakIdentityMap<>();

    /**
     * 面板时钟是否正在做尺寸动画（展开/收起时宽度会剧烈变化）。
     * vc381：只在该视图首次被我们看到的 1.5 秒内做动画防护；之后无论位置怎么微动，
     * 都不再拦截 writeTime，避免 Redmi 控制中心大钟一直被误判「动画中」而停在 17:22:00。
     */
    private static boolean isQsClockAnimating(TextView view) {
        try {
            int[] loc = new int[2];
            view.getLocationOnScreen(loc);
            int w = view.getWidth();
            long now = System.currentTimeMillis();
            Long first = QS_FIRST_SEEN.get(view);
            if (first == null) {
                QS_FIRST_SEEN.put(view, now);
                QS_LAST_WIDTH.put(view, new int[]{w, loc[0], loc[1], (int) now});
                return false;
            }
            int[] prev = QS_LAST_WIDTH.get(view);   // {w, x, y, time}
            QS_LAST_WIDTH.put(view, new int[]{w, loc[0], loc[1], (int) now});
            if (prev == null || prev.length < 4 || prev[0] <= 0) {
                return false;
            }
            // 超过首次出现后的 1.5 秒，动画防护窗口关闭，保证面板大钟持续走秒。
            if (now - first >= 1500L) {
                return false;
            }
            int dw = Math.abs(w - prev[0]);
            int dx = Math.abs(loc[0] - prev[1]);
            int dy = Math.abs(loc[1] - prev[2]);
            // 展开 / 收起时 MIUI 会把大钟整体平移（并缩放）飞回状态栏位置：缩放不改变 getWidth()，
            // 所以必须连屏幕位置一起看，光看宽度抓不到这种形变动画。
            return dw > Math.max(8, prev[0] / 10) || dx > 2 || dy > 2;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 视图是否在锁屏 / AOD / 密码界面内（祖先链类名含 keyguard、bouncer、lockscreen）。 */
    private static boolean isInsideKeyguard(View view) {
        try {
            ViewParent parent = view.getParent();
            for (int depth = 0; parent != null && depth < 20; depth++) {
                if (parent instanceof View) {
                    String cn = ((View) parent).getClass().getName().toLowerCase(Locale.ROOT);
                    if (cn.contains("keyguard") || cn.contains("bouncer") || cn.contains("lockscreen")) {
                        return true;
                    }
                }
                parent = parent.getParent();
            }
        } catch (Throwable ignored) {
            // 取祖先链失败时按「不在锁屏」处理，最坏退化成加补丁前的行为
        }
        return false;
    }

    /** 存活的面板时钟实例（与 liveStatusBarClocks 分开：面板时钟的 y 远超状态栏区域）。 */
    private static List<TextView> liveQsClocks() {
        List<TextView> out = new ArrayList<>();
        synchronized (QS_CLOCKS) {
            for (TextView v : new ArrayList<>(QS_CLOCKS)) {
                try {
                    if (isClockEnabled(v) && isLiveQsClock(v)) {
                        out.add(v);
                    }
                } catch (Throwable ignored) {
                    // 单个实例异常不影响其它
                }
            }
        }
        return out;
    }

    /**
     * 关闭「通知栏时间跟随状态栏」时调用：停掉面板时钟的 ticker，并把已经写过的文本
     * 恢复成系统原样（纯 HH:mm、无自定义颜色），避免面板继续挂着上一帧的秒 / 颜色。
     */
    private static void disableQsClocks() {
        // vc804 second probe: QS_CLOCKS is cleared after a previous off; hidden
        // OplusQSClock instances remembered by QS_CONFIGURED (and the candidate/probe
        // pools) are no longer in it, so their spans survived the switch-off. Collect
        // every QS view the module ever touched before restoring / stripping.
        java.util.Set<TextView> seen = java.util.Collections.newSetFromMap(
                new java.util.IdentityHashMap<TextView, Boolean>());
        List<TextView> targets = new ArrayList<>();
        synchronized (QS_CLOCKS) {
            for (TextView v : QS_CLOCKS) if (v != null && seen.add(v)) targets.add(v);
        }
        synchronized (QS_CONFIGURED) {
            for (TextView v : QS_CONFIGURED) if (v != null && seen.add(v)) targets.add(v);
        }
        try {
            for (WeakReference<TextView> ref : sClockCandidates) {
                TextView v = ref == null ? null : ref.get();
                if (v != null && isQsClock(v) && seen.add(v)) targets.add(v);
            }
        } catch (Throwable ignored) { }
        try {
            for (WeakReference<TextView> ref : QS_TIME_PROBES) {
                TextView v = ref == null ? null : ref.get();
                if (v != null && seen.add(v)) targets.add(v);
            }
        } catch (Throwable ignored) { }
        for (TextView v : targets) {
            try {
                stopTicker(v);
                restoreQsClockText(v);
            } catch (Throwable t) {
                noteHookError(t);
            }
        }
        synchronized (QS_CLOCKS) {
            QS_CLOCKS.clear();
        }
    }

    /** 把面板时钟的文本还原成系统原来的样子（去掉我们追加的秒、后缀与零宽空格）。 */
    private static void restoreQsClockText(TextView view) {
        CharSequence base = BASE_TEXT.get(view);
        if (base == null) {
            base = view.getText();
        }
        CharSequence cur = view.getText();
        String plain = toHourMinute(base);
        if (cur != null && plain.contentEquals(cur.toString().replace("​", ""))) {
            // vc804: text is already system-looking but may still carry our colour spans;
            // strip them immediately instead of waiting for a later redraw.
            if (stripColorSpans(cur)) view.invalidate();
            return;
        }
        WRITING_CLOCK.set(true);
        try {
            view.setText(plain);
        } finally {
            WRITING_CLOCK.set(false);
        }
    }

    /** 递增序号：保证「延迟补写」只对最后一次切换生效（用户快速连点时不会把旧状态写回去）。 */
    private static volatile int sApplySeq;

    /**
     * 按当前显秒状态刷新所有存活时钟，并在 250ms / 800ms 后再各补写一次。
     *
     * <p>补写的作用：系统（HyperOS 的 AOSP Clock、下拉面板/AOD 时钟、第三方主题模块）会在我们
     * 写入之后继续按自己的格式 setText；若最后一次写入发生在别的实例上，可见时钟就停在旧文本，
     * 肉眼就是「秒数卡住几秒到一分钟」。这里保证切换后的最后写入一定是我们。</p>
     */
    private static void applySecondsToAllClocks() {
        final int seq = ++sApplySeq;
        writeSecondsStateNow();
        Handler h = sTouchHandler;
        if (h == null) {
            return;
        }
        for (long delay : new long[]{250L, 800L}) {
            h.postDelayed(() -> {
                if (seq == sApplySeq) {
                    writeSecondsStateNow();
                }
            }, delay);
        }
    }

    /** 立刻把当前显秒状态写一遍到所有存活时钟（不做延迟补写）。 */
    private static void writeSecondsStateNow() {
        List<TextView> clocks = new ArrayList<>(liveStatusBarClocks());
        clocks.addAll(liveQsClocks());
        boolean on = secondsOn();
        if (!clocks.isEmpty()) {
            for (TextView v : clocks) {
                try {
                    if (on) {
                        writeTime(v);
                        restartTicker(v);
                    } else {
                        stopTicker(v);
                        writeMinuteOnly(v);
                    }
                } catch (Throwable t) {
                    noteHookError(t);
                }
            }
            return;
        }
        // 没有存活实例（还没布局/被隐藏）时回退到缓存视图，保持旧行为。
        TextView clock = sClockView;
        if (clock == null || !isClockEnabled(clock)) {
            return;
        }
        try {
            if (on) {
                writeTime(clock);
                restartTicker(clock);
            } else {
                stopTicker(clock);
                writeMinuteOnly(clock);
            }
        } catch (Throwable t) {
            noteHookError(t);
        }
    }

    // 测试卡片（诊断）：候选时钟清单与逐项启用
    // ==================================================================

    /**
     * 候选时钟的稳定 key：类名|资源名（无资源名时才追加父容器类名区分）。
     * vc280：父容器类名在个别视图上重启后会变（bug 档案⑩「测试卡勾选回弹」），
     * 所以只有资源名缺失时才把它作为兜底成分。
     */
    private static String clockKey(TextView view) {
        try {
            String cn = view.getClass().getName();
            String rn = resourceName(view);
            if (rn != null && !rn.isEmpty()) {
                return cn + "|" + rn;
            }
            ViewParent p = view.getParent();
            String pn = p != null ? p.getClass().getName() : "?";
            return cn + "|?|" + pn;
        } catch (Throwable t) {
            return view.getClass().getName() + "|?|?";
        }
    }

    /** 候选时钟给人看的标签：资源名 · 简类名。 */
    private static String clockLabel(TextView view) {
        try {
            String rn = resourceName(view);
            String simple = view.getClass().getSimpleName();
            return (rn.isEmpty() ? "?" : rn) + " · " + simple;
        } catch (Throwable t) {
            return view.getClass().getSimpleName();
        }
    }

    /** vc661: HyperOS 面板大钟 big_time · MiuiNotificationHeaderClock 默认强制启用。 */
    private static boolean isForcedHyperOsPanelClock(TextView view) {
        if (view == null || !isXiaomiDevice()) return false;
        try {
            String rn = resourceName(view).toLowerCase(Locale.ROOT);
            String cls = view.getClass().getName().toLowerCase(Locale.ROOT);
            return "big_time".equals(rn) && cls.contains("miuinotificationheaderclock");
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 该时钟是否被用户启用（测试卡片勾选）。缺省（无记录）视为启用。 */
    private static boolean isClockEnabled(TextView view) {
        if (isForcedHyperOsPanelClock(view)) return true;
        Boolean v = sClockEnabled.get(clockKey(view));
        return v == null || v;
    }

    /** 把当前候选清单发布到 Secure（设置页读取）。节流：≥1.5s 才重写一次；force=true 时忽略节流（用户主动刷新）。 */
    private static void publishClockList(ContentResolver cr) {
        publishClockList(cr, false);
    }

    private static void publishClockList(ContentResolver cr, boolean force) {
        try {
            long now = SystemClock.uptimeMillis();
            if (!force && now - sLastListPublish < 1500L) {
                return;
            }
            sLastListPublish = now;
            org.json.JSONArray arr = new org.json.JSONArray();
            for (java.util.Map.Entry<String, String> e : sClockInfo.entrySet()) {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("k", e.getKey());
                o.put("l", e.getValue());
                arr.put(o);
            }
            Settings.Secure.putString(cr, ClockSecondsConfig.CLOCK_TEST_LIST_KEY, arr.toString());
        } catch (Throwable ignored) {
            // 发布失败不影响显秒
        }
    }

    /** 从 Secure 读取用户对候选时钟的启用选择（JSON 对象 key->bool）。 */
    private static java.util.Map<String, Boolean> loadClockEnabledMap(ContentResolver cr) {
        java.util.Map<String, Boolean> map = new java.util.HashMap<>();
        try {
            String s = Settings.Secure.getString(cr, ClockSecondsConfig.CLOCK_TEST_ENABLED_KEY);
            if (s != null && !s.isEmpty()) {
                org.json.JSONObject obj = new org.json.JSONObject(s);
                java.util.Iterator<String> it = obj.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    map.put(k, obj.getBoolean(k));
                    // 旧格式 key 是「类名|资源名|父容器」：补一个去掉父容器段的前缀别名，
                    // 让老勾选在 vc280 的新 key（类名|资源名）下仍然命中。
                    int first = k.indexOf('|');
                    int second = first >= 0 ? k.indexOf('|', first + 1) : -1;
                    if (second > first) {
                        String alias = k.substring(0, second);
                        if (!map.containsKey(alias)) {
                            map.put(alias, obj.getBoolean(k));
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
            // 解析失败按全启用处理
        }
        return map;
    }

    /** 把用户对候选时钟的启用选择写回 Secure（JSON 对象 key->bool）。 */
    private static void writeClockEnabledMap(ContentResolver cr,
                                             java.util.Map<String, Boolean> map) {
        try {
            org.json.JSONObject obj = new org.json.JSONObject();
            for (java.util.Map.Entry<String, Boolean> e : map.entrySet()) {
                obj.put(e.getKey(), e.getValue());
            }
            Settings.Secure.putString(cr, ClockSecondsConfig.CLOCK_TEST_ENABLED_KEY, obj.toString());
        } catch (Throwable ignored) {
            // 写入失败不影响显秒
        }
    }

    /**
     * 用户对某候选时钟的启用状态变更后，立即对当前已配置/候选时钟重算：
     * 停用的停 ticker 并还原系统原文本；新启用的立即接管（配置+显秒）。
     */
    private static void applyClockTestToActive(ContentResolver cr) {
        sClockEnabled = loadClockEnabledMap(cr);
        // 已配置时钟：停用的还原并移出，启用的补上显秒。
        synchronized (CONFIGURED) {
            for (TextView v : new ArrayList<>(CONFIGURED)) {
                try {
                    if (!isClockEnabled(v)) {
                        stopTicker(v);
                        CharSequence base = BASE_TEXT.get(v);
                        if (base != null) {
                            WRITING_CLOCK.set(true);
                            try {
                                v.setText(base);
                            } finally {
                                WRITING_CLOCK.set(false);
                            }
                        }
                        CONFIGURED.remove(v);
                    } else if (secondsOn() && isStatusBarClock(v)) {
                        installTicker(v);
                        refreshClock(v);
                    }
                } catch (Throwable ignored) {
                    // 单个视图异常不影响其它
                }
            }
        }
        // 候选池中所有被停用的时钟（含尚未进入 CONFIGURED 的）：停 ticker + 还原系统原文本，
        // 确保「全部关闭」后不再残留秒/小时颜色（= 系统默认观感）。
        for (WeakReference<TextView> ref : sClockCandidates) {
            TextView v = ref.get();
            if (v != null && !isClockEnabled(v)) {
                try {
                    stopTicker(v);
                    CharSequence base = BASE_TEXT.get(v);
                    if (base != null) {
                        WRITING_CLOCK.set(true);
                        try {
                            v.setText(base);
                        } finally {
                            WRITING_CLOCK.set(false);
                        }
                    }
                    synchronized (CONFIGURED) {
                        CONFIGURED.remove(v);
                    }
                } catch (Throwable ignored) {
                    // 单个视图异常不影响其它
                }
            }
        }
        // 候选池里尚未配置但被启用且符合状态栏规则的时钟：立即接管。
        for (WeakReference<TextView> ref : sClockCandidates) {
            TextView v = ref.get();
            if (v != null && isStatusBarClock(v) && isClockEnabled(v)
                    && secondsOn() && !CONFIGURED.contains(v)) {
                try {
                    configureClockView(v);
                    // 关键：停用时 stopTicker 已把秒表移除，重新启用必须重新装秒表，
                    // 否则只写一次秒（refreshClock）不会继续跳动，要等下一次系统 setText
                    // （最长约 1 分钟）才恢复 → 表现为「关闭再打开后秒数有时不动」。
                    installTicker(v);
                    refreshClock(v);
                } catch (Throwable ignored) {
                    // 单个视图异常不影响其它
                }
            }
        }
        if (BuildConfig.ENABLE_DIAGNOSTICS) {
            publishClockList(cr);
        }
    }

    /**
     * 一次性全量诊断：收集候选时钟（资源名/类名/父容器/尺寸/坐标/是否状态栏/是否启用/是否配置/是否被选中）、
     * 当前命中区、最近一次按下的命中结论，并给出「未识别 / 边界错 / 正常」的结论。
     * 由 {@link ClockSecondsConfig#ACTION_RUN_DIAGNOSTIC} 触发，结果写 Secure 并回传广播给设置页。
     */
    /** vc614：诊断里记录当前进程名（Application#currentProcessName 在 API 29+ 可用）。 */
    private static String lpparamSafeProcessName() {
        try {
            String p = android.app.Application.getProcessName();
            return p == null ? "" : p;
        } catch (Throwable ignored) {
            return "";
        }
    }

    /** vc623: 配置签名——只有这些项变化才应重算时钟槽位；秒数跳动不入签名。 */
    private static String clockDiagConfigSignature() {
        android.content.Context ctx = sClockView != null ? sClockView.getContext() : null;
        float fontScale = 1f;
        int orientation = -1;
        boolean hour12 = false;
        if (ctx != null) {
            android.content.res.Configuration cfg = ctx.getResources().getConfiguration();
            fontScale = cfg.fontScale;
            orientation = cfg.orientation;
            hour12 = !android.text.format.DateFormat.is24HourFormat(ctx);
        }
        return secondsOn() + "|" + sMarkOn + "|" + sMarkPrefixMode + "|" + sMarkSuffixMode
                + "|" + sMarkLayout + "|" + sMarkPercent + "|" + sMarkCustom
                + "|" + sMarkCustomBefore + "|" + sMarkDateKey + "|" + sClockBoldOn
                + "|" + fontScale + "|" + orientation + "|" + hour12
                + "|" + (sClockView == null ? "" : String.valueOf(sClockView.getTypeface()));
    }

    private static void collectNotificationIconViews(View v, java.util.List<View> out,
            java.util.Set<View> seen, int depth) {
        if (v == null || depth > 12 || seen.contains(v)) return;
        seen.add(v);
        if (isNotificationIcon(v) && v.getWidth() > 0 && v.getHeight() > 0) out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectNotificationIconViews(g.getChildAt(i), out, seen, depth + 1);
            }
        }
    }

    /** vc623: 时钟宽度与通知 app 图标位置的只读诊断；不改任何 View 属性。 */
    private static int clockPadCharCount(CharSequence text) {
        if (text == null) return 0;
        int n = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (isInvisiblePadding(c)) n++;
        }
        return n;
    }

    private static void noteClockWidthWrite(TextView view, CharSequence text) {
        if (!BuildConfig.ENABLE_DIAGNOSTICS || view == null || text == null) return;
        try {
            org.json.JSONObject e = new org.json.JSONObject();
            e.put("at", System.currentTimeMillis());
            e.put("viewId", System.identityHashCode(view));
            android.view.ViewParent p = view.getParent();
            e.put("parentId", p == null ? 0 : System.identityHashCode(p));
            e.put("res", resourceName(view));
            e.put("cls", view.getClass().getName());
            e.put("text", String.valueOf(text));
            e.put("textLen", text.length());
            e.put("padCount", clockPadCharCount(text));
            e.put("pin", view.getMinWidth());
            e.put("w", view.getWidth());
            e.put("mw", view.getMeasuredWidth());
            android.view.ViewGroup.LayoutParams lp = view.getLayoutParams();
            e.put("lp", lp == null ? -1 : lp.width);
            e.put("tw", Math.round(view.getPaint().measureText(String.valueOf(text)) * 100f) / 100f);
            e.put("fontFeatures", view.getFontFeatureSettings());
            float spread = fontDigitSpread(view, null);
            e.put("digitSpreadPx", Math.round(spread * 100f) / 100f);
            e.put("tnumEffective", spread <= 0.6f);
            synchronized (CLOCK_WIDTH_TRACE_LOCK) {
                if (CLOCK_WIDTH_TRACE.size() >= CLOCK_WIDTH_TRACE_MAX) CLOCK_WIDTH_TRACE.removeFirst();
                CLOCK_WIDTH_TRACE.addLast(e);
            }
        } catch (Throwable ignored) {
        }
    }

    private static org.json.JSONArray clockWidthTraceJson() {
        org.json.JSONArray arr = new org.json.JSONArray();
        synchronized (CLOCK_WIDTH_TRACE_LOCK) {
            for (org.json.JSONObject e : CLOCK_WIDTH_TRACE) arr.put(e);
        }
        return arr;
    }

    private static org.json.JSONObject clockWidthDiagnosticJson() {
        org.json.JSONObject o = new org.json.JSONObject();
        TextView clock = sClockView;
        try {
            o.put("available", clock != null);
            if (clock == null) return o;
            o.put("text", clock.getText() == null ? "" : clock.getText().toString());
            CharSequence base = BASE_TEXT.get(clock);
            o.put("baseText", base == null ? "" : base.toString());
            android.text.TextPaint p = clock.getPaint();
            o.put("tw", p == null || clock.getText() == null ? -1
                    : Math.round(p.measureText(clock.getText().toString()) * 100f) / 100f);
            o.put("widestTw", p == null ? -1
                    : Math.round(p.measureText("88:88:88") * 100f) / 100f);
            o.put("minWidth", clock.getMinWidth());
            o.put("maxWidth", clock.getMaxWidth());
            o.put("width", clock.getWidth());
            o.put("measuredWidth", clock.getMeasuredWidth());
            android.view.ViewGroup.LayoutParams lp = clock.getLayoutParams();
            o.put("layoutWidth", lp == null ? -1 : lp.width);
            o.put("textScaleX", Math.round(clock.getTextScaleX() * 100f) / 100f);
            o.put("fontFeatures", clock.getFontFeatureSettings());
            o.put("res", resourceName(clock));
            o.put("cls", clock.getClass().getName());
            o.put("statusBarClock", isStatusBarClock(clock));
            o.put("oplus", isOplusDevice());
            o.put("xiaomi", isXiaomiDevice());
            o.put("configSignature", clockDiagConfigSignature());
            o.put("typeface", String.valueOf(clock.getTypeface()));
            float spread = fontDigitSpread(clock, null);
            o.put("digitSpreadPx", Math.round(spread * 100f) / 100f);
            o.put("tnumEffective", spread <= 0.6f);
            o.put("fontSecondsPadCount", sFontSecondsPadCount);
            o.put("fontFixedAdvanceCount", sFontFixedAdvanceCount);
            o.put("fontUnstableFrames", sFontUnstableFrames);
            o.put("viewId", System.identityHashCode(clock));
            o.put("writeTrace", clockWidthTraceJson());

            java.util.List<View> icons = new java.util.ArrayList<View>();
            View rootView = clock.getRootView();
            if (rootView != null) {
                collectNotificationIconViews(rootView, icons,
                        java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<View, Boolean>()), 0);
            }
            org.json.JSONArray arr = new org.json.JSONArray();
            int[] loc = new int[2];
            for (View iv : icons) {
                iv.getLocationOnScreen(loc);
                org.json.JSONObject item = new org.json.JSONObject();
                item.put("res", statusIconResName(iv));
                item.put("cls", iv.getClass().getName());
                item.put("x", loc[0]);
                item.put("y", loc[1]);
                item.put("w", iv.getWidth());
                item.put("h", iv.getHeight());
                arr.put(item);
            }
            o.put("notificationAppIcons", arr);
        } catch (Throwable t) {
            try {
                o.put("available", clock != null);
                o.put("error", String.valueOf(t));
            } catch (Throwable ignored2) {
            }
        }
        return o;
    }

    /** vc627: 只记录事件，不改变任何 Secure/显秒行为。 */
    private static void noteSecondsEvent(String type, String key, int before, int after,
            String source) {
        // vc794 L1: event JSON + ring + snapshots are debug-only diagnostics.
        if (!BuildConfig.ENABLE_DIAGNOSTICS) return;
        try {
            org.json.JSONObject e = new org.json.JSONObject();
            e.put("at", System.currentTimeMillis());
            e.put("pid", android.os.Process.myPid());
            e.put("type", type == null ? "" : type);
            e.put("key", key == null ? "" : key);
            e.put("before", before);
            e.put("after", after);
            e.put("source", source == null ? "" : source);
            if ("toggle".equals(type) || "set_enabled".equals(type)
                    || "secure_observer".equals(type) || "task_show".equals(type)
                    || "module_start".equals(type)) {
                appendClockEventLog(e);
                // vc727: 记录显秒开关变化前后的灵动岛/App 图标快照。
                captureIslandSnapshot(type + ":" + source);
            }
            synchronized (SECONDS_EVENT_LOCK) {
                if (SECONDS_EVENTS.size() >= SECONDS_EVENTS_MAX) SECONDS_EVENTS.removeFirst();
                SECONDS_EVENTS.addLast(e);
            }
        } catch (Throwable ignored) {
        }
    }

    private static java.io.File clockEventLogFile() {
        try {
            android.content.Context ctx = statusIconContext();
            if (ctx == null) return null;
            android.content.Context app = ctx.createPackageContext(
                    ClockSecondsConfig.MODULE_PACKAGE,
                    android.content.Context.CONTEXT_IGNORE_SECURITY);
            java.io.File dir = app.getDir(CLOCK_LOG_DIR, android.content.Context.MODE_PRIVATE);
            return new java.io.File(dir, CLOCK_LOG_FILE);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void appendClockEventLog(org.json.JSONObject e) {
        // vc790: 事件文件只给诊断包用；正式包只保留内存环形缓冲，不落盘。
        if (!BuildConfig.ENABLE_DIAGNOSTICS) return;
        try {
            java.io.File f = clockEventLogFile();
            if (f == null) return;
            java.io.File dir = f.getParentFile();
            if (f.exists() && f.length() > CLOCK_LOG_MAX_BYTES) {
                java.io.File bak = new java.io.File(dir, "events.bak.jsonl");
                if (bak.exists()) bak.delete();
                f.renameTo(bak);
            }
            java.io.FileOutputStream os = new java.io.FileOutputStream(f, true);
            try {
                os.write((e.toString() + "\n").getBytes("UTF-8"));
            } finally {
                os.close();
            }
        } catch (Throwable ignored) {
        }
    }

    private static org.json.JSONObject clockEventLogJson() {
        org.json.JSONObject o = new org.json.JSONObject();
        try {
            java.io.File f = clockEventLogFile();
            o.put("available", f != null && f.exists());
            if (f == null || !f.exists()) return o;
            java.util.List<String> lines = new java.util.ArrayList<String>();
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(f));
            try {
                String line;
                while ((line = br.readLine()) != null) lines.add(line);
            } finally {
                br.close();
            }
            o.put("linesTotal", lines.size());
            int from = Math.max(0, lines.size() - CLOCK_LOG_DIAG_LINES);
            org.json.JSONArray arr = new org.json.JSONArray();
            for (int i = from; i < lines.size(); i++) {
                try { arr.put(new org.json.JSONObject(lines.get(i))); } catch (Throwable ignored) {}
            }
            o.put("events", arr);
            o.put("linesIncluded", arr.length());
        } catch (Throwable t) {
            try { o.put("error", String.valueOf(t)); } catch (Throwable ignored) {}
        }
        return o;
    }

    private static org.json.JSONArray secondsStateTraceJson() {
        org.json.JSONArray arr = new org.json.JSONArray();
        synchronized (SECONDS_EVENT_LOCK) {
            for (org.json.JSONObject e : SECONDS_EVENTS) arr.put(e);
        }
        return arr;
    }

    /** vc634: 只读记录时钟触摸与 clock_tap 触发上下文。 */
    private static String clockMotionSourceName(int source) {
        if (source == android.view.InputDevice.SOURCE_TOUCHSCREEN) return "touchscreen";
        if (source == android.view.InputDevice.SOURCE_MOUSE) return "mouse";
        if (source == android.view.InputDevice.SOURCE_STYLUS) return "stylus";
        if (source == 0) return "unknown";
        return "0x" + Integer.toHexString(source);
    }

    private static void noteClockEvent(String kind, MotionEvent ev, boolean hit, int gesture, String extra) {
        if (!BuildConfig.ENABLE_DIAGNOSTICS) {
            return;
        }
        try {
            org.json.JSONObject e = new org.json.JSONObject();
            e.put("kind", kind);
            long now = System.currentTimeMillis();
            e.put("at", now);
            if (ev != null) {
                org.json.JSONObject motion = new org.json.JSONObject();
                motion.put("actionRaw", ev.getAction());
                motion.put("actionMasked", ev.getActionMasked());
                motion.put("eventTime", ev.getEventTime());
                motion.put("downTime", ev.getDownTime());
                motion.put("x", Math.round(ev.getRawX() * 10f) / 10f);
                motion.put("y", Math.round(ev.getRawY() * 10f) / 10f);
                motion.put("pressure", ev.getPressure(0));
                motion.put("size", ev.getSize(0));
                motion.put("touchMajor", ev.getTouchMajor(0));
                motion.put("touchMinor", ev.getTouchMinor(0));
                motion.put("deviceId", ev.getDeviceId());
                motion.put("source", ev.getSource());
                motion.put("sourceName", clockMotionSourceName(ev.getSource()));
                motion.put("flags", ev.getFlags());
                motion.put("pointerCount", ev.getPointerCount());
                motion.put("motionClass", ev.getClass().getName());
                e.put("motion", motion);
                String signature = kind + "|" + ev.getEventTime() + "|" + ev.getDownTime()
                        + "|" + ev.getActionMasked() + "|" + motion.optString("x")
                        + "|" + motion.optString("y") + "|" + ev.getDeviceId()
                        + "|" + ev.getSource();
                synchronized (CLOCK_EVENT_LOCK) {
                    if (signature.equals(sLastClockEventSignature)
                            && now - sLastClockEventSignatureAt < 50L) return;
                    sLastClockEventSignature = signature;
                    sLastClockEventSignatureAt = now;
                    sLastClockMotion = motion;
                }
                appendClockEventLog(e);
            }
            e.put("hit", hit);
            e.put("gesture", gesture);
            e.put("pendingTap", sPendingTap);
            e.put("lastTapAgeMs", sLastTapTime == 0L ? -1L
                    : Math.max(0L, now - sLastTapTime));
            e.put("lastToggleAgeMs", sLastToggleAt == 0L ? -1L
                    : Math.max(0L, now - sLastToggleAt));
            if (sClockView != null) {
                e.put("clockRes", statusIconResName(sClockView));
                e.put("clockCls", sClockView.getClass().getName());
                e.put("clockText", String.valueOf(sClockView.getText()));
                e.put("clockRect", sClockRect == null ? "" : sClockRect.flattenToString());
            }
            try { e.put("hitArea", tappableClockArea().flattenToString()); } catch (Throwable ignored) {}
            if (extra != null && !extra.isEmpty()) e.put("extra", extra);
            synchronized (CLOCK_EVENT_LOCK) {
                if (CLOCK_EVENT_TRACE.size() >= CLOCK_EVENT_TRACE_MAX) CLOCK_EVENT_TRACE.removeFirst();
                CLOCK_EVENT_TRACE.addLast(e);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void noteClockTap(View view, boolean enabledAfter) {
        try {
            org.json.JSONObject e = new org.json.JSONObject();
            e.put("kind", "toggle");
            e.put("at", System.currentTimeMillis());
            e.put("enabledAfter", enabledAfter);
            if (view != null) {
                e.put("clockRes", statusIconResName(view));
                e.put("clockCls", view.getClass().getName());
                if (view instanceof TextView) e.put("clockText", String.valueOf(((TextView) view).getText()));
                e.put("clockRect", sClockRect == null ? "" : sClockRect.flattenToString());
                e.put("insideKeyguard", isInsideKeyguard(view));
                try {
                    e.put("gesture", ClockSecondsConfig.getGesture(
                            view.getContext().getContentResolver()));
                } catch (Throwable ignored) {
                }
            }
            e.put("lastTouchX", (int) sLastTouchX);
            e.put("lastTouchY", (int) sLastTouchY);
            e.put("lastTouchTime", sLastTouchTime);
            e.put("lastHit", sLastHit);
            e.put("pendingTap", sPendingTap);
            e.put("panelMode", sStatusIconPanelMode);
            synchronized (CLOCK_EVENT_LOCK) {
                if (sLastClockMotion != null) e.put("lastMotion", sLastClockMotion);
            }
            try { e.put("hitArea", tappableClockArea().flattenToString()); } catch (Throwable ignored) {}
            StackTraceElement[] st = Thread.currentThread().getStackTrace();
            StringBuilder sb = new StringBuilder();
            for (int i = 2; i < st.length && i < 14; i++) {
                if (sb.length() > 0) sb.append(" <- ");
                sb.append(st[i].getClassName()).append('.').append(st[i].getMethodName())
                        .append(':').append(st[i].getLineNumber());
            }
            e.put("stack", sb.toString());
            appendClockEventLog(e);
            synchronized (CLOCK_EVENT_LOCK) {
                if (CLOCK_EVENT_TRACE.size() >= CLOCK_EVENT_TRACE_MAX) CLOCK_EVENT_TRACE.removeFirst();
                CLOCK_EVENT_TRACE.addLast(e);
            }
        } catch (Throwable ignored) {
        }
    }

    private static org.json.JSONArray clockEventTraceJson() {
        org.json.JSONArray arr = new org.json.JSONArray();
        synchronized (CLOCK_EVENT_LOCK) {
            for (org.json.JSONObject e : CLOCK_EVENT_TRACE) arr.put(e);
        }
        return arr;
    }

    /** vc634: 只读枚举 WindowManagerGlobal 的全部窗口根，补抓 keyguard 窗口。 */
    private static void addAllWindowRoots(java.util.List<View> roots) {
        try {
            Class<?> c = Class.forName("android.view.WindowManagerGlobal");
            Object inst = c.getMethod("getInstance").invoke(null);
            for (String fieldName : new String[]{"mViews", "mRoots"}) {
                try {
                    java.lang.reflect.Field f = c.getDeclaredField(fieldName);
                    f.setAccessible(true);
                    Object val = f.get(inst);
                    if (!(val instanceof java.util.List)) continue;
                    for (Object o : (java.util.List<?>) val) {
                        View v = null;
                        if (o instanceof View) {
                            v = (View) o;
                        } else if (o != null) {
                            try {
                                java.lang.reflect.Method m = o.getClass().getMethod("getView");
                                Object x = m.invoke(o);
                                if (x instanceof View) v = (View) x;
                            } catch (Throwable ignored) {
                            }
                        }
                        if (v == null) continue;
                        View root = v.getRootView();
                        if (root != null && !roots.contains(root)) roots.add(root);
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void appendViewSubtree(View v, int depth,
            org.json.JSONArray arr, int[] count) {
        if (v == null || depth > 6 || count[0] >= 80) return;
        try {
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("cls", v.getClass().getName());
            o.put("res", statusIconResName(v));
            o.put("w", v.getWidth());
            o.put("h", v.getHeight());
            o.put("visibility", v.getVisibility());
            o.put("alpha", Math.round(v.getAlpha() * 100f) / 100f);
            o.put("depth", depth);
            if (v instanceof TextView) {
                TextView tv = (TextView) v;
                o.put("text", String.valueOf(tv.getText()));
                o.put("textColor", String.format(java.util.Locale.US, "#%08X", tv.getCurrentTextColor()));
                o.put("textSize", Math.round(tv.getTextSize()));
                o.put("background", tv.getBackground() == null ? "" : tv.getBackground().getClass().getName());
            }
            arr.put(o);
            count[0]++;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    appendViewSubtree(g.getChildAt(i), depth + 1, arr, count);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** vc628: 只读收集一个候选电池/数字视图，不修改任何属性。 */
    private static org.json.JSONObject lockscreenBatteryItemJson(View v) {
        org.json.JSONObject o = new org.json.JSONObject();
        try {
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        o.put("res", statusIconResName(v));
        o.put("cls", v.getClass().getName());
        o.put("parent", statusIconParentChain(v));
        o.put("x", loc[0]); o.put("y", loc[1]);
        o.put("w", v.getWidth()); o.put("h", v.getHeight());
        o.put("attached", v.isAttachedToWindow());
        o.put("visibility", v.getVisibility());
        o.put("alpha", Math.round(v.getAlpha() * 100f) / 100f);
        o.put("battery", isBatteryIcon(v));
        o.put("numberText", isBatteryNumberText(v));
        o.put("chargeBolt", isChargeBoltIconView(v));
        o.put("insideKeyguard", isInsideKeyguard(v));
        o.put("keyguardWindow", isKeyguardWindowView(v));
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            o.put("text", String.valueOf(tv.getText()));
            o.put("textColor", String.format(java.util.Locale.US, "#%08X", tv.getCurrentTextColor()));
            o.put("paintColor", String.format(java.util.Locale.US, "#%08X", tv.getPaint().getColor()));
            o.put("textSize", Math.round(tv.getTextSize()));
            o.put("background", tv.getBackground() == null ? "" : tv.getBackground().getClass().getName());
        }
        Integer sampled = STATUS_ICON_DRAW_COLORS.get(v);
        o.put("mappedColor", sampled == null ? "" : String.format(java.util.Locale.US, "#%08X", sampled.intValue()));
        Integer dh = STATUS_ICON_DRAW_HITS.get(v);
        o.put("drawHits", dh == null ? 0 : dh.intValue());
        o.put("tinted", STATUS_ICON_TINTED.contains(v));
        View root = v.getRootView();
        o.put("rootClass", root == null ? "" : root.getClass().getName());
        o.put("windowType", windowTypeOf(root));
        o.put("pixelStats", batteryTogglePixelStatsJson(v));
        o.put("glyphProbe", lockscreenGlyphProbeJson(v));
        org.json.JSONArray sub = new org.json.JSONArray();
        appendViewSubtree(v, 0, sub, new int[]{0});
        o.put("subtree", sub);
        } catch (Throwable ignored) {
        }
        return o;
    }

    private static boolean isKeyguardWindowView(View v) {
        if (v == null) return false;
        try {
            View root = v.getRootView();
            int type = windowTypeOf(root);
            if (type == 2004 || type == 2009) return true;
            String rootClass = root == null ? "" : root.getClass().getName().toLowerCase(Locale.ROOT);
            String chain = statusIconParentChain(v).toLowerCase(Locale.ROOT);
            return rootClass.contains("keyguard") || rootClass.contains("lockscreen")
                    || chain.contains("keyguard") || chain.contains("lockscreen");
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void collectLockscreenBatteryViews(View v, java.util.List<View> out,
            java.util.Set<View> seen, int depth) {
        if (v == null || depth > 16 || seen.contains(v) || out.size() >= 40) return;
        seen.add(v);
        boolean candidate = isBatteryIcon(v) || isBatteryNumberText(v)
                || isChargeBoltIconView(v);
        if (candidate && v.getWidth() > 0 && v.getHeight() > 0) out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectLockscreenBatteryViews(g.getChildAt(i), out, seen, depth + 1);
            }
        }
    }

    private static void captureLockscreenBatterySnapshot() {
        try {
            org.json.JSONObject snap = new org.json.JSONObject();
            snap.put("at", System.currentTimeMillis());
            android.content.Context ctx = statusIconContext();
            if (ctx != null) {
                android.content.Intent bi = ctx.registerReceiver(null,
                        new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED));
                if (bi != null) {
                    snap.put("charging", bi.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1)
                            == android.os.BatteryManager.BATTERY_STATUS_CHARGING);
                    snap.put("level", bi.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1));
                    snap.put("scale", bi.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1));
                }
            }
            android.app.KeyguardManager km = ctx == null ? null : (android.app.KeyguardManager)
                    ctx.getSystemService(android.content.Context.KEYGUARD_SERVICE);
            snap.put("keyguardLocked", km != null && km.isKeyguardLocked());

            java.util.List<View> roots = new java.util.ArrayList<View>();
            if (sClockView != null && sClockView.getRootView() != null) roots.add(sClockView.getRootView());
            if (sStatusIconPanelRoot != null && sStatusIconPanelRoot.getRootView() != null) {
                roots.add(sStatusIconPanelRoot.getRootView());
            }
            synchronized (STATUS_ICON_VIEWS) {
                for (View v : STATUS_ICON_VIEWS) {
                    if (v != null && v.getRootView() != null && !roots.contains(v.getRootView())) {
                        roots.add(v.getRootView());
                    }
                }
            }
            // vc634: 补抓 WindowManagerGlobal 的全部窗口根，MIUI/HyperOS 的 keyguard 电池可能不在状态栏根里。
            addAllWindowRoots(roots);
            org.json.JSONArray rootArr = new org.json.JSONArray();
            for (View r : roots) {
                try {
                    org.json.JSONObject ro = new org.json.JSONObject();
                    ro.put("cls", r.getClass().getName());
                    ro.put("windowType", windowTypeOf(r));
                    ro.put("keyguardWindow", isKeyguardWindowView(r));
                    ro.put("w", r.getWidth());
                    ro.put("h", r.getHeight());
                    ro.put("attached", r.isAttachedToWindow());
                    rootArr.put(ro);
                } catch (Throwable ignored) {
                }
            }
            snap.put("roots", rootArr);
            snap.put("rootCount", rootArr.length());
            java.util.List<View> out = new java.util.ArrayList<View>();
            java.util.Set<View> seen = java.util.Collections.newSetFromMap(
                    new java.util.IdentityHashMap<View, Boolean>());
            for (View r : roots) collectLockscreenBatteryViews(r, out, seen, 0);
            org.json.JSONArray arr = new org.json.JSONArray();
            for (View v : out) arr.put(lockscreenBatteryItemJson(v));
            snap.put("items", arr);
            snap.put("count", arr.length());
            sLockscreenBatterySnapshot = snap;
            sLockscreenBatterySnapshotAt = snap.getLong("at");
        } catch (Throwable ignored) {
        }
    }

    /** vc653: 诊断请求后延迟抓锁屏，并回传包含本次 lockscreenBatteryCheck 的第二份结果。 */
    private static void scheduleLockscreenDiagnosticResult() {
        try {
            Handler h = sStatusIconHandler;
            if (h == null) {
                h = new Handler(Looper.getMainLooper());
                sStatusIconHandler = h;
            }
            h.postDelayed(new Runnable() {
                @Override public void run() {
                    captureLockscreenBatterySnapshot();
                    sendDiagnosticResult();
                }
            }, 3000L);
        } catch (Throwable ignored) {
        }
    }

    /** vc726: 诊断 JSON 的完整广播上限（字符数）。超过后改走压缩的 Secure 兜底。 */
    private static final int DIAG_BROADCAST_MAX_CHARS = 220000;
    /** vc726: Secure 单项上限 32768，分块留出余量。 */
    private static final int DIAG_SECURE_CHUNK_CHARS = 28000;

    /** vc726: 诊断 JSON 压缩成 "gz:" + Base64，避免 Secure 32768 字符上限。 */
    private static String gzipBase64(String json) throws Exception {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        java.util.zip.GZIPOutputStream gz = new java.util.zip.GZIPOutputStream(bos);
        gz.write(json.getBytes("UTF-8"));
        gz.close();
        return "gz:" + android.util.Base64.encodeToString(
                bos.toByteArray(), android.util.Base64.NO_WRAP);
    }

    /** vc726: 清掉上一份分块诊断，避免旧块拼进新结果。 */
    private static void clearDiagnosticChunks(ContentResolver cr) {
        try {
            String old = Settings.Secure.getString(cr, ClockSecondsConfig.CLOCK_DIAG_KEY);
            if (old == null || !old.startsWith("chunks:")) return;
            int n;
            try {
                n = Integer.parseInt(old.substring(7));
            } catch (Throwable bad) {
                n = 8;
            }
            for (int i = 0; i < n + 2; i++) {
                try {
                    Settings.Secure.putString(cr,
                            ClockSecondsConfig.CLOCK_DIAG_KEY + "_" + i, null);
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * vc726: 持久化诊断。完整 JSON 通常 100KB+，而 Android 的 Secure 单项上限是 32768，
     * 直接把原文塞进 Secure 会失败并留下旧的 {}；这里统一压缩，必要时再分块。
     */
    private static boolean persistDiagnostic(ContentResolver cr, String json) {
        try {
            clearDiagnosticChunks(cr);
            String payload = gzipBase64(json);
            if (payload.length() <= 32000) {
                Settings.Secure.putString(cr, ClockSecondsConfig.CLOCK_DIAG_KEY, payload);
                String back = Settings.Secure.getString(cr, ClockSecondsConfig.CLOCK_DIAG_KEY);
                if (payload.equals(back)) return true;
                if (BuildConfig.DEBUG) {
                    XposedBridge.log(LOG_PREFIX + "DIAG secure gz mismatch len=" + payload.length());
                }
            }
            int n = (payload.length() + DIAG_SECURE_CHUNK_CHARS - 1) / DIAG_SECURE_CHUNK_CHARS;
            for (int i = 0; i < n; i++) {
                int start = i * DIAG_SECURE_CHUNK_CHARS;
                int end = Math.min(payload.length(), start + DIAG_SECURE_CHUNK_CHARS);
                Settings.Secure.putString(cr, ClockSecondsConfig.CLOCK_DIAG_KEY + "_" + i,
                        payload.substring(start, end));
            }
            Settings.Secure.putString(cr, ClockSecondsConfig.CLOCK_DIAG_KEY, "chunks:" + n);
            return true;
        } catch (Throwable t) {
            XposedBridge.log(LOG_PREFIX + "DIAG persist failed: " + t);
            return false;
        }
    }

    /** vc726: 小结果直接随广播回传；过大再让 App 从压缩 Secure 读。 */
    private static void putDiagnosticExtra(Intent res, String json) {
        if (json != null && json.length() <= DIAG_BROADCAST_MAX_CHARS) {
            res.putExtra(ClockSecondsConfig.EXTRA_DIAG_JSON, json);
        } else {
            res.putExtra(ClockSecondsConfig.EXTRA_DIAG_JSON, "secure");
        }
    }

    private static void sendDiagnosticResult() {
        try {
            android.content.Context ctx = statusIconContext();
            if (ctx == null) return;
            org.json.JSONObject diag = buildDiagnostic(ctx.getContentResolver());
            String json = diag.toString();
            persistDiagnostic(ctx.getContentResolver(), json);
            Intent res = new Intent(ClockSecondsConfig.ACTION_DIAG_RESULT);
            res.setPackage(ClockSecondsConfig.MODULE_PACKAGE);
            putDiagnosticExtra(res, json);
            ctx.sendBroadcast(res);
            if (BuildConfig.DEBUG) {
                XposedBridge.log(LOG_PREFIX + "DIAG refreshed len=" + json.length());
            }
        } catch (Throwable t) {
            XposedBridge.log(LOG_PREFIX + "DIAG refresh failed: " + t);
        }
    }

    private static void scheduleLockscreenBatteryCapture() {
        scheduleLockscreenBatteryCapture(3000L);
    }

    private static void scheduleLockscreenBatteryCapture(long delayMs) {
        try {
            Handler h = sStatusIconHandler;
            if (h == null) {
                h = new Handler(Looper.getMainLooper());
                sStatusIconHandler = h;
            }
            h.postDelayed(new Runnable() {
                @Override public void run() {
                    captureLockscreenBatterySnapshot();
                }
            }, delayMs);
        } catch (Throwable ignored) {
        }
    }

    private static org.json.JSONObject lockscreenBatteryDiagnosticJson() {
        org.json.JSONObject o = new org.json.JSONObject();
        try {
        o.put("scope", "all-window-roots-lockscreen-aod-battery-candidates-only");
        o.put("available", sLockscreenBatterySnapshot != null);
        o.put("snapshotAt", sLockscreenBatterySnapshotAt);
        o.put("ageSec", sLockscreenBatterySnapshotAt == 0L ? -1
                : Math.max(0L, (System.currentTimeMillis() - sLockscreenBatterySnapshotAt) / 1000L));
        o.put("snapshot", sLockscreenBatterySnapshot == null
                ? new org.json.JSONObject() : sLockscreenBatterySnapshot);
        } catch (Throwable ignored) {
        }
        return o;
    }

    private static org.json.JSONObject batteryToggleChargingJson() {
        org.json.JSONObject o = new org.json.JSONObject();
        try {
            android.content.Context ctx = statusIconContext();
            android.content.Intent i = ctx == null ? null : ctx.registerReceiver(null,
                    new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED));
            if (i == null) {
                o.put("available", false);
                return o;
            }
            int status = i.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1);
            o.put("available", true);
            o.put("charging", status == android.os.BatteryManager.BATTERY_STATUS_CHARGING);
            o.put("status", status);
            o.put("level", i.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1));
            o.put("scale", i.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1));
            o.put("plugged", i.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, -1));
            o.put("health", i.getIntExtra(android.os.BatteryManager.EXTRA_HEALTH, -1));
        } catch (Throwable t) {
            try { o.put("error", String.valueOf(t)); } catch (Throwable ignored) {}
        }
        return o;
    }

    private static boolean batteryToggleCandidate(View v) {
        if (v == null) return false;
        if (isBatteryIcon(v) || isBatteryNumberText(v) || isChargeBoltIconView(v)) return true;
        try {
            String rn = statusIconResName(v).toLowerCase(Locale.ROOT);
            String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
            return rn.contains("battery") || rn.contains("charge") || rn.contains("bolt")
                    || rn.contains("percent") || rn.contains("number")
                    || cn.contains("battery") || cn.contains("charge") || cn.contains("bolt");
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void collectBatteryToggleViews(View v, java.util.List<View> out,
            java.util.Set<View> seen, int depth) {
        if (v == null || depth > 16 || seen.contains(v) || out.size() >= 40) return;
        seen.add(v);
        if (batteryToggleCandidate(v) && v.getWidth() > 0 && v.getHeight() > 0) out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectBatteryToggleViews(g.getChildAt(i), out, seen, depth + 1);
            }
        }
    }

    /** vc654: 只读探针：锁屏电池位图里数字像素是否真的可被 extractWhiteDigits 分离。 */
    private static org.json.JSONObject lockscreenGlyphProbeJson(View v) {
        org.json.JSONObject o = new org.json.JSONObject();
        Bitmap bmp = null;
        try {
            int w = v.getWidth(), h = v.getHeight();
            if (w <= 0 || h <= 0 || w > 180 || h > 120) {
                o.put("skipped", "size");
                return o;
            }
            bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            STATUS_ICON_DRAW_BYPASS.set(Boolean.TRUE);
            try { v.draw(c); } finally { STATUS_ICON_DRAW_BYPASS.remove(); }
            int[] pix = new int[w * h];
            bmp.getPixels(pix, 0, w, 0, 0, w, h);
            int opaque = 0, candidates = 0, lowAlphaCandidates = 0;
            int lumaSum = 0, darkPixels = 0, lightPixels = 0;
            for (int i = 0; i < pix.length; i++) {
                int p0 = pix[i];
                int a0 = (p0 >>> 24) & 0xff;
                if (a0 == 0) continue;
                opaque++;
                int l = StatusIconBatteryGlyph.luma(p0);
                lumaSum += l;
                if (l < 80) darkPixels++;
                if (l > 200) lightPixels++;
                if (StatusIconBatteryGlyph.isGlyphCandidate(p0, i % w, i / w, w, h)) candidates++;
                // MIUI 数字常见 alpha 200~239；vc649 的 240 门槛会漏掉，单独记数供诊断判断。
                if (a0 >= 200 && a0 < 240 && l >= 217) {
                    int rr = (p0 >> 16) & 0xff, gg = (p0 >> 8) & 0xff, bb = p0 & 0xff;
                    int mx = Math.max(rr, Math.max(gg, bb));
                    int mn = Math.min(rr, Math.min(gg, bb));
                    if (mx - mn <= 24) lowAlphaCandidates++;
                }
            }
            int[] glyph = new int[w * h];
            int glyphCount = StatusIconBatteryGlyph.extractWhiteDigits(pix, w, h, glyph);
            o.put("w", w);
            o.put("h", h);
            o.put("opaquePixels", opaque);
            o.put("glyphCandidates", candidates);
            o.put("glyphCandidatesLowAlpha", lowAlphaCandidates);
            o.put("glyphCount", glyphCount);
            o.put("avgOpaqueLuma", opaque == 0 ? 0 : Math.round(lumaSum * 1f / opaque));
            o.put("darkPixels", darkPixels);
            o.put("lightPixels", lightPixels);
            if (v instanceof TextView) {
                int tc = ((TextView) v).getCurrentTextColor();
                o.put("textColor", String.format(java.util.Locale.US, "#%08X", tc));
                o.put("textLuma", StatusIconBatteryGlyph.luma(tc));
            }
            if (v.getBackground() instanceof android.graphics.drawable.ColorDrawable) {
                int bc = ((android.graphics.drawable.ColorDrawable) v.getBackground()).getColor();
                o.put("backgroundColor", String.format(java.util.Locale.US, "#%08X", bc));
                o.put("backgroundLuma", StatusIconBatteryGlyph.luma(bc));
            }
            try {
                android.content.Context ctx = statusIconContext();
                if (ctx != null) {
                    o.put("screenBrightness", Settings.System.getInt(
                            ctx.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, -1));
                    o.put("screenBrightnessMode", Settings.System.getInt(
                            ctx.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, -1));
                }
            } catch (Throwable ignored) {
            }
        } catch (Throwable t) {
            try { o.put("error", String.valueOf(t)); } catch (Throwable ignored) {}
        } finally {
            if (bmp != null) {
                try { bmp.recycle(); } catch (Throwable ignored) {}
            }
        }
        return o;
    }

    /** vc638: 只读统计中性白连通块，定位 ColorOS15 未充电白块。 */
    private static org.json.JSONObject batteryWhiteComponentsJson(int[] pix, int w, int h) {
        org.json.JSONObject o = new org.json.JSONObject();
        try {
            int n = w * h;
            boolean[] mask = new boolean[n];
            for (int i = 0; i < n; i++) {
                int p = pix[i];
                int a = (p >>> 24) & 0xff;
                int r = (p >> 16) & 0xff, g = (p >> 8) & 0xff, b = p & 0xff;
                int mx = Math.max(r, Math.max(g, b)), mn = Math.min(r, Math.min(g, b));
                mask[i] = a >= 200 && mx - mn <= 24 && StatusIconBatteryGlyph.luma(p) >= 217;
            }
            boolean[] seen = new boolean[n];
            int[] stack = new int[n];
            java.util.ArrayList<int[]> comps = new java.util.ArrayList<int[]>();
            for (int i = 0; i < n; i++) {
                if (!mask[i] || seen[i]) continue;
                int top = 0;
                stack[top++] = i;
                seen[i] = true;
                int area = 0, minX = w, maxX = 0, minY = h, maxY = 0;
                while (top > 0) {
                    int cur = stack[--top];
                    int cx = cur % w, cy = cur / w;
                    area++;
                    if (cx < minX) minX = cx;
                    if (cx > maxX) maxX = cx;
                    if (cy < minY) minY = cy;
                    if (cy > maxY) maxY = cy;
                    int[] nb = {cur - 1, cur + 1, cur - w, cur + w};
                    for (int q = 0; q < 4; q++) {
                        int j = nb[q];
                        if (j < 0 || j >= n) continue;
                        if (q == 0 && cx == 0) continue;
                        if (q == 1 && cx == w - 1) continue;
                        if (!mask[j] || seen[j]) continue;
                        seen[j] = true;
                        stack[top++] = j;
                    }
                }
                comps.add(new int[]{area, maxX - minX + 1, maxY - minY + 1, minX, minY});
            }
            comps.sort((a, b) -> Integer.compare(b[0], a[0]));
            int blockCount = 0, blockPixels = 0;
            org.json.JSONArray arr = new org.json.JSONArray();
            for (int k = 0; k < comps.size(); k++) {
                int[] c = comps.get(k);
                if (c[1] >= 8 && c[2] >= 6) {
                    blockCount++;
                    blockPixels += c[0];
                }
                if (k < 12) {
                    org.json.JSONObject e = new org.json.JSONObject();
                    e.put("area", c[0]);
                    e.put("w", c[1]);
                    e.put("h", c[2]);
                    e.put("x", c[3]);
                    e.put("y", c[4]);
                    arr.put(e);
                }
            }
            o.put("whiteComponentCount", comps.size());
            o.put("whiteBlockCount", blockCount);
            o.put("whiteBlockPixels", blockPixels);
            o.put("whiteComponents", arr);
        } catch (Throwable t) {
            try { o.put("error", String.valueOf(t)); } catch (Throwable ignored) {}
        }
        return o;
    }

    private static org.json.JSONObject batteryTogglePixelStatsJson(View v) {
        org.json.JSONObject o = new org.json.JSONObject();
        Bitmap bmp = null;
        try {
            int w = v.getWidth(), h = v.getHeight();
            if (w <= 0 || h <= 0 || w > 180 || h > 120) {
                o.put("skipped", "size");
                return o;
            }
            bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            STATUS_ICON_DRAW_BYPASS.set(Boolean.TRUE);
            try {
                v.draw(c);
            } finally {
                STATUS_ICON_DRAW_BYPASS.remove();
            }
            int[] pix = new int[w * h];
            bmp.getPixels(pix, 0, w, 0, 0, w, h);
            int opaque = 0, neutralWhite = 0, coloredFill = 0, dimBody = 0, brightBody = 0;
            int maxNeutralRun = 0;
            for (int y = 0; y < h; y++) {
                int run = 0;
                for (int x = 0; x < w; x++) {
                    int p = pix[y * w + x];
                    int a = (p >>> 24) & 0xff;
                    if (a > 0) opaque++;
                    if (a >= 20 && a < 110) dimBody++;
                    if (a >= 110) brightBody++;
                    int r = (p >> 16) & 0xff, g = (p >> 8) & 0xff, b = p & 0xff;
                    int mx = Math.max(r, Math.max(g, b)), mn = Math.min(r, Math.min(g, b));
                    int luma = StatusIconBatteryGlyph.luma(p);
                    boolean neutral = a >= 200 && mx - mn <= 24 && luma >= 217;
                    if (neutral) {
                        neutralWhite++;
                        run++;
                        if (run > maxNeutralRun) maxNeutralRun = run;
                    } else {
                        run = 0;
                    }
                    if (a >= 150 && mx - mn > 24) coloredFill++;
                }
            }
            o.put("w", w);
            o.put("h", h);
            o.put("opaquePixels", opaque);
            o.put("neutralWhitePixels", neutralWhite);
            o.put("coloredFillPixels", coloredFill);
            o.put("dimBodyPixels", dimBody);
            o.put("brightBodyPixels", brightBody);
            o.put("maxNeutralWhiteRowRun", maxNeutralRun);
            o.put("neutralWhiteRatio", opaque == 0 ? 0f
                    : Math.round(neutralWhite * 100f / opaque) / 100f);
            o.put("maxRowRunRatio", w == 0 ? 0f
                    : Math.round(maxNeutralRun * 100f / w) / 100f);
            o.put("whiteComponentStats", batteryWhiteComponentsJson(pix, w, h));
            try {
                int n = w * h;
                int[] raw = pix.clone();
                int[] rawGlyph = new int[n];
                o.put("extractWhiteCount", StatusIconBatteryGlyph.extractWhite(
                        raw, w, h, rawGlyph));
                int[] digitsPix = pix.clone();
                int[] digitsGlyph = new int[n];
                o.put("extractWhiteDigitsCount", StatusIconBatteryGlyph.extractWhiteDigits(
                        digitsPix, w, h, digitsGlyph));
            } catch (Throwable ignored) {
            }
        } catch (Throwable t) {
            try { o.put("error", String.valueOf(t)); } catch (Throwable ignored) {}
        } finally {
            if (bmp != null) {
                try { bmp.recycle(); } catch (Throwable ignored) {}
            }
        }
        return o;
    }

    private static org.json.JSONObject batteryToggleItemJson(View v) {
        org.json.JSONObject o = new org.json.JSONObject();
        try {
            int[] loc = new int[2];
            v.getLocationOnScreen(loc);
            o.put("res", statusIconResName(v));
            o.put("cls", v.getClass().getName());
            o.put("parent", statusIconParentChain(v));
            o.put("x", loc[0]);
            o.put("y", loc[1]);
            o.put("w", v.getWidth());
            o.put("h", v.getHeight());
            o.put("attached", v.isAttachedToWindow());
            o.put("visibility", v.getVisibility());
            o.put("alpha", Math.round(v.getAlpha() * 100f) / 100f);
            o.put("battery", isBatteryIcon(v));
            o.put("numberText", isBatteryNumberText(v));
            o.put("chargeBolt", isChargeBoltIconView(v));
            if (v instanceof TextView) {
                TextView tv = (TextView) v;
                o.put("text", String.valueOf(tv.getText()));
                o.put("textColor", String.format(java.util.Locale.US, "#%08X", tv.getCurrentTextColor()));
                o.put("paintColor", String.format(java.util.Locale.US, "#%08X", tv.getPaint().getColor()));
                o.put("textSize", Math.round(tv.getTextSize()));
                o.put("background", tv.getBackground() == null ? ""
                        : tv.getBackground().getClass().getName());
            }
            Integer mapped = STATUS_ICON_DRAW_COLORS.get(v);
            o.put("mapped", mapped != null);
            o.put("mappedColor", mapped == null ? ""
                    : String.format(java.util.Locale.US, "#%08X", mapped.intValue()));
            Integer dh = STATUS_ICON_DRAW_HITS.get(v);
            o.put("drawHits", dh == null ? 0 : dh.intValue());
            o.put("tinted", STATUS_ICON_TINTED.contains(v));
            org.json.JSONObject gd = BATTERY_GLYPH_DIAG.get(v);
            o.put("glyphDiag", gd == null ? new org.json.JSONObject() : gd);
            o.put("pixelStats", batteryTogglePixelStatsJson(v));
        } catch (Throwable t) {
            try { o.put("error", String.valueOf(t)); } catch (Throwable ignored) {}
        }
        return o;
    }

    private static void captureBatteryToggleSnapshot(String source) {
        org.json.JSONObject snap = new org.json.JSONObject();
        try {
            snap.put("at", System.currentTimeMillis());
            snap.put("source", source == null ? "" : source);
            snap.put("chargingState", batteryToggleChargingJson());
            java.util.List<View> roots = new java.util.ArrayList<View>();
            if (sClockView != null && sClockView.getRootView() != null) roots.add(sClockView.getRootView());
            if (sStatusIconPanelRoot != null && sStatusIconPanelRoot.getRootView() != null) {
                roots.add(sStatusIconPanelRoot.getRootView());
            }
            synchronized (STATUS_ICON_VIEWS) {
                for (View v : STATUS_ICON_VIEWS) {
                    if (v != null && v.getRootView() != null && !roots.contains(v.getRootView())) {
                        roots.add(v.getRootView());
                    }
                }
            }
            java.util.List<View> out = new java.util.ArrayList<View>();
            java.util.Set<View> seen = java.util.Collections.newSetFromMap(
                    new java.util.IdentityHashMap<View, Boolean>());
            for (View r : roots) collectBatteryToggleViews(r, out, seen, 0);
            org.json.JSONArray arr = new org.json.JSONArray();
            for (View v : out) arr.put(batteryToggleItemJson(v));
            snap.put("items", arr);
            snap.put("count", arr.length());
            synchronized (BATTERY_TOGGLE_LOCK) {
                if (BATTERY_TOGGLE_SNAPSHOTS.size() >= BATTERY_TOGGLE_SNAPSHOT_MAX) {
                    BATTERY_TOGGLE_SNAPSHOTS.removeFirst();
                }
                BATTERY_TOGGLE_SNAPSHOTS.addLast(snap);
            }
        } catch (Throwable t) {
            try {
                org.json.JSONObject err = new org.json.JSONObject();
                err.put("at", System.currentTimeMillis());
                err.put("source", source == null ? "" : source);
                err.put("error", String.valueOf(t));
                synchronized (BATTERY_TOGGLE_LOCK) {
                    BATTERY_TOGGLE_SNAPSHOTS.addLast(err);
                }
            } catch (Throwable ignored) {}
        }
    }

    private static void noteChargingForDiagnostics(String source) {
        if (!BuildConfig.ENABLE_DIAGNOSTICS) {
            return;
        }
        org.json.JSONObject state = batteryToggleChargingJson();
        int s = state.optBoolean("charging", false) ? 1 : 0;
        if (s == sLastChargingForDiag) return;
        sLastChargingForDiag = s;
        sLastChargingDiagChangeAt = System.currentTimeMillis();
        sChargingDiagTransitionCount++;
        captureBatteryToggleSnapshot(source);
    }

    private static org.json.JSONObject batteryToggleCheckJson() {
        org.json.JSONObject o = new org.json.JSONObject();
        try {
            o.put("scope", "charging-state-transitions-from-icon-ticker-or-diagnostic-request");
            o.put("current", batteryToggleChargingJson());
            o.put("transitionCount", sChargingDiagTransitionCount);
            o.put("lastChangeAt", sLastChargingDiagChangeAt);
            org.json.JSONArray arr = new org.json.JSONArray();
            synchronized (BATTERY_TOGGLE_LOCK) {
                for (org.json.JSONObject snap : BATTERY_TOGGLE_SNAPSHOTS) arr.put(snap);
            }
            o.put("snapshots", arr);
        } catch (Throwable t) {
            try { o.put("error", String.valueOf(t)); } catch (Throwable ignored) {}
        }
        return o;
    }

    /** vc725: 远程诊断——抓通知栏里所有“像时间”的文本，覆盖各机型闹钟/计时器控件。 */
    private static org.json.JSONObject notificationAlarmDiagnosticJson() {
        org.json.JSONObject root = new org.json.JSONObject();
        try {
            root.put("at", System.currentTimeMillis());
            java.util.List<View> roots = new java.util.ArrayList<>();
            addAllWindowRoots(roots);
            org.json.JSONArray items = new org.json.JSONArray();
            java.util.Set<View> seen = java.util.Collections.newSetFromMap(
                    new java.util.IdentityHashMap<View, Boolean>());
            for (View r : roots) collectNotificationAlarmViews(r, items, seen, 0);
            root.put("count", items.length());
            root.put("items", items);
            root.put("hint", "先点运行诊断，随后立即下拉通知栏停留 3 秒；没有抓到请再试一次");
        } catch (Throwable t) {
            try { root.put("error", String.valueOf(t)); } catch (Throwable ignored) {}
        }
        return root;
    }

    // ================= vc727: 灵动岛 / 状态栏 App 图标专项诊断 =================
    private static final int ISLAND_SNAPSHOT_MAX = 10;
    private static final int ISLAND_ITEM_MAX = 240;
    private static final Object ISLAND_LOCK = new Object();
    private static final java.util.ArrayDeque<org.json.JSONObject> ISLAND_SNAPSHOTS =
            new java.util.ArrayDeque<org.json.JSONObject>();

    /** 判断一个 View 是否属于灵动岛/媒体/胶囊/通知图标区域，只用于诊断采集。 */
    private static boolean isIslandCandidateView(View v) {
        if (v == null) return false;
        try {
            String cls = v.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            String res = statusIconResName(v).toLowerCase(java.util.Locale.ROOT);
            String parent = statusIconParentChain(v).toLowerCase(java.util.Locale.ROOT);
            String s = cls + " " + res + " " + parent;
            return s.contains("island") || s.contains("dynamic")
                    || s.contains("capsule") || s.contains("live_alert")
                    || s.contains("ongoing") || s.contains("media")
                    || s.contains("chip") || s.contains("marquee")
                    || s.contains("notification_icon") || s.contains("statusbaricon");
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** vc730: 只把真正的灵动岛/胶囊/焦点通知算进结论，普通状态栏图标不算。 */
    private static boolean isCoreIslandView(View v) {
        if (v == null) return false;
        try {
            String cls = v.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            String res = statusIconResName(v).toLowerCase(java.util.Locale.ROOT);
            String parent = statusIconParentChain(v).toLowerCase(java.util.Locale.ROOT);
            String s = cls + " " + res + " " + parent;
            return s.contains("capsule") || s.contains("seeding")
                    || s.contains("dynamic_icon") || s.contains("dynamiccontent")
                    || s.contains("island") || s.contains("timertexteffect")
                    || s.contains("focus_title") || s.contains("focus_content")
                    || s.contains("ongoing") || s.contains("chip")
                    || s.contains("marquee") || s.contains("media");
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void collectIslandViews(View v, String rootClass, org.json.JSONArray out,
            java.util.Set<View> seen, int depth) {
        if (v == null || depth > 20 || out.length() >= ISLAND_ITEM_MAX || !seen.add(v)) return;
        try {
            if (!v.isAttachedToWindow()) return;
            int w = v.getWidth(), h = v.getHeight();
            int[] loc = new int[2];
            v.getLocationOnScreen(loc);
            boolean inStatusArea = loc[1] >= -32 && loc[1] <= 320;
            boolean interesting = isIslandCandidateView(v)
                    || STATUS_ICON_VIEWS.contains(v)
                    || STATUS_ICON_ROW_MEMBERS.contains(v)
                    || isNotificationIcon(v)
                    || v == sClockView
                    || (inStatusArea && (v instanceof ImageView || v instanceof TextView));
            if (interesting) {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("rootClass", rootClass);
                o.put("cls", v.getClass().getName());
                o.put("res", statusIconResName(v));
                o.put("x", loc[0]);
                o.put("y", loc[1]);
                o.put("w", w);
                o.put("h", h);
                o.put("visibility", v.getVisibility());
                o.put("alpha", Math.round(v.getAlpha() * 100f) / 100f);
                o.put("attached", true);
                try { o.put("shown", v.isShown()); } catch (Throwable ignored) {}
                o.put("clickable", v.isClickable());
                o.put("parent", statusIconParentChain(v));
                o.put("contentDesc", v.getContentDescription() == null ? ""
                        : String.valueOf(v.getContentDescription()));
                o.put("islandCandidate", isIslandCandidateView(v));
                o.put("coreIsland", isCoreIslandView(v));
                o.put("notificationIcon", isNotificationIcon(v));
                o.put("statusIconMember", STATUS_ICON_VIEWS.contains(v));
                o.put("rowMember", STATUS_ICON_ROW_MEMBERS.contains(v));
                o.put("tinted", STATUS_ICON_TINTED.contains(v));
                Integer dh = STATUS_ICON_DRAW_HITS.get(v);
                o.put("drawHits", dh == null ? 0 : dh.intValue());
                Integer mapped = STATUS_ICON_DRAW_COLORS.get(v);
                o.put("mappedColor", mapped == null ? "" : String.format(
                        java.util.Locale.US, "#%08X", mapped.intValue()));
                o.put("isClockView", v == sClockView);
                o.put("clockCandidate", sClockCandidatesContains(v));
                o.put("alarmLike", v instanceof TextView && isAlarmUiView((TextView) v));
                android.view.ViewGroup.LayoutParams lp = v.getLayoutParams();
                o.put("layoutWidth", lp == null ? -1 : lp.width);
                o.put("layoutHeight", lp == null ? -1 : lp.height);
                if (v instanceof TextView) {
                    TextView tv = (TextView) v;
                    CharSequence t = tv.getText();
                    String text = t == null ? "" : t.toString();
                    o.put("text", text.length() > 96 ? text.substring(0, 96) : text);
                    o.put("textColor", String.format(java.util.Locale.US, "#%08X",
                            tv.getCurrentTextColor()));
                } else if (v instanceof ImageView) {
                    android.graphics.drawable.Drawable d = ((ImageView) v).getDrawable();
                    o.put("drawable", d == null ? "" : d.getClass().getName());
                    android.graphics.ColorFilter cf = ((ImageView) v).getColorFilter();
                    o.put("colorFilter", cf == null ? "" : cf.getClass().getName());
                }
                out.put(o);
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    collectIslandViews(g.getChildAt(i), rootClass, out, seen, depth + 1);
                    if (out.length() >= ISLAND_ITEM_MAX) break;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean sClockCandidatesContains(View v) {
        try {
            for (WeakReference<TextView> ref : sClockCandidates) {
                if (ref.get() == v) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** 当前灵动岛视图快照（不带历史，避免递归）。 */
    private static org.json.JSONObject islandSnapshotJson() {
        org.json.JSONObject root = new org.json.JSONObject();
        try {
            root.put("at", System.currentTimeMillis());
            root.put("secondsOn", secondsOn());
            java.util.List<View> roots = new java.util.ArrayList<>();
            addAllWindowRoots(roots);
            // vc727-fix: 通知面板等隐藏根会先占满 140 个名额；优先采集可见的状态栏/灵动岛根。
            roots.sort((a, b) -> {
                int sa = islandRootScore(a), sb = islandRootScore(b);
                return Integer.compare(sb, sa);
            });
            org.json.JSONArray rootArr = new org.json.JSONArray();
            boolean anyVisible = false;
            for (View r : roots) {
                if (r != null && r.isShown()) { anyVisible = true; break; }
            }
            org.json.JSONArray items = new org.json.JSONArray();
            java.util.Set<View> seen = java.util.Collections.newSetFromMap(
                    new java.util.IdentityHashMap<View, Boolean>());
            for (View r : roots) {
                if (r == null) continue;
                try {
                    org.json.JSONObject ro = new org.json.JSONObject();
                    ro.put("cls", r.getClass().getName());
                    ro.put("w", r.getWidth());
                    ro.put("h", r.getHeight());
                    ro.put("shown", r.isShown());
                    rootArr.put(ro);
                } catch (Throwable ignored) {}
                if (anyVisible && !r.isShown()) continue;
                String rc = r.getClass().getName();
                collectIslandViews(r, rc, items, seen, 0);
                if (items.length() >= ISLAND_ITEM_MAX) break;
            }
            root.put("rootCount", roots.size());
            root.put("roots", rootArr);
            root.put("count", items.length());
            root.put("items", items);
            // vc729: 一句话结论，远程用户导出后开发者一眼能看出模块是否还在碰灵动岛。
            int islandN = 0, touchedN = 0, drawnN = 0, visibleN = 0;
            for (int i = 0; i < items.length(); i++) {
                org.json.JSONObject io = items.optJSONObject(i);
                if (io == null || !io.optBoolean("coreIsland", io.optBoolean("islandCandidate", false))) continue;
                islandN++;
                if (io.optInt("w", 0) > 0 && io.optInt("h", 0) > 0) visibleN++;
                if (io.optBoolean("statusIconMember", false) || io.optBoolean("tinted", false)) touchedN++;
                if (io.optInt("drawHits", 0) > 0) drawnN++;
            }
            root.put("islandCount", islandN);
            root.put("islandLaidOutCount", visibleN);
            root.put("islandTouchedCount", touchedN);
            root.put("islandDrawnCount", drawnN);
            root.put("exclusionActive", true);
            root.put("verdict", islandN == 0 ? "no-island-view"
                    : (touchedN == 0 && drawnN == 0 ? "island-clean" : "island-touched"));
        } catch (Throwable t) {
            try { root.put("error", String.valueOf(t)); } catch (Throwable ignored) {}
        }
        return root;
    }

    /** 状态栏根优先：StatusBarWindowView/可见/高度较小的窗口排前。 */
    private static int islandRootScore(View r) {
        if (r == null) return -100;
        int s = 0;
        try {
            String cls = r.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (cls.contains("statusbarwindow") || cls.contains("status_bar_window")) s += 100;
            else if (cls.contains("statusbar")) s += 60;
            if (r.isShown()) s += 20;
            if (r.getHeight() > 0 && r.getHeight() < 400) s += 10;
        } catch (Throwable ignored) {}
        return s;
    }

    /** 在显秒开关切换/模块状态变化时保留最近快照，供用户前后对照。 */
    private static void captureIslandSnapshot(String reason) {
        // vc790: 灵动岛/App 图标快照只给诊断包用；正式包不做这份重活。
        if (!BuildConfig.ENABLE_DIAGNOSTICS) return;
        try {
            org.json.JSONObject snap = islandSnapshotJson();
            snap.put("reason", reason == null ? "" : reason);
            synchronized (ISLAND_LOCK) {
                if (ISLAND_SNAPSHOTS.size() >= ISLAND_SNAPSHOT_MAX) ISLAND_SNAPSHOTS.removeFirst();
                ISLAND_SNAPSHOTS.addLast(snap);
            }
        } catch (Throwable ignored) {
        }
    }

    private static org.json.JSONArray islandSnapshotHistoryJson() {
        org.json.JSONArray arr = new org.json.JSONArray();
        synchronized (ISLAND_LOCK) {
            for (org.json.JSONObject o : ISLAND_SNAPSHOTS) arr.put(o);
        }
        return arr;
    }

    private static org.json.JSONObject islandDiagnosticJson() {
        org.json.JSONObject o = islandSnapshotJson();
        try {
            o.put("history", islandSnapshotHistoryJson());
        } catch (Throwable ignored) {
        }
        return o;
    }

    // ================= vc731: 通知弹窗（Heads-up）专项诊断 =================
    private static final int HEADS_UP_ITEM_MAX = 120;

    private static void collectHeadsUpViews(View v, String rootClass, org.json.JSONArray out,
            java.util.Set<View> seen, int depth) {
        if (v == null || depth > 24 || out.length() >= HEADS_UP_ITEM_MAX || !seen.add(v)) return;
        try {
            if (!v.isAttachedToWindow()) return;
            if (isHeadsUpNotificationView(v)) {
                int[] loc = new int[2];
                v.getLocationOnScreen(loc);
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("rootClass", rootClass);
                o.put("cls", v.getClass().getName());
                o.put("res", statusIconResName(v));
                o.put("x", loc[0]);
                o.put("y", loc[1]);
                o.put("w", v.getWidth());
                o.put("h", v.getHeight());
                o.put("visibility", v.getVisibility());
                o.put("alpha", Math.round(v.getAlpha() * 100f) / 100f);
                o.put("attached", true);
                try { o.put("shown", v.isShown()); } catch (Throwable ignored) {}
                o.put("parent", statusIconParentChain(v));
                o.put("contentDesc", v.getContentDescription() == null ? ""
                        : String.valueOf(v.getContentDescription()));
                o.put("headsUp", true);
                o.put("headsUpReason", headsUpReason(v));
                o.put("notificationIcon", isNotificationIcon(v));
                o.put("statusIconMember", STATUS_ICON_VIEWS.contains(v));
                o.put("rowMember", STATUS_ICON_ROW_MEMBERS.contains(v));
                o.put("tinted", STATUS_ICON_TINTED.contains(v));
                Integer dh = STATUS_ICON_DRAW_HITS.get(v);
                o.put("drawHits", dh == null ? 0 : dh.intValue());
                Integer mapped = STATUS_ICON_DRAW_COLORS.get(v);
                o.put("mappedColor", mapped == null ? "" : String.format(
                        java.util.Locale.US, "#%08X", mapped.intValue()));
                o.put("isClockView", v == sClockView);
                o.put("clockCandidate", sClockCandidatesContains(v));
                o.put("alarmLike", v instanceof TextView && isAlarmUiView((TextView) v));
                if (v instanceof TextView) {
                    TextView tv = (TextView) v;
                    CharSequence t = tv.getText();
                    String text = t == null ? "" : t.toString();
                    o.put("text", text.length() > 128 ? text.substring(0, 128) : text);
                    o.put("textColor", String.format(java.util.Locale.US, "#%08X",
                            tv.getCurrentTextColor()));
                } else if (v instanceof ImageView) {
                    android.graphics.drawable.Drawable d = ((ImageView) v).getDrawable();
                    o.put("drawable", d == null ? "" : d.getClass().getName());
                    android.graphics.ColorFilter cf = ((ImageView) v).getColorFilter();
                    o.put("colorFilter", cf == null ? "" : cf.getClass().getName());
                }
                out.put(o);
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    collectHeadsUpViews(g.getChildAt(i), rootClass, out, seen, depth + 1);
                    if (out.length() >= HEADS_UP_ITEM_MAX) break;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static org.json.JSONObject headsUpDiagnosticJson() {
        org.json.JSONObject root = new org.json.JSONObject();
        try {
            root.put("at", System.currentTimeMillis());
            java.util.List<View> roots = new java.util.ArrayList<>();
            addAllWindowRoots(roots);
            roots.sort((a, b) -> Integer.compare(islandRootScore(b), islandRootScore(a)));
            org.json.JSONArray items = new org.json.JSONArray();
            java.util.Set<View> seen = java.util.Collections.newSetFromMap(
                    new java.util.IdentityHashMap<View, Boolean>());
            java.util.Set<View> seenRoots = new java.util.HashSet<View>();
            for (View r : roots) {
                if (r == null || !seenRoots.add(r)) continue;
                String rc = r.getClass().getName();
                collectHeadsUpViews(r, rc, items, seen, 0);
                if (items.length() >= HEADS_UP_ITEM_MAX) break;
            }
            int touched = 0, drawn = 0, shown = 0;
            for (int i = 0; i < items.length(); i++) {
                org.json.JSONObject o = items.optJSONObject(i);
                if (o == null) continue;
                if (o.optBoolean("shown", false)) shown++;
                if (o.optBoolean("statusIconMember", false) || o.optBoolean("tinted", false)) touched++;
                if (o.optInt("drawHits", 0) > 0) drawn++;
            }
            root.put("count", items.length());
            root.put("shownCount", shown);
            root.put("touchedCount", touched);
            root.put("drawnCount", drawn);
            root.put("items", items);
            root.put("verdict", items.length() == 0 ? "no-heads-up"
                    : (touched == 0 && drawn == 0 ? "heads-up-clean" : "heads-up-touched"));
        } catch (Throwable t) {
            try { root.put("error", String.valueOf(t)); } catch (Throwable ignored) {}
        }
        return root;
    }

    private static void collectNotificationAlarmViews(View v, org.json.JSONArray out,
            java.util.Set<View> seen, int depth) {
        if (v == null || depth > 24 || out.length() >= 40 || !seen.add(v)) return;
        try {
            if (!v.isAttachedToWindow()) return;
            if (v.getVisibility() == View.VISIBLE && v instanceof TextView) {
                TextView tv = (TextView) v;
                CharSequence t = tv.getText();
                String text = t == null ? "" : t.toString();
                String cls = v.getClass().getName();
                String lc = cls.toLowerCase(java.util.Locale.ROOT);
                String res = statusIconResName(v);
                String lres = res.toLowerCase(java.util.Locale.ROOT);
                boolean timeLike = looksLikeTimeText(t);
                boolean alarmLike = lc.contains("chronometer") || lc.contains("marquee")
                        || lc.contains("alarm") || lres.contains("chip_time")
                        || lres.contains("alarm") || text.contains("闹钟");
                if (timeLike || alarmLike) {
                    org.json.JSONObject o = new org.json.JSONObject();
                    o.put("cls", cls);
                    o.put("res", res);
                    o.put("text", text.length() > 64 ? text.substring(0, 64) : text);
                    o.put("textColor", String.format(java.util.Locale.US, "#%08X",
                            tv.getCurrentTextColor()));
                    o.put("textSize", Math.round(tv.getTextSize()));
                    o.put("w", v.getWidth());
                    o.put("h", v.getHeight());
                    o.put("visible", v.getVisibility() == View.VISIBLE);
                    o.put("alpha", Math.round(v.getAlpha() * 100f) / 100f);
                    int[] loc = new int[2];
                    v.getLocationOnScreen(loc);
                    o.put("x", loc[0]);
                    o.put("y", loc[1]);
                    o.put("timeLike", timeLike);
                    o.put("alarmLike", alarmLike);
                    // vc730: 让远程诊断直接看出该闹钟视图是否已被模块排除，不再靠猜。
                    o.put("clockExcluded", isClockNameExcluded(lres, lc));
                    o.put("alarmUiExcluded", isAlarmUiView(tv));
                    o.put("clockCandidate", sClockCandidatesContains(v));
                    try { o.put("insideShade", isInsideShade(v)); } catch (Throwable ignored) {}
                    try { o.put("insideKeyguard", isInsideKeyguard(v)); } catch (Throwable ignored) {}
                    o.put("parent", statusIconParentChain(v));
                    out.put(o);
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    collectNotificationAlarmViews(g.getChildAt(i), out, seen, depth + 1);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static org.json.JSONObject buildDiagnostic(ContentResolver cr) {
        org.json.JSONObject root = new org.json.JSONObject();
        try {
            root.put("secondsEnabled", sSecondsEnabled);
            root.put("secondsOn", secondsOn());
            // vc627: 远程诊断用——谁在什么时候把显秒关掉。
            root.put("moduleSecondsKey", Settings.Secure.getInt(cr,
                    ClockSecondsConfig.MODULE_SECONDS_KEY, -1));
            root.put("effectiveSecondsKey", ClockSecondsConfig.getEffectiveSeconds(cr));
            root.put("secondsStateTrace", secondsStateTraceJson());
            // vc634: 时钟触摸与 clock_tap 触发上下文，定位误关显秒。
            root.put("clockEventTrace", clockEventTraceJson());
            // vc660: App 内部滚动事件日志并入诊断文件，远程用户无需 adb 抓 logcat。
            root.put("clockEventLog", clockEventLogJson());
            // vc628: 锁屏电池数字专项诊断（需按“运行诊断→锁屏→再运行诊断”抓取）。
            root.put("lockscreenBatteryCheck", lockscreenBatteryDiagnosticJson());
            root.put("notificationAlarmCheck", notificationAlarmDiagnosticJson());
            // vc727: 灵动岛 / 状态栏 App 图标专项只读快照与切换历史。
            root.put("islandCheck", islandDiagnosticJson());
            // vc810: 状态栏时钟可见性变化专项（仅 debug 源集实现）。
            ClockVisibilityDiag.putDiagnostic(root);
            // vc731: 通知弹窗（Heads-up）专项只读快照。
            root.put("headsUpCheck", headsUpDiagnosticJson());
            root.put("batteryToggleCheck", batteryToggleCheckJson());
            // vc623: 只诊断宽度稳定性，不改变任何布局/渲染行为。
            root.put("clockWidth", clockWidthDiagnosticJson());
            root.put("taskShow", sTaskShow);
            root.put("taskCount", sTasks.size());
            root.put("gesture", ClockSecondsConfig.getGesture(cr));
            root.put("lastTouchX", (int) sLastTouchX);
            root.put("lastTouchY", (int) sLastTouchY);
            root.put("lastTouchTime", sLastTouchTime);
            root.put("lastHit", sLastHit);
            Rect lastText = clockTextOnScreen(sClockView);
            // vc359：Layout 的 line box 上下边界比可见字形/点击热区窄，按 8dp/12dp 容差判定，
            // 避免「点中且能正常切换」却报「没落在文字上」。
            float density = sClockView != null
                    ? sClockView.getResources().getDisplayMetrics().density : 1f;
            int textTolX = Math.round(8f * density), textTolY = Math.round(12f * density);
            Rect tolerantText = new Rect(lastText.left - textTolX, lastText.top - textTolY,
                    lastText.right + textTolX, lastText.bottom + textTolY);
            boolean lastOnText = !lastText.isEmpty()
                    && tolerantText.contains((int) sLastTouchX, (int) sLastTouchY);
            root.put("lastTouchOnText", lastOnText);
            root.put("lastTouchTextTolerance", textTolX + "," + textTolY);
            root.put("lastTouchTextIndex", clockTextIndexAt(sClockView, sLastTouchX));
            // 机型 / 版本 / 识别状态（vc357）：用户反馈「某 ROM 不上色」时，这些字段是判断
            // 「没识别到」还是「识别了但被洗色」的关键，避免再来回问机型。
            root.put("appVersion", BuildConfig.VERSION_NAME);
            root.put("appVersionCode", BuildConfig.VERSION_CODE);
            root.put("manufacturer", Build.MANUFACTURER);
            root.put("brand", Build.BRAND);
            root.put("model", Build.MODEL);
            root.put("display", Build.DISPLAY);
            root.put("sdk", Build.VERSION.SDK_INT);
            root.put("xiaomi", isXiaomiDevice());
            root.put("oplus", isOplusDevice());
            root.put("qsClockOn", sQsClockOn);
            root.put("markOn", sMarkOn);
            root.put("gradientOn", sGradientOn);
            root.put("selfDisabled", sSelfDisabled);
            root.put("errorCount", sErrorCount);

            // vc614 激活/环境自检：供「已勾选但显示未激活」的用户排障。
            try {
                org.json.JSONObject act = new org.json.JSONObject();
                String hb = ClockSecondsConfig.readActiveHeartbeat(cr);
                act.put("heartbeatRaw", hb);
                act.put("heartbeatTs", ClockSecondsConfig.parseActiveTs(hb));
                act.put("heartbeatVersion", ClockSecondsConfig.parseActiveVersion(hb));
                act.put("heartbeatAgeMs", System.currentTimeMillis() - ClockSecondsConfig.parseActiveTs(hb));
                act.put("runningVersion", BuildConfig.VERSION_NAME);
                act.put("runningVersionCode", BuildConfig.VERSION_CODE);
                act.put("lsposedApiLevel", ClockSecondsConfig.getLsposedApiLevel(cr));
                act.put("package", BuildConfig.APPLICATION_ID);
                act.put("process", lpparamSafeProcessName());
                act.put("selfDisabled", sSelfDisabled);
                act.put("deviceTags", Build.TAGS);
                act.put("debugBuild", BuildConfig.DEBUG);
                root.put("activation", act);
            } catch (Throwable ignored) {
                // 自检字段失败不影响主诊断
            }

            // 候选时钟清单（每个命中「数字:数字」时间格式的非排除 TextView）。
            org.json.JSONArray arr = new org.json.JSONArray();
            int[] loc = new int[2];
            int statusBarCount = 0;
            for (WeakReference<TextView> ref : sClockCandidates) {
                TextView v = ref.get();
                if (v == null || isAlarmUiView(v)) {
                    continue;
                }
                try {
                    org.json.JSONObject o = new org.json.JSONObject();
                    int w = v.getWidth(), h = v.getHeight();
                    boolean attached = v.isAttachedToWindow();
                    boolean laid = w > 0 && h > 0;
                    boolean sb = isStatusBarClock(v);
                    boolean en = isClockEnabled(v);
                    boolean conf;
                    synchronized (CONFIGURED) {
                        conf = CONFIGURED.contains(v);
                    }
                    v.getLocationOnScreen(loc);
                    o.put("key", clockKey(v));
                    o.put("label", clockLabel(v));
                    o.put("res", resourceName(v));
                    o.put("cls", v.getClass().getName());
                    ViewParent p = v.getParent();
                    o.put("parent", p != null ? p.getClass().getName() : "?");
                    o.put("w", w);
                    o.put("h", h);
                    o.put("x", loc[0]);
                    o.put("y", loc[1]);
                    o.put("attached", attached);
                    o.put("laidOut", laid);
                    o.put("isStatusBar", sb);
                    boolean qs = isQsClock(v);
                    String qsReason = qs ? qsMatchReason(v) : "";
                    o.put("isQsClock", qs);
                    o.put("qsMatch", qsReason);
                    o.put("enabled", en);
                    o.put("configured", conf);
                    o.put("picked", (v == sClockView));
                    // 候选原文 + 是否日期行（vc357）：判断「日期行被追加秒数」「时钟没识别」
                    // 都靠这两个字段，之前的诊断只有资源名和类名，看不到实际文本。
                    CharSequence vt = v.getText();
                    String vtext = vt == null ? "" : vt.toString().replace("\u200B", "");
                    if (vtext.length() > 24) {
                        vtext = vtext.substring(0, 24);
                    }
                    o.put("text", vtext);
                    o.put("dateLike", isDateLikeText(vt));
                    boolean diagDateClock = false;
                    try {
                        diagDateClock = isStatusBarDateClock(v, vt);
                    } catch (Throwable ignored) {
                        // 诊断字段不能影响候选枚举
                    }
                    o.put("dateClock", diagDateClock);
                    o.put("timeLike", looksLikeClockText(vt));
                    o.put("emptyClock", (sb || en) && !looksLikeClockText(vt));
                    // vc376：通用角色诊断（窗口类型 / 角色 / 可写性 / 解析结果）。
                    try {
                        ClockViewFacts diagFacts = collectClockFacts(v, vt);
                        ClockRoleClassifier.Result diagRole = classifyClock(v, vt);
                        ClockTextParser.Parsed diagParsed = ClockTextParser.parse(vt);
                        o.put("windowType", diagFacts.windowType);
                        o.put("rootClass", diagFacts.rootClass);
                        o.put("parentChain", diagFacts.parentChain);
                        o.put("insideShade", diagFacts.insideShade);
                        o.put("insideKeyguard", diagFacts.insideKeyguard);
                        o.put("insideNotificationRow", diagFacts.insideNotificationRow);
                        o.put("textSizeSp", Math.round(diagFacts.textSizeSp * 10f) / 10f);
                        o.put("role", diagRole.role.name());
                        o.put("roleScore", diagRole.score);
                        o.put("roleReasons", diagRole.reasonText());
                        o.put("writable", diagRole.writable);
                        o.put("parseHasTime", diagParsed != null && diagParsed.hasTime());
                        o.put("parseHasDate", diagParsed != null && diagParsed.hasDate);
                        o.put("parseSuffix", diagParsed == null ? "" : diagParsed.suffix);
                    } catch (Throwable ignored) {
                        // 诊断字段不能影响候选枚举
                    }
                    arr.put(o);
                    if (sb && laid) {
                        statusBarCount++;
                    }
                } catch (Throwable ignored) {
                    // 单个视图异常不影响其它
                }
            }
            root.put("candidates", arr);
            root.put("candidateCount", arr.length());
            root.put("statusBarLaidCount", statusBarCount);

            // 当前命中区（每次按下重选的最上方状态栏时钟）。
            TextView best = pickClockView();
            org.json.JSONObject pr = new org.json.JSONObject();
            synchronized (sClockRectLock) {
                pr.put("rect", sClockRect.flattenToString());
            }
            TextView pickView = best != null ? best : sClockView;
            pr.put("pickedKey", best != null ? clockKey(best) : "null");
            pr.put("pickedLabel", best != null ? clockLabel(best) : "null");
            pr.put("pickedEmpty", best == null);
            pr.put("cachedKey", sClockView != null ? clockKey(sClockView) : "null");
            pr.put("cachedLabel", sClockView != null ? clockLabel(sClockView) : "null");
            pr.put("cachedLive", isLiveStatusBarClock(sClockView));
            pr.put("hitArea", tappableClockArea().flattenToString());
            Rect textBounds = clockTextOnScreen(pickView);
            pr.put("textLeft", textBounds.left);
            pr.put("textRight", textBounds.right);
            pr.put("textWidth", textBounds.width());
            pr.put("textTop", textBounds.top);
            pr.put("textBottom", textBounds.bottom);
            pr.put("text", pickView != null && pickView.getText() != null
                    ? pickView.getText().toString() : "");
            root.put("pick", pr);

            // vc360：状态栏颜色体检改为通用颜色状态分析，同时给通知栏复用。
            org.json.JSONObject cc = colorStateJson(sClockView != null ? sClockView : best, cr, "status");
            root.put("colorCheck", cc);

            // vc598：前后缀字号体检——把「设置值 / 模块已用值 / 实际应用 px」摆在一起，
            // 滑块没生效时能一眼看出卡在哪一环。
            root.put("markCheck", markCheckJson(cr));

            // vc360：通知栏（下拉面板）时间掉色专项体检。面板收起后 View 可能被回收，
            // 所以同时收集「当前还活着的 QS 时钟」和「最近一次上色时的快照」。
            org.json.JSONArray qsArr = new org.json.JSONArray();
            java.util.Set<TextView> qsSeen = java.util.Collections.newSetFromMap(
                    new java.util.IdentityHashMap<TextView, Boolean>());
            java.util.Set<String> qsKeySeen = new java.util.HashSet<>();
            java.util.List<TextView> qsViews = new java.util.ArrayList<>();
            synchronized (QS_CLOCKS) {
                qsViews.addAll(QS_CLOCKS);
            }
            for (WeakReference<TextView> ref : sClockCandidates) {
                TextView v = ref.get();
                if (v != null && isQsClock(v)) {
                    qsViews.add(v);
                }
            }
            // vc361：跨 ROM 探针兜底——即使识别规则未覆盖，也要把面板里真实可见的时间控件展示出来。
            for (WeakReference<TextView> ref : QS_TIME_PROBES) {
                TextView v = ref.get();
                if (v != null) {
                    qsViews.add(v);
                }
            }
            for (TextView qv : qsViews) {
                org.json.JSONObject qo = qsClockJson(qv, cr, "live", qsSeen);
                if (qo != null) {
                    qsArr.put(qo);
                    qsKeySeen.add(qo.optString("key", ""));
                }
            }
            synchronized (QS_COLOR_SNAPSHOTS) {
                for (java.util.Map.Entry<String, org.json.JSONObject> e : QS_COLOR_SNAPSHOTS.entrySet()) {
                    if (qsKeySeen.contains(e.getKey())) {
                        continue;
                    }
                    org.json.JSONObject snap = new org.json.JSONObject(e.getValue().toString());
                    snap.put("source", "snapshot");
                    qsArr.put(snap);
                    qsKeySeen.add(e.getKey());
                }
            }
            boolean qsLost = false, qsLive = false, qsUnrecognized = false;
            for (int qi = 0; qi < qsArr.length(); qi++) {
                org.json.JSONObject q = qsArr.optJSONObject(qi);
                if (q == null) {
                    continue;
                }
                // vc361：只有当前可见的面板时钟才算掉色/未识别；历史快照或已 detach 的旧探针
                // 只是排查证据，不能把正常状态误判成故障。
                boolean qLiveNow = q.optBoolean("live", false);
                if (qLiveNow) {
                    qsLive = true;
                    org.json.JSONObject qc = q.optJSONObject("colorCheck");
                    String qst = qc == null ? "" : qc.optString("state", "");
                    if ("no_span".equals(qst) || "stripped".equals(qst)) {
                        qsLost = true;
                    }
                    if (q.optString("qsMatch", "").isEmpty()) {
                        qsUnrecognized = true;
                    }
                }
            }
            org.json.JSONObject qsCheck = new org.json.JSONObject();
            qsCheck.put("on", sQsClockOn);
            qsCheck.put("checked", qsArr.length());
            qsCheck.put("live", qsLive);
            qsCheck.put("tickerRunning", sQsTickerRunning);
            qsCheck.put("colorLost", qsLost);
            qsCheck.put("unrecognized", qsUnrecognized);
            root.put("qsCheck", qsCheck);
            root.put("qsColorChecks", qsArr);

            // 冒号对齐体检（vc347）：不同 ROM / 字体的冒号字形高度不同，固定抬升比例会偏高或偏低。
            // 这里把当前时钟画笔的字号、字形边界和实际抬升量写进诊断，用户反馈「冒号偏移」时
            // 让他在 App 里点一次「运行诊断」即可拿到数据，不必抓 logcat。
            org.json.JSONObject colonCheck = new org.json.JSONObject();
            try {
                colonCheck.put("device", Build.MANUFACTURER + " " + Build.MODEL);
                colonCheck.put("rom", Build.DISPLAY);
                colonCheck.put("sdk", Build.VERSION.SDK_INT);
                TextView ck = sClockView != null ? sClockView : best;
                if (ck == null) {
                    colonCheck.put("applicable", false);
                } else {
                    android.text.TextPaint tp = new android.text.TextPaint(ck.getPaint());
                    android.graphics.Rect digit = new android.graphics.Rect();
                    android.graphics.Rect colon = new android.graphics.Rect();
                    tp.getTextBounds("0", 0, 1, digit);
                    tp.getTextBounds(":", 0, 1, colon);
                    colonCheck.put("applicable", true);
                    colonCheck.put("textSize", (int) tp.getTextSize());
                    colonCheck.put("typeface", String.valueOf(tp.getTypeface()));
                    colonCheck.put("digitTop", digit.top);
                    colonCheck.put("digitBottom", digit.bottom);
                    colonCheck.put("colonTop", colon.top);
                    colonCheck.put("colonBottom", colon.bottom);
                    colonCheck.put("lift", ColonLiftSpan.computeLift(tp));
                }
            } catch (Throwable t) {
                try {
                    colonCheck.put("error", String.valueOf(t));
                } catch (Throwable ignored) {
                    // 诊断自身异常不影响返回
                }
            }
            root.put("colonCheck", colonCheck);

            // 结论：分三层定位根因。
            String verdict;
            if (arr.length() == 0) {
                verdict = "未检测到任何候选时钟：模块可能未注入 SystemUI，或当前没有显示「数字:数字」"
                        + "时间格式的 TextView 被 setText 命中（先确认模块已在 LSPosed 启用并勾选 SystemUI）。";
            } else if (statusBarCount == 0) {
                verdict = "状态栏时钟未被识别：内置规则与自定义规则都未命中任何「已布局」的时钟视图"
                        + "（资源名不在内置名单、或类名被排除如 qsclock/keyguard/aod）。"
                        + "建议：到「时钟识别」卡片点「自动检测」或手动填写状态栏时钟的资源名。";
            } else if (best == null) {
                // U-20261120②：best==null 不等于「热区为空」——下拉面板展开/锁屏时状态栏时钟
                // 仍已识别、已布局，只是 visibility/alpha 被系统临时改掉，pickClockView 会跳过它。
                if (sClockView != null && !isLiveStatusBarClock(sClockView)) {
                    verdict = "状态栏时钟已识别，但当前不可见（可能下拉面板展开、锁屏或状态栏被遮挡）："
                            + "pickClockView 返回 null，不是热区为空。缓存时钟=" + clockLabel(sClockView)
                            + "；收起面板回到桌面后重跑诊断即可。";
                } else {
                    verdict = "状态栏时钟已识别但当前没有可用的可见实例（pickClockView 返回 null）："
                            + "候选时钟都未布局（bounds 全 0）或不在状态栏区域。";
                }
            } else {
                synchronized (sClockRectLock) {
                    Rect area = tappableClockArea();
                    verdict = "状态栏时钟识别正常，时钟=" + sClockRect.flattenToString()
                            + "，命中区=" + area.flattenToString()
                            + "。若点击仍无反应：① 检查手势设置（当前="
                            + (ClockSecondsConfig.getGesture(cr) == ClockSecondsConfig.GESTURE_CLICK
                                ? "单击" : "双击")
                            + "）；② 最近一次按下 hit=" + sLastHit
                            + " @(" + (int) sLastTouchX + "," + (int) sLastTouchY + ")"
                            + "，若 hit=false 说明触摸点没落进命中区（边界算错或被面板拦截）。";
                }
            }
            // vc360：通知栏掉色优先级最高——用户反馈的 OriginOS / MIUI 问题发生在下拉面板时钟，
            // 状态栏正常也不能掩盖通知栏掉色。
            if (sQsClockOn && qsLost) {
                verdict = "通知栏时间（下拉面板）已接管，但颜色 span 丢失：这是通知栏掉色。"
                        + "请把这份诊断回传，按【通知栏时间体检】里的资源名/类名补适配。";
            } else if (sQsClockOn && qsArr.length() == 0) {
                verdict = "没有捕获到通知栏时间：请先下拉通知栏停留 3 秒，收起后再点「运行诊断」；"
                        + "若仍没有，说明面板时钟还没被识别，请看【通知栏时间体检】里的候选。";
            } else if (sQsClockOn && !qsLive && qsUnrecognized && !qsLost) {
                verdict = "看到疑似通知栏时间，但没按通知栏规则识别：请看候选的资源名/类名，补进识别规则即可。";
            }
            if (BuildConfig.ENABLE_DIAGNOSTICS) {
                root.put("statusIconCheck", statusIconDiagnosticJson());
            }
            root.put("colorLossCheck", colorLossJson());
            root.put("verdict", verdict);
        } catch (Throwable t) {
            try {
                root.put("error", String.valueOf(t));
            } catch (Throwable ignored) {
                // 诊断自身异常不影响返回
            }
        }
        return root;
    }

    /**
     * 全局触摸监听（由 {@code View.dispatchTouchEvent} 触发）。判断按下点是否落在状态栏时钟边界内，
     * 按设置的手势（单击 / 双击）切换显秒；长按固定弹出实时预览浮窗。滑动（下拉）不触发，且不消费事件。
     */
    private static void handleClockTouch(MotionEvent ev) {
        try {
            if (ev == null) return;
            long evTime = ev.getEventTime();
            int evAction = ev.getAction();
            if (evTime == sLastHandledTouchEventTime && evAction == sLastHandledTouchAction) {
                return;
            }
            sLastHandledTouchEventTime = evTime;
            sLastHandledTouchAction = evAction;
            if (sTouchHandler == null) {
                sTouchHandler = new android.os.Handler(android.os.Looper.getMainLooper());
            }
            // raw=原始 action（含 POINTER_DOWN/UP），masked=去掉指针索引的标准动作。
            // 单指长按全程只有标准 DOWN/MOVE/UP；多指连点会产生 POINTER_UP，
            // 必须清理长按任务（否则 500ms 后残留任务误弹浮窗），但不能 prematurely 结束主手势。
            int raw = ev.getAction();
            int action = ev.getActionMasked();
            int gesture;
            if (action == MotionEvent.ACTION_DOWN) {
                gesture = sClockView.getContext() != null
                        ? ClockSecondsConfig.getGesture(sClockView.getContext().getContentResolver())
                        : ClockSecondsConfig.GESTURE_CLICK;
                sTouchGesture = gesture;
            } else {
                gesture = sTouchGesture;
            }
            if (action == MotionEvent.ACTION_DOWN) {
                // 匹配规则是「任一命中即算」（OR 并集），某些 ROM 会同时匹配到多个时钟视图
                // （状态栏 + 下拉面板）。每次按下都重新挑一个「真正在状态栏、已布局」的，
                // 避免 sClockView 被后命中的面板时钟覆盖（那会导致长按命中区为 0 → 没反应）。
                TextView best = pickClockView();
                if (best != null) {
                    sClockView = best;
                }
                refreshClockRect(sClockView); // 每次按下刷新边界，覆盖旋转/状态变化
                float x = ev.getRawX(), y = ev.getRawY();
                boolean hit;
                // 用外扩后的热区判定：状态栏时钟矩形只有 ~156x80px，点偏几像素就落空。
                final Rect hitArea = tappableClockArea();
                hit = hitArea.contains((int) x, (int) y);
                // 记录最近一次按下的坐标、时间与命中结论，供「运行诊断」一次性输出。
                sLastTouchX = x;
                sLastTouchY = y;
                sLastTouchTime = System.currentTimeMillis();
                sLastHit = hit;
                // vc634: 只读记录每次按下，便于远程复现误关显秒。
                noteClockEvent("down", ev, hit, gesture, null);
                if (BuildConfig.DEBUG) {
                    XposedBridge.log(LOG_PREFIX + "touch DOWN at (" + x + "," + y + ") rect="
                            + sClockRect + " area=" + hitArea + " hit=" + hit);
                }
                if (hit) {
                    // 先清掉可能残留的旧长按任务，防止泄漏累积导致误弹。
                    if (sLongPressTask != null) {
                        sTouchHandler.removeCallbacks(sLongPressTask);
                        sLongPressTask = null;
                    }
                    sPendingTap = true;
                    sDownTime = ev.getEventTime();
                    sDownX = x;
                    sDownY = y;
                    // 长按固定用于弹出浮窗预览时钟（与切换手势无关）。
                    final Runnable task = () -> {
                        if (sPendingTap) {
                            sPendingTap = false;
                            // vc769: 长按悬浮窗总开关，默认开启；关闭后长按不弹窗。
                            if (sClockView != null && ClockSecondsConfig.isFloatPreviewEnabled(
                                    sClockView.getContext().getContentResolver())) {
                                showFloatPreview(sClockView);
                            }
                        }
                    };
                    sLongPressTask = task;
                    sTouchHandler.postDelayed(task, LONG_PRESS_MS);
                }
            } else if (action == MotionEvent.ACTION_MOVE) {
                if (sPendingTap) {
                    float dx = Math.abs(ev.getRawX() - sDownX);
                    float dy = Math.abs(ev.getRawY() - sDownY);
                    if (dx > 16 || dy > 16) {
                        sPendingTap = false;
                        if (sLongPressTask != null) {
                            sTouchHandler.removeCallbacks(sLongPressTask);
                            sLongPressTask = null;
                        }
                    }
                }
            } else if (action == MotionEvent.ACTION_CANCEL) {
                noteClockEvent("cancel", ev, sLastHit, gesture, null);
                sPendingTap = false;
                if (sLongPressTask != null) {
                    sTouchHandler.removeCallbacks(sLongPressTask);
                    sLongPressTask = null;
                }
            } else if (raw == MotionEvent.ACTION_POINTER_UP) {
                noteClockEvent("pointer_up", ev, sLastHit, gesture, null);
                // 多指中一根抬起：清理长按任务防误弹，但保持 pending（主手势未结束）。
                if (sLongPressTask != null) {
                    sTouchHandler.removeCallbacks(sLongPressTask);
                    sLongPressTask = null;
                }
            } else if (action == MotionEvent.ACTION_UP) {
                // 最后一指抬起：无条件清理（连点误弹修复），并按手势判定点击/双击。
                boolean wasPending = sPendingTap;
                sPendingTap = false;
                if (sLongPressTask != null) {
                    sTouchHandler.removeCallbacks(sLongPressTask);
                    sLongPressTask = null;
                }
                noteClockEvent("up", ev, sLastHit, gesture,
                        wasPending ? "pending" : "not_pending");
                if (wasPending) {
                    if (gesture == ClockSecondsConfig.GESTURE_CLICK) {
                        long dt = ev.getEventTime() - sDownTime;
                        float dx = Math.abs(ev.getRawX() - sDownX);
                        float dy = Math.abs(ev.getRawY() - sDownY);
                        if (dt < TAP_MAX_MS && dx < TAP_SLOP_PX && dy < TAP_SLOP_PX) {
                            long now = ev.getEventTime();
                            // 默认「单击」模式下用户顺手双击会连触发两次（开→关，看起来像没反应），
                            // 因此 TOGGLE_DEBOUNCE_MS 内的第二次点击视为同一次手势，不再取反。
                            if (now - sLastToggleAt >= TOGGLE_DEBOUNCE_MS) {
                                sLastToggleAt = now;
                                toggleSeconds(sClockView);
                            }
                        }
                    } else if (gesture == ClockSecondsConfig.GESTURE_DOUBLE_TAP) {
                        long dt = ev.getEventTime() - sDownTime;
                        float dx = Math.abs(ev.getRawX() - sDownX);
                        float dy = Math.abs(ev.getRawY() - sDownY);
                        if (dt < TAP_MAX_MS && dx < TAP_SLOP_PX && dy < TAP_SLOP_PX) {
                            // 450ms 内第二次点击才算双击；第一次只记录时间（卡顿设备上间隔常 >350ms）。
                            long now = ev.getEventTime();
                            if (now - sLastTapTime <= DOUBLE_TAP_MS) {
                                sLastTapTime = 0;
                                toggleSeconds(sClockView);
                            } else {
                                sLastTapTime = now;
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
            // 触摸识别异常绝不应影响系统
        }
    }

    /**
     * 长按状态栏时间：弹出毛玻璃浮窗显示**系统时间**（HH:mm:ss，与状态栏/预览同一秒；小时十位跟随设置的颜色）。
     * 默认只显示时间；点击时间才浮现「关闭 / 拉伸」按钮，可拖动移位、拉伸改尺寸。
     * 网络时间卡片仍可校准参考；浮窗为三处同秒不再消费网络偏移。全程 try/catch，绝不影响系统。
     */
    private static void showFloatPreview(View clockView) {
        try {
            if (clockView == null || clockView.getContext() == null) {
                return;
            }
            final Context context = clockView.getContext();
            if (sTouchHandler == null) {
                sTouchHandler = new android.os.Handler(android.os.Looper.getMainLooper());
            }
            sTouchHandler.post(() -> {
                try {
                    WindowManager wm = (WindowManager) context.getSystemService(
                            Context.WINDOW_SERVICE);
                    if (wm == null) {
                        return;
                    }
                    dismissFloatPreview(); // 重复长按先关掉旧的

                    // 偏移在浮窗存活期间缓存，避免每秒跨进程读 Secure。
                    final long[] offset = {ClockSecondsConfig.getNetOffset(
                            context.getContentResolver())};

                    // 容器：时间 + 两个浮层按钮，整体可拖动、可拉伸。
                    final FloatBox box = new FloatBox(context);
                    // 半透明深色底座（配合窗口级模糊即毛玻璃效果）。悬浮时间不做呼吸灯。
                    // U-20261121①：底座换成 3D 质感边缘光影（顶/左上冷光 + 底/右下内阴影），
                    // 不改变窗口尺寸与触摸行为；缩放时由 Drawable 按新 bounds 重算。
                    box.setBackground(new FloatRimDrawable(FLOAT_BG_BASE,
                            floatDp(context, 12),
                            context.getResources().getDisplayMetrics().density));

                    // 时间：填满容器，点击它显示/隐藏按钮。
                    final FloatTimeView tv = new FloatTimeView(context);
                    tv.setTextSize(20f);
                    tv.setSingleLine(true);
                    tv.setEllipsize(null);
                    tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                    // 表格数字（等宽数字）：否则每秒数字宽度不同，渐变色带宽度随之变化，
                    // 视觉上会像「渐变在流动」（预览卡早就设置了 tnum，浮窗漏了）。
                    tv.setFontFeatureSettings("tnum");
                    tv.setTextColor(0xFFFFFFFF);
                    tv.setGravity(Gravity.CENTER);
                    // U-20261121③：上下留白与左右保持一致（均为 2.5dp）。
                    tv.setPadding(floatDp(context, 2.5f), floatDp(context, 2.5f),
                            floatDp(context, 2.5f), floatDp(context, 2.5f));
                    box.addView(tv, new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT));

                    // 关闭按钮：右上角，默认隐藏。
                    final TextView close = new TextView(context);
                    close.setText("✕");
                    close.setTextSize(11f);
                    close.setTextColor(0xFFFFFFFF);
                    close.setGravity(Gravity.CENTER);
                    close.setPadding(floatDp(context, 7), floatDp(context, 4),
                            floatDp(context, 7), floatDp(context, 4));
                    close.setVisibility(View.GONE);
                    close.setOnClickListener(v -> dismissFloatPreview());
                    FrameLayout.LayoutParams closeLp = new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            Gravity.TOP | Gravity.END);
                    box.addView(close, closeLp);

                    // 拉伸按钮：右下角，默认隐藏；拖动它改变浮窗尺寸。
                    final TextView resize = new TextView(context);
                    resize.setText("◣");
                    resize.setTextSize(11f);
                    resize.setTextColor(0xFFFFFFFF);
                    resize.setGravity(Gravity.CENTER);
                    resize.setPadding(floatDp(context, 8), floatDp(context, 6),
                            floatDp(context, 8), floatDp(context, 6));
                    resize.setVisibility(View.GONE);
                    FrameLayout.LayoutParams resizeLp = new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            Gravity.BOTTOM | Gravity.START);
                    box.addView(resize, resizeLp);

                    // 单击时间：显示 / 隐藏按钮；双击时间：切换状态栏显秒开关。
                    final long[] lastTap = {0L};
                    tv.setOnClickListener(v -> {
                        long now = SystemClock.uptimeMillis();
                        if (now - lastTap[0] <= 300) {
                            // 双击：切换状态栏时钟的显秒开关（与点击状态栏时间一致）。
                            lastTap[0] = 0;
                            if (sClockView != null) {
                                toggleSeconds(sClockView);
                            }
                        } else {
                            lastTap[0] = now;
                            boolean show = close.getVisibility() != View.VISIBLE;
                            close.setVisibility(show ? View.VISIBLE : View.GONE);
                            resize.setVisibility(show ? View.VISIBLE : View.GONE);
                        }
                    });

                    final WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                            // U-20261122：上下留白与左右一致（均 2.5dp）——20sp 单行文字约 24dp，
                            // 容器高度收到 32dp，不再出现旧版那种「一大片空白」的悬浮窗。
                            floatDp(context, 90),
                            floatDp(context, 32),
                            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                    | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                            PixelFormat.TRANSLUCENT);
                    // 全程使用左上角坐标（START|TOP），拖动/拉伸零换算、绝不跳移。
                    lp.gravity = Gravity.TOP | Gravity.START;
                    lp.y = floatDp(context, 4);
                    // 毛玻璃：模糊窗口背后的屏幕内容（API 31+ 公开 API，不支持时退化为半透明）。
                    try {
                        if (Build.VERSION.SDK_INT >= 31
                                && wm.isCrossWindowBlurEnabled()) {
                            lp.setBlurBehindRadius(floatDp(context, 22));
                        }
                    } catch (Throwable ignored) {
                        // 不支持模糊时保持半透明
                    }
                    // 浮窗几何记忆：若用户此前拖动/拉伸保存过位置与尺寸则恢复；否则用默认并自动靠右上角。
                    final boolean[] restored = {false};
                    try {
                        int savedW = ClockSecondsConfig.getFloatW(context.getContentResolver());
                        int savedH = ClockSecondsConfig.getFloatH(context.getContentResolver());
                        int savedX = ClockSecondsConfig.getFloatX(context.getContentResolver());
                        int savedY = ClockSecondsConfig.getFloatY(context.getContentResolver());
                        int screenW = context.getResources().getDisplayMetrics().widthPixels;
                        int screenH = context.getResources().getDisplayMetrics().heightPixels;
                        if (savedW > 0 && savedH > 0 && savedX >= 0 && savedY >= 0
                                && savedW <= screenW && savedH <= screenH
                                && savedX + savedW <= screenW && savedY + savedH <= screenH) {
                            // vc424: restore the exact geometry the user saved (no clamp, no rewrite).
                            lp.width = savedW;
                            lp.height = savedH;
                            lp.x = savedX;
                            lp.y = savedY;
                            restored[0] = true;
                        }
                    } catch (Throwable ignored) {
                        restored[0] = false;
                    }
                    sFloatLp = lp;
                    box.attach(wm, lp);
                    box.markInteractive(close);
                    box.markInteractive(resize);

                    // 拉伸手柄（左下角）：左缘与下缘跟随手指，右上角纹丝不动。
                    resize.setOnTouchListener(new View.OnTouchListener() {
                        private float downRawX, downRawY;
                        private int startX, startY, startW, startH;

                        @Override
                        public boolean onTouch(View v, MotionEvent ev) {
                            switch (ev.getAction()) {
                                case MotionEvent.ACTION_DOWN: {
                                    // 全程 START 坐标，直接记录初始值，无需换算。
                                    downRawX = ev.getRawX();
                                    downRawY = ev.getRawY();
                                    startX = lp.x;
                                    startY = lp.y;
                                    startW = box.getWidth();
                                    startH = box.getHeight();
                                    return true;
                                }
                                case MotionEvent.ACTION_MOVE: {
                                    if (startW <= 0 || startH <= 0) {
                                        return true;
                                    }
                                    float dx = ev.getRawX() - downRawX;
                                    float dy = ev.getRawY() - downRawY;
                                    int screenW = context.getResources()
                                            .getDisplayMetrics().widthPixels;
                                    // 尺寸上限同时考虑 dp 值和屏幕宽度（适配小屏机型）。
                                    int minW = floatDp(context, 70);
                                    int maxW = Math.min(floatDp(context, 400),
                                            (int) (screenW * 0.9f));
                                    int minH = floatDp(context, 36);
                                    int maxH = floatDp(context, 200);
                                    // 右缘固定：width = startW - dx；左缘跟随：x = startX + dx
                                    int newW = startW - (int) dx;
                                    int newH = startH + (int) dy;
                                    int newX = startX + (int) dx;
                                    // 约束：宽高在 min~max，左缘不出屏
                                    newW = Math.max(minW, Math.min(newW, maxW));
                                    newH = Math.max(minH, Math.min(newH, maxH));
                                    newX = Math.max(0, Math.min(newX,
                                            startX + startW - newW));
                                    lp.x = newX;
                                    lp.y = startY;
                                    lp.width = newW;
                                    lp.height = newH;
                                    // 文字大小交给 updateFloatText 按窗口宽高自适应。
                                    box.requestLayout();
                                    updateFloatText(tv, context, offset[0], lp);
                                    try {
                                        wm.updateViewLayout(box, lp);
                                    } catch (Throwable ignored) {
                                        // 视图已不在窗口上时静默
                                    }
                                    return true;
                                }
                                default:
                                    return true;
                            }
                        }
                    });

                    wm.addView(box, lp);
                    sFloatView = box;
                    updateFloatText(tv, context, offset[0], lp);
                    // 测量完后把窗口推到右上角（靠右留 12dp）；已从记忆恢复位置则跳过。
                    box.post(() -> {
                        try {
                            if (sFloatView != box) {
                                return;
                            }
                            if (restored[0]) {
                                return;
                            }
                            int screenW = context.getResources()
                                    .getDisplayMetrics().widthPixels;
                            lp.x = Math.max(0, screenW - floatDp(context, 12)
                                    - box.getWidth());
                            wm.updateViewLayout(box, lp);
                        } catch (Throwable ignored) {
                            // 忽略
                        }
                    });

                    // 后台向网络校准一次偏移（HTTP Date 头，按 RTT 折半校正）。
                    new Thread(() -> {
                        long drift = measureNetDrift();
                        if (drift == Long.MIN_VALUE) {
                            return;
                        }
                        try {
                            ClockSecondsConfig.setNetOffset(
                                    context.getContentResolver(), drift);
                        } catch (Throwable ignored) {
                            return;
                        }
                        if (sTouchHandler != null) {
                            sTouchHandler.post(() -> {
                                if (sFloatView == box) {
                                    offset[0] = drift;
                                    updateFloatText(tv, context, offset[0], lp);
                                }
                            });
                        }
                    }).start();

                    // 常显：只每秒刷新时间，不自动消失（✕ 关闭）。
                    final Runnable tickerTask = new Runnable() {
                        @Override
                        public void run() {
                            if (sFloatView != box) {
                                return;
                            }
                            updateFloatText(tv, context, offset[0], lp);
                            sTouchHandler.postDelayed(this,
                                    ClockSecondsConfig.delayToNextSecond(System.currentTimeMillis()));
                        }
                    };
                    sFloatTicker = tickerTask;
                    sTouchHandler.postDelayed(tickerTask,
                            ClockSecondsConfig.delayToNextSecond(System.currentTimeMillis()));
                } catch (Throwable ignored) {
                    // 浮窗失败不应影响系统
                }
            });
        } catch (Throwable ignored) {
            // 浮窗失败不应影响系统
        }
    }

    /**
     * 可拖动的浮窗容器：按下不拦截（让按钮/时间正常收到点击），位移超阈值才拦截并拖动。
     * 默认靠右上角（END 锚点），首次拖动时换算成 START 左上角坐标。
     */
    /**
     * 悬浮时间专用 TextView：渐变模式下自己画一遍文字。
     *
     * <p>浮窗以前用 GradientTextSpan 上渐变，但那个 span 的 shader 在「居中排版」的视图里
     * 色带原点会整体漂移一个文字宽（ColorOS 15 实测偏一个文字宽、ColorOS 16 又不同），
     * 画出来是几段纯色块、与设置页预览不一致。这里照抄设置页 GradientTimeView 的做法：
     * canvas.drawText 一次，色带起点 = 文字左边缘，跨版本一致。</p>
     */
    private static final class FloatTimeView extends TextView {
        /** 色标颜色（t6：2 或 4 个，沿渐变轴顺序）。 */
        private int[] mCols;
        private boolean mOn;
        private int mDir;
        private android.graphics.Shader mShader;
        private float mBand = -1f;
        private int mShaderDir = -1;

        FloatTimeView(Context context) {
            super(context);
        }

        void setGradient(int c0, int c1, int dir) {
            setGradient(new int[]{c0, c1}, dir);
        }

        void setGradient(int[] colors, int dir) {
            if (mOn && mDir == dir && colorsEqual(mCols, colors)) {
                return;
            }
            mOn = true;
            mCols = colors != null && colors.length >= 2 ? colors.clone()
                    : new int[]{0xFFEAE6F8, 0xFF7C5CE0};
            mDir = dir;
            mShader = null;
            invalidate();
        }

        void clearGradient() {
            if (!mOn) {
                return;
            }
            mOn = false;
            mShader = null;
            invalidate();
        }

        @Override
        protected void onDraw(android.graphics.Canvas canvas) {
            if (!mOn) {
                super.onDraw(canvas);
                return;
            }
            final CharSequence cs = getText();
            if (cs == null || cs.length() == 0) {
                return;
            }
            final android.graphics.Paint paint = getPaint();
            final int len = cs.length();
            final float band = paint.measureText(cs, 0, len);
            if (band <= 0f) {
                return;
            }
            final android.graphics.Paint.FontMetricsInt fm = paint.getFontMetricsInt();
            // 垂直居中必须自己算：getLayout().getLineBaseline(0) 只是「行内」基线，
            // 不含 TextView 按 Gravity.CENTER 做的竖直偏移，用它会把文字顶到视图上沿。
            float baseline = (getHeight() - (fm.descent - fm.ascent)) / 2f - fm.ascent;
            if (mShader == null || Math.abs(mBand - band) > 0.01f || mShaderDir != mDir) {
                final float cx = (getPaddingLeft() + getWidth() - getPaddingRight()) / 2f;
                final float sx0 = cx - band / 2f;
                mShader = makeGradientShader(mCols, mDir, sx0, band,
                        baseline + fm.ascent, baseline + fm.descent);
                mBand = band;
                mShaderDir = mDir;
            }
            final float cx2 = (getPaddingLeft() + getWidth() - getPaddingRight()) / 2f;
            final float x0 = cx2 - band / 2f;
            final int saveColor = paint.getColor();
            final android.graphics.Shader saveShader = paint.getShader();
            final android.graphics.Rect cb = new android.graphics.Rect();
            canvas.getClipBounds(cb);
            final float ox = cb.width() >= getWidth() - 1 ? cb.left : 0f;
            final float oy = cb.height() >= getHeight() - 1 ? cb.top : 0f;
            canvas.save();
            canvas.translate(ox, oy);
            paint.setShader(mShader);
            canvas.drawText(cs, 0, len, x0, baseline, paint);
            canvas.restore();
            paint.setShader(saveShader);
            paint.setColor(saveColor);
        }
    }

    private static final class FloatBox extends FrameLayout {
        private WindowManager windowManager;
        private WindowManager.LayoutParams params;
        private float downRawX, downRawY;
        private int startX, startY;
        private boolean dragging;
        /** 按钮（关闭/拉伸）专用交互区：DOWN 落在里面就绝不拦截，避免抢走按钮的手势。 */
        private final java.util.List<View> interactiveChildren =
                new java.util.ArrayList<>();
        private boolean childHandling;

        FloatBox(Context context) {
            super(context);
        }

        /** 注册专属交互子 view（关闭/拉伸按钮）。 */
        void markInteractive(View v) {
            interactiveChildren.add(v);
        }

        private boolean isOnInteractiveChild(float rx, float ry) {
            for (View v : interactiveChildren) {
                if (v.getVisibility() != View.VISIBLE || v.getWidth() == 0) {
                    continue;
                }
                int[] loc = new int[2];
                v.getLocationOnScreen(loc);
                if (rx >= loc[0] && rx <= loc[0] + v.getWidth()
                        && ry >= loc[1] && ry <= loc[1] + v.getHeight()) {
                    return true;
                }
            }
            return false;
        }

        void attach(WindowManager wm, WindowManager.LayoutParams lp) {
            this.windowManager = wm;
            this.params = lp;
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            if (params == null) {
                return false;
            }
            switch (ev.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    downRawX = ev.getRawX();
                    downRawY = ev.getRawY();
                    startX = params.x;
                    startY = params.y;
                    dragging = false;
                    // DOWN 落在按钮上：该手势归按钮，容器全程不拦截。
                    childHandling = isOnInteractiveChild(ev.getRawX(), ev.getRawY());
                    return false; // 不拦截：点击事件放行给子 view
                case MotionEvent.ACTION_MOVE: {
                    if (childHandling) {
                        return false; // 按钮正在处理（如拉伸），不抢
                    }
                    float dx = ev.getRawX() - downRawX;
                    float dy = ev.getRawY() - downRawY;
                    float threshold = floatDp(getContext(), 6);
                    if (!dragging && (Math.abs(dx) > threshold || Math.abs(dy) > threshold)) {
                        dragging = true;
                        return true; // 拦截，开始拖动
                    }
                    return false;
                }
                default:
                    return false;
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            if (params != null && dragging
                    && (ev.getAction() == MotionEvent.ACTION_MOVE)) {
                float dx = ev.getRawX() - downRawX;
                float dy = ev.getRawY() - downRawY;
                int screenW = getResources().getDisplayMetrics().widthPixels;
                int screenH = getResources().getDisplayMetrics().heightPixels;
                int w = getWidth();
                int h = getHeight();
                int nx = (int) (startX + dx);
                int ny = (int) (startY + dy);
                params.x = Math.max(0, Math.min(nx, Math.max(0, screenW - w)));
                params.y = Math.max(0, Math.min(ny, Math.max(0, screenH - h)));
                try {
                    windowManager.updateViewLayout(this, params);
                } catch (Throwable ignored) {
                    // 视图已不在窗口上时静默
                }
                return true;
            }
            return super.onTouchEvent(ev);
        }
    }

    /**
     * 测量网络时间相对系统时间的偏移（毫秒，网络 - 系统）。
     * 取 RTT 更小的样本；全部失败返回 {@link Long#MIN_VALUE}。
     */
    private static long measureNetDrift() {
        long bestDrift = Long.MIN_VALUE;
        long bestRtt = Long.MAX_VALUE;
        for (String url : new String[]{"https://api.github.com", "https://www.baidu.com"}) {
            long t0 = System.currentTimeMillis();
            Long date = headDate(url);
            long t1 = System.currentTimeMillis();
            if (date == null) {
                continue;
            }
            long rtt = t1 - t0;
            // 服务器时间 ≈ 收到时刻 - RTT/2
            long drift = date + rtt / 2 - t1;
            if (rtt < bestRtt) {
                bestRtt = rtt;
                bestDrift = drift;
            }
        }
        return bestDrift;
    }

    /** HEAD 请求取 HTTP Date 头（1 秒精度）；失败返回 null。 */
    private static Long headDate(String urlStr) {
        java.net.HttpURLConnection conn = null;
        try {
            java.net.URL url = new java.net.URL(urlStr);
            conn = (java.net.HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(4000);
            conn.setReadTimeout(4000);
            conn.setRequestMethod("HEAD");
            conn.setRequestProperty("User-Agent", "ClockSeconds-Module");
            long t = conn.getHeaderFieldDate("Date", 0L);
            return t > 0L ? t : null;
        } catch (Throwable t) {
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    /** 关闭预览浮窗（若有）并停掉刷新；同时把最终位置与尺寸记忆下来。 */
    private static void dismissFloatPreview() {
        try {
            if (sTouchHandler != null && sFloatTicker != null) {
                sTouchHandler.removeCallbacks(sFloatTicker);
            }
            sFloatTicker = null;
            if (sFloatView != null) {
                try {
                    // 浮窗关闭前先记忆几何（左上角坐标 + 尺寸），下次长按按记忆恢复。
                    if (sFloatLp != null && sFloatView.getWidth() > 0
                            && sFloatView.getHeight() > 0) {
                        ClockSecondsConfig.setFloatGeometry(
                                sFloatView.getContext().getContentResolver(),
                                sFloatLp.x, sFloatLp.y,
                                sFloatView.getWidth(), sFloatView.getHeight());
                    }
                } catch (Throwable ignored) {
                    // 记忆失败不影响关闭
                }
                try {
                    WindowManager wm = (WindowManager) sFloatView.getContext()
                            .getSystemService(Context.WINDOW_SERVICE);
                    if (wm != null) {
                        wm.removeViewImmediate(sFloatView);
                    }
                } catch (Throwable ignored) {
                    // view 已不在窗口上时静默
                }
                sFloatView = null;
                sFloatLp = null;
            }
        } catch (Throwable ignored) {
            // 关闭失败静默
        }
    }

    /**
     * 浮窗文本：系统时间 HH:mm:ss（与状态栏/预览同一秒），小时十位用设置的小时颜色（若启用）。
     * 字号按窗口当前宽高自适应（10~60sp），保证任何尺寸下都完整显示、不被裁切。
     *
     * @param offsetMs 兼容旧调用保留；浮窗已不再应用网络偏移。
     * @param lp       浮窗窗口参数（取宽高算字号；可为 null）
     */
    /** vc795: float preview follows the system 12/24-hour setting and locale, like the settings preview. */
    private static String formatFloatClock(Context context, long nowMillis) {
        boolean is24 = android.text.format.DateFormat.is24HourFormat(context);
        String skeleton = is24 ? "Hms" : "hms";
        String pattern = android.text.format.DateFormat.getBestDateTimePattern(
                Locale.getDefault(), skeleton);
        if (!is24) {
            // vc796: omit hms' implicit day-period field; 时段 is an explicit prefix/suffix option.
            pattern = pattern.replace("a", "").replace("A", "")
                    .replaceAll("\\s+", " ").trim();
        }
        return new SimpleDateFormat(pattern, Locale.getDefault()).format(new Date(nowMillis));
    }

    private static void updateFloatText(TextView tv, Context context,
                                        long offsetMs, WindowManager.LayoutParams lp) {
        try {
            long now = System.currentTimeMillis();
            String text = formatFloatClock(context, now);

            SpannableStringBuilder sb = new SpannableStringBuilder(text);
            // 数字颜色用进程内缓存（设置变更经广播更新），首次读取一次。
            if (!sFloatColorLoaded) {
                try {
                    sFloatHourColorEnabled = ClockSecondsConfig.isHourColorEnabled(
                            context.getContentResolver());
                    reloadDigitColors(context);
                    sFloatColorLoaded = true;
                } catch (Throwable ignored) {
                    // 读不到用默认值
                }
            }
            // 自适应字号：取宽高允许的较小值，保证 "HH:mm:ss" 完整放进窗口。
            // 注意必须放在上色之前：渐变要按最终字号量文字宽度来定位色带。
            try {
                float density = context.getResources().getDisplayMetrics().density;
                int availW = (tv.getWidth() > 0 ? tv.getWidth() : floatDp(context, 88))
                        - tv.getPaddingLeft() - tv.getPaddingRight();
                int availH = (tv.getHeight() > 0 ? tv.getHeight() : floatDp(context, 40))
                        - tv.getPaddingTop() - tv.getPaddingBottom();
                if (lp != null && lp.width > 0) {
                    availW = lp.width - tv.getPaddingLeft() - tv.getPaddingRight();
                }
                if (lp != null && lp.height > 0) {
                    availH = lp.height - tv.getPaddingTop() - tv.getPaddingBottom();
                }
                // 按当前文本长度估算；12 小时制多出的 AM/PM 会被下面的实测宽度再收一次。
                float maxByW = availW / (text.length() * 0.55f) / density;
                float maxByH = availH * 0.62f / density;
                float size = Math.max(10f, Math.min(60f, Math.min(maxByW, maxByH)));
                tv.setTextSize(size);
                // 时间后缀会把整串撑宽（字号估算只按时间长度算），按实测宽度再收一次，
                // 否则后缀会被浮窗右边缘裁掉。
                float measured = tv.getPaint().measureText(sb, 0, sb.length());
                if (measured > availW && measured > 0f) {
                    tv.setTextSize(Math.max(10f, size * availW / measured));
                }
            } catch (Throwable ignored) {
                // 字号自适应失败就用当前字号
            }
            if (sFloatHourColorEnabled) {
                int[] colors = digitColors(tv);
                if (sGradientOn && tv instanceof FloatTimeView) {
                    // 自绘路径：把色标交给视图，onDraw 里 canvas.drawText 一次画完整条色带。
                    int sysFloatColor = tv.getCurrentTextColor();
                    int rawStartF = gradientRawStart(colors, sysFloatColor, tv);
                    int rawEndF = gradientRawEnd(colors, sysFloatColor, tv);
                    int c0f = gradientEdgeColor(rawStartF, sysFloatColor);
                    int c1f = gradientEdgeColor(rawEndF, sysFloatColor);
                    ((FloatTimeView) tv).setGradient(
                            gradientStops(c0f, c1f, sysFloatColor, tv), sGradientDir);
                } else if (sGradientOn) {
                    // 色带起点必须落在「文字左边缘」。浮窗是居中的 TextView：若从视图原点（0）起算，
                    // 文字只看到色带的中后段，MIRROR 折叠后在文字中间出现「蓝顶」、两端回退 ——
                    // 就是用户看到的「悬浮时间的渐变和预览不一样」。
                    // 实测（1240x2772@560，band=411px，倍数扫参 -1…1）：xoff = +B/2 时文字正好覆盖
                    // 0→1 整条色带（t 0.08→0.81，与设置页预览卡的 0.11→0.79 同一条曲线）；
                    // 传 0 是「中间蓝顶两端回退」，传 −B/2 是整条反向。
                    float textW = tv.getPaint().measureText(sb, 0, sb.length());
                    float xoff = textW * 0.5f;
                    if (BuildConfig.DEBUG) {
                        // 扫参用：Secure 键里写一个乘数（如 "0" / "-1" / "0.5"），xoff = textW × 该值。
                        try {
                            String ov = android.provider.Settings.Secure.getString(
                                    context.getContentResolver(),
                                    "coloros_clock_seconds_debug_float_xoff");
                            if (ov != null && ov.length() > 0) {
                                xoff = textW * Float.parseFloat(ov);
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                    applyGradient(sb, tv, colors, xoff);
                } else {
                    if (tv instanceof FloatTimeView) {
                        ((FloatTimeView) tv).clearGradient();
                    }
                    int systemTextColor = tv.getCurrentTextColor();
                    for (int i = 0; i < sb.length(); i++) {
                        int slot = ClockSecondsConfig.slotOfChar(sb, i, 0, sb.length());
                        if (slot < 0 || slot >= colors.length
                                || colors[slot] == ClockSecondsConfig.DIGIT_COLOR_FOLLOW) {
                            continue;
                        }
                        sb.setSpan(new ForegroundColorSpan(colors[slot]), i, i + 1,
                                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                }
            } else if (tv instanceof FloatTimeView) {
                ((FloatTimeView) tv).clearGradient();
            }
            tv.setText(sb);
            if (BuildConfig.DEBUG) {
                CharSequence cs = tv.getText();
                int gspans = -1;
                if (cs instanceof android.text.Spanned) {
                    gspans = ((android.text.Spanned) cs)
                            .getSpans(0, cs.length(), GradientTextSpan.class).length;
                }
                float band = tv.getPaint().measureText(sb, 0, sb.length());
                XposedBridge.log(LOG_PREFIX + "FLOAT text=" + text
                        + " size=" + Math.round(tv.getTextSize())
                        + " grad=" + sGradientOn + " gspans=" + gspans + " self=" + (tv instanceof FloatTimeView)
                        + " band=" + Math.round(band)
                        + " tvW=" + tv.getWidth() + " tvH=" + tv.getHeight()
                        + " winW=" + (lp == null ? -1 : lp.width)
                        + " winH=" + (lp == null ? -1 : lp.height));
            }
        } catch (Throwable ignored) {
            // 文本刷新失败静默
        }
    }

    /** 文字实际绘制范围（屏幕坐标）。某些 ROM 的 TextView 宽度不包含追加的秒数，右半段画在控件外。 */
    private static Rect clockTextOnScreen(TextView tv) {
        Rect out = new Rect();
        if (tv == null) {
            return out;
        }
        try {
            int[] loc = new int[2];
            tv.getLocationOnScreen(loc);
            CharSequence cs = tv.getText();
            android.text.Layout layout = tv.getLayout();
            float left = 0f, right = 0f, top = 0f, bottom = 0f;
            if (layout != null && layout.getLineCount() > 0) {
                left = Float.MAX_VALUE;
                right = -Float.MAX_VALUE;
                top = Float.MAX_VALUE;
                bottom = -Float.MAX_VALUE;
                for (int i = 0; i < layout.getLineCount(); i++) {
                    left = Math.min(left, layout.getLineLeft(i));
                    right = Math.max(right, layout.getLineRight(i));
                    top = Math.min(top, layout.getLineTop(i));
                    bottom = Math.max(bottom, layout.getLineBottom(i));
                }
            } else {
                right = cs == null ? 0f : tv.getPaint().measureText(cs.toString());
                bottom = tv.getLineHeight();
            }
            int pl = tv.getPaddingLeft();
            int pt = tv.getPaddingTop();
            out.set(loc[0] + pl + (int) left, loc[1] + pt + (int) top,
                    loc[0] + pl + (int) (right + 0.999f), loc[1] + pt + (int) (bottom + 0.999f));
            if (out.right <= out.left) {
                out.right = out.left + 1;
            }
        } catch (Throwable ignored) {
            // 读不到文字布局就退回空矩形，热区仍按 View 边界
        }
        return out;
    }

    /** 最近一次点击落在时钟文字的第几个字符（0-based，-1=无法判定），用于区分右半段点空。 */
    private static int clockTextIndexAt(TextView tv, float rawX) {
        if (tv == null || rawX < 0) {
            return -1;
        }
        try {
            CharSequence cs = tv.getText();
            if (cs == null) {
                return -1;
            }
            int[] loc = new int[2];
            tv.getLocationOnScreen(loc);
            float x = rawX - loc[0] - tv.getPaddingLeft();
            android.text.Layout layout = tv.getLayout();
            if (layout == null || layout.getLineCount() == 0) {
                float w = tv.getPaint().measureText(cs.toString());
                return x >= 0 && x <= w ? Math.min(cs.length(), (int) (x / Math.max(1f, w / cs.length()))) : -1;
            }
            int idx = layout.getOffsetForHorizontal(0, Math.max(0f, x));
            return Math.max(0, Math.min(cs.length(), idx));
        } catch (Throwable ignored) {
            return -1;
        }
    }

    /**
     * 时钟的可点击热区：在真实时钟矩形外侧扩一圈
     * （左右 16dp、上 6dp、下 18dp，下沿夹到状态栏高度内，避免抢走应用内手势）。
     * 依据：澎湃 OS 用户日志里 14 次点空全部只差 4~12px，状态栏时钟矩形高只有 80px。
     */
    private static Rect tappableClockArea() {
        Rect out = new Rect();
        synchronized (sClockRectLock) {
            out.set(sClockRect);
        }
        if (out.isEmpty()) {
            return out;
        }
        try {
            Context ctx = sClockView != null ? sClockView.getContext() : null;
            if (ctx != null) {
                int mx = floatDp(ctx, 16);
                int left = out.left, right = out.right, top = out.top, bottom = out.bottom;
                out.left = Math.max(0, left - mx);
                out.right = right + mx;
                out.top = Math.max(0, top - floatDp(ctx, 6));
                out.bottom = bottom + floatDp(ctx, 18);
                // vc358：文字可能画在 View 边界之外（MIUI/HyperOS 追加秒数后常见），热区必须覆盖真实文字。
                Rect text = clockTextOnScreen(sClockView);
                if (!text.isEmpty()) {
                    int pad = floatDp(ctx, 6);
                    out.left = Math.max(0, Math.min(out.left, text.left - pad));
                    out.right = Math.max(out.right, text.right + pad);
                    int sw = ctx.getResources().getDisplayMetrics().widthPixels;
                    if (sw > 0 && out.right > sw) {
                        out.right = sw;
                    }
                }
                int bar = statusBarHeight(ctx);
                // vc366：MIUI 的 status_bar_height 可能小于时钟文字下沿（实测 82 < 94），
                // 只夹到状态栏高度会把数字下半截排除在热区外；下沿至少要覆盖真实文字。
                int bottomLimit = bar;
                if (!text.isEmpty()) {
                    bottomLimit = Math.max(bar, text.bottom + floatDp(ctx, 6));
                }
                int sh = ctx.getResources().getDisplayMetrics().heightPixels;
                if (sh > 0 && bottomLimit > sh) {
                    bottomLimit = sh;
                }
                if (bottomLimit > 0 && out.bottom > bottomLimit) {
                    out.bottom = bottomLimit;
                }
            }
        } catch (Throwable ignored) {
            // 尺寸取不到就退回原矩形
        }
        return out;
    }

    private static int statusBarHeight(Context context) {
        try {
            int id = context.getResources().getIdentifier(
                    "status_bar_height", "dimen", "android");
            if (id > 0) {
                int h = context.getResources().getDimensionPixelSize(id);
                // sanity：正常状态栏 24~48dp；个别机型该资源异常偏大，回退默认值。
                if (h > 0 && h <= floatDp(context, 48)) {
                    return h;
                }
            }
        } catch (Throwable ignored) {
            // 取不到就用默认值
        }
        return floatDp(context, 28);
    }

    private static int floatDp(Context context, float dp) {
        return (int) (dp * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    /** 发布当前框架的 Xposed API level，供 legacy 设置页判断能否升级到 API 102 版本。 */
    private static void publishLsposedApiLevel(ContentResolver cr) {
        int apiLevel = -1;
        try {
            apiLevel = XposedBridge.getXposedVersion();
        } catch (Throwable ignored) {
            // 框架不提供该 API 时保持 -1，设置页不显示升级卡。
        }
        try {
            ClockSecondsConfig.setLsposedApiLevel(cr, apiLevel);
        } catch (Throwable ignored) {
            // 写入失败不影响显秒主流程。
        }
    }

    /** 进程内首次需要判断显秒状态时，读一次 {@code Settings.Secure} 并缓存（之后不再每次读）。 */
    private static void ensureStateLoaded(View view) {
        if (sStateLoaded) {
            return;
        }
        Context context = view.getContext();
        if (context == null) {
            return;
        }
        try {
            // 发布当前框架 API level（legacy 旧 bridge / modern 兼容层转发 libxposed）。
            publishLsposedApiLevel(context.getContentResolver());
            sSecondsEnabled = ClockSecondsConfig.isEnabled(context.getContentResolver());
            // 通知栏时钟开关也在这里读一次：面板时钟的 setText 分支早于 configureClockView，
            // 必须在第一帧之前就知道开关状态（否则要等用户动一次颜色才生效）。
            sQsClockOn = ClockSecondsConfig.isQsClockEnabled(context.getContentResolver());
            // ColorOS 17：让系统原生显秒开关跟随本模块状态（非 ColorOS 17 时内部直接返回）。
            mirrorNativeSeconds(context.getContentResolver(), sSecondsEnabled);
            // 任务窗口决定「此刻到底显不显秒」，状态加载时一并算出来。
            reloadTasks(context);
            sStateLoaded = true;
            if (BuildConfig.DEBUG) {
                XposedBridge.log(LOG_PREFIX + "STATE loaded enabled=" + sSecondsEnabled);
            }
        } catch (Throwable ignored) {
            // 读不到就保守保持默认（开启），下次再试
        }
    }

    /**
     * 任务窗口期间提示用户：此刻显不显秒由「自定义任务」决定，点一下改总开关也不会立刻生效，
     * 反而会在窗口结束后莫名其妙地变状态，所以这里直接不改开关、只给一句提示。
     */
    private static void toastTaskOverride(Context context) {
        try {
            String pushed = sToastTaskText;
            final String msg = (pushed == null || pushed.isEmpty())
                    ? "任务进行中：显秒已由「自定义任务」接管" : pushed;
            final Context ctx = context.getApplicationContext() != null
                    ? context.getApplicationContext() : context;
            new Handler(Looper.getMainLooper()).post(new Runnable() {
                @Override
                public void run() {
                    try {
                        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /** 点击 / 长按时钟：翻转显秒开关并立即刷新。 */
    private static void toggleSeconds(TextView view) {
        Context context = view.getContext();
        if (context == null) {
            return;
        }
        if (sTaskShow) {
            toastTaskOverride(context);
            return;
        }
        ContentResolver resolver = context.getContentResolver();
        boolean enabled = !ClockSecondsConfig.isEnabled(resolver);
        // vc634: 记录触发 toggle 的时钟视图、坐标、手势和调用栈。
        noteClockTap(view, enabled);
        noteSecondsEvent("toggle", ClockSecondsConfig.MODULE_SECONDS_KEY,
                sSecondsEnabled ? 1 : 0, enabled ? 1 : 0, "clock_tap");
        ClockSecondsConfig.setEnabled(resolver, enabled);
        sSecondsEnabled = enabled;
        mirrorNativeSeconds(resolver, enabled);
        publishEffectiveSeconds(resolver);
        if (BuildConfig.DEBUG) {
            XposedBridge.log(LOG_PREFIX + "seconds toggled -> " + enabled);
        }
        // 该时钟已被用户停用：不写文本/颜色（仅更新全局显秒内存态）。
        // 但必须写「所有存活的时钟实例」，不能只写 sClockView 那一个：HyperOS 上状态栏同时存在
        // Clock + MiuiClock 两个实例，只写一个会让另一个停在旧文本上，表现为「秒数卡住不动」。
        if (isClockEnabled(view) || !liveStatusBarClocks().isEmpty() || !liveQsClocks().isEmpty()) {
            applySecondsToAllClocks();
        }
    }

    // ==================================================================
    // 文本覆写（保留系统原文本，追加的秒继承时钟文字色，仅追加秒）
    // ==================================================================

    /** vc625: 实测当前字体 0~9 的最大/最小数字宽度差；0 表示真正等宽。 */
    private static float fontDigitSpread(TextView view, float[] widthsOut) {
        if (view == null) return 0f;
        android.text.TextPaint p = view.getPaint();
        if (p == null) return 0f;
        float max = 0f;
        float min = Float.MAX_VALUE;
        for (int i = 0; i < 10; i++) {
            float w = p.measureText(String.valueOf((char) ('0' + i)));
            if (widthsOut != null) widthsOut[i] = w;
            if (w > max) max = w;
            if (w < min) min = w;
        }
        return max - min;
    }


    /** vc755: 只给 ColorOS 状态栏显秒的两位秒数套固定 advance，避免 pin 随数字宽度跳动。 */
    private static void applyFixedAdvanceToSeconds(TextView view, SpannableStringBuilder out,
            String timeText) {
        if (view == null || out == null || timeText == null) return;
        int colon = timeText.lastIndexOf(':');
        if (colon < 0 || colon + 3 > timeText.length()) return;
        float[] widths = new float[10];
        float spread = fontDigitSpread(view, widths);
        sFontDigitSpreadPx = spread;
        sFontTnumEffective = spread <= 0.6f;
        if (sFontTnumEffective) {
            sFontUnstableFrames = 0;
            return;
        }
        if (++sFontUnstableFrames < 3) return;
        float fixed = 0f;
        for (float w : widths) if (w > fixed) fixed = w;
        if (fixed <= 0f) return;
        for (int i = 0; i < 2; i++) {
            char ch = timeText.charAt(colon + 1 + i);
            if (ch < '0' || ch > '9') return;
            float w = widths[ch - '0'];
            if (w <= 0f) return;
            float scale = fixed / w;
            if (Math.abs(scale - 1f) < 0.01f) continue;
            out.setSpan(new android.text.style.ScaleXSpan(scale),
                    colon + 1 + i, colon + 2 + i, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sFontFixedAdvanceCount++;
        }
    }

    /** vc625: 只给秒数段的不等宽数字补不可见细空格；保留用户字形和原有颜色 Span。 */
    private static String equalizeSecondsDigits(TextView view, String text) {
        if (view == null || text == null || text.isEmpty()) return text;
        try {
            float[] widths = new float[10];
            float spread = fontDigitSpread(view, widths);
            sFontDigitSpreadPx = spread;
            sFontTnumEffective = spread <= 0.6f;
            if (sFontTnumEffective) {
                sFontUnstableFrames = 0;
                return text;
            }
            // 启动/换字体瞬间可能拿到未加载完的 fallback 字体；连续 3 帧不等宽才补偿。
            if (++sFontUnstableFrames < 3) return text;
            int colon = text.lastIndexOf(':');
            if (colon < 0 || colon + 3 > text.length()) return text;
            float max = 0f;
            for (float w : widths) if (w > max) max = w;
            String[] cps = { "\u200A", "\u2009", "\u2006", "\u2005", "\u2004", "\u2002" };
            float[] cw = new float[cps.length];
            android.text.TextPaint p = view.getPaint();
            if (p != null) {
                for (int i = 0; i < cps.length; i++) cw[i] = p.measureText(cps[i]);
            }
            StringBuilder sb = new StringBuilder(text.length() + 16);
            sb.append(text, 0, colon + 1);
            for (int i = colon + 1; i < text.length(); i++) {
                char ch = text.charAt(i);
                sb.append(ch);
                if (ch < '0' || ch > '9') continue;
                float need = max - widths[ch - '0'];
                int guard = 0;
                while (need > 0.6f && guard++ < 12) {
                    int best = -1;
                    for (int k = 0; k < cps.length; k++) {
                        if (cw[k] <= 0f || cw[k] > need + 0.6f) continue;
                        if (best < 0 || cw[k] > cw[best]) best = k;
                    }
                    if (best < 0) break;
                    sb.append(cps[best]);
                    need -= cw[best];
                }
            }
            sFontSecondsPadCount++;
            return sb.toString();
        } catch (Throwable ignored) {
            return text;
        }
    }

    /**
     * vc319：把整串时钟文本的渲染宽度补齐到定值（ColorOS 专供）。
     *
     * <p>ColorOS 16 状态栏的通知图标跟的是时钟文本实际宽度；比例数字下秒数宽度每秒变化 8~13px，
     * 图标就跟着左右跳。这里在末尾（零宽空格之前）补 1px 级细空格，使 measureText 宽度恒等于
     * 「所有数字都换成 8」的最宽宽度。字体仍保持系统比例数字，观感依旧紧凑。
     */
    private static String equalizeClockWidth(TextView view, String text) {
        try {
            if (text.isEmpty() || view == null) {
                return text;
            }
            String tail = "";
            String body = text;
            if (body.endsWith("\u200B")) {
                tail = "\u200B";
                body = body.substring(0, body.length() - 1);
            }
            String widest = body.replaceAll("[0-9]", "8");
            android.text.TextPaint p = view.getPaint();
            if (p == null) {
                return text;
            }
            float target = p.measureText(widest);
            float shortage = target - p.measureText(body);
            if (shortage <= 0.6f) {
                return text;
            }
            // 候选空白：宽度各不相同（em/2、em/3、em/4、em/5、em/6、em/10），
            // 组合搜索把残差压到 ≤0.6px —— 单个空白最细 3.6px，只靠贪心会有 ±3px 抖动。
            int[] cps = {0x2002, 0x2004, 0x2005, 0x2006, 0x2009, 0x200A};
            String[] chars = new String[cps.length];
            float[] widths = new float[cps.length];
            for (int i = 0; i < cps.length; i++) {
                chars[i] = new String(Character.toChars(cps[i]));
                widths[i] = p.measureText(chars[i]);
            }
            int[] maxCount = {6, 8, 10, 12, 14, 4};
            int[] best = new int[cps.length];
            float bestDiff = shortage;
            int[] cur = new int[cps.length];
            // 递归枚举全部计数组合（规模很小，最多约 4 万次，1Hz 无压力）。
            java.util.List<int[]> stack = new java.util.ArrayList<>();
            stack.add(new int[]{0, 0, 0, 0, 0, 0});
            // 迭代式深搜
            int idx = 0;
            while (idx >= 0) {
                if (idx == cps.length) {
                    float sum = 0f;
                    for (int i = 0; i < cps.length; i++) {
                        sum += cur[i] * widths[i];
                    }
                    float diff = Math.abs(shortage - sum);
                    if (diff < bestDiff) {
                        bestDiff = diff;
                        System.arraycopy(cur, 0, best, 0, cur.length);
                    }
                    idx--;
                    continue;
                }
                if (cur[idx] < 0) {
                    cur[idx] = 0;
                    idx--;
                    continue;
                }
                if (cur[idx] < maxCount[idx]) {
                    cur[idx]++;
                    idx++;
                    if (idx < cps.length) {
                        cur[idx] = -1;
                    }
                } else {
                    cur[idx] = 0;
                    idx--;
                }
            }
            StringBuilder sb2 = new StringBuilder(body);
            for (int i = 0; i < cps.length; i++) {
                for (int k = 0; k < best[i]; k++) {
                    sb2.append(chars[i]);
                }
            }
            return sb2.append(tail).toString();
        } catch (Throwable ignored) {
            return text;
        }
    }

    /** 用「系统原文本 + :ss」覆写时钟（追加的秒继承系统时钟文字色，自动跟随 12/24 制）。 */
    private static void writeTime(TextView view) {
        writeTime(view, false);
    }

    /**
     * @param allowShadeTransition vc383：面板下拉/展开过程中也允许写秒，
     *        即使视图尚未达到 live（alpha<51、尚未完全 laidOut）。只对 shade 角色放开。
     */
    /** 诊断实测：同一秒多个钩子重复进入 writeTime，每次重建 Span/Shader 并触发测量绘制。 */
    private static final java.util.WeakHashMap<TextView, Long> LAST_WRITE_AT =
            new java.util.WeakHashMap<TextView, Long>();

    private static void writeTime(TextView view, boolean allowShadeTransition) {
        if (view != null && !sForceRewrite) {
            // 系统整分(:00)或转场会把时钟文本洗成纯 HH:mm；此时必须立即补回秒和渐变，
            // 不能被 850ms 节流挡住。只在“已经是我们写过的带渐变文本”时节流重复写。
            CharSequence cur = view.getText();
            boolean ours = cur instanceof android.text.Spanned
                    && ((android.text.Spanned) cur).getSpans(0, cur.length(),
                            GradientTextSpan.class).length > 0;
            synchronized (LAST_WRITE_AT) {
                if (ours) {
                    long now = SystemClock.uptimeMillis();
                    Long last = LAST_WRITE_AT.get(view);
                    if (last != null && now - last.longValue() < 850L) {
                        return;
                    }
                    LAST_WRITE_AT.put(view, now);
                } else {
                    LAST_WRITE_AT.put(view, SystemClock.uptimeMillis());
                }
            }
        }
        // 面板/大钟在展开收起动画里会被缩放，动画期间每次 setText 都会让动画重新测量 → 视觉抖动。
        // 检测到尺寸正在剧烈变化就跳过这一帧写入（动画结束尺寸稳定后自然恢复）。
        // vc383：QS ticker 的过渡写入不受该限制，否则下拉全程都不走秒。
        if (!allowShadeTransition && isQsClock(view) && isQsClockAnimating(view)) {
            return;
        }
        publishSystemTextColor(view);
        CharSequence base = BASE_TEXT.get(view);
        if (base == null) {
            base = view.getText();
        }
        // 双 48 通用修复：空占位 clock / 纯秒文本（:48）不是时钟，绝不写秒。
        if (!looksLikeClockText(base)) {
            return;
        }
        // 统一角色守卫：只有注册表判定可写的状态栏/面板时钟才允许写秒。
        // vc383：QS ticker 的过渡写入允许 shade 角色在未完全 live 时先写。
        ClockRoleClassifier.Result role = classifyClock(view, base);
        if (role == null || !(role.role.isStatusBar() || role.role.isShade())) {
            return;
        }
        if (!role.writable && !(allowShadeTransition && role.role.isShade())) {
            return;
        }
        // 普通时钟 HH:mm:ss；大屏状态栏日期钟 HH:mm:ss + 原文日期/星期。
        // buildClockText 末尾已补零宽空格，破坏 HH:mm(:ss) 模式匹配，防止 ROM 重建剥掉自定义 Span。
        int[] builtTimeStart = new int[1];
        int[] builtTimeEnd = new int[1];
        boolean[] builtDateClock = new boolean[1];
        int[] builtMarkStart = new int[1];
        int[] builtMarkEnd = new int[1];
        int[] builtGapStart = new int[1];
        SpannableStringBuilder sb = buildClockText(view, base, true, builtTimeStart, builtTimeEnd,
                builtDateClock, builtMarkStart, builtMarkEnd, builtGapStart);
        final int timeStart = builtTimeStart[0];
        final int timeEnd = builtTimeEnd[0];
        final int markStart = builtMarkStart[0];
        final int markEnd = builtMarkEnd[0];
        applySuffixGap(view, sb, builtGapStart[0], markStart);
        // ColorOS 专属样式：仅把「小时十位数」标红（如 13 的 1、05 的 0），其余（含秒）保持系统原色。
        // 日期钟的日期/星期是系统原文，不套时间后缀的小字号/弱化色，也不参与逐位上色。
        applyDigitColors(sb, view, timeStart, timeEnd);
        if (!builtDateClock[0]) {
            styleMark(sb, view, markStart, markEnd);
        }
        if (BuildConfig.DEBUG) {
            XposedBridge.log(LOG_PREFIX + "WRITE: [" + sb + "] baseRed="
                    + (base instanceof android.text.Spannable)
                    + (isQsClock(view) ? " qs=" + resourceName(view) : ""));
        }
        // 幂等短路：字符没变就跳过 setText。
        // 【vc207 教训】这里绝不能被绕过：onDraw → refreshClock → writeTime → setText → invalidate
        // 会闭合成死循环，真机实测把 SystemUI 吃满一个核（UI 线程 + RenderThread 同时满载）。
        // 配置变化（开关 / 端点色）由 refreshClockNow 置 sForceRewrite 强制重写一次。
        if (!sForceRewrite && TextUtils.equals(view.getText(), sb)) {
            return;
        }
        WRITING_CLOCK.set(true);
        try {
            view.setText(sb);
            sForceRewrite = false;
        } finally {
            WRITING_CLOCK.set(false);
        }
        // 渐变自愈（一）：HyperOS 3 实测同一秒内第一次写入的渐变 span 可能被吞、再写一次就能留住，
        // 所以先原地重写一次；只有在重写之后仍然丢失，才计入「不可靠」次数。
        if (sGradientOn && !isGradientSpanAlive(view)) {
            WRITING_CLOCK.set(true);
            try {
                view.setText(sb);
            } finally {
                WRITING_CLOCK.set(false);
            }
        }
        // 渐变自愈（二）：连续多次确认自定义 span 被 ROM 的 setText 吞掉后才降级（单次失败可能只是
        // 该视图尚未布局/未 attach，不能据此永久降级，否则正常 ROM 会被误判成「渐变不可靠」）。
        noteGradientResult(view);
        if (BuildConfig.ENABLE_DIAGNOSTICS) {
            noteClockWidthWrite(view, view.getText());
        }
        if (isQsClock(view)) {
            rememberQsColorState(view, view.getContext().getContentResolver(), "write");
        }
        if (BuildConfig.DEBUG) {
            // 澎湃3 排查：确认 setText 之后颜色 span 是否真的留在 View 上
            CharSequence cur = view.getText();
            android.text.Spanned st = (cur instanceof android.text.Spanned)
                    ? (android.text.Spanned) cur : null;
            int fcs = st == null ? -1 : st.getSpans(0, st.length(), ForegroundColorSpan.class).length;
            int grad = st == null ? -1 : st.getSpans(0, st.length(), GradientTextSpan.class).length;
            boolean spannable = cur instanceof android.text.Spannable;
            XposedBridge.log(LOG_PREFIX + "WRITE-CHECK: gradientOn=" + sGradientOn
                    + " hourColorOn=" + hourColorEnabled(view) + " secondsOn=" + secondsOn()
                    + " fcs=" + fcs + " grad=" + grad
                    + " bg=" + Integer.toHexString(view.getCurrentTextColor())
                    + " spannable=" + spannable + " cls=" + view.getClass().getSimpleName()
                    + " stored=[" + view.getText() + "]"
                    + " viewId=" + System.identityHashCode(view)
                    + " parentId=" + (view.getParent() == null ? 0 : System.identityHashCode(view.getParent()))
                    + " pad=" + clockPadCharCount(view.getText())
                    + " pin=[" + view.getMinWidth() + "," + view.getMaxWidth() + "]"
                    + " w=" + view.getWidth() + "/mw=" + view.getMeasuredWidth()
                    + " lp=" + (view.getLayoutParams() == null ? -1 : view.getLayoutParams().width)
                    + " tw=" + (int) view.getPaint().measureText(String.valueOf(view.getText()))
                    + " pcls=" + (view.getParent() == null ? "null" : view.getParent().getClass().getSimpleName()));
        }
    }

    /**
     * 只保留「时:分」部分：遇到第二个冒号就截断，去掉可能已存在的秒。
     * 这样后面再追加一个 :ss，就永远不会出现「双秒」（19:53:00:02）。
     */
    /**
     * 只追加 tnum，保留视图原有的 fontFeatureSettings。
     * 直接 setFontFeatureSettings("tnum") 会覆盖 MIUI 自己设置的字形特性（圆角数字等），
     * 用户实测表现为数字「不圆润」、冒号字形变方。
     */
    private static void applyTnumKeepingExisting(TextView view) {
        try {
            view.setFontFeatureSettings(
                    ClockSecondsConfig.fontFeaturesForMode(sFontFeatureMode,
                            view.getFontFeatureSettings()));
        } catch (Throwable ignored) {
            // 字体特性不支持时保持原样
        }
    }

    /**
     * 小时补前导零：小米 policy.Clock 给的是 "0:54"（无前导零），而 MIUI 自己显示 "00:54"。
     * 拼秒后不补回就会变成单 0（用户反馈「小时变成一个 0」）。
     */
    private static String padHourIfNeeded(String hhmm) {
        if (hhmm == null || hhmm.isEmpty()) {
            return hhmm;
        }
        int c = hhmm.indexOf(':');
        if (c < 0) {
            c = hhmm.indexOf('：');
        }
        if (c == 1) {
            return "0" + hhmm;
        }
        return hhmm;
    }

    private static String toHourMinute(CharSequence base) {
        if (base == null) {
            return "";
        }
        String s = base.toString();
        // 去掉首尾空白与零宽字符：HyperOS 的通知栏大钟系统文本带尾随空格
        // （用户日志实测 stored=[20:50 :35]，系统给的是 "20:50 "，直接拼秒会变成「20:50 :35」、
        //  排版断开、冒号离开数字）。状态栏时钟与其它 ROM 不受影响（它们本来就没有填充字符）。
        int start = 0;
        int end = s.length();
        while (start < end && isClockPadding(s.charAt(start))) {
            start++;
        }
        while (end > start && isClockPadding(s.charAt(end - 1))) {
            end--;
        }
        s = s.substring(start, end);
        int seen = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == ':' || c == '：') {
                seen++;
                if (seen == 2) {
                    return s.substring(0, i);
                }
            }
        }
        return s;
    }

    /** 首尾填充字符判定：空白、不换行空格、零宽空格 / ZWNJ / ZWJ / BOM 都算。 */
    private static boolean isClockPadding(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c)
                || c == 0x00A0 || c == 0x200B || c == 0x200C || c == 0x200D || c == 0xFEFF;
    }

    /**
     * 统计文本里的冒号数量（含全角）。{@code HH:mm:ss} 有 2 个冒号，用于判断系统是否已经
     * 自带秒（ColorOS 17 原生显秒），从而避免我们再追加一次秒。
     */
    private static int countColons(CharSequence text) {
        if (text == null) {
            return 0;
        }
        int n = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == ':' || c == '：') {
                n++;
            }
        }
        return n;
    }

    /**
     * 按「每个数字位独立取色」为时钟文本上色：时十 / 时个 / 分十 / 分个 / 秒十 / 秒个
     * （位映射见 {@link ClockSecondsConfig#slotOfChar}）。颜色 -1 表示跟随系统（不上色）。
     * 颜色来自设置页，默认仅「时十」为红色（Material Red 500）。
     *
     * <p>可读性适配：状态栏背景会随应用切换明暗（系统时钟文字色随之变黑/变白）。
     * 背景为浅色（系统文字为深色）而所选颜色又很亮时（如白色、黄色），直接上色会看不见，
     * 因此把过亮的颜色压暗，保证在浅色状态栏上仍然清晰。</p>
     *
     * @return 本次上色的字符起始下标（空数组 = 无需/无位上色），供掉色判定使用
     */
    private static int[] applyDigitColors(SpannableStringBuilder sb, TextView view) {
        return applyDigitColors(sb, view, 0, -1);
    }

    /**
     * 浅色背景判定（系统模式自适应，U-20261115⑭）：跟系统深浅色模式走。
     * 模块运行在 SystemUI 进程，其 Resources uiMode 恒 NIGHT_YES 不可用（U-20261115 教训），
     * 改读 secure ui_night_mode（1=浅色/day，2=深色/night；t28/t33 验证 ColorOS 生效）；
     * 键不存在时回落「系统时钟文字亮度」判据，保证任何机型上行为不劣化。
     */
    private static boolean isLightBackground(int systemTextColor) {
        return isLightBackground(systemTextColor, null);
    }

    /** 同上，view 非 null 时优先读 secure ui_night_mode 判定系统深浅色模式。 */
    private static boolean isLightBackground(int systemTextColor, TextView view) {
        if (view != null) {
            return ClockSecondsConfig.isSystemLightMode(
                    view.getContext().getContentResolver(),
                    android.graphics.Color.luminance(systemTextColor) < 0.5f);
        }
        return android.graphics.Color.luminance(systemTextColor) < 0.5f;
    }

    /**
     * 某一位的生效颜色：明暗自适应开且当前浅色背景时优先用浅色副键。
     * 副键未设置（null）回落常规键（旧版本兼容）；副键显式为 FOLLOW(0)（浅色页点过
     * 「跟随系统」圆点）= 该位在浅色模式下跟随系统文字色（U-20261116x）。
     */
    private static int effectiveSlotColor(int slot, int normalColor, int systemTextColor) {
        return effectiveSlotColor(slot, normalColor, systemTextColor, null);
    }

    private static int effectiveSlotColor(int slot, int normalColor, int systemTextColor, TextView view) {
        // U-20261115⑩：浅色调色板未启用时直接走常规键。
        if (sLightPaletteUsed && sAdaptiveColor && isLightBackground(systemTextColor, view)) {
            Integer[] light = sDigitLightColors;
            Integer c = light != null && slot >= 0 && slot < light.length ? light[slot] : null;
            if (c != null && c != ClockSecondsConfig.DIGIT_COLOR_FOLLOW) {
                // U-20261116b：副键真色永远优先（即使常规键=FOLLOW），否则
                // 浅色页给「跟随系统」位设的浅色永远不生效。
                return c;
            }
            if (c != null) {
                // U-20261116x（用户反馈「浅色模式下不能改回默认色」）：副键显式 FOLLOW(0)
                // = 浅色页点过「跟随系统」，该位在浅色模式下跟随系统文字色，不再回落
                // 常规键自定义色——否则浅色页永远无法改回默认色（用户实测点圆点无效）。
                // 返回 FOLLOW 交给渲染路径按系统文字色渲染（applyDigitColors 跳过 span、
                // gradientEdgeColor 解析 systemTextColor）。「单色页签变白」的真根因是
                // 高级页缺 applyStatusBarAppearance（c7e4e39 已修），与本语义无关。
                return ClockSecondsConfig.DIGIT_COLOR_FOLLOW;
            }
            // c == null（从未设过浅色副键）：回落常规键，保持旧版本兼容。
        }
        return normalColor;
    }

    /**
     * 渐变端点解析（两条渐变路径共用）：浅色背景时端点优先用浅色副键；
     * AUTO 端点回落到「浅色生效后」的首位 / 末位数字色。
     */
    private static int gradientRawStart(int[] colors, int systemTextColor) {
        return gradientRawStart(colors, systemTextColor, null);
    }

    private static int gradientRawStart(int[] colors, int systemTextColor, TextView view) {
        // U-20261115⑩：浅色调色板未启用时端点直接走常规键 / AUTO 回落。
        if (sLightPaletteUsed && sAdaptiveColor && isLightBackground(systemTextColor, view)
                && sGradStartLight != null) {
            return sGradStartLight;
        }
        return sGradientStart == ClockSecondsConfig.GRADIENT_COLOR_AUTO
                ? effectiveSlotColor(0, colors[0], systemTextColor) : sGradientStart;
    }

    private static int gradientRawEnd(int[] colors, int systemTextColor) {
        return gradientRawEnd(colors, systemTextColor, null);
    }

    private static int gradientRawEnd(int[] colors, int systemTextColor, TextView view) {
        if (sLightPaletteUsed && sAdaptiveColor && isLightBackground(systemTextColor, view)
                && sGradEndLight != null) {
            return sGradEndLight;
        }
        return sGradientEnd == ClockSecondsConfig.GRADIENT_COLOR_AUTO
                ? effectiveSlotColor(colors.length - 1, colors[colors.length - 1], systemTextColor)
                : sGradientEnd;
    }

    /**
     * 渐变色标解析（t36②：渐变回 2 色）——只返回 [start, end] 两端点，中间色标
     * （GRADIENT_STOP_2/3 键）不再参与渲染；调用方的 shader / 逐字符插值对长度 2
     * 天然走线性两端点。systemTextColor/view 参数保留以兼容既有调用点。
     */
    private static int[] gradientStops(int startColor, int endColor,
                                       int systemTextColor, TextView view) {
        // U-20261125 vc447: scheme B only corrected the two endpoints before; the shader's
        // interpolated middle colours were never adapted, so on clashing pages the middle
        // digits / icon row stayed pale. Densely sample the whole band and adapt EVERY stop.
        // Callers that already passed adapted endpoints are idempotent here; >2 stops are
        // supported by shader (uniformStopPositions), FCS (sampleStopColor) and icon band.
        final int c0 = gradientEdgeColor(startColor, systemTextColor);
        final int c1 = gradientEdgeColor(endColor, systemTextColor);
        final int N = 11;
        final int[] out = new int[N];
        for (int i = 0; i < N; i++) {
            final float t = (N <= 1) ? 0f : (float) i / (float) (N - 1);
            out[i] = adaptColorForBackground(lerpColor(c0, c1, t), systemTextColor);
        }
        return out;
    }

    /**
     * 统一渐变 shader 工厂（t6）：色标 2 或 4 个、方向 0..9。
     * GradientTextSpan 与 FloatTimeView、设置页预览共用同一套方向语义。
     *
     * @param colors 色标颜色（沿渐变轴顺序）
     * @param dir    ClockSecondsConfig.GRADIENT_DIRECTION_*（8 径向 / 9 扫掠）
     * @param x0     色带左边缘 x
     * @param band   色带宽度（文字实测宽）
     * @param top    行盒顶部 y（baseline + fm.ascent）
     * @param bottom 行盒底部 y（baseline + fm.descent）
     */
    private static android.graphics.Shader makeGradientShader(int[] colors, int dir,
                                                              float x0, float band,
                                                              float top, float bottom) {
        // U-20261118①：特效方向（径向光晕 Mesh 等）统一走共享工厂；
        // 老方向 0..9 仍走本地 switch，保持悬浮窗原有渲染零变化。
        if (dir >= ClockSecondsConfig.GRADIENT_DIRECTION_MESH_RADIAL) {
            return GradientShaderFactory.build(colors, dir, x0, band, top, bottom);
        }
        final int[] cols = colors != null && colors.length >= 2 ? colors
                : new int[]{0xFFEAE6F8, 0xFF7C5CE0};
        final float[] positions = cols.length > 2 ? uniformStopPositions(cols.length) : null;
        final float height = bottom - top;
        final float cy = top + height / 2f;
        if (dir == ClockSecondsConfig.GRADIENT_DIRECTION_RADIAL) {
            float radius = Math.max(band, height) / 2f;
            return new android.graphics.RadialGradient(x0 + band / 2f, cy, radius,
                    cols, positions, android.graphics.Shader.TileMode.CLAMP);
        }
        if (dir == ClockSecondsConfig.GRADIENT_DIRECTION_SWEEP) {
            return new android.graphics.SweepGradient(x0 + band / 2f, cy, cols, positions);
        }
        switch (dir) {
            case ClockSecondsConfig.GRADIENT_DIRECTION_VERTICAL:      // 上 → 下
                return new android.graphics.LinearGradient(x0, top, x0, bottom,
                        cols, positions, android.graphics.Shader.TileMode.CLAMP);
            case ClockSecondsConfig.GRADIENT_DIRECTION_DIAGONAL:      // 左上 → 右下
                return new android.graphics.LinearGradient(x0, top, x0 + band, bottom,
                        cols, positions, android.graphics.Shader.TileMode.CLAMP);
            case ClockSecondsConfig.GRADIENT_DIRECTION_RTL:           // 右 → 左
                return new android.graphics.LinearGradient(x0 + band, top, x0, top,
                        cols, positions, android.graphics.Shader.TileMode.CLAMP);
            case ClockSecondsConfig.GRADIENT_DIRECTION_BTT:           // 下 → 上
                return new android.graphics.LinearGradient(x0, bottom, x0, top,
                        cols, positions, android.graphics.Shader.TileMode.CLAMP);
            case ClockSecondsConfig.GRADIENT_DIRECTION_BRTL:          // 右下 → 左上
                return new android.graphics.LinearGradient(x0 + band, bottom, x0, top,
                        cols, positions, android.graphics.Shader.TileMode.CLAMP);
            case ClockSecondsConfig.GRADIENT_DIRECTION_TRBL:          // 右上 → 左下
                return new android.graphics.LinearGradient(x0 + band, top, x0, bottom,
                        cols, positions, android.graphics.Shader.TileMode.CLAMP);
            case ClockSecondsConfig.GRADIENT_DIRECTION_BLTR:          // 左下 → 右上
                return new android.graphics.LinearGradient(x0, bottom, x0 + band, top,
                        cols, positions, android.graphics.Shader.TileMode.CLAMP);
            default:                                                  // 0 水平（左 → 右）
                return new android.graphics.LinearGradient(x0, top, x0 + band, top,
                        cols, positions, android.graphics.Shader.TileMode.CLAMP);
        }
    }

    /** n 个渐变色标均匀分布的位置数组（0..1）。 */
    private static float[] uniformStopPositions(int n) {
        float[] p = new float[n];
        for (int i = 0; i < n; i++) {
            p[i] = n <= 1 ? 0f : (float) i / (float) (n - 1);
        }
        return p;
    }

    private static boolean colorsEqual(int[] a, int[] b) {
        if (a == b) {
            return true;
        }
        if (a == null || b == null || a.length != b.length) {
            return false;
        }
        for (int i = 0; i < a.length; i++) {
            if (a[i] != b[i]) {
                return false;
            }
        }
        return true;
    }

    /**
     * 同上，额外限定「时间文本」区间：{@code timeStart..timeEnd} 之外是前后缀
     * （时段 / 周几 / 年月日 / 自定义），既不参与逐位上色也不参与渐变。
     * {@code timeEnd <= 0} 表示整串都是时间文本。
     */
    private static int[] applyDigitColors(SpannableStringBuilder sb, TextView view,
                                          int timeStart, int timeEnd) {
        if (!hourColorEnabled(view)) {
            // 总开关关闭：恢复系统默认样式，不加任何 Span。
            return NO_STARTS;
        }
        if (sGradientOn) {
            // 渐变模式：整串一个 CharacterStyle，颜色由 shader 生成，不再逐字符上色。
            // 小米 HyperOS 3 会把这个自定义 span 吞掉（用户日志实测 43/69 次），
            // 被判定为「渐变不可靠」的视图改走 FCS 逐字符插值：视觉是分段渐变，至少颜色一定在。
            float xOffset = prefixWidth(view, sb, timeStart);
            if (GRADIENT_UNRELIABLE.contains(view)) {
                return applyGradientAsForeground(sb, view, timeStart, timeEnd);
            }
            return applyGradient(sb, view, digitColors(view), xOffset, timeStart, timeEnd);
        }
        int[] colors = digitColors(view);
        int systemTextColor = view.getCurrentTextColor();
        int[] starts = new int[sb.length()];
        int n = 0;
        // 前缀到 timeStart 为止、后缀从 timeEnd 起，都不参与逐位上色。
        final int start = (timeStart > 0 && timeStart < sb.length()) ? timeStart : 0;
        final int limit = (timeEnd > start && timeEnd <= sb.length()) ? timeEnd : sb.length();
        for (int i = start; i < limit; i++) {
            char ch = sb.charAt(i);
            if (ch == ':' || ch == '：') {
                // 冒号光学居中：逐位上色会把文本切成多个 run，冒号会被画在基线上（比整串一个 run 时
                // 低约 0.11em）。补一个只改绘制基线的 span，让状态栏与设置页预览的四个点位置一致。
                sb.setSpan(new ColonLiftSpan(), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                continue;
            }
            int slot = ClockSecondsConfig.slotOfChar(sb, i, start, limit);
            if (slot < 0 || slot >= colors.length) {
                continue;
            }
            int color = effectiveSlotColor(slot, colors[slot], systemTextColor, view);
            // 先移除这一位上的外来前景色 Span（OplusClockExImpl 的 RedOne / 本体色、主题模块塞进来的色、
            // 以及上一轮自己加的），否则两个 ForegroundColorSpan 重叠时会互相压制，我们的颜色不生效。
            // 注意：这一步必须在「跟随系统」判断之前做 —— 别的模块会给某些位加一个**透明色 (#0)**
            // 的 ForegroundColorSpan，留着就等于把这一位从状态栏上抹掉（用户反馈：点「跟随系统」后
            // 那一位数字看不见了）。剥掉之后由系统文字色正常渲染。
            ForegroundColorSpan[] old = sb.getSpans(i, i + 1, ForegroundColorSpan.class);
            for (ForegroundColorSpan s : old) {
                sb.removeSpan(s);
            }
            if (color == ClockSecondsConfig.DIGIT_COLOR_FOLLOW) {
                continue;   // 该位跟随系统，去掉外来着色后交给系统文字色
            }
            int adapted = adaptColorForBackground(color, systemTextColor);
            sb.setSpan(new ForegroundColorSpan(adapted), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            starts[n++] = i;
        }
        if (n == 0) {
            return NO_STARTS;
        }
        int[] result = new int[n];
        System.arraycopy(starts, 0, result, 0, n);
        return result;
    }

    /** vc794 L11: one definition for zero-width/invisible padding used by parser, render and measurement. */
    private static boolean isInvisiblePadding(char ch) {
        return ch == (char) 0x200B || ch == (char) 0x200C || ch == (char) 0x200D
                || ch == (char) 0x200E || ch == (char) 0x200F || ch == (char) 0xFEFF
                || ch == (char) 0xE000 || ch == (char) 0x2002 || ch == (char) 0x2004
                || ch == (char) 0x2005 || ch == (char) 0x2006 || ch == (char) 0x2009
                || ch == (char) 0x200A;
    }

    private static boolean isZeroWidth(char ch) {
        return isInvisiblePadding(ch);
    }

    /** 前缀（时间前面的附加文字）实测像素宽度；渐变 shader 必须从前缀之后起画。 */
    private static float prefixWidth(TextView view, CharSequence text, int timeStart) {
        if (view == null || text == null || timeStart <= 0 || timeStart >= text.length()) {
            return 0f;
        }
        try {
            // vc793 M18: date mode writes a single "0" placeholder and paints two stacked lines;
            // measuring the literal placeholder underestimates the prefix and shifts the gradient.
            boolean stackedDate = sMarkPrefixMode == ClockSecondsConfig.MARK_MODE_DATE
                    || sMarkSuffixMode == ClockSecondsConfig.MARK_MODE_DATE;
            if (stackedDate && sMarkDateText != null) {
                String raw = text.subSequence(0, timeStart).toString().trim();
                int slash = sMarkDateText.indexOf('/');
                if ("0".equals(raw) && slash > 0 && slash + 1 < sMarkDateText.length()) {
                    return StackedDateSpan.measureWidth(view.getPaint(),
                            view.getTextSize() * (sMarkPercent / 100f),
                            sMarkDateText.substring(0, slash),
                            sMarkDateText.substring(slash + 1))
                            * markScaleFor(view, text, 0, timeStart);
                }
            }
            // vc596: 前缀实际宽度 = 实测宽度 × 与 styleMark 同一套缩放（滑块百分比 + 槽位自适应）。
            return view.getPaint().measureText(text, 0, timeStart)
                    * markScaleFor(view, text, 0, timeStart);
        } catch (Throwable ignored) {
            return 0f;
        }
    }

    /**
     * 渐变上色：整串数字只挂一个 {@link GradientTextSpan}，颜色由 LinearGradient 生成。
     *
     * <p><b>为什么比逐位上色更省：</b>逐位 ForegroundColorSpan 是「6 个 span + 6 次颜色换算」，
     * 渐变只有「1 个 span + 1 次 shader 构建」，且完全寄生在时钟本来就有的重绘上——
     * 显秒开时 ticker 每秒写一次文本，相位按毫秒推进，不需要新增定时器、不需要 invalidate
     * 循环、不新增任何 View。开关状态来自缓存字段（{@link #sGradientOn}），每秒零 binder。</p>
     *
     * @return 需要维护颜色的字符下标（掉色判定沿用同一套逻辑）
     */
    private static int[] applyGradient(SpannableStringBuilder sb, TextView view, int[] colors) {
        return applyGradient(sb, view, colors, 0f);
    }

    /**
     * 同上，额外指定色带在画笔坐标系里的起点偏移。
     * 状态栏时钟文字从布局原点开始，传 0 即可；居中排版的 TextView（设置页预览卡、悬浮时间窗）
     * 必须传「文字实测宽度」，否则文字只落在 MIRROR 色带的后半段、视觉上整条渐变反向。
     */
    private static int[] applyGradient(SpannableStringBuilder sb, TextView view, int[] colors,
                                       float xOffset) {
        return applyGradient(sb, view, colors, xOffset, 0, -1);
    }

    /**
     * 同上，额外限定色带区间：{@code colorStart..colorEnd} 之外是前后缀，不参与渐变
     * —— 否则前后缀会把色带拉长，时间段的渐变终点就对不上。传 0 / -1 表示整串都是时间文本。
     */
    private static int[] applyGradient(SpannableStringBuilder sb, TextView view, int[] colors,
                                       float xOffset, int colorStart, int colorEnd) {
        // 剥掉外来 / 上一轮的前景色：主题模块与 OplusClockExImpl 会塞 ForegroundColorSpan，
        // 其中还有 #0 透明色（会让数字直接消失），留着会和 shader 抢画笔。
        ForegroundColorSpan[] oldFg = sb.getSpans(0, sb.length(), ForegroundColorSpan.class);
        for (ForegroundColorSpan s : oldFg) {
            sb.removeSpan(s);
        }
        GradientTextSpan[] oldGradient = sb.getSpans(0, sb.length(), GradientTextSpan.class);
        for (GradientTextSpan g : oldGradient) {
            sb.removeSpan(g);
        }
        int start = (colorStart > 0 && colorStart < sb.length()) ? colorStart : 0;
        int len = sb.length();
        // 尾部零宽空格（防模式重建剥 span 用）不参与着色，否则右端会多算一格宽度。
        while (len > start && isZeroWidth(sb.charAt(len - 1))) {
            len--;
        }
        if (colorEnd > start && colorEnd < len) {
            len = colorEnd;   // 后缀不参与渐变
        }
        if (len <= start) {
            return NO_STARTS;
        }
        int systemTextColor = view.getCurrentTextColor();
        // 起止色直接复用第 1 位与第 6 位已配置的颜色：零新增选色 UI，语义也直观
        // （「第一个数字的颜色」渐变到「最后一个数字的颜色」）。
        // 端点色：用户自定义优先；未自定义（GRADIENT_COLOR_AUTO）时沿用首位 / 末位数字的颜色，
        // 这样「不配置也能看到渐变」，配置了就完全按用户的颜色来。
        int rawStart = gradientRawStart(colors, systemTextColor, view);
        int rawEnd = gradientRawEnd(colors, systemTextColor, view);
        int c0 = gradientEdgeColor(rawStart, systemTextColor);
        int c1 = gradientEdgeColor(rawEnd, systemTextColor);
        // 只拿时间那一段做色带测量：CharacterStyle 作用在 start..len，但 shader 宽度
        // 必须按时间文字自己的宽度算，否则前后缀会把色带拉长 / 起点算错。
        CharSequence gradientText = start > 0 ? sb.subSequence(start, len) : sb;
        sb.setSpan(new GradientTextSpan(view, gradientText,
                gradientStops(c0, c1, systemTextColor, view), xOffset, sGradientDir),
                start, len, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        int[] starts = new int[len - start];
        int n = 0;
        for (int i = start; i < len; i++) {
            if (ClockSecondsConfig.slotOfChar(sb, i, start, len) >= 0) {
                starts[n++] = i;
            }
        }
        if (n == 0) {
            return NO_STARTS;
        }
        int[] result = new int[n];
        System.arraycopy(starts, 0, result, 0, n);
        return result;
    }

    /** 渐变 span 在部分 ROM 上会被视图自己的 setText 吞掉（小米 HyperOS 3 实测），这类视图改走 FCS 插值。 */
    private static final Set<TextView> GRADIENT_UNRELIABLE =
            Collections.newSetFromMap(new java.util.WeakHashMap<TextView, Boolean>());

    /** 连续失败计数：达到阈值才把视图标记为「渐变不可靠」，避免一次未布局就永久降级。 */
    private static final java.util.Map<TextView, Integer> GRADIENT_MISSES = new java.util.WeakHashMap<>();

    private static void noteGradientResult(TextView view) {
        if (!sGradientOn || view == null) {
            return;
        }
        // vc768: 关色/全跟随系统时本来就不会挂 GradientTextSpan，
        // 不能把这种"预期无 span"计成渐变不可靠，否则重开色后会永久降级 FCS 并漏掉冒号。
        if (!needsDigitColor(view)) {
            GRADIENT_MISSES.remove(view);
            GRADIENT_UNRELIABLE.remove(view);
            return;
        }
        if (isGradientSpanAlive(view)) {
            GRADIENT_MISSES.remove(view);
            GRADIENT_UNRELIABLE.remove(view);
            return;
        }
        // 未布局 / 不可见时纹理宽度为 0，判定不成立（此时也不可能有可见的渐变效果）。
        if (view.getWidth() <= 0 || !view.isShown()) {
            return;
        }
        Integer prev = GRADIENT_MISSES.get(view);
        int misses = (prev == null ? 0 : prev) + 1;
        GRADIENT_MISSES.put(view, misses);
        if (misses >= 5) {
            GRADIENT_UNRELIABLE.add(view);
            if (BuildConfig.DEBUG && LOGGED_CANDIDATES.add("GRADMISS|" + view.getClass().getName())) {
                XposedBridge.log(LOG_PREFIX + "GRADIENT-MISS: degrade to FCS, cls=" + view.getClass().getName());
            }
        }
    }

    /** 当前文本上是否还挂着渐变 span（setText 之后判定，用来发现 span 被吞）。 */
    private static boolean isGradientSpanAlive(TextView view) {
        CharSequence cur = view.getText();
        return cur instanceof Spanned
                && ((Spanned) cur).getSpans(0, cur.length(), GradientTextSpan.class).length > 0;
    }

    /**
     * 逐字符 FCS 插值：自定义 CharacterStyle 被 ROM 吞掉时的退化渐变。
     *
     * <p>HyperOS 3 实测（用户日志 2026-11-01）：gradientOn=true 时 69 次写入里有 43 次
     * grad=0，即自定义 GradientTextSpan 在视图自己的 setText 重建文本时丢掉；
     * 而同一次写入里的 ForegroundColorSpan 100% 存活（fcs=1）。
     * 因此退化方案用 FCS 按字符插值：视觉上是分段渐变，但颜色一定出现。</p>
     */
    private static int[] applyGradientAsForeground(SpannableStringBuilder sb, TextView view,
                                                  int colorStart, int colorEnd) {
        int[] colors = digitColors(view);
        int start = (colorStart > 0 && colorStart < sb.length()) ? colorStart : 0;
        int len = sb.length();
        while (len > start && isZeroWidth(sb.charAt(len - 1))) {
            len--;
        }
        if (colorEnd > start && colorEnd < len) {
            len = colorEnd;
        }
        if (len <= start) {
            return NO_STARTS;
        }
        int systemTextColor = view.getCurrentTextColor();
        // U-20261118：FCS 退化渐变同样按浅色副键解析端点，避免 ColorOS StatClock
        // 走 FCS 时只用常规键，浅色预设看起来「不生效、和预设不一样」。
        int rawStart = gradientRawStart(colors, systemTextColor, view);
        int rawEnd = gradientRawEnd(colors, systemTextColor, view);
        int c0 = gradientEdgeColor(rawStart, systemTextColor);
        int c1 = gradientEdgeColor(rawEnd, systemTextColor);
        // t6：四色标插值（中间色标 AUTO 时回落 start→end 两色插值，与 shader 路径一致）。
        int[] stops = gradientStops(c0, c1, systemTextColor, view);
        int[] starts = new int[len - start];
        int n = 0;
        for (int i = start; i < len; i++) {
            int slot = ClockSecondsConfig.slotOfChar(sb, i, start, len);
            // vc793 M17: keep explicit "follow system" slots out of FCS gradient interpolation.
            if (slot >= 0 && slot < colors.length
                    && colors[slot] == ClockSecondsConfig.DIGIT_COLOR_FOLLOW) {
                continue;
            }
            if (slot < 0) {
                char ch = sb.charAt(i);
                if (ch == ':' || ch == '：') {
                    // FCS 逐字符插值会把冒号切成独立 run，冒号被画在基线上（比整串低约 0.11em）。
                    // 补与逐位上色一致的冒号光学抬升，避免小米 HyperOS 上「冒号下移」。
                    sb.setSpan(new ColonLiftSpan(), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                continue;   // 冒号等非数字位不参与，保持与渐变的取色范围一致
            }
            float t = (len - start) <= 1 ? 0f
                    : ((float) (i - start) / (float) (len - start - 1));
            int col = sampleStopColor(stops, t);
            ForegroundColorSpan[] old = sb.getSpans(i, i + 1, ForegroundColorSpan.class);
            for (ForegroundColorSpan s : old) {
                sb.removeSpan(s);
            }
            sb.setSpan(new ForegroundColorSpan(col), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            starts[n++] = i;
        }
        if (n == 0) {
            return NO_STARTS;
        }
        int[] result = new int[n];
        System.arraycopy(starts, 0, result, 0, n);
        return result;
    }

    private static int lerpColor(int from, int to, float t) {
        int a = (int) (Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * t);
        int r = (int) (Color.red(from) + (Color.red(to) - Color.red(from)) * t);
        int g = (int) (Color.green(from) + (Color.green(to) - Color.green(from)) * t);
        int b = (int) (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t);
        return Color.argb(a, r, g, b);
    }

    /**
     * 沿四色标采样 t∈[0,1] 处的颜色（t6，FCS 逐字符退化路径用）：
     * [0,1/3] 区间 start→stop2、[1/3,2/3] stop2→stop3、[2/3,1] stop3→end 分段线性插值。
     */
    private static int sampleStopColor(int[] stops, float t) {
        if (stops == null || stops.length < 2) {
            return t < 0.5f ? (stops != null && stops.length > 0 ? stops[0] : 0xFFEAE6F8)
                    : (stops != null && stops.length > 1 ? stops[1] : 0xFF7C5CE0);
        }
        if (stops.length == 2) {
            return lerpColor(stops[0], stops[1], t);
        }
        t = Math.max(0f, Math.min(1f, t));
        float scaled = t * (stops.length - 1);
        int seg = Math.min((int) scaled, stops.length - 2);
        float local = scaled - seg;
        return lerpColor(stops[seg], stops[seg + 1], local);
    }

    /** 渐变端点颜色：「跟随系统」的端点用系统文字色，并按底色压暗（与逐位上色同规则）。 */
    private static int gradientEdgeColor(int color, int systemTextColor) {
        int base = color == ClockSecondsConfig.DIGIT_COLOR_FOLLOW ? systemTextColor : color;
        return adaptColorForBackground(base, systemTextColor);
    }

    /** 读取六位颜色缓存（首次或广播变更后读取，避免每秒 6 次 binder）。 */
    private static int[] digitColors(TextView view) {
        int[] cached = sDigitColors;
        if (cached != null) {
            return cached;
        }
        return reloadDigitColors(view.getContext());
    }

    /** 从 Secure 重读六位颜色并更新缓存。 */
    private static int[] reloadDigitColors(Context ctx) {
        int[] colors;
        try {
            colors = ClockSecondsConfig.getDigitColors(ctx.getContentResolver());
        } catch (Throwable t) {
            colors = new int[ClockSecondsConfig.DIGIT_COUNT];
            for (int i = 0; i < colors.length; i++) {
                colors[i] = ClockSecondsConfig.DIGIT_COLOR_FOLLOW;
            }
            colors[0] = HOUR_COLOR_FALLBACK;
        }
        try {
            // 渐变开关与端点色同批读取：每秒渲染路径里只读缓存字段，不再打 binder。
            sGradientOn = ClockSecondsConfig.isGradientEnabled(ctx.getContentResolver());
            sClockBoldOn = ClockSecondsConfig.isClockBoldEnabled(ctx.getContentResolver());
            sGradientStart = ClockSecondsConfig.getGradientStartColor(ctx.getContentResolver());
            sGradientEnd = ClockSecondsConfig.getGradientEndColor(ctx.getContentResolver());
            sGradientDir = ClockSecondsConfig.getGradientDirection(ctx.getContentResolver());
            // 通知栏时钟开关同样缓存：面板每次 setText 都要判断，不能在那里打 binder。
            sQsClockOn = ClockSecondsConfig.isQsClockEnabled(ctx.getContentResolver());
            sStatusIconGradientOn = ClockSecondsConfig.isStatusIconGradientEnabled(ctx.getContentResolver());
            if (sStatusIconGradientOn) startStatusIconTicker(); else stopStatusIconTicker();
            // vc373：小时颜色总开关同批缓存，掉色判定用（渲染路径零 binder）。
            sHourColorOn = ClockSecondsConfig.isHourColorEnabled(ctx.getContentResolver());
            // vc803: after a process restart the default sHourColorOn=true may have left
            // spans; whenever reload sees color off, clear every known QS/status clock.
            if (!sHourColorOn) stripKnownClockColors();
            // vc766：数字字形模式同批缓存，状态栏/面板时钟共用。
            sFontFeatureMode = ClockSecondsConfig.getFontFeatureMode(ctx.getContentResolver());
            // 明暗自适应（issue #11）：开关与浅色副键同批读取，渲染路径零 binder。
            sAdaptiveColor = ClockSecondsConfig.isAdaptiveColorEnabled(ctx.getContentResolver());
            Integer[] light = new Integer[ClockSecondsConfig.DIGIT_COUNT];
            for (int i = 0; i < light.length; i++) {
                light[i] = ClockSecondsConfig.getDigitLightColor(ctx.getContentResolver(), i);
            }
            sDigitLightColors = light;
            sGradStartLight = ClockSecondsConfig.getGradientLightColor(ctx.getContentResolver(), true);
            sGradEndLight = ClockSecondsConfig.getGradientLightColor(ctx.getContentResolver(), false);
        sLightPaletteUsed = ClockSecondsConfig.isLightPaletteUsed(ctx.getContentResolver());
            // t36②：渐变回 2 色，中间色标（GRADIENT_STOP_2/3）不再读取与缓存。
        } catch (Throwable ignored) {
            // 读取失败保持上一次值，不影响上色。
        }
        sDigitColors = colors;
        // vc476: 颜色/预设配置变更 → 强制下一轮图标行重绘（静态电池 View 不会自己重绘）；
        // 120ms 后触发一次采集，签名未变也照常 invalidate + requestLayout。
        sStatusIconForceRepaint = true;
        scheduleStatusIconRefresh(120L);
        // 后缀配置（周几 / 时段）与颜色同批失效：下次渲染时按需重读，避免渲染路径打 binder。
        sMarkLoaded = false;
        return colors;
    }

    // ==================================================================
    // 时间前后缀（时段 / 周几 / 年月日 / 自定义）：周六 10:23:45
    // ==================================================================

    /** 从 Secure 重读时间前后缀配置（只在首次使用与收到 SET_MARK 广播后调用）。 */
    private static void loadMarkConfig(Context ctx) {
        try {
            android.content.ContentResolver cr = ctx.getContentResolver();
            sMarkMode = ClockSecondsConfig.getMarkMode(cr);
            ClockSecondsConfig.migrateMarkSlots(cr);
            sMarkPrefixMode = ClockSecondsConfig.getMarkPrefixMode(cr);
            sMarkSuffixMode = ClockSecondsConfig.getMarkSuffixMode(cr);
            // vc796: clear ghost old-migration period suffix when user is on another content mode.
            if (sMarkPrefixMode == ClockSecondsConfig.MARK_SLOT_NONE
                    && sMarkSuffixMode == ClockSecondsConfig.MARK_MODE_PERIOD
                    && sMarkMode != ClockSecondsConfig.MARK_MODE_PERIOD) {
                sMarkSuffixMode = ClockSecondsConfig.MARK_SLOT_NONE;
                ClockSecondsConfig.setMarkSuffixMode(cr, ClockSecondsConfig.MARK_SLOT_NONE);
            }
            if (BuildConfig.ENABLE_DIAGNOSTICS) {
                XposedBridge.log(LOG_PREFIX + "SIC-MARK-SLOTS pre=" + sMarkPrefixMode
                        + " suf=" + sMarkSuffixMode);
            }
            sMarkPeriods = ClockSecondsConfig.splitMarkPeriods(
                    ClockSecondsConfig.getMarkPeriodsCsv(cr));
            sMarkOn = ClockSecondsConfig.isMarkEnabled(cr);
            sMarkLayout = ClockSecondsConfig.getMarkLayout(cr);
            sMarkPosition = ClockSecondsConfig.getMarkPosition(cr);
            sMarkPercent = ClockSecondsConfig.getMarkSizePercent(cr);
            sMarkCustom = ClockSecondsConfig.getMarkCustomText(cr);
            sMarkCustomBefore = ClockSecondsConfig.getMarkCustomTextBefore(cr);
            sMarkColor = ClockSecondsConfig.isMarkColorEnabled(cr);
            sMarkHideWhenSecondsOff = ClockSecondsConfig.isMarkHiddenWhenSecondsOff(cr);
        } catch (Throwable ignored) {
            // 读不到就保持上一次的值（首次失败则维持关闭 + 兜底文案），不影响时钟本身。
        }
        sMarkLoaded = true;
    }

    /**
     * 当前时间前后缀文字（不含空格）；关闭或取不到文案时返回空串。
     *
     * <p>周几直接用系统按当前语言给出的短名 —— {@link DateFormatSymbols#getShortWeekdays()}
     * 的数组下标正好是 {@link Calendar#DAY_OF_WEEK}（1=周日 … 7=周六），所以这个模式不需要
     * 设置页推文案；7 档时段是自定义措辞，必须由设置页按当前语言推过来（见 {@link #loadMarkConfig}）；
     * 年月日按当前语言格式化；自定义文字由设置页清洗后推送。</p>
     */
    /** 诊断用：返回后缀槽位的文案。 */
    private static String markText(Context ctx) {
        if (!sMarkLoaded) loadMarkConfig(ctx);
        return markLabelForMode(sMarkSuffixMode, false);
    }

    /** vc712: 按槽位取文案；自定义前缀 / 后缀各用各的。 */
    private static String markLabelForMode(int mode, boolean forPrefix) {
        if (mode < ClockSecondsConfig.MARK_MODE_WEEKDAY
                || mode >= ClockSecondsConfig.MARK_MODE_COUNT) {
            return "";
        }
        String label = "";
        if (mode == ClockSecondsConfig.MARK_MODE_CUSTOM) {
            label = forPrefix ? sMarkCustomBefore : sMarkCustom;
        } else if (mode == ClockSecondsConfig.MARK_MODE_WEEKDAY) {
            try {
                String[] names = new DateFormatSymbols().getShortWeekdays();
                int dow = Calendar.getInstance().get(Calendar.DAY_OF_WEEK);
                if (dow >= 0 && dow < names.length) label = names[dow] == null ? "" : names[dow];
            } catch (Throwable ignored) { }
        } else if (mode == ClockSecondsConfig.MARK_MODE_DATE) {
            Calendar cal = Calendar.getInstance();
            int dayKey = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR);
            if (dayKey != sMarkDateKey || sMarkDateText.isEmpty()) {
                sMarkDateText = ClockSecondsConfig.formatMarkDate(cal.getTime());
                sMarkDateKey = dayKey;
            }
            label = "0";
        } else if (mode == ClockSecondsConfig.MARK_MODE_LUNAR) {
            Calendar cal = Calendar.getInstance();
            int dayKey = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR);
            if (dayKey != sMarkLunarKey || sMarkLunarText.isEmpty()) {
                try {
                    android.icu.util.ChineseCalendar lunar = new android.icu.util.ChineseCalendar();
                    lunar.setTimeInMillis(cal.getTimeInMillis());
                    sMarkLunarText = LunarMarkText.format(
                            lunar.get(android.icu.util.ChineseCalendar.MONTH) + 1,
                            lunar.get(android.icu.util.ChineseCalendar.DAY_OF_MONTH),
                            lunar.get(android.icu.util.ChineseCalendar.IS_LEAP_MONTH) != 0);
                } catch (Throwable ignored) {
                    sMarkLunarText = "";
                }
                sMarkLunarKey = dayKey;
            }
            label = sMarkLunarText;
        } else {
            int idx = ClockSecondsConfig.periodIndexForHour(
                    Calendar.getInstance().get(Calendar.HOUR_OF_DAY));
            String[] periods = sMarkPeriods;
            if (periods != null && idx >= 0 && idx < periods.length && periods[idx] != null) {
                label = periods[idx];
            }
        }
        // L10's custom-text cleaner filters digits and ':' (valid for user text), but the
        // date mode deliberately uses a literal "0" placeholder for StackedDateSpan.
        if (mode == ClockSecondsConfig.MARK_MODE_CUSTOM) {
            return ClockSecondsConfig.normalizeMarkCustomText(label);
        }
        return label == null ? "" : label.trim();
    }

    /** 给右贴模式的零绘制 Span 计算宽度（按槽位余量）；布局未完成或异常时退回 0。 */
    private static void applySuffixGap(TextView view, SpannableStringBuilder sb,
            int gapStart, int markStart) {
        if (view == null || sb == null || gapStart < 0 || markStart <= gapStart + 1) {
            return;
        }
        SuffixGapSpan[] spans = sb.getSpans(gapStart, gapStart + 1, SuffixGapSpan.class);
        if (spans == null || spans.length == 0) {
            return;
        }
        try {
            int slot = view.getWidth()
                    - view.getCompoundPaddingLeft() - view.getCompoundPaddingRight();
            if (slot <= 0) {
                spans[0].setWidth(0);
                return;
            }
            String timePart = sb.subSequence(0, gapStart).toString();
            float timeW = view.getPaint().measureText(timePart);
            String suffixPart = sb.subSequence(markStart, sb.length()).toString()
                    .replace("\u200B", "");
            float suffixW = view.getPaint().measureText(suffixPart)
                    * markScaleFor(view, sb, markStart, sb.length());
            float density = view.getResources().getDisplayMetrics().density;
            spans[0].setWidth(SuffixGapSpan.computeGap(
                    slot, timeW, suffixW, 2f * density));
        } catch (Throwable ignored) {
            spans[0].setWidth(0);
        }
    }

    /**
     * vc596: 附加文字的实际缩放 = 滑块百分比 × 槽位余量自适应。
     *
     * <p>ColorOS 状态栏时钟槽位固定，长前缀（如「2026/12/5」）在正常字号下会把秒的末位裁掉。
     * 这里按槽位余量只缩附加文字，时间本身保持原字号，秒永远完整；整串宽度用
     * {@code paint.measureText(整串)} 实测（分段相加会少算约 8%，且不能乘 getTextScaleX()）。</p>
     *
     * @param full 整串文本（前缀 + 时间 + 后缀）
     * @param from 附加文字起点
     * @param to   附加文字终点（不含末尾零宽空格）
     */
    private static float markScaleFor(TextView view, CharSequence full, int from, int to) {
        float base = sMarkPercent / 100f;
        if (view == null || full == null) {
            return base;
        }
        int start = Math.max(0, Math.min(from, full.length()));
        int end = Math.max(start, Math.min(to, full.length()));
        if (end <= start) {
            return base;
        }
        float labelW;
        try {
            labelW = view.getPaint().measureText(full.subSequence(start, end).toString());
        } catch (Throwable ignored) {
            return base;
        }
        return markScaleForWidth(view, full, labelW);
    }

    /**
     * vc600: 用「附加文字总宽度」算缩放——前后都有时两段文案共用同一个缩放，
     * 不会出现前面缩、后面不缩。
     */
    private static float markScaleForWidth(TextView view, CharSequence full, float labelW) {
        float base = sMarkPercent / 100f;
        if (view == null || full == null || labelW <= 0f) {
            return base;
        }
        try {
            // vc599: wrap_content 的时钟（如 NX741J 的 AOSP Clock）宽度就等于当前内容宽度，
            // 拿它当槽位会把任何字号变化都压回去（真机实测要求 140%、实际只画到 19px，
            // 用户反馈「调不了大小」）。这类时钟交给布局自己撑开，不按视图宽度压缩。
            android.view.ViewGroup.LayoutParams lp = view.getLayoutParams();
            if (lp != null && lp.width == android.view.ViewGroup.LayoutParams.WRAP_CONTENT) {
                return base;
            }
            int slot = view.getWidth()
                    - view.getCompoundPaddingLeft() - view.getCompoundPaddingRight();
            if (slot <= 0) {
                // 还没布局（宽度 0）：按用户百分比先画，别用 minWidth 猜槽位。
                return base;
            }
            try {
                android.graphics.Rect vis = new android.graphics.Rect();
                if (view.getLocalVisibleRect(vis) && vis.width() > 0) {
                    slot = Math.min(slot, vis.width());
                }
            } catch (Throwable ignored) {
                // 拿不到可见区就继续用视图宽度
            }
            if (slot <= 0) {
                return base;
            }
            float fullW = view.getPaint().measureText(full.toString());
            float safety = 2f * view.getResources().getDisplayMetrics().density;
            float available = slot - safety;
            if (available <= 0f) {
                return base;
            }
            float scaledFull = fullW - labelW * (1f - base);
            if (scaledFull <= available) {
                return base;
            }
            return Math.max(0.30f, base - (scaledFull - available) / labelW);
        } catch (Throwable ignored) {
            return base;
        }
    }

    /**
     * 给附加文字上样式（vc596）：字号按滑块百分比 × 状态栏时间实际字号换算，槽位不够时
     * 只缩附加文字、时间字号不动；小于 100% 时颜色弱化到系统文字色的 70% 不透明度。
     *
     * @param markStart 附加文字起点；{@code < 0} 表示没有附加文字。
     * @param markEnd   附加文字终点（不含末尾零宽空格）。
     */
    private static void styleMark(SpannableStringBuilder sb, TextView view,
            int markStart, int markEnd) {
        if (markStart < 0) {
            return;
        }
        styleMarkRanges(sb, view, new int[]{markStart},
                new int[]{markEnd > markStart ? markEnd : sb.length()});
    }

    /**
     * vc600: 给一组附加文字区间上样式（字号 / 颜色 / 淡化）。
     *
     * <p>「前后都有」时是两段，必须共用同一个缩放（按两段总宽度算槽位余量），
     * 否则前面被压缩、后面不缩，看起来像两套字号。</p>
     */
    /**
     * vc602: 两行日期是 ReplacementSpan，GradientTextSpan / ForegroundColorSpan 这类
     * CharacterStyle 不会进入它自己的 draw()，必须直接给一个实色。
     */
    private static int markSolidColor(TextView view) {
        int sys = view.getCurrentTextColor();
        int[] colors = digitColors(view);
        if (colors != null) {
            for (int c : colors) {
                if (c != 0 && c != ClockSecondsConfig.DIGIT_COLOR_FOLLOW) {
                    return adaptColorForBackground(c, sys);
                }
            }
        }
        if (sGradientOn) {
            int[] raw = new int[]{gradientRawStart(colors, sys, view),
                    gradientRawEnd(colors, sys, view)};
            for (int c : raw) {
                if (c != 0 && c != ClockSecondsConfig.DIGIT_COLOR_FOLLOW) {
                    return adaptColorForBackground(c, sys);
                }
            }
        }
        return sys;
    }

    private static void styleMarkRanges(SpannableStringBuilder sb, TextView view,
            int[] starts, int[] ends) {
        if (sb == null || view == null || starts == null || ends == null) {
            return;
        }
        int count = Math.min(starts.length, ends.length);
        int[] from = new int[count];
        int[] to = new int[count];
        int n = 0;
        float labelW = 0f;
        for (int i = 0; i < count; i++) {
            int a = Math.max(0, Math.min(starts[i], sb.length()));
            int b = Math.max(a, Math.min(ends[i], sb.length()));
            while (b > a && isZeroWidth(sb.charAt(b - 1))) {
                b--;
            }
            if (b <= a) {
                continue;
            }
            from[n] = a;
            to[n] = b;
            n++;
            try {
                labelW += view.getPaint().measureText(sb.subSequence(a, b).toString());
            } catch (Throwable ignored) {
                // 量不到就只是少了这一段的宽度
            }
        }
        if (n == 0) {
            return;
        }
        // vc601: 两行日期实际只占单行文字约一半宽，缩放不该按原始单行长度算。
        // vc716: 日期用单字符占位 + 两行 Span 绘制，避免 TextView 按完整日期测量宽度。
        boolean stackedDate = sMarkPrefixMode == ClockSecondsConfig.MARK_MODE_DATE
                || sMarkSuffixMode == ClockSecondsConfig.MARK_MODE_DATE;
        if (stackedDate) {
            labelW *= 0.55f;
        }
        float scale = markScaleForWidth(view, sb, labelW);
        // vc604: 关闭前后缀颜色时不再用 70% 黑色淡化，完全跟随系统文字色，
        // 系统按背景自适应黑白，前后缀必须和时间同一套颜色。
        int stackedColor = stackedDate && sMarkColor ? markSolidColor(view) : 0;
        int stackedGradStart = 0;
        int stackedGradEnd = 0;
        if (stackedDate && sMarkColor && sGradientOn) {
            int sys = view.getCurrentTextColor();
            int[] colors = digitColors(view);
            stackedGradStart = gradientEdgeColor(gradientRawStart(colors, sys, view), sys);
            stackedGradEnd = gradientEdgeColor(gradientRawEnd(colors, sys, view), sys);
        }
        float timePx = view.getTextSize();
        for (int i = 0; i < n; i++) {
            int a = from[i];
            int b = to[i];
            if (timePx > 0f) {
                int applied = Math.round(Math.max(1f, timePx * scale));
                String raw = sb.subSequence(a, b).toString();
                String dateRaw = "0".equals(raw.trim()) ? sMarkDateText : raw;
                int slash = stackedDate ? dateRaw.indexOf('/') : -1;
                if (slash > 0 && slash + 1 < dateRaw.length()) {
                    sb.setSpan(new StackedDateSpan(dateRaw.substring(0, slash),
                                    dateRaw.substring(slash + 1), applied, stackedColor,
                                    stackedGradStart, stackedGradEnd),
                            a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                } else {
                    sb.setSpan(new android.text.style.AbsoluteSizeSpan(applied, false),
                            a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
            if (sMarkColor) {
                applyMarkColor(sb, view, a, b);
            }
        }
        // vc794 L2: one diagnostic record per rebuild, not per prefix/suffix span.
        if (timePx > 0f) {
            recordMarkDiag(timePx, Math.round(Math.max(1f, timePx * scale)), scale);
        }
    }

    /** vc600: 记录最近一次真正写进 Span 的字号（运行诊断据此判断生效与否）。 */
    private static void recordMarkDiag(float timePx, int appliedPx, float scale) {
        sMarkDiagPercent = sMarkPercent;
        sMarkDiagClockPx = Math.round(timePx);
        sMarkDiagMarkPx = appliedPx;
        sMarkDiagFit = scale + 0.001f < sMarkPercent / 100f;
        sMarkDiagAt = System.currentTimeMillis();
    }

    /**
     * 前后缀颜色：渐变时间整排一起渐变；单色时间取时间上色的颜色。
     * 关闭时保持系统色（较小档仍 70% 淡化）。
     */
    private static void applyMarkColor(SpannableStringBuilder sb, TextView view,
            int markStart, int markEnd) {
        try {
            // vc793 M17: when the overall colour switch is off, mark text returns to system
            // colour; remove stale spans left from an earlier frame/theme.
            if (!hourColorEnabled(view)) {
                for (ForegroundColorSpan stale : sb.getSpans(markStart, markEnd,
                        ForegroundColorSpan.class)) {
                    sb.removeSpan(stale);
                }
                return;
            }
            if (sGradientOn) {
                // 0..-1 = 整串（前缀 + 时间 + 后缀）共用一条色带。
                applyGradient(sb, view, digitColors(view), 0f, 0, -1);
                return;
            }
            int color = view.getCurrentTextColor();
            int[] colors = digitColors(view);
            if (colors != null) {
                for (int c : colors) {
                    if (c != ClockSecondsConfig.DIGIT_COLOR_FOLLOW) {
                        color = adaptColorForBackground(c, color);
                        break;
                    }
                }
            }
            sb.setSpan(new ForegroundColorSpan(color), markStart, markEnd,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        } catch (Throwable ignored) {
            // 上色失败退回系统色，不影响布局
        }
    }

    /** 目标文本所有已配置颜色的位是否仍带着前景色 Span（掉色判定用）。 */
    // ===== vc373：掉色事件记录（快照诊断抓不到沉浸全屏/锁屏/下拉面板等瞬时场景）=====
    /**
     * 当前是否需要我们维护颜色。全 FOLLOW（用户没设色）的机器返回 false，
     * 这样红米诊断里 expectedDigitColors 全 0 的情况不会被误报成掉色。
     */
    private static boolean needsDigitColor(TextView view) {
        try {
            if (view == null || !sHourColorOn || !hourColorEnabled(view)) {
                return false;
            }
            if (sGradientOn) {
                return true;
            }
            int[] colors = digitColors(view);
            int sys = view.getCurrentTextColor();
            for (int slot = 0; slot < colors.length; slot++) {
                if (effectiveSlotColor(slot, colors[slot], sys, view)
                        != ClockSecondsConfig.DIGIT_COLOR_FOLLOW) {
                    return true;
                }
            }
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 缓存口径的诊断开关（视图尚未缓存时用，避免误报）。 */
    private static boolean needsColorCached() {
        if (!sHourColorOn) {
            return false;
        }
        if (sGradientOn) {
            return true;
        }
        int[] colors = sDigitColors;
        if (colors == null) {
            return false;
        }
        for (int c : colors) {
            if (c != ClockSecondsConfig.DIGIT_COLOR_FOLLOW) {
                return true;
            }
        }
        return false;
    }

    /** 当前文本数字位是否还带着颜色：渐变优先看 GradientTextSpan，否则逐数字看 FCS。 */
    private static boolean colorSpansAlive(CharSequence cur) {
        if (!(cur instanceof Spanned)) {
            return false;
        }
        Spanned sp = (Spanned) cur;
        if (sGradientOn && sp.getSpans(0, sp.length(), GradientTextSpan.class).length > 0) {
            return true;
        }
        int digits = 0;
        for (int i = 0; i < sp.length(); i++) {
            if (Character.isDigit(sp.charAt(i))) {
                digits++;
                if (sp.getSpans(i, i + 1, ForegroundColorSpan.class).length == 0) {
                    return false;
                }
            }
        }
        return digits > 0;
    }

    /** 掉色瞬间的场景标记：用视图状态 + 锁屏 / 面板 / 深浅模式区分瞬时掉色。 */
    private static org.json.JSONObject lossScene(TextView view) {
        org.json.JSONObject o = new org.json.JSONObject();
        try {
            o.put("at", System.currentTimeMillis());
            o.put("key", clockKey(view));
            o.put("label", clockLabel(view));
            o.put("text", String.valueOf(view.getText()));
            o.put("viewTextColor", view.getCurrentTextColor());
            o.put("viewAlpha", view.getAlpha());
            o.put("visibility", view.getVisibility());
            o.put("attached", view.isAttachedToWindow());
            o.put("barLive", isLiveStatusBarClock(view));
            o.put("qs", isQsClock(view));
            o.put("gradient", sGradientOn);
            if (view.getContext() != null && view.getContext().getContentResolver() != null) {
                o.put("sysLight", Settings.Secure.getInt(
                        view.getContext().getContentResolver(), "ui_night_mode", 0) == 1);
            }
            try {
                android.app.KeyguardManager km = (android.app.KeyguardManager)
                        view.getContext().getSystemService(Context.KEYGUARD_SERVICE);
                o.put("keyguard", km != null && km.isKeyguardLocked());
            } catch (Throwable ignored) {
            }
            try {
                if (Build.VERSION.SDK_INT >= 30) {
                    android.view.WindowInsets insets = view.getRootWindowInsets();
                    o.put("imeVisible", insets != null
                            && insets.isVisible(android.view.WindowInsets.Type.ime()));
                }
            } catch (Throwable ignored) {
            }
            o.put("expected", java.util.Arrays.toString(digitColors(view)));
        } catch (Throwable ignored) {
        }
        return o;
    }

    /** 记录一次「应当有色却没色」。计数常驻；明细只在测试包写入环形缓冲。 */
    private static void noteColorLost(TextView view, String source) {
        try {
            if (!needsDigitColor(view) || colorSpansAlive(view.getText())) {
                return;
            }
            // vc381：只统计「真实可见的时间视图」掉色。
            // 之前把纯日期行（11月21日 周六）、alpha=0 的展开动画帧、隐藏 QS 缓存都算成掉色，
            // 导致 Redmi 诊断出现 129 次丢失但可见时钟其实都有渐变 span 的假象。
            if (view == null || !view.isShown() || view.getAlpha() <= 0.01f
                    || isInsideKeyguard(view)) {
                return;
            }
            if (!looksLikeClockTextForView(view)) {
                return;
            }
            long now = System.currentTimeMillis();
            Long prev = LOSS_AT.get(view);
            if (prev != null && now - prev < LOSS_EVENT_MIN_GAP_MS) {
                return;
            }
            LOSS_AT.put(view, now);
            LOSS_PENDING.put(view, now);
            if (BuildConfig.ENABLE_DIAGNOSTICS) {
                XposedBridge.log(LOG_PREFIX + "SIC-CLOCK-LOST source=" + source
                        + " id=" + System.identityHashCode(view)
                        + " text=" + view.getText() + " at=" + now);
            }
            synchronized (LOSS_LOCK) {
                sLossCount++;
                sLastLossAt = now;
                sLastLossKey = clockKey(view);
                sLastLossText = String.valueOf(view.getText());
                if (!BuildConfig.ENABLE_DIAGNOSTICS) {
                    return;
                }
                org.json.JSONObject ev = lossScene(view);
                ev.put("kind", "lost");
                ev.put("source", source);
                LOSS_EVENTS.addLast(ev);
                while (LOSS_EVENTS.size() > LOSS_EVENTS_MAX) {
                    LOSS_EVENTS.removeFirst();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** 颜色存活：只有此前记过掉色的视图才记一次恢复，避免稳态每帧计数。 */
    private static void noteColorAlive(TextView view) {
        try {
            if (view == null || LOSS_PENDING.isEmpty()) {
                return;
            }
            Long lostAt = LOSS_PENDING.remove(view);
            if (lostAt == null) {
                return;
            }
            long now = System.currentTimeMillis();
            long gapMs = now - lostAt;
            if (BuildConfig.ENABLE_DIAGNOSTICS) {
                XposedBridge.log(LOG_PREFIX + "SIC-CLOCK-ALIVE id="
                        + System.identityHashCode(view) + " gapMs=" + gapMs
                        + " text=" + view.getText());
            }
            synchronized (LOSS_LOCK) {
                sRecoverCount++;
                if (gapMs <= 200L) sSelfHealed++; else sTrueLosses++;
                if (gapMs > sMaxLossGapMs) sMaxLossGapMs = gapMs;
                sLastRecoverAt = now;
                if (!BuildConfig.ENABLE_DIAGNOSTICS) {
                    return;
                }
                org.json.JSONObject ev = new org.json.JSONObject();
                ev.put("kind", "recovered");
                ev.put("at", now);
                ev.put("key", clockKey(view));
                ev.put("gapMs", now - lostAt);
                LOSS_EVENTS.addLast(ev);
                while (LOSS_EVENTS.size() > LOSS_EVENTS_MAX) {
                    LOSS_EVENTS.removeFirst();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** 诊断输出：掉色 / 恢复计数常驻，明细只在测试包（ENABLE_DIAGNOSTICS）里给。 */
    private static org.json.JSONObject colorLossJson() {
        org.json.JSONObject o = new org.json.JSONObject();
        try {
            o.put("hourColorOn", sHourColorOn);
            o.put("gradientOn", sGradientOn);
            o.put("needsColor", needsColorCached());
            synchronized (LOSS_LOCK) {
                long nowCheck = System.currentTimeMillis();
                int unresolved = 0;
                for (Long at : LOSS_PENDING.values()) {
                    if (at != null && nowCheck - at > 1000L) unresolved++;
                }
                sUnresolvedLosses = unresolved;
                o.put("losses", sLossCount);
                o.put("recovers", sRecoverCount);
                o.put("selfHealed", sSelfHealed);
                o.put("trueLosses", sTrueLosses);
                o.put("unresolvedLosses", sUnresolvedLosses);
                o.put("maxLossGapMs", sMaxLossGapMs);
                if (sTrueLosses > 0 || unresolved > 0) {
                    o.put("verdict", "has-real-loss");
                    o.put("hint", "存在真实掉色（超过 200ms 未自愈）");
                } else {
                    o.put("verdict", "self-healed");
                    o.put("hint", "系统重写文本后已立即补回颜色，视觉无掉色");
                }
                o.put("lastLossAt", sLastLossAt);
                o.put("lastRecoverAt", sLastRecoverAt);
                o.put("lastLossKey", sLastLossKey);
                o.put("lastLossText", sLastLossText);
                if (BuildConfig.ENABLE_DIAGNOSTICS) {
                    org.json.JSONArray arr = new org.json.JSONArray();
                    for (org.json.JSONObject ev : LOSS_EVENTS) {
                        arr.put(ev);
                    }
                    o.put("events", arr);
                }
            }
        } catch (Throwable ignored) {
        }
        return o;
    }

    private static boolean hasAllColorSpans(Spanned sp, int[] starts) {
        // 渐变模式没有逐位 ForegroundColorSpan：整串只要还带着我们的 GradientTextSpan，
        // 就说明颜色存活，属于稳态，无需重写（否则会退化成每秒一次无谓 setText）。
        if (sp.getSpans(0, sp.length(), GradientTextSpan.class).length > 0) {
            return true;
        }
        for (int start : starts) {
            if (sp.getSpans(start, start + 1, ForegroundColorSpan.class).length == 0) {
                return false;
            }
        }
        return true;
    }

    /** 上一次已发布的系统文字色（避免每秒都写 Secure）。 */
    private static volatile int sPublishedSysTextColor = Integer.MIN_VALUE;

    /**
     * 按状态栏明暗适配颜色：转发到 {@link ClockSecondsConfig#adaptColorForBackground}，
     * 设置页预览与状态栏共用同一套规则（各写一份必然对不上）。
     */
    private static int adaptColorForBackground(int color, int systemTextColor) {
        return ClockSecondsConfig.adaptColorForBackground(color, systemTextColor);
    }

    /**
     * 把状态栏时钟**当前**的系统文字色记到 Secure，供设置页预览复现同一套配色。
     * 只在颜色变化时才写（换壁纸/换深浅色时各写一次），每秒调用也只是读一个静态字段。
     */
    private static void publishSystemTextColor(TextView view) {
        try {
            final int c = view.getCurrentTextColor();
            if (c == sPublishedSysTextColor) {
                return;
            }
            sPublishedSysTextColor = c;
            ClockSecondsConfig.setSystemTextColor(view.getContext().getContentResolver(), c);
        } catch (Throwable ignored) {
        }
    }

    /** 颜色总开关（默认启用）；读取失败按启用处理，保持原有观感。 */
    private static boolean hourColorEnabled(TextView view) {
        try {
            return ClockSecondsConfig.isHourColorEnabled(view.getContext().getContentResolver());
        } catch (Throwable t) {
            return true;
        }
    }

    /** 关闭显秒后，立即把文本回退为系统原文本，并应用小时十位数红色样式。 */
    private static void writeMinuteOnly(TextView view) {
        publishSystemTextColor(view);
        CharSequence base = BASE_TEXT.get(view);
        if (base == null) {
            base = view.getText();
        }
        if (!looksLikeClockText(base)) {
            return;
        }
        // 统一角色守卫：只有注册表判定可写的状态栏/面板时钟才允许写秒。
        ClockRoleClassifier.Result role = classifyClock(view, base);
        if (role == null || !role.writable
                || !(role.role.isStatusBar() || role.role.isShade())) {
            return;
        }
        int[] builtTimeStart = new int[1];
        int[] builtTimeEnd = new int[1];
        boolean[] builtDateClock = new boolean[1];
        int[] builtMarkStart = new int[1];
        int[] builtMarkEnd = new int[1];
        int[] builtGapStart = new int[1];
        SpannableStringBuilder sb = buildClockText(view, base, false, builtTimeStart, builtTimeEnd,
                builtDateClock, builtMarkStart, builtMarkEnd, builtGapStart);
        final int timeStart = builtTimeStart[0];
        final int timeEnd = builtTimeEnd[0];
        final int markStart = builtMarkStart[0];
        final int markEnd = builtMarkEnd[0];
        applySuffixGap(view, sb, builtGapStart[0], markStart);
        APPLYING_STYLE.set(true);
        try {
            applyDigitColors(sb, view, timeStart, timeEnd);
            if (!builtDateClock[0]) {
                styleMark(sb, view, markStart, markEnd);
            }
        } finally {
            APPLYING_STYLE.set(false);
        }
        WRITING_CLOCK.set(true);
        try {
            view.setText(sb);
        } finally {
            WRITING_CLOCK.set(false);
        }
    }

    /**
     * 对系统原文本应用各数字位的自定义颜色（不显秒时，系统每次更新分钟都会调用）。
     *
     * @return 0 = 无需写入（补色已存活 / 无需上色）；1 = 写了（文本变了，如正常分钟更新）；
     *         2 = 写了且是「真掉色」（文本字符一致但颜色 span 被洗掉了）。
     *         只有 2 才用于续期"兜底守护窗口"，避免分钟跳变被误判成掉色。
     */
    /** vc801: strip only our colour spans when hour colour is off; keep text/bold/mark sizing. */
    private static boolean stripColorSpans(CharSequence text) {
        if (!(text instanceof android.text.Spannable)) return false;
        android.text.Spannable sp = (android.text.Spannable) text;
        ForegroundColorSpan[] fg = sp.getSpans(0, sp.length(), ForegroundColorSpan.class);
        GradientTextSpan[] gd = sp.getSpans(0, sp.length(), GradientTextSpan.class);
        for (ForegroundColorSpan f : fg) sp.removeSpan(f);
        for (GradientTextSpan g : gd) sp.removeSpan(g);
        return fg.length > 0 || gd.length > 0;
    }

    /** vc802: hour-colour off must clear all known clocks including hidden QS instances. */
    private static void stripKnownClockColors() {
        List<TextView> all = new ArrayList<>();
        if (sClockView != null) all.add(sClockView);
        synchronized (QS_CLOCKS) { all.addAll(QS_CLOCKS); }
        for (TextView v : all) {
            if (v == null) continue;
            try {
                if (stripColorSpans(v.getText())) v.invalidate();
            } catch (Throwable ignored) { }
        }
    }

    private static int applyRedToBaseText(TextView view) {
        CharSequence base = BASE_TEXT.get(view);
        if (base == null) {
            base = view.getText();
        }
        if (!looksLikeClockText(base)) {
            return 0;
        }
        // 统一角色守卫：只有注册表判定可写的状态栏/面板时钟才允许补色。
        ClockRoleClassifier.Result role = classifyClock(view, base);
        if (role == null || !role.writable
                || !(role.role.isStatusBar() || role.role.isShade())) {
            return 0;
        }
        // ColorOS 17 模式匹配式重建仍靠 buildClockText 末尾的零宽空格挡住；显秒关时
        // withSeconds=false，base 自带的秒会被 toHourMinute 截掉。
        int[] builtTimeStart = new int[1];
        int[] builtTimeEnd = new int[1];
        boolean[] builtDateClock = new boolean[1];
        int[] builtMarkStart = new int[1];
        int[] builtMarkEnd = new int[1];
        int[] builtGapStart = new int[1];
        SpannableStringBuilder sb = buildClockText(view, base, false, builtTimeStart, builtTimeEnd,
                builtDateClock, builtMarkStart, builtMarkEnd, builtGapStart);
        final int timeStart = builtTimeStart[0];
        final int timeEnd = builtTimeEnd[0];
        final int markStart = builtMarkStart[0];
        final int markEnd = builtMarkEnd[0];
        applySuffixGap(view, sb, builtGapStart[0], markStart);
        APPLYING_STYLE.set(true);
        int[] starts;
        try {
            starts = applyDigitColors(sb, view, timeStart, timeEnd);
        } finally {
            APPLYING_STYLE.set(false);
        }
        if (!builtDateClock[0]) {
            styleMark(sb, view, markStart, markEnd);
        }
        // ⚠️ 不能只用 TextUtils.equals：被洗后的纯文本与目标文本字符相同，会误判为
        // 「已上色」而跳过补救（掉色将永远无法恢复）。必须确认当前文本每一个已配置颜色
        // 的位置真的还带着 span 才跳过；目标无需上色（全部跟随系统/颜色开关关闭）时直接跳过。
        // vc601: 用户没开状态栏显秒时，这条路是前后缀唯一的回补入口。
        // 原来颜色全「跟随系统」时 starts 为空就直接 return，系统每次重写纯文本后
        // 前后缀再也不会写回去 —— 用户看到「用一会就消失、切一个界面就没了」。
        boolean hasMarkText = sMarkOn && (builtMarkStart[0] >= 0
                || sMarkPrefixMode != ClockSecondsConfig.MARK_SLOT_NONE
                || sMarkSuffixMode != ClockSecondsConfig.MARK_SLOT_NONE);
        CharSequence cur = view.getText();
        if (starts.length == 0 && !hasMarkText) {
            // vc801: 小时颜色关闭后，旧 FCS/Gradient span 还留在文本上；不重写文字，直接清掉。
            return stripColorSpans(cur) ? 1 : 0;
        }
        if (starts.length == 0) {
            // 只有前后缀需要维护：文字一致就短路，绝不能每帧 setText（onDraw 死循环）。
            if (cur != null && cur.length() == sb.length()
                    && cur.toString().contentEquals(sb.toString())) {
                return stripColorSpans(cur) ? 1 : 0;
            }
            WRITING_CLOCK.set(true);
            try {
                view.setText(sb);
            } finally {
                WRITING_CLOCK.set(false);
            }
            LAST_WRITTEN.put(view, cur == null ? "" : cur.toString().replace(String.valueOf((char) 0x200B), ""));
            return 1;
        }
        // 已有我们上色的文本（精确匹配含零宽空格）→ 稳态短路、零 setText。
        if (cur instanceof Spanned && cur.length() == sb.length()
                && cur.toString().contentEquals(sb.toString())
                && hasAllColorSpans((Spanned) cur, starts)) {
            noteColorAlive(view);
            LAST_WRITTEN.put(view, cur.toString().replace("\u200B", ""));
            if (BuildConfig.DEBUG) {
                XposedBridge.log(LOG_PREFIX + "MINUTE steady text=[" + cur + "] viewW="
                        + view.getWidth());
            }
            return 0;
        }
        // 需要写入。区分「正常分钟跳变(1)」与「真掉色(2)」：看可见文本是否与我们上次写的一致。
        //  - 可见文本变了 → 分钟跳变，属正常更新，不续期兜底；
        //  - 可见文本没变却没颜色 → 被洗（真掉色），续期兜底。
        String curVisible = cur == null ? "" : cur.toString().replace("\u200B", "");
        String last = LAST_WRITTEN.get(view);
        int code = (last != null && last.equals(curVisible)) ? 2 : 1;
        if (code == 2) {
            noteColorLost(view, "minute");
        }
        WRITING_CLOCK.set(true);
        try {
            view.setText(sb);
        } finally {
            WRITING_CLOCK.set(false);
        }
        LAST_WRITTEN.put(view, curVisible);
        if (BuildConfig.DEBUG) {
            XposedBridge.log(LOG_PREFIX + "PROBE color-applied text=[" + sb + "] strip=" + code
                    + " viewW=" + view.getWidth());
            logSpans(view, "now");
            scheduleSpanDump(view);
        }
        if (isQsClock(view)) {
            rememberQsColorState(view, view.getContext().getContentResolver(), "minute");
        }
        return code;
    }

    /**
     * 仅 DEBUG：抓「直接剥 span」的真凶。PROBE setText 只能看到走 setText 的写入，
     * 若有模块（或系统）绕过 setText 直接 {@code text.removeSpan(...)} 洗掉我们的颜色，
     * 这里 hook {@code SpannableStringBuilder.removeSpan}：移除的是 ForegroundColorSpan
     * 且文本是时钟格式时打印完整调用栈（1s 节流），直接定位是谁干的。
     *
     * <p>过滤链（性能）：参数类型 → thisObject 类型 → 文本正则 → 节流。removeSpan 是
     * 系统热方法，但 ForegroundColorSpan 的移除远没那么高频，正则也只对 FCS 移除求值。</p>
     */
    private static void installSpanTheftProbe() {
        if (!BuildConfig.DEBUG) {
            return;
        }
        try {
            XposedBridge.hookAllMethods(SpannableStringBuilder.class, "removeSpan",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) {
                            try {
                                if (WRITING_CLOCK.get() || APPLYING_STYLE.get()) {
                                    return;   // 我们自己的写入/换 span，跳过
                                }
                                if (!(param.args[0] instanceof ForegroundColorSpan)) {
                                    return;
                                }
                                if (!(param.thisObject instanceof SpannableStringBuilder)) {
                                    return;
                                }
                                String text = param.thisObject.toString();
                                if (!text.matches(".*\\d{1,2}[:：]\\d{2}.*")) {
                                    return;   // 只关心时钟格式文本
                                }
                                long now = SystemClock.uptimeMillis();
                                if (now - sLastSpanTheftLog < 1000L) {
                                    return;   // 1s 节流
                                }
                                sLastSpanTheftLog = now;
                                StackTraceElement[] st = Thread.currentThread().getStackTrace();
                                // 第一遍：折叠框架/hook 自身噪声，突出业务调用方。
                                StringBuilder sb = new StringBuilder(
                                        "SPAN-THEFT: ForegroundColorSpan removed from ["
                                                + text + "] by:");
                                for (StackTraceElement e : st) {
                                    String cn = e.getClassName();
                                    if (cn.startsWith("android.") || cn.startsWith("java.")
                                            || cn.startsWith("de.robv.")
                                            || cn.startsWith("org.lsposed.")
                                            || cn.startsWith("io.github.kelebao.")) {
                                        continue;
                                    }
                                    sb.append("\n    at ").append(cn).append('#')
                                            .append(e.getMethodName());
                                }
                                // 兜底：过滤后一帧不剩（真凶整条链都在框架内部）→ 输出完整栈，
                                // 否则日志只剩一行空头司令，等于没抓。
                                if (sb.indexOf("\n    at ") < 0) {
                                    sb.append(" (all frames filtered, full stack:)");
                                    for (StackTraceElement e : st) {
                                        sb.append("\n    at ").append(e.getClassName())
                                                .append('#').append(e.getMethodName());
                                    }
                                }
                                XposedBridge.log(LOG_PREFIX + sb);
                            } catch (Throwable ignored) {
                                // 探针绝不影响主流程
                            }
                        }
                    });
            XposedBridge.log(LOG_PREFIX + "span-theft probe installed (DEBUG only)");
        } catch (Throwable t) {
            XposedBridge.log(LOG_PREFIX + "span-theft probe install failed: " + t);
        }
    }

    /** 已挂过抓凶探针的时钟视图类（每类只挂一次）。 */
    private static final Set<Class<?>> HOOKED_CLOCK_CLASSES =
            Collections.synchronizedSet(new HashSet<Class<?>>());

    /** 已挂过「掉色重补」生产钩子的时钟视图类（每类只挂一次，含生产版）。 */
    private static final Set<Class<?>> REAPPLY_HOOKED_CLASSES =
            Collections.synchronizedSet(new HashSet<Class<?>>());

    /**
     * 仅 DEBUG：抓凶探针 B（运行时版）——遇到状态栏时钟视图时，hook 它的**真实运行类**的
     * setText（每类一次），before/after 各打一行，看这个覆写方法「吃进什么、吐出什么」。
     *
     * <p>不用 Class.forName 按类名反射：模块加载时厂商时钟类通常还没加载，forName 易失败；
     * 且各家时钟类名不同（Oplus StatClock / 小米 MiuiClock / 三星 uniform…）。运行时取
     * {@code view.getClass()} 通杀所有厂商，且避开 TextView 基类（基类层由 SETTEXT-STRIP
     * 探针覆盖）。与 SETTEXT-STRIP 配合分层定位：before 带色、after 没有 → 剥色在该覆写层
     * （或其 super 内）；before/after 都带色 → 剥色在更上层（PROBE caller 链点名）。</p>
     */
    /** 每个时钟视图运行时类只挂一次：在其 setText(after) 里做「澎湃3 掉色重补」（生产版）。 */
    private static void installClockClassReapplyHook(TextView view) {
        try {
            Class<?> clazz = view.getClass();
            if (clazz == TextView.class) {
                return;
            }
            if (!REAPPLY_HOOKED_CLASSES.add(clazz)) {
                return;
            }
            XposedBridge.hookAllMethods(clazz, "setText", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof TextView)) {
                            return;
                        }
                        if (WRITING_CLOCK.get()) {
                            return;
                        }
                        forceReapplyColors((TextView) param.thisObject);
                    } catch (Throwable ignored) {
                    }
                }
            });
            if (BuildConfig.DEBUG) {
                XposedBridge.log(LOG_PREFIX + "reapply hook installed: " + clazz.getName());
            }
        } catch (Throwable ignored) {
        }
    }

    private static void maybeHookClockViewClass(TextView view) {
        if (!BuildConfig.DEBUG) {
            return;
        }
        try {
            Class<?> clazz = view.getClass();
            if (clazz == TextView.class || clazz == android.widget.TextView.class) {
                return;   // 基类无需挂（SETTEXT-STRIP 已覆盖）
            }
            if (!HOOKED_CLOCK_CLASSES.add(clazz)) {
                return;   // 已挂过
            }
            XposedBridge.log(LOG_PREFIX + "clockclass probe: hooking " + clazz.getName());
            XposedBridge.hookAllMethods(clazz, "setText", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) {
                    try {
                        if (param.args == null || param.args.length == 0
                                || !(param.args[0] instanceof CharSequence)) {
                            return;
                        }
                        CharSequence arg = (CharSequence) param.args[0];
                        boolean fcs = arg instanceof Spanned
                                && ((Spanned) arg).getSpans(0, arg.length(),
                                        ForegroundColorSpan.class).length > 0;
                        XposedBridge.log(LOG_PREFIX + "CLOCKCLASS setText BEFORE: ["
                                + arg + "] fcs=" + fcs + " ours=" + WRITING_CLOCK.get());
                    } catch (Throwable ignored) {
                        // 探针绝不影响主流程
                    }
                }

                @Override
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof TextView)) {
                            return;
                        }
                        CharSequence stored = ((TextView) param.thisObject).getText();
                        boolean fcs = stored instanceof Spanned
                                && ((Spanned) stored).getSpans(0, stored.length(),
                                        ForegroundColorSpan.class).length > 0;
                        XposedBridge.log(LOG_PREFIX + "CLOCKCLASS setText AFTER: fcs="
                                + fcs + " stored=[" + stored + "] ours=" + WRITING_CLOCK.get());
                    } catch (Throwable ignored) {
                        // 探针绝不影响主流程
                    }
                }
            });
            XposedBridge.log(LOG_PREFIX + "clockclass probe installed: " + clazz.getName());
        } catch (Throwable t) {
            XposedBridge.log(LOG_PREFIX + "clockclass probe FAILED: " + t);
        }
    }

    /**
     * 仅 DEBUG：打印时钟当前文本上的 {@link ForegroundColorSpan}（范围 + 颜色）。
     *
     * <p>用途：如果某个模块在 setText <b>之后</b>直接改 Span（不走 setText，PROBE 抓不到），
     * 通过「上色后立刻 dump」与「400ms 后再 dump」对比，就能看出我们的颜色是否被替换/移除。</p>
     */
    private static void logSpans(TextView view, String tag) {
        if (!BuildConfig.DEBUG || view == null) {
            return;
        }
        try {
            CharSequence t = view.getText();
            if (!(t instanceof Spanned)) {
                XposedBridge.log(LOG_PREFIX + "SPAN " + tag + " text=[" + t + "] (not Spanned)");
                return;
            }
            Spanned sp = (Spanned) t;
            ForegroundColorSpan[] arr = sp.getSpans(0, sp.length(), ForegroundColorSpan.class);
            StringBuilder sb = new StringBuilder();
            for (ForegroundColorSpan s : arr) {
                sb.append('[').append(sp.getSpanStart(s)).append('-').append(sp.getSpanEnd(s))
                        .append(":#").append(Integer.toHexString(s.getForegroundColor())).append(']');
            }
            XposedBridge.log(LOG_PREFIX + "SPAN " + tag + " text=[" + t + "] n=" + arr.length + " " + sb);
        } catch (Throwable ignored) {
            // 探针本身不影响主流程
        }
    }

    /** 仅 DEBUG：上色后 400ms 再 dump 一次 Span（节流 ~1 次/秒），看颜色是否被后续覆盖。 */
    private static void scheduleSpanDump(final TextView view) {
        if (!BuildConfig.DEBUG || view == null) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        Long last = SPAN_DUMP_AT.get(view);
        if (last != null && now - last < 900L) {
            return;
        }
        SPAN_DUMP_AT.put(view, now);
        // 在 100ms / 500ms / 1200ms 各 dump 一次，覆盖「一秒内掉色」的时间窗。
        final long[] delays = {100L, 500L, 1200L};
        for (final long delay : delays) {
            view.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        logSpans(view, "delayed+" + delay);
                    } catch (Throwable ignored) {
                        // 忽略
                    }
                }
            }, delay);
        }
    }

    /**
     * 把一次「只补色、不追加秒」的写入 post 到当前消息之后执行。
     *
     * <p>ColorOS 的 {@code OplusClockExImpl#setTextWithRedOneStyle} 会 {@code Handler.post} 一个异步
     * Runnable 再 setText 并套系统「红1」样式；其它状态栏模块（如 iOS 状态栏主题）也可能在 setText
     * 之后同步再套样式。同步的 after-hook 会被这些「后手」覆盖，所以把补色排到本次消息之后再上，
     * 确保最后一次写入是我们的颜色。</p>
     */
    private static void scheduleReapply(final TextView view) {
        if (view == null) {
            return;
        }
        view.post(new Runnable() {
            @Override
            public void run() {
                try {
                    // 用户已停用该时钟时不再补色/补秒，避免「全关仍有颜色」。
                    if (isStatusBarClock(view) && isClockEnabled(view)) {
                        if (secondsOn()) {
                            // 显秒开：重走 writeTime（会重新追加秒 + 上色），
                            // 避免被系统异步 Runnable 的纯文本覆盖后秒也一起丢。
                            writeTime(view);
                        } else {
                            int wrote = applyRedToBaseText(view);
                            if (wrote == 2) {
                                // 传感器：异步二次写把颜色洗掉了 → 续期本视图守护窗口并唤醒兜底。
                                installTicker(view);
                            }
                        }
                    }
                } catch (Throwable ignored) {
                    // 补色失败不影响时钟显示
                }
            }
        });
    }

    // ==================================================================
    // 澎湃OS3 / 非 ColorOS ROM 兜底（vc297）：系统 setText 之后把 CharSequence 重建为纯文本，
    // getText() 立刻 not Spanned（日志 SPAN after-system ... n=0 恒定），我们的 FCS/渐变全部丢失。
    // 对策：在系统 setText 的 after 钩子里，直接把颜色 Span 打到 view.getText() 这个实例上。
    // 若返回的仍是非 Spanned、且是 Editable（TextView 内部 mText 为 SpannedString 时恒可 setSpan），
    // 就再补一次 view.setText(带色 sb)，让 View 持有的实例带上 span。
    // 全程 try/catch 兜底——绘制期/寄生钩子抛异常会崩 SystemUI。
    // ==================================================================
    /** 每视图上次通过 forceReapplyColors 触发重写的时刻（ms），用于 200ms 节流防抖。 */
    private static final java.util.WeakHashMap<TextView, Long> LAST_FORCE = new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<TextView, Long> LAST_DRAW_LOG =
            new java.util.WeakHashMap<>();
    /** vc691: 只读诊断开关：记录 StatClock 每次可见实例的 status/span/color 状态。 */
    private static void logClockDrawDiag(TextView view) {
        if (!BuildConfig.ENABLE_DIAGNOSTICS || view == null) return;
        try {
            String cls = view.getClass().getName();
            if (!cls.contains("StatClock")) return;
            long now = System.currentTimeMillis();
            Long prev = LAST_DRAW_LOG.get(view);
            if (prev != null && now - prev < 1000L) return;
            LAST_DRAW_LOG.put(view, now);
            CharSequence txt = view.getText();
            Spanned sp = txt instanceof Spanned ? (Spanned) txt : null;
            int gs = sp == null ? 0 : sp.getSpans(0, sp.length(), GradientTextSpan.class).length;
            int fs = sp == null ? 0 : sp.getSpans(0, sp.length(), ForegroundColorSpan.class).length;
            String ranges = "";
            if (sp != null) {
                for (GradientTextSpan g : sp.getSpans(0, sp.length(), GradientTextSpan.class)) {
                    ranges += "[" + sp.getSpanStart(g) + "," + sp.getSpanEnd(g) + "]";
                }
            }
            XposedBridge.log(LOG_PREFIX + "SIC-CLOCK-DRAW id=" + System.identityHashCode(view)
                    + " status=" + isStatusBarClock(view) + " enabled=" + isClockEnabled(view)
                    + " vis=" + view.isShown() + " alpha=" + view.getAlpha()
                    + " tc=" + Integer.toHexString(view.getCurrentTextColor())
                    + " gs=" + gs + " fs=" + fs + " ranges=" + ranges
                    + " grad=" + sGradientOn + " sClockId="
                    + (sClockView == null ? 0 : System.identityHashCode(sClockView))
                    + " text=" + txt);
        } catch (Throwable ignored) { }
    }

    private static void forceReapplyColors(TextView view) {
        try {
            if (view == null || !isClockEnabled(view)) {
                return;
            }
            // 澎湃OS3：下拉通知栏大钟同样要补色（系统 updateHeaderColor 会重新着色/重设文本）。
            if (!isStatusBarClock(view) && !(sQsClockOn && isQsClock(view))) {
                return;
            }
            // 快速短路：颜色本来就还在（ColorOS 等不洗 span 的 ROM）→ 什么都不做，零开销。
            // 只有真的掉色（澎湃3 系统把 CharSequence 重建为纯文本）才进入下面的重贴流程。
            CharSequence cur0 = view.getText();
            boolean colorsAlive = cur0 instanceof Spanned
                    && ((Spanned) cur0).getSpans(0, cur0.length(), ForegroundColorSpan.class).length > 0;
            if (sGradientOn && cur0 instanceof Spanned) {
                colorsAlive = ((Spanned) cur0).getSpans(0, cur0.length(), GradientTextSpan.class).length > 0;
            }
            if (colorsAlive) {
                noteColorAlive(view);
                return;
            }
            // 200ms 节流：onDraw 每帧都调，避免每帧重排/重写导致卡顿。8Hz 足够视觉保活。
            Long last = LAST_FORCE.get(view);
            long now = System.currentTimeMillis();
            if (last != null && now - last < 200L) {
                return;
            }
            LAST_FORCE.put(view, now);
            noteColorLost(view, "force");
            if (!secondsOn()) {
                applyRedToBaseText(view);
                return;
            }
            CharSequence base = BASE_TEXT.get(view);
            if (base == null) {
                base = view.getText();
            }
            if (!looksLikeClockText(base)) {
                return;
            }
            int[] builtTimeStart = new int[1];
            int[] builtTimeEnd = new int[1];
            boolean[] builtDateClock = new boolean[1];
            int[] builtMarkStart = new int[1];
            int[] builtMarkEnd = new int[1];
            int[] builtGapStart = new int[1];
            SpannableStringBuilder sb = buildClockText(view, base, true, builtTimeStart, builtTimeEnd,
                builtDateClock, builtMarkStart, builtMarkEnd, builtGapStart);
            final int timeStart = builtTimeStart[0];
            final int timeEnd = builtTimeEnd[0];
            final int markStart = builtMarkStart[0];
            final int markEnd = builtMarkEnd[0];
            applySuffixGap(view, sb, builtGapStart[0], markStart);
            applyDigitColors(sb, view, timeStart, timeEnd);
            if (!builtDateClock[0]) {
                styleMark(sb, view, markStart, markEnd);
            }
            // 首选：直接在 View 当前持有的文本实例上补 span（不触发任何监听/重排）。
            boolean placed = trySpanExisting(view, sb);
            if (!placed) {
                // 兜底：当前文本实例不可写 → 重设一次带色文本（WRITING_CLOCK 防递归）。
                WRITING_CLOCK.set(true);
                try {
                    view.setText(sb);
                } finally {
                    WRITING_CLOCK.set(false);
                }
            }
            noteGradientResult(view);
            if (isQsClock(view)) {
                rememberQsColorState(view, view.getContext().getContentResolver(), "force");
            }

        } catch (Throwable ignored) {
            // 兜底绝不崩宿主
        }
    }

    /** 尝试把 sb 上的颜色 span 复制到 view 当前文本实例（若是 Spannable/Editable）。 */
    private static boolean trySpanExisting(TextView view, SpannableStringBuilder sb) {
        try {
            CharSequence cur = view.getText();
            if (!(cur instanceof SpannableStringBuilder)
                    && !(cur instanceof android.text.Spannable)) {
                return false;
            }
            if (cur.length() != sb.length()) {
                return false;
            }
            android.text.Spannable target = (android.text.Spannable) cur;
            // 先清掉旧颜色 span，再按 sb 逐段复制，保证幂等。
            ForegroundColorSpan[] old = target.getSpans(0, target.length(), ForegroundColorSpan.class);
            for (ForegroundColorSpan fs : old) {
                target.removeSpan(fs);
            }
            GradientTextSpan[] oldG = target.getSpans(0, target.length(), GradientTextSpan.class);
            for (GradientTextSpan gs : oldG) {
                target.removeSpan(gs);
            }
            ForegroundColorSpan[] src = sb.getSpans(0, sb.length(), ForegroundColorSpan.class);
            for (ForegroundColorSpan fs : src) {
                int st = sb.getSpanStart(fs);
                int en = sb.getSpanEnd(fs);
                if (st >= 0 && en <= target.length() && st < en) {
                    target.setSpan(new ForegroundColorSpan(fs.getForegroundColor()), st, en,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
            GradientTextSpan[] srcG = sb.getSpans(0, sb.length(), GradientTextSpan.class);
            for (GradientTextSpan gs : srcG) {
                int st = sb.getSpanStart(gs);
                int en = sb.getSpanEnd(gs);
                if (st >= 0 && en <= target.length() && st < en) {
                    target.setSpan(gs, st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
            // vc448/vc450：粗体 span 也要随兜底路径复制到现有文本，否则系统重建后只剩颜色没粗体。
            FakeBoldSpan[] oldB = target.getSpans(0, target.length(), FakeBoldSpan.class);
            for (FakeBoldSpan bs : oldB) {
                target.removeSpan(bs);
            }
            FakeBoldSpan[] srcB = sb.getSpans(0, sb.length(), FakeBoldSpan.class);
            for (FakeBoldSpan bs : srcB) {
                int st = sb.getSpanStart(bs);
                int en = sb.getSpanEnd(bs);
                if (st >= 0 && en <= target.length() && st < en) {
                    target.setSpan(new FakeBoldSpan(), st, en,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
            return src.length > 0 || srcG.length > 0 || srcB.length > 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** vc735: onDraw 每帧只对同一 View 做一次秒级刷新；setText 路径仍立即刷新。 */
    private static final java.util.WeakHashMap<TextView, Long> LAST_DRAW_REFRESH_SEC =
            new java.util.WeakHashMap<TextView, Long>();

    private static boolean shouldRefreshOnDraw(TextView view) {
        try {
            long sec = System.currentTimeMillis() / 1000L;
            Long last = LAST_DRAW_REFRESH_SEC.get(view);
            if (!sForceRewrite && last != null && last.longValue() == sec) {
                return false;
            }
            LAST_DRAW_REFRESH_SEC.put(view, Long.valueOf(sec));
            return true;
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static void refreshClock(TextView view) {
        // 下拉面板时钟（qs_footer_clock / oplus_qs_clock）也走这里：
        // isStatusBarClock 对它们是 false（当年为防抢 sClockView 而排除），只放行状态栏会让
        // 面板时钟「装了 ticker 却永远不写秒」——vc257/vc258 实测就是这个原因没生效。
        if ((isStatusBarClock(view) || isQsClock(view)) && isClockEnabled(view) && secondsOn()) {
            writeTime(view);
        }
    }

    // ==================================================================
    // 自定义任务：窗口计算与定时翻转
    // ==================================================================

    /** 从 Secure 重读任务列表，重算当前窗口并安排下一次翻转。 */
    private static void reloadTasks(Context context) {
        if (context == null) {
            return;
        }
        try {
            sTasks = io.github.kelebao.colorosclockseconds.ClockTask.parse(
                    ClockSecondsConfig.getTasksJson(context.getContentResolver()));
        } catch (Throwable t) {
            sTasks = Collections.emptyList();
        }
        sAppContext = context.getApplicationContext();
        if (BuildConfig.DEBUG) {
            XposedBridge.log(LOG_PREFIX + "tasks loaded=" + sTasks.size());
        }
        evaluateTasks();
        publishEffectiveSeconds(context.getContentResolver());
    }

    /**
     * 把「此刻状态栏到底显不显秒」写给设置页预览用。
     *
     * <p>任务窗口会临时覆盖总开关，而设置页只能读 Secure，看不到 SystemUI 里的 sTaskShow/sTaskHide；
     * 没有这个键，到点开显秒时设置页预览仍停在 HH:mm（用户反馈）。</p>
     */
    private static void publishEffectiveSeconds(ContentResolver cr) {
        if (cr == null) {
            return;
        }
        try {
            // 只发布「任务窗口的覆盖值」：没有任务命中就写 -1，让设置页回落到总开关（避免读到过期值）。
            int override = sTaskShow ? 1 : -1;
            ClockSecondsConfig.setEffectiveSeconds(cr, override);
        } catch (Throwable t) {
            noteHookError(t);
        }
    }

    /** 重算任务窗口状态；状态变了立刻刷新时钟，并把定时器对齐到下一次翻转。 */
    private static void evaluateTasks() {
        try {
            long now = System.currentTimeMillis();
            boolean show = false;
            long next = Long.MAX_VALUE;
            boolean scheduleDirty = false;
            for (io.github.kelebao.colorosclockseconds.ClockTask t : sTasks) {
                if (t == null || !t.enabled) {
                    continue;
                }
                if (t.action == io.github.kelebao.colorosclockseconds.ClockTask.ACTION_COLOR) {
                    // 换配色任务：跨进窗口应用一次，出窗口摘标记；窗口内重启重应用一次（值相同，无害）。
                    boolean inWin = t.windowContains(now);
                    if (BuildConfig.DEBUG) {
                        XposedBridge.log(LOG_PREFIX + "TASK eval id=" + t.id + " inWin=" + inWin);
                    }
                    boolean had = sColorApplied.contains(t.id);
                    if (inWin && !had) {
                        applyTaskColors(t);
                        sColorApplied.add(t.id);
                    } else if (!inWin && had) {
                        sColorApplied.remove(t.id);
                    }
                    // 一次性任务：开始点一过就停用并回写，之后不再参与调度。
                    if (t.trigger == io.github.kelebao.colorosclockseconds.ClockTask.TRIGGER_ONCE
                            && now >= t.onceAt - t.advanceMin * 60_000L) {
                        t.enabled = false;
                        scheduleDirty = true;
                    }
                    // nextTransition 必须无条件并入 next：窗口外时它返回未来切换点；
                    // 若只算窗口内，next 恒为 MAX → 不排 tick → 任务永远不被评估（实测踩坑）。
                    long nt2 = t.nextTransition(now);
                    if (nt2 < next) {
                        next = nt2;
                    }
                    continue;
                }
                if (t.windowContains(now)) {
                    show = true;
                }
                long nt = t.nextTransition(now);
                if (nt < next) {
                    next = nt;
                }
            }
            if (scheduleDirty) {
                try {
                    Context appCtx = sAppContext;
                    if (appCtx != null) {
                        ClockSecondsConfig.setTasksJson(appCtx.getContentResolver(),
                                io.github.kelebao.colorosclockseconds.ClockTask.toJson(sTasks));
                    }
                } catch (Throwable t2) {
                    noteHookError(t2);
                }
            }
            boolean changed = show != sTaskShow;
            if (changed) {
                noteSecondsEvent("task_show", ClockSecondsConfig.TASKS_KEY,
                        sTaskShow ? 1 : 0, show ? 1 : 0, "task_window");
            }
            sTaskShow = show;
            scheduleTaskTick(next == Long.MAX_VALUE ? -1L : next - now + 300L);
            if (changed) {
                if (BuildConfig.DEBUG) {
                    XposedBridge.log(LOG_PREFIX + "TASK state show=" + show);
                }
                applyTaskState();
            } else if (show) {
                // 兜底：窗口内每分钟重放一次。applyTaskState 在时钟视图还没抓到时会直接返回，
                // 而那时状态已经记为「已生效」，之后不再有 changed 事件 → 秒数永远不出现。
                applyTaskState();
            }
        } catch (Throwable t) {
            noteHookError(t);
        }
    }

    /** 安排下一次窗口翻转的定时器（delayMs <= 0 表示没有未来翻转，不排）。 */
    private static void scheduleTaskTick(long delayMs) {
        if (sTaskHandler == null) {
            sTaskHandler = new android.os.Handler(android.os.Looper.getMainLooper());
        }
        sTaskHandler.removeCallbacks(TASK_TICK);
        if (delayMs > 0) {
            // 上限 60 秒：不只为「任务被删/改后旧定时器残留」，更重要的兜底是——系统时间被
            // 手动改、时区切换、休眠唤醒后 uptimeMillis 与墙上时钟不再对齐，精确定时器会错过
            // 翻转点。每分钟重算一次窗口，最多迟 60 秒就能自我纠正（一次 Runnable，开销可忽略）。
            sTaskHandler.postDelayed(TASK_TICK, Math.min(delayMs, 60_000L));
        }
    }

    private static final Runnable TASK_TICK = new Runnable() {
        @Override
        public void run() {
            evaluateTasks();
        }
    };

    private static final String SECURE_SCHEME_STATE = "coloros_clock_seconds_scheme_state";

    /** 读多套配色的轮换状态：{ "<taskId>": [下一套下标, 上次应用的分钟桶] }。 */
    private static org.json.JSONObject readSchemeState(Context ctx) {
        try {
            String raw = Settings.Secure.getString(ctx.getContentResolver(), SECURE_SCHEME_STATE);
            if (raw != null && raw.length() > 0) {
                return new org.json.JSONObject(raw);
            }
        } catch (Throwable ignored) {
        }
        return new org.json.JSONObject();
    }

    private static void writeSchemeState(Context ctx, org.json.JSONObject st) {
        try {
            Settings.Secure.putString(ctx.getContentResolver(), SECURE_SCHEME_STATE,
                    st.toString());
        } catch (Throwable ignored) {
        }
    }

    /** 把换配色任务记录的配色写进 Secure 并刷新（只支持渐变：起止两色）。 */
    private static void applyTaskColors(io.github.kelebao.colorosclockseconds.ClockTask t) {
        Context ctx = sAppContext;
        if (ctx == null || t == null) {
            return;
        }
        // U-20261115⑯：完整预设方案优先（含单色六位、渐变方向、深浅组），旧任务回退到两端色方案。
        io.github.kelebao.colorosclockseconds.ClockTask.Scheme sch = pickScheme(ctx, t);
        if (sch == null) {
            return;
        }
        try {
            ContentResolver cr = ctx.getContentResolver();
            if (sch.gradient) {
                // 渐变预设：两端色写入色标 0/3（并写旧端点键），恢复预设记录的方向，打开渐变总开关。
                ClockSecondsConfig.setGradientStopColor(cr, 0, sch.gradStart);
                ClockSecondsConfig.setGradientStopColor(cr, 3, sch.gradEnd);
                if (sch.light) {
                    ClockSecondsConfig.setGradientStopLightColor(cr, 0, sch.gradStart);
                    ClockSecondsConfig.setGradientStopLightColor(cr, 3, sch.gradEnd);
                }
                ClockSecondsConfig.setGradientEnabled(cr, true);
                sGradientOn = true;
                if (sch.dir >= 0
                        && sch.dir < io.github.kelebao.colorosclockseconds.ClockSecondsConfig.GRADIENT_DIRECTION_COUNT) {
                    ClockSecondsConfig.setGradientDirection(cr, sch.dir);
                }
            } else {
                // 单色预设：六位数字色整组写入，关闭渐变总开关。
                int[] colors = sch.colors;
                if (colors != null && colors.length == io.github.kelebao.colorosclockseconds.ClockSecondsConfig.DIGIT_COUNT) {
                    io.github.kelebao.colorosclockseconds.ClockSecondsConfig.setDigitColorsBatch(cr, colors);
                    if (sch.light) {
                        for (int i = 0; i < colors.length; i++) {
                            io.github.kelebao.colorosclockseconds.ClockSecondsConfig.setDigitLightColor(
                                    cr, i, colors[i]);
                        }
                    }
                }
                ClockSecondsConfig.setGradientEnabled(cr, false);
                sGradientOn = false;
            }
            // U-20261118⑦：深色组预设到点若系统还停在浅色，切到深色；浅色组反之。
            // 否则颜色写进常规键但模块按系统浅色取副键/系统文字色，用户看到「没生效」。
            boolean sysLight = ClockSecondsConfig.isSystemLightMode(cr, true);
            if (sysLight != sch.light) {
                switchSystemTheme(ctx, !sch.light);
                XposedBridge.log(LOG_PREFIX + "TASK theme switch id=" + t.id
                        + " to=" + (sch.light ? "day" : "night"));
            }
            reloadDigitColors(ctx);
            refreshClockNow();
            if (BuildConfig.DEBUG) {
                XposedBridge.log(LOG_PREFIX + "TASK colors applied id=" + t.id
                        + " grad=" + sch.gradient + " light=" + sch.light);
            }
        } catch (Throwable tr) {
            noteHookError(tr);
        }
    }

    /** 取出本轮要应用的完整预设方案：优先 {@code schemeList}，缺失时用两端色拼一个深色渐变方案。 */
    private static io.github.kelebao.colorosclockseconds.ClockTask.Scheme pickScheme(
            Context ctx, io.github.kelebao.colorosclockseconds.ClockTask t) {
        io.github.kelebao.colorosclockseconds.ClockTask.Scheme[] list = t.schemeList;
        int n = (list != null && list.length > 0)
                ? list.length
                : (t.schemes != null ? t.schemes.length : 0);
        if (n <= 0) {
            return null;
        }
        // 多选配色：每次触发按顺序换下一套（只有一套时永远同一套）。
        // 轮换进度必须持久化：sSchemeTick 只在内存里，SystemUI 一重启就归零，用户看到
        // 「永远第一套」。改用 Secure 记 [下一套下标, 上次应用分钟桶, 方案签名]，重启后继续轮换。
        long bucket = System.currentTimeMillis() / 60_000L;
        String sig = schemeSignature(t);
        org.json.JSONObject st = readSchemeState(ctx);
        org.json.JSONArray arr = st.optJSONArray(String.valueOf(t.id));
        int idx = arr == null ? 0 : arr.optInt(0, 0);
        long lastBucket = arr == null ? -1L : arr.optLong(1, -1L);
        String lastSig = arr == null ? "" : arr.optString(2, "");
        if (!sig.equals(lastSig)) {
            // 用户改了任务的配色方案（增删/换顺序）后，轮换进度必须回到第一套；
            // 否则旧的「下一套下标」会让第一次触发直接落到第二套。
            idx = 0;
            lastBucket = -1L;
            try {
                st.put(String.valueOf(t.id),
                        new org.json.JSONArray().put(0).put(-1L).put(sig));
                writeSchemeState(ctx, st);
            } catch (Throwable ignored) {
            }
        }
        if (lastBucket == bucket) {
            // 同一个「分钟窗口」内重复触发（如 SystemUI 在窗口里重启后重新评估）：
            // 沿用本窗口已经应用的那一套，不跳下一套。
            int applied = ((idx - 1) % n + n) % n;
            return schemeAt(t, list, applied);
        }
        idx = ((idx % n) + n) % n;
        try {
            st.put(String.valueOf(t.id),
                    new org.json.JSONArray().put((idx + 1) % n).put(bucket).put(sig));
            writeSchemeState(ctx, st);
        } catch (Throwable ignored) {
        }
        return schemeAt(t, list, idx);
    }

    /** 任务方案签名：方案增删/换顺序/改色都会变，用于重置轮换进度。 */
    private static String schemeSignature(io.github.kelebao.colorosclockseconds.ClockTask t) {
        try {
            org.json.JSONArray out = new org.json.JSONArray();
            if (t.schemeList != null) {
                for (io.github.kelebao.colorosclockseconds.ClockTask.Scheme s : t.schemeList) {
                    org.json.JSONArray one = new org.json.JSONArray();
                    one.put(s.gradient ? 1 : 0);
                    one.put(s.light ? 1 : 0);
                    one.put(s.dir);
                    one.put(s.gradStart);
                    one.put(s.gradEnd);
                    one.put(s.name == null ? "" : s.name);
                    if (s.colors != null) {
                        org.json.JSONArray colors = new org.json.JSONArray();
                        for (int c : s.colors) {
                            colors.put(c);
                        }
                        one.put(colors);
                    }
                    out.put(one);
                }
            } else if (t.schemes != null) {
                for (int[] colors : t.schemes) {
                    org.json.JSONArray one = new org.json.JSONArray();
                    for (int c : colors) {
                        one.put(c);
                    }
                    out.put(one);
                }
            }
            return out.toString();
        } catch (Throwable ignored) {
            return "";
        }
    }

    /** 取第 idx 套方案；schemeList 缺失时用旧的两端色方案兜底。 */
    private static io.github.kelebao.colorosclockseconds.ClockTask.Scheme schemeAt(
            io.github.kelebao.colorosclockseconds.ClockTask t,
            io.github.kelebao.colorosclockseconds.ClockTask.Scheme[] list, int idx) {
        if (list != null) {
            return list[idx];
        }
        io.github.kelebao.colorosclockseconds.ClockTask.Scheme s =
                new io.github.kelebao.colorosclockseconds.ClockTask.Scheme();
        s.gradient = true;
        int[] one = t.schemes[idx];
        s.gradStart = one[0];
        s.gradEnd = one[one.length - 1];
        return s;
    }

    /** 任务把显秒翻了个面：按新状态重写时钟文本并同步 ticker。 */
    private static void applyTaskState() {
        TextView clock = sClockView;
        if (clock == null || !isClockEnabled(clock)) {
            return;
        }
        // 关键：显秒关着的时候 ticker 跑在「自适应补色」模式，下一次自我调度可能排到 30 秒后。
        // 若不先摘掉旧 ticker，任务到点开显秒后会沿用那条长延时，秒数僵住十几秒才恢复走动（用户实测「延迟好几秒」即此因）。
        for (TextView v : liveStatusBarClocks()) {
            stopTicker(v);
        }
        for (TextView v : liveQsClocks()) {
            stopTicker(v);
        }
        stopTicker(clock);
        publishEffectiveSeconds(clock.getContext() == null
                ? null : clock.getContext().getContentResolver());
        // 所有存活实例一起切（HyperOS 的 Clock + MiuiClock 双实例，只写一个会留下卡住的旧文本）。
        applySecondsToAllClocks();
    }

    // ==================================================================
    // 1 秒定时器
    // ==================================================================

    private static void installTicker(final TextView view) {
        synchronized (ACTIVE) {
            if (ACTIVE.containsKey(view)) {
                return;
            }
            ClockTicker ticker = new ClockTicker(view);
            ACTIVE.put(view, ticker);
            // 显秒关：给该时钟单独启动/续期守护窗口（窗口内稳定无掉色才会自动停）。
            // 注意：守护截止时间按"视图"独立保存，避免多个时钟共享一个静态导致
            // 一个时钟停了把其它时钟的守护窗口也误重置（旧版共享静态会导致 ticker 永不自动停）。
            if (!secondsOn()) {
                ticker.guardUntil = SystemClock.uptimeMillis() + COLOR_COOLDOWN_MS;
            }
            // View.post 在 SystemUI 早于主 Looper 准备好时也是安全的：Android 会把动作排队到视图挂载后执行。
            view.post(ticker);
        }
    }

    private static void stopTicker(TextView view) {
        ClockTicker ticker;
        synchronized (ACTIVE) {
            ticker = ACTIVE.remove(view);
        }
        if (ticker != null) {
            view.removeCallbacks(ticker);
        }
    }

    /**
     * 重启该视图的 1 秒定时器：显秒从「关」切到「开」时必须用它。
     *
     * <p>显秒关着的时候，已有 ticker 跑在「自适应补色」模式，下一次自我调度可能排到 4~30 秒后。
     * 只调 installTicker 会因为 {@code ACTIVE.containsKey(view)} 直接返回，那条长延时保持不变，
     * 于是刚打开的秒数盯着不动，要等几秒到几十秒才恢复走动（HyperOS 用户实测「几十秒」即此因）。</p>
     */
    private static void restartTicker(TextView view) {
        stopTicker(view);
        installTicker(view);
    }

    private static final class ClockTicker implements Runnable {
        private final WeakReference<TextView> reference;
        private long firstDetachedAt;
        /** vc379：面板动画期间 alpha 会短暂为 0，给 ticker 2 秒宽限，别一帧不可见就自杀。 */
        private long firstQsNotLiveAt;
        /** 本视图补色兜底间隔（自适应：稳态拉长至 30s，被洗重置 2s）。 */
        private long tickDelay = 2_000L;
        /** 本视图的守护冷却截止时间（uptimeMillis）；窗口内一直没掉色 → 自动停掉本 ticker。0=未启用。 */
        private long guardUntil = 0L;

        ClockTicker(TextView view) {
            reference = new WeakReference<>(view);
        }

        @Override
        public void run() {
            TextView view = reference.get();
            if (view == null) {
                return;
            }
            // 该时钟已被用户停用（测试卡片取消勾选）：停止轮询并退出，不再补秒/补色。
            // 这样「全部关闭」后状态栏时间会回到系统默认观感（不残留秒/小时颜色）。
            if (!isClockEnabled(view)) {
                synchronized (ACTIVE) {
                    ACTIVE.remove(view);
                }
                return;
            }
            if (!view.isAttachedToWindow()) {
                // 控件常在挂载前就先 setText（inflate 阶段）。短暂等待；超过 5 秒视为陈旧视图，停止轮询。
                long now = SystemClock.uptimeMillis();
                if (firstDetachedAt == 0L) {
                    firstDetachedAt = now;
                    view.postDelayed(this, 100L);
                } else if (now - firstDetachedAt < 5000L) {
                    view.postDelayed(this, 100L);
                } else {
                    synchronized (ACTIVE) {
                        ACTIVE.remove(view);
                    }
                }
                return;
            }

            firstDetachedAt = 0L;
            // 下拉面板时钟：面板一收起就停掉本 ticker（否则会在不可见的视图上永久每秒 setText）。
            if (isQsClock(view) && !isLiveQsClock(view)) {
                long now = SystemClock.uptimeMillis();
                if (firstQsNotLiveAt == 0L) {
                    firstQsNotLiveAt = now;
                }
                if (now - firstQsNotLiveAt < 2000L) {
                    view.postDelayed(this, 200L);
                    return;
                }
                firstQsNotLiveAt = 0L;
                synchronized (ACTIVE) {
                    ACTIVE.remove(view);
                }
                return;
            }
            firstQsNotLiveAt = 0L;
            // 熄屏：暂停秒级刷新（让状态栏秒数冻结在最后一帧），亮屏后自动续走；
            // 仍保持每秒轮询，以便亮屏的瞬间立即恢复走秒。
            // 注：系统省电模式不再暂停走秒（vc221 按用户要求删除该行为）。
            Context ctx = view.getContext();
            if (secondsOn() && !isInteractive(ctx)) {
                view.postDelayed(this,
                        ClockSecondsConfig.delayToNextSecond(System.currentTimeMillis()));
                return;
            }
            if (secondsOn()) {
                // vc793 M3: process-level QS_TICKER already writes every visible shade
                // clock once per second; avoid a second write from this per-view ticker.
                final boolean skipQsWrite = isQsClock(view) && sQsTickerRunning;
                // vc378：ticker 是已接管的存活时钟，必须直接写。
                // vc377 走 refreshClock() 时 isStatusBarClock(view) 在 SystemUI 重建后
                // 可能返回 false（角色缓存/注册视图已换），ticker 每秒空转但 writeTime
                // 从不执行，于是只在系统每分钟 setText 时跳一次秒，看起来就是「秒数不动」。
                // writeTime 内部会重新 classifyClock，并自带角色/幂等保护，这里直接调用最稳。
                if (!skipQsWrite) {
                    writeTime(view);
                }
                // 对齐到下一秒边界，避免每秒漂移。
                long delay = ClockSecondsConfig.delayToNextSecond(System.currentTimeMillis());
                view.postDelayed(this, delay);
            } else {
                // 已关闭显秒：自适应兜底补色。
                //  · 掉色(wrote=2) → 2s 高频硬刚 + 续期本视图守护窗口；
                //  · 稳定(wrote=0/1) → 间隔自适应拉长（2→4→…→30s）；
                //  · 本视图冷却窗口(5分钟)内一直稳定 → 自动停掉本 ticker，只靠 setText 钩子 / scheduleReapply
                //    当"传感器"；一旦再掉色会重新唤醒。不掉色的设备 ticker 基本一直停着，最省电。
                int wrote = applyRedToBaseText(view);
                long now = SystemClock.uptimeMillis();
                if (guardUntil == 0L) {
                    // 刚进入显秒关（或从显秒开切回）：启动本视图一个新的守护窗口，避免用过期窗口立刻停。
                    guardUntil = now + COLOR_COOLDOWN_MS;
                }
                if (wrote == 2) {
                    // 真掉色（文本没变但颜色被洗）：2s 高频硬刚 + 续期本视图守护窗口。
                    tickDelay = 2_000L;
                    guardUntil = now + COLOR_COOLDOWN_MS;
                } else if (now >= guardUntil) {
                    // 本视图冷却窗口内始终没掉色 → 停掉兜底（移除本 ticker，不再 postDelayed）。
                    synchronized (ACTIVE) {
                        ACTIVE.remove(view);
                    }
                    guardUntil = 0L;
                    if (BuildConfig.DEBUG) {
                        XposedBridge.log(LOG_PREFIX + "color-guard stopped (stable "
                                + (COLOR_COOLDOWN_MS / 1000L) + "s)");
                    }
                    return;
                } else if (tickDelay < 30_000L) {
                    tickDelay = Math.min(tickDelay * 2, 30_000L);
                }
                // 熄屏降频（状态栏不可见，省电优先）。
                long delay = !isInteractive(ctx) ? Math.max(tickDelay, 10_000L) : tickDelay;
                if (BuildConfig.DEBUG) {
                    long t = SystemClock.uptimeMillis();
                    if (t - sLastKeepaliveLog > 30_000L) {
                        sLastKeepaliveLog = t;
                        XposedBridge.log(LOG_PREFIX + "color-keepalive: seconds off, delay="
                                + delay + "ms lastWrote=" + wrote);
                    }
                }
                view.postDelayed(this, delay);
            }
        }
    }

    // ==================================================================
    // 时钟识别
    // ==================================================================

    /** 判断该 TextView 是否为「状态栏左上角时钟」（目标控件）：仅内置规则。 */
    private static boolean isStatusBarClock(TextView view) {
        if (view == null || isAlarmUiView(view)) {
            return false;
        }
        try {
            ClockRoleClassifier.Result role = classifyClock(view, view.getText());
            if (role != null) {
                if (role.role.isStatusBar()) {
                    return true;
                }
                if (role.role.isShade()) {
                    return false;
                }
            }
        } catch (Throwable ignored) {
            // 分类失败时退回旧规则
        }
        return false;
    }

    /**
     * 仅按内置规则判断（不依赖用户自定义识别名）。
     * 用于自动检测区分「内置已识别」与「内置未命中、需自定义」。
     */
    private static boolean isStatusBarClockBuiltin(TextView view) {
        if (view == null) {
            return false;
        }
        try {
            ClockRoleClassifier.Result role = classifyClock(view, view.getText());
            if (role != null) {
                if (role.role.isStatusBar()) {
                    return true;
                }
                if (role.role.isShade()) {
                    return false;
                }
            }
        } catch (Throwable ignored) {
            // 分类失败时退回旧白名单
        }
        return matchesLegacyStatusBarName(view);
    }

    /** 旧版状态栏时钟资源名/类名白名单；仅作分类器拿不到窗口类型时的兜底。 */
    private static boolean matchesLegacyStatusBarName(TextView view) {
        int id = view.getId();
        if (id == View.NO_ID || id == 0) {
            return false;
        }
        String name = resourceName(view);
        if (name.isEmpty()) {
            return false;
        }
        String className = view.getClass().getName().toLowerCase(Locale.ROOT);
        if (isClockNameExcluded(name, className)) {
            return false;
        }
        return name.equals("clock")
                || name.equals("status_bar_clock")
                || name.contains("status_clock")
                || name.contains("clock_text")
                || className.contains("statusbar.policy.clock")
                || className.contains("statclock")
                || (isXiaomiDevice() && !"big_time".equals(name)
                        && !"horizontal_time".equals(name)
                        && (className.contains("miuiclock") || className.contains("statusbar.views.clock")));
    }

    // ==================================================================
    // 通用时钟识别：视图事实 / 角色分类 / 可写注册表
    // ==================================================================

    private static final java.util.WeakHashMap<View, Boolean> NOTIFICATION_ROW_MEMBERS =
            new java.util.WeakHashMap<>();

    /** 采集分类所需事实；窗口类型 / 根类名 / 祖先链是跨 ROM 最稳定的信号。 */
    private static ClockViewFacts collectClockFacts(TextView view, CharSequence text) {
        ClockViewFacts.Builder b = ClockViewFacts.builder();
        if (view == null) {
            return b.build();
        }
        try {
            String name = resourceName(view);
            String cls = view.getClass().getName();
            String lowerCls = cls.toLowerCase(Locale.ROOT);
            String lowerName = name.toLowerCase(Locale.ROOT);
            boolean excluded = isClockNameExcluded(lowerName, lowerCls);
            int[] loc = new int[2];
            view.getLocationOnScreen(loc);
            float density = view.getResources().getDisplayMetrics().density;
            float textSizeSp = view.getTextSize() / Math.max(0.01f, density);
            View root = view.getRootView();
            String rootClass = root == null ? "" : root.getClass().getName();
            int windowType = windowTypeOf(root);
            String chain = parentChainOf(view, 8);
            String lowerChain = chain.toLowerCase(Locale.ROOT);
            String lowerRoot = rootClass.toLowerCase(Locale.ROOT);
            boolean statusWindow = windowType == WindowManager.LayoutParams.TYPE_STATUS_BAR
                    || lowerRoot.contains("statusbarwindowview")
                    || lowerChain.contains("statusbarwindowview");
            boolean shadeWindow = windowType == 2040
                    || lowerRoot.contains("notificationshadewindowview")
                    || lowerChain.contains("notificationshadewindowview");
            boolean keyguardWindow = windowType == 2004 /* TYPE_KEYGUARD */
                    || windowType == 2009 /* TYPE_KEYGUARD_DIALOG */
                    || lowerRoot.contains("keyguard")
                    || lowerChain.contains("keyguard");
            boolean aodWindow = windowType == 2023
                    || lowerRoot.contains("doze") || lowerRoot.contains("aod")
                    || lowerChain.contains("doze") || lowerChain.contains("aod");
            boolean large = isLargeScreenClockAdaptationEnabled(view.getContext());
            boolean statusName = !excluded && looksLikeStatusBarName(lowerName, lowerCls);
            boolean clockName = !excluded && (lowerCls.contains("clock") || lowerName.contains("clock"));
            boolean qsName = looksLikeQsName(lowerName, lowerCls);
            boolean dateName = lowerCls.contains("datetimeview") || lowerCls.contains("date_time")
                    || lowerCls.contains("miuidatetime") || lowerName.contains("date_time");
            return b
                    .windowType(windowType)
                    .rootClass(rootClass)
                    .parentChain(chain)
                    .resourceName(name)
                    .className(cls)
                    .contentDescription(view.getContentDescription() == null
                            ? "" : view.getContentDescription().toString())
                    .text(text == null ? "" : text.toString())
                    .attached(view.isAttachedToWindow())
                    .shown(view.isShown())
                    .laidOut(view.getWidth() > 0 && view.getHeight() > 0)
                    .insideShade(isInsideShade(view))
                    .insideKeyguard(isInsideKeyguard(view))
                    .insideNotificationRow(isInsideNotificationRow(view))
                    .width(view.getWidth())
                    .height(view.getHeight())
                    .alpha(Math.round(view.getAlpha() * 255f))
                    .left(loc[0]).top(loc[1])
                    .right(loc[0] + view.getWidth()).bottom(loc[1] + view.getHeight())
                    .textSizeSp(textSizeSp)
                    .density(density)
                    .statusBarWindow(statusWindow)
                    .shadeWindow(shadeWindow)
                    .keyguardWindow(keyguardWindow)
                    .aodWindow(aodWindow)
                    .largeScreen(large)
                    .hasStatusBarName(statusName)
                    .hasClockName(clockName)
                    .hasQsName(qsName)
                    .hasDateName(dateName)
                    .build();
        } catch (Throwable ignored) {
            return b.build();
        }
    }

    /** 解析 + 分类 + 登记注册表；任何异常都退回 NONE，绝不影响主流程。 */
    private static ClockRoleClassifier.Result classifyClock(TextView view, CharSequence text) {
        if (view == null) {
            return ClockRoleClassifier.noneResult("no-view");
        }
        try {
            CharSequence raw = text != null ? text : view.getText();
            ClockTextParser.Parsed parsed = ClockTextParser.parse(raw);
            CharSequence factsText = raw;
            if (parsed == null && isModuleRenderedText(raw)) {
                CharSequence base = BASE_TEXT.get(view);
                ClockTextParser.Parsed fallback = ClockTextParser.parseWithFallback(raw, base);
                if (fallback != null) {
                    parsed = fallback;
                    factsText = base;
                }
            }
            ClockViewFacts facts = collectClockFacts(view, factsText);
            boolean dateAdaptation = isLargeScreenClockAdaptationEnabled(view.getContext());
            ClockRoleClassifier.Result result =
                    ClockRoleClassifier.classify(facts, parsed, dateAdaptation);
            ClockRegistry.record(view, facts, parsed, result);
            return result;
        } catch (Throwable t) {
            ClockRegistry.forget(view);
            return ClockRoleClassifier.noneResult("classify-error");
        }
    }

    private static int windowTypeOf(View root) {
        try {
            if (root != null && root.getLayoutParams() instanceof WindowManager.LayoutParams) {
                return ((WindowManager.LayoutParams) root.getLayoutParams()).type;
            }
        } catch (Throwable ignored) {
            // 取不到窗口类型时交给资源名/类名兜底
        }
        return -1;
    }

    private static String parentChainOf(View view, int maxDepth) {
        StringBuilder sb = new StringBuilder();
        try {
            ViewParent parent = view.getParent();
            for (int depth = 0; parent != null && depth < maxDepth; depth++) {
                if (parent instanceof View) {
                    if (sb.length() > 0) {
                        sb.append(" > ");
                    }
                    sb.append(((View) parent).getClass().getName());
                }
                parent = parent.getParent();
            }
        } catch (Throwable ignored) {
            // 祖先链取不全时保留已取到的部分
        }
        return sb.toString();
    }

    /** 通知行/媒体通知里的时间戳不是时钟，绝不写秒。 */
    private static boolean isInsideNotificationRow(View view) {
        if (view == null) {
            return false;
        }
        Boolean cached = NOTIFICATION_ROW_MEMBERS.get(view);
        if (cached != null && view.isAttachedToWindow()) {
            return cached;
        }
        if (cached != null) {
            NOTIFICATION_ROW_MEMBERS.remove(view);   // vc793 M23: invalidate on reattach
        }
        boolean inside = false;
        try {
            ViewParent parent = view.getParent();
            for (int depth = 0; parent != null && depth < 16; depth++) {
                if (parent instanceof View) {
                    String cn = ((View) parent).getClass().getName().toLowerCase(Locale.ROOT);
                    if (cn.contains("expandablenotificationrow") || cn.contains("notificationrow")
                            || cn.contains("notificationcontent") || cn.contains("notificationmainline")
                            || cn.contains("notificationmedia") || cn.contains("media_container")
                            || cn.contains("notificationtopline") || cn.contains("notificationheader")
                            || cn.contains("notificationview") || cn.contains("notificationbigpicture")) {
                        inside = true;
                        break;
                    }
                }
                parent = parent.getParent();
            }
        } catch (Throwable ignored) {
            // 取祖先链失败按「不在通知行」处理
        }
        NOTIFICATION_ROW_MEMBERS.put(view, inside);
        return inside;
    }

    private static boolean looksLikeStatusBarName(String name, String cls) {
        if (name.equals("clock") || name.equals("status_bar_clock")
                || name.contains("status_clock") || name.contains("clock_text")
                || cls.contains("statusbar.policy.clock") || cls.contains("statclock")) {
            return true;
        }
        return isXiaomiDevice() && !"big_time".equals(name) && !"horizontal_time".equals(name)
                && (cls.contains("miuiclock") || cls.contains("statusbar.views.clock"));
    }

    private static boolean looksLikeQsName(String name, String cls) {
        return name.equals("qs_footer_clock") || name.equals("oplus_qs_clock")
                || name.equals("big_time") || name.equals("horizontal_time")
                || name.equals("header_clock") || name.contains("qs_clock")
                || name.contains("bigtime") || name.contains("shade_clock")
                || cls.contains("qsclock") || cls.contains("notificationheaderclock")
                || cls.contains("miuinotificationheaderclock");
    }

    private static String resourceName(TextView view) {
        try {
            Resources resources = view.getResources();
            return resources.getResourceEntryName(view.getId()).toLowerCase(Locale.ROOT);
        } catch (Resources.NotFoundException ignored) {
            return "";
        }
    }

    /** 仅 DEBUG 构建：把含 clock/status 的 TextView 资源名打印一次，便于补全识别规则或排查。 */
    private static void logCandidate(TextView view) {
        if (!BuildConfig.DEBUG) {
            return;
        }
        String name = resourceName(view);
        CharSequence txt = view.getText();
        String text = txt == null ? "" : txt.toString();
        // 诊断探针：任何显示「数字:数字」时间格式的 TextView 都打印（定位真实状态栏时钟资源名）。
        if (text.matches(".*\\d{1,2}[:：]\\d{2}.*")
                && LOGGED_CANDIDATES.add("TIME|" + name + "|" + view.getClass().getName())) {
            XposedBridge.log(LOG_PREFIX + "TIMETV: " + name + " | "
                    + view.getClass().getName() + " text=[" + text + "]");
        }
        String className = view.getClass().getName();
        String searchable = (name + " " + className + " " + text).toLowerCase(Locale.ROOT);
        if (!(searchable.contains("clock") || searchable.contains("status")
                || searchable.contains("time") || searchable.contains("main"))) {
            return;
        }
        String key = name + "|" + className;
        if (LOGGED_CANDIDATES.add(key)) {
            XposedBridge.log(LOG_PREFIX + "candidate: " + key + " text=[" + view.getText() + "]");
        }
    }

    /**
     * 仅 DEBUG 构建的诊断探针：打印每一次「状态栏时钟 setText」的资源名/类名/文本/调用者链。
     *
     * <p>用途：当多个模块同时改状态栏时钟时，看 caller 就能知道「谁在我们上色之后又重设了文本」，
     * 从而定位颜色被覆盖的元凶。发布版（BuildConfig.DEBUG=false）不会打这些日志。</p>
     */
    private static void logProbeSetText(TextView view, Object text) {
        if (!BuildConfig.DEBUG) {
            return;
        }
        try {
            String res = resourceName(view);
            String cls = view.getClass().getName();
            String t = text instanceof CharSequence ? text.toString() : String.valueOf(text);
            StackTraceElement[] st = new Throwable().getStackTrace();
            StringBuilder caller = new StringBuilder();
            for (int i = 2; i < st.length && i < 9; i++) {
                if (i > 2) {
                    caller.append(" <- ");
                }
                caller.append(st[i].getClassName()).append('#').append(st[i].getMethodName());
            }
            XposedBridge.log(LOG_PREFIX + "PROBE setText res=" + res + " cls=" + cls
                    + " text=[" + t + "] caller=" + caller);
        } catch (Throwable ignored) {
            // 探针本身绝不影响主流程
        }
    }

    /** vc732: 这两类判断在每帧 draw 里按 View 身份缓存，避免反复 construct 类名/父链字符串。 */
    private static final Map<View, Boolean> SIC_ISLAND_VIEW_CACHE =
            Collections.synchronizedMap(new WeakHashMap<View, Boolean>());
    private static final Map<View, Boolean> SIC_HEADSUP_VIEW_CACHE =
            Collections.synchronizedMap(new WeakHashMap<View, Boolean>());
    /** vc807: a cached false is only valid for the same parent/root (notification views are recycled). */
    private static final Map<View, ViewParent> SIC_HEADSUP_PARENT_CACHE =
            Collections.synchronizedMap(new WeakHashMap<View, ViewParent>());
    private static final Map<View, View> SIC_HEADSUP_ROOT_CACHE =
            Collections.synchronizedMap(new WeakHashMap<View, View>());

    /** 资源名/类名是否落在「状态栏时钟」排除名单（锁屏/AOD/日期/分隔符/下拉面板无关控件）。 */
    /** vc731/vc807: heads-up wording used by AOSP, ColorOS and HyperOS. */
    private static boolean isHeadsUpNameToken(String text) {
        if (text == null || text.isEmpty()) return false;
        String s = text.toLowerCase(java.util.Locale.ROOT);
        // Keep StartSideExceptHeadsUpLayout out: it is a status-bar class, not a popup.
        return s.contains("headsupnotification") || s.contains("headsupwindow")
                || s.contains("heads_up_notification")
                || s.contains("headsupcontainerwindow") || s.contains("headsupstatusbarview")
                || s.contains("notificationcompactheadsup")
                || s.contains("notificationcontent") || s.contains("notificationrow")
                || s.contains("notificationheader") || s.contains("notificationtopline");
    }

    /** vc731: 通知抬头/弹窗（Heads-up）整棵视图树不参与状态图标上色与绘制接管。 */
    private static boolean isHeadsUpNotificationView(View v) {
        if (v == null) return false;
        Boolean cached = SIC_HEADSUP_VIEW_CACHE.get(v);
        ViewParent parent = v.getParent();
        View root = v.getRootView();
        View cachedRoot = SIC_HEADSUP_ROOT_CACHE.get(v);
        ViewParent cachedParent = SIC_HEADSUP_PARENT_CACHE.get(v);
        if (cached != null) {
            if (cached.booleanValue()) return true;
            // vc807: notification views are reused. A false cached before the view was
            // attached (or under its old row/shade root) must not survive a reparent.
            if (v.isAttachedToWindow() && parent == cachedParent && root == cachedRoot) {
                return false;
            }
        }
        boolean result = false;
        try {
            String cls = v.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            String res = statusIconResName(v).toLowerCase(java.util.Locale.ROOT);
            String parentChain = statusIconParentChain(v).toLowerCase(java.util.Locale.ROOT);
            String s = cls + " " + res + " " + parentChain;
            result = isHeadsUpNameToken(s) || isInsideNotificationRow(v);
            if (!result && root != null) {
                result = isHeadsUpNameToken(root.getClass().getName());
            }
        } catch (Throwable ignored) {
            result = false;
        }
        SIC_HEADSUP_VIEW_CACHE.put(v, Boolean.valueOf(result));
        SIC_HEADSUP_PARENT_CACHE.put(v, parent);
        SIC_HEADSUP_ROOT_CACHE.put(v, root);
        return result;
    }

    /** vc807: human-readable reason for the headsUpCheck diagnostic. */
    private static String headsUpReason(View v) {
        try {
            String s = (v.getClass().getName() + " " + statusIconResName(v) + " "
                    + statusIconParentChain(v)).toLowerCase(java.util.Locale.ROOT);
            if (s.contains("headsupcontainerwindow")) return "headsup-container-window";
            if (s.contains("notificationcompactheadsup")) return "compact-headsup-template";
            if (s.contains("headsupstatusbarview")) return "headsup-statusbar-view";
            if (s.contains("headsupnotification") || s.contains("headsupwindow")
                    || s.contains("heads_up_notification")) return "headsup-window";
            if (s.contains("notificationrow") || s.contains("notificationcontent")
                    || s.contains("notificationheader") || s.contains("notificationtopline")) {
                return "notification-row";
            }
            if (isInsideNotificationRow(v)) return "notification-child";
            View root = v.getRootView();
            if (root != null && isHeadsUpNameToken(root.getClass().getName())) return "headsup-root";
        } catch (Throwable ignored) {
        }
        return "unknown";
    }

    /** vc728: 灵动岛/胶囊/胶囊 App 图标整棵视图树不参与状态图标上色与绘制接管。 */
    private static boolean isDynamicIslandView(View v) {
        if (v == null) return false;
        Boolean cached = SIC_ISLAND_VIEW_CACHE.get(v);
        if (cached != null) return cached.booleanValue();
        boolean result = false;
        try {
            String cls = v.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            String res = statusIconResName(v).toLowerCase(java.util.Locale.ROOT);
            String parent = statusIconParentChain(v).toLowerCase(java.util.Locale.ROOT);
            String s = cls + " " + res + " " + parent;
            result = s.contains("capsule") || s.contains("seeding")
                    || s.contains("dynamic_icon") || s.contains("dynamiccontent")
                    || s.contains("island") || s.contains("circleimagelottie")
                    || s.contains("circleimageview")
                    // vc734: 小米 HyperOS 灵动岛的 ongoing activity chip / 媒体区也一并排除。
                    || s.contains("ongoing") || s.contains("chip")
                    || s.contains("marquee") || s.contains("media")
                    // vc730: 小米 HyperOS 灵动岛/焦点通知闹钟（07:54再响 / 闹钟再响 / 07:54:31）。
                    // focus_title 是「07:54」，focus_content 是「闹钟再响」，island_title 是「07:54再响」，
                    // 都在 TimerTextEffectView 里，既不是状态栏时钟，也不该被加秒或上色。
                    || s.contains("timertexteffect") || s.contains("texteffect")
                    || s.contains("focus_title") || s.contains("focus_content")
                    // vc730: 锁屏闹钟/计时器也是 Chronometer，整棵闹钟视图不做状态图标接管。
                    || s.contains("chronometer") || s.contains("alarm_display")
                    || s.contains("alarm");
        } catch (Throwable ignored) {
            result = false;
        }
        SIC_ISLAND_VIEW_CACHE.put(v, Boolean.valueOf(result));
        return result;
    }

    /** vc724: 闹钟/计时器 chip 与 SimpleMarqueeView 不是可接管的时钟。 */
    private static boolean isAlarmUiView(TextView view) {
        if (view == null) return false;
        String name = resourceName(view).toLowerCase(Locale.ROOT);
        String cls = view.getClass().getName().toLowerCase(Locale.ROOT);
        return name.contains("ongoing_activity_chip_time") || name.contains("chip_time")
                || name.contains("simplemarquee") || cls.contains("simplemarquee")
                || cls.contains("chronometer")
                // vc730: 小米 HyperOS 灵动岛/焦点通知闹钟时间。
                || name.contains("focus_title") || name.contains("focus_content")
                || name.contains("island_title") || cls.contains("timertexteffect")
                // vc730: 锁屏闹钟/计时器（Chronometer alarm_display）和其他 alarm 文本。
                || name.contains("alarm") || cls.contains("alarm");
    }

    private static boolean isClockNameExcluded(String name, String className) {
        return name.contains("keyguard") || name.contains("lockscreen")
                || name.contains("simplemarquee") || className.contains("simplemarquee")
                || name.contains("capsule") || className.contains("capsule")
                || name.contains("seeding") || className.contains("seeding")
                || name.contains("dynamic_icon") || className.contains("dynamiccontent")
                || name.contains("island") || className.contains("circleimagelottie")
                || name.contains("ongoing_activity_chip_time") || name.contains("chip_time")
                || className.contains("chronometer")
                // vc730: 小米 HyperOS 灵动岛/焦点通知时间（focus_title / island_title），不是状态栏时钟。
                || name.contains("focus_title") || name.contains("focus_content")
                || name.contains("island_title") || className.contains("timertexteffect")
                || name.contains("aod") || name.contains("date")
                || name.contains("separator") || name.startsWith("no_carrier")
                || name.contains("shade_") || name.contains("quick_setting")
                || name.contains("header_clock")
                // 三星 One UI 下拉面板时钟全家：QSClockIndicatorView（res=clock！）/ QSClockHeaderView /
                // QSClockPanelView / QSClockPopOverImmersiveView，都不是状态栏时钟。
                // ⚠️ QSClockIndicatorView 的资源名就是 clock，仅靠 name.equals("clock") 会误中它，
                // 导致 sClockView 指向面板时钟（关闭时 0 尺寸）→ 长按命中区为空。
                || className.contains("qsclock")
                || className.contains("keyguard") || className.contains("aod");
    }

    /**
     * 自动检测：记录一个候选时钟视图。仅当文本当前显示「数字:数字」时间格式、
     * 且资源名/类名不在排除名单里才收录，供诊断候选清单发布使用。
     */
    private static void recordCandidate(TextView view) {
        try {
            if (isHeadsUpNotificationView(view) || isDynamicIslandView(view)
                    || isAlarmUiView(view)) {
                return;
            }
            CharSequence txt = view.getText();
            String text = txt == null ? "" : txt.toString();
            if (!text.matches(".*\\d{1,2}[:：]\\d{2}.*")) {
                return;
            }
            String name = resourceName(view);
            String className = view.getClass().getName().toLowerCase(Locale.ROOT);
            if (isClockNameExcluded(name, className)) {
                return;
            }
            // 去重：若已收录同一视图实例则跳过（CopyOnWriteArrayList，O(n) 但 n 很小）。
            for (WeakReference<TextView> ref : sClockCandidates) {
                if (ref.get() == view) {
                    return;
                }
            }
            pruneClockCandidates();
            sClockCandidates.add(new WeakReference<>(view));
            // vc363：测试卡片清单只在测试包登记/发布；正式包不写 clock_test_list。
            if (BuildConfig.ENABLE_DIAGNOSTICS) {
                // vc794 L3: bound stale clock metadata (views can be recreated indefinitely).
                if (sClockInfo.size() >= 128) sClockInfo.clear();
                sClockInfo.put(clockKey(view), clockLabel(view));
                if (view.getContext() != null) {
                    publishClockList(view.getContext().getContentResolver());
                }
            }
        } catch (Throwable ignored) {
            // 记录失败不影响系统
        }
    }

    /**
     * vc361：跨 ROM 通知栏时间探针。放宽资源名/类名白名单，只按「时间文本 + 下拉面板结构」
     * 收集疑似时钟，供诊断兜底；绝不写 sClockView、绝不参与状态栏触摸。
     */
    private static void rememberQsTimeProbe(TextView view) {
        try {
            if (view == null || isHeadsUpNotificationView(view)
                    || isDynamicIslandView(view) || isAlarmUiView(view)
                    || isInsideNotificationRow(view)
                    || !looksLikeTimeText(view.getText())
                    || isStatusBarClock(view) || isInsideKeyguard(view)
                    || isDateLikeText(view.getText())) {
                return;
            }
            // setText 时视图可能尚未 attach；onDraw 时 isInsideShade 可靠。两者取其一。
            if (!isInsideShade(view) && qsMatchReason(view).isEmpty()) {
                return;
            }
            for (WeakReference<TextView> ref : QS_TIME_PROBES) {
                if (ref.get() == view) {
                    return;
                }
            }
            java.util.Iterator<WeakReference<TextView>> it = QS_TIME_PROBES.iterator();
            while (it.hasNext() && it.next().get() == null) {
                it.remove();
            }
            while (QS_TIME_PROBES.size() >= 80) {
                QS_TIME_PROBES.remove(0);
            }
            QS_TIME_PROBES.add(new WeakReference<>(view));
            if (BuildConfig.DEBUG) {
                XposedBridge.log(LOG_PREFIX + "QS PROBE add res=" + resourceName(view)
                        + " cls=" + view.getClass().getName()
                        + " text=[" + view.getText() + "]"
                        + " match=" + qsMatchReason(view));
            }
        } catch (Throwable ignored) {
            // 诊断探针绝不影响 SystemUI
        }
    }

    /** vc361：该视图是否已在跨 ROM 探针池里。 */
    private static boolean isQsTimeProbe(TextView view) {
        if (view == null) {
            return false;
        }
        for (WeakReference<TextView> ref : QS_TIME_PROBES) {
            if (ref.get() == view) {
                return true;
            }
        }
        return false;
    }

    /** vc361：只认「数字:数字」形态，容忍零宽标记与空格，不看资源名/类名。 */
    private static boolean looksLikeTimeText(CharSequence text) {
        if (TextUtils.isEmpty(text)) {
            return false;
        }
        String s = text.toString().replace("\u200B", "").replace("\u200C", "")
                .replace(" ", "").replace("\u00A0", "");
        return s.matches(".*\\d{1,2}[:：]\\d{2}.*");
    }

    /**
     * vc361：跨 ROM 面板时钟通用兜底识别。严格排除状态栏/锁屏/日期；必须位于下拉面板祖先链中，
     * 并满足「大字号」或「资源/类名强特征」，避免把通知里的小时间戳误判为面板大钟。
     */
    private static String qsGenericMatchReason(TextView view) {
        try {
            if (view == null || isStatusBarClock(view) || isInsideKeyguard(view)) {
                return "";
            }
            CharSequence t = view.getText();
            if (isDateLikeText(t) || !looksLikeTimeText(t)) {
                return "";
            }
            if (!isInsideShade(view)) {
                return "";
            }
            String name = resourceName(view);
            String cls = view.getClass().getName().toLowerCase(Locale.ROOT);
            String searchable = (name + " " + cls).toLowerCase(Locale.ROOT);
            if (searchable.contains("clock") || searchable.contains("qsclock")
                    || searchable.contains("big_time") || searchable.contains("bigtime")
                    || searchable.contains("quick") || searchable.contains("controlcenter")
                    || searchable.contains("center") || searchable.contains("header")) {
                return "shade-time-name:" + name + "|" + cls;
            }
            float density = view.getResources().getDisplayMetrics().density;
            float sp = view.getTextSize() / Math.max(0.01f, density);
            if (sp >= 20f) {
                return "shade-time-large:" + name + "|" + cls;
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static boolean isSystemUiProcess(String processName) {
        // AOSP 把锁屏 UI 放在主进程；ColorOS 用独立的 :ui 进程；其它 ROM 也可能把通知栏做成
        // :qs / :shade / :notification 子进程。只放行 SystemUI 自家进程，不碰第三方进程。
        if (processName == null) {
            return false;
        }
        return SYSTEM_UI.equals(processName)
                || processName.startsWith(SYSTEM_UI + ":ui")
                || processName.startsWith(SYSTEM_UI + ":qs")
                || processName.startsWith(SYSTEM_UI + ":shade")
                || processName.startsWith(SYSTEM_UI + ":notification");
    }

    private static boolean isOplusDevice() {
        String vendor = (Build.MANUFACTURER + " " + Build.BRAND).toLowerCase(Locale.ROOT);
        return vendor.contains("oneplus") || vendor.contains("oppo")
                || vendor.contains("realme") || vendor.contains("oplus");
    }

    /** 小米 / 红米 / POCO（HyperOS）。用于等宽数字等小米专属适配。 */
    private static boolean isXiaomiDevice() {
        String vendor = (Build.MANUFACTURER + " " + Build.BRAND).toLowerCase(Locale.ROOT);
        return vendor.contains("xiaomi") || vendor.contains("redmi")
                || vendor.contains("poco");
    }

    /**
     * 屏幕是否处于交互（亮屏解锁）状态。
     *
     * <p>熄屏时状态栏不可见，每秒 setText + invalidate 纯属浪费；此时暂停刷新，
     * 亮屏后由 1 秒轮询立即恢复。取不到状态时按「亮屏」处理（宁可多刷新一次）。
     * 注：API 20 起 {@code isInteractive()} 公开可用，minSdk=29 无需版本判断。</p>
     */
    private static boolean isInteractive(Context context) {
        try {
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            return pm == null || pm.isInteractive();
        } catch (Throwable ignored) {
            return true;
        }
    }

    /**
     * 模块自保护：记录一次 hook 异常。若在同一时间窗口内异常次数超过阈值，
     * 自动停用本模块的全部 hook 逻辑（置 {@code sSelfDisabled}），避免把 SystemUI 反复拖崩、
     * 触发 LSPosed 安全模式。恢复只需重启 SystemUI。
     */
    private static void noteHookError(Throwable t) {
        if (sSelfDisabled) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now - sErrorWindowStart > SELF_PROTECT_WINDOW_MS) {
            sErrorWindowStart = now;
            sErrorCount = 0;
        }
        sErrorCount++;
        if (sErrorCount >= SELF_PROTECT_MAX_ERRORS) {
            sSelfDisabled = true;
            if (BuildConfig.DEBUG) {
                XposedBridge.log(LOG_PREFIX + "SELF-DISABLED after " + sErrorCount
                        + " hook errors in last " + SELF_PROTECT_WINDOW_MS + "ms: " + t);
            } else {
                XposedBridge.log(LOG_PREFIX + "SELF-DISABLED after repeated hook errors");
            }
        } else if (BuildConfig.DEBUG) {
            XposedBridge.log(LOG_PREFIX + "hook error #" + sErrorCount + ": " + t);
        }
    }

    // ==================================================================
    // 配置写入：设置页（普通应用进程）没有 WRITE_SECURE_SETTINGS，
    // 由 SystemUI 进程（系统应用，天然具备该权限）代写。
    // ==================================================================

    /**
     * 只注册一次：接收设置页发来的改色 / 改手势广播，并在 SystemUI 进程内写 Secure。
     *
     * <p>{@code UnspecifiedRegisterReceiverFlag}：API &lt; 33 没有 RECEIVER_EXPORTED 重载，
     * 该分支已按版本显式分流；且所有广播都以 signature 级 {@code CONFIG_PERMISSION} 作为
     * {@code broadcastPermission} 保护，非本模块签名的应用无法投递。</p>
     */
    @android.annotation.SuppressLint("UnspecifiedRegisterReceiverFlag")
    /** vc607: 解锁/亮屏后延迟补一次前后缀（等 SystemUI 完成文本重建与布局）。 */
    /**
     * vc609: 解锁瞬间视图常常还没被角色分类器判为 writable（unlockBefore/After 都是纯时间），
     * 普通回补会被角色守卫挡掉。这里只对「确实是状态栏时钟 + 文本像时钟 + 前后缀开启」的视图
     * 直接重建一次文本；幂等（相同就不写）。
     */
    private static boolean forceMarkOnUnlock(TextView view) {
        return rebuildMarkNow(view, false);
    }

    /** vc610: force=true 时即使文字字符相同也重写 Span（颜色变了但字符没变）。 */
    private static boolean rebuildMarkNow(TextView view, boolean force) {
        try {
            if (view == null || !sMarkOn || !isClockEnabled(view) || !isStatusBarClock(view)) {
                return false;
            }
            CharSequence base = BASE_TEXT.get(view);
            if (base == null || !looksLikeClockText(base)) {
                base = view.getText();
            }
            if (!looksLikeClockText(base)) {
                return false;
            }
            int[] ts = new int[1];
            int[] te = new int[1];
            boolean[] dc = new boolean[1];
            int[] ms = new int[1];
            int[] me = new int[1];
            int[] gs = new int[1];
            SpannableStringBuilder sb = buildClockText(view, base, secondsOn(), ts, te, dc, ms, me, gs);
            applySuffixGap(view, sb, gs[0], ms[0]);
            APPLYING_STYLE.set(true);
            try {
                applyDigitColors(sb, view, ts[0], te[0]);
                if (!dc[0]) {
                    styleMark(sb, view, ms[0], me[0]);
                }
            } finally {
                APPLYING_STYLE.set(false);
            }
            if (!force && TextUtils.equals(view.getText(), sb)) {
                return false;
            }
            WRITING_CLOCK.set(true);
            try {
                view.setText(sb);
            } finally {
                WRITING_CLOCK.set(false);
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** vc793 M4: one cancellable task for unlock/screen-on reapply; no Handler storm. */
    private static final long[] UNLOCK_REAPPLY_DELAYS = new long[]{350L, 1200L, 2500L};
    private static Runnable sUnlockReapplyTask;

    private static void reapplyMarkAfterUnlock() {
        try {
            if (sUnlockReapplyTask == null) {
                sUnlockReapplyTask = new Runnable() {
                    @Override
                    public void run() {
                    try {
                        if (BuildConfig.DEBUG) {
                            XposedBridge.log(LOG_PREFIX + "UNLOCK-REAPPLY: markOn=" + sMarkOn
                                    + " secondsOn=" + secondsOn() + " clockView="
                                    + (sClockView == null ? "null" : resourceName(sClockView)));
                        }
                        if (!sMarkOn) {
                            return;
                        }
                        java.util.List<TextView> views = new java.util.ArrayList<>();
                        if (sClockView != null) {
                            views.add(sClockView);
                        }
                        for (WeakReference<TextView> ref : sClockCandidates) {
                            TextView v = ref.get();
                            if (v != null) {
                                views.add(v);
                            }
                        }
                        boolean recorded = false;
                        for (TextView v : views) {
                            if (v == null) {
                                continue;
                            }
                            boolean bar = isStatusBarClock(v);
                            boolean enabled = isClockEnabled(v);
                            String before = v.getText() == null ? "" : v.getText().toString();
                            boolean first = !recorded && bar;
                            if (first) {
                                recorded = true;
                                sUnlockAt = System.currentTimeMillis();
                                sUnlockBefore = before;
                                sUnlockBar = true;
                                sUnlockEnabled = enabled;
                                sUnlockCount++;
                            }
                            if (BuildConfig.DEBUG) {
                                XposedBridge.log(LOG_PREFIX + "UNLOCK-VIEW: text=[" + v.getText()
                                        + "] bar=" + bar + " enabled=" + enabled
                                        + " attached=" + v.isAttachedToWindow()
                                        + " w=" + v.getWidth() + " h=" + v.getHeight());
                            }
                            if (!enabled || !bar) {
                                continue;
                            }
                            if (secondsOn()) {
                                refreshClock(v);
                            } else {
                                applyRedToBaseText(v);
                                String mid = v.getText() == null ? "" : v.getText().toString();
                                if (mid.trim().equals(before.trim())) {
                                    forceMarkOnUnlock(v);
                                }
                            }
                            if (first) {
                                String after = v.getText() == null ? "" : v.getText().toString();
                                sUnlockAfter = after;
                                if (!after.trim().equals(before.trim())) {
                                    sUnlockWrote = true;
                                }
                            }
                            if (BuildConfig.DEBUG) {
                                XposedBridge.log(LOG_PREFIX + "UNLOCK-AFTER: text=[" + v.getText()
                                        + "]");
                            }
                        }
                    } catch (Throwable ignored) {
                        // 补写失败不影响时钟显示
                    }
                    }
                };
            }
            android.os.Handler h = qsHandler();
            if (h == null) return;
            h.removeCallbacks(sUnlockReapplyTask);
            for (long delay : UNLOCK_REAPPLY_DELAYS) {
                h.postDelayed(sUnlockReapplyTask, delay);
            }
        } catch (Throwable ignored) {
            // 注册失败保持系统原样
        }
    }

    private static void registerConfigReceiver(final Context context) {
        if (sConfigReceiverRegistered) {
            return;
        }
        synchronized (CONFIG_RECEIVER_LOCK) {
            if (sConfigReceiverRegistered) {
                return;
            }
            try {
                // 首次安装（Secure 里没有显秒键）时主动写入开启，保证状态栏时间默认显示秒数。
                // 已有关键（用户显式关闭过）则尊重用户选择，不覆盖。
                try {
                    ContentResolver cr0 = context.getContentResolver();
                    if (Settings.Secure.getInt(cr0, ClockSecondsConfig.MODULE_SECONDS_KEY, -1)
                            == -1) {
                        ClockSecondsConfig.setEnabled(cr0, true);
                    }
                    // ColorOS 17：把显秒开关同步到系统原生键（非 ColorOS 17 时内部直接返回）。
                    mirrorNativeSeconds(cr0, ClockSecondsConfig.isEnabled(cr0));
                    // 测试卡片：启动时加载用户对候选时钟的启用选择，并发布一次当前清单。
                    sClockEnabled = loadClockEnabledMap(cr0);
                    if (BuildConfig.ENABLE_DIAGNOSTICS) {
                        publishClockList(cr0);
                    }
                    // 激活检测：写入心跳时间戳，供设置页兜底判定模块已注入 SystemUI。
                    ClockSecondsConfig.writeActiveHeartbeat(cr0,
                            BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE);
                    noteSecondsEvent("module_start", ClockSecondsConfig.MODULE_ACTIVE_KEY,
                            -1, BuildConfig.VERSION_CODE, "systemui_start");
                } catch (Throwable ignored) {
                    // 写入失败不影响后续注册
                }
                IntentFilter filter = new IntentFilter();
                filter.addAction(ClockSecondsConfig.ACTION_SET_HOUR_COLOR);
                filter.addAction(ClockSecondsConfig.ACTION_SET_HOUR_COLOR_ENABLED);
                filter.addAction(ClockSecondsConfig.ACTION_SET_FLOAT_PREVIEW_ENABLED);
                filter.addAction(ClockSecondsConfig.ACTION_SET_FONT_FEATURE_MODE);
                filter.addAction(ClockSecondsConfig.ACTION_SET_DIGIT_COLOR);
                filter.addAction(ClockSecondsConfig.ACTION_SET_ADAPTIVE_COLOR);
                filter.addAction(ClockSecondsConfig.ACTION_SET_DIGIT_LIGHT_COLOR);
                filter.addAction(ClockSecondsConfig.ACTION_SET_GRADIENT_LIGHT_COLOR);
                filter.addAction(ClockSecondsConfig.ACTION_SET_DIGIT_COLORS_BATCH);
                filter.addAction(ClockSecondsConfig.ACTION_SET_DIGIT_LIGHT_COLORS_BATCH);
                filter.addAction(ClockSecondsConfig.ACTION_SET_GRADIENT);
                filter.addAction(ClockSecondsConfig.ACTION_SET_GRADIENT_COLOR);
                filter.addAction(ClockSecondsConfig.ACTION_SET_GRADIENT_DIRECTION);
        filter.addAction(ClockSecondsConfig.ACTION_SWITCH_THEME);
                filter.addAction(ClockSecondsConfig.ACTION_SET_MARK);
                filter.addAction(ClockSecondsConfig.ACTION_SET_QS_CLOCK);
                filter.addAction(ClockSecondsConfig.ACTION_SET_STATUS_ICON_GRADIENT);
        filter.addAction(ClockSecondsConfig.ACTION_SET_CLOCK_BOLD);
        filter.addAction(ClockSecondsConfig.ACTION_SET_TASKS);
        filter.addAction(ClockSecondsConfig.ACTION_SET_TOAST_TEXT);
                filter.addAction(ClockSecondsConfig.ACTION_SET_GESTURE);
                filter.addAction(ClockSecondsConfig.ACTION_SET_ENABLED);
                // vc363：时钟探测（测试）动作只留在测试包。
                if (BuildConfig.ENABLE_DIAGNOSTICS) {
                    filter.addAction(ClockSecondsConfig.ACTION_REFRESH_CLOCK_LIST);
                }
                filter.addAction(ClockSecondsConfig.ACTION_SYNC_TIME);
                filter.addAction(ClockSecondsConfig.ACTION_SET_NET_OFFSET);
                if (BuildConfig.ENABLE_DIAGNOSTICS) {
                    filter.addAction(ClockSecondsConfig.ACTION_SET_CLOCK_TEST);
                }
                filter.addAction(ClockSecondsConfig.ACTION_RESTART_SYSTEMUI);
                if (BuildConfig.ENABLE_DIAGNOSTICS) {
                    filter.addAction(ClockSecondsConfig.ACTION_RUN_DIAGNOSTIC);
                }
                filter.addAction(ClockSecondsConfig.ACTION_PING_MODULE);
        // 系统时间/时区/日期被改：任务窗口与定时器都是按旧时间算的，必须整份重算。
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        filter.addAction(Intent.ACTION_DATE_CHANGED);
        // vc607: 解锁/亮屏后系统重建时钟文本但不再 setText，也不一定有 onDraw；
        // 收广播后主动补一次前后缀，避免「必须切界面才出现」。
        filter.addAction(Intent.ACTION_USER_PRESENT);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        // vc656: AOD 在息屏后才出现，补 SCREEN_OFF 触发锁屏/AOD 电池捕获。
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        // vc809: rotation changes the config; re-apply immediately instead of waiting
        // for the 1s status-icon ticker (the old behaviour left icons纯色 for seconds).
        filter.addAction(Intent.ACTION_CONFIGURATION_CHANGED);
                BroadcastReceiver receiver = new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context ctx, Intent intent) {
                        try {
                            String action = intent.getAction();
                            ContentResolver cr = ctx.getContentResolver();
                            if (Intent.ACTION_USER_PRESENT.equals(action)
                                    || Intent.ACTION_SCREEN_ON.equals(action)) {
                                reapplyMarkAfterUnlock();
                                // vc789: 诊断包亮屏后仅采样留证；正式包不做，也不再声称“应用高对比”。
                                if (BuildConfig.ENABLE_DIAGNOSTICS) {
                                    scheduleLockscreenBatteryCapture();
                                }
                                return;
                            }
                            if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                                // vc789: 诊断包息屏后延后采样 AOD 电量；正式包不做。
                                if (BuildConfig.ENABLE_DIAGNOSTICS) {
                                    scheduleLockscreenBatteryCapture(1200L);
                                }
                                return;
                            }
                            if (Intent.ACTION_CONFIGURATION_CHANGED.equals(action)) {
                                scheduleStatusIconOrientationReflow();
                                return;
                            }
                            if (Intent.ACTION_TIME_CHANGED.equals(action)
                                    || Intent.ACTION_TIMEZONE_CHANGED.equals(action)
                                    || Intent.ACTION_DATE_CHANGED.equals(action)) {
                                // 改系统时间后，已排的 Handler 定时器仍按旧时间点等待（postDelayed 走
                                // uptimeMillis），窗口状态也是旧时间算的 → 任务永远不会在正确时刻触发。
                                // 这里立刻重算窗口并按新时间重排下一次翻转（用户实测「提前 2 分钟开秒」不生效即此因）。
                                reloadTasks(ctx);
                                return;
                            }
                            if (ClockSecondsConfig.ACTION_SET_TOAST_TEXT.equals(action)) {
            // 只存文案，不涉及配置；设置页每次回到前台都会推一次，覆盖语言切换后的旧文案。
            sToastTaskText = intent.getStringExtra(ClockSecondsConfig.EXTRA_TOAST_TEXT);
            return;
        }
        if (ClockSecondsConfig.ACTION_SET_HOUR_COLOR.equals(action)) {
                                // 旧接口：等同「设置 0 号位（时十）颜色」，兼容老的设置页广播。
                                ClockSecondsConfig.setDigitColor(cr, 0, intent.getIntExtra(
                                        ClockSecondsConfig.EXTRA_COLOR, HOUR_COLOR_FALLBACK));
                                reloadDigitColors(ctx);
                                sFloatHourColor = sDigitColors[0];
                                refreshClockNow();
                            } else if (ClockSecondsConfig.ACTION_SET_DIGIT_COLOR.equals(action)) {
                                // 新接口：任意一位数字取色（slot 见 ClockSecondsConfig.slotOfChar）。
                                int slot = intent.getIntExtra(ClockSecondsConfig.EXTRA_SLOT, 0);
                                ClockSecondsConfig.setDigitColor(cr, slot, intent.getIntExtra(
                                        ClockSecondsConfig.EXTRA_COLOR,
                                        ClockSecondsConfig.DIGIT_COLOR_FOLLOW));
                                reloadDigitColors(ctx);
                                sFloatHourColor = sDigitColors[0];
                                refreshClockNow();
                            } else if (ClockSecondsConfig.ACTION_SET_ADAPTIVE_COLOR.equals(action)) {
                                // 明暗自适应总开关（issue #11）：重读缓存后立即刷新。
                                ClockSecondsConfig.setAdaptiveColorEnabled(cr, intent.getIntExtra(
                                        ClockSecondsConfig.EXTRA_ENABLED, 1) == 1);
                                reloadDigitColors(ctx);
                                refreshClockNow();
                            } else if (ClockSecondsConfig.ACTION_SWITCH_THEME.equals(action)) {
                                // t28：设置页暗/浅页签 → 切换手机系统全局主题。SystemUI 特权上下文：
                                // 先试 UiModeManager.setNightMode（需 MODIFY_DAY_NIGHT_MODES，AOSP
                                // SystemUI privapp 默认持有；ColorOS 可能拒绝），异常/失败回落
                                // Settings.Secure.UI_NIGHT_MODE 直写（SystemUI 持 WRITE_SECURE_SETTINGS）。
                                // 切换后本模块 uiMode 检测（isLightBackground）自动选对应调色板。
                                boolean toNight = intent.getBooleanExtra(
                                        ClockSecondsConfig.EXTRA_NIGHT, false);
                                switchSystemTheme(ctx, toNight);
                                // vc793 M20: original text/filter colours belong to the old theme;
                                // drop them so the next tint samples the new theme colour.
                                STATUS_ICON_ORIG_TEXT_COLORS.clear();
                                ORIG_STATUS_COLOR_FILTERS.clear();
                            } else if (ClockSecondsConfig.ACTION_SET_DIGIT_LIGHT_COLOR.equals(action)) {
                                // U-20261116b + U-20261116x：FOLLOW(0) = 浅色下跟随系统文字色
                                // （副键写 "0"，effectiveSlotColor 解析为 FOLLOW 交给渲染路径）；
                                // 副键 null 表示「未设置回落常规键」。旧语义（0=清除/回落常规键）作废。
                                int slot = intent.getIntExtra(ClockSecondsConfig.EXTRA_SLOT, 0);
                                int color = intent.getIntExtra(
                                        ClockSecondsConfig.EXTRA_COLOR,
                                        ClockSecondsConfig.DIGIT_COLOR_FOLLOW);
                                ClockSecondsConfig.setDigitLightColor(cr, slot, color);
                                // U-20261115⑩：主动设置浅色副键 = 启用浅色调色板（此后浅色系统优先用副键）。
                                ClockSecondsConfig.setLightPaletteUsed(cr, true);
                                reloadDigitColors(ctx);
                                refreshClockNow();
                            } else if (ClockSecondsConfig.ACTION_SET_GRADIENT_LIGHT_COLOR.equals(action)) {
                                // 渐变色标浅色副键（issue #11；t6 扩 0..3）：AUTO = 清除（回落常规键 / AUTO）。
                                int stopIndex = intent.getIntExtra(
                                        ClockSecondsConfig.EXTRA_SLOT, 0);
                                if (stopIndex < 0 || stopIndex >= ClockSecondsConfig.GRADIENT_STOP_COUNT) {
                                    stopIndex = stopIndex == 1 ? 1 : 0;   // 旧调用方 slot 0/1 兼容
                                }
                                int color = intent.getIntExtra(
                                        ClockSecondsConfig.EXTRA_COLOR,
                                        ClockSecondsConfig.GRADIENT_COLOR_AUTO);
                                boolean autoLight = color == ClockSecondsConfig.GRADIENT_COLOR_AUTO;
                                ClockSecondsConfig.setGradientStopLightColor(cr, stopIndex,
                                        autoLight ? null : color);
                                if (!autoLight) {
                                    // U-20261115⑩：主动设置浅色副键 = 启用浅色调色板。
                                    ClockSecondsConfig.setLightPaletteUsed(cr, true);
                                }
                                reloadDigitColors(ctx);
                                refreshClockNow();
                            } else if (ClockSecondsConfig.ACTION_SET_DIGIT_COLORS_BATCH.equals(action)) {
                                // 高级设置「我的预设」整组应用：一次写六位，只刷一次，避免逐位广播闪烁。
                                String csv = intent.getStringExtra(ClockSecondsConfig.EXTRA_COLORS);
                                if (csv != null) {
                                    try {
                                        String[] parts = csv.split(",");
                                        int[] colors = new int[parts.length];
                                        for (int i = 0; i < parts.length; i++) {
                                            colors[i] = Integer.parseInt(parts[i].trim());
                                        }
                                        ClockSecondsConfig.setDigitColorsBatch(cr, colors);
                                    } catch (NumberFormatException ignored) {
                                        // 非法 CSV 忽略整包
                                    }
                                    reloadDigitColors(ctx);
                                    sFloatHourColor = sDigitColors[0];
                                    refreshClockNow();
                                }
                            } else if (ClockSecondsConfig.ACTION_SET_DIGIT_LIGHT_COLORS_BATCH.equals(action)) {
                                // U-20261117a：浅色页签「我的预设」整组应用——写六位浅色副键
                                // （0 = 浅色下跟随系统文字色），并启用浅色调色板；一次写六位只刷一次。
                                String csvL = intent.getStringExtra(ClockSecondsConfig.EXTRA_COLORS);
                                if (csvL != null) {
                                    try {
                                        String[] partsL = csvL.split(",");
                                        int[] colorsL = new int[partsL.length];
                                        for (int i = 0; i < partsL.length; i++) {
                                            colorsL[i] = Integer.parseInt(partsL[i].trim());
                                        }
                                        ClockSecondsConfig.setDigitLightColorsBatch(cr, colorsL);
                                    } catch (NumberFormatException ignored) {
                                        // 非法 CSV 忽略整包
                                    }
                                    ClockSecondsConfig.setLightPaletteUsed(cr, true);
                                    reloadDigitColors(ctx);
                                    refreshClockNow();
                                }
                            } else if (ClockSecondsConfig.ACTION_SET_GRADIENT.equals(action)) {
                                // 渐变总开关：只改配置，重读缓存后立刻刷新一次时钟。
                                ClockSecondsConfig.setGradientEnabled(cr, intent.getIntExtra(
                                        ClockSecondsConfig.EXTRA_ENABLED, 1) == 1);
                                reloadDigitColors(ctx);
                                refreshClockNow();
                            } else if (ClockSecondsConfig.ACTION_SET_TASKS.equals(action)) {
                                if (BuildConfig.DEBUG) {
                                    XposedBridge.log(LOG_PREFIX + "SET_TASKS rcvd len="
                                            + String.valueOf(intent.getStringExtra(ClockSecondsConfig.EXTRA_TASKS) == null
                                            ? -1 : intent.getStringExtra(ClockSecondsConfig.EXTRA_TASKS).length()));
                                }
                                // 自定义任务整份覆盖写：设置页每次改动都发全量列表，这里直接落盘再重算窗口。
                                ClockSecondsConfig.setTasksJson(cr, intent.getStringExtra(
                                        ClockSecondsConfig.EXTRA_TASKS));
                                reloadTasks(ctx);
                                refreshClockNow();
                            } else if (ClockSecondsConfig.ACTION_SET_GRADIENT_COLOR.equals(action)) {
                                // 渐变色标颜色（t6：EXTRA_SLOT 0..3 = 起点/中间2/中间3/终点；
                                // 旧 0/1 语义不变）：取色即生效。AUTO = 清除自定义。
                                int stopIndex = intent.getIntExtra(
                                        ClockSecondsConfig.EXTRA_SLOT, 0);
                                if (stopIndex < 0 || stopIndex >= ClockSecondsConfig.GRADIENT_STOP_COUNT) {
                                    stopIndex = stopIndex == 1 ? 1 : 0;   // 旧调用方 slot 0/1 兼容
                                }
                                ClockSecondsConfig.setGradientStopColor(cr, stopIndex,
                                        intent.getIntExtra(ClockSecondsConfig.EXTRA_COLOR,
                                                ClockSecondsConfig.GRADIENT_COLOR_AUTO));
                                reloadDigitColors(ctx);
                                refreshClockNow();
                            } else if (ClockSecondsConfig.ACTION_SET_GRADIENT_DIRECTION.equals(action)) {
                                // 渐变方向（t6 十方向 0..9；旧 0/1/2 语义不变）：切换即生效。
                                ClockSecondsConfig.setGradientDirection(cr,
                                        intent.getIntExtra(ClockSecondsConfig.EXTRA_DIRECTION, 0));
                                reloadDigitColors(ctx);
                                refreshClockNow();
                            } else if (ClockSecondsConfig.ACTION_SET_QS_CLOCK.equals(action)) {
                                // 通知栏（下拉面板）时间开关：开启后面板时间与状态栏完全一致
                                // （显秒 + 同款颜色 / 渐变）；关闭时把手里面板时钟恢复成系统原样。
                                boolean qsOn = intent.getIntExtra(
                                        ClockSecondsConfig.EXTRA_ENABLED, 0) == 1;
                                ClockSecondsConfig.setQsClockEnabled(cr, qsOn);
                                sQsClockOn = qsOn;
                                if (!qsOn) {
                                    disableQsClocks();
                                } else {
                                    reloadDigitColors(ctx);
                                    refreshClockNow();
                                }
                            } else if (ClockSecondsConfig.ACTION_SET_STATUS_ICON_GRADIENT.equals(action)) {
                                // vc401：状态栏图标整排渐变开关——开时立即采集并重涂，关时恢复系统原色。
                                boolean iconOn = intent.getIntExtra(
                                        ClockSecondsConfig.EXTRA_ENABLED, 0) == 1;
                                ClockSecondsConfig.setStatusIconGradientEnabled(cr, iconOn);
                                boolean prevOn = sStatusIconGradientOn;
                                sStatusIconGradientOn = iconOn;
                                // G22 link-level trace of the switch itself (see kLogSicToggle).
                                long togAt = SystemClock.uptimeMillis();
                                int togViews = STATUS_ICON_VIEWS.size();
                                int togBatt = 0;
                                int togDirtyBefore = 0;
                                for (View tv : new ArrayList<View>(STATUS_ICON_VIEWS)) {
                                    if (tv == null || !isBatteryIcon(tv)) continue;
                                    togBatt++;
                                    try { if (tv.isDirty()) togDirtyBefore++; } catch (Throwable ignored) { }
                                }
                                // G17/vc576: capture the row that is really on screen before apply
                                // replaces sStatusIconPaintedMembers with the rebuilt list. The battery
                                // child can vanish from the rebuilt list while still needing a redraw.
                                List<View> paintedBefore = new ArrayList<View>(sStatusIconPaintedMembers);
                                if (iconOn) {
                                    applyStatusIconGradient(ctx);
                                    startStatusIconTicker();
                                } else {
                                    stopStatusIconTicker();
                                    restoreStatusIconTints(ctx);
                                }
                                // G22 fix: the switch pass above rebuilds the row list and ends up
                                // NOT repainting the battery (proved: dirtyBefore=0 dirtyAfter=1 and
                                // views 23->6, no pixel frame). Repaint the members that were really
                                // on screen -- tree invalidate + root relayout. Both the collected
                                // clock and sClockView are covered, so this works even if the pass
                                // above aborted before touching sClockView.
                                repaintPaintedStatusIconRow(sClockView, paintedBefore,
                                        iconOn ? "toggle-on" : "toggle-off");
                                if (BuildConfig.ENABLE_DIAGNOSTICS) {
                                    int togDirtyAfter = 0;
                                    for (View tv : new ArrayList<View>(STATUS_ICON_VIEWS)) {
                                        if (tv == null || !isBatteryIcon(tv)) continue;
                                        try { if (tv.isDirty()) togDirtyAfter++; } catch (Throwable ignored) { }
                                    }
                                    XposedBridge.log(LOG_PREFIX + "SIC-TOG on=" + iconOn
                                            + " prev=" + prevOn
                                            + " dt=" + (SystemClock.uptimeMillis() - togAt)
                                            + " views=" + togViews + "->" + STATUS_ICON_VIEWS.size()
                                            + " batt=" + togBatt
                                            + " dirtyBefore=" + togDirtyBefore
                                            + " dirtyAfter=" + togDirtyAfter
                                            + " forceFlag=" + sStatusIconForceRepaint
                                            + " band=" + (STATUS_ICON_GRAD_BAND == null ? "null" : "live")
                                            + " stops=" + (STATUS_ICON_GRAD_STOPS == null
                                                    ? "null" : STATUS_ICON_GRAD_STOPS.length)
                                            + " tickerSched=" + sStatusIconTickerScheduled
                                            + " sig=" + (sStatusIconLastSignature == null
                                                    ? "null" : sStatusIconLastSignature.length()));
                                }
                            } else if (ClockSecondsConfig.ACTION_SET_CLOCK_BOLD.equals(action)) {
                                // vc448：状态栏时间加粗——写配置 + 更新缓存 + 强制重写一次时钟文本。
                                boolean boldOn = intent.getIntExtra(
                                        ClockSecondsConfig.EXTRA_ENABLED, 1) == 1;
                                ClockSecondsConfig.setClockBoldEnabled(cr, boldOn);
                                sClockBoldOn = boldOn;
                                refreshClockNow();
                            } else if (ClockSecondsConfig.ACTION_SET_MARK.equals(action)) {
                                // 时间前后缀：开关、内容、位置、字号、文案一次广播全量覆盖。
                                ClockSecondsConfig.setMarkEnabled(cr, intent.getIntExtra(
                                        ClockSecondsConfig.EXTRA_ENABLED, 0) == 1);
                                ClockSecondsConfig.setMarkMode(cr, intent.getIntExtra(
                                        ClockSecondsConfig.EXTRA_MODE,
                                        ClockSecondsConfig.MARK_MODE_PERIOD));
                                ClockSecondsConfig.setMarkPosition(cr, intent.getIntExtra(
                                        ClockSecondsConfig.EXTRA_MARK_POSITION,
                                        ClockSecondsConfig.MARK_POSITION_AFTER));
                                ClockSecondsConfig.setMarkPrefixMode(cr, intent.getIntExtra(
                                        ClockSecondsConfig.EXTRA_MARK_PREFIX_MODE,
                                        ClockSecondsConfig.getMarkPrefixMode(cr)));
                                ClockSecondsConfig.setMarkSuffixMode(cr, intent.getIntExtra(
                                        ClockSecondsConfig.EXTRA_MARK_SUFFIX_MODE,
                                        ClockSecondsConfig.getMarkSuffixMode(cr)));
                                ClockSecondsConfig.setMarkSizePercent(cr, intent.getIntExtra(
                                        ClockSecondsConfig.EXTRA_MARK_SIZE,
                                        ClockSecondsConfig.MARK_SIZE_PERCENT_DEFAULT));
                                ClockSecondsConfig.setMarkPeriods(cr, intent.getStringExtra(
                                        ClockSecondsConfig.EXTRA_MARK_PERIODS));
                                ClockSecondsConfig.setMarkCustomText(cr, intent.getStringExtra(
                                        ClockSecondsConfig.EXTRA_MARK_TEXT));
                                ClockSecondsConfig.setMarkCustomTextBefore(cr, intent.getStringExtra(
                                        ClockSecondsConfig.EXTRA_MARK_TEXT_BEFORE));
                                ClockSecondsConfig.setMarkColorEnabled(cr, intent.getIntExtra(
                                        ClockSecondsConfig.EXTRA_MARK_COLOR, 0) == 1);
                                ClockSecondsConfig.setMarkHiddenWhenSecondsOff(cr,
                                        intent.getIntExtra(ClockSecondsConfig
                                                .EXTRA_MARK_HIDE_WHEN_SECONDS_OFF, 0) == 1);
                                sMarkLoaded = false;   // 下次渲染按新的内容 / 位置 / 字号重建
                                refreshClockNow();
                                requestClockLayoutRefresh();
                            } else if (ClockSecondsConfig.ACTION_SET_HOUR_COLOR_ENABLED.equals(action)) {
                                ClockSecondsConfig.setHourColorEnabled(cr, intent.getIntExtra(
                                        ClockSecondsConfig.EXTRA_ENABLED, 1) == 1);
                                sFloatHourColorEnabled =
                                        ClockSecondsConfig.isHourColorEnabled(cr);
                                // vc766: 立即同步总缓存，否则关色后绘制期仍按旧 true 补 shader。
                                sHourColorOn = sFloatHourColorEnabled;
                                if (!sHourColorOn) stripKnownClockColors();
                                if (sHourColorOn) {
                                    GRADIENT_MISSES.clear();
                                    GRADIENT_UNRELIABLE.clear();
                                }
                                refreshClockNow();
                            } else if (ClockSecondsConfig.ACTION_SET_FLOAT_PREVIEW_ENABLED.equals(action)) {
                                boolean floatEnabled = intent.getIntExtra(
                                        ClockSecondsConfig.EXTRA_ENABLED, 1) == 1;
                                ClockSecondsConfig.setFloatPreviewEnabled(cr, floatEnabled);
                                if (!floatEnabled) dismissFloatPreview();
                            } else if (ClockSecondsConfig.ACTION_SET_FONT_FEATURE_MODE.equals(action)) {
                                int mode = intent.getIntExtra(
                                        ClockSecondsConfig.EXTRA_FONT_FEATURE_MODE,
                                        ClockSecondsConfig.FONT_FEATURE_MODE_TNUM);
                                ClockSecondsConfig.setFontFeatureMode(cr, mode);
                                sFontFeatureMode = ClockSecondsConfig.getFontFeatureMode(cr);
                                synchronized (CONFIGURED) {
                                    for (TextView v : CONFIGURED) applyTnumKeepingExisting(v);
                                }
                                synchronized (QS_CONFIGURED) {
                                    QS_CONFIGURED.clear();
                                }
                                refreshClockNow();
                            } else if (ClockSecondsConfig.ACTION_SET_GESTURE.equals(action)) {
                                ClockSecondsConfig.setGesture(cr, intent.getIntExtra(
                                        ClockSecondsConfig.EXTRA_GESTURE,
                                        ClockSecondsConfig.GESTURE_CLICK));
                            } else if (ClockSecondsConfig.ACTION_SET_ENABLED.equals(action)) {
                                // 下拉磁贴 / 设置页：显式设置显秒开关（不再用「翻转」避免两端状态不一致）。
                                boolean enabled = intent.getIntExtra(
                                        ClockSecondsConfig.EXTRA_ENABLED,
                                        (ClockSecondsConfig.isEnabled(cr) ? 0 : 1)) == 1;
                                applyEnabledState(cr, enabled);
                            } else if (BuildConfig.ENABLE_DIAGNOSTICS
                                    && ClockSecondsConfig.ACTION_REFRESH_CLOCK_LIST.equals(action)) {
                                // 测试卡片「刷新列表」：强制重发候选清单（忽略节流），让设置页拿到最新候选。
                                publishClockList(cr, true);
                                try {
                                    Intent res = new Intent(
                                            ClockSecondsConfig.ACTION_REFRESH_CLOCK_LIST_RESULT);
                                    res.setPackage(ClockSecondsConfig.MODULE_PACKAGE);
                                    ctx.sendBroadcast(res);
                                } catch (Throwable ignored) {
                                    // 回传失败不影响已发布的清单
                                }
                                if (BuildConfig.DEBUG) {
                                    XposedBridge.log(LOG_PREFIX + "REFRESH_LIST published="
                                            + sClockInfo.size());
                                }
                            } else if (ClockSecondsConfig.ACTION_SYNC_TIME.equals(action)) {
                                // 应用无权直接改系统时钟（SET_TIME 是系统权限），
                                // 打开系统「自动设置时间」让系统自己向网络校准。
                                android.provider.Settings.Global.putInt(
                                        cr, android.provider.Settings.Global.AUTO_TIME, 1);
                            } else if (ClockSecondsConfig.ACTION_SET_NET_OFFSET.equals(action)) {
                                // 设置页测得的网络时间偏移（浮窗显示网络时间用）。
                                ClockSecondsConfig.setNetOffset(cr, intent.getLongExtra(
                                        ClockSecondsConfig.EXTRA_NET_OFFSET, 0L));
                            } else if (BuildConfig.ENABLE_DIAGNOSTICS
                                    && ClockSecondsConfig.ACTION_SET_CLOCK_TEST.equals(action)) {
                                // 测试卡片：切换某候选时钟的启用/停用。
                                // 优先采用设置页发来的「全量启用映射」extra（权威、避免单键丢失其它勾选）；
                                // 缺省时回退到「读 Secure + 单键 put」以保持旧路径兼容。
                                java.util.Map<String, Boolean> map;
                                String fullMap = intent.getStringExtra(
                                        ClockSecondsConfig.EXTRA_CLOCK_ENABLED_MAP);
                                if (fullMap != null && !fullMap.isEmpty()) {
                                    map = new java.util.HashMap<>();
                                    try {
                                        org.json.JSONObject o = new org.json.JSONObject(fullMap);
                                        java.util.Iterator<String> it = o.keys();
                                        while (it.hasNext()) {
                                            String k = it.next();
                                            map.put(k, o.getBoolean(k));
                                        }
                                    } catch (Throwable ignored) {
                                        map = null;
                                    }
                                } else {
                                    map = null;
                                }
                                if (map == null) {
                                    String ck = intent.getStringExtra(
                                            ClockSecondsConfig.EXTRA_CLOCK_KEY);
                                    boolean en = intent.getIntExtra(
                                            ClockSecondsConfig.EXTRA_CLOCK_ENABLED, 1) == 1;
                                    if (ck == null || ck.isEmpty()) {
                                        return;
                                    }
                                    map = loadClockEnabledMap(cr);
                                    map.put(ck, en);
                                }
                                if (map == null || map.isEmpty()) {
                                    return;
                                }
                                writeClockEnabledMap(cr, map);
                                applyClockTestToActive(cr);
                                if (BuildConfig.DEBUG) {
                                    XposedBridge.log(LOG_PREFIX + "CLOCK-TEST applied map=" + map);
                                }
                            } else if (ClockSecondsConfig.ACTION_RESTART_SYSTEMUI.equals(action)) {
                                // 设置页请求重启 SystemUI 以重新加载模块（免 adb）。
                                // 常规：killProcess + System.exit 结束自身，系统自动拉起 SystemUI。
                                // 兜底：部分厂商会拦截自杀，800ms 后若进程仍存活，用 root 强杀。
                                if (BuildConfig.DEBUG) {
                                    XposedBridge.log(LOG_PREFIX + "RESTART SYSTEMUI requested");
                                }
                                try {
                                    final android.os.Handler rh = new android.os.Handler(
                                            android.os.Looper.getMainLooper());
                                    rh.postDelayed(new Runnable() {
                                        @Override
                                        public void run() {
                                            // 仍活着 → killProcess 被拦截，尝试 root 兜底。
                                            try {
                                                Runtime.getRuntime().exec(new String[]{
                                                        "su", "-c", "killall com.android.systemui"});
                                            } catch (Throwable ignored) {
                                                // 无 root 则放弃
                                            }
                                        }
                                    }, 800L);
                                } catch (Throwable ignored) {
                                    // 兜底安排失败不影响主路径
                                }
                                android.os.Process.killProcess(android.os.Process.myPid());
                                System.exit(0);
                            } else if (BuildConfig.ENABLE_DIAGNOSTICS
                                    && ClockSecondsConfig.ACTION_RUN_DIAGNOSTIC.equals(action)) {
                                // 设置页请求一次性全量诊断：候选时钟 / 命中区 / 上次触摸结论。
                                try {
                                    org.json.JSONObject diag = buildDiagnostic(cr);
                                    String diagJson = diag.toString();
                                    // vc726: Secure 单项上限 32768，完整诊断必须压缩；
                                    // 小到能走广播时直接回传完整 JSON，避免 App 只读到旧的 {}。
                                    persistDiagnostic(cr, diagJson);
                                    captureBatteryToggleSnapshot("diagnostic");
                                    // vc653: 先回一份快照结果；3 秒后再抓一次锁屏并回传第二次结果，
                                    // 避免诊断文件里的 lockscreenBatteryCheck 是上一次的旧快照。
                                    scheduleLockscreenDiagnosticResult();
                                    Intent res = new Intent(ClockSecondsConfig.ACTION_DIAG_RESULT);
                                    res.setPackage(ClockSecondsConfig.MODULE_PACKAGE);
                                    putDiagnosticExtra(res, diagJson);
                                    ctx.sendBroadcast(res);
                                    if (BuildConfig.DEBUG) {
                                        XposedBridge.log(LOG_PREFIX + "DIAG len=" + diagJson.length());
                                    }
                                } catch (Throwable t) {
                                    XposedBridge.log(LOG_PREFIX + "DIAG failed: " + t);
                                }
                            } else if (ClockSecondsConfig.ACTION_PING_MODULE.equals(action)) {
                                // 设置页探测模块激活：刷新心跳并回传 PONG，证明模块已注入并正在运行。
                                try {
                                    ClockSecondsConfig.writeActiveHeartbeat(cr,
                                            BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE);
                                    noteSecondsEvent("ping_heartbeat",
                                            ClockSecondsConfig.MODULE_ACTIVE_KEY,
                                            -1, BuildConfig.VERSION_CODE, "ping");
                                } catch (Throwable ignored2) {
                                    // 心跳写入失败不影响回传
                                }
                                try {
                                    Intent res = new Intent(ClockSecondsConfig.ACTION_PONG_MODULE);
                                    res.setPackage(ClockSecondsConfig.MODULE_PACKAGE);
                                    res.putExtra(ClockSecondsConfig.EXTRA_MODULE_VERSION,
                                            BuildConfig.VERSION_NAME);
                                    res.putExtra(ClockSecondsConfig.EXTRA_MODULE_VERSION_CODE,
                                            BuildConfig.VERSION_CODE);
                                    res.putExtra(ClockSecondsConfig.EXTRA_MODULE_PACKAGE,
                                            BuildConfig.APPLICATION_ID);
                                    res.putExtra(ClockSecondsConfig.EXTRA_ACTIVE_TS,
                                            System.currentTimeMillis());
                                    res.putExtra(ClockSecondsConfig.EXTRA_SECONDS_ON,
                                            ClockSecondsConfig.isEnabled(cr) ? 1 : 0);
                                    ctx.sendBroadcast(res);
                                } catch (Throwable ignored2) {
                                    // 回传失败不影响模块运行
                                }
                            }
                        } catch (Throwable ignored) {
                            // 写入失败不影响系统界面
                        }
                    }
                };
                // 安全加固（F1）：以 signature 级自定义权限作为 broadcastPermission，
                // 要求发送方持有该权限（设置页/磁贴同签名天然持有，其它 App 被拒），
                // 防止任意应用广播代写 Secure/Global。
                try {
                    if (Build.VERSION.SDK_INT >= 33) {
                        context.registerReceiver(receiver, filter,
                                ClockSecondsConfig.CONFIG_PERMISSION, null,
                                Context.RECEIVER_EXPORTED);
                    } else {
                        context.registerReceiver(receiver, filter,
                                ClockSecondsConfig.CONFIG_PERMISSION, null);
                    }
                } catch (Throwable t) {
                    XposedBridge.log(LOG_PREFIX + "config receiver register failed: " + t);
                }
                // vc639: debug 专用无界面诊断入口，绕过 CONFIG signature 门禁；
                // 只注册 ACTION_AUTO_DIAG_TRIGGER，release 不注册。
                if (BuildConfig.DEBUG) {
                    try {
                        BroadcastReceiver autoDiag = new BroadcastReceiver() {
                            @Override
                            public void onReceive(Context ctx, Intent intent) {
                                if (!ClockSecondsConfig.ACTION_AUTO_DIAG_TRIGGER.equals(
                                        intent.getAction())) return;
                                try {
                                    ContentResolver cr = ctx.getContentResolver();
                                    org.json.JSONObject diag = buildDiagnostic(cr);
                                    try {
                                        Settings.Secure.putString(cr,
                                                ClockSecondsConfig.CLOCK_DIAG_KEY,
                                                diag.toString());
                                    } catch (Throwable ignored) {
                                    }
                                    captureBatteryToggleSnapshot("auto");
                                    scheduleLockscreenBatteryCapture();
                                    Intent res = new Intent(
                                            ClockSecondsConfig.ACTION_DIAG_RESULT);
                                    res.setPackage(ClockSecondsConfig.MODULE_PACKAGE);
                                    res.putExtra(ClockSecondsConfig.EXTRA_DIAG_JSON,
                                            diag.toString());
                                    ctx.sendBroadcast(res);
                                } catch (Throwable t) {
                                    XposedBridge.log(LOG_PREFIX + "AUTO DIAG failed: " + t);
                                }
                            }
                        };
                        IntentFilter autoFilter = new IntentFilter(
                                ClockSecondsConfig.ACTION_AUTO_DIAG_TRIGGER);
                        if (Build.VERSION.SDK_INT >= 33) {
                            context.registerReceiver(autoDiag, autoFilter,
                                    null, null, Context.RECEIVER_EXPORTED);
                        } else {
                            context.registerReceiver(autoDiag, autoFilter);
                        }
                    } catch (Throwable ignored) {
                    }
                }
                if (BuildConfig.DEBUG) {
                    // 自检：本模块 App 是否真的持有该签名权限（应为 GRANTED）。
                    // 若为 DENIED，说明设置页/磁贴的广播会被系统丢弃 → 设置不生效。
                    int granted = android.content.pm.PackageManager.PERMISSION_DENIED;
                    try {
                        granted = context.getPackageManager().checkPermission(
                                ClockSecondsConfig.CONFIG_PERMISSION,
                                ClockSecondsConfig.MODULE_PACKAGE);
                    } catch (Throwable ignored) {
                        // 查询失败按未授予记录
                    }
                    XposedBridge.log(LOG_PREFIX + "config permission granted="
                            + (granted == android.content.pm.PackageManager.PERMISSION_GRANTED));
                }
                // 注册成功后才置位：万一首次注册抛异常，下次还有机会重试。
                sConfigReceiverRegistered = true;
                // 额外注册 Secure 监听：App 有 WRITE_SECURE_SETTINGS 时会直接写 Secure（不广播），
                // 只靠广播会让模块内存态漂移（表现为「改了显秒/开关，状态栏没反应」）。
                // 监听后无论谁改 Secure，都立即同步 sSecondsEnabled / sClockEnabled 并应用。
                if (sSecureObserver == null) {
                    try {
                        final ContentResolver ocr = context.getContentResolver();
                        sSecureObserver = new android.database.ContentObserver(
                                new android.os.Handler(android.os.Looper.getMainLooper())) {
                            @Override
                            public void onChange(boolean selfChange, android.net.Uri uri) {
                                try {
                                    String key = uri != null ? uri.getLastPathSegment() : null;
                                    if (ClockSecondsConfig.MODULE_SECONDS_KEY.equals(key)) {
                                        boolean en = ClockSecondsConfig.isEnabled(ocr);
                                        noteSecondsEvent("secure_observer",
                                                ClockSecondsConfig.MODULE_SECONDS_KEY,
                                                sSecondsEnabled ? 1 : 0, en ? 1 : 0,
                                                "secure_observer");
                                        sSecondsEnabled = en;
                                        TextView clock = sClockView;
                                        if (clock != null && isClockEnabled(clock)) {
                                            if (secondsOn()) {
                                                writeTime(clock);
                                                installTicker(clock);
                                            } else {
                                                installTicker(clock);
                                                writeMinuteOnly(clock);
                                            }
                                        }
                                    } else if (ClockSecondsConfig.CLOCK_TEST_ENABLED_KEY.equals(key)) {
                                        applyClockTestToActive(ocr);
                                    } else if (ClockSecondsConfig.TASKS_KEY.equals(key)) {
                                        // 任务列表被外部（adb / 设置页直写）改动：重算窗口。
                                        reloadTasks(context);
                                    } else if (ClockSecondsConfig.MARK_LAYOUT_KEY.equals(key)
                                            || ClockSecondsConfig.MARK_POSITION_KEY.equals(key)
                                            || ClockSecondsConfig.MARK_PREFIX_MODE_KEY.equals(key)
                                            || ClockSecondsConfig.MARK_SUFFIX_MODE_KEY.equals(key)
                                            || ClockSecondsConfig.MARK_SIZE_KEY.equals(key)
                                            || ClockSecondsConfig.MARK_COLOR_KEY.equals(key)
                                            || ClockSecondsConfig.MARK_HIDE_WHEN_SECONDS_OFF_KEY.equals(key)
                                            || ClockSecondsConfig.MARK_CUSTOM_KEY.equals(key)) {
                                        // 前后缀排版 / 位置 / 字号 / 自定义文字被外部直写（adb / 测试）：
                                        // 重读配置并立即重写时钟。
                                        sMarkLoaded = false;
                                        refreshClockNow();
                                        requestClockLayoutRefresh();
                                    }
                                } catch (Throwable ignored2) {
                                    // 同步失败不影响系统
                                }
                            }
                        };
                        ocr.registerContentObserver(android.provider.Settings.Secure.getUriFor(
                                ClockSecondsConfig.MODULE_SECONDS_KEY), false, sSecureObserver);
                        ocr.registerContentObserver(android.provider.Settings.Secure.getUriFor(
                                ClockSecondsConfig.CLOCK_TEST_ENABLED_KEY), false, sSecureObserver);
                        ocr.registerContentObserver(android.provider.Settings.Secure.getUriFor(
                                ClockSecondsConfig.TASKS_KEY), false, sSecureObserver);
                        ocr.registerContentObserver(android.provider.Settings.Secure.getUriFor(
                                ClockSecondsConfig.MARK_LAYOUT_KEY), false, sSecureObserver);
                        ocr.registerContentObserver(android.provider.Settings.Secure.getUriFor(
                                ClockSecondsConfig.MARK_POSITION_KEY), false, sSecureObserver);
                        ocr.registerContentObserver(android.provider.Settings.Secure.getUriFor(
                                ClockSecondsConfig.MARK_PREFIX_MODE_KEY), false, sSecureObserver);
                        ocr.registerContentObserver(android.provider.Settings.Secure.getUriFor(
                                ClockSecondsConfig.MARK_SUFFIX_MODE_KEY), false, sSecureObserver);
                        ocr.registerContentObserver(android.provider.Settings.Secure.getUriFor(
                                ClockSecondsConfig.MARK_SIZE_KEY), false, sSecureObserver);
                        ocr.registerContentObserver(android.provider.Settings.Secure.getUriFor(
                                ClockSecondsConfig.MARK_COLOR_KEY), false, sSecureObserver);
                        ocr.registerContentObserver(android.provider.Settings.Secure.getUriFor(
                                ClockSecondsConfig.MARK_HIDE_WHEN_SECONDS_OFF_KEY), false, sSecureObserver);
                        ocr.registerContentObserver(android.provider.Settings.Secure.getUriFor(
                                ClockSecondsConfig.MARK_CUSTOM_KEY), false, sSecureObserver);
                    } catch (Throwable ignored2) {
                        // 监听注册失败不影响广播路径
                    }
                }
            } catch (Throwable ignored) {
                // 注册失败只影响"未用 adb 授权时的设置写入"，不影响显秒与点击切换
            }
        }
    }

    /**
     * 由下拉磁贴 / 远程广播设置显秒开关：写入 Secure、更新内存态、立即重绘。
     * 显式设值（而非翻转），避免磁贴与设置页两端状态不一致。
     */
    private static void applyEnabledState(ContentResolver cr, boolean enabled) {
        noteSecondsEvent("set_enabled", ClockSecondsConfig.MODULE_SECONDS_KEY,
                sSecondsEnabled ? 1 : 0, enabled ? 1 : 0, "broadcast_set_enabled");
        ClockSecondsConfig.setEnabled(cr, enabled);
        sSecondsEnabled = enabled;
        mirrorNativeSeconds(cr, enabled);
        if (BuildConfig.DEBUG) {
            XposedBridge.log(LOG_PREFIX + "seconds set -> " + enabled + " (tile/remote)");
        }
        TextView clock = sClockView;
        // 已停用的时钟：只更新内存态，不写文本/颜色（尊重测试卡片开关）。
        if (clock != null && isClockEnabled(clock)) {
            if (enabled) {
                writeTime(clock);
                installTicker(clock);
            } else {
                // 秒数关：不停 ticker——双模式自动切到 2 秒低频补色
                // （ColorOS 17 实测：分钟更新路径上 Span 被同步冲掉，无循环救援则掉色）。
                installTicker(clock);
                writeMinuteOnly(clock);
            }
        } else {
            // 时钟尚未识别：仅更新内存态，下次配置/绘制时自然生效。
            if (!enabled) {
                // 关闭时无需续订，已在内存态标记。
            }
        }
        publishEffectiveSeconds(cr);
        refreshClockNow();
        requestClockLayoutRefresh();
    }

    /**
     * 立即重绘缓存的时钟：秒关闭时系统每分钟才更新一次，改颜色/开关后不主动刷新
     * 最长要等一分钟才能看到变化。
     */
    /**
     * t28：切换手机系统全局深色/浅色主题（SystemUI 特权上下文）。
     * 首选 UiModeManager.setNightMode（需 MODIFY_DAY_NIGHT_MODES signature|privileged，
     * AOSP SystemUI privapp 默认持有）；异常时回落 Settings.Secure.UI_NIGHT_MODE 直写
     * （SystemUI 持 WRITE_SECURE_SETTINGS）。ColorOS 可能由厂商主题服务接管深浅色——
     * 两路都失败时记录现象，设置页仍保留「仅页内预览」语义（页签本地渲染不受影响）。
     * 切换成功后本模块 uiMode 检测（isLightBackground）自动选对应调色板，无需额外逻辑。
     */
    private static void switchSystemTheme(Context ctx, boolean toNight) {
        int mode = toNight
                ? android.app.UiModeManager.MODE_NIGHT_YES
                : android.app.UiModeManager.MODE_NIGHT_NO;
        try {
            android.app.UiModeManager umm = (android.app.UiModeManager)
                    ctx.getSystemService(Context.UI_MODE_SERVICE);
            if (umm != null) {
                umm.setNightMode(mode);
                XposedBridge.log(LOG_PREFIX + "SWITCH-THEME setNightMode(" + mode
                        + (toNight ? " YES/night" : " NO/day") + ") via UiModeManager OK");
                return;
            }
            XposedBridge.log(LOG_PREFIX + "SWITCH-THEME UiModeManager null, fallback");
        } catch (Throwable t) {
            // ColorOS 拒绝 / 无 MODIFY_DAY_NIGHT_MODES：回落 Secure 直写
            XposedBridge.log(LOG_PREFIX + "SWITCH-THEME setNightMode failed: " + t);
        }
        try {
            // fallback 直写 ui_night_mode（1=NO/day 2=YES/night；SDK 未公开常量——API 36 的
            // Settings.Secure/System 都找不到 UI_NIGHT_MODE 符号，用稳定键名字面量）。
            // Settings.Secure.putInt 需 WRITE_SECURE_SETTINGS（SystemUI 持有）。
            android.provider.Settings.Secure.putInt(ctx.getContentResolver(),
                    "ui_night_mode",
                    toNight ? android.content.res.Configuration.UI_MODE_NIGHT_YES
                            : android.content.res.Configuration.UI_MODE_NIGHT_NO);
            XposedBridge.log(LOG_PREFIX + "SWITCH-THEME fallback ui_night_mode="
                    + (toNight ? "2(night)" : "1(day)") + " OK");
        } catch (Throwable t) {
            XposedBridge.log(LOG_PREFIX + "SWITCH-THEME all paths failed: " + t
                    + "（ColorOS 可能由厂商主题服务接管深浅色；设置页仍保留页内预览语义）");
        }
    }

    private static void refreshClockNow() {
        TextView clock = sClockView;
        // 该时钟已被用户停用：不写文本/颜色（否则改小时颜色等操作会绕过开关重新上色）。
        if (clock == null || !isClockEnabled(clock)) {
            return;
        }
        try {
            // 配置变了要重写一次：幂等短路会保留旧 span（旧端点色 / 旧渐变开关）。
            sForceRewrite = true;
            // 对所有存活实例一起重写（HyperOS 双实例，只写一个会留下旧颜色/旧文本）。
            writeSecondsStateNow();
        } catch (Throwable ignored) {
            // 重绘失败不影响系统时钟自身的刷新
        }
    }

    // ==================================================================
    // vc401：状态栏右侧图标整排渐变
    // ==================================================================

    /** 模块注入 SystemUI 后启动 1s 兜底扫描；只采同一窗口（时钟 root）下的叶子控件。 */
    /** vc411: locate a usable Context during SystemUI startup. */
    private static boolean isDeviceCharging() {
        try {
            android.content.Context c = statusIconContext();
            if (c == null) return false;
            android.content.Intent i = c.registerReceiver(null,
                    new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED));
            if (i == null) return false;
            return i.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1)
                    == android.os.BatteryManager.BATTERY_STATUS_CHARGING;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static android.content.Context statusIconContext() {
        if (sClockView != null) {
            android.content.Context c = sClockView.getContext();
            if (c != null) return c;
        }
        synchronized (CONFIGURED) {
            for (TextView v : CONFIGURED) {
                if (v != null && v.isAttachedToWindow()) return v.getContext();
            }
        }
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object app = at.getMethod("currentApplication").invoke(null);
            if (app instanceof android.content.Context) return (android.content.Context) app;
        } catch (Throwable ignored) { }
        return null;
    }

    private static void installStatusIconTicker() {
        if (sStatusIconTicker != null) return;
        sStatusIconHandler = new Handler(Looper.getMainLooper());
        sStatusIconTicker = new Runnable() {
            @Override public void run() {
                // vc411: on module restart the cached switch may still be false when this
                // one-shot fires; read Secure once before deciding to stop permanently.
                if (!sStatusIconGradientOn) {
                    android.content.Context app = statusIconContext();
                    if (app != null) {
                        sStatusIconGradientOn = ClockSecondsConfig.isStatusIconGradientEnabled(
                                app.getContentResolver());
                    }
                }
                if (!sStatusIconGradientOn || sSelfDisabled) {
                    // vc790: Secure 已确认开关关闭，立即停；不再空转 6 次。
                    // 若用户在模块启动后再打开，ACTION_SET_STATUS_ICON_GRADIENT 会重新启动 ticker。
                    if (BuildConfig.DEBUG) XposedBridge.log(LOG_PREFIX
                            + "icon ticker stop-init on=" + sStatusIconGradientOn
                            + " self=" + sSelfDisabled);
                    sStatusIconTickerScheduled = false;
                    return;
                }
                noteChargingForDiagnostics("ticker");
                // vc793 M7: no per-second full icon-row recolour while the screen is off.
                try {
                    Context tickerCtx = statusIconContext();
                    if (tickerCtx != null && isInteractive(tickerCtx)) {
                        applyStatusIconGradientFromClock();
                    }
                } catch (Throwable t) {
                    XposedBridge.log(LOG_PREFIX + "status-icon tick failed: " + t);
                }
                Handler h = sStatusIconHandler;
                if (h != null && sStatusIconGradientOn && !sSelfDisabled) {
                    h.postDelayed(this, 1000L);
                } else {
                    sStatusIconTickerScheduled = false;
                }
            }
        };
        sStatusIconTickerScheduled = true;
        sStatusIconHandler.postDelayed(sStatusIconTicker, 1500L);
    }

    /** vc411: only run the icon ticker while the switch is on. */
    private static void startStatusIconTicker() {
        if (!sStatusIconGradientOn || sSelfDisabled) return;
        if (sStatusIconTicker == null) installStatusIconTicker();
        Handler h = sStatusIconHandler;
        if (h == null || sStatusIconTicker == null) return;
        if (sStatusIconTickerScheduled) return;
        if (BuildConfig.DEBUG) XposedBridge.log(LOG_PREFIX + "icon ticker start");
        h.removeCallbacks(sStatusIconTicker);
        sStatusIconTickerScheduled = true;
        h.postDelayed(sStatusIconTicker, 200L);
    }

    private static void stopStatusIconTicker() {
        Handler h = sStatusIconHandler;
        if (h != null && sStatusIconTicker != null) h.removeCallbacks(sStatusIconTicker);
        if (BuildConfig.DEBUG) XposedBridge.log(LOG_PREFIX + "icon ticker stop");
        sStatusIconTickerScheduled = false;
        sStatusIconLastSignature = null;
    }

    /** vc404：把图标先原样画进离屏位图，再用整排共享 shader 当颜色源重画（位图只作 alpha 遮罩）。
     *  这样每颗图标内部也能取到连续渐变，并且不改 View 自身 tint，关闭后零残留。 */
    private static final ThreadLocal<Boolean> STATUS_ICON_DRAW_BYPASS = new ThreadLocal<Boolean>();
    /** vc680: 状态栏外部电量百分比的本地渐变 shader；只改绘制，不 setText/不改布局。 */
    private static final java.util.WeakHashMap<TextView, android.graphics.Shader>
            STATUS_BATTERY_PERCENT_SHADER =
            new java.util.WeakHashMap<TextView, android.graphics.Shader>();
    /** vc701: 无显秒时 StatClock 绘制期兜底 shader，不依赖文本里是否还保留 GradientTextSpan。 */
    private static final java.util.WeakHashMap<TextView, android.graphics.Shader>
            STATUS_CLOCK_DRAW_SHADER = new java.util.WeakHashMap<TextView, android.graphics.Shader>();
    private static final java.util.Set<Class<?>> STATUS_ICON_HOOKED_CLASSES =
            new java.util.HashSet<Class<?>>();
    /** vc412: battery icon paints its percentage inside the body. Flat SRC_IN tinting
     *  replaces body and digits with one color, so the number disappears. Keep the
     *  original luminance and multiply the row gradient over it instead. */
    /** vc682: 锁屏状态栏里的电量百分比；与 AOD/锁屏大电池文字区分。
     *  只认 keyguard/lockscreen 祖先里同时带 status_bar/status_icon 的 TextView。 */
    private static boolean isKeyguardStatusBarBatteryText(View v) {
        if (!(v instanceof TextView)) return false;
        String chain = statusIconParentChain(v).toLowerCase(java.util.Locale.ROOT);
        if (!(chain.contains("keyguard") || chain.contains("lockscreen"))) return false;
        return chain.contains("status_bar") || chain.contains("statusbar")
                || chain.contains("status_icon") || chain.contains("system_icons");
    }

    /** vc658: 精准识别 MIUI/HyperOS AOD 的电量数字 TextView，不扩大到状态栏百分比或其他百分比文字。 */
    private static boolean isAodBatteryDigit(View v) {
        if (!(v instanceof android.widget.TextView)) return false;
        try {
            String rn = statusIconResName(v).toLowerCase(java.util.Locale.ROOT);
            if (!rn.contains("aod") || !rn.contains("battery") || !rn.contains("digital")) return false;
            CharSequence txt = ((android.widget.TextView) v).getText();
            if (txt == null) return false;
            String s = txt.toString().trim();
            if (!s.endsWith("%") || s.length() < 2 || s.length() > 5) return false;
            for (int i = 0; i < s.length() - 1; i++) {
                char c = s.charAt(i);
                if (c < '0' || c > '9') return false;
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** vc735: onDraw 每帧调用；电池文字识别结果按 View 缓存，避免反复取资源名/描述。 */
    private static final WeakHashMap<View, Boolean> BATTERY_TEXT_LIKE_CACHE =
            new WeakHashMap<View, Boolean>();

    private static boolean isBatteryTextLike(View v) {
        if (v == null) return false;
        Boolean cached = BATTERY_TEXT_LIKE_CACHE.get(v);
        if (cached != null) return cached.booleanValue();
        boolean result = computeBatteryTextLike(v);
        BATTERY_TEXT_LIKE_CACHE.put(v, Boolean.valueOf(result));
        return result;
    }

    /**
     * vc806: battery-text side effects must stay inside the status-bar battery area.
     * Bare "100%" texts inside notification rows / heads-up / media content are not battery
     * readouts and must never be recoloured, even when the icon-colour switch is on.
     */
    private static boolean isBatteryTextLocation(View v, boolean namedBattery) {
        try {
            if (isHeadsUpNotificationView(v) || isInsideNotificationRow(v)) return false;
            if (isAodBatteryDigit(v)) return true;
            String chain = statusIconParentChain(v).toLowerCase(java.util.Locale.ROOT);
            boolean batteryParent = chain.contains("battery") || chain.contains("charge");
            if (isKeyguardWindowView(v) && batteryParent) return true;
            int[] loc = new int[2];
            v.getLocationOnScreen(loc);
            if (loc[1] < -8 || loc[1] > 300) return false;
            boolean statusBarParent = chain.contains("status_bar") || chain.contains("statusbar")
                    || chain.contains("status_icons") || chain.contains("statusicons");
            // Resource names such as battery_percentage_view are strong evidence; bare
            // digit% text additionally needs a battery/charge ancestor.
            return namedBattery ? (batteryParent || statusBarParent) : batteryParent;
        } catch (Throwable t) {
            noteHookError(t);
            return false;
        }
    }

    private static boolean computeBatteryTextLike(View v) {
        boolean named = false;
        try {
            String rn = statusIconResName(v).toLowerCase(java.util.Locale.ROOT);
            if (rn.contains("battery") || rn.contains("percent")) named = true;
        } catch (Throwable ignored) { }
        try {
            CharSequence cd = v.getContentDescription();
            if (cd != null) {
                String d = cd.toString().toLowerCase(java.util.Locale.ROOT);
                if (d.contains("battery") || d.contains("电量")) named = true;
            }
        } catch (Throwable ignored) { }
        // vc612: 部分 ROM 的充电百分比是独立 TextView，资源名不含 battery/percent。
        boolean textPercent = false;
        if (v instanceof android.widget.TextView) {
            CharSequence txt = ((android.widget.TextView) v).getText();
            if (txt != null) {
                String s = txt.toString().trim();
                if (s.endsWith("%") && s.length() >= 2 && s.length() <= 5) {
                    boolean digits = true;
                    for (int i = 0; i < s.length() - 1; i++) {
                        if (s.charAt(i) < '0' || s.charAt(i) > '9') { digits = false; break; }
                    }
                    textPercent = digits;
                }
            }
        }
        if (!named && !textPercent) return false;
        return isBatteryTextLocation(v, named);
    }

    private static final WeakHashMap<View, Boolean> BATTERY_ICON_CACHE =
            new WeakHashMap<View, Boolean>();

    private static boolean isBatteryIcon(View v) {
        if (v == null) return false;
        Boolean cached = BATTERY_ICON_CACHE.get(v);
        if (cached != null) return cached.booleanValue();
        boolean result = computeBatteryIcon(v);
        BATTERY_ICON_CACHE.put(v, Boolean.valueOf(result));
        return result;
    }

    private static boolean computeBatteryIcon(View v) {
        try {
            String rn = statusIconResName(v).toLowerCase(Locale.ROOT);
            if (rn.contains("battery") || rn.contains("batt") || rn.contains("charge")) return true;
        } catch (Throwable ignored) {
        }
        try {
            String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
            if (cn.contains("battery") || cn.contains("batterymeter")
                    || cn.contains("batteryview") || cn.contains("charge")) return true;
        } catch (Throwable ignored) {
        }
        try {
            CharSequence cd = v.getContentDescription();
            if (cd != null) {
                String d = cd.toString().toLowerCase(Locale.ROOT);
                if (d.contains("battery") || d.contains("电量") || d.contains("充电")) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** vc476: 电池本体（画电量数字的那块）与充电闪电是同一宿主下的不同 View。
     *  闪电独立 ImageView 走整排 DST_IN 即可；本体必须保留原亮度，数字才不会被同色淹没。 */
    private static boolean isBatteryBodyIcon(View v) {
        if (!isBatteryIcon(v)) return false;
        try {
            String rn = statusIconResName(v).toLowerCase(Locale.ROOT);
            if (rn.contains("charge") || rn.contains("bolt") || rn.contains("reverse")) return false;
            String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
            if (cn.contains("charge") || cn.contains("bolt")) return false;
            CharSequence cd = v.getContentDescription();
            if (cd != null) {
                String d = cd.toString().toLowerCase(Locale.ROOT);
                if (d.contains("充电") || d.contains("charge")) return false;
            }
        } catch (Throwable ignored) {
        }
        return true;
    }

    /** vc476: ColorOS charging battery exposes the percentage as a child TextView named "number".
     *  It is NOT a row member, so the collection pass never sees it; recognise it in the draw
     *  path (TextView gate first) and cache the verdict in STATUS_ICON_BATTERY_NUMBERS. */
    private static boolean isBatteryNumberText(View v) {
        if (!(v instanceof TextView)) return false;
        try {
            String rn = statusIconResName(v).toLowerCase(Locale.ROOT);
            if (!("number".equals(rn) || rn.contains("battery_number") || rn.contains("batterynumber")
                    || rn.contains("percent") || rn.contains("percentage"))) {
                return false;
            }
            String chain = statusIconParentChain(v).toLowerCase(Locale.ROOT);
            return chain.contains("battery") || chain.contains("charge");
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** vc594: 充电闪电（独立 ImageView）不能走「电量数字分离」，否则整颗闪电按白色原样保留、不再上色。 */
    private static boolean isChargeBoltIconView(View v) {
        if (v == null) return false;
        try {
            String rn = statusIconResName(v).toLowerCase(Locale.ROOT);
            if (rn.contains("charge") || rn.contains("bolt") || rn.contains("reverse")) return true;
        } catch (Throwable ignored) {
        }
        try {
            String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
            if (cn.contains("charge") || cn.contains("bolt")) return true;
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** vc466: cheap geometry gate before any parent-chain or name work. Container helpers identify
     *  SystemUI's own statusIcons row; individual icon names are never used. */
    private static final int SIC_CLASS_SYSTEM_ROW = 1;
    private static final int SIC_CLASS_SYSTEM_ROW_NO_COLOR = 2;
    private static final int SIC_CLASS_NOTIF = 3;
    private static final int SIC_CLASS_UNKNOWN = 4;
    /** vc733: 已确认不参与状态图标绘制的 View（灵动岛、弹窗、闹钟），下帧直接查表返回。 */
    private static final int SIC_CLASS_EXCLUDED = 5;
    /** vc748: 仅测试包：每个新状态图标第一次绘制打印一次分类现场。 */
    private static final WeakIdentitySet<View> SIC_NEW_DRAW_LOGGED = new WeakIdentitySet<View>();
    /** vc814: 每帧按 View 身份查表，避免同步锁与 equals/hashCode 开销；不改变钩子覆盖范围。 */
    private static final WeakIdentityMap<View, Integer> STATUS_ICON_DRAW_CLASS =
            new WeakIdentityMap<View, Integer>();
    private static final WeakHashMap<View, Bitmap[]> STATUS_ICON_SCRATCH =
            new WeakHashMap<View, Bitmap[]>();
    private static final ThreadLocal<int[]> STATUS_ICON_PIXELS = new ThreadLocal<int[]>();
    /** vc594: 电池电量数字的像素缓冲（与 STATUS_ICON_PIXELS 同尺寸）。 */
    private static final ThreadLocal<int[]> STATUS_ICON_GLYPH_PIXELS = new ThreadLocal<int[]>();
    /** vc468-safe: reusable Paint objects. Shader/Method are NEVER cached here:
     *  ComposeShader effects bake absolute coordinates, and draw Method differs per hook point. */
    private static final ThreadLocal<android.graphics.Paint> SIC_FILL_PAINT = new ThreadLocal<android.graphics.Paint>() {
        @Override protected android.graphics.Paint initialValue() {
            return new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        }
    };
    private static final ThreadLocal<android.graphics.Paint> SIC_MASK_PAINT = new ThreadLocal<android.graphics.Paint>() {
        @Override protected android.graphics.Paint initialValue() {
            android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            p.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN));
            return p;
        }
    };
    private static final ThreadLocal<android.graphics.Paint> SIC_SOLID_PAINT = new ThreadLocal<android.graphics.Paint>() {
        @Override protected android.graphics.Paint initialValue() {
            return new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        }
    };
    private static boolean sStatusIconClassCachePanelMode;

    private static Bitmap[] statusIconScratch(View v, int w, int h) {
        Bitmap[] pair = STATUS_ICON_SCRATCH.get(v);
        if (pair != null && pair.length >= 3 && pair[0] != null && pair[1] != null
                && pair[2] != null
                && !pair[0].isRecycled() && !pair[1].isRecycled() && !pair[2].isRecycled()
                && pair[0].getWidth() == w && pair[0].getHeight() == h
                && pair[1].getWidth() == w && pair[1].getHeight() == h
                && pair[2].getWidth() == w && pair[2].getHeight() == h) {
            return pair;
        }
        if (pair != null) {
            for (Bitmap b : pair) { try { if (b != null && !b.isRecycled()) b.recycle(); } catch (Throwable ignored) { } }
        }
        pair = new Bitmap[] {
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888),
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888),
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        };
        STATUS_ICON_SCRATCH.put(v, pair);
        return pair;
    }

    private static void clearStaleStatusIconTint(View v, boolean notification) {
        boolean had = STATUS_ICON_DRAW_COLORS.remove(v) != null
                || STATUS_ICON_TINTED.contains(v)
                || ORIG_STATUS_COLOR_FILTERS.containsKey(v);
        if (!had) return;
        if (notification) sStatusIconNotifTinted++;
        STATUS_ICON_TINTED.remove(v);
        if (v instanceof TextView) {
            Integer orig = STATUS_ICON_ORIG_TEXT_COLORS.get(v);
            if (orig != null) ((TextView) v).setTextColor(orig.intValue());
        }
        restoreStatusIconColorFilter(v);
        try { v.invalidate(); } catch (Throwable ignored) { }
    }

    /** vc470: restore an ImageView filter that was replaced by the row-tint fallback. */
    private static void restoreStatusIconColorFilter(View v) {
        if (v == null || !ORIG_STATUS_COLOR_FILTERS.containsKey(v)) return;
        ColorFilter original = ORIG_STATUS_COLOR_FILTERS.remove(v);
        if (v instanceof ImageView) {
            try { ((ImageView) v).setColorFilter(original); } catch (Throwable ignored) { }
        }
    }

    private static final ThreadLocal<int[]> SIC_LOC = new ThreadLocal<int[]>() {
        @Override protected int[] initialValue() { return new int[2]; }
    };

    private static void handleStatusIconDraw(XC_MethodHook.MethodHookParam param) {
        if (Boolean.TRUE.equals(STATUS_ICON_DRAW_BYPASS.get())) return;
        try {
            if (!sStatusIconGradientOn || !(param.thisObject instanceof View)
                    || param.args.length == 0 || !(param.args[0] instanceof Canvas)) {
                return;
            }
            View v = (View) param.thisObject;
            if (v == sClockView || !v.isAttachedToWindow()
                    || v.getVisibility() != View.VISIBLE) {
                return;
            }
            // vc733: 面板模式变化时清缓存，再在宽高/坐标之前用类缓存快速返回。
            // 已判定 excluded/notif/unknown 的 View 后续每帧只做一次 WeakHashMap 查表，
            // 不再构造类名、资源名和父链字符串。
            if (sStatusIconClassCachePanelMode != sStatusIconPanelMode) {
                STATUS_ICON_DRAW_CLASS.clear();
                SIC_SHADER_CACHE.clear();
                sStatusIconClassCachePanelMode = sStatusIconPanelMode;
            }
            Integer fastCls = STATUS_ICON_DRAW_CLASS.get(v);
            if (fastCls != null) {
                int fc = fastCls.intValue();
                if (fc == SIC_CLASS_NOTIF || fc == SIC_CLASS_UNKNOWN
                        || fc == SIC_CLASS_EXCLUDED) {
                    sStatusIconDrawClassFastHits++;
                    if (fc == SIC_CLASS_NOTIF) clearStaleStatusIconTint(v, true);
                    return;
                }
            }
            // vc732: 先做最便宜的宽高/屏幕位置过滤；灵动岛/弹窗/闹钟判断放在后面，
            // 避免每帧对每个 SystemUI View 都构造类名与父链字符串导致控制中心下拉卡顿。
            int w = v.getWidth(), h = v.getHeight();
            if (w < 8 || h < 8 || w > 180 || h > 120) {
                sStatusIconDrawCheapSkips++;
                return;
            }
            int[] loc = SIC_LOC.get();
            v.getLocationOnScreen(loc);
            if (loc[1] < -8 || loc[1] > 300) {
                sStatusIconDrawCheapSkips++;
                return;
            }
            // vc728: 灵动岛/胶囊 App 图标绝不能走状态图标绘制接管。
            if (isDynamicIslandView(v)) {
                STATUS_ICON_DRAW_CLASS.put(v, SIC_CLASS_EXCLUDED);
                sStatusIconDrawCheapSkips++;
                return;
            }
            // vc731: 通知抬头/弹窗（Heads-up）整棵视图树不接管。
            if (isHeadsUpNotificationView(v)) {
                STATUS_ICON_DRAW_CLASS.put(v, SIC_CLASS_EXCLUDED);
                sStatusIconDrawCheapSkips++;
                return;
            }
            // vc730: 下拉通知面板/灵动岛/锁屏的闹钟文本一律不接管。
            if (v instanceof TextView && isAlarmUiView((TextView) v)) {
                STATUS_ICON_DRAW_CLASS.put(v, SIC_CLASS_EXCLUDED);
                sStatusIconDrawCheapSkips++;
                return;
            }
            // vc808: Control Center tile captions are geometrically small and live in
            // the top band, but are not status icons. Keep them out before the generic
            // isPlausibleStatusIconShape() geometry fallback.
            if (isQsControlCenterTileView(v)) {
                STATUS_ICON_DRAW_CLASS.put(v, SIC_CLASS_EXCLUDED);
                sStatusIconStructuralSkipped++;
                STATUS_ICON_SKIP_REASONS.put(v, "控制中心磁贴（不上色）");
                return;
            }
            Integer cls = STATUS_ICON_DRAW_CLASS.get(v);
            Integer mappedColor = STATUS_ICON_DRAW_COLORS.get(v);
            if (cls != null && cls == SIC_CLASS_NOTIF) {
                // A notification icon must never be tinted, even if a stale colour map survives.
                sStatusIconDrawClassFastHits++;
                clearStaleStatusIconTint(v, true);
                return;
            }
            if (mappedColor == null && cls != null && cls == SIC_CLASS_UNKNOWN) {
                sStatusIconDrawClassFastHits++;
                clearStaleStatusIconTint(v, false);
                return;
            }
            // vc466-fix: an already-mapped icon is a confirmed SystemUI status-row member.
            // Without this the clock-band bounds check below rejects every right-side icon
            // (x far beyond the clock text) on its first frame before the class cache fills.
            boolean confirmedSystemRow = (cls != null && cls == SIC_CLASS_SYSTEM_ROW)
                    || (cls != null && cls == SIC_CLASS_SYSTEM_ROW_NO_COLOR)
                    || mappedColor != null;
            if (mappedColor == null) {
                if (!confirmedSystemRow) {
                    // vc466: only geometry-eligible leaves are allowed into the expensive
                    // container-structure test. App notification icons stay excluded there.
                    boolean ownSystemRow = isShadeSystemRowChild(v);
                    // vc467-fix: ColorOS15 right-row icons are structurally valid status
                    // icons, but their ancestor names do not match isShadeSystemRowChild().
                    // vc465 tinted them via isStructurallyClassified(); the vc466 draw gate
                    // had dropped that acceptance and skipped every right-side icon. Accept a
                    // structurally-classified, non-notification icon here as well.
                    boolean notification = !ownSystemRow && isNotificationIcon(v);
                    boolean structurallyOk = !notification
                            && (isStructurallyClassified(v) || isStatusIconContainerChild(v));
                    if (BuildConfig.ENABLE_DIAGNOSTICS && SIC_NEW_DRAW_LOGGED.add(v)) {
                        try {
                            int[] l = new int[2];
                            v.getLocationOnScreen(l);
                            XposedBridge.log(LOG_PREFIX + "SIC-NEWDRAW res="
                                    + statusIconResName(v) + " cls=" + v.getClass().getSimpleName()
                                    + " " + v.getWidth() + "x" + v.getHeight()
                                    + "@" + l[0] + "," + l[1]
                                    + " ownRow=" + ownSystemRow + " notif=" + notification
                                    + " structural=" + structurallyOk
                                    + " container=" + isStatusIconContainerChild(v)
                                    + " mapped=" + (mappedColor != null));
                        } catch (Throwable ignored) {
                        }
                    }
                    if (!ownSystemRow && !structurallyOk) {
                        STATUS_ICON_DRAW_CLASS.put(v, notification
                                ? SIC_CLASS_NOTIF : SIC_CLASS_UNKNOWN);
                        if (notification) {
                            sStatusIconNotifBlocked++;
                            STATUS_ICON_SKIP_REASONS.put(v, "通知图标（App 内容，不上色）");
                        } else {
                            STATUS_ICON_SKIP_REASONS.put(v, "绘制层结构不匹配（守护跳过）");
                        }
                        clearStaleStatusIconTint(v, notification);
                        return;
                    }
                    STATUS_ICON_DRAW_CLASS.put(v, SIC_CLASS_SYSTEM_ROW);
                    confirmedSystemRow = true;
                    noteNewStatusIcon(v);
                    mappedColor = STATUS_ICON_DRAW_COLORS.get(v);
                }
                if (mappedColor == null) {
                    int sampled = sampleStatusIconColor(v);
                    if (sampled != 0) {
                        STATUS_ICON_DRAW_COLORS.put(v, sampled);
                        mappedColor = sampled;
                    } else {
                        STATUS_ICON_DRAW_CLASS.put(v, SIC_CLASS_SYSTEM_ROW_NO_COLOR);
                        return;
                    }
                }
            }
            if (STATUS_ICON_GRAD_W > 0 && STATUS_ICON_GRAD_H > 0 && !confirmedSystemRow) {
                int margin = Math.max(12, Math.round(v.getResources().getDisplayMetrics().density * 12f));
                if (loc[0] + w < STATUS_ICON_GRAD_LEFT - margin
                        || loc[0] > STATUS_ICON_GRAD_LEFT + STATUS_ICON_GRAD_W + margin
                        || loc[1] + h < STATUS_ICON_GRAD_TOP - margin
                        || loc[1] > STATUS_ICON_GRAD_TOP + STATUS_ICON_GRAD_H + margin) {
                    return;
                }
            }
            // vc594: 电量数字的 TextView（ColorOS 的 battery_percentage_view）保持系统文字色，
            // 只给图标本体上色；否则白字被铺成渐变后与本体同色，数字就看不见了。
            boolean battIcon = isBatteryIcon(v);
            if (battIcon && v instanceof TextView) {
                if (v.getBackground() != null) v.setBackground(null);
                return;
            }
            int[] stops = STATUS_ICON_GRAD_STOPS;
            if (stops == null || STATUS_ICON_GRAD_W <= 0 || STATUS_ICON_GRAD_H <= 0) {
                return;
            }
            Canvas canvas = (Canvas) param.args[0];
            sStatusIconDrawHitCount++;
            Bitmap[] scratch = statusIconScratch(v, w, h);
            Bitmap icon = scratch[0];
            icon.eraseColor(0);
            Bitmap glyphLayer = null;
            Canvas off = new Canvas(icon);
            STATUS_ICON_DRAW_BYPASS.set(Boolean.TRUE);
            try {
                java.lang.reflect.Method m = drawMethodForTint(v,
                        (java.lang.reflect.Method) param.method);
                if (m != null) {
                    m.setAccessible(true);
                    m.invoke(v, off);
                }
            } finally {
                STATUS_ICON_DRAW_BYPASS.remove();
            }
            // vc459: an empty offscreen render means this class cannot be re-drawn;
            // leave the system draw intact rather than erasing the icon.
            // vc468-safe: full alpha scan kept — sparse probes miss thin/ring icons
            // (e.g. signal bars, WiFi arcs), causing those icons to stay untinted.
            int[] pix = STATUS_ICON_PIXELS.get();
            if (pix == null || pix.length < w * h) {
                pix = new int[w * h];
                STATUS_ICON_PIXELS.set(pix);
            }
            icon.getPixels(pix, 0, w, 0, 0, w, h);
            boolean any = false;
            for (int i = 0; i < w * h; i++) {
                if ((pix[i] >>> 24) != 0) { any = true; break; }
            }
            if (!any) {
                return;
            }
            // vc590: ColorOS 的电池本体/充电闪电位图自带半透明填充，直接铺整排渐变再过 DST_IN，
            // 电池整块会像蒙了一层白，比旁边不透明的 WiFi/信号浅。这里只把电池类图标的非透明
            // 像素 alpha 拉满，外形、位置和整排渐变都不变。
            if (battIcon) {
                boolean boltView = isChargeBoltIconView(v);
                int glyphCount = 0;
                if (!boltView && isBatteryIcon(v)) {
                    int[] glyphPix = STATUS_ICON_GLYPH_PIXELS.get();
                    if (glyphPix == null || glyphPix.length < w * h) {
                        glyphPix = new int[w * h];
                        STATUS_ICON_GLYPH_PIXELS.set(glyphPix);
                    }
                    // vc632: 不再依赖 isDeviceCharging() 瞬时状态；只把宽白填充还回本体，
                    // 实心数字笔画照常画回系统白色，避免 vc630 的数字与本体同色回归。
                    glyphCount = StatusIconBatteryGlyph.extractWhiteDigits(pix, w, h, glyphPix);
                    if (glyphCount > 0) {
                        Bitmap gl = scratch[2];
                        gl.eraseColor(0);
                        gl.setPixels(glyphPix, 0, w, 0, 0, w, h);
                        glyphLayer = gl;
                    }
                }
                if (BuildConfig.ENABLE_DIAGNOSTICS) {
                    try {
                        org.json.JSONObject gd = new org.json.JSONObject();
                        gd.put("mode", boltView ? "bolt-skip" : "digits-when-neutral-white");
                        gd.put("glyphCount", glyphCount);
                        gd.put("bolt", boltView);
                        gd.put("charging", isDeviceCharging());
                        gd.put("at", System.currentTimeMillis());
                        BATTERY_GLYPH_DIAG.put(v, gd);
                    } catch (Throwable ignored) {
                    }
                }
                for (int i = 0; i < w * h; i++) {
                    int p = pix[i];
                    int a = (p >>> 24) & 0xff;
                    if (a == 0) continue;
                    int na = StatusIconBatteryGlyph.bodyAlpha(a);
                    pix[i] = (na << 24) | (p & 0x00ffffff);
                }
                icon.setPixels(pix, 0, w, 0, 0, w, h);
            }
            Bitmap tinted = scratch[1];
            tinted.eraseColor(0);
            Canvas tc = new Canvas(tinted);
            float periodW = STATUS_ICON_GRAD_PERIOD;
            android.graphics.Shader sh = cachedStatusIconShader(v, stops,
                    STATUS_ICON_GRAD_DIR,
                    STATUS_ICON_GRAD_LEFT - loc[0], statusIconBandOffsetY(loc[1], h),
                    periodW > 0f ? periodW : STATUS_ICON_GRAD_W, STATUS_ICON_GRAD_H);
            // vc478: 回到 vc472 的色带 + DST_IN 口径。ColorOS15/16 的电量数字都是独立 TextView，
            // 充电闪电是独立 ImageView；vc476 的整块亮度乘法会同时把数字拖灰，属于负优化。
            // 唯一保留的修复：充电态 TextView 变为不透明后，DST_IN 会把数字与电池体压成同色；
            // 因此在充电态把不透明且半透明的白色字形像素 alpha 下调，形成透明缺口。
            // vc594: vc478 的「把亮字形像素 alpha 压到 64」已移除。它只在电量填充够亮时
            // 还能看见暗数字；低电量是暗底，25% alpha 的数字几乎和背景同色，数字直接消失。
            // 现在字形由 glyphLayer 单独绘制，任何电量下都能读。
            // vc590: 恢复整排渐变绘制（撤销 vc589 的每图标纯色）。每个图标仍铺同一条整排
            // 渐变 shader，再用图标 alpha 做 DST_IN 遮罩；电池半透明问题已在上面单独拉满 alpha。
            if (sh != null) {
                android.graphics.Paint fill = SIC_FILL_PAINT.get();
                fill.setShader(sh);
                tc.drawRect(0f, 0f, (float) w, (float) h, fill);
                tc.drawBitmap(icon, 0f, 0f, SIC_MASK_PAINT.get());
            } else {
                android.graphics.Paint solid = SIC_SOLID_PAINT.get();
                solid.setColorFilter(new PorterDuffColorFilter(mappedColor, PorterDuff.Mode.SRC_IN));
                tc.drawBitmap(icon, 0f, 0f, solid);
            }
            canvas.drawBitmap(tinted, 0f, 0f, null);
            if (glyphLayer != null) {
                canvas.drawBitmap(glyphLayer, 0f, 0f, null);
            }
            // G20: hue histogram of the finally composed bitmap — proves the on-canvas
            // battery colour from module internals instead of inferring from mapped colour.
            logSicPixelHue(v, tinted, mappedColor);
            Integer dh = STATUS_ICON_DRAW_HITS.get(v);
            STATUS_ICON_DRAW_HITS.put(v, dh == null ? 1 : dh.intValue() + 1);
            param.setResult(null);
        } catch (Throwable ignored) {
            // A single failed draw must fall back to the system draw.
        }
    }

    /** G21: the cached row band only lines up with the battery while the row is settled.
     *  During the shade transition the battery slides up (proved internally: view y=6 while
     *  band Top=39), the band-relative offset then pushes the icon ABOVE the band and the
     *  vertical CLAMP paints it with the wave's top half only — a solid red battery
     *  (proved: red=2026 blue=0, mapped #FFDA3D4C, tileY=-33..23).
     *  When the icon does not fit the band vertically, re-anchor the band onto the icon
     *  instead of clamping outside it; the healthy settled frame looks exactly like that
     *  (tileY=7..63, mixed blue/red). */
    private static boolean statusIconStopsHaveTwoColors() {
        int[] st = STATUS_ICON_GRAD_STOPS;
        if (st == null || st.length < 2) return false;
        return st[0] != st[st.length - 1];
    }

    private static boolean statusIconBandFitsVertically(int viewTop, int viewH) {
        return viewH > 0 && STATUS_ICON_GRAD_H > 0
                && viewTop >= STATUS_ICON_GRAD_TOP
                && viewTop + viewH <= STATUS_ICON_GRAD_TOP + STATUS_ICON_GRAD_H;
    }

    /** Vertical shader translation for this icon: unchanged when the icon sits inside the
     *  band, otherwise centred inside the band so both wave halves are sampled. */
    private static float statusIconBandOffsetY(int viewTop, int viewH) {
        if (statusIconBandFitsVertically(viewTop, viewH)) {
            return STATUS_ICON_GRAD_TOP - viewTop;
        }
        int bandH = STATUS_ICON_GRAD_H > 0 ? STATUS_ICON_GRAD_H : viewH;
        return -(Math.max(0, (bandH - viewH)) / 2);
    }

    /** G20: hue class of a mapped colour, same thresholds as logSicPixelHue so the
     *  signature comparison matches what the draw path records. */
    private static int mappedHueClass(int color) {
        int a = Color.alpha(color);
        if (a < 180) return 0;
        int r = Color.red(color), g = Color.green(color), b = Color.blue(color);
        if (r > g * 4 / 3 + 8 && r > b * 4 / 3 + 8) return 1;
        if (b > r * 4 / 3 + 8) return 2;
        return 3;
    }

    /** G20 diagnostic: rate-limited hue histogram of the finally composed battery bitmap.
     *  Counts real on-canvas pixels (alpha>=180) so a red battery is proven from module
     *  internals rather than inferred from the mapped colour or a screenshot. */
    private static long SIC_PIXEL_LOG_AT = 0L;
    private static long SIC_HUE_RECORD_AT = 0L;
    private static void logSicPixelHue(View v, Bitmap bmp, Integer mapped) {
        try {
            if (!BuildConfig.ENABLE_DIAGNOSTICS) return;
            // G21: a View that paints inside the battery's on-screen rect IS what the user
            // sees as "the battery"; log it too, so the red region is attributed to the
            // real painter instead of being inferred from the row member list.
            boolean isBatt = isBatteryIcon(v);
            if (!isBatt) {
                if (!sStatusIconBatteryRectValid) return;
                int[] vloc = new int[2];
                v.getLocationOnScreen(vloc);
                if (!STATUS_ICON_BATTERY_RECT.intersects(vloc[0], vloc[1],
                        vloc[0] + bmp.getWidth(), vloc[1] + bmp.getHeight())) {
                    return;
                }
            }
            long now = android.os.SystemClock.uptimeMillis();
            // vc793 M6: pixel scan and hue record at most once per second;
            // STATUS_ICON_DRAWN_HUE is a throttled signal, not a per-frame requirement.
            if (now - SIC_HUE_RECORD_AT < 1000L) return;
            SIC_HUE_RECORD_AT = now;
            boolean logAllowed = now - SIC_PIXEL_LOG_AT >= 1000L;
            if (logAllowed) SIC_PIXEL_LOG_AT = now;
            int w = bmp.getWidth(), h = bmp.getHeight();
            int[] pix = new int[w * h];
            bmp.getPixels(pix, 0, w, 0, 0, w, h);
            int blue = 0, red = 0, other = 0;
            int redSample = 0, blueSample = 0;
            for (int p : pix) {
                if ((p >>> 24) < 180) continue;
                int r = (p >> 16) & 0xff, g = (p >> 8) & 0xff, b = p & 0xff;
                if (r > g * 4 / 3 + 8 && r > b * 4 / 3 + 8) {
                    red++;
                    if (redSample == 0) redSample = p;
                } else if (b > r * 4 / 3 + 8) {
                    blue++;
                    if (blueSample == 0) blueSample = p;
                } else {
                    other++;
                }
            }
            // G20: 1 = MONO red (the pathology: whole icon sampled one side of the
            // wave), 2 = MONO blue, 4 = mixed (the designed wave-slice look), 0 = none.
            int hue;
            if (red > 0 && blue == 0) hue = 1;
            else if (blue > 0 && red == 0) hue = 2;
            else if (red > 0 || blue > 0 || other > 0) hue = 4;
            else hue = 0;
            if (isBatt) STATUS_ICON_DRAWN_HUE.put(v, Integer.valueOf(hue));
            if (!logAllowed) return;
            String m = mapped == null ? "-"
                    : String.format(java.util.Locale.US, "#%08X", mapped.intValue());
            String rs = redSample == 0 ? "-"
                    : String.format(java.util.Locale.US, "#%08X", redSample);
            String bs = blueSample == 0 ? "-"
                    : String.format(java.util.Locale.US, "#%08X", blueSample);
            int[] loc2 = new int[2];
            v.getLocationOnScreen(loc2);
            int ty0 = loc2[1] - STATUS_ICON_GRAD_TOP;
            int ty1 = ty0 + h;
            float phase = STATUS_ICON_GRAD_PERIOD > 0f
                    ? ((loc2[0] + w / 2f) - STATUS_ICON_GRAD_LEFT) % STATUS_ICON_GRAD_PERIOD
                    : -1f;
            XposedBridge.log(LOG_PREFIX + "SIC-PIX batt=" + (isBatt ? 1 : 0)
                    + " res=" + statusIconResName(v)
                    + " cls=" + v.getClass().getSimpleName()
                    + " panel=" + sStatusIconPanelMode
                    + " mapped=" + m
                    + " " + w + "x" + h
                    + " blue=" + blue + " red=" + red + " other=" + other
                    + " redSample=" + rs + " blueSample=" + bs
                    + " tile[Left=" + STATUS_ICON_GRAD_LEFT
                    + " Top=" + STATUS_ICON_GRAD_TOP
                    + " W=" + STATUS_ICON_GRAD_W
                    + " H=" + STATUS_ICON_GRAD_H
                    + " P=" + STATUS_ICON_GRAD_PERIOD
                    + "] view[x=" + loc2[0] + " y=" + loc2[1]
                    + "] tileY=" + ty0 + ".." + ty1
                    + " phase=" + String.format(java.util.Locale.US, "%.0f", phase));
        } catch (Throwable ignored) {
        }
    }

    /** vc459: some ROM icon classes (StatIconView / TextView) override draw().
     *  Reflecting the hooked method re-enters this hook; with BYPASS set the
     *  original body never runs and the offscreen bitmap stays empty, so the
     *  icon is silently skipped. Call the nearest superclass draw instead. */
    /** vc746: 反射查找 Method 按类缓存，避免状态图标每帧重复 getDeclaredMethod。 */
    private static final WeakHashMap<Class<?>, Boolean> CLASS_HAS_DRAW_METHOD =
            new WeakHashMap<Class<?>, Boolean>();
    private static final WeakHashMap<Class<?>, java.lang.reflect.Method> DRAW_METHOD_BY_CLASS =
            new WeakHashMap<Class<?>, java.lang.reflect.Method>();

    private static java.lang.reflect.Method drawMethodForTint(View v,
                                                              java.lang.reflect.Method hooked) {
        try {
            Class<?> clazz = v.getClass();
            Boolean hasDraw = CLASS_HAS_DRAW_METHOD.get(clazz);
            if (hasDraw == null) {
                try {
                    clazz.getDeclaredMethod("draw", android.graphics.Canvas.class);
                    hasDraw = Boolean.TRUE;
                } catch (NoSuchMethodException ignored) {
                    hasDraw = Boolean.FALSE;
                }
                CLASS_HAS_DRAW_METHOD.put(clazz, hasDraw);
            }
            if (!hasDraw.booleanValue()) {
                return hooked; // class does not override draw; hooked method is safe
            }
            java.lang.reflect.Method cached = DRAW_METHOD_BY_CLASS.get(clazz);
            if (cached != null) return cached;
            for (Class<?> c = clazz.getSuperclass(); c != null && c != Object.class; c = c.getSuperclass()) {
                try {
                    java.lang.reflect.Method found =
                            c.getDeclaredMethod("draw", android.graphics.Canvas.class);
                    DRAW_METHOD_BY_CLASS.put(clazz, found);
                    return found;
                } catch (NoSuchMethodException ignored) { }
            }
        } catch (Throwable ignored) {
        }
        return hooked;
    }
    /** vc416: a new status icon View appeared. Request one coalesced refresh in 200ms. */
    /** vc445: user app notification icons must never join the system-icon row gradient. */
    /** vc451:地名/类名双判定；StatusBarIconView 只有在通知容器里才判为 App 通知图标。 */
    private static boolean statusIconNameHasNotification(String s) {
        if (s == null || s.isEmpty()) return false;
        String n = s.toLowerCase(java.util.Locale.ROOT);
        // 根容器 NotificationShadeWindowView 包含整个状态栏，不能因为它跳过所有系统图标。
        if (n.contains("notificationshade")) return false;
        if (n.contains("notification_container_parent") || n.contains("notificationpanel")
                || n.contains("notification_panel")) return false;
        return n.contains("notificationicon") || n.contains("notificationarea")
                || n.contains("notificationcontainer") || n.contains("notificationrow")
                || n.contains("notificationview") || n.contains("notificationbubble")
                || n.contains("notificationcontent") || n.contains("notificationheader")
                || n.contains("notificationtopline") || n.contains("notificationtext")
                || n.contains("headsup") || n.contains("heads_up")
                || n.equals("notification") || n.contains("notification_");
    }

    private static boolean parentChainHasNotification(View v) {
        android.view.ViewParent p = v == null ? null : v.getParent();
        while (p != null) {
            if (p instanceof View) {
                View pv = (View) p;
                for (Class<?> c = pv.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                    if (statusIconNameHasNotification(c.getName())
                            || statusIconNameHasNotification(c.getSimpleName())) return true;
                }
                if (statusIconNameHasNotification(statusIconResName(pv))) return true;
            }
            p = p.getParent();
        }
        return false;
    }

    private static final WeakHashMap<View, Boolean> NOTIFICATION_ICON_CACHE =
            new WeakHashMap<View, Boolean>();

    private static boolean isNotificationIcon(View v) {
        if (v == null) return false;
        Boolean cached = NOTIFICATION_ICON_CACHE.get(v);
        if (cached != null) return cached.booleanValue();
        boolean result = computeNotificationIcon(v);
        NOTIFICATION_ICON_CACHE.put(v, Boolean.valueOf(result));
        return result;
    }

    private static boolean computeNotificationIcon(View v) {
        boolean statusBarIconView = false;
        for (Class<?> c = v.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            String n = c.getName();
            if (n.equals("com.android.systemui.statusbar.StatusBarIconView")
                    || n.endsWith(".StatusBarIconView")) {
                statusBarIconView = true;
            }
            String simple = c.getSimpleName();
            if (statusIconNameHasNotification(n) || statusIconNameHasNotification(simple)) return true;
        }
        if (statusIconNameHasNotification(statusIconResName(v))) return true;
        if (statusBarIconView && parentChainHasNotification(v)) return true;
        CharSequence desc = v.getContentDescription();
        if (desc != null && statusIconNameHasNotification(String.valueOf(desc))) return true;
        return false;
    }

    /** vc452: 祖先链含类名与 res 名，用于识别「网速」这类 res 很泛的系统元素。 */
    private static String statusIconParentChain(View v) {
        StringBuilder sb = new StringBuilder();
        try {
            ViewParent parent = v == null ? null : v.getParent();
            for (int depth = 0; parent != null && depth < 12; depth++) {
                if (parent instanceof View) {
                    View pv = (View) parent;
                    sb.append(' ').append(pv.getClass().getName()).append(' ')
                            .append(pv.getClass().getSimpleName()).append(' ')
                            .append(statusIconResName(pv));
                }
                parent = parent.getParent();
            }
        } catch (Throwable ignored) {
        }
        return sb.toString();
    }

    /** vc454: container names identify icon ROWS, never individual icons.  This is the only
     *  name-based hint left, and it is deliberately broad across AOSP / ColorOS / MIUI / Nubia. */
    private static boolean statusIconNameHasRowContainer(String s) {
        if (s == null || s.isEmpty()) return false;
        String n = s.toLowerCase(Locale.ROOT);
        if (statusIconNameHasNotification(n)) return false;
        String[] markers = {
                "quick_qs_status_icons", "qs_status_bar_container", "statusicons", "status_icons",
                "systemiconarea", "system_icon_area", "status_bar_right", "statusbarright",
                "status_bar_end", "statusbarend", "statusiconcontainer", "status_bar_icon_area",
                "statusbariconcontainer", "iconcontainer"
        };
        for (String m : markers) {
            if (n.contains(m)) return true;
        }
        return false;
    }

    private static String statusIconIdentity(View v) {
        if (v == null) return "";
        StringBuilder sb = new StringBuilder();
        for (Class<?> c = v.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            sb.append(' ').append(c.getName()).append(' ').append(c.getSimpleName());
        }
        sb.append(' ').append(statusIconResName(v));
        return sb.toString();
    }

    private static boolean statusIconHostNameMatches(View v) {
        return statusIconNameHasRowContainer(statusIconIdentity(v));
    }

    /** vc808: Control Center tile captions ("蓝牙", "手电筒", ...) live under
     *  id/label_group or id/tile_label. They are text labels, never status icons. */
    private static final Map<View, Boolean> SIC_QS_LABEL_CACHE =
            Collections.synchronizedMap(new WeakHashMap<View, Boolean>());

    private static boolean isQsControlCenterTileView(View v) {
        if (v == null || !v.isAttachedToWindow()) return false;
        Boolean cached = SIC_QS_LABEL_CACHE.get(v);
        if (cached != null) return cached.booleanValue();
        boolean result = false;
        try {
            String chain = statusIconParentChain(v).toLowerCase(java.util.Locale.ROOT);
            result = chain.contains("label_group") || chain.contains("tile_label")
                    || chain.contains("qs_tile_container") || chain.contains("qs_fix_tile_container")
                    || chain.contains("qs_view_pager") || chain.contains("separate_hl_tile");
        } catch (Throwable t) {
            noteHookError(t);
        }
        SIC_QS_LABEL_CACHE.put(v, Boolean.valueOf(result));
        return result;
    }

    /** vc474: 面板内容（磁贴/通知行）的轻量祖先判定，只走资源名与类名短路词，命中即退出。 */
    private static boolean ancestorHasPanelContentMarker(View v) {
        if (v == null) return false;
        android.view.ViewParent p = v.getParent();
        for (int depth = 0; p != null && depth < 10; depth++) {
            if (p instanceof View) {
                View pv = (View) p;
                String res = statusIconResName(pv).toLowerCase(java.util.Locale.ROOT);
                if (res.contains("qs_tile") || res.contains("tilecontainer")
                        || res.contains("notificationrow") || res.contains("notificationcontainer")
                        || res.contains("notification_stack") || res.contains("qs_panel")) return true;
                String cls = pv.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT);
                if (cls.contains("qstile") || cls.contains("tilecontainer")
                        || cls.contains("notificationrow") || cls.contains("notificationcontainer")) return true;
            }
            p = p.getParent();
        }
        return false;
    }

    /** Structural exclusions: chrome that shares the row but is not an icon. */
    private static boolean isNonIconChrome(View v) {
        if (v == null) return false;
        String s = statusIconIdentity(v).toLowerCase(Locale.ROOT);
        CharSequence cd = v.getContentDescription();
        if (cd != null) s += ' ' + cd.toString().toLowerCase(Locale.ROOT);
        String[] excluded = {
                "cutout", "operatorname", "operator_name", "ongoingactivitychip",
                "chronometer", "progressbar", "space"
        };
        for (String k : excluded) {
            if (s.contains(k)) return true;
        }
        return false;
    }

    private static boolean isStatusBarIconViewClass(View v) {
        if (v == null) return false;
        for (Class<?> c = v.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            if (c.getSimpleName().equals("StatusBarIconView")
                    || c.getName().endsWith(".StatusBarIconView")) return true;
        }
        return false;
    }

    private static boolean parentChainHasStatusIconHost(View v) {
        android.view.ViewParent p = v == null ? null : v.getParent();
        int depth = 0;
        while (p != null && depth++ < 14) {
            if (p instanceof View && statusIconHostNameMatches((View) p)) return true;
            p = p.getParent();
        }
        return false;
    }

    /** Nubia notification icons are StatusBarIconView outside a system icon row container. */
    private static boolean isUnhostedStatusBarIconView(View v) {
        return isStatusBarIconViewClass(v) && !parentChainHasStatusIconHost(v);
    }

    /** vc458: the pull-down notification shade owns a separate top icon row whose leaves
     *  are StatIconView-style views the collapsed-row shape test rejected.  In the panel
     *  state accept any icon-sized visible leaf inside the top band, but never an App
     *  notification icon and never chrome.  The y band (top 260px) keeps notification-list
     *  App icons, which sit far below, out of the row. */
    private static boolean isPanelTopBandLeaf(View v) {
        return isPanelTopBandLeaf(v, false);
    }

    /** vc460: when the view is provably inside SystemUI's own statusIcons row,
     *  an over-broad notification ancestor must not erase a real system icon. */
    private static boolean isPanelTopBandLeaf(View v, boolean systemRow) {
        if (v == null || v == sClockView || !v.isAttachedToWindow()
                || v.getVisibility() != View.VISIBLE) return false;
        if (!systemRow && isNotificationIcon(v)) return false;
        if (!systemRow && isNonIconChrome(v)) return false;
        // vc474: 磁贴/通知行等面板内容容器在入口剪掉；SystemUI 自身状态行成员不受影响。
        if (!systemRow && !STATUS_ICON_ROW_MEMBERS.contains(v) && ancestorHasPanelContentMarker(v)) return false;
        int w = v.getWidth(), h = v.getHeight();
        if (w < 8 || h < 8 || w > 180 || h > 120) return false;
        if (v instanceof TextView) {
            CharSequence text = ((TextView) v).getText();
            if (TextUtils.isEmpty(text) || looksLikeClockText(text) || isDateLikeText(text)) return false;
        }
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        if (loc[1] < -8 || loc[1] > 260) return false;
        return true;
    }

    /** vc464: inside SystemUI's own statusIcons row (confirmed by ancestor resource name),
     *  fall back to the vc428 geometry rule.  The strict structural/notification heuristics
     *  wrongly rejected real system icons such as the ringer bell, HD badge and the speed
     *  TextViews, which vc428 tinted fine.  App notification icons never live in a
     *  statusIcons/quick_qs_status_icons row, so this cannot re-introduce the Nubia bug. */
    private static boolean isSystemRowRelaxedShape(View v) {
        if (v == null || v == sClockView || !v.isAttachedToWindow()
                || v.getVisibility() != View.VISIBLE) return false;
        if (isStatusBarIconViewClass(v) && !parentChainHasStatusIconHost(v)) return false;
        int w = v.getWidth(), h = v.getHeight();
        if (w < 8 || h < 8 || w > 180 || h > 120) return false;
        if (v instanceof TextView) {
            CharSequence text = ((TextView) v).getText();
            if (TextUtils.isEmpty(text) || looksLikeClockText(text) || isDateLikeText(text)) return false;
        }
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        return loc[1] >= -8 && loc[1] <= 300;
    }

    /** vc454: pure geometry/lifecycle test.  No per-icon name is consulted. */
    private static boolean isPlausibleStatusIconShape(View v, boolean panel) {
        if (v == null || v == sClockView || !v.isAttachedToWindow()
                || v.getVisibility() != View.VISIBLE) return false;
        if (isQsControlCenterTileView(v)) return false;
        if (isShadeSystemRowChild(v) && isSystemRowRelaxedShape(v)) return true;
        if (panel && isPanelTopBandLeaf(v)) return true;
        int maxW = panel ? 180 : 120;
        int maxH = panel ? 120 : 80;
        int w = v.getWidth(), h = v.getHeight();
        if (w < 8 || h < 8 || w > maxW || h > maxH) return false;
        if (isNotificationIcon(v) || isUnhostedStatusBarIconView(v) || isNonIconChrome(v)) return false;
        if (v instanceof TextView) {
            CharSequence text = ((TextView) v).getText();
            if (TextUtils.isEmpty(text) || looksLikeClockText(text) || isDateLikeText(text)) return false;
        }
        return true;
    }

    /** Composite icon such as HD + 1/2: colour the whole unit instead of its loose children. */
    private static boolean isCompositeStatusIcon(View v, boolean panel) {
        if (!(v instanceof ViewGroup)) return false;
        if (!isPlausibleStatusIconShape(v, panel)) return false;
        ViewGroup g = (ViewGroup) v;
        if (g.getBackground() == null && g.getChildCount() < 2) return false;
        int visible = 0;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c != null && c.isAttachedToWindow() && c.getVisibility() == View.VISIBLE) visible++;
        }
        return visible > 0 || g.getBackground() != null;
    }

    private static boolean isLeafStatusIcon(View v, boolean panel) {
        if (v instanceof ViewGroup) return isCompositeStatusIcon(v, panel);
        return isPlausibleStatusIconShape(v, panel);
    }

    private static int countPlausibleIconChildren(ViewGroup g, boolean panel) {
        if (g == null) return 0;
        int count = 0;
        for (int i = 0; i < g.getChildCount(); i++) {
            if (isLeafStatusIcon(g.getChildAt(i), panel)) count++;
        }
        return count;
    }

    /** A row host is a compact horizontal group of icon-sized elements near the screen top.
     *  Host names are hints; the geometry test is the portable rule on unknown ROMs. */
    private static boolean isStatusIconRowHost(ViewGroup g, boolean panel, int clockRight) {
        if (g == null || !g.isAttachedToWindow() || g.getVisibility() != View.VISIBLE) return false;
        if (isNotificationIcon(g) || isNonIconChrome(g) || isCompositeStatusIcon(g, panel)) return false;
        int[] loc = new int[2];
        g.getLocationOnScreen(loc);
        int w = g.getWidth(), h = g.getHeight();
        if (w < 60 || h < 12 || h > (panel ? 140 : 100)) return false;
        if (loc[1] < -8 || loc[1] > (panel ? 260 : 220)) return false;
        int children = countPlausibleIconChildren(g, panel);
        if (children < 2) return false;
        boolean named = statusIconHostNameMatches(g);
        int screenW = g.getResources().getDisplayMetrics().widthPixels;
        if (!named && w > screenW * 0.72f) return false;
        int right = 0;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (!isLeafStatusIcon(c, panel)) continue;
            int[] cl = new int[2];
            c.getLocationOnScreen(cl);
            if (clockRight > 0) {
                if (cl[0] + c.getWidth() / 2 >= clockRight - 4) right++;
            } else if (cl[0] > screenW * 0.35f) {
                right++;
            }
        }
        return right * 2 >= children;
    }

    private static void setStatusIconRowHostInfo(View host) {
        if (host == null) return;
        sStatusIconRowHostRes = statusIconResName(host);
        sStatusIconRowHostCls = host.getClass().getName();
        sStatusIconRowHostBasis = statusIconHostNameMatches(host) ? "container-name" : "structure";
    }

    private static void findStatusIconRowHosts(View v, boolean panel, int clockRight,
                                               List<ViewGroup> out, java.util.Set<View> seen, int depth) {
        if (v == null || depth > 14 || out.size() >= 12) return;
        if (v.isAttachedToWindow() && v.getVisibility() == View.VISIBLE) {
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                if (isStatusIconRowHost(g, panel, clockRight) && seen.add(g)) out.add(g);
                for (int i = 0; i < g.getChildCount() && out.size() < 12; i++) {
                    findStatusIconRowHosts(g.getChildAt(i), panel, clockRight, out, seen, depth + 1);
                }
            }
        }
    }

    /** vc454: second guard at draw time; classification is structural, not a name list. */
    private static boolean isStructurallyClassified(View v) {
        return isPlausibleStatusIconShape(v, sStatusIconPanelMode);
    }

    /** vc747: QS 头部/真实状态栏的 StatusIconContainer 子节点，首帧也允许立即上色。 */
    private static boolean isStatusIconContainerChild(View v) {
        try {
            String chain = statusIconParentChain(v).toLowerCase(java.util.Locale.ROOT);
            return chain.contains("statusiconcontainer") || chain.contains("status_icons")
                    || chain.contains("statusicons");
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void noteNewStatusIcon(View v) {
        try {
            if (!isShadeSystemRowChild(v) && isNotificationIcon(v)) {
                sStatusIconNotifBlocked++;
                STATUS_ICON_SKIP_REASONS.put(v, "通知图标（App 内容，不上色）");
                return;
            }
            if (!isStructurallyClassified(v)) {
                noteStatusIconStructuralSkip();
                STATUS_ICON_SKIP_REASONS.put(v, "新图标结构不匹配（保守跳过）");
                return;
            }
            if (v == null || v == sClockView || !v.isAttachedToWindow()
                    || v.getVisibility() != View.VISIBLE) {
                return;
            }
            if (STATUS_ICON_DRAW_COLORS.containsKey(v) || STATUS_ICON_PENDING.contains(v)) {
                return;
            }
            int w = v.getWidth(), h = v.getHeight();
            if (w < 8 || h < 8 || w > 160 || h > 96) {
                return;
            }
            int[] loc = new int[2];
            v.getLocationOnScreen(loc);
            if (loc[1] < -8 || loc[1] > 220) {
                return;
            }
            int screenW = v.getResources().getDisplayMetrics().widthPixels;
            if (loc[0] < screenW * 0.42f) {
                return;
            }
            if (v instanceof TextView) {
                CharSequence text = ((TextView) v).getText();
                if (TextUtils.isEmpty(text) || looksLikeClockText(text) || isDateLikeText(text)) {
                    return;
                }
            }
            if (STATUS_ICON_GRAD_W > 0) {
                int margin = Math.max(24, Math.round(v.getResources().getDisplayMetrics().density * 24f));
                if (loc[0] + w < STATUS_ICON_GRAD_LEFT - margin) {
                    return;
                }
                if (loc[0] > STATUS_ICON_GRAD_LEFT + STATUS_ICON_GRAD_W + margin) {
                    return;
                }
            }
            // vc474: 新 View 必须能证明自己住在 SystemUI 自己的状态行里，才允许补上色。
            // 面板的通知正文/磁贴标签没有 statusicons/quick_qs_status_icons 祖先，天然被挡住。
            if (!isShadeSystemRowChild(v) && !isStatusIconContainerChild(v)) {
                if (BuildConfig.ENABLE_DIAGNOSTICS) {
                    XposedBridge.log(LOG_PREFIX + "SIC-NEWICON-SKIP res="
                            + statusIconResName(v) + " cls=" + v.getClass().getSimpleName()
                            + " notRow=true");
                }
                return;
            }
            STATUS_ICON_PENDING.add(v);
            sStatusIconNewHits++;
            scheduleStatusIconRefresh(200L);
            // vc418: colour the brand-new View on its very first frame using the cached band.
            int sampled = sampleStatusIconColor(v);
            if (sampled != 0) {
                int color = visibleStatusIconColor(sampled);
                STATUS_ICON_DRAW_COLORS.put(v, color);
                if (tintStatusIcon(v, color)) STATUS_ICON_TINTED.add(v);
            }
        } catch (Throwable ignored) {
        }
    }

    /** vc418: sample the cached gradient band at this View centre. */
    private static int sampleStatusIconColor(View v) {
        try {
            if (v == null || STATUS_ICON_GRAD_W <= 0 || STATUS_ICON_GRAD_H <= 0) return 0;
            int[] loc = new int[2];
            v.getLocationOnScreen(loc);
            int cx = loc[0] + v.getWidth() / 2;
            int cy = loc[1] + v.getHeight() / 2;
            Bitmap band = STATUS_ICON_GRAD_BAND;
            if (band != null && !band.isRecycled()) {
                int px = Math.max(0, Math.min(band.getWidth() - 1, cx - STATUS_ICON_GRAD_LEFT));
                int py = Math.max(0, Math.min(band.getHeight() - 1, cy - STATUS_ICON_GRAD_TOP));
                return band.getPixel(px, py);
            }
            int[] stops = STATUS_ICON_GRAD_STOPS;
            if (stops != null && stops.length >= 2) {
                // vc475: 线性 MIRROR 平铺折回；波浪切割(21)是 REPEAT 平铺，纯 mod。
                boolean horizontal = STATUS_ICON_GRAD_DIR != ClockSecondsConfig.GRADIENT_DIRECTION_VERTICAL
                        && STATUS_ICON_GRAD_DIR != ClockSecondsConfig.GRADIENT_DIRECTION_BTT;
                float period = horizontal ? STATUS_ICON_GRAD_PERIOD : 0f;
                float span = period > 0f ? period : (float) STATUS_ICON_GRAD_W;
                if (period > 0f && STATUS_ICON_GRAD_DIR == ClockSecondsConfig.GRADIENT_DIRECTION_WAVE_SLICE) {
                    float t = (cx - STATUS_ICON_GRAD_LEFT) / period;
                    t -= (float) Math.floor(t);
                    return lerpColor(stops[0], stops[stops.length - 1], t);
                }
                float t = period > 0f
                        ? GradientPeriodMath.mirrorPhase(cx - STATUS_ICON_GRAD_LEFT, period)
                        : GradientPeriodMath.linearPhase(cx - STATUS_ICON_GRAD_LEFT, span);
                return lerpColor(stops[0], stops[stops.length - 1], t);
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    /** vc477: 电池位于状态栏图标行色带之外时，按时钟同口径的周期相位续算色带色。
     *  周期方向(0..7 / WAVE_SLICE 21)用 mirror/repeat 折回并走完整色标；其余特效方向只夹到边界。 */
    private static int statusIconBandColorAt(int sx, int sy, int fallback) {
        Bitmap band = STATUS_ICON_GRAD_BAND;
        if (band != null && !band.isRecycled() && STATUS_ICON_GRAD_W > 0 && STATUS_ICON_GRAD_H > 0) {
            if (sx >= 0 && sy >= 0 && sx < band.getWidth() && sy < band.getHeight()) {
                return band.getPixel(sx, sy);
            }
            int dir = STATUS_ICON_GRAD_DIR;
            int[] stops = STATUS_ICON_GRAD_STOPS;
            boolean periodic = dir >= ClockSecondsConfig.GRADIENT_DIRECTION_HORIZONTAL
                    && dir <= ClockSecondsConfig.GRADIENT_DIRECTION_BLTR
                    || dir == ClockSecondsConfig.GRADIENT_DIRECTION_WAVE_SLICE;
            if (periodic && stops != null && stops.length >= 2) {
                boolean horizontal = dir != ClockSecondsConfig.GRADIENT_DIRECTION_VERTICAL
                        && dir != ClockSecondsConfig.GRADIENT_DIRECTION_BTT;
                float dx = horizontal ? (float) sx : (float) sy;
                float period = STATUS_ICON_GRAD_PERIOD;
                float span = period > 0f ? period
                        : (horizontal ? (float) STATUS_ICON_GRAD_W : (float) STATUS_ICON_GRAD_H);
                float t;
                if (dir == ClockSecondsConfig.GRADIENT_DIRECTION_WAVE_SLICE && span > 0f) {
                    t = dx / span;
                    t -= (float) Math.floor(t);
                } else if (period > 0f) {
                    t = GradientPeriodMath.mirrorPhase(dx, period);
                } else {
                    t = GradientPeriodMath.linearPhase(dx, span);
                }
                return sampleStopColor(stops, t);
            }
            int cx = Math.max(0, Math.min(band.getWidth() - 1, sx));
            int cy = Math.max(0, Math.min(band.getHeight() - 1, sy));
            return band.getPixel(cx, cy);
        }
        return fallback;
    }

    /** vc453: one immediate recolour on top-edge panel gesture; keep the 1s tick for power saving. */
    private static void handleStatusIconPanelTouch(MotionEvent ev) {
        if (!sStatusIconGradientOn || sSelfDisabled || ev == null) return;
        if (ev.getActionMasked() != MotionEvent.ACTION_DOWN) return;
        if (ev.getRawY() > 180f) return;
        long now = System.currentTimeMillis();
        if (now - sLastStatusIconPanelTouch < 700L) return;
        sLastStatusIconPanelTouch = now;
        scheduleStatusIconRefresh(120L);
    }

    /** vc809: config/rotation change -> several fast re-applies before the 1s ticker catches up. */
    private static void scheduleStatusIconOrientationReflow() {
        if (!sStatusIconGradientOn || sSelfDisabled) return;
        Handler h = sStatusIconHandler;
        if (h == null) {
            h = new Handler(Looper.getMainLooper());
            sStatusIconHandler = h;
        }
        final Handler fh = h;
        for (final long delay : new long[]{0L, 150L, 400L, 800L, 1500L, 2500L}) {
            fh.postDelayed(new Runnable() {
                @Override public void run() {
                    if (!sStatusIconGradientOn || sSelfDisabled) return;
                    try {
                        sStatusIconForceRepaint = true;
                        applyStatusIconGradientFromClock();
                    } catch (Throwable ignored) { }
                }
            }, delay);
        }
    }

    private static void scheduleStatusIconRefresh(long delayMs) {
        if (!sStatusIconGradientOn || sSelfDisabled || sStatusIconRefreshScheduled) {
            return;
        }
        sStatusIconRefreshScheduled = true;
        Handler h = sStatusIconHandler;
        if (h == null) {
            h = new Handler(Looper.getMainLooper());
            sStatusIconHandler = h;
        }
        h.postDelayed(new Runnable() {
            @Override public void run() {
                sStatusIconRefreshScheduled = false;
                if (!sStatusIconGradientOn || sSelfDisabled) {
                    return;
                }
                try {
                    applyStatusIconGradientFromClock();
                } catch (Throwable ignored) {
                }
            }
        }, Math.max(50L, delayMs));
    }

    private static final XC_MethodHook STATUS_ICON_DRAW_CALLBACK = new XC_MethodHook() {
        @Override
        protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) {
            handleStatusIconDraw(param);
        }
    };

    private static void hookStatusIconOnDraw(View v) {
        if (v == null) return;
        Class<?> c = v.getClass();
        if (c.getSimpleName().contains("TextView")) {
            return;
        }
        boolean battery = isBatteryIcon(v);
        synchronized (STATUS_ICON_HOOKED_CLASSES) {
            if (STATUS_ICON_HOOKED_CLASSES.contains(c)) return;
            STATUS_ICON_HOOKED_CLASSES.add(c);
        }
        try {
            // vc648: ColorOS16 StatBatteryMeterView draws the whole battery in dispatchDraw();
            // it declares no draw()/onDraw(), so the old class hook was a silent no-op
            // (SIC-ROW battery drawHits=0, white empty slot stayed system-painted).
            if (battery && declaresCanvasMethod(c, "dispatchDraw")) {
                XposedBridge.hookAllMethods(c, "dispatchDraw", STATUS_ICON_DRAW_CALLBACK);
                if (BuildConfig.ENABLE_DIAGNOSTICS) {
                    XposedBridge.log(LOG_PREFIX + "SIC-BATTERY-HOOK dispatchDraw " + c.getName());
                }
            } else {
                XposedBridge.hookAllMethods(c, "draw", STATUS_ICON_DRAW_CALLBACK);
            }
        } catch (Throwable t) {
            XposedBridge.log(LOG_PREFIX + "status-icon class hook failed: " + c.getName() + " -> " + t);
        }
    }

    private static boolean declaresCanvasMethod(Class<?> c, String name) {
        try {
            c.getDeclaredMethod(name, android.graphics.Canvas.class);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** vc655: DEBUG 只读探针：谁在改锁屏/AOD 电池百分比文字颜色或背景，记录调用栈。 */
    private static final java.util.WeakHashMap<View, Long> LOCKSCREEN_TEXT_CHANGE_AT =
            new java.util.WeakHashMap<View, Long>();
    private static final XC_MethodHook LOCKSCREEN_BATTERY_TEXT_HOOK = new XC_MethodHook() {
        @Override
        protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) {
            try {
                if (!(param.thisObject instanceof TextView)) return;
                TextView tv = (TextView) param.thisObject;
                String res = statusIconResName(tv).toLowerCase(Locale.ROOT);
                String cls = tv.getClass().getName().toLowerCase(Locale.ROOT);
                if (!(res.contains("battery") || res.contains("aod") || cls.contains("battery"))) return;
                if (tv.getWidth() <= 0 || tv.getHeight() <= 0) return;
                long now = System.currentTimeMillis();
                Long last = LOCKSCREEN_TEXT_CHANGE_AT.get(tv);
                if (last != null && now - last.longValue() < 800L) return;
                LOCKSCREEN_TEXT_CHANGE_AT.put(tv, Long.valueOf(now));
                StringBuilder sb = new StringBuilder("SIC-AOD-TEXT method=")
                        .append(param.method.getName())
                        .append(" old=#").append(String.format(java.util.Locale.US, "%08X", tv.getCurrentTextColor()))
                        .append(" arg=").append(param.args != null && param.args.length > 0
                                ? String.valueOf(param.args[0]) : "")
                        .append(" res=").append(res)
                        .append(" caller=");
                StackTraceElement[] st = new Throwable().getStackTrace();
                for (int i = 2; i < st.length && i < 10; i++) {
                    if (i > 2) sb.append(" <- ");
                    sb.append(st[i].getClassName()).append('#').append(st[i].getMethodName());
                }
                XposedBridge.log(LOG_PREFIX + sb.toString());
            } catch (Throwable ignored) {
            }
        }
    };

    private static void installLockscreenBatteryTextHook() {
        if (!BuildConfig.ENABLE_DIAGNOSTICS) return;
        try {
            XposedBridge.hookAllMethods(TextView.class, "setTextColor", LOCKSCREEN_BATTERY_TEXT_HOOK);
            XposedBridge.hookAllMethods(TextView.class, "setBackgroundColor", LOCKSCREEN_BATTERY_TEXT_HOOK);
            XposedBridge.hookAllMethods(TextView.class, "setBackground", LOCKSCREEN_BATTERY_TEXT_HOOK);
        } catch (Throwable ignored) {
        }
    }

    private static void installClockAlphaDiagHook() {
        if (!BuildConfig.ENABLE_DIAGNOSTICS) return;
        try {
            XposedBridge.hookAllMethods(android.view.View.class, "setAlpha", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof android.view.View)) return;
                        android.view.View v = (android.view.View) param.thisObject;
                        if (!v.getClass().getName().contains("StatClock")) return;
                        CharSequence txt = v instanceof TextView
                                ? ((TextView) v).getText() : "";
                        android.graphics.Rect r = new android.graphics.Rect();
                        boolean visible = v.getGlobalVisibleRect(r);
                        if (WRITING_CLOCK.get()) return;
                        Spanned sp = txt instanceof Spanned ? (Spanned) txt : null;
                        int gs = sp == null ? 0 : sp.getSpans(0, sp.length(),
                                GradientTextSpan.class).length;
                        int fs = sp == null ? 0 : sp.getSpans(0, sp.length(),
                                ForegroundColorSpan.class).length;
                        ViewParent parent = v.getParent();
                        float parentAlpha = parent instanceof android.view.View
                                ? ((android.view.View) parent).getAlpha() : -1f;
                        XposedBridge.log(LOG_PREFIX + "SIC-CLOCK-ALPHA id="
                                + System.identityHashCode(v) + " alpha=" + v.getAlpha()
                                + " parentAlpha=" + parentAlpha + " visible=" + visible
                                + " rect=" + r + " layer=" + v.getLayerType()
                                + " gs=" + gs + " fs=" + fs + " text=" + txt
                                + " sClockId=" + (sClockView == null ? 0
                                : System.identityHashCode(sClockView)));
                        // vc693: 只修日志里的反相时序：显示帧 alpha=1 但渐变 span 被洗掉时，
                        // 必须在这一帧重贴；否则补色落在下一隐藏帧，用户仍看到黑字。
                        if (!sSelfDisabled && sGradientOn && !secondsOn()
                                && v instanceof TextView && v.getAlpha() >= 0.99f && gs == 0
                                && isStatusBarClock((TextView) v)
                                && isClockEnabled((TextView) v)) {
                            writeMinuteOnly((TextView) v);
                            XposedBridge.log(LOG_PREFIX + "SIC-CLOCK-ALPHA-REAPPLY id="
                                    + System.identityHashCode(v) + " alpha=" + v.getAlpha());
                        }
                    } catch (Throwable ignored) { }
                }
            });
        } catch (Throwable ignored) { }
    }

    /** vc810: debug source set ClockVisibilityDiag accessors; no behavior in release. */
    static View clockDiagCachedClock() { return sClockView; }
    static java.util.List<WeakReference<TextView>> clockDiagCandidates() { return sClockCandidates; }
    static boolean clockDiagContainsCandidate(View v) { return sClockCandidatesContains(v); }
    static String clockDiagResName(View v) { return statusIconResName(v); }
    static String clockDiagParentChain(View v) { return statusIconParentChain(v); }
    static boolean clockDiagReapplyMark(View v) {
        return v instanceof TextView && rebuildMarkNow((TextView) v, true);
    }
    static boolean clockDiagIslandVisible() {
        try {
            return islandSnapshotJson().optInt("islandLaidOutCount", 0) > 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void installStatusIconDrawHook() {
        if (sStatusIconDrawHooked) {
            return;
        }
        sStatusIconDrawHooked = true;
        try {
            XposedBridge.hookAllMethods(View.class, "draw", STATUS_ICON_DRAW_CALLBACK);
        } catch (Throwable t) {
            XposedBridge.log(LOG_PREFIX + "status-icon draw hook failed: " + t);
        }
    }


    private static void applyStatusIconGradientFromClock() {
        TextView clock = sClockView;
        if (clock == null || !clock.isAttachedToWindow()) {
            // vc410: status bar can replace the clock view; refresh the cache before giving up,
            // otherwise the icon ticker stops recapturing newly added icons for tens of seconds.
            TextView best = pickClockView();
            if (best != null) {
                clock = best;
                sClockView = best;
            }
        }
        if (clock == null || !clock.isAttachedToWindow()) {
            return;
        }
        applyStatusIconGradient(clock.getContext());
    }

    /** 采集 + 上色；广播开启和每秒兜底共用。 */
    /** G22: repaint the row members that are really on screen after the switch flips.
     *  The switch pass rebuilds STATUS_ICON_VIEWS (proved: 23->6) and only plain-invalidates
     *  them, which the static battery ignores (vc476); repainting the previous member
     *  snapshot via invalidateStatusIconTree + root requestLayout is what a screen change
     *  or a gradient-form switch was silently doing for the user. */
    private static void repaintPaintedStatusIconRow(TextView anchorClock, List<View> paintedBefore, String why) {
        // G17/vc576: never read only the post-apply snapshot here; applyStatusIconGradient
        // overwrites it with the rebuilt row and can drop the battery child from the targets.
        List<View> targets = StatusIconRepaintTargets.merge(paintedBefore, sStatusIconPaintedMembers);
        int n = 0;
        for (View pv : targets) {
            if (pv == null || !pv.isAttachedToWindow()) continue;
            invalidateStatusIconTree(pv, 0);
            n++;
        }
        View root = null;
        if (anchorClock != null) {
            root = anchorClock.getRootView();
        } else if (sClockView != null) {
            root = sClockView.getRootView();
        }
        if (root instanceof ViewGroup) {
            try {
                ((ViewGroup) root).invalidate();
                root.requestLayout();
            } catch (Throwable ignored) {
            }
        }
        if (BuildConfig.ENABLE_DIAGNOSTICS) {
            XposedBridge.log(LOG_PREFIX + "SIC-REPAINT " + why + " members=" + n
                    + " root=" + (root == null ? "null" : root.getClass().getSimpleName()));
        }
    }
    private static void applyStatusIconGradient(Context ctx) {
        TextView clock = sClockView;
        if (clock == null || !clock.isAttachedToWindow()) {
            TextView best = pickClockView();
            if (best != null) { clock = best; sClockView = best; }
        }
        if (clock == null || !clock.isAttachedToWindow()) {
            return;
        }
        View root = clock.getRootView();
        STATUS_ICON_VIEWS.clear();
        // vc809: orientation changes leave old-orientation pending views and row samples.
        // Reset them before collection (this block must run regardless of panelMode).
        int orientationNow = ctx.getResources().getConfiguration().orientation;
        if (sStatusIconOrientation != orientationNow) {
            sStatusIconOrientation = orientationNow;
            sStatusIconOrientationReset = true;
            synchronized (SIC_ROW_BOUNDS_LOCK) { sRowSampleCount = 0; }
            STATUS_ICON_PENDING.clear();
            sStatusIconForceRepaint = true;
            if (BuildConfig.ENABLE_DIAGNOSTICS) {
                XposedBridge.log(LOG_PREFIX + "SIC-ORIENTATION " + orientationNow
                        + " pending=" + STATUS_ICON_PENDING.size());
            }
        }
        // vc454: reset structural diagnostics every pass.
        sStatusIconUnknownSkipped = 0;
        sStatusIconStructuralSkipped = 0;
        sStatusIconCompositeCount = 0;
        sStatusIconRowHostRes = "";
        sStatusIconRowHostCls = "";
        sStatusIconRowHostBasis = "";
        sStatusIconNotifBlocked = 0;
        STATUS_ICON_SKIP_REASONS.clear();
        if (!(root instanceof ViewGroup)) {
            return;
        }
        boolean prevPanel = sStatusIconPanelMode;
        collectStatusIconGroup(clock, (ViewGroup) root);
        if (BuildConfig.ENABLE_DIAGNOSTICS && prevPanel != sStatusIconPanelMode) {
            XposedBridge.log(LOG_PREFIX + "SIC-MODE panel=" + sStatusIconPanelMode
                    + " host=" + sStatusIconRowHostRes + "/" + sStatusIconRowHostCls);
        }
        if (!sStatusIconPanelMode && !STATUS_ICON_PENDING.isEmpty()) {
            for (View pv : new ArrayList<View>(STATUS_ICON_PENDING)) {
                if (pv != null && pv.isAttachedToWindow() && pv.getVisibility() == View.VISIBLE) {
                    STATUS_ICON_VIEWS.add(pv);
                }
            }
        }
        // vc680: 成员集合会出现「父容器 6 个」和「父容器+嵌套叶 21/22 个」交替；
        // 容器本身 drawHits=0，真正绘制的是叶子。统一折叠成叶子，消除 9/17/20 抖动。
        // 必须在 pending 合并之后做，否则 pending 里的父容器又被加回来。
        normalizeStatusIconLeaves();
        // vc474: 每轮采集后重建行成员集合；绘制层与复检只查这个集合，O(1)。
        STATUS_ICON_ROW_MEMBERS.clear();
        for (View rv : STATUS_ICON_VIEWS) {
            if (rv != null) STATUS_ICON_ROW_MEMBERS.add(rv);
        }
        List<View> icons = statusIconList();
        // vc445: notification icons are user app content; never count them as row members.
        int notifBlocked = 0;
        for (View nv : new ArrayList<View>(icons)) {
            if (isNotificationIcon(nv)) notifBlocked++;
        }
        sStatusIconNotifBlocked = notifBlocked;
        for (View cv : icons) {
            if (cv instanceof ViewGroup) sStatusIconCompositeCount++;
        }
        if (notifBlocked > 0) {
            List<View> filtered = new ArrayList<View>();
            for (View fv : icons) {
                if (!isNotificationIcon(fv)) filtered.add(fv);
            }
            icons = filtered;
        }
        if (icons.size() < 2) {
            return;
        }
        for (View hv : icons) {
            hookStatusIconOnDraw(hv);
        }

        int[] loc = new int[2];
        int rowLeft = Integer.MAX_VALUE, rowRight = Integer.MIN_VALUE;
        int rowTop = Integer.MAX_VALUE, rowBottom = Integer.MIN_VALUE;
        View batteryAnchor = null;
        int batteryAnchorH = 0;
        View batteryLeaf = null;
        int batteryLeafH = 0;
        for (View v : icons) {
            // The row's vertical reference is the battery container (70px in the status
            // bar, 112px in the panel), never the 56px battery_icon_view child.  Picking
            // the tallest battery candidate makes that choice explicit.
            if (isBatteryIcon(v) && !isBatteryNumberText(v)
                    && v.getHeight() > batteryAnchorH) {
                batteryAnchor = v;
                batteryAnchorH = v.getHeight();
            }
        }
        // G19: the wave band's vertical scale must follow the battery ICON, not the row
        // container — the same 56px icon covered 80% of a 70px status-bar band but only 50%
        // of the 112px shade band, which is the reported "shade gradient looks different".
        // Any battery candidate shorter than the container is that icon leaf.
        for (View v : icons) {
            if (v != batteryAnchor && isBatteryIcon(v) && !isBatteryNumberText(v)
                    && v.getHeight() > batteryLeafH && v.getHeight() <= batteryAnchorH) {
                batteryLeaf = v;
                batteryLeafH = v.getHeight();
            }
        }
        // vc478-fix: the icon row must be anchored to the battery container, not to the
        // tallest view in the list.  During a shade transition ColorOS keeps panel-header
        // views (86/112px tall) attached for a few frames; using their min/max made the
        // row 119px tall and 31px wider, moved the wave-slice split away from the battery
        // centre and tinted the battery with the red half of the gradient.
        if (batteryAnchor != null) {
            batteryAnchor.getLocationOnScreen(loc);
            int anchorH = Math.max(1, batteryAnchor.getHeight());
            STATUS_ICON_BATTERY_RECT.set(loc[0], loc[1], loc[0] + batteryAnchor.getWidth(), loc[1] + anchorH);
            sStatusIconBatteryRectValid = true;
            // G19: 5/4 of the battery icon height reproduces the status-bar band exactly
            // (56 -> 70) and collapses the shade's 112px band to the same scale.
            int bh = anchorH;
            if (batteryLeafH > 0) {
                bh = Math.max(8, Math.min(anchorH, Math.round(batteryLeafH * 5f / 4f)));
            }
            int bc = loc[1] + anchorH / 2;
            rowTop = bc - bh / 2;
            rowBottom = rowTop + bh;
            int maxH = Math.max(8, bh * 6 / 5);
            for (View v : icons) {
                v.getLocationOnScreen(loc);
                int vh = v.getHeight();
                int vc = loc[1] + vh / 2;
                // vc681: 外部百分比是 70px 高的 TextView，比电池锚点 56px 的
                // 5/4 行高上限多 3px；它被排除后整排渐变在 1071 结束，百分比
                // 从 1072 才开始，视觉上就断成两段。百分比必须纳入行带。
                boolean batteryText = isBatteryTextLike(v) || isBatteryNumberText(v);
                if (v != batteryAnchor && !batteryText
                        && (vh > maxH || vc < rowTop || vc > rowBottom)) {
                    continue;
                }
                rowLeft = Math.min(rowLeft, loc[0]);
                rowRight = Math.max(rowRight, loc[0] + v.getWidth());
            }
        } else {
            for (View v : icons) {
                v.getLocationOnScreen(loc);
                rowLeft = Math.min(rowLeft, loc[0]);
                rowRight = Math.max(rowRight, loc[0] + v.getWidth());
                rowTop = Math.min(rowTop, loc[1]);
                rowBottom = Math.max(rowBottom, loc[1] + v.getHeight());
            }
        }
        if (rowRight <= rowLeft) {
            return;
        }
        if (rowBottom <= rowTop) rowBottom = rowTop + 1;

        // vc676: 面板过渡时 batteryAnchor 会把其他图标筛掉，right 从 1067 跳到 1018，
        // 旧逻辑一看到 right 变化就清空窗口，band 塌成 91。这里不按 right 清空，
        // 只按时间淘汰样本：过渡期间保留整排宽度，稳定后 2 秒内自然收敛。
        if (!sStatusIconPanelMode && isOplusDevice()) {
            synchronized (SIC_ROW_BOUNDS_LOCK) {
                long now = android.os.SystemClock.uptimeMillis();
                // vc809: orientation change is handled at apply entry; never seed the new
                // orientation with the previous screen coordinates again. (Both orientations
                // are 504 wide, but landscape x2173..2677 and portrait x666..1170 union to
                // 2011, keeping icons solid for SIC_ROW_WINDOW_MS after rotation.)
                // vc677: 面板停留超过 2 秒会让窗口为空，旋转/收起后的第一拍又会塌成 91。
                // 用上一帧已生效的行带做种子，只桥接这一拍，随后仍按新样本收敛。
                if (sRowSampleCount == 0 && STATUS_ICON_GRAD_W > 0
                        && !sStatusIconOrientationReset) {
                    sRowSampleAt[0] = now;
                    sRowSampleLeft[0] = STATUS_ICON_GRAD_LEFT;
                    sRowSampleRight[0] = STATUS_ICON_GRAD_LEFT + STATUS_ICON_GRAD_W;
                    sRowSampleCount = 1;
                }
                int kept = 0;
                for (int i = 0; i < sRowSampleCount; i++) {
                    if (now - sRowSampleAt[i] > SIC_ROW_WINDOW_MS) continue;
                    sRowSampleAt[kept] = sRowSampleAt[i];
                    sRowSampleLeft[kept] = sRowSampleLeft[i];
                    sRowSampleRight[kept] = sRowSampleRight[i];
                    kept++;
                }
                sRowSampleCount = kept;
                if (sRowSampleCount < SIC_ROW_SAMPLE_MAX) {
                    sRowSampleAt[sRowSampleCount] = now;
                    sRowSampleLeft[sRowSampleCount] = rowLeft;
                    sRowSampleRight[sRowSampleCount] = rowRight;
                    sRowSampleCount++;
                }
                int stableLeft = rowLeft;
                int stableRight = rowRight;
                for (int i = 0; i < sRowSampleCount; i++) {
                    stableLeft = Math.min(stableLeft, sRowSampleLeft[i]);
                    stableRight = Math.max(stableRight, sRowSampleRight[i]);
                }
                rowLeft = stableLeft;
                rowRight = stableRight;
            }
        }
        sStatusIconOrientationReset = false;

        int[] colors = digitColors(clock);
        int sysText = ClockSecondsConfig.getSystemTextColor(
                ctx.getContentResolver(), Color.WHITE);
        int[] stops;
        int start, end;
        if (sGradientOn) {
            int rawStart = gradientRawStart(colors, sysText, clock);
            int rawEnd = gradientRawEnd(colors, sysText, clock);
            stops = gradientStops(rawStart, rawEnd, sysText, clock);
            start = gradientEdgeColor(stops[0], sysText);
            end = gradientEdgeColor(stops[stops.length - 1], sysText);
        } else {
            // U-20261122⑧：单色模式的六个数字各有自己的颜色，图标不能固定用第 0 位。
            // 把图标行当成数字序列的延续：最左图标接秒数（第 5 位），往右平滑绕回第 0 位。
            int cLast = effectiveSlotColor(5, colors[5], sysText, clock);
            int cFirst = effectiveSlotColor(0, colors[0], sysText, clock);
            start = gradientEdgeColor(cLast, sysText);
            end = gradientEdgeColor(cFirst, sysText);
            stops = new int[]{start, end};
        }

        // U-20261122：整排图标复用状态栏时间的同一套渐变形式（方向/色标/特效），
        // 不是固定左→右两色。先把 shader 画进一条窄位图，再按图标中心取色，
        // 这样 0..9 与 10..25 特效方向都能和时间字保持一致。
        // vc475: 与时间文字同压缩率——线性方向下取时钟文字实测宽度作为色带周期，
        // 由 MIRROR 自动平铺整排；vc474 之前整排只铺一个周期，单图标内部近乎纯色。
        float period = 0f;
        // vc475: 线性 0..7 走 MIRROR 平铺；21 波浪切割位图水平无缝，同样按周期 REPEAT。
        // 其余特效（8/9 径向扫掠、11..20/22..25）几何与整排相关或不可平铺，保持 vc474。
        if (sGradientOn && (sGradientDir <= ClockSecondsConfig.GRADIENT_DIRECTION_BLTR
                || sGradientDir == ClockSecondsConfig.GRADIENT_DIRECTION_WAVE_SLICE)) {
            try {
                CharSequence ctext = clock.getText();
                if (ctext != null && ctext.length() > 0) {
                    float measured = clock.getPaint().measureText(ctext.toString());
                    // vc749: 秒数宽度每秒抖动会让色带周期来回漂，视觉上像 WiFi/5G 在上色；
                    // 小范围变化沿用上一周期，只有布局真的变了（>8px）才更新。
                    float prev = STATUS_ICON_GRAD_PERIOD;
                    if (prev > 2f && Math.abs(measured - prev) <= 8f) {
                        period = prev;
                    } else {
                        period = measured;
                    }
                }
            } catch (Throwable ignored) {
                // 测量失败回退整排行宽
            }
        }
        if (period < 2f) period = 0f;
        final float gradPeriod = period;
        final int band = rowRight - rowLeft;
        final int height = Math.max(1, rowBottom - rowTop);
        noteStatusIconRow(icons, batteryAnchor, batteryLeaf,
                rowLeft, rowRight, rowTop, rowBottom, band, height);
        STATUS_ICON_GRAD_STOPS = stops;
        // 单色绕回只按 x 方向从秒数色过渡到首位色，不用时间渐变的方向设置。
        STATUS_ICON_GRAD_DIR = sGradientOn ? sGradientDir : ClockSecondsConfig.GRADIENT_DIRECTION_HORIZONTAL;
        STATUS_ICON_GRAD_LEFT = rowLeft;
        STATUS_ICON_GRAD_TOP = rowTop;
        STATUS_ICON_GRAD_W = band;
        STATUS_ICON_GRAD_H = height;
        STATUS_ICON_GRAD_PERIOD = gradPeriod;
        Bitmap bandBmp = null;
        try {
            android.graphics.Shader sh = statusIconGradientShader(stops,
                    sGradientOn ? sGradientDir : ClockSecondsConfig.GRADIENT_DIRECTION_HORIZONTAL,
                    0f, 0f, gradPeriod > 0f ? gradPeriod : band, height);
            if (sh != null) {
                bandBmp = Bitmap.createBitmap(band, height, Bitmap.Config.ARGB_8888);
                Canvas cv = new Canvas(bandBmp);
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setShader(sh);
                cv.drawRect(0f, 0f, band, height, p);
            }
        } catch (Throwable t) {
            XposedBridge.log(LOG_PREFIX + "status-icon gradient band failed: " + t);
            bandBmp = null;
        }

        // vc418: keep the band for inline colouring of newly created icon Views.
        if (STATUS_ICON_GRAD_BAND != null && STATUS_ICON_GRAD_BAND != bandBmp) {
            try { STATUS_ICON_GRAD_BAND.recycle(); } catch (Throwable ignored) {}
        }
        STATUS_ICON_GRAD_BAND = bandBmp;
        STATUS_ICON_TINTED.clear();
        STATUS_ICON_DRAW_COLORS.clear();
        STATUS_ICON_DRAW_CLASS.clear();
        STATUS_ICON_SCRATCH.clear();
        STATUS_ICON_BOLT_COLORS.clear();
        STATUS_ICON_BATTERY_NUMBERS.clear();
        StringBuilder sig = new StringBuilder();
        boolean hueMismatch = false;
        try {
            for (View v : icons) {
                if (isBatteryNumberText(v)) STATUS_ICON_BATTERY_NUMBERS.add(v);
                v.getLocationOnScreen(loc);
                int centerX = loc[0] + v.getWidth() / 2;
                int centerY = loc[1] + v.getHeight() / 2;
                int color;
                if (bandBmp != null) {
                    int px = Math.max(0, Math.min(band - 1, centerX - rowLeft));
                    // G21: same vertical re-anchoring as the draw path, otherwise the mapped
                    // colour gets clamped to the band's top row (the wave's red half) while the
                    // composed bitmap is re-anchored — mapping and pixels must agree.
                    int py = statusIconBandFitsVertically(loc[1], v.getHeight())
                            ? Math.max(0, Math.min(height - 1, centerY - rowTop))
                            : Math.max(0, Math.min(height - 1, height / 2));
                    color = bandBmp.getPixel(px, py);
                } else {
                    float t = (centerX - rowLeft) / (float) band;
                    color = lerpColor(start, end, Math.max(0f, Math.min(1f, t)));
                }
                color = visibleStatusIconColor(color);
                // G20: include the on-canvas hue class in the signature. A battery whose
                // last real draw was the red half of the wave must invalidate even when
                // the geometry and mapped colour are identical to the pre-shade frame.
                int drawnHue = STATUS_ICON_DRAWN_HUE.containsKey(v)
                        ? STATUS_ICON_DRAWN_HUE.get(v).intValue() : -1;
                int mappedHue = mappedHueClass(color);
                // Only a MONO-hue draw that disagrees with the mapping is the pathology
                // (whole icon stuck on one side of the wave / stale band).  A mixed draw
                // is the designed wave-slice look and must never force-repaint, or the
                // ticker would relayout every second.
                if ((drawnHue == 1 || drawnHue == 2) && drawnHue != mappedHue) {
                    hueMismatch = true;
                }
                // G21: a two-colour wave-slice icon is never legitimately mono. When the band
                // itself got hijacked the mapped colour is ALSO red, so the mismatch test above
                // cannot see the pathology (proved: drawnHue=1, mappedHue=1, force=false, while
                // the battery was red=2026/blue=0). Treat mono as a defect on its own.
                if ((drawnHue == 1 || drawnHue == 2) && statusIconStopsHaveTwoColors()) {
                    hueMismatch = true;
                }
                sig.append(v.hashCode()).append('@').append(loc[0]).append(',')
                        .append(loc[1]).append(',').append(v.getWidth()).append('x')
                        .append(v.getHeight()).append('#').append(color)
                        .append('~').append(drawnHue).append('/').append(mappedHue).append(';');
                STATUS_ICON_DRAW_COLORS.put(v, color);
                if (tintStatusIcon(v, color)) {
                    STATUS_ICON_TINTED.add(v);
                }
            }
            // A pending view is only retried until it has been assigned a draw color.
            for (View pv : new ArrayList<View>(STATUS_ICON_PENDING)) {
                if (STATUS_ICON_DRAW_COLORS.containsKey(pv)) STATUS_ICON_PENDING.remove(pv);
            }
        } finally {
            // vc418: bandBmp lives in STATUS_ICON_GRAD_BAND until the next pass.
        }
        if (BuildConfig.ENABLE_DIAGNOSTICS && sStatusIconPanelMode) captureStatusIconPanelSnapshot(icons);
        // vc411/vc476: 签名未变时跳过重绘；但颜色/预设广播置位的强制标记必须照常重绘——
        // 真机证据：换预设后新色已映射，wifi 等普通 View 会重绘，唯独静态电池 View drawHits=0。
        String nextSig = sig.toString();
        boolean changed = !nextSig.equals(sStatusIconLastSignature);
        boolean force = sStatusIconForceRepaint;
        sStatusIconForceRepaint = false;
        // G20: a hue-class mismatch means the composed on-canvas colour disagrees with
        // the current mapping (panel tile hijack during the shade animation).  Only the
        // force path (recursive invalidate + root requestLayout) actually repaints the
        // static battery, so promote it just like a preset-colour broadcast.
        if (hueMismatch) {
            long hueNow = android.os.SystemClock.uptimeMillis();
            long hueGap = hueNow - sLastHueForceAt;
            if (hueGap >= 1500L) {
                sLastHueForceAt = hueNow;
                force = true;
                if (BuildConfig.ENABLE_DIAGNOSTICS) {
                    XposedBridge.log(LOG_PREFIX + "SIC-FORCE hue-mismatch -> recursive repaint"
                            + " gap=" + hueGap);
                }
            }
        }
        sStatusIconLastSignature = nextSig;
        if (BuildConfig.ENABLE_DIAGNOSTICS) {
            XposedBridge.log(LOG_PREFIX + "SIC-GATE changed=" + changed + " force=" + force
                    + " panel=" + sStatusIconPanelMode + " icons=" + icons.size());
        }
        if (BuildConfig.ENABLE_DIAGNOSTICS && (changed || force || sStatusIconPanelMode)) {
            XposedBridge.log(LOG_PREFIX + statusIconRowDebug(icons));
        }
        // G22: remember what this pass considered the row, for the next toggle repaint.
        sStatusIconPaintedMembers = new ArrayList<View>(icons);
        if (!changed && !force) return;
        // vc410: static icons (signal / battery / charging) may not repaint after a toggle;
        // force a redraw so the new draw-hook tint is visible immediately.
        for (View v : icons) {
            try { v.invalidate(); } catch (Throwable ignored) { }
        }
        if (force) {
            // vc476: 下拉状态栏之所以能刷新，是因为整行重新布局让“电池容器 + 其子 ImageView”
            // 都重新 draw；单 invalidate 容器或 root.requestLayout 不够（真机 SIC-ROW 电池 drawHits=0）。
            // 颜色/预设广播时递归失效容器与子节点，并请求整根布局，等价于用户下拉一次。
            for (View fv : icons) invalidateStatusIconTree(fv, 0);
            try {
                View anchorRoot = clock.getRootView();
                if (anchorRoot instanceof ViewGroup) {
                    ((ViewGroup) anchorRoot).invalidate();
                    anchorRoot.requestLayout();
                }
            } catch (Throwable ignored) {
            }
        }
    }

    /** vc476: 强制刷新时连同静态复合 View（电池）的子节点一起失效，避免只刷父容器不重绘。 */
    private static void invalidateStatusIconTree(View v, int depth) {
        if (v == null || depth > 4) return;
        try { v.invalidate(); } catch (Throwable ignored) { }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                invalidateStatusIconTree(vg.getChildAt(i), depth + 1);
            }
        }
    }

    /** 与 GradientTextSpan 同语义的色带 shader：0..7 MIRROR，8/9 中心对称，10+ 走共享特效工厂。 */
    /** vc739: 绘制热路径的 Shader 缓存，按 View + 色标/方向/坐标参数复用。 */
    private static final WeakHashMap<View, ShaderCacheEntry> SIC_SHADER_CACHE =
            new WeakHashMap<View, ShaderCacheEntry>();

    private static final class ShaderCacheEntry {
        final int key;
        final android.graphics.Shader shader;
        ShaderCacheEntry(int key, android.graphics.Shader shader) {
            this.key = key;
            this.shader = shader;
        }
    }

    private static android.graphics.Shader cachedStatusIconShader(View v, int[] colors, int dir,
                                                                   float x0, float y0,
                                                                   float band, float height) {
        try {
            int key = java.util.Arrays.hashCode(colors) * 31 + dir;
            key = key * 31 + Float.floatToIntBits(x0);
            key = key * 31 + Float.floatToIntBits(y0);
            key = key * 31 + Float.floatToIntBits(band);
            key = key * 31 + Float.floatToIntBits(height);
            ShaderCacheEntry cached = SIC_SHADER_CACHE.get(v);
            if (cached != null && cached.key == key && cached.shader != null) {
                return cached.shader;
            }
            android.graphics.Shader sh = statusIconGradientShader(colors, dir,
                    x0, y0, band, height);
            SIC_SHADER_CACHE.put(v, new ShaderCacheEntry(key, sh));
            return sh;
        } catch (Throwable ignored) {
            return statusIconGradientShader(colors, dir, x0, y0, band, height);
        }
    }

    private static android.graphics.Shader statusIconGradientShader(int[] colors, int dir,
                                                                     float x0, float y0,
                                                                     float band, float height) {
        try {
            final int[] cols = colors != null && colors.length >= 2 ? colors
                    : new int[]{0xFFEAE6F8, 0xFF7C5CE0};
            final float[] positions = cols.length > 2 ? uniformStopPositions(cols.length) : null;
            final float h = Math.max(1f, height);
            final float cx = x0 + band / 2f, cy = y0 + h / 2f;
            if (dir >= ClockSecondsConfig.GRADIENT_DIRECTION_MESH_RADIAL) {
                return GradientShaderFactory.build(cols, dir, x0, band, y0, y0 + h);
            }
            if (dir == ClockSecondsConfig.GRADIENT_DIRECTION_RADIAL) {
                float r = Math.max(band, h) / 2f;
                return new android.graphics.RadialGradient(cx, cy, r, cols, positions,
                        android.graphics.Shader.TileMode.CLAMP);
            }
            if (dir == ClockSecondsConfig.GRADIENT_DIRECTION_SWEEP) {
                return new android.graphics.SweepGradient(cx, cy, cols, positions);
            }
            switch (dir) {
                case ClockSecondsConfig.GRADIENT_DIRECTION_VERTICAL:
                    return new android.graphics.LinearGradient(x0, y0, x0, y0 + h,
                            cols, positions, android.graphics.Shader.TileMode.MIRROR);
                case ClockSecondsConfig.GRADIENT_DIRECTION_DIAGONAL:
                    return new android.graphics.LinearGradient(x0, y0, x0 + band, y0 + h,
                            cols, positions, android.graphics.Shader.TileMode.MIRROR);
                case ClockSecondsConfig.GRADIENT_DIRECTION_RTL:
                    return new android.graphics.LinearGradient(x0 + band, y0, x0, y0,
                            cols, positions, android.graphics.Shader.TileMode.MIRROR);
                case ClockSecondsConfig.GRADIENT_DIRECTION_BTT:
                    return new android.graphics.LinearGradient(x0, y0 + h, x0, y0,
                            cols, positions, android.graphics.Shader.TileMode.MIRROR);
                case ClockSecondsConfig.GRADIENT_DIRECTION_BRTL:
                    return new android.graphics.LinearGradient(x0 + band, y0 + h, x0, y0,
                            cols, positions, android.graphics.Shader.TileMode.MIRROR);
                case ClockSecondsConfig.GRADIENT_DIRECTION_TRBL:
                    return new android.graphics.LinearGradient(x0 + band, y0, x0, y0 + h,
                            cols, positions, android.graphics.Shader.TileMode.MIRROR);
                case ClockSecondsConfig.GRADIENT_DIRECTION_BLTR:
                    return new android.graphics.LinearGradient(x0, y0 + h, x0 + band, y0,
                            cols, positions, android.graphics.Shader.TileMode.MIRROR);
                default:
                    return new android.graphics.LinearGradient(x0, y0, x0 + band, y0,
                            cols, positions, android.graphics.Shader.TileMode.MIRROR);
            }
        } catch (Throwable t) {
            return null;
        }
    }

    /** vc452: 优先使用横屏下拉面板顶部的「假状态栏」图标行；没有可上色元素则回退真状态栏。 */
    private static void collectStatusIconGroup(TextView clock, ViewGroup root) {
        sStatusIconPanelFound = false;
        sStatusIconPanelMode = false;
        sStatusIconPanelRoot = null;
        int clockRight = statusIconClockRight(clock);
        java.util.List<ViewGroup> roots = statusIconRoots(clock);
        if (hasVisibleQsClock()) {
            // vc458: the shade and the collapsed row can both be in the tree.  Collect every
            // panel row host, not just the first match, so the shade's own top icon row is
            // coloured too.
            java.util.List<ViewGroup> panelHosts = new java.util.ArrayList<ViewGroup>();
            java.util.Set<View> seen = java.util.Collections.newSetFromMap(
                    new java.util.IdentityHashMap<View, Boolean>());
            for (ViewGroup candidateRoot : roots) {
                ViewGroup byName = findPanelIconHost(candidateRoot);
                if (byName != null && seen.add(byName)) panelHosts.add(byName);
                findStatusIconRowHosts(candidateRoot, true, clockRight, panelHosts, seen, 0);
            }
            for (ViewGroup host : panelHosts) {
                List<View> panelIcons = new ArrayList<View>();
                collectPanelStatusIcons(host, panelIcons);
                if (panelIcons.size() < 2) continue;
                if (!sStatusIconPanelFound) {
                    sStatusIconPanelFound = true;
                    sStatusIconPanelRoot = host;
                    setStatusIconRowHostInfo(host);
                }
                STATUS_ICON_VIEWS.addAll(panelIcons);
                String hostId = statusIconIdentity(host).toLowerCase(java.util.Locale.ROOT);
                sStatusIconPanelMode = hostId.contains("qs") || hostId.contains("panel")
                        || hostId.contains("notification") || hostId.contains("shade");
            }
            if (sStatusIconPanelFound) {
                int maxRight = statusIconRightEdge(STATUS_ICON_VIEWS);
                if (maxRight > 0 && !roots.isEmpty()) {
                    ViewGroup firstRoot = roots.get(0);
                    collectRightEdgeStatusIcons(firstRoot, maxRight - floatDp(firstRoot.getContext(), 24f),
                            clockRight, true, 0);
                }
                return;
            }
        }
        collectStatusIcons(root, clockRight);
        int maxRight = statusIconRightEdge(STATUS_ICON_VIEWS);
        if (maxRight > 0) {
            collectRightEdgeStatusIcons(root, maxRight - floatDp(root.getContext(), 24f), clockRight, false, 0);
        }
    }

    /** vc457: collapsed real status bar must win over the panel fake row.
     *  Old guard only checked "a QS clock is attached+visible at top in [-8,420]".
     *  On ColorOS the collapsed shade keeps those panel clocks attached, and QS_CLOCKS
     *  even contains the real status-bar clock, so the guard was always true and the
     *  panel row (5 icons at y~39, no battery) hijacked the real row -> right icons
     *  were outside the band and the draw hook skipped them. Now: if the real
     *  status-bar clock is genuinely on screen at the top, we are NOT in panel mode. */
    private static boolean hasVisibleQsClock() {
        if (sClockView != null && sClockView.isAttachedToWindow()
                && sClockView.getVisibility() == View.VISIBLE) {
            android.graphics.Rect cr = new android.graphics.Rect();
            if (sClockView.getGlobalVisibleRect(cr) && cr.width() > 0 && cr.height() > 0
                    && cr.top >= -8 && cr.top <= 140) {
                return false;
            }
        }
        synchronized (QS_CLOCKS) {
            for (TextView qv : new ArrayList<TextView>(QS_CLOCKS)) {
                if (qv == null || qv == sClockView || !qv.isAttachedToWindow()
                        || qv.getVisibility() != View.VISIBLE) continue;
                android.graphics.Rect r = new android.graphics.Rect();
                if (!qv.getGlobalVisibleRect(r) || r.width() <= 0 || r.height() <= 0) continue;
                if (r.top >= -8 && r.top <= 420) return true;
            }
        }
        return false;
    }

    /** vc455: helpers to keep the real right-edge system icons (battery / charge) in the row. */
    private static int statusIconClockRight(TextView clock) {
        if (clock == null) return 0;
        int[] loc = new int[2];
        clock.getLocationOnScreen(loc);
        return loc[0] + clock.getWidth();
    }

    private static int statusIconRightEdge(java.util.Collection<View> views) {
        int max = 0;
        int[] loc = new int[2];
        for (View v : views) {
            if (v == null || !v.isAttachedToWindow()) continue;
            v.getLocationOnScreen(loc);
            max = Math.max(max, loc[0] + v.getWidth());
        }
        return max;
    }

    private static void collectRightEdgeStatusIcons(View v, int minX, int clockRight, boolean panel, int depth) {
        if (v == null || depth > 14) return;
        if (v.isAttachedToWindow() && v.getVisibility() == View.VISIBLE) {
            if (v != sClockView && !STATUS_ICON_VIEWS.contains(v)
                    && !isNotificationIcon(v) && !isNonIconChrome(v) && isLeafStatusIcon(v, panel)) {
                int[] loc = new int[2];
                v.getLocationOnScreen(loc);
                if (loc[1] >= -8 && loc[1] <= 220 && loc[0] >= minX
                        && (clockRight <= 0 || loc[0] >= clockRight - 4)) {
                    STATUS_ICON_VIEWS.add(v);
                }
            }
            if (v instanceof ViewGroup && !STATUS_ICON_VIEWS.contains(v)) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    collectRightEdgeStatusIcons(g.getChildAt(i), minX, clockRight, panel, depth + 1);
                }
            }
        }
    }

    private static List<ViewGroup> statusIconRoots(TextView clock) {
        List<ViewGroup> roots = new ArrayList<ViewGroup>();
        java.util.Set<View> seen = java.util.Collections.newSetFromMap(
                new java.util.IdentityHashMap<View, Boolean>());
        addStatusIconRoot(clock, roots, seen);
        synchronized (QS_CLOCKS) {
            for (TextView qv : new ArrayList<TextView>(QS_CLOCKS)) {
                addStatusIconRoot(qv, roots, seen);
            }
        }
        return roots;
    }

    private static void addStatusIconRoot(View v, List<ViewGroup> roots, java.util.Set<View> seen) {
        if (v == null || !v.isAttachedToWindow()) return;
        View r = v.getRootView();
        if (r instanceof ViewGroup && seen.add(r)) roots.add((ViewGroup) r);
    }

    private static ViewGroup findPanelIconHost(View v) {
        if (v == null || !v.isAttachedToWindow() || v.getVisibility() != View.VISIBLE) return null;
        String rn = statusIconResName(v);
        String id = statusIconIdentity(v).toLowerCase(Locale.ROOT);
        if (v instanceof ViewGroup && (rn.equals("quick_qs_status_icons")
                || id.contains("quick_qs_status_icons")
                || id.contains("qs_status_bar_container_layout"))) {
            return (ViewGroup) v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            if (isStatusIconRowHost(g, true, 0) && countPlausibleIconChildren(g, true) >= 2) {
                return g;
            }
            for (int i = 0; i < g.getChildCount(); i++) {
                ViewGroup found = findPanelIconHost(g.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    /** vc460: elements that live inside SystemUI's own statusIcons row are never
     *  app notification icons, even when an ancestor is named NotificationPanelView. */
    private static boolean isShadeSystemRowChild(View v) {
        android.view.ViewParent p = v == null ? null : v.getParent();
        for (int depth = 0; p != null && depth < 8; depth++) {
            if (p instanceof View) {
                View pv = (View) p;
                String res = statusIconResName(pv).toLowerCase(java.util.Locale.ROOT);
                String id = statusIconIdentity(pv).toLowerCase(java.util.Locale.ROOT);
                if (res.equals("statusicons") || res.equals("quick_qs_status_icons")
                        || res.equals("qs_status_bar_container_layout") || res.equals("icons")
                        || id.contains("quick_qs_status_icons")
                        || id.contains("qs_status_bar_container_layout")) return true;
            }
            p = p.getParent();
        }
        return false;
    }

    private static void collectPanelStatusIcons(ViewGroup group, List<View> out) {
        String hostIdForRow = statusIconIdentity(group).toLowerCase(java.util.Locale.ROOT);
        boolean hostIsSystemRow = hostIdForRow.contains("statusicons")
                || hostIdForRow.contains("quick_qs_status_icons")
                || hostIdForRow.contains("qs_status_bar_container_layout");
        int n = group.getChildCount();
        for (int i = 0; i < n; i++) {
            View child = group.getChildAt(i);
            if (child == null) continue;
            boolean ownRow = hostIsSystemRow || isShadeSystemRowChild(child);
            if (hostIsSystemRow && child.getVisibility() == View.VISIBLE) {
                int cw = child.getWidth(), ch = child.getHeight();
                if (cw >= 8 && ch >= 8 && cw <= 180 && ch <= 120) {
                    out.add(child);
                    if (child instanceof ViewGroup) collectPanelStatusIcons((ViewGroup) child, out);
                    continue;
                }
            }
            if (!ownRow && isNotificationIcon(child)) {
                sStatusIconNotifBlocked++;
                STATUS_ICON_SKIP_REASONS.put(child, "通知图标（App 内容，不上色）");
                continue;
            }
            // vc474: 磁贴/通知行等面板内容容器直接整支剪掉，不再递归进去翻叶子。
            if (!ownRow && ancestorHasPanelContentMarker(child)) {
                noteStatusIconStructuralSkip();
                STATUS_ICON_SKIP_REASONS.put(child, "面板内容容器（磁贴/通知行，不上色）");
                continue;
            }
            if (!ownRow && isNonIconChrome(child)) {
                noteStatusIconStructuralSkip();
                STATUS_ICON_SKIP_REASONS.put(child, "面板非图标控件（保守跳过）");
                continue;
            }
            if (ownRow && (isPanelTopBandLeaf(child, ownRow) || isCompositeStatusIcon(child, true))) {
                out.add(child);
                if (child instanceof ViewGroup) collectPanelStatusIcons((ViewGroup) child, out);
            } else if (!ownRow && ancestorHasPanelContentMarker(child)) {
                // vc474: 磁贴/通知行容器不再整支递归，剪枝发生在入口。
                continue;
            } else if (isLeafStatusIcon(child, true)) {
                out.add(child);
            } else if (child instanceof ViewGroup) {
                collectPanelStatusIcons((ViewGroup) child, out);
            } else {
                noteStatusIconStructuralSkip();
                STATUS_ICON_SKIP_REASONS.put(child, "面板元素结构不匹配（保守跳过）");
            }
        }
    }

    private static boolean isPanelStatusIconCandidate(View v) {
        if (v == null || v == sClockView || !v.isAttachedToWindow()
                || v.getVisibility() != View.VISIBLE || v instanceof ViewGroup) {
            return false;
        }
        if (isNotificationIcon(v)) {
            sStatusIconNotifBlocked++;
            STATUS_ICON_SKIP_REASONS.put(v, "通知图标（App 内容，不上色）");
            return false;
        }
        if (isNonIconChrome(v)) {
            noteStatusIconStructuralSkip();
            STATUS_ICON_SKIP_REASONS.put(v, "面板非图标控件（保守跳过）");
            return false;
        }
        // vc474: 不在状态行成员集合里的面板叶子，若祖先命中磁贴/通知行词根直接拒绝。
        if (!STATUS_ICON_ROW_MEMBERS.contains(v) && ancestorHasPanelContentMarker(v)) {
            noteStatusIconStructuralSkip();
            STATUS_ICON_SKIP_REASONS.put(v, "面板内容容器（磁贴/通知行，不上色）");
            return false;
        }
        if (!isLeafStatusIcon(v, true)) {
            noteStatusIconStructuralSkip();
            STATUS_ICON_SKIP_REASONS.put(v, "面板元素结构不匹配（保守跳过）");
            return false;
        }
        return true;
    }

    /** 递归收集状态栏时钟同一 root 下的右侧可见叶子；不按图标名硬编码。 */
    private static void collectStatusIcons(ViewGroup group) {
        int clockRight = 0;
        if (sClockView != null) {
            int[] cl = new int[2];
            sClockView.getLocationOnScreen(cl);
            clockRight = cl[0] + sClockView.getWidth();
        }
        collectStatusIcons(group, clockRight);
    }

    private static void collectStatusIcons(ViewGroup group, int clockRight) {
        List<ViewGroup> hosts = new ArrayList<ViewGroup>();
        java.util.Set<View> seen = java.util.Collections.newSetFromMap(
                new java.util.IdentityHashMap<View, Boolean>());
        findStatusIconRowHosts(group, false, clockRight, hosts, seen, 0);
        if (hosts.isEmpty()) {
            // Unknown ROM: still scan the row geometrically, with conservative exclusions.
            collectLegacyStatusIcons(group, clockRight);
            return;
        }
        for (ViewGroup host : hosts) {
            setStatusIconRowHostInfo(host);
            collectStatusIconsFromHost(host, clockRight);
        }
    }

    private static void collectLegacyStatusIcons(ViewGroup group, int clockRight) {
        int n = group.getChildCount();
        for (int i = 0; i < n; i++) {
            View child = group.getChildAt(i);
            if (child == null || child == sClockView) continue;
            if (isStatusIconCandidate(child, clockRight)) {
                STATUS_ICON_VIEWS.add(child);
            } else if (child instanceof ViewGroup) {
                collectLegacyStatusIcons((ViewGroup) child, clockRight);
            }
        }
    }

    private static void collectStatusIconsFromHost(ViewGroup host, int clockRight) {
        int n = host.getChildCount();
        for (int i = 0; i < n; i++) {
            View child = host.getChildAt(i);
            if (child == null || child == sClockView) continue;
            if (isNotificationIcon(child)) {
                sStatusIconNotifBlocked++;
                STATUS_ICON_SKIP_REASONS.put(child, "通知图标（App 内容，不上色）");
                continue;
            }
            if (isNonIconChrome(child)) {
                noteStatusIconStructuralSkip();
                STATUS_ICON_SKIP_REASONS.put(child, "非图标控件（保守跳过）");
                continue;
            }
            if (isLeafStatusIcon(child, false)) {
                STATUS_ICON_VIEWS.add(child);
            } else if (child instanceof ViewGroup) {
                collectStatusIconsFromHost((ViewGroup) child, clockRight);
            } else {
                noteStatusIconStructuralSkip();
                STATUS_ICON_SKIP_REASONS.put(child, "元素结构不匹配（保守跳过）");
            }
        }
    }

    private static boolean isStatusIconCandidate(View v, int clockRight) {
        if (v == null || v == sClockView || !v.isAttachedToWindow()
                || v.getVisibility() != View.VISIBLE) {
            return false;
        }
        if (isShadeSystemRowChild(v) && isSystemRowRelaxedShape(v)) return true;
        if (isNotificationIcon(v)) {
            sStatusIconNotifBlocked++;
            STATUS_ICON_SKIP_REASONS.put(v, "通知图标（App 内容，不上色）");
            return false;
        }
        if (isNonIconChrome(v)) {
            noteStatusIconStructuralSkip();
            STATUS_ICON_SKIP_REASONS.put(v, "非图标控件（保守跳过）");
            return false;
        }
        if (!isLeafStatusIcon(v, false)) {
            noteStatusIconStructuralSkip();
            STATUS_ICON_SKIP_REASONS.put(v, "元素结构不匹配（保守跳过）");
            return false;
        }
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        if (loc[1] < -8 || loc[1] > 220) {
            STATUS_ICON_SKIP_REASONS.put(v, "不在状态栏行");
            return false;
        }
        if (clockRight > 0 && loc[0] < clockRight - 4) {
            STATUS_ICON_SKIP_REASONS.put(v, "位于时钟左侧");
            return false;
        }
        return true;
    }

    /** vc680: 复合图标的父容器只负责布局，真正上色的是叶节点；把父容器替换为可见叶子。 */
    private static void normalizeStatusIconLeaves() {
        if (!isOplusDevice()) return;
        List<View> groups = new ArrayList<View>();
        for (View v : new ArrayList<View>(STATUS_ICON_VIEWS)) {
            if (v instanceof ViewGroup) groups.add(v);
        }
        for (View g : groups) {
            List<View> leaves = new ArrayList<View>();
            collectStatusIconLeaves((ViewGroup) g, leaves, 0);
            if (leaves.isEmpty()) continue;
            STATUS_ICON_VIEWS.remove(g);
            for (View leaf : leaves) {
                if (leaf != null && leaf != sClockView) STATUS_ICON_VIEWS.add(leaf);
            }
        }
    }

    private static void collectStatusIconLeaves(ViewGroup g, List<View> out, int depth) {
        if (g == null || depth > 8) return;
        for (int i = 0; i < g.getChildCount(); i++) {
            View child = g.getChildAt(i);
            if (child == null || !child.isAttachedToWindow()
                    || child.getVisibility() != View.VISIBLE) continue;
            if (child instanceof ViewGroup) {
                collectStatusIconLeaves((ViewGroup) child, out, depth + 1);
            } else if (isPlausibleStatusIconShape(child, sStatusIconPanelMode)
                    && !isNotificationIcon(child) && !isNonIconChrome(child)) {
                out.add(child);
            }
        }
    }

    private static List<View> statusIconList() {
        List<View> list = new ArrayList<View>();
        int[] loc = new int[2];
        final java.util.IdentityHashMap<View, Integer> lefts =
                new java.util.IdentityHashMap<View, Integer>();
        for (View v : STATUS_ICON_VIEWS) {
            if (v == null || !v.isAttachedToWindow() || v.getVisibility() != View.VISIBLE) {
                continue;
            }
            // vc728: 灵动岛/胶囊里的 App 图标不是系统状态图标，整棵子树跳过。
            if (isDynamicIslandView(v)) {
                STATUS_ICON_SKIP_REASONS.put(v, "灵动岛/胶囊（不参与状态图标上色）");
                continue;
            }
            // vc731: 通知抬头/弹窗（Heads-up）整棵视图树不参与状态图标上色。
            if (isHeadsUpNotificationView(v)) {
                STATUS_ICON_SKIP_REASONS.put(v, "通知弹窗（不上色）");
                continue;
            }
            // vc730: 闹钟文本（通知面板/灵动岛/锁屏）不参与状态图标上色。
            if (v instanceof TextView && isAlarmUiView((TextView) v)) {
                STATUS_ICON_SKIP_REASONS.put(v, "闹钟/计时器文本（不上色）");
                continue;
            }
            boolean systemRowChild = isShadeSystemRowChild(v);
            if (isQsControlCenterTileView(v)) {
                sStatusIconStructuralSkipped++;
                STATUS_ICON_SKIP_REASONS.put(v, "控制中心磁贴（不上色）");
                continue;
            }
            if ((!systemRowChild && isNotificationIcon(v)) || isNonIconChrome(v)
                    || !isPlausibleStatusIconShape(v, sStatusIconPanelMode)) {
                STATUS_ICON_SKIP_REASONS.put(v, !systemRowChild && isNotificationIcon(v)
                        ? "通知图标（App 内容，不上色）" : "结构复检未通过（保守跳过）");
                continue;
            }
            v.getLocationOnScreen(loc);
            // 元素被移出状态栏（通知面板展开 / 图标撤掉）时不再参与。
            int maxY = isShadeSystemRowChild(v) ? 300 : 220;
            if (loc[1] < -8 || loc[1] > maxY) {
                continue;
            }
            lefts.put(v, Integer.valueOf(loc[0]));
            list.add(v);
        }
        Collections.sort(list, (a, b) -> {
            Integer la = lefts.get(a), lb = lefts.get(b);
            return Integer.compare(la == null ? 0 : la.intValue(),
                    lb == null ? 0 : lb.intValue());
        });
        // vc452: 面板顶部行本身就是独立的一排，不要再按最大水平间隙切掉左侧图标/网速。
        if (sStatusIconPanelMode) return list;
        if (list.size() <= 1) {
            return list;
        }
        // vc416: 找到本行最大水平间隙，间隙右侧就是右侧图标组。
        // 这样无需依赖固定屏宽比例，也能排除时钟、左侧运营商文字、中间通知胶囊。
        int screenW = 0;
        if (sClockView != null) {
            screenW = sClockView.getResources().getDisplayMetrics().widthPixels;
        }
        int split = -1;
        int maxGap = -1;
        int[] a = new int[2], b = new int[2];
        for (int i = 1; i < list.size(); i++) {
            int ax = lefts.get(list.get(i - 1)) == null ? 0 : lefts.get(list.get(i - 1)).intValue();
            int bx = lefts.get(list.get(i)) == null ? 0 : lefts.get(list.get(i)).intValue();
            int gap = bx - (ax + list.get(i - 1).getWidth());
            if (gap > maxGap) {
                maxGap = gap;
                split = i;
            }
        }
        int threshold = Math.max(48, Math.round(screenW * 0.055f));
        if (split > 0 && split < list.size() && maxGap >= threshold) {
            return new ArrayList<View>(list.subList(split, list.size()));
        }
        return list;
    }

    /** 图片类走绘制层 shader；文字类用纯色 textColor（避免自绘TextView被离屏重绘出三角背景）。 */
    /** vc408: keep sampled icon colors bright enough to read as tinted on dark status bars. */
    private static int visibleStatusIconColor(int color) {
        int a = Color.alpha(color);
        int r = Color.red(color), g = Color.green(color), bl = Color.blue(color);
        float lum = 0.299f * r + 0.587f * g + 0.114f * bl;
        if (lum < 90f) {
            float k = 90f / Math.max(1f, lum);
            r = Math.min(255, Math.round(r * k));
            g = Math.min(255, Math.round(g * k));
            bl = Math.min(255, Math.round(bl * k));
        }
        return Color.argb(a, r, g, bl);
    }

    /** vc681: 百分比不再在自己的宽度里重起渐变，而是用整排屏幕坐标取样。
     *  TextView 的 canvas 是本地坐标，所以把行带原点平移到 -loc；这样本地 x
     *  对应的就是屏幕 x，整排渐变从 WiFi 到百分比连续。 */
    private static android.graphics.Shader batteryPercentShader(TextView v) {
        try {
            if (!sStatusIconGradientOn) return null;
            int[] stops = STATUS_ICON_GRAD_STOPS;
            if (stops == null || stops.length < 2) return null;
            if (STATUS_ICON_GRAD_W <= 0 || STATUS_ICON_GRAD_H <= 0) return null;
            int[] loc = new int[2];
            v.getLocationOnScreen(loc);
            float x0 = STATUS_ICON_GRAD_LEFT - loc[0];
            float y0 = STATUS_ICON_GRAD_TOP - loc[1];
            return statusIconGradientShader(stops, STATUS_ICON_GRAD_DIR,
                    x0, y0, STATUS_ICON_GRAD_W, STATUS_ICON_GRAD_H);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean tintStatusIcon(View v, int color) {
        if (isDynamicIslandView(v)) return false;
        if (isHeadsUpNotificationView(v)) return false;
        if (v instanceof TextView && isAlarmUiView((TextView) v)) return false;
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            if (!STATUS_ICON_ORIG_TEXT_COLORS.containsKey(v)) {
                try {
                    STATUS_ICON_ORIG_TEXT_COLORS.put(v, tv.getTextColors().getDefaultColor());
                } catch (Throwable ignored) {
                }
            }
            tv.setTextColor(color);
        } else if (isDirectSystemRowImageView(v)) {
            // vc470: a few ColorOS rows use bare ImageView leaves (vibrate, HD/SIM).
            // Their own draw hook is not reliable here; a structural, reversible
            // colour filter makes the sampled row colour visible without hardcoding names.
            ImageView iv = (ImageView) v;
            if (!ORIG_STATUS_COLOR_FILTERS.containsKey(v)) {
                ORIG_STATUS_COLOR_FILTERS.put(v, iv.getColorFilter());
            }
            try {
                iv.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
            } catch (Throwable ignored) {
                // Fall back to the existing draw-hook path.
            }
        }
        STATUS_ICON_TINTED.add(v);
        return (v instanceof ImageView) || (v instanceof TextView);
    }

    /** vc470: only bare ImageView leaves directly inside a confirmed SystemUI row host. */
    private static boolean isDirectSystemRowImageView(View v) {
        if (!(v instanceof ImageView) || isBatteryIcon(v)
                || (!isShadeSystemRowChild(v) && isNotificationIcon(v))
                || isNonIconChrome(v)) return false;
        android.view.ViewParent parent = v.getParent();
        if (!(parent instanceof View)) return false;
        View pv = (View) parent;
        String res = statusIconResName(pv).toLowerCase(Locale.ROOT);
        // vc793 M21: bare "icons" also matches QS tile containers; only explicit status rows.
        if ("statusicons".equals(res) || "quick_qs_status_icons".equals(res)) return true;
        // vc750: WiFi/5G 这类复合图标的 ImageView 孙节点不直接在 statusicons 下，
        // 绘制钩子偶发漏帧时会显示系统白色；StatusIconContainer 子孙也允许持久 ColorFilter 兜底。
        String chain = statusIconParentChain(v).toLowerCase(Locale.ROOT);
        if (chain.contains("statusiconcontainer") || chain.contains("status_icons")
                || chain.contains("statusicons")) return true;
        return statusIconNameHasRowContainer(statusIconIdentity(pv));
    }

    /** 关闭时清掉绘制色表、共享色带和历史上可能残留的持久 tint（兼容旧包升级）。 */
    private static void restoreStatusIconTints(Context ctx) {
        java.util.ArrayList<View> dirty = new java.util.ArrayList<View>();
        dirty.addAll(STATUS_ICON_DRAW_COLORS.keySet());
        dirty.addAll(STATUS_ICON_ORIG_TEXT_COLORS.keySet());
        dirty.addAll(ORIG_STATUS_COLOR_FILTERS.keySet());
        dirty.addAll(STATUS_ICON_TINTED);
        dirty.addAll(STATUS_BATTERY_TEXT_FORCED_WHITE);
        dirty.addAll(STATUS_BATTERY_TEXT_ORIG_BG.keySet());
        for (View v : new java.util.ArrayList<View>(STATUS_ICON_ORIG_TEXT_COLORS.keySet())) {
            if (v instanceof TextView) {
                Integer orig = STATUS_ICON_ORIG_TEXT_COLORS.get(v);
                if (orig != null) {
                    ((TextView) v).setTextColor(orig);
                }
            }
        }
        // vc470: restore only the filters this module replaced; untouched ImageViews stay as-is.
        for (View v : new ArrayList<View>(ORIG_STATUS_COLOR_FILTERS.keySet())) {
            restoreStatusIconColorFilter(v);
        }
        // vc805: battery-text path also set its background transparent; put the original back.
        for (java.util.Map.Entry<TextView, android.graphics.drawable.Drawable> e
                : new java.util.ArrayList<>(STATUS_BATTERY_TEXT_ORIG_BG.entrySet())) {
            try { e.getKey().setBackground(e.getValue()); } catch (Throwable ignored) { }
        }
        // vc408: signal/battery icons drawn by the hooked parent keep their system tint.
        for (View v : dirty) {
            try { v.invalidate(); } catch (Throwable ignored) { }
        }
        STATUS_ICON_ORIG_TEXT_COLORS.clear();
        BATTERY_ICON_CACHE.clear();
        NOTIFICATION_ICON_CACHE.clear();
        SIC_SHADER_CACHE.clear();
        STATUS_ICON_GRAD_STOPS = null;
        if (STATUS_ICON_GRAD_BAND != null) {
            try { STATUS_ICON_GRAD_BAND.recycle(); } catch (Throwable ignored) {}
            STATUS_ICON_GRAD_BAND = null;
        }
        STATUS_ICON_GRAD_W = 0;
        STATUS_ICON_GRAD_H = 0;
        STATUS_ICON_GRAD_PERIOD = 0f;
        STATUS_ICON_LAYER_PAINT.setShader(null);
        STATUS_ICON_LAYER_PAINT.setColorFilter(null);
        STATUS_ICON_LAYER_PAINT.setXfermode(null);
        STATUS_ICON_PENDING.clear();
        STATUS_ICON_TINTED.clear();
        STATUS_ICON_DRAW_COLORS.clear();
        STATUS_ICON_DRAW_HITS.clear();
        STATUS_ICON_BOLT_COLORS.clear();
        STATUS_BATTERY_TEXT_ORIG_BG.clear();
        STATUS_BATTERY_TEXT_FORCED_WHITE.clear();
        sStatusIconLastSignature = null;
        sStatusIconNotifTinted = 0;
        sStatusIconPanelMode = false;
        sStatusIconPanelFound = false;
        sStatusIconPanelRoot = null;
    }

    private static String statusIconResName(View v) {
        try {
            int id = v.getId();
            if (id != View.NO_ID) {
                return v.getResources().getResourceEntryName(id);
            }
        } catch (Throwable ignored) {
        }
        return "?";
    }

    /** vc475: 测试包一次性行诊断——成员表 + 跳过原因 + 宿主树两层，用于定位未上色控件（如勿扰铃铛）。 */
    private static String statusIconRowDebug(List<View> icons) {
        StringBuilder sb = new StringBuilder("SIC-ROW period=")
                .append(STATUS_ICON_GRAD_PERIOD).append(" band=").append(STATUS_ICON_GRAD_W)
                .append("x").append(STATUS_ICON_GRAD_H).append(" dir=").append(STATUS_ICON_GRAD_DIR)
                .append(" panel=").append(sStatusIconPanelMode)
                .append(" host=").append(sStatusIconRowHostRes).append('/').append(sStatusIconRowHostCls)
                .append(" members:");
        try {
            for (View v : icons) {
                Integer col = STATUS_ICON_DRAW_COLORS.get(v);
                Integer dh = STATUS_ICON_DRAW_HITS.get(v);
                int[] ml = new int[2];
                v.getLocationOnScreen(ml);
                sb.append(' ').append(statusIconResName(v)).append('/')
                        .append(v.getClass().getSimpleName())
                        .append('[').append(v.getWidth()).append('x').append(v.getHeight()).append(']')
                        .append('@').append(ml[0]).append(',').append(ml[1])
                        .append('#').append(col == null ? "-" : Integer.toHexString(col.intValue()))
                        .append(':').append(dh == null ? 0 : dh.intValue());
            }
        } catch (Throwable ignored) {
        }
        sb.append(" skipped:");
        try {
            for (java.util.Map.Entry<View, String> e
                    : new java.util.ArrayList<>(STATUS_ICON_SKIP_REASONS.entrySet())) {
                View sv = e.getKey();
                if (sv == null) continue;
                sb.append(' ').append(statusIconResName(sv)).append('/')
                        .append(sv.getClass().getSimpleName())
                        .append('[').append(sv.getWidth()).append('x').append(sv.getHeight()).append(']')
                        .append('=').append(e.getValue())
                        .append("@").append(statusIconParentChain(sv));
            }
        } catch (Throwable ignored) {
        }
        View host = sStatusIconPanelRoot;
        if (host != null) {
            sb.append(" hostTree:");
            dumpIconHostTree(host, 0, 2, sb);
        }
        return sb.toString();
    }

    private static void dumpIconHostTree(View v, int depth, int maxDepth, StringBuilder sb) {
        if (v == null || depth > maxDepth) return;
        sb.append(' ').append(depth).append(':').append(statusIconResName(v)).append('/')
                .append(v.getClass().getSimpleName()).append('[')
                .append(v.getWidth()).append('x').append(v.getHeight()).append(']');
        if (v instanceof ViewGroup && depth < maxDepth) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                dumpIconHostTree(g.getChildAt(i), depth + 1, maxDepth, sb);
            }
        }
    }

    /** 测试包诊断：元素类名 / 资源名 / 坐标 / 类型 / 采样 t / 是否成功上色。 */
    private static void noteStatusIconRow(java.util.List<View> icons, View anchor, View leaf,
                                          int left, int right, int top, int bottom,
                                          int band, int height) {
        if (!BuildConfig.ENABLE_DIAGNOSTICS) return;
        try {
            org.json.JSONObject e = new org.json.JSONObject();
            e.put("at", System.currentTimeMillis());
            e.put("panel", sStatusIconPanelMode);
            e.put("count", icons == null ? 0 : icons.size());
            e.put("left", left);
            e.put("right", right);
            e.put("top", top);
            e.put("bottom", bottom);
            e.put("band", band);
            e.put("height", height);
            if (anchor != null) {
                int[] a = new int[2];
                anchor.getLocationOnScreen(a);
                e.put("anchorId", System.identityHashCode(anchor));
                e.put("anchorRes", statusIconResName(anchor));
                e.put("anchorCls", anchor.getClass().getName());
                e.put("anchorX", a[0]);
                e.put("anchorW", anchor.getWidth());
                e.put("anchorH", anchor.getHeight());
            }
            if (leaf != null) {
                e.put("leafId", System.identityHashCode(leaf));
                e.put("leafRes", statusIconResName(leaf));
                e.put("leafW", leaf.getWidth());
                e.put("leafH", leaf.getHeight());
            }
            org.json.JSONArray arr = new org.json.JSONArray();
            if (icons != null) {
                int[] l = new int[2];
                for (View v : icons) {
                    if (v == null) continue;
                    v.getLocationOnScreen(l);
                    org.json.JSONObject m = new org.json.JSONObject();
                    m.put("id", System.identityHashCode(v));
                    m.put("res", statusIconResName(v));
                    m.put("cls", v.getClass().getName());
                    m.put("x", l[0]);
                    m.put("y", l[1]);
                    m.put("w", v.getWidth());
                    m.put("h", v.getHeight());
                    m.put("battery", isBatteryIcon(v));
                    m.put("number", isBatteryNumberText(v));
                    arr.put(m);
                }
            }
            e.put("members", arr);
            synchronized (SIC_ROW_TRACE_LOCK) {
                if (SIC_ROW_TRACE.size() >= SIC_ROW_TRACE_MAX) SIC_ROW_TRACE.removeFirst();
                SIC_ROW_TRACE.addLast(e);
            }
            XposedBridge.log(LOG_PREFIX + "SIC-ROW2 count=" + (icons == null ? 0 : icons.size())
                    + " left=" + left + " right=" + right + " band=" + band
                    + " anchor=" + (anchor == null ? "null" : statusIconResName(anchor)
                    + "/" + anchor.getClass().getSimpleName() + "/h" + anchor.getHeight())
                    + " leaf=" + (leaf == null ? "null" : statusIconResName(leaf) + "/h" + leaf.getHeight()));
        } catch (Throwable ignored) {
        }
    }

    private static org.json.JSONArray statusIconRowTraceJson() {
        org.json.JSONArray arr = new org.json.JSONArray();
        synchronized (SIC_ROW_TRACE_LOCK) {
            for (org.json.JSONObject e : SIC_ROW_TRACE) arr.put(e);
        }
        return arr;
    }

    /** vc805: read-only diagnosis for the battery percentage TextView that was forced white
     *  by the isBatteryTextLike onDraw branch even while the icon-colour switch was off. */
    private static void collectBatteryTextViews(View v, java.util.Set<TextView> seen,
                                                 java.util.List<TextView> out, int depth) {
        if (v == null || depth > 32 || out.size() >= 24) return;
        try {
            if (v instanceof TextView && isBatteryTextLike(v)) {
                TextView tv = (TextView) v;
                int[] l = new int[2];
                tv.getLocationOnScreen(l);
                if (tv.isAttachedToWindow() && l[1] >= -8 && l[1] <= 300 && seen.add(tv)) out.add(tv);
            }
        } catch (Throwable ignored) { }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectBatteryTextViews(g.getChildAt(i), seen, out, depth + 1);
            }
        }
    }

    private static org.json.JSONObject batteryTextDiagnosticJson() {
        org.json.JSONObject o = new org.json.JSONObject();
        try {
            o.put("switch", sStatusIconGradientOn);
            o.put("locationGuard", "statusbar-battery-or-aod");
            java.util.Set<TextView> seen = java.util.Collections.newSetFromMap(
                    new java.util.IdentityHashMap<TextView, Boolean>());
            java.util.List<TextView> found = new java.util.ArrayList<>();
            for (TextView v : new java.util.ArrayList<>(STATUS_BATTERY_TEXT_FORCED_WHITE)) {
                if (v != null && seen.add(v)) found.add(v);
            }
            for (View v : new java.util.ArrayList<View>(STATUS_ICON_VIEWS)) {
                if (v instanceof TextView && isBatteryTextLike(v) && seen.add((TextView) v)) {
                    found.add((TextView) v);
                }
            }
            for (WeakReference<TextView> ref : sClockCandidates) {
                TextView v = ref == null ? null : ref.get();
                if (v != null && isBatteryTextLike(v) && seen.add(v)) found.add(v);
            }
            View root = sClockView == null ? null : sClockView.getRootView();
            if (root != null) collectBatteryTextViews(root, seen, found, 0);

            org.json.JSONArray arr = new org.json.JSONArray();
            int forcedCount = 0, whiteWhileOff = 0, bgCount = 0, visibleCount = 0;
            for (TextView tv : found) {
                int c = tv.getCurrentTextColor();
                boolean forced = STATUS_BATTERY_TEXT_FORCED_WHITE.contains(tv);
                boolean bgChanged = STATUS_BATTERY_TEXT_ORIG_BG.containsKey(tv);
                boolean visible = tv.isShown() && tv.getWidth() > 0 && tv.getHeight() > 0;
                if (visible) visibleCount++;
                if (forced) forcedCount++;
                if (bgChanged) bgCount++;
                if (!sStatusIconGradientOn && c == 0xFFFFFFFF) whiteWhileOff++;
                org.json.JSONObject it = new org.json.JSONObject();
                it.put("visible", visible);
                it.put("res", statusIconResName(tv));
                it.put("cls", tv.getClass().getName());
                it.put("text", String.valueOf(tv.getText()));
                it.put("textColor", String.format(java.util.Locale.US, "#%08X", c));
                it.put("isWhite", c == 0xFFFFFFFF);
                it.put("forcedWhiteByModule", forced);
                it.put("backgroundChangedByModule", bgChanged);
                try { it.put("aod", isAodBatteryDigit(tv)); } catch (Throwable ignored) { }
                try { it.put("keyguard", isKeyguardWindowView(tv)); } catch (Throwable ignored) { }
                try { it.put("keyguardStatusBar", isKeyguardStatusBarBatteryText(tv)); } catch (Throwable ignored) { }
                int[] l = new int[2];
                tv.getLocationOnScreen(l);
                it.put("x", l[0]);
                it.put("y", l[1]);
                it.put("w", tv.getWidth());
                it.put("h", tv.getHeight());
                arr.put(it);
            }
            o.put("count", found.size());
            o.put("visibleCount", visibleCount);
            o.put("forcedWhiteCount", forcedCount);
            o.put("backgroundChangedCount", bgCount);
            o.put("whiteWhileSwitchOff", whiteWhileOff);
            String bv;
            if (found.isEmpty()) bv = "no-battery-text";
            else if (visibleCount == 0) bv = "no-visible-battery-text";
            else if (forcedCount > 0) bv = "battery-text-forced-white";
            else if (!sStatusIconGradientOn) bv = "ok-switch-off-battery-text-untouched";
            else bv = "switch-on";
            o.put("verdict", bv);
            o.put("items", arr);
        } catch (Throwable t) {
            try { o.put("error", String.valueOf(t)); } catch (Throwable ignored) { }
        }
        return o;
    }

    private static void collectQsTileTexts(View v, java.util.Set<View> seen,
                                               org.json.JSONArray out, int depth) {
        if (v == null || depth > 24 || out.length() >= 40 || !seen.add(v)) return;
        try {
            if (v instanceof TextView && isQsControlCenterTileView(v)) {
                String text = String.valueOf(((TextView) v).getText());
                if (!text.isEmpty()) {
                    int[] loc = new int[2];
                    v.getLocationOnScreen(loc);
                    org.json.JSONObject o = new org.json.JSONObject();
                    o.put("text", text.length() > 32 ? text.substring(0, 32) : text);
                    o.put("cls", v.getClass().getName());
                    o.put("x", loc[0]); o.put("y", loc[1]);
                    o.put("w", v.getWidth()); o.put("h", v.getHeight());
                    o.put("shown", v.isShown());
                    o.put("inStatusIconViews", STATUS_ICON_VIEWS.contains(v));
                    o.put("tinted", STATUS_ICON_TINTED.contains(v));
                    Integer mc = STATUS_ICON_DRAW_COLORS.get(v);
                    o.put("mappedColor", mc == null ? "" : String.format(java.util.Locale.US, "#%08X", mc.intValue()));
                    o.put("isQsControlCenterTileView", true);
                    out.put(o);
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    collectQsTileTexts(g.getChildAt(i), seen, out, depth + 1);
                }
            }
        } catch (Throwable ignored) { }
    }

    /** vc808: read-only proof list: control-center tile texts are excluded from tinting. */
    private static org.json.JSONObject qsTileCheckJson() {
        org.json.JSONObject o = new org.json.JSONObject();
        try {
            java.util.List<View> roots = new java.util.ArrayList<>();
            addAllWindowRoots(roots);
            java.util.Set<View> seen = java.util.Collections.newSetFromMap(
                    new java.util.IdentityHashMap<View, Boolean>());
            org.json.JSONArray items = new org.json.JSONArray();
            for (View r : roots) collectQsTileTexts(r, seen, items, 0);
            o.put("count", items.length());
            o.put("verdict", items.length() > 0 ? "qs-tile-texts-excluded" : "no-qs-tile-text");
            o.put("items", items);
        } catch (Throwable t) {
            try { o.put("error", String.valueOf(t)); } catch (Throwable ignored) { }
        }
        return o;
    }

    private static org.json.JSONObject statusIconDiagnosticJson() {
        org.json.JSONObject o = new org.json.JSONObject();
        // 诊断时立刻按当前可见图标重采一次，避免只包含进程启动瞬间的旧快照。
        if (sStatusIconGradientOn) {
            applyStatusIconGradientFromClock();
        }
        List<View> icons = statusIconList();
        try {
            o.put("switch", sStatusIconGradientOn);
            try { if (sClockView != null) o.put("orientation",
                    sClockView.getResources().getConfiguration().orientation); } catch (Throwable ignored) { }
            o.put("pendingCount", STATUS_ICON_PENDING.size());
            o.put("rowSampleCount", sRowSampleCount);
            o.put("rowOrientation", sStatusIconOrientation);
            org.json.JSONObject btCheck = batteryTextDiagnosticJson();
            o.put("batteryTextCheck", btCheck);
            o.put("qsTileCheck", qsTileCheckJson());
            o.put("gradPeriod", STATUS_ICON_GRAD_PERIOD);
            o.put("gradDir", STATUS_ICON_GRAD_DIR);
            o.put("tickerScheduled", sStatusIconTickerScheduled);
        o.put("refreshScheduled", sStatusIconRefreshScheduled);
        o.put("newHits", sStatusIconNewHits);
        o.put("drawHooked", sStatusIconDrawHooked);
        o.put("drawMapped", STATUS_ICON_DRAW_COLORS.size());
        o.put("drawHit", sStatusIconDrawHitCount);
            o.put("drawCheapSkips", sStatusIconDrawCheapSkips);
            o.put("drawClassFastHits", sStatusIconDrawClassFastHits);
            o.put("classification", "container-geometry-v466-drawcache");
            o.put("captured", icons.size());
            o.put("notifBlocked", sStatusIconNotifBlocked);
            o.put("unknownSkipped", sStatusIconUnknownSkipped);
            o.put("structuralSkipped", sStatusIconStructuralSkipped);
            o.put("rowHostRes", sStatusIconRowHostRes);
            o.put("rowHostCls", sStatusIconRowHostCls);
            o.put("rowHostBasis", sStatusIconRowHostBasis);
            o.put("compositeCount", sStatusIconCompositeCount);
            o.put("panelMode", sStatusIconPanelMode);
            o.put("panelFound", sStatusIconPanelFound);
            o.put("panelTiles", panelTileDiagnosticJson());
            o.put("panelSnapshot", sStatusIconPanelSnapshot);
            o.put("panelSnapshotAgeSec", sStatusIconPanelSnapshotAt == 0L ? -1
                    : Math.max(0L, (System.currentTimeMillis() - sStatusIconPanelSnapshotAt) / 1000L));
            o.put("systemCount", icons.size());
            o.put("rowTrace", statusIconRowTraceJson());
            org.json.JSONArray skippedArr = new org.json.JSONArray();
            for (java.util.Map.Entry<View, String> e : STATUS_ICON_SKIP_REASONS.entrySet()) {
                View sv = e.getKey();
                if (sv == null) continue;
                org.json.JSONObject so = new org.json.JSONObject();
                int[] sl = new int[2];
                sv.getLocationOnScreen(sl);
                so.put("res", statusIconResName(sv));
                so.put("cls", sv.getClass().getName());
                so.put("x", sl[0]);
                so.put("y", sl[1]);
                so.put("text", sv instanceof TextView ? String.valueOf(((TextView) sv).getText()) : "");
                so.put("parent", statusIconParentChain(sv));
                so.put("reason", e.getValue());
                skippedArr.put(so);
            }
            o.put("skipped", skippedArr);
            org.json.JSONArray arr = new org.json.JSONArray();
            int[] loc = new int[2];
            int rowLeft = Integer.MAX_VALUE, rowRight = Integer.MIN_VALUE;
            for (View v : icons) {
                v.getLocationOnScreen(loc);
                rowLeft = Math.min(rowLeft, loc[0]);
                rowRight = Math.max(rowRight, loc[0] + v.getWidth());
            }
            for (View v : icons) {
                org.json.JSONObject item = new org.json.JSONObject();
                v.getLocationOnScreen(loc);
                float t = rowRight > rowLeft
                        ? ((loc[0] + v.getWidth() / 2f) - rowLeft) / (float) (rowRight - rowLeft)
                        : 0f;
                item.put("res", statusIconResName(v));
                item.put("cls", v.getClass().getName());
                item.put("x", loc[0]);
                item.put("y", loc[1]);
                item.put("w", v.getWidth());
                item.put("h", v.getHeight());
                item.put("type", v instanceof ImageView ? "image"
                        : (v instanceof TextView ? "text" : "custom"));
                item.put("battery", isBatteryIcon(v));
                item.put("notification", isNotificationIcon(v));
                Integer bolt = STATUS_ICON_BOLT_COLORS.get(v);
                item.put("bolt", bolt != null);
                if (bolt != null) item.put("boltColor", String.format(java.util.Locale.US, "#%08X", bolt.intValue()));
                item.put("t", Math.round(Math.max(0f, Math.min(1f, t)) * 100f) / 100f);
                item.put("tinted", STATUS_ICON_TINTED.contains(v));
                boolean mapped = STATUS_ICON_DRAW_COLORS.containsKey(v);
                item.put("category", "system");
                item.put("composite", v instanceof ViewGroup);
                item.put("basis", sStatusIconRowHostBasis.isEmpty() ? "geometry" : sStatusIconRowHostBasis);
                item.put("mapped", mapped);
                Integer dh = STATUS_ICON_DRAW_HITS.get(v);
                int drawHits = dh == null ? 0 : dh.intValue();
                item.put("drawHits", drawHits);
                item.put("drawn", drawHits > 0);
                item.put("reason", mapped ? (drawHits > 0 ? "ok-drawn" : "draw-not-hit") : "not-mapped");
                Integer sampled = STATUS_ICON_DRAW_COLORS.get(v);
                item.put("color", sampled == null ? "" : String.format(java.util.Locale.US, "#%08X", sampled.intValue()));
                item.put("text", v instanceof TextView
                        ? String.valueOf(((TextView) v).getText()) : "");
                item.put("parent", statusIconParentChain(v));
                arr.put(item);
            }
            int tintedN = 0;
            int mappedN = 0;
            for (View vv : icons) {
                if (STATUS_ICON_TINTED.contains(vv)) tintedN++;
                if (STATUS_ICON_DRAW_COLORS.containsKey(vv)) mappedN++;
            }
            o.put("mappedCount", mappedN);
            int drawnN = 0;
            for (View vv : icons) {
                Integer dhv = STATUS_ICON_DRAW_HITS.get(vv);
                if (dhv != null && dhv.intValue() > 0) drawnN++;
            }
            o.put("drawnCount", drawnN);
            org.json.JSONObject batteryCheck = new org.json.JSONObject();
            batteryCheck.put("scope", "current-status-icon-row-only");
            int batCount = 0, batTinted = 0, batBolt = 0;
            org.json.JSONArray batArr = new org.json.JSONArray();
            for (int bi = 0; bi < icons.size(); bi++) {
                View bv = icons.get(bi);
                if (!isBatteryIcon(bv)) continue;
                batCount++;
                boolean bt = STATUS_ICON_TINTED.contains(bv);
                if (bt) batTinted++;
                org.json.JSONObject bo = new org.json.JSONObject();
                bo.put("res", statusIconResName(bv));
                bo.put("cls", bv.getClass().getName());
                bo.put("tinted", bt);
                Integer bcol = STATUS_ICON_BOLT_COLORS.get(bv);
                String bres = statusIconResName(bv);
                boolean chargeByRes = bres != null && (bres.toLowerCase(java.util.Locale.ROOT).contains("charge")
                        || bres.toLowerCase(java.util.Locale.ROOT).contains("bolt"));
                if (bcol == null && chargeByRes) {
                    Integer mappedBolt = STATUS_ICON_DRAW_COLORS.get(bv);
                    if (mappedBolt != null) bcol = mappedBolt;
                }
                bo.put("bolt", bcol != null);
                bo.put("boltColor", bcol == null ? "" : String.format(java.util.Locale.US, "#%08X", bcol.intValue()));
                if (bcol != null) batBolt++;
                Integer bc = STATUS_ICON_DRAW_COLORS.get(bv);
                bo.put("color", bc == null ? "" : String.format(java.util.Locale.US, "#%08X", bc.intValue()));
                batArr.put(bo);
            }
            batteryCheck.put("found", batCount > 0);
            batteryCheck.put("count", batCount);
            batteryCheck.put("tinted", batTinted);
            batteryCheck.put("bolt", batBolt);
            batteryCheck.put("hint", batCount == 0
                    ? "未识别到电池图标：请回传 res/cls 补规则"
                    : (batTinted == batCount ? "电池图标已建立颜色映射" : "电池图标未全部上色"));
            batteryCheck.put("boltHint", batBolt > 0
                    ? "充电闪电已跟随整排渐变上色" : "未检测到充电闪电像素（可能未在充电）");
            batteryCheck.put("items", batArr);
            o.put("batteryCheck", batteryCheck);
            String vd, vh;
            if (!sStatusIconGradientOn) {
                int btForced = btCheck.optInt("forcedWhiteCount", 0);
                if (btForced > 0) {
                    vd = "off-battery-text-forced";
                    vh = "开关未打开，但发现 " + btForced
                            + " 个电池数字被模块强制成白色（看 batteryTextCheck）";
                } else {
                    vd = "off";
                    vh = "「状态栏图标跟随时间颜色」开关未打开；电池数字未被模块改色";
                }
            }
            else if (icons.isEmpty()) { vd = "no-icons"; vh = "未抓到右侧图标：该机型图标可能不在右侧容器，或状态栏时钟未被识别"; }
            else if (!sStatusIconDrawHooked) { vd = "hook-missing"; vh = "绘制钩子未安装成功，图标不会被上色"; }
            else if (STATUS_ICON_DRAW_COLORS.isEmpty()) { vd = "not-mapped"; vh = "抓到图标但未建立颜色映射"; }
            else if (sStatusIconDrawHitCount == 0) { vd = "hook-not-hit"; vh = "钩子未命中：该机型图标可能不用 View.draw 绘制，需要补规则"; }
            else if (mappedN == 0) { vd = "not-tinted"; vh = "有绘制命中但没有任何元素被判定已上色"; }
            else if (drawnN == 0) { vd = "draw-not-hit"; vh = "抓到 " + mappedN + " 个图标并建色表，但绘制钩子一次都没真正命中（屏上颜色不会变）"; }
            else if (sStatusIconNotifTinted > 0) {
                vd = "misfire";
                vh = "上一版本误伤了 " + sStatusIconNotifTinted + " 个通知图标，本版本已排除；请观察是否恢复";
            }
            else if (sStatusIconUnknownSkipped > 0 || sStatusIconStructuralSkipped > 0) {
                vd = "ok-with-skips";
                int skippedN = sStatusIconUnknownSkipped + sStatusIconStructuralSkipped;
                    vh = "系统图标已上色（" + drawnN + "/" + mappedN + " 实际绘制命中）；另有 " + skippedN
                        + " 个元素按结构保守规则跳过（见跳过原因）";
            }
            else { vd = "ok"; vh = sStatusIconPanelMode
                    ? "横屏通知栏/控制中心顶部图标行已上色" : "图标已上色"; }
            o.put("tintedCount", tintedN);
            o.put("verdict", vd);
            o.put("hint", vh);
            o.put("items", arr);
        } catch (Throwable t) {
            try {
                o.put("error", String.valueOf(t));
            } catch (Throwable ignored) {
            }
        }
        return o;
    }

    /** vc452: 保存最后一次面板图标行的诊断快照，供合起面板后从设置页回看。 */
    private static void captureStatusIconPanelSnapshot(List<View> icons) {
        try {
            org.json.JSONObject snap = new org.json.JSONObject();
            snap.put("at", System.currentTimeMillis());
            org.json.JSONArray arr = new org.json.JSONArray();
            int[] loc = new int[2];
            int rowLeft = Integer.MAX_VALUE, rowRight = Integer.MIN_VALUE;
            for (View v : icons) {
                v.getLocationOnScreen(loc);
                rowLeft = Math.min(rowLeft, loc[0]);
                rowRight = Math.max(rowRight, loc[0] + v.getWidth());
            }
            for (View v : icons) {
                org.json.JSONObject item = new org.json.JSONObject();
                v.getLocationOnScreen(loc);
                float t = rowRight > rowLeft
                        ? ((loc[0] + v.getWidth() / 2f) - rowLeft) / (float) (rowRight - rowLeft)
                        : 0f;
                item.put("res", statusIconResName(v));
                item.put("cls", v.getClass().getName());
                item.put("x", loc[0]);
                item.put("y", loc[1]);
                item.put("w", v.getWidth());
                item.put("h", v.getHeight());
                item.put("type", v instanceof ImageView ? "image"
                        : (v instanceof TextView ? "text" : "custom"));
                item.put("text", v instanceof TextView ? String.valueOf(((TextView) v).getText()) : "");
                item.put("parent", statusIconParentChain(v));
                item.put("t", Math.round(Math.max(0f, Math.min(1f, t)) * 100f) / 100f);
                Integer sampled = STATUS_ICON_DRAW_COLORS.get(v);
                item.put("color", sampled == null ? "" : String.format(java.util.Locale.US, "#%08X", sampled.intValue()));
                item.put("tinted", STATUS_ICON_TINTED.contains(v));
                arr.put(item);
            }
            snap.put("items", arr);
            snap.put("tiles", panelTileDiagnosticJson());
            sStatusIconPanelSnapshot = snap;
            sStatusIconPanelSnapshotAt = snap.getLong("at");
        } catch (Throwable ignored) {
        }
    }

    /** vc452: 诊断控制中心磁贴图标是否可见；这些是磁贴按钮，不参与状态栏整排上色。 */
    private static org.json.JSONArray panelTileDiagnosticJson() {
        org.json.JSONArray arr = new org.json.JSONArray();
        View root = sStatusIconPanelRoot;
        if (root != null) collectPanelTileDiagnostics(root, arr);
        return arr;
    }

    private static void collectPanelTileDiagnostics(View v, org.json.JSONArray arr) {
        if (v == null || !v.isAttachedToWindow() || arr.length() >= 80) return;
        String rn = statusIconResName(v);
        if ("qs_tile_container".equals(rn) && v instanceof ViewGroup) {
            collectTileLeaves((ViewGroup) v, arr);
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount() && arr.length() < 80; i++) {
                collectPanelTileDiagnostics(g.getChildAt(i), arr);
            }
        }
    }

    private static void collectTileLeaves(ViewGroup g, org.json.JSONArray arr) {
        for (int i = 0; i < g.getChildCount() && arr.length() < 80; i++) {
            View child = g.getChildAt(i);
            if (child == null) continue;
            if (child instanceof ViewGroup) {
                collectTileLeaves((ViewGroup) child, arr);
                continue;
            }
            String rn = statusIconResName(child);
            if (!(child instanceof ImageView) && !"icon".equals(rn)) continue;
            try {
                org.json.JSONObject o = new org.json.JSONObject();
                int[] loc = new int[2];
                child.getLocationOnScreen(loc);
                o.put("res", rn);
                o.put("cls", child.getClass().getName());
                o.put("text", child instanceof TextView ? String.valueOf(((TextView) child).getText()) : "");
                o.put("cd", child.getContentDescription() == null ? "" : String.valueOf(child.getContentDescription()));
                o.put("x", loc[0]);
                o.put("y", loc[1]);
                o.put("w", child.getWidth());
                o.put("h", child.getHeight());
                o.put("tinted", STATUS_ICON_TINTED.contains(child));
                arr.put(o);
            } catch (Throwable ignored) {
            }
        }
    }
}

/**
 * 年月日测宽桥门控（纯函数，独立于 Xposed 类，便于 JVM 单测）。
 *
 * <p>槽位可以保留，但内容页被总开关关闭、或被「显秒关闭时隐藏内容页」隐藏时，
 * 不能继续按年月日撑宽，否则纯时间文本旁边会留下大片空白。</p>
 */
final class StackedDateWidthGate {
    private StackedDateWidthGate() {
    }

    static boolean active(boolean markOn, boolean hideWhenSecondsOff,
            boolean secondsEnabled, int prefixMode, int suffixMode) {
        if (!markOn) return false;
        if (ClockSecondsConfig.shouldHideMarkWhenSecondsOff(
                hideWhenSecondsOff, secondsEnabled)) return false;
        return prefixMode == ClockSecondsConfig.MARK_MODE_DATE
                || suffixMode == ClockSecondsConfig.MARK_MODE_DATE;
    }
}
