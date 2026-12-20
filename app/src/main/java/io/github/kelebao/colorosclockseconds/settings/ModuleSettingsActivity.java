package io.github.kelebao.colorosclockseconds.settings;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.PowerManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.provider.MediaStore;
import android.text.SpannableStringBuilder;
import android.text.TextPaint;
import android.text.Spanned;
import android.text.TextUtils;
import io.github.kelebao.colorosclockseconds.ArcTickDrawable;
import io.github.kelebao.colorosclockseconds.BreathSwatchDrawable;
import io.github.kelebao.colorosclockseconds.ClockTask;
import io.github.kelebao.colorosclockseconds.CloseCrossView;
import io.github.kelebao.colorosclockseconds.ColonLiftSpan;
import io.github.kelebao.colorosclockseconds.CornerArcsDrawable;
import io.github.kelebao.colorosclockseconds.HsvPickerView;
import io.github.kelebao.colorosclockseconds.DigitGlowDrawable;
import io.github.kelebao.colorosclockseconds.DustTitleView;
import io.github.kelebao.colorosclockseconds.GradientShaderFactory;
import io.github.kelebao.colorosclockseconds.SlantCardDrawable;
import io.github.kelebao.colorosclockseconds.UnderlineDrawable;
import io.github.kelebao.colorosclockseconds.WavyLineView;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.NumberPicker;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Calendar;
import java.util.Locale;
import java.util.Map;

import android.util.Pair;

import org.json.JSONArray;
import org.json.JSONObject;

import io.github.kelebao.colorosclockseconds.BuildConfig;
import io.github.kelebao.colorosclockseconds.ClockSecondsConfig;
import io.github.kelebao.colorosclockseconds.GradientTextSpan;
import io.github.kelebao.colorosclockseconds.R;

/**
 * 模块设置页（从 LSPosed 管理器打开，桌面不生成图标）。
 *
 * <p>视觉风格：柔紫渐变底 + 大圆角白卡 + 胶囊按钮，全部用 framework 原生控件绘制
 * （{@link GradientDrawable} 做渐变与圆角，{@code elevation} 做投影），不引入 AndroidX。</p>
 *
 * <p>说明：普通应用进程写入 {@link Settings.Secure} 需要 {@code WRITE_SECURE_SETTINGS}；
 * 没有该权限时改走广播，由 SystemUI 进程内的模块代写。</p>
 */
public final class ModuleSettingsActivity extends Activity {

    /** 模块仓库 Releases 页（LSPosed 模块仓库，tag = versionCode-versionName）。 */
    private static final String RELEASES_URL =
            "https://github.com/Xposed-Modules-Repo/io.github.kelebao.colorosclockseconds/releases";
    /** 源码仓库主页。 */
    private static final String REPO_URL = "https://github.com/kelebao/ClockSeconds";
    private static final String COOLAPK_URL = "https://www.coolapk.com/u/609816";

    public static final String PREFS_NAME = BatteryTestRecorder.PREFS_NAME;
    private static final String KEY_AUTO_UPDATE = "auto_update";

    /** 耗电测试：总开关，关闭表示不进行任何测试。 */
    private static final String KEY_BATTERY_TEST_ENABLED = BatteryTestRecorder.KEY_ENABLED;
    /** 耗电测试：idle = 静止亮屏，usage = 真实使用，standby = 息屏待机。 */
    private static final String KEY_BATTERY_TEST_MODE = BatteryTestRecorder.KEY_MODE;
    private static final String KEY_BATTERY_TEST_SEGMENT_MIN = BatteryTestRecorder.KEY_SEGMENT_MIN;
    private static final String KEY_BATTERY_TEST_SESSION_RUNNING = BatteryTestRecorder.KEY_SESSION_RUNNING;
    private static final String KEY_BATTERY_TEST_SESSION_ID = BatteryTestRecorder.KEY_SESSION_ID;
    private static final String KEY_BATTERY_TEST_SESSION_MODE = BatteryTestRecorder.KEY_SESSION_MODE;
    private static final String KEY_BATTERY_TEST_SESSION_START_MS = BatteryTestRecorder.KEY_SESSION_START_MS;
    private static final String KEY_BATTERY_TEST_SESSION_PHASE = BatteryTestRecorder.KEY_SESSION_PHASE;
    private static final String KEY_BATTERY_TEST_SESSION_PHASE_START_MS = BatteryTestRecorder.KEY_SESSION_PHASE_START_MS;
    private static final String KEY_BATTERY_TEST_SESSION_MIN = "battery_test_session_segment_min";
    private static final String KEY_BATTERY_TEST_SESSION_LOG = BatteryTestRecorder.KEY_SESSION_LOG;
    private static final String KEY_BATTERY_TEST_SESSION_PATH = BatteryTestRecorder.KEY_SESSION_PATH;
    private static final String KEY_BATTERY_TEST_SESSION_GUIDE_STEP = "battery_test_session_guide_step";
    private static final String KEY_BATTERY_TEST_SESSION_ON_MS = BatteryTestRecorder.KEY_SESSION_ON_MS;
    private static final String KEY_BATTERY_TEST_SESSION_OFF_MS = BatteryTestRecorder.KEY_SESSION_OFF_MS;
    private static final String KEY_BATTERY_TEST_SESSION_START_PLUGGED = BatteryTestRecorder.KEY_SESSION_START_PLUGGED;
    private static final String KEY_BATTERY_TEST_SESSION_START_INTERACTIVE = BatteryTestRecorder.KEY_SESSION_START_INTERACTIVE;
    private static final String KEY_BATTERY_TEST_SESSION_START_UNPLUGGED_CHECK = BatteryTestRecorder.KEY_SESSION_START_UNPLUGGED_CHECK;
    private static final String KEY_BATTERY_TEST_SESSION_START_HOTSPOT_CHECK = BatteryTestRecorder.KEY_SESSION_START_HOTSPOT_CHECK;
    private static final String KEY_BATTERY_TEST_SESSION_START_SCREEN_CHECK = BatteryTestRecorder.KEY_SESSION_START_SCREEN_CHECK;
    private static final String KEY_BATTERY_TEST_SESSION_START_SNAPSHOT = BatteryTestRecorder.KEY_SESSION_START_SNAPSHOT;
    private static final String KEY_BATTERY_TEST_SESSION_SCREEN_OFF_SEEN = BatteryTestRecorder.KEY_SESSION_SCREEN_OFF_SEEN;
    private static final String KEY_BATTERY_TEST_SESSION_TINT_APPLY_FAILED = BatteryTestRecorder.KEY_SESSION_TINT_APPLY_FAILED;
    private static final String PREF_SEEN_INTRO = "seen_intro";
    /** 每次安装后 API 102 升级提示只弹一次的记账键（值为该次安装的 lastUpdateTime）。 */
    private static final String PREF_SEEN_API102_INSTALL = "seen_api102_notice_install_at";

    /**
     * 每一位数字可选的颜色（第一项为默认红）。
     *
     * <p><b>挑选规则（vc147 起）：亮度最好 ≤ 0.85。</b>
     * 状态栏会按背景明暗自适配颜色（{@code ClockSecondsConfig.adaptColorForBackground}）：
     * 浅色背景上亮度超过 0.85（接近纯白）的颜色才会被各通道 ×0.42 压暗，好在浅壁纸上还看得见。
     * vc241 起阈值由 0.55 提到 0.85：琥珀/黄/lime 这类鲜艳色不再被压暗，
     * 于是和设置页预览完全一致（用户反馈「个别颜色有色差」）。
     * 原来的琥珀 {@code #FFC107} 亮度 0.594，压暗后变成 {@code #6B5102} 一坨暗橄榄 ——
     * 用户在设置里点了「琥珀」，状态栏却画出一个脏兮兮的暗黄绿，前后对不上
     * （用户反馈：「预选里的暗橄榄黄色换掉，用户就选不着了」）。
     * 换成暗琥珀金 {@code #D4A017}（亮度 0.392）：视觉上仍然是同一支黄色，
     * 但任何背景上都原样输出，设置里看到什么、状态栏就是什么。
     * 以后往这个数组里加颜色，先算一下 {@code Color.luminance()} 再放进来，
     * 或者同时调高 adaptColorForBackground 的阈值（两边必须一起改，否则又会对不上）。</p>
     */
    private static final int[] HOUR_COLORS = {
            0xFFF44336, 0xFFFF9800, 0xFFD4A017, 0xFF4CAF50, 0xFF00BCD4,
            0xFF2196F3, 0xFF9C27B0, 0xFFE91E63, 0xFF9E9E9E,
    };

    // 浅色配色
    private static final int LIGHT_BG_TOP = 0xFFF3EFFE;
    private static final int LIGHT_BG_BOTTOM = 0xFFE9E2FF;
    private static final int LIGHT_CARD = 0xFFFFFFFF;
    private static final int LIGHT_TEXT = 0xFF1F1B2E;
    private static final int LIGHT_TEXT_2 = 0xFF6B6480;
    private static final int LIGHT_TEXT_3 = 0xFFA29BB8;
    private static final int LIGHT_DIVIDER = 0xFFEFEBFA;

    // 深色配色
    private static final int DARK_BG_TOP = 0xFF1A1526;
    private static final int DARK_BG_BOTTOM = 0xFF120F1C;
    private static final int DARK_CARD = 0xFF241D38;
    private static final int DARK_TEXT = 0xFFF2EEFF;
    private static final int DARK_TEXT_2 = 0xFFB9B0D0;
    private static final int DARK_TEXT_3 = 0xFF7D749A;
    private static final int DARK_DIVIDER = 0xFF322A4A;

    private static final int ACCENT_LIGHT = 0xFF6C4CF1;
    private static final int ACCENT_DARK = 0xFFA98CFF;

    private boolean night;
    private TextView chipView;
    private TextView previewView;
    /** 预览时间所在的背景板容器。 */
    private FrameLayout previewPlate;
    /** 当前选中色块的「荧光呼吸」光晕 drawable（高频刷新）。 */
    /** 自定义任务卡右下角的数值行（无任务 / N 个任务）。 */
    private TextView mTaskValueView;
    /** 任务列表缓存（Secure 里 JSON 的解析结果）。 */
    private java.util.List<ClockTask> mTasks = new java.util.ArrayList<>();
    /** 任务弹窗里放列表页/编辑页的宿主容器。 */
    private FrameLayout mTaskHost;
    /** 任务列表容器（每次刷新重建子视图）。 */
    private LinearLayout mTaskListContainer;
    /** 上一次点「自定义任务」卡的屏幕坐标：弹窗从这个点圆形展开。 */
    private int mTaskTapX;
    private int mTaskTapY;
    /** 预览卡顶部半弧刻度盘 drawable（高频刷新旋转）。 */
    private ArcTickDrawable mArcTicks;
    private final PressTiltEffect mPressTilt = new PressTiltEffect();   // 全卡片按压倾斜效果
    private View mPreviewCard;                    // 预览卡：判断是否滚出屏幕，跳过弧的高频刷新
    private View mColorCard;                      // 数字颜色卡：展开取色时用 translationY 顶住不上移
    private DustTitleView mDustTitle;             // 顶部标题的粉尘点阵效果（点一下会炸开）
    private final Rect mTmpVisible = new Rect();
    // 时间格式化缓存（预览每秒刷新；SimpleDateFormat 仅主线程用，可安全缓存）
    private final java.text.SimpleDateFormat mFmtSec =
            new java.text.SimpleDateFormat("HH:mm:ss", Locale.US);
    private final java.text.SimpleDateFormat mFmtNoSec =
            new java.text.SimpleDateFormat("HH:mm", Locale.US);
    private final java.util.Date mNowDate = new java.util.Date();
    // 配置缓存：避免预览每秒 3 次 Settings.Secure binder 读取；变化由 ContentObserver 推送刷新。
    private boolean mCfgSeconds;
    private boolean mCfgHourColorOn;
    private boolean mCfgGradientOn;
    /** 渐变方向（0 水平 / 1 竖直 / 2 对角，vc281）。 */
    private int mCfgGradientDir;
    /** 时间前后缀（时段 / 周几 / 年月日 / 自定义）：总开关 + 内容 + 位置 + 字号 + 文案缓存。 */
    private boolean mCfgMarkOn;
    private int mCfgMarkMode = ClockSecondsConfig.MARK_MODE_PERIOD;
    private int mCfgMarkPosition = ClockSecondsConfig.MARK_POSITION_AFTER;
    /** vc709: 前缀 / 后缀槽位；同一侧后设置覆盖前一个。 */
    private int mCfgMarkPrefixMode = ClockSecondsConfig.MARK_SLOT_NONE;
    private int mCfgMarkSuffixMode = ClockSecondsConfig.MARK_SLOT_NONE;
    private int mCfgMarkPercent = ClockSecondsConfig.MARK_SIZE_PERCENT_DEFAULT;
    private String mCfgMarkCustom = "";
    /** vc599: 时间「前面」位置的自定义文字（与「后面」那套各自独立）。 */
    private String mCfgMarkCustomBefore = "";
    private String mCfgMarkPeriods = ClockSecondsConfig.MARK_PERIODS_FALLBACK;
    /** 以代码回填开关状态时置位，避免触发 OnCheckedChangeListener 又写一次盘。 */
    private boolean mMarkSyncing;
    private Switch mMarkSwitch;
    private Switch mBatteryTestSwitch;
    private TextView mBatteryTestDesc;
    private LinearLayout mBatteryTestOptions;
    private TextView mBatteryTestHint;
    private TextView mMarkTabPeriod;
    private TextView mMarkTabWeekday;
    private TextView mMarkTabDate;
    private TextView mMarkTabLunar;
    private TextView mMarkTabCustom;
    private LinearLayout mMarkTabsView;
    private LinearLayout mMarkPositionTrack;
    private LinearLayout mMarkSizeRow;
    private TextView mMarkSizeValue;
    private SeekBar mMarkSizeSlider;
    private TextView mMarkPosBefore;
    private TextView mMarkPosAfter;
    private LinearLayout mMarkCustomRow;
    private EditText mMarkCustomInput;
    private EditText mMarkCustomInputBefore;
    private boolean mMarkCustomSyncing;
    private Switch mMarkColorSwitch;
    private boolean mCfgMarkColor;
    private Switch mMarkHideWhenSecondsOffSwitch;
    private boolean mCfgMarkHideWhenSecondsOff;
    private final android.os.Handler mMarkCustomHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable mMarkCustomCommit;
    private final android.os.Handler mMarkSizeHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable mMarkSizeCommit;
    /** 滑块上还没提交的百分比（提交前不改 mCfgMarkPercent，否则「值没变」会提前返回）。 */
    private int mMarkSizePending = ClockSecondsConfig.MARK_SIZE_PERCENT_DEFAULT;
    /** 拖动中实时生效：两次提交的最小间隔（约 16 次/秒，够跟手又不至于刷爆广播）。 */
    private static final long MARK_SIZE_APPLY_THROTTLE_MS = 60L;
    private long mMarkSizeLastApply;
    /** 正在拖动滑块：这期间不回写滑块进度，避免手指与 setProgress 互相拉扯（vc598）。 */
    private boolean mMarkSizeTracking;
    /** vc791 MH1: 回滚 setChecked 期间临时屏蔽该开关的写入回调，防止回滚再次触发写入。 */
    private final java.util.Set<Switch> mSwitchRollback =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<Switch, Boolean>());
    /** 「通知栏时间显秒」开关与其配置缓存（默认关闭）。 */
    private Switch mQsClockSwitch;
    private TextView mDesktopWidgetAdd;
    private boolean mCfgQsClockOn;
    private TextView mMarkSummary;
    private LinearLayout mMarkCard;
    // 调试开关（仅 DEBUG 包）：切换预览文字的渲染路径，用于定位「ColorOS 15 预览渐变按字形跳变」。
    private int mCfgGradStart = ClockSecondsConfig.GRADIENT_COLOR_AUTO;
    private int mCfgGradEnd = ClockSecondsConfig.GRADIENT_COLOR_AUTO;
    private int mCfgHourColor;
    // 六位数字各自的颜色（-1 = 跟随系统）；由 ContentObserver / 取色后重新读取刷新。
    private int[] mCfgDigitColors = new int[ClockSecondsConfig.DIGIT_COUNT];
    /** 预览卡是否处于「逐位取色」展开态。 */
    private boolean mDigitsExpanded;
    /** 色板里第 10 颗「跟随系统」色点（替掉原来单独占一行的胶囊按钮）。 */
    private View mFollowDot;
    // 展开动画进行中：期间光晕不落位不显示（数字还在飞，按最终位置画会出「残影」，用户 vc189 反馈）。
    private boolean mExpandingAnim;
    private int mFitGuard;
    /** 展开排版的宽度安全系数：1.0 → 逐渐收紧，收到底还换行才降字号。 */
    private float mFitSafety = 0.97f;
    /** 安全系数收到底仍换行时，再按这个比例压字号。 */
    private float mSizeShrink = 1f;
    /** 正在编辑的数字位（0..5 = 时十/时个/分十/分个/秒十/秒个）。 */
    private int mSelSlot;
    /** 选中数字下面那根短色线（普通 View + UnderlineDrawable）。 */
    private View mMarkView;
    private UnderlineDrawable mMarkDrawable;
    /** 选中那位数字自己的呼吸光晕（字形模糊两层，画在数字底下）。 */
    private View mGlowView;
    private DigitGlowDrawable mGlowDrawable;
    private android.animation.ValueAnimator mGlowAnim;
    /** 探针：呼吸动画的帧计数（仅 DEBUG 日志用）。 */
    private long mGlowProbe;
    /** 预览卡下方「切换手势 / 小时颜色」两张统计卡（展开取色时让位隐藏）。 */
    private View mStatsRow;
    /** 数字颜色卡内的部件：色块网格、正在编辑行、摘要行、开关、完成胶囊。 */
    private DigitPaletteRow mDigitGrid;
    private LinearLayout mPresetWrap;
    private TextView mDigitEditingView;
    private TextView mDigitSummaryView;
    private View mDigitDoneView;
    /** 「网络时间」那一行。展开取色时临时藏起来，把位置让给 X 圆钮。 */
    private LinearLayout mNetRow;
    private Switch mDigitSwitch;
    private android.widget.RadioGroup mFontFeatureGroup;
    /** 选中的渐变端点色点的呼吸光晕（只驱动当前选中的那一个）。 */
    private BreathSwatchDrawable mGradBreath;
    /** 数字颜色卡的两个页面容器与页签。 */
    private LinearLayout mPageDigit;
    private LinearLayout mPageGradient;
    private TextView mTabDigit;
    private TextView mTabGradient;
    /** 当前是否停在渐变页（true）还是逐位颜色页（false）。 */
    private boolean mGradPage;
    /** 取色目标：-1 = 编辑某一位数字（mSelSlot）；0 = 渐变起点色；1 = 渐变终点色。 */
    private int mGradTarget = -1;
    private View mGradStartDot;
    private View mGradEndDot;
    /** 渐变预设胶囊（每套 = 一对端点色，点一下整套换掉）。 */
    private LinearLayout mGradPresetWrap;

    /** 明暗自适应（issue #11）：开启后浅色 / 暗色背景分别取色。 */
    private boolean mAdaptiveColor;
    /** true = 当前正在编辑「浅色背景用」颜色。t7：首页浅 / 暗页签已迁高级页，首页恒为 false；
     *  字段保留，供浅色副键写入与回落判定使用。 */
    private boolean mLightMode;
    /** 六位「浅色背景用」颜色缓存；null = 该位未设浅色（回落常规键）。 */
    private Integer[] mCfgDigitLightColors;
    /** 渐变端点「浅色背景用」颜色缓存；null = 未设（回落常规键 / AUTO 语义）。 */
    private Integer mCfgGradStartLight;
    private Integer mCfgGradEndLight;
    private final java.util.List<View> mGradPresetPills = new java.util.ArrayList<>();
    private boolean mObserverOk = false;
    private final android.database.ContentObserver mCfgObserver =
            new android.database.ContentObserver(new Handler(Looper.getMainLooper())) {
                @Override
                public void onChange(boolean selfChange) {
                    final boolean wasSeconds = mCfgSeconds;
                    final int wasLen = previewView == null || previewView.getText() == null
                            ? 0 : previewView.getText().length();
                    refreshConfigCache();
                    updatePreview();
                    // 显秒开关被「外部」改掉（用户在状态栏点时间、切磁贴、别的进程代写 secure 表）时，
                    // 预览文本长度会在 {5 位「02:08」, 8 位「02:08:07」} 之间跳变。展开态的
                    // 字号 / 字距 / 下划线 / 光晕全是按「当时那一串字符的宽度」反解出来的
                    // （见 computeExpandedMetrics / measurePerUnitWidth），字符数一变，
                    // 旧指标就全部失效 —— 真机反馈：「没显秒时设置颜色，再手动点状态栏开显秒，
                    // 预览卡里的数字就错乱」。这里发现长度变了就整套重排。
                    // 本页自己写配置时（applyConfig 回调）调用前已手动同步过 mCfgSeconds，
                    // wasSeconds 与刷新后的值相同，不会误触发。
                    final int nowLen = previewView == null || previewView.getText() == null
                            ? 0 : previewView.getText().length();
                    if (mDigitsExpanded && (wasSeconds != mCfgSeconds || wasLen != nowLen)) {
                        relayoutExpanded();
                    }
                    // 展开态下字号/字距一变，整行可能重新变成两行（虽然设了 singleLine，
                    // 但 Layout 仍会按宽度换行再被裁掉）。此时画面是「数字错位」，必须收紧重排。
                    // 注意：这里不能用 this::fitExpandedText —— 方法引用在匿名内部类里解析的是
                    // ContentObserver 的 this，编译期直接报「找不到符号」（vc143 踩过）。
                    if (mDigitsExpanded) {
                        final ModuleSettingsActivity self = ModuleSettingsActivity.this;
                        previewView.post(() -> self.fitExpandedText());
                    }
                }
            };
    private SoundPool mPressPool;
    private int mPressSoundId = 0;
    private boolean mPressSoundReady = false;
    /** 小时颜色卡右下角同心弧（关闭小时颜色时隐藏，避免透出盖住半透明色块）。 */
    private CornerArcsDrawable mCornerArcs;
    /** 虚线分隔线 / 右下角同心弧的固定颜色（浅薰衣草紫 #D4C5FF）。 */
    private static final int WAVE_COLOR = 0xFFD4C5FF;
    private TextView netTimeView;
    private TextView previewHintView;
    /** L6：首次展开才提示一次，之后不再重复弹出。 */
    private boolean mPreviewHintShown;
    private TextView syncView;
    private LinearLayout mClockTestList;          // 测试卡片：候选时钟列表容器
    private final Map<String, Boolean> mClockEnabled = new HashMap<>();  // 测试卡片：key -> 是否启用
    private TextView mDiagView;                   // 诊断卡片：结果展示
    /** 测试卡片「刷新列表」按钮（保持引用以便刷新时改文字：刷新中/刷新完成）。 */
    private TextView mRefreshBtn;
    /** 刷新请求是否在途（结果广播与兜底定时器二者只收尾一次）。 */
    private boolean mRefreshPending;
    /** L8：刷新兜底与按钮还原回调，重排前先 remove，避免旧 900ms/1500ms 回调叠加。 */
    private Runnable mRefreshFallback;
    private Runnable mRefreshRestore;
    /** 接收 SystemUI 回传的「候选清单已重发」事件（跨 UID，同签名广播）。 */
    private final BroadcastReceiver mRefreshReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (ClockSecondsConfig.ACTION_REFRESH_CLOCK_LIST_RESULT.equals(intent.getAction())) {
                finishClockRefresh();
            }
        }
    };
    /** 诊断是否在途（结果广播或超时兜底，只收尾一次）。 */
    private boolean mDiagPending;
    /** 最近一次诊断的原始 JSON，供「复制诊断结果」一键回传。 */
    private String mDiagJson = "";
    /** 诊断文件保存后的本地路径，显示在按钮下方。 */
    private TextView mDiagPathView;
    /** 耗电测试会话：控制区、状态、引导、导出路径。 */
    private LinearLayout mBatteryTestSessionBox;
    private TextView mBatteryTestSessionView;
    private TextView mBatteryTestGuideView;
    private TextView mBatteryTestPathView;
    private TextView mBatteryTestStartBtn;
    private TextView mBatteryTestNextBtn;
    private TextView mBatteryTestEndBtn;
    private TextView mBatteryTestExportBtn;
    private EditText mBatteryTestMinutesInput;
    private CheckBox mBatteryTestUnpluggedBox;
    private CheckBox mBatteryTestHotspotBox;
    private CheckBox mBatteryTestScreenBox;
    private RadioGroup mBatteryTestModeGroup;
    private final Handler mBatteryTestHandler = new Handler(Looper.getMainLooper());
    private final Runnable mBatteryTestTick = new Runnable() {
        @Override
        public void run() {
            if (!isBatteryTestRunning()) return;
            checkBatteryTestSchedule(System.currentTimeMillis());
            if (!isBatteryTestRunning()) {
                refreshBatteryTestSessionUi();
                return;
            }
            refreshBatteryTestSessionUi();
            mBatteryTestHandler.postDelayed(this, 10_000L);
        }
    };
    /** vc361：延迟发诊断广播，留出时间让用户下拉通知栏后再取样。 */
    private Runnable mDiagSendRunnable;
    /** 诊断超时兜底：模块未就绪时避免一直停在「诊断中…」。 */
    private final Runnable mDiagTimeout = () -> showDiagnosticTimeout();

    /** vc614：模块没响应时也保留本地激活自检，并允许下载同一份诊断文档。 */
    private void showDiagnosticTimeout() {
        if (!mDiagPending || mDiagView == null) return;
        mDiagPending = false;
        mDiagJson = buildLocalDiagnosticJson(true);
        String nl = System.lineSeparator();
        String text = "⚠ 诊断超时：模块没有响应。" + nl
                + "常见原因：① SystemUI 正在重启，稍后重试；"
                + "② LSPosed 因 SystemUI 反复崩溃进入「安全模式」（会停用所有模块）"
                + "——此时请重启手机恢复，并到 LSPosed 确认本模块已启用；"
                + "③ 临时 root 重启后 LSPosed 未生效，需恢复 root 后再重启手机。" + nl
                + "已生成本地激活自检，可点下方「下载诊断结果」保存后发回。"
                + activationSummaryText();
        mDiagView.setText(text);
        if (mDiagPathView != null) mDiagPathView.setText("诊断文件保存位置：尚未保存");
    }
    /** vc726: 解压模块写入 Secure 的诊断（gz: Base64，必要时 chunks:N 分块）。 */
    private String decodeDiagnosticPayload(String payload) {
        if (payload == null) return null;
        try {
            if (payload.startsWith("chunks:")) {
                int n;
                try {
                    n = Integer.parseInt(payload.substring(7));
                } catch (Throwable bad) {
                    return null;
                }
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < n; i++) {
                    String part = Settings.Secure.getString(getContentResolver(),
                            ClockSecondsConfig.CLOCK_DIAG_KEY + "_" + i);
                    if (part == null) return null;
                    sb.append(part);
                }
                payload = sb.toString();
            }
            if (payload.startsWith("gz:")) {
                byte[] compressed = android.util.Base64.decode(payload.substring(3),
                        android.util.Base64.NO_WRAP);
                java.util.zip.GZIPInputStream in = new java.util.zip.GZIPInputStream(
                        new java.io.ByteArrayInputStream(compressed));
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int len;
                while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
                in.close();
                out.close();
                return out.toString("UTF-8");
            }
            return payload;
        } catch (Throwable t) {
            return null;
        }
    }

    /** vc726: 只有真正带模块基础字段的结果才算模块诊断，避免把旧 {} 伪装成成功。 */
    private static boolean isModuleDiagnostic(String json) {
        if (json == null || json.isEmpty()) return false;
        try {
            org.json.JSONObject d = new org.json.JSONObject(json);
            return d.has("appVersion") && d.has("secondsEnabled");
        } catch (Throwable t) {
            return false;
        }
    }

    /** vc726: 广播/回读都没有有效模块诊断时，明确告诉用户，不再显示假的“诊断完成”。 */
    private void showInvalidDiagnostic() {
        mDiagPending = false;
        mPingHandler.removeCallbacks(mDiagSendRunnable);
        mPingHandler.removeCallbacks(mDiagTimeout);
        mDiagJson = buildLocalDiagnosticJson(true);
        String nl = System.lineSeparator();
        mDiagView.setText("⚠ 没有收到模块的有效诊断。" + nl
                + "本次只保存了本机激活自检，不能用来判断通知栏闹钟/状态栏颜色。" + nl
                + "请确认 LSPosed 已勾选「系统界面」，重启 SystemUI 后再点一次「运行诊断」。" + nl
                + activationSummaryText());
        if (mDiagPathView != null) mDiagPathView.setText("诊断文件保存位置：尚未保存");
    }

    /** 接收 SystemUI 回传的一次性诊断结果（同签名广播，仅本应用能收）。 */
    private final BroadcastReceiver mDiagReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (BuildConfig.ENABLE_DIAGNOSTICS
                    && ClockSecondsConfig.ACTION_DIAG_RESULT.equals(intent.getAction())) {
                String json = intent.getStringExtra(ClockSecondsConfig.EXTRA_DIAG_JSON);
                if (json == null || "secure".equals(json)) {
                    try {
                        json = Settings.Secure.getString(context.getContentResolver(),
                                ClockSecondsConfig.CLOCK_DIAG_KEY);
                    } catch (Throwable ignored) {
                    }
                    json = decodeDiagnosticPayload(json);
                }
                if (isModuleDiagnostic(json)) {
                    mDiagPending = false;
                    mPingHandler.removeCallbacks(mDiagSendRunnable);
                    mPingHandler.removeCallbacks(mDiagTimeout);
                    renderDiagnostic(json);
                } else {
                    showInvalidDiagnostic();
                }
            }
        }
    };
    /** 接收 SystemUI 回传的 PING 应答（证明模块已激活并正在运行）。 */
    private final android.content.BroadcastReceiver mPingReceiver = new android.content.BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (ClockSecondsConfig.ACTION_PONG_MODULE.equals(intent.getAction())) {
                String ver = intent.getStringExtra(ClockSecondsConfig.EXTRA_MODULE_VERSION);
                int on = intent.getIntExtra(ClockSecondsConfig.EXTRA_SECONDS_ON, -1);
                int code = intent.getIntExtra(ClockSecondsConfig.EXTRA_MODULE_VERSION_CODE, -1);
                String pkg = intent.getStringExtra(ClockSecondsConfig.EXTRA_MODULE_PACKAGE);
                onModulePong(ver, on == 1, code, pkg);
            }
        }
    };
    /** 激活状态：0=检测中, 1=已激活, 2=未激活。 */
    private static final int ACTIVE_CHECKING = 0;
    private static final int ACTIVE_YES = 1;
    private static final int ACTIVE_NO = 2;
    /** vc614：模块在运行但版本不匹配（更新后未重启 SystemUI），用黄色提醒而非红色未激活。 */
    private static final int ACTIVE_NO_MISMATCH = 3;
    /** vc614：本次开机后模块注入过，但本次 PING 无响应（回传丢失/SystemUI 忙），黄色提醒。 */
    private static final int ACTIVE_LIKELY = 4;
    /** vc614：PONG 来自另一个包（legacy/modern 或已卸载但 SystemUI 仍持有旧代码）。 */
    private static final int ACTIVE_OTHER_FLAVOR = 5;
    private View mActiveDot;
    private TextView mActiveText;
    /** 「模块已激活」卡片：检测到已激活就整卡隐藏，只在未激活时才提示。 */
    private View mActivationCard;
    /** 卡片列根容器：展开/收起时对它做 ChangeBounds 过渡，下面的卡片不跳。 */
    private LinearLayout mColumn;
    private final Handler mPingHandler = new Handler(Looper.getMainLooper());
    /** PING 自动重试次数：首次 + 2 次重试，仍无回传才显示黄色提示。 */
    private static final int PING_MAX_RETRIES = 2;
    private volatile int mPingAttempt;
    private final Runnable mPingTimeout = () -> onPingAttemptTimeout();
    private final Runnable mPingRetryRunnable = () -> sendPingAttempt();

    /** 网络时间相对本地的偏移（毫秒，网络 - 本地）；Long.MIN_VALUE 表示还没取到。 */
    private long netDriftMs = Long.MIN_VALUE;

    /**
     * 写入操作序列号：快速连续切换（如连点色板）时，旧操作的校验会被新值覆盖而误报失败。
     * 只有序列号仍是最新的操作才允许回调结果，被取代的旧操作静默丢弃。
     */
    private final java.util.concurrent.atomic.AtomicInteger mWriteSeq =
            new java.util.concurrent.atomic.AtomicInteger(0);
    /** M14：集中撤销所有 Handler.postDelayed 轮询，避免页面退出后继续跑。 */
    private final java.util.List<Runnable> mPendingWritePolls = new ArrayList<>();

    /** M13：本页尚未资源化的提示文案按当前语言选中文/英文，跟随系统语言。 */
    private boolean zhLocale() {
        return Locale.getDefault().getLanguage().toLowerCase(Locale.US).startsWith("zh");
    }

    private String chineseText(String zh, String en) {
        return zhLocale() ? zh : en;
    }

    /** M12：自定义前后缀判空只看该槽位自己的模式与文本。 */
    private boolean isCustomSlotEmpty(int slotMode, String customText) {
        if (slotMode != ClockSecondsConfig.MARK_MODE_CUSTOM) {
            return false;   // 非自定义槽位不参与判空
        }
        return customText == null || customText.isEmpty();
    }

    private final Handler ticker = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            updatePreview();
            ticker.postDelayed(this,
                    io.github.kelebao.colorosclockseconds.ClockSecondsConfig.delayToNextSecond(
                            System.currentTimeMillis()));
        }
    };
    /** 选中色块旋转亮弧 + 半弧刻度盘的高频刷新（~50ms）。 */
    private final Runnable breathTick = new Runnable() {
        @Override
        public void run() {
            long now = System.currentTimeMillis();
            if (mGradBreath != null) {
                // 渐变端点色点：外圈亮弧绕圈（「旋转亮弧」方案，vc224 换掉看不清的散光呼吸）。
                mGradBreath.setPhase((now % BreathSwatchDrawable.RIPPLE_PERIOD_MS)
                        / (float) BreathSwatchDrawable.RIPPLE_PERIOD_MS);
            }
            // 预览卡滚出屏幕时跳过弧的高频刷新（省电/省 CPU）；色块光晕照常（它可能在视口内）。
            if (mArcTicks != null
                    && (mPreviewCard == null || mPreviewCard.getGlobalVisibleRect(mTmpVisible))) {
                mArcTicks.setRotation((now % 35_000L) / 35_000f * 360f);
                // 呼吸灯：6s 余弦呼吸（独立于色块 3s）+ 30s 色板流转/发光中心漂移
                double bp = (now % 6_000L) / 6_000.0;
                mArcTicks.setBreath((float) ((1 - Math.cos(bp * 2 * Math.PI)) / 2));
                mArcTicks.setDrift((now % 30_000L) / 30_000f);
            }
            ticker.postDelayed(this, 50L);
        }
    };

    /** 点击预览时钟后显示提示，3 秒后自动收起。 */
    private final Runnable hideHint = () -> {
        if (previewHintView != null) {
            previewHintView.setVisibility(View.INVISIBLE);
        }
    };

    private void showPreviewHint() {
        if (previewHintView == null) {
            return;
        }
        ticker.removeCallbacks(hideHint);
        previewHintView.setVisibility(View.VISIBLE);
        ticker.postDelayed(hideHint, 3000L);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        // 页面自带大标题，隐藏系统 ActionBar 避免标题重复。
        requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        setTitle(R.string.settings_title);
        setContentView(buildContentView());
        initPressSound();
        mPressTilt.setOnPressDownListener(this::playPressSound);
        applyStatusBarAppearance();
        refreshStatus();
        maybeShowIntro();
        maybeShowApi102Notice();
        maybeAutoCheckUpdate();
    }

    /**
     * 回到前台：刷新状态并（重新）注册 SystemUI 回传用的三个接收器。
     *
     * <p>{@code UnspecifiedRegisterReceiverFlag}：API &lt; 33 没有带 flags 的
     * registerReceiver 重载，下面三个接收器均已按版本显式分流（&gt;=33 走
     * RECEIVER_EXPORTED，&lt;33 走旧 2 参重载、旧系统默认导出），属预期写法。</p>
     */
    @android.annotation.SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
        refreshConfigCache();
        reconcileBatteryTestSession();
        // vc770：桌面组件只在 modern api102 诊断版存在；其它包不启动组件服务。
        if (hasWidgetUi()) {
            // vc391：已有桌面组件时，回到设置页即恢复秒刷新（升级/重启后系统不一定再发 onUpdate）。
            io.github.kelebao.colorosclockseconds.widget.DesktopClockWidgetProvider.sync(this);
            refreshDesktopWidgetAddButton();
        }
        // U-20261115⑭：首页跟随系统深浅色模式决定编辑哪一组键（mLightMode 原本从未赋值恒 false，
        // 浅色系统下改色全写常规键；若浅色调色板已启用，状态栏显示浅色组 → 改色“看不到”）。
        mLightMode = ClockSecondsConfig.isSystemLightMode(getContentResolver(),
                (getResources().getConfiguration().uiMode
                        & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                        != android.content.res.Configuration.UI_MODE_NIGHT_YES);
        // U-20261115⑨：返回本页时让页签跟随配置实际状态（在高级页改了单色/渐变，回来页签要同步，
        // 否则停在渐变页但页签还亮在单色 —— 页签即开关语义下两者必须一致）。
        if (mTabDigit != null && mCfgGradientOn != mGradPage) {
            selectDigitPage(mCfgGradientOn);
        }
        registerConfigObserver();
        ticker.removeCallbacks(tick);
        ticker.post(tick);
        ticker.removeCallbacks(breathTick);
        ticker.post(breathTick);
        // 返回前台时重新读取 SystemUI 检测到的候选时钟清单（此时 SystemUI 多半已发布最新列表）。
        if (mClockTestList != null) {
            refreshClockTestList();
        }
        // 诊断结果回传广播：由 SystemUI（不同 UID，且未被我们的签名证书签名）发出。
        // 必须用 RECEIVER_EXPORTED 才能跨 UID 送达（RECEIVER_NOT_EXPORTED 在 API33+ 会丢弃其它 App 的广播）；
        // 但不能要求 CONFIG_PERMISSION——SystemUI 是 OEM 签名，并不持有我们模块的 signature 权限，
        // 要求该权限反而会把 PONG/诊断回传全部丢弃。广播已用 setPackage(本应用) 定向，第三方无法截获，无需权限。
        // 前台注册，离开注销。
        if (BuildConfig.ENABLE_DIAGNOSTICS) {
        try {
            IntentFilter f = new IntentFilter(ClockSecondsConfig.ACTION_DIAG_RESULT);
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                registerReceiver(mDiagReceiver, f, null,
                        null, Context.RECEIVER_EXPORTED);
            } else {
                // API<33 无 RECEIVER_EXPORTED/权限 overload（已被移除），且旧系统 receiver 默认导出，
                // SystemUI 的定向广播可正常送达。
                registerReceiver(mDiagReceiver, f);
            }
        } catch (Throwable ignored) {
            // 注册失败不影响其它功能
        }
        }
        // vc363：时钟探测（测试）回传接收器只留在测试包。
        if (BuildConfig.ENABLE_DIAGNOSTICS) {
            try {
                IntentFilter rf = new IntentFilter(ClockSecondsConfig.ACTION_REFRESH_CLOCK_LIST_RESULT);
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    registerReceiver(mRefreshReceiver, rf, null,
                            null, Context.RECEIVER_EXPORTED);
                } else {
                    registerReceiver(mRefreshReceiver, rf);
                }
            } catch (Throwable ignored) {
                // 注册失败不影响其它功能
            }
        }
        // 激活检测：注册 PONG 接收器（同上，跨 UID 用 EXPORTED，不要求签名权限）并触发一次探测。
        try {
            IntentFilter pf = new IntentFilter(ClockSecondsConfig.ACTION_PONG_MODULE);
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                registerReceiver(mPingReceiver, pf, null,
                        null, Context.RECEIVER_EXPORTED);
            } else {
                // API<33 无 RECEIVER_EXPORTED/权限 overload；旧系统 receiver 默认导出，定向广播可送达。
                registerReceiver(mPingReceiver, pf);
            }
        } catch (Throwable ignored) {
            // 注册失败不影响其它功能
        }
        pingModule();
    }

    /** 读取一次模块配置进缓存（供预览每秒刷新时免 binder 直读）。 */
    private void refreshConfigCache() {
        mCfgSeconds = ClockSecondsConfig.isEnabled(getContentResolver());
        mCfgHourColorOn = ClockSecondsConfig.isHourColorEnabled(getContentResolver());
        mCfgHourColor = ClockSecondsConfig.getHourColor(getContentResolver());
        mCfgDigitColors = ClockSecondsConfig.getDigitColors(getContentResolver());
        mAdaptiveColor = ClockSecondsConfig.isAdaptiveColorEnabled(getContentResolver());
        reloadLightCaches();
        mCfgGradientOn = ClockSecondsConfig.isGradientEnabled(getContentResolver());
        mCfgGradStart = ClockSecondsConfig.getGradientStartColor(getContentResolver());
        mCfgGradEnd = ClockSecondsConfig.getGradientEndColor(getContentResolver());
        mCfgGradientDir = ClockSecondsConfig.getGradientDirection(getContentResolver());
        mCfgMarkOn = ClockSecondsConfig.isMarkEnabled(getContentResolver());
        mCfgMarkMode = ClockSecondsConfig.getMarkMode(getContentResolver());
        mCfgMarkPrefixMode = ClockSecondsConfig.getMarkPrefixMode(getContentResolver());
        mCfgMarkSuffixMode = ClockSecondsConfig.getMarkSuffixMode(getContentResolver());
        mCfgMarkPeriods = ClockSecondsConfig.getMarkPeriodsCsv(getContentResolver());
        pushToastText();
        if (mDigitGrid != null) {
            // 回到前台 / 状态栏改了颜色：同步色块选中环与摘要行。
            refreshDigitSwatches();
        }
    }

    /** 把「任务进行中」提示文案推给 SystemUI 模块：模块进程里拿不到本应用的资源，只能由我们按当前语言推过去。 */
    private void pushToastText() {
        try {
            Intent it = new Intent(ClockSecondsConfig.ACTION_SET_TOAST_TEXT)
                    .setPackage(ClockSecondsConfig.SYSTEM_UI_PACKAGE)
                    .putExtra(ClockSecondsConfig.EXTRA_TOAST_TEXT,
                            getString(R.string.task_toast_running));
            sendBroadcast(it);
        } catch (Throwable ignored) {
            // 推不过去时模块会退回内置中文文案，不影响功能
        }
    }

    /** 观察 Settings.Secure 变化（含状态栏点击/磁贴/其它进程代写），变化即刷新缓存并更新预览。 */
    private void registerConfigObserver() {
        if (mObserverOk) {
            return;
        }
        try {
            getContentResolver().registerContentObserver(
                    Settings.Secure.CONTENT_URI, true, mCfgObserver);
            mObserverOk = true;
        } catch (Exception ignored) {
            // 个别 ROM 可能限制；保持 mObserverOk=false，updatePreview 会退回每秒直读。
        }
    }

    private void unregisterConfigObserver() {
        if (!mObserverOk) {
            return;
        }
        mObserverOk = false;
        try {
            getContentResolver().unregisterContentObserver(mCfgObserver);
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        ticker.removeCallbacks(tick);
        ticker.removeCallbacks(breathTick);
        ticker.removeCallbacks(hideHint);
        mBatteryTestHandler.removeCallbacks(mBatteryTestTick);
        mMarkCustomHandler.removeCallbacks(mMarkCustomCommit);
        mMarkSizeHandler.removeCallbacks(mMarkSizeCommit);
        unregisterConfigObserver();
        // vc652: 诊断接收器跨 pause 保留到 onDestroy，锁屏后仍能收到 SystemUI 回传结果。
        // 原实现 onPause 即注销，点诊断后锁屏会丢结果，8 秒后误显示“诊断超时”。
        if (BuildConfig.ENABLE_DIAGNOSTICS) {
            try {
                unregisterReceiver(mRefreshReceiver);
            } catch (Throwable ignored) {
                // 未注册或已注销，忽略
            }
        }
        mPingHandler.removeCallbacks(mPingTimeout);
        mPingHandler.removeCallbacks(mPingRetryRunnable);
        try {
            unregisterReceiver(mPingReceiver);
        } catch (Throwable ignored) {
            // 未注册或已注销，忽略
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        // 全卡片按压倾斜：统一在此驱动（dispatchTouchEvent 是触摸分发最上游，
        // 无论落在哪张卡的哪个子 View、是否被消费，UP/CANCEL 必然能收到 → 不会「压下去弹不回」）。
        mPressTilt.onTouch(ev);
        return super.dispatchTouchEvent(ev);   // 继续正常分发 → 按钮 onClick、页面滚动不受影响
    }

    private void applyStatusBarAppearance() {
        View decor = getWindow().getDecorView();
        int flags = decor.getSystemUiVisibility();
        if (night) {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        } else {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        }
        decor.setSystemUiVisibility(flags);
    }

    // ==================================================================
    // 页面骨架
    // ==================================================================

    /** 展开态的目标字距（em）：先按这个间隙解字号，剩余宽度再全部补给间隙（铺满整卡）。 */
    private static final float EXPAND_GAP_EM = 0.22f;
    /** 预览卡底板（可斜切下沿）。 */
    private SlantCardDrawable mSlantCard;
    /** 展开态预览区上内边距（dp）：数字整体下移，腾出空间让水滴从上沿外落进来。 */

    /** 展开态实测出的字号（px）与字距（em），由 computeExpandedMetrics() 计算。 */
    private float mExpandedSizePx;
    private float mExpandedSpacingEm = EXPAND_GAP_EM;
    /** 布局变化平滑时长。 */
    private static final long LAYOUT_ANIM_MS = 240L;

    /**
     * 展开/收起时让卡片位置平滑过渡：ChangeBounds 只负责「谁去哪儿」，
     * 预览卡自身的尺寸由字号动画逐帧撑开，所以把它排除，避免两套动画打架。
     */
    private void beginSmoothLayout() {
        if (mColumn == null) {
            return;
        }
        android.transition.ChangeBounds cb = new android.transition.ChangeBounds();
        cb.setDuration(LAYOUT_ANIM_MS);
        cb.setInterpolator(new android.view.animation.DecelerateInterpolator());
        if (mPreviewCard != null) {
            cb.excludeTarget(mPreviewCard, true);
        }
        android.transition.TransitionManager.beginDelayedTransition(mColumn, cb);
    }

    private ScrollView buildContentView() {
        ScrollView scroll = new ScrollView(this);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{night ? DARK_BG_TOP : LIGHT_BG_TOP,
                        night ? DARK_BG_BOTTOM : LIGHT_BG_BOTTOM});
        scroll.setBackground(bg);
        scroll.setFillViewport(true);
        // targetSdk 35 起系统强制边到边：内容会画到状态栏/导航栏下面，这里按系统栏高度留白，
        // 并保留裁剪（clipToPadding 默认 true），滚动时内容不会钻到状态栏图标下面。
        //
        // 但并非所有机器都真的边到边：Android 15 以下（或厂商关闭了强制边到边）时，窗口本身
        // 已经从状态栏下方开始，系统仍然会把「状态栏高度」当 inset 发下来 —— 再叠加一次就会
        // 在状态栏下面多出一条和状态栏一样高的空白带（用户反馈的「上面一块空白」）。
        // 这里用「根视图在屏幕上的 y 偏移」和「根视图高度 vs 整屏高度」两个信号判断窗口有没有画到
        // 状态栏下面，只有真的边到边才留白。
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            int top;
            int bottom;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                        android.view.WindowInsets.Type.systemBars());
                top = bars.top;
                bottom = bars.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            final android.view.View rootView = v.getRootView();
            final int rootH = rootView.getHeight();
            int screenH = 0;
            try {
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    android.view.WindowManager wm = getSystemService(android.view.WindowManager.class);
                    if (wm != null) {
                        screenH = wm.getMaximumWindowMetrics().getBounds().height();
                    }
                }
                if (screenH <= 0) {
                    android.util.DisplayMetrics rdm = new android.util.DisplayMetrics();
                    getWindowManager().getDefaultDisplay().getRealMetrics(rdm);
                    screenH = rdm.heightPixels;
                }
            } catch (Throwable ignored) {
                screenH = 0;
            }
            // 两个独立信号，任一命中就说明「窗口已经落在系统栏下方」：
            //   ① 根视图在屏幕上的 y 偏移 > 0（窗口被系统下移了）；
            //   ② 根视图高度明显小于整屏高度（窗口比屏幕矮一截）。
            int decorY = 0;
            try {
                int[] loc = new int[2];
                rootView.getLocationOnScreen(loc);
                decorY = loc[1];
            } catch (Throwable ignored) {
                decorY = 0;
            }
            final boolean belowSystemBars =
                    decorY > dp(8)
                            || (rootH > 0 && screenH > 0 && rootH < screenH - dp(8));
            if (belowSystemBars) {
                top = 0;
                bottom = 0;
            }
            if (BuildConfig.DEBUG) {
                appendInsetLog("insets rootH=" + rootH + " screenH=" + screenH + " decorY=" + decorY
                        + " below=" + belowSystemBars + " padT=" + top + " padB=" + bottom);
            }
            v.setPadding(0, top, 0, bottom);
            return insets;
        });

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(18), dp(18), dp(28));
        // 标题的粉尘炸开时会飞出 root 的 padding 区，这里别裁它。
        root.setClipChildren(false);
        root.setClipToPadding(false);
        mColumn = root;
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        buildHeader(root);
        // 双版本共存提醒放在最顶部：两份同时 hook 时任何设置都不可信。
        buildDualInstallCard(root);

        buildActivationCard(root);
        buildPreviewCard(root);
        buildStatsRow(root);
        buildColorCard(root);
        buildDisplayCard(root);
        // vc363：时钟探测（测试）卡只留在测试包；正式包不显示、不注册相关广播。
        // vc550 已删除用户可见的「自动检测 / 时间识别名」设置卡；内置时钟识别仍在。
        // 测试包只保留时钟探测卡，正式包不显示。
        if (BuildConfig.ENABLE_DIAGNOSTICS) {
            buildClockTestCard(root);
            buildDiagnosticCard(root);
            buildBatteryTestCard(root);
        }
        buildUpdateCard(root);
        buildAboutCard(root);
        buildPrimaryButton(root);
        buildFooter(root);
        return scroll;
    }

    private void buildHeader(LinearLayout root) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), 0, dp(4), dp(16));
        row.setClipChildren(false);
        row.setClipToPadding(false);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // 标题用「文字由粉尘点阵聚拢成形」的效果（移植自 D:\MyApp\TextDust）：
        // 进入设置页时从随机散点聚成字，点一下会炸开再聚回来；拖动不会抢走页面滚动。
        mDustTitle = new DustTitleView(this, getString(R.string.settings_title), text(),
                24f * getResources().getDisplayMetrics().scaledDensity);
        // 宽度必须给满一行：粉尘炸开后是飞在画布上的，画布只有文字那么宽的话就被「框」住了。
        // 位置靠 DustTitleView 内部横向左对齐（ox = padL）来保证，不靠 WRAP_CONTENT。
        texts.addView(mDustTitle, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // 粉尘要飞出自己那一小块画布，得把上面几层的裁剪关掉（默认 clipChildren=true 会切边）。
        texts.setClipChildren(false);
        texts.setClipToPadding(false);
        row.addView(texts);

        chipView = new TextView(this);
        chipView.setTextSize(12f);
        chipView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        chipView.setPadding(dp(12), dp(6), dp(12), dp(6));
        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setCornerRadius(dp(999));
        chipBg.setColor(night ? 0xFF3A2F5C : 0xFFE7DFFF);
        chipView.setBackground(chipBg);
        chipView.setTextColor(accent());
        row.addView(chipView);
        root.addView(row);
    }

    private void buildPreviewCard(LinearLayout root) {
        LinearLayout card = card();
        mPreviewCard = card;
        // 卡片这一层也必须关掉裁剪：光晕 View 用负 margin 伸出 previewPlate，
        // 一旦这一层还按 padding 裁剪，光晕就会被切出一条垂直硬边
        // （真机实测硬边正好落在 padding 左沿 x=126，vc131~vc137 反复复现）。
        card.setClipChildren(false);
        card.setClipToPadding(false);
        // 顶部留白收小；底部留小缝，让网络时间行贴近卡片最下方。
        card.setPadding(dp(18), dp(2), dp(18), dp(6));
        // 底部叠「长弧刻度」（只有刻度、无弧线），把网络时间/提示两行圈在弧中间。
        ArcTickDrawable arc = new ArcTickDrawable(night);
        mArcTicks = arc;
        // 底板用可斜切的版本：取色时下沿两个角被削出 20 度斜面。
        mSlantCard = new SlantCardDrawable(night ? DARK_CARD : LIGHT_CARD, dp(24));
        mSlantCutPx = 0f;
        // card() 已 mPressTilt.register（卡片背景不变、另叠了按压高光前景层）；这里只把刻度弧叠上去。
        card.setBackground(new LayerDrawable(new Drawable[]{mSlantCard, arc}));

        // 提示（在预览时间上方；点击预览后才出现，3 秒后自动收起）。
        previewHintView = new TextView(this);
        previewHintView.setText(R.string.settings_preview_hint);
        previewHintView.setTextSize(10f);
        previewHintView.setTextColor(text3());
        previewHintView.setGravity(Gravity.CENTER_HORIZONTAL);
        previewHintView.setPadding(0, 0, 0, dp(1));
        // 常驻占位（INVISIBLE）：显示提示时不再撑高卡片。
        previewHintView.setVisibility(View.INVISIBLE);
        card.addView(previewHintView);

        // 预览时间容器（仅承载文字）。
        previewPlate = new FrameLayout(this);
        // 左右几乎不留边：展开时整行要铺到卡片边缘，数字才能「向左右顶开 + 变大」。
        // 用户要求「预览时间整体上升一些」：上面紧贴、下面多留，字位整体上提。
        previewPlate.setPadding(dp(2), dp(0), dp(2), dp(26));
        // 折叠态预览卡自然高度必须在「首次展开前」就快照下来，且之后绝不被展开动画污染。
        // 之前每次展开都在 expandDigits 里重取 getHeight()，而那时卡片可能已被上一次动画撑高，
        // 导致展开后卡片比折叠时高一大截、长弧被拉长/上移（用户反复投诉「两态长弧位置不一致」）。
        card.post(() -> {
            if (!mDigitsExpanded && mCardHFold <= 0) {
                mCardHFold = card.getHeight();
                if (previewPlate != null) {
                    mPlateFoldH = previewPlate.getHeight();
                }
                if (BuildConfig.DEBUG) {
                    android.util.Log.d("CS-ARC", "SNAPSHOT foldH=" + mCardHFold + " plateH=" + mPlateFoldH);
                }
            }
        });
        // 首帧「预览卡与下方两张卡之间看起来无缝」的根因：卡片尺寸在本帧内变化时，
        // 作为背景的 LayerDrawable(弧) 有时没跟着重算 bounds，弧沿用旧尺寸画到卡外。
        // 挂一个 layout 变化监听：卡片每次尺寸变化都让背景重设 bounds 并重绘，保证弧始终贴合卡片。
        card.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol || b - t != ob - ot) {
                final Drawable bg = v.getBackground();
                if (bg != null) {
                    bg.setBounds(v.getPaddingLeft(), v.getPaddingTop(),
                            (r - l) - v.getPaddingRight(), (b - t) - v.getPaddingBottom());
                    bg.invalidateSelf();
                }
            }
        });

        // 选中那位的呼吸光晕：先加 = 画在文字下层；默认隐藏，展开取色时才点亮。
        // previewPlate 关掉裁剪，光晕才能糊出字形边界（否则被自己/父容器切成方块）。
        previewPlate.setClipChildren(false);
        // 关键：ViewGroup 默认 clipToPadding=true，即使关了 clipChildren，
        // 子 View 的绘制仍会被裁到 padding 内 —— 光晕就会被切出一个带直角的方框
        // （vc131~vc136 反复复现的根因，左边界正好等于 plate 的 padding 左沿）。
        previewPlate.setClipToPadding(false);
        mGlowView = new View(this);
        mGlowView.setLayoutParams(new FrameLayout.LayoutParams(0, 0));
        mGlowView.setVisibility(View.GONE);
        mGlowView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        // 光晕走 BlurMaskFilter + drawText（vc103 的形态）：硬件加速下 drawText 上的
        // MaskFilter 是被完整支持的，直接画即可，开硬件层反而多一次离屏拷贝。
        mGlowView.setLayerType(View.LAYER_TYPE_NONE, null);
        mGlowView.setClipToOutline(false);
        mGlowView.setOutlineProvider(null);
        mGlowDrawable = new DigitGlowDrawable();
        mGlowView.setBackground(mGlowDrawable);
        previewPlate.addView(mGlowView);

        // 选中数字下面那根短色线：先加 = 画在文字下层；默认隐藏，展开取色时才出现。
        mMarkView = new View(this);
        mMarkView.setLayoutParams(new FrameLayout.LayoutParams(0, 0));
        mMarkView.setVisibility(View.GONE);
        mMarkView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        previewPlate.addView(mMarkView);

        previewView = new SettingsPreviewClock(this);
        previewView.setTextSize(44f);
        // 数字用「中粗 + 假粗」两层叠出更敦实的笔画：sans-serif-medium 在展开成 6 位大字时
        // 笔画偏细、跟状态栏那组粗数字对不上（用户要求「散开的 6 个数字变粗点」）。
        // 假粗（FakeBold）是在字形上再描一道边，比直接换 Typeface.BOLD 更可控——
        // 后者会把数字换成另一套字形（数字宽度、字距都会变，等宽 tnum 也会被破坏）。
        previewView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        previewView.getPaint().setFakeBoldText(true);
        // 等宽数字：否则「1」比别的数字窄，秒数一跳整行就左右抖，下划线和发光会跟着抖。
        previewView.setFontFeatureSettings(ClockSecondsConfig.fontFeaturesForMode(
                ClockSecondsConfig.getFontFeatureMode(getContentResolver()), null));
        previewView.setTextColor(text());
        previewView.setGravity(Gravity.CENTER_HORIZONTAL);
        // 真机调参：整组数字向上移 10dp（数字整体 -10dp）。
        previewView.setTranslationY(dp(-10));
        // 永远单行：展开动画中途字号和字距同时变，总有一两帧比可用宽度略宽，
        // 一旦换行预览卡会瞬间高出一整行、下面的卡片先被顶下去再弹回来（用户看到「往上跳」）。
        // 换成单行后宁可这两帧被裁掉几个像素，也不让卡片高度变。
        previewView.setSingleLine(true);
        // 点一下展开成逐位取色；展开后再点就选中被点的那一位数字。
        previewView.setOnClickListener(v -> {
            // 渐变页不允许展开：渐变是整串一个色带，没有「逐位」可编辑的对象。
            if (mGradPage) {
                return;
            }
            if (!mDigitsExpanded) {
                expandDigits();
            }
        });
        previewView.setOnTouchListener((v, ev) -> {
            if (mGradPage) {
                return false;   // 渐变页点预览不展开（也不吃事件）
            }
            if (ev.getActionMasked() == MotionEvent.ACTION_UP) {
                if (!mDigitsExpanded) {
                    expandDigits();
                } else {
                    pickDigitAt(ev.getX(), ev.getY());
                }
            }
            return false;   // 不吃事件：点击/长按/无障碍仍按原样传递
        });
        previewView.setClickable(true);   // 无障碍：让 TalkBack 识别为可点击项
        // 展开态下宽度一旦变化（首次 layout、旋转、卡片重建）就按新宽度重算字号字距：
        // 否则会沿用「宽度还没量好」时的旧值，整行比可用宽度宽一点就换行了。
        previewView.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (!mDigitsExpanded || (r - l) == (or - ol)) {
                return;
            }
            computeExpandedMetrics();
            previewView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, mExpandedSizePx);
            previewView.setLetterSpacing(mExpandedSpacingEm);
            previewView.post(this::fitExpandedText);
        });
        // 数字在预览区内垂直居中：这样字号放大/缩小只改变字形本身，不改变它在固定高度 plate 里的重心。
        final FrameLayout.LayoutParams pvLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pvLp.gravity = Gravity.CENTER_VERTICAL;
        previewPlate.addView(previewView, pvLp);

        card.addView(previewPlate);

        // 「网络时间」行 + 关闭圆钮共用一格：展开取色时网络时间隐藏、X 正好落在它的位置上
        // （用户指定）。两者叠在同一个 FrameLayout 里，行高由网络时间决定，X 不会额外撑高卡片，
        // 所以展开/收起时下面的卡片一动不动。
        FrameLayout netSlot = new FrameLayout(this);
        // X 会用 translationY 往上挪到数字与弧顶之间的空带里，超出这一格的部分不能被裁掉。
        netSlot.setClipChildren(false);

        // 网络时间对比：点一下重新获取（HTTP Date 头，按 RTT 折半校正）。
        LinearLayout netRow = new LinearLayout(this);
        netRow.setOrientation(LinearLayout.HORIZONTAL);
        netRow.setGravity(Gravity.CENTER);
        // 用户要求「整体时间上移」：上内边距从原 26dp 收到 14dp，网络时间行整体上移约 12dp（不是只动选中数字）。
        netRow.setPadding(0, dp(19), 0, 0);

        netTimeView = new TextView(this);
        netTimeView.setTextSize(12f);
        netTimeView.setTextColor(text2());
        netTimeView.setOnClickListener(v -> fetchNetworkTime());
        netTimeView.setClickable(true);   // 无障碍
        // 【跨分辨率防溢出 vc182】网络时间文字以前是 WRAP_CONTENT，高密度(density≥720)时
        // 「网络时间 xx:xx:xx（本地 Ns）」比卡片还宽，LinearLayout(CENTER) 会把它挤出左边界、
        // 同时把右侧「同步」按钮压成半个字。改为 weight=1 可伸缩 + 单行 + 超宽省略号，
        // 「同步」按钮固定 wrap_content 永不被压。
        netTimeView.setSingleLine(true);
        netTimeView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        // 【vc184】不用 weight=1：weight 会把「网络时间」撑满整行、把「同步」推到最右贴弧上。
        // 回到原来的 WRAP_CONTENT + 整组由 netRow(Gravity.CENTER) 居中，同步紧跟文字之后。
        // 防高密度溢出改用 maxWidth：超宽时在自身框内省略号截断，但不再改变整组居中位置。
        LinearLayout.LayoutParams netLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        netLp.gravity = Gravity.CENTER_VERTICAL;
        netTimeView.setLayoutParams(netLp);
        netRow.addView(netTimeView);

        // 与网络时间有明显误差时才出现「同步」按钮。
        syncView = new TextView(this);
        syncView.setText(R.string.settings_sync_time);
        syncView.setTextSize(11f);
        syncView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        syncView.setTextColor(accent());
        syncView.setPadding(dp(10), dp(3), dp(10), dp(3));
        GradientDrawable syncBg = new GradientDrawable();
        syncBg.setCornerRadius(dp(999));
        syncBg.setColor(night ? 0xFF3A2F5C : 0xFFE7DFFF);
        syncView.setBackground(syncBg);
        LinearLayout.LayoutParams syncLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        syncLp.leftMargin = dp(8);
        syncView.setLayoutParams(syncLp);
        syncView.setOnClickListener(v -> syncNetworkTime());
        syncView.setClickable(true);   // 无障碍
        netRow.addView(syncView);
        mNetRow = netRow;
        // 【vc184】防高密度溢出：netRow 布局后，把「网络时间」文字的最大宽度限制为
        // 行宽 − 同步按钮宽 − 间距，超宽则省略号截断；整组仍由 Gravity.CENTER 居中，
        // 同步紧跟文字，不再被 weight 推到最右贴弧上。
        netRow.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l <= 0 || netTimeView == null || syncView == null) return;
            int avail = r - l - netRow.getPaddingLeft() - netRow.getPaddingRight();
            int syncW = syncView.getWidth();
            int margin = dp(8) + dp(4);
            int maxW = avail - syncW - margin;
            if (maxW > 0 && netTimeView.getMaxWidth() != maxW) {
                netTimeView.setMaxWidth(maxW);
                netTimeView.requestLayout();
            }
        });
        netSlot.addView(netRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        card.addView(netSlot);

        // 展开取色时才出现的「关闭」圆钮（X）。挂在卡片最后 = 画在最上层；
        // 负的 bottomMargin 让它在纵向不占高度，实际位置由 positionMark() 按选中位墨迹算出来。
        mDigitDoneView = new CloseCrossView(this, accent(), 0xFFFFFFFF);
        // X 放进 previewPlate（和数字/下划线/光晕同一坐标系），不再挂在 card 上：
        // 挂 card 时会因为 LayerDrawable 背景 + 负 bottomMargin 被排到内容区之外、被裁掉不显示。
        // 【X 点击修复 vc181】X 必须能伸出 previewPlate（只数字那一行高）落到网络时间行上方。
        // 视觉上靠 previewPlate.setClipChildren(false) 已经能画出去，但 Android 的触摸命中测试
        // 仍按子 View 的父容器边界裁剪：超出 previewPlate 的部分收不到点击 → 用户「X 按不了」。
        // 解法：给 X 设 TouchDelegate，把 previewPlate 内 X 所在矩形区域的触摸转交给 X（不受父边界限制）。
        // 定位仍由 positionMark() 每帧写 LayoutParams，所以 TouchDelegate 的 rect 在 positionMark 里更新。
        FrameLayout.LayoutParams doneLp =
                new FrameLayout.LayoutParams(dp(26), dp(26));
        doneLp.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
        mDigitDoneView.setLayoutParams(doneLp);
        mDigitDoneView.setVisibility(View.GONE);
        mDigitDoneView.setContentDescription(getString(R.string.settings_digit_done));
        mDigitDoneView.setOnClickListener(v -> collapseDigits());
        // 抬高 X 的触摸优先级，避免被下方（网络时间行）先吃掉。
        mDigitDoneView.setElevation(dp(8));
        previewPlate.addView(mDigitDoneView);

        // 预览卡与下方两张卡之间的间隙：必须在此处（真正 addView 的地方）给 bottomMargin。
        // 之前只在 expand/collapse 里 setPreviewGap() 设置，冷启动首次进设置页时两方法都没跑过 → 贴死。
        final LinearLayout.LayoutParams previewLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        previewLp.bottomMargin = dp(12);
        root.addView(card, previewLp);
        updatePreview();
        fetchNetworkTime();
    }







    /** 初始化按压音 SoundPool（自带 press_click.wav，独立于系统「触摸音」开关）。 */
    private void initPressSound() {
        mPressPool = new SoundPool.Builder()
                .setMaxStreams(2)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                .build();
        mPressPool.setOnLoadCompleteListener((pool, sampleId, status) -> {
            if (status == 0 && sampleId == mPressSoundId) {
                mPressSoundReady = true;
            }
        });
        mPressSoundId = mPressPool.load(this, R.raw.press_click, 1);
    }

    /** 播放按压音：音量 0.55 的短促「嗒」。 */
    private void playPressSound() {
        if (mPressPool != null && mPressSoundReady && mPressSoundId != 0) {
            mPressPool.play(mPressSoundId, 0.55f, 0.55f, 0, 0, 1f);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        cancelPendingWritePolls();
        cancelRefreshCallbacks();
        mBatteryTestHandler.removeCallbacks(mBatteryTestTick);
        if (mUpdateCheckHandle != null) {
            mUpdateCheckHandle.cancel();
            mUpdateCheckHandle = null;
        }
        mPingHandler.removeCallbacks(mDiagSendRunnable);
        try {
            unregisterReceiver(mDiagReceiver);
        } catch (Throwable ignored) {
            // 未注册或已注销，忽略
        }
        if (mPressPool != null) {
            mPressPool.release();
            mPressPool = null;
            mPressSoundReady = false;
        }
    }

    /** 两张并排小卡：切换手势 / 小时颜色。 */
    private void buildStatsRow(LinearLayout root) {
        // 并排等高行：自定义 EqualHeightRow 双遍测量，把两张卡统一按最高的一张定高，保证下端对称。
        // （AOSP 的 setMeasureWithLargestChildEnabled 只对 height=0+weight 的子 View 生效，普通 wrap_content 卡无效）
        EqualHeightRow row = new EqualHeightRow(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.bottomMargin = dp(12);
        row.setLayoutParams(rowLp);
        // 注意：预览卡与下方两张卡之间的空隙由 setPreviewGap() 控制（preview 卡 bottomMargin），此处是 stats->颜色卡。

        LinearLayout gestureCard = statCard();
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.rightMargin = dp(6);
        gestureCard.setLayoutParams(lp1);
        TextView gestureLabel = statLabel(R.string.settings_gesture_title);
        gestureCard.addView(gestureLabel);
        TextView gestureValue = new TextView(this);
        gestureValue.setText(gestureNameRes(
                ClockSecondsConfig.getGesture(getContentResolver())));
        gestureValue.setTextSize(19f);
        gestureValue.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        gestureValue.setTextColor(text());
        gestureValue.setPadding(0, dp(6), 0, 0);
        // 值行占满剩余高度并贴底：与右卡的值行底部对齐；长文案最多两行+省略号，不会撑宽卡片。
        gestureValue.setGravity(Gravity.BOTTOM | Gravity.START);
        gestureValue.setMaxLines(2);
        gestureValue.setEllipsize(TextUtils.TruncateAt.END);
        gestureValue.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        gestureCard.addView(gestureValue);
        gestureCard.setOnClickListener(v -> showGestureDialog(gestureValue));
        row.addView(gestureCard);

        LinearLayout taskCard = statCard();
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp2.leftMargin = dp(6);
        taskCard.setLayoutParams(lp2);
        taskCard.addView(statLabel(R.string.settings_task_title));

        mTaskValueView = new TextView(this);
        mTaskValueView.setTextSize(16f);
        mTaskValueView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        mTaskValueView.setTextColor(text());
        // 贴底：与左卡的值行底部对齐；长文案省略显示，不撑宽卡片。
        mTaskValueView.setGravity(Gravity.BOTTOM | Gravity.START);
        mTaskValueView.setPadding(0, dp(8), 0, 0);
        mTaskValueView.setMaxLines(1);
        mTaskValueView.setEllipsize(TextUtils.TruncateAt.END);
        mTaskValueView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        taskCard.addView(mTaskValueView);
        // 记下按下的屏幕坐标：任务弹窗要从这个点圆形展开铺满卡片。
        taskCard.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                int[] loc = new int[2];
                v.getLocationOnScreen(loc);
                mTaskTapX = loc[0] + (int) e.getX();
                mTaskTapY = loc[1] + (int) e.getY();
            }
            return false;
        });
        taskCard.setOnClickListener(v -> showTaskDialog());
        row.addView(taskCard);

        mStatsRow = row;
        root.addView(row);
        refreshTaskSummary();
    }

    /**
     * 数字颜色卡：时分秒六位数字分别取色。
     *
     * <p>「取哪一位」不在卡里点，而是点上面预览卡里的数字（{@link #pickDigitAt}）；
     * 卡片只负责给「正在编辑的那一位」换颜色：预设 10 色、调色盘、跟随系统。
     * 布局沿用原来小时颜色卡的做法（圆角卡 + 右下同心弧 + 5 列色块网格 + 胶囊按钮）。</p>
     */
    private void buildColorCard(LinearLayout root) {
        // 卡片在 setContentView 阶段构建，早于 onResume 的 refreshConfigCache，
        // 因此这里先直读一次配置，否则色块与摘要会停在默认值（全 0 / 关闭态）。
        mCfgHourColorOn = ClockSecondsConfig.isHourColorEnabled(getContentResolver());
        mCfgHourColor = ClockSecondsConfig.getHourColor(getContentResolver());
        mCfgDigitColors = ClockSecondsConfig.getDigitColors(getContentResolver());
        // 明暗自适应（t4 起常驻开启、开关已移除）：_light 副键缓存要在构建卡片前读好，
        // 晚读会让色块与摘要停在常规键（暗色）的值上。
        mAdaptiveColor = ClockSecondsConfig.isAdaptiveColorEnabled(getContentResolver());
        reloadLightCaches();
        mCfgGradientOn = ClockSecondsConfig.isGradientEnabled(getContentResolver());
        mCfgGradStart = ClockSecondsConfig.getGradientStartColor(getContentResolver());
        mCfgGradEnd = ClockSecondsConfig.getGradientEndColor(getContentResolver());
        mCfgGradientDir = ClockSecondsConfig.getGradientDirection(getContentResolver());

        LinearLayout card = card();

        // 右下角三条同心半弧装饰，固定浅薰衣草紫。
        CornerArcsDrawable arcs = new CornerArcsDrawable(WAVE_COLOR, dp(2));
        mCornerArcs = arcs;
        card.setBackground(new LayerDrawable(new Drawable[]{card.getBackground(), arcs}));
        mColorCard = card;

        // 标题行：标题 + NEW 徽章 + 右侧总开关（关掉后状态栏恢复系统默认样式）。
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText(R.string.settings_digit_title);
        title.setTextSize(15f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(text());
        titleRow.addView(title);

        TextView badge = new TextView(this);
        badge.setText(R.string.settings_digit_new);
        badge.setTextSize(9f);
        badge.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        badge.setTextColor(accent());
        badge.setPadding(dp(6), dp(1), dp(6), dp(1));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(999));
        badgeBg.setColor(night ? 0xFF3A2F5C : 0xFFE7DFFF);
        badge.setBackground(badgeBg);
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeLp.leftMargin = dp(6);
        badge.setLayoutParams(badgeLp);
        titleRow.addView(badge);

        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        titleRow.addView(spacer);

        mDigitSwitch = new Switch(this);
        mDigitSwitch.setChecked(ClockSecondsConfig.isHourColorEnabled(getContentResolver()));
        styleSwitch(mDigitSwitch);
        titleRow.addView(mDigitSwitch);
        card.addView(titleRow);

        // 页签：逐位颜色 / 渐变。同一张卡两个页面，预设两排色点与三条滑杆两页共用，
        // 切换页签只是换掉上半部分的「说明行 / 渐变端点行」，下半部分不动。
        card.addView(buildDigitTabs());

        mPageDigit = new LinearLayout(this);
        mPageDigit.setOrientation(LinearLayout.VERTICAL);
        card.addView(mPageDigit);

        mPageGradient = new LinearLayout(this);
        mPageGradient.setOrientation(LinearLayout.VERTICAL);
        card.addView(mPageGradient);

        TextView sub = new TextView(this);
        sub.setText(R.string.settings_digit_sum_v2);
        sub.setTextSize(11f);
        sub.setTextColor(text2());
        sub.setPadding(0, dp(4), 0, 0);
        mPageDigit.addView(sub);

        // 预设两排、每排 5 颗，铺满卡片宽度（无背景板、无角标）。
        LinearLayout presetWrap = new LinearLayout(this);
        presetWrap.setOrientation(LinearLayout.VERTICAL);
        presetWrap.setPadding(0, dp(8), 0, 0);
        for (int row = 0; row < 2; row++) {
            DigitPaletteRow rowView = new DigitPaletteRow(this);
            final int padTop = row == 0 ? dp(4) : dp(8);
            final int padBottom = dp(4);
            rowView.setPadding(0, padTop, 0, padBottom);
            // 明确行高 = 圆直径 + 上下内边距，避免圆被裁成平顶/半圆。
            rowView.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(30) + padTop + padBottom));
            for (int c = 0; c < 5; c++) {
                int idx = row * 5 + c;
                if (idx < HOUR_COLORS.length) {
                    rowView.addView(makePresetDot(HOUR_COLORS[idx]));
                }
            }
            if (row == 1) {
                // 第 10 颗 = 「跟随系统」：做成色板里的一种选择，替掉原来单独占一整行的胶囊。
                mFollowDot = makeFollowDot();
                rowView.addView(mFollowDot);
            }
            presetWrap.addView(rowView);
            if (row == 0) mDigitGrid = rowView;   // 兼容旧字段：只用于整体刷新第一排
        }
        // 记录两排容器，刷新时逐排处理
        mPresetWrap = presetWrap;
        card.addView(presetWrap);

        // 渐变页：启用开关 + 起点色 / 终点色（下面的预设与滑杆改为编辑该端点色）。
        buildGradientRows(mPageGradient);

        // 高级设置入口（t3）：拆成单色/渐变两行，分别进入对应高级页；
        // HSV 滑杆、明暗预设、渐变浅色端点都收进二级页，首页只留预设圆点。
        card.addView(dashedDivider());
        // t26⑥：首页合并为单个「高级设置」入口；单色/渐变在高级页内切换（appbar 页签）。
        card.addView(linkRow(R.string.settings_advanced_title, R.string.settings_advanced_sum,
                        v -> {
                            android.content.Intent ai = new android.content.Intent(this, AdvancedSettingsActivity.class);
                            ai.putExtra(AdvancedSettingsActivity.EXTRA_PAGE, mGradPage ? AdvancedSettingsActivity.PAGE_GRAD : AdvancedSettingsActivity.PAGE_MONO);
                            startActivity(ai);
                        }
                        ));

        root.addView(card);

        final boolean[] reverting = {false};
        mDigitSwitch.setOnCheckedChangeListener((v, checked) -> {
            if (reverting[0]) {
                return;
            }
            Intent intent = new Intent(ClockSecondsConfig.ACTION_SET_HOUR_COLOR_ENABLED)
                    .putExtra(ClockSecondsConfig.EXTRA_ENABLED, checked ? 1 : 0);
            applyConfig(ClockSecondsConfig.HOUR_COLOR_ENABLED_KEY, checked ? 1 : 0, intent, ok -> {
                if (ok) {
                    mCfgHourColorOn = checked;
                    refreshDigitSwatches();
                    updatePreview();
                } else {
                    reverting[0] = true;
                    mDigitSwitch.setChecked(!checked);
                    reverting[0] = false;
                    toastWriteFailed();
                }
            });
        });
        refreshDigitSwatches();
        // 渐变已启用时直接落在渐变页（此时逐位颜色不参与渲染），否则落在逐位页。
        selectDigitPage(mCfgGradientOn);
    }

    // ==================================================================
    // 数字颜色卡：页签（逐位颜色 / 渐变）
    // ==================================================================

    /** 两段式页签行：逐位颜色 | 渐变。预设色点与三条滑杆两页共用。 */
    private View buildDigitTabs() {
        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(10);
        track.setLayoutParams(tlp);
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setCornerRadius(dp(999));
        trackBg.setColor(night ? 0xFF2A2340 : 0xFFF1EDFB);
        track.setBackground(trackBg);
        track.setPadding(dp(3), dp(3), dp(3), dp(3));

        mTabDigit = makeTab(getString(R.string.settings_digit_tab_digit));
        mTabGradient = makeTab(getString(R.string.settings_gradient_title));
        mTabDigit.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        glp.leftMargin = dp(3);
        mTabGradient.setLayoutParams(glp);
        track.addView(mTabDigit);
        track.addView(mTabGradient);
        mTabDigit.setOnClickListener(v -> selectDigitPage(false));
        mTabGradient.setOnClickListener(v -> selectDigitPage(true));
        return track;
    }

    private TextView makeTab(String label) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(12f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(7), 0, dp(7));
        t.setClickable(true);
        return t;
    }

    /** 切换页签：渐变页把取色目标切到起点色，逐位页切回「正在编辑的那一位」。 */
    private void selectDigitPage(boolean gradient) {
        // 切页时预览卡一律回到默认（折叠）状态：渐变页不允许展开，切回单色页也重新从折叠开始。
        if (mDigitsExpanded) {
            collapseDigits();
        }
        // M9：页签不再乐观跟随点击；写入成功后才切页与高亮。
        final boolean requested = gradient;
        mGradPage = mCfgGradientOn;
        if (mCfgGradientOn != requested) {
            Intent intent = new Intent(ClockSecondsConfig.ACTION_SET_GRADIENT)
                    .putExtra(ClockSecondsConfig.EXTRA_ENABLED, requested ? 1 : 0);
            applyConfig(ClockSecondsConfig.GRADIENT_ENABLED_KEY, requested ? 1 : 0, intent, ok -> {
                if (ok) {
                    mGradPage = requested;
                } else {
                    toastWriteFailed();
                }
                if (mGradTarget < 0 && mGradPage) {
                    mGradTarget = 0;
                } else if (!mGradPage) {
                    mGradTarget = -1;
                }
                applyTabVisuals(mGradPage);
            });
        }
        applyTabVisuals(mGradPage);
    }

    /** M9：把 mGradPage 的当前状态统一落到页签高亮、页面可见性、预览与取景框。 */
    private void applyTabVisuals(boolean gradient) {
        if (mPageDigit != null) {
            mPageDigit.setVisibility(gradient ? View.GONE : View.VISIBLE);
        }
        if (mPageGradient != null) {
            mPageGradient.setVisibility(gradient ? View.VISIBLE : View.GONE);
        }
        if (mPresetWrap != null) {
            mPresetWrap.setVisibility(gradient ? View.GONE : View.VISIBLE);
        }
        styleTab(mTabDigit, !gradient);
        styleTab(mTabGradient, gradient);
        refreshDigitSwatches();
        updatePreview();
        positionMark();
    }

    private void styleTab(TextView t, boolean active) {
        if (t == null) {
            return;
        }
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(999));
        if (active) {
            bg.setColor(accent());
            t.setTextColor(0xFFFFFFFF);
        } else {
            bg.setColor(0x00000000);
            t.setTextColor(text2());
        }
        t.setBackground(bg);
    }

    // ==================================================================
    // 渐变
    // ==================================================================

    /**
     * 渐变开关 + 起点色 / 终点色两个胶囊。
     *
     * <p>渐变端点色直接取第 1 位与第 6 位已配置的颜色，所以这里不再提供选色控件。</p>
     */
    private void buildGradientRows(LinearLayout box) {
        // 没有「启用渐变」开关：页签就是开关——停在渐变页即启用渐变，回到逐位颜色页即关闭。
        // 起点 / 终点色：点一下选中，下面两排预设色与三条滑杆就改为编辑这个颜色。
        // U-20261117g：按用户要求删除首页渐变页的「起点色 / 终点色」色点行
        // （端点色改由预设与高级设置页管理），此处不再创建该行。
        mGradStartDot = null;
        mGradEndDot = null;

        // 渐变预设：每个胶囊就是一套「起点 → 终点」，点一下整套换掉（用户 m19814 的形态：
        // 左右渐变的长条、不写色值）。逐位颜色页的实心预设点在渐变页隐藏，两套预设不打架。
        // 渐变预设：每个胶囊就是一套「起点 → 终点」，点一下整套换掉。vc282：内置 6 套之后跟
        // 自定义胶囊（长按删除）与「+」胶囊（把当前起点/终点存进来），3 列动态排布。
        mGradPresetWrap = new LinearLayout(this);
        mGradPresetWrap.setOrientation(LinearLayout.VERTICAL);
        mGradPresetWrap.setPadding(0, dp(10), 0, 0);
        box.addView(mGradPresetWrap);
        rebuildGradientPresetRows();


        syncGradientEnabledState();
    }


    /** 渐变端点色胶囊：色点 + 文字，点一下把取色目标切到该端点。 */
    /** 端点色点：实心圆 28dp 放在 48dp 容器里，比例 = 14/24。 */
    private static final float EDGE_SOLID_RATIO = 14f / 24f;

    private View makeEdgeSwatch(final int which, int labelRes) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.setClickable(true);

        // 48dp 的容器：实心圆仍是 28dp（EDGE_SOLID_RATIO），外面 10dp 留给呼吸散光。
        View dot = new View(this);
        dot.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        box.addView(dot);

        TextView label = new TextView(this);
        label.setText(labelRes);
        label.setTextSize(12f);
        label.setTextColor(text());
        label.setPadding(dp(8), 0, 0, 0);
        box.addView(label);

        box.setOnClickListener(v -> {
            mGradTarget = which;
            refreshDigitSwatches();
            updatePreview();
        });
        return box;
    }

    /** 刷新渐变端点色点：颜色 + 选中环；渐变关闭时整行置灰不可点。 */
    private void refreshGradientDots() {
        if (mGradStartDot == null || mGradEndDot == null) {
            // U-20261117g：端点色点行已删除，这里只刷新预设选中态。
            refreshGradientPresets();
            return;
        }
        final boolean on = mCfgGradientOn;
        mGradStartDot.setAlpha(on ? 1f : 0.45f);
        mGradEndDot.setAlpha(on ? 1f : 0.45f);
        mGradStartDot.setClickable(on);
        mGradEndDot.setClickable(on);
        View dot0 = ((ViewGroup) mGradStartDot).getChildAt(0);
        View dot1 = ((ViewGroup) mGradEndDot).getChildAt(0);
        // 选中的端点色点带呼吸光晕（BreathSwatchDrawable 由 breathTick 每 50ms 推进），
        // 未选中的只画实心圆，不占呼吸节拍。
        final boolean sel0 = on && mGradTarget == 0;
        final boolean sel1 = on && mGradTarget == 1;
        // 选中指示就是外圈那条旋转亮弧，不再额外画紫色描边（两圈同心太吵）。
        BreathSwatchDrawable b0 = new BreathSwatchDrawable(
                swatchColor(gradientTargetColor(0), on), sel0, accent(), 0f,
                EDGE_SOLID_RATIO);
        BreathSwatchDrawable b1 = new BreathSwatchDrawable(
                swatchColor(gradientTargetColor(1), on), sel1, accent(), 0f,
                EDGE_SOLID_RATIO);
        dot0.setBackground(b0);
        dot1.setBackground(b1);
        mGradBreath = sel0 ? b0 : (sel1 ? b1 : null);
        refreshGradientPresets();
    }

    /** 渐变预设：每套一对端点色（起点 → 终点）。 */
    private static final int[][] GRADIENT_PRESETS = {
            {0xFFC3F823, 0xFF5E32FE},
            {0xFFFFBB27, 0xFF7411FF},
            {0xFFE94F8C, 0xFF164FA3},
            {0xFFFD5E11, 0xFF19D5FE},
            {0xFFF01996, 0xFFFEDF80},
            {0xFFF2B635, 0xFF4B5D16},
    };

    /** 自定义渐变预设存在应用私有 prefs（纯设置页 UI 用，不动 Secure）。 */
    private android.content.SharedPreferences gradPresetPrefs() {
        return getSharedPreferences("gradient_presets", MODE_PRIVATE);
    }

    private java.util.List<int[]> loadCustomGradPresets() {
        java.util.List<int[]> out = new java.util.ArrayList<>();
        try {
            org.json.JSONArray arr = new org.json.JSONArray(
                    gradPresetPrefs().getString("pairs", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONArray pair = arr.getJSONArray(i);
                out.add(new int[]{pair.getInt(0), pair.getInt(1)});
            }
        } catch (Throwable t) {
            // 存坏了就当没有，用户重存即可
        }
        return out;
    }

    private void storeCustomGradPresets(java.util.List<int[]> list) {
        org.json.JSONArray arr = new org.json.JSONArray();
        for (int[] pair : list) {
            org.json.JSONArray pairJson = new org.json.JSONArray();
            pairJson.put(pair[0]);
            pairJson.put(pair[1]);
            arr.put(pairJson);
        }
        gradPresetPrefs().edit().putString("pairs", arr.toString()).apply();
    }

    /** 重建预设胶囊行：内置 6 套 + 自定义（长按删），3 列排布。 */
    private void rebuildGradientPresetRows() {
        if (mGradPresetWrap == null) {
            return;
        }
        mGradPresetWrap.removeAllViews();
        mGradPresetPills.clear();
        java.util.List<int[]> all = new java.util.ArrayList<>();
        for (int[] p : GRADIENT_PRESETS) {
            all.add(p);
        }
        all.addAll(loadCustomGradPresets());
        int rows = (all.size() + 2) / 3;
        for (int r = 0; r < rows; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            if (r > 0) {
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.topMargin = dp(8);
                row.setLayoutParams(rlp);
            }
            for (int c = 0; c < 3; c++) {
                final int idx = r * 3 + c;
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, dp(36), 1f);
                plp.setMargins(dp(4), 0, dp(4), 0);
                final View pill;
                final boolean track;
                if (idx < all.size()) {
                    final int[] pair = all.get(idx);
                    View p = new View(this);
                    p.setLayoutParams(plp);
                    p.setClickable(true);
                    p.setTag(pair);
                    p.setOnClickListener(v -> applyGradientPair(pair[0], pair[1]));
                    if (idx >= GRADIENT_PRESETS.length) {
                        p.setOnLongClickListener(v -> {
                            deleteCustomGradPreset(pair);
                            return true;
                        });
                    }
                    pill = p;
                    track = true;
                } else {
                    // 其余空位放透明占位，保住三列等宽
                    View spacer = new View(this);
                    spacer.setLayoutParams(plp);
                    spacer.setVisibility(View.INVISIBLE);
                    pill = spacer;
                    track = false;
                }
                row.addView(pill);
                if (track) {
                    mGradPresetPills.add(pill);
                }
            }
            mGradPresetWrap.addView(row);
        }
        refreshGradientPresets();
    }

    /** 长按自定义胶囊删除（内置 6 套不可删）。 */
    private void deleteCustomGradPreset(int[] pair) {
        java.util.List<int[]> list = loadCustomGradPresets();
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i)[0] == pair[0] && list.get(i)[1] == pair[1]) {
                list.remove(i);
            }
        }
        storeCustomGradPresets(list);
        Toast.makeText(this, R.string.settings_gradient_deleted, Toast.LENGTH_SHORT).show();
        rebuildGradientPresetRows();
    }

    /** 重画渐变预设胶囊：填充即该套渐变的左右渐变，当前生效的那套加一圈描边。 */
    private void refreshGradientPresets() {
        if (mGradPresetPills == null || mGradPresetPills.isEmpty()) {
            return;
        }
        final boolean on = mCfgGradientOn;
        for (View pill : mGradPresetPills) {
            Object tag = pill.getTag();
            if (!(tag instanceof int[])) {
                // 「+」胶囊：只跟随开关置灰
                pill.setAlpha(on ? 1f : 0.45f);
                pill.setClickable(on);
                continue;
            }
            int[] pair = (int[]) tag;
            GradientDrawable bg = new GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{pair[0], pair[1]});
            bg.setCornerRadius(dp(999));
            final boolean match = on
                    && gradientTargetColor(0) == pair[0]
                    && gradientTargetColor(1) == pair[1];
            if (match) {
                bg.setStroke(dp(3), accent());
            }
            pill.setBackground(bg);
            pill.setAlpha(on ? 1f : 0.45f);
            pill.setClickable(on);
        }
    }

    /** 点一下整套换掉渐变（起点 + 终点两个键都写）。 */
    private void applyGradientPair(final int start, final int end) {
        // U-20261115⑧：应用渐变预设即「用渐变」——确保总开关开启（浅色副键分支同样覆盖）。
        if (!ClockSecondsConfig.isGradientEnabled(getContentResolver())) {
            mCfgGradientOn = true;
            Intent gi = new Intent(ClockSecondsConfig.ACTION_SET_GRADIENT)
                    .putExtra(ClockSecondsConfig.EXTRA_ENABLED, 1);
            applyConfig(ClockSecondsConfig.GRADIENT_ENABLED_KEY, 1, gi,
                    ok -> { if (!ok) { toastWriteFailed(); } });
        }
        writeGradientEndpoint(0, start, ok0 -> writeGradientEndpoint(1, end, ok1 -> {
            if (!ok0 || !ok1) {
                toastWriteFailed();
                return;
            }
            mCfgGradStart = ClockSecondsConfig.getGradientStartColor(getContentResolver());
            refreshDigitSwatches();
            refreshGradientPresets();
            updatePreview();
            if (previewView != null) {
                previewView.post(this::positionMark);
            }
        }));
    }

    private void writeGradientEndpoint(final int which, final int color,
                                       final java.util.function.Consumer<Boolean> after) {
        // 明暗自适应浅色页：整对预设也写「_light 副键」（issue #11）。
        if (mAdaptiveColor && mLightMode) {
            final boolean auto = color == ClockSecondsConfig.GRADIENT_COLOR_AUTO;
            Integer light = auto ? null : color;
            Intent li = new Intent(ClockSecondsConfig.ACTION_SET_GRADIENT_LIGHT_COLOR)
                    .putExtra(ClockSecondsConfig.EXTRA_SLOT, which == 0 ? 0 : 3) // U-20261115⑩：广播槽位同步 t36② 键序（0=起点 / 3=终点）
                    .putExtra(ClockSecondsConfig.EXTRA_COLOR, color);
            applyLightConfig(ClockSecondsConfig.gradientLightKey(which == 0), light, li,
                    after::accept);
            return;
        }
        // t36②：渐变回 2 色——UI which 1（终点）必须映射到 Config 键序 3（END），1/2 是四色时代的中间键。
        int keyIndex = which == 0 ? 0 : 3;
        Intent intent = new Intent(ClockSecondsConfig.ACTION_SET_GRADIENT_COLOR)
                .putExtra(ClockSecondsConfig.EXTRA_SLOT, keyIndex)
                .putExtra(ClockSecondsConfig.EXTRA_COLOR, color);
        applyConfig(ClockSecondsConfig.gradientStopKey(keyIndex), color, intent, after);
    }

    /** 当前取色目标：0..5 = 数字位；6 = 渐变起点；7 = 渐变终点。 */
    private int selTarget() {
        return mGradTarget >= 0 ? 6 + mGradTarget : mSelSlot;
    }

    /** 当前取色目标实际显示的颜色（渐变端点为 AUTO 时解析成首位 / 末位数字的颜色）。 */
    private int selColor() {
        int target = selTarget();
        return target >= 6 ? gradientTargetColor(target - 6) : slotColor(mSelSlot);
    }

    /** 渐变端点色：用户自定义优先，未自定义时回落到首位 / 末位数字的颜色。
     *  （自适应浅色页：端点浅色副键优先，未设副键再走常规解析。） */
    private int gradientTargetColor(int which) {
        if (lightPaletteActive()) {   // U-20261115⑬ + U-20261116b：副键真色优先（含 FOLLOW 位）、副键 FOLLOW 回落常规键，与模块同语义
            Integer light = which == 0 ? mCfgGradStartLight : mCfgGradEndLight;
            if (light != null) {
                return light;
            }
        }
        int stored = which == 0 ? mCfgGradStart : mCfgGradEnd;
        if (stored != ClockSecondsConfig.GRADIENT_COLOR_AUTO) {
            return stored;
        }
        // U-20261115⑬：AUTO 回落与模块 gradientRawStart/End 同语义——走 slotColor（浅色副键激活时
        // 会解析到副键值），不直接读常规键。
        return which == 0 ? slotColor(0)
                : slotColor(ClockSecondsConfig.DIGIT_COUNT - 1);
    }

    // ==================================================================
    // 明暗自适应取色（issue #11）：_light 副键缓存
    // （开关与浅/暗页签已迁高级页，t7 从首页移除）
    // ==================================================================

    /** 六位浅色副键一次读齐（缓存给取色面板用）。 */
    private Integer[] loadDigitLightColors() {
        Integer[] light = new Integer[ClockSecondsConfig.DIGIT_COUNT];
        for (int i = 0; i < light.length; i++) {
            light[i] = ClockSecondsConfig.getDigitLightColor(getContentResolver(), i);
        }
        return light;
    }

    /** 重读浅色缓存（六位 + 渐变两端）。 */
    private void reloadLightCaches() {
        mCfgDigitLightColors = loadDigitLightColors();
        mCfgGradStartLight = ClockSecondsConfig.getGradientLightColor(getContentResolver(), true);
        mCfgGradEndLight = ClockSecondsConfig.getGradientLightColor(getContentResolver(), false);
    }

    /** 统一取色入口：数字位走原逻辑，渐变端点走自己的键。 */
    private void applyColor(final int target, final int color) {
        if (target >= 6) {
            applyGradientColor(target - 6, color);
            return;
        }
        applyDigitColor(target, color);
    }

    /** 写渐变端点色（0 = 起点，1 = 终点）。自适应浅色页写「_light 副键」。 */
    private void applyGradientColor(final int which, final int color) {
        // U-20261115⑧：渐变取色即「用渐变」——总开关没开（或脱同步为关）时先开，保证立即生效。
        // （原实现仅在普通分支且 mGradPage 时兜底，浅色副键分支完全没有开启逻辑。）
        if (!ClockSecondsConfig.isGradientEnabled(getContentResolver())) {
            mCfgGradientOn = true;
            Intent gi = new Intent(ClockSecondsConfig.ACTION_SET_GRADIENT)
                    .putExtra(ClockSecondsConfig.EXTRA_ENABLED, 1);
            applyConfig(ClockSecondsConfig.GRADIENT_ENABLED_KEY, 1, gi,
                    ok -> { if (!ok) { toastWriteFailed(); } });
        }
        if (mAdaptiveColor && mLightMode) {
            final boolean auto = color == ClockSecondsConfig.GRADIENT_COLOR_AUTO;
            Integer light = auto ? null : color;
            Intent li = new Intent(ClockSecondsConfig.ACTION_SET_GRADIENT_LIGHT_COLOR)
                    .putExtra(ClockSecondsConfig.EXTRA_SLOT, which == 0 ? 0 : 3) // U-20261115⑩：广播槽位同步 t36② 键序（0=起点 / 3=终点）
                    .putExtra(ClockSecondsConfig.EXTRA_COLOR, color);
            applyLightConfig(ClockSecondsConfig.gradientLightKey(which == 0), light, li, ok -> {
                if (!ok) {
                    toastWriteFailed();
                    return;
                }
                reloadLightCaches();
                refreshDigitSwatches();
                updatePreview();
            });
            return;
        }
        // t36②：渐变回 2 色——UI which 1（终点）必须映射到 Config 键序 3（END）。
        int keyIndex = which == 0 ? 0 : 3;
        Intent intent = new Intent(ClockSecondsConfig.ACTION_SET_GRADIENT_COLOR)
                .putExtra(ClockSecondsConfig.EXTRA_SLOT, keyIndex)
                .putExtra(ClockSecondsConfig.EXTRA_COLOR, color);
        applyConfig(ClockSecondsConfig.gradientStopKey(keyIndex), color, intent, ok -> {
            if (!ok) {
                toastWriteFailed();
                return;
            }
            mCfgGradStart = ClockSecondsConfig.getGradientStartColor(getContentResolver());
            mCfgGradEnd = ClockSecondsConfig.getGradientEndColor(getContentResolver());
            updatePreview();
            if (previewView != null) {
                previewView.post(this::positionMark);
            }
        });
    }

    /** 渐变开关变化后刷新端点色胶囊的可用状态。 */
    private void syncGradientEnabledState() {
        refreshGradientDots();
    }

    // ==================================================================
    // ==================================================================
    // 通知栏（下拉面板）时间
    // ==================================================================

    /** 「时间显示」合并卡：通知栏显秒 / 时间后缀 / 桌面图标 等条目一张卡，虚线分隔。 */
    private void buildDisplayCard(LinearLayout root) {
        LinearLayout card = card();
        card.setPadding(dp(18), dp(16), dp(18), dp(12));
        buildQsClockSection(card);
        card.addView(dashedDivider());
        buildStatusIconGradientSection(card);
        card.addView(dashedDivider());
        buildClockBoldSection(card);
        card.addView(dashedDivider());
        buildFloatPreviewSection(card);
        card.addView(dashedDivider());
        buildFontFeatureSection(card);
        card.addView(dashedDivider());
        card.addView(buildModuleIconRow());
        if (hasWidgetUi()) {
            card.addView(dashedDivider());
            buildDesktopWidgetSection(card);
        }
        card.addView(dashedDivider());
        buildMarkSection(card);

        root.addView(card);
    }

    /** 条目之间的虚线分隔线（合并卡专用）：弱对比细虚线，上下自带留白。 */
    private View dashedDivider() {
        View line = new View(this) {
            private final Paint mDivPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override
            protected void onDraw(Canvas canvas) {
                mDivPaint.setStyle(Paint.Style.STROKE);
                mDivPaint.setStrokeWidth(dp(1));
                mDivPaint.setColor(night ? 0x2EFFFFFF : 0x14000000);
                mDivPaint.setPathEffect(
                        new android.graphics.DashPathEffect(new float[]{dp(4), dp(4)}, 0f));
                float y = getHeight() / 2f;
                canvas.drawLine(0f, y, getWidth(), y, mDivPaint);
            }
        };
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(2));
        lp.topMargin = dp(13);
        lp.bottomMargin = dp(13);
        line.setLayoutParams(lp);
        return line;
    }

    /**
     * 「通知栏时间显秒」卡片：放在「数字颜色」卡下面，默认关闭。
     *
     * <p>打开后下拉通知面板顶部那个大时钟与状态栏完全一致（同样显秒、同样的逐位颜色 / 渐变）；
     * 关闭时面板保持系统原样。面板时钟是另一个控件（ColorOS 上是 qs_footer_clock，控制中心是
     * oplus_qs_clock），所以必须单独给一个开关，不能跟状态栏开关绑死。</p>
     */
    private void buildQsClockSection(LinearLayout card) {
        mCfgQsClockOn = ClockSecondsConfig.isQsClockEnabled(getContentResolver());

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText(R.string.settings_qs_clock_title);
        title.setTextSize(15f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(text());
        titleRow.addView(title);

        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        titleRow.addView(spacer);

        mQsClockSwitch = new Switch(this);
        styleSwitch(mQsClockSwitch);
        bindGuardedSwitch(mQsClockSwitch, mCfgQsClockOn, (checked, done) -> {
            mCfgQsClockOn = checked;
            applyQsClockConfig(done);
        });
        titleRow.addView(mQsClockSwitch);
        card.addView(titleRow);

        TextView desc = new TextView(this);
        desc.setText(R.string.settings_qs_clock_desc);
        desc.setTextSize(11f);
        desc.setTextColor(text2());
        desc.setPadding(0, dp(6), 0, 0);
        card.addView(desc);

        // 合并卡里不能挂整卡点击（会误触其它条目）：点标题行 / 描述行切开关，与右侧开关等价。
        titleRow.setOnClickListener(v -> mQsClockSwitch.setChecked(!mQsClockSwitch.isChecked()));
        desc.setOnClickListener(v -> mQsClockSwitch.setChecked(!mQsClockSwitch.isChecked()));
    }

    /** vc770：桌面组件只保留在 modern api102 诊断版。 */
    private boolean hasWidgetUi() {
        return BuildConfig.DEBUG;
    }

    /** 桌面时间组件：默认开启；设置页只提供组件预览入口。 */
    private void buildDesktopWidgetSection(LinearLayout card) {
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText(R.string.settings_desktop_widget_title);
        title.setTextSize(15f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(text());
        titleRow.addView(title);

        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        titleRow.addView(spacer);

        TextView preview = new TextView(this);
        preview.setText(R.string.settings_widget_preview);
        preview.setTextSize(13f);
        preview.setTextColor(accent());
        preview.setPadding(dp(8), dp(4), 0, dp(4));
        titleRow.addView(preview);
        card.addView(titleRow);

        TextView add = new TextView(this);
        add.setText(R.string.settings_desktop_widget_add);
        add.setTextSize(13f);
        add.setTextColor(accent());
        add.setPadding(0, dp(8), 0, 0);
        add.setOnClickListener(v -> {
            boolean requested = io.github.kelebao.colorosclockseconds.widget.DesktopClockWidgetProvider.requestPin(this);
            if (!requested) Toast.makeText(this, R.string.settings_desktop_widget_desc, Toast.LENGTH_LONG).show();
            else new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                if (!io.github.kelebao.colorosclockseconds.widget.DesktopClockWidgetProvider.hasWidgets(this))
                    Toast.makeText(this, R.string.settings_desktop_widget_add_hint, Toast.LENGTH_LONG).show();
            }, 1600);
            refreshDesktopWidgetAddButton();
        });
        card.addView(add);
        mDesktopWidgetAdd = add;

        TextView desc = new TextView(this);
        desc.setText(R.string.settings_desktop_widget_desc);
        desc.setTextSize(11f);
        desc.setTextColor(text2());
        desc.setPadding(0, dp(6), 0, 0);
        card.addView(desc);

        View.OnClickListener openPreview = v -> startActivity(new Intent(this, WeatherWidgetActivity.class));
        titleRow.setOnClickListener(openPreview);
        preview.setOnClickListener(openPreview);
        desc.setOnClickListener(openPreview);
        refreshDesktopWidgetAddButton();
    }

    /** 开关已开但桌面没有组件时显示“重新添加组件”，避免用户只能长按桌面找组件。 */
    private void refreshDesktopWidgetAddButton() {
        if (mDesktopWidgetAdd == null) return;
        boolean show = io.github.kelebao.colorosclockseconds.widget.DesktopClockWidgetProvider.isEnabled(this)
                && !io.github.kelebao.colorosclockseconds.widget.DesktopClockWidgetProvider.hasWidgets(this);
        mDesktopWidgetAdd.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    /** vc791 MH1: 开关写入失败时静默回滚，回滚的 setChecked 不触发写入回调。 */
    private void setSwitchGuarded(Switch sw, boolean checked) {
        if (sw == null) return;
        mSwitchRollback.add(sw);
        sw.setChecked(checked);
        mSwitchRollback.remove(sw);
    }

    /** 绑定会回滚的开关监听：记住上次确认值，失败时回滚 UI；调用方 done(false) 里恢复内存状态。 */
    private void bindGuardedSwitch(Switch sw, boolean initial,
                                   java.util.function.BiConsumer<Boolean, java.util.function.Consumer<Boolean>> apply) {
        sw.setChecked(initial);
        final boolean[] confirmed = {initial};
        java.util.function.Consumer<Boolean> listener = checked ->
                apply.accept(checked, ok -> {
                    if (ok) {
                        confirmed[0] = checked;
                        return;
                    }
                    toastWriteFailed();
                    setSwitchGuarded(sw, confirmed[0]);
                });
        sw.setOnCheckedChangeListener((button, checked) -> {
            if (mSwitchRollback.contains(sw)) return;
            listener.accept(checked);
        });
    }

    /** 写入「通知栏时间跟随状态栏」开关（设置页无 WRITE_SECURE_SETTINGS，走广播由 SystemUI 代写）。 */
    private void applyQsClockConfig(java.util.function.Consumer<Boolean> done) {
        final boolean on = mCfgQsClockOn;
        Intent intent = new Intent(ClockSecondsConfig.ACTION_SET_QS_CLOCK)
                .putExtra(ClockSecondsConfig.EXTRA_ENABLED, on ? 1 : 0);
        applyConfig(ClockSecondsConfig.QS_CLOCK_ENABLED_KEY, on ? 1 : 0, intent, ok -> {
            if (!ok) {
                mCfgQsClockOn = !on;
            }
            if (done != null) done.accept(ok);
        });
    }

    /** vc401：状态栏右侧图标整排跟随时间颜色，默认关闭；点标题或描述也能切换。 */
    private void buildStatusIconGradientSection(LinearLayout card) {
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText(R.string.settings_status_icon_gradient_title);
        title.setTextSize(15f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(text());
        titleRow.addView(title);

        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        titleRow.addView(spacer);

        Switch sw = new Switch(this);
        styleSwitch(sw);
        bindGuardedSwitch(sw, ClockSecondsConfig.isStatusIconGradientEnabled(getContentResolver()),
                (checked, done) -> applyStatusIconGradientConfig(checked, done));
        titleRow.addView(sw);
        card.addView(titleRow);

        TextView desc = new TextView(this);
        desc.setText(R.string.settings_status_icon_gradient_desc);
        desc.setTextSize(11f);
        desc.setTextColor(text2());
        desc.setPadding(0, dp(6), 0, 0);
        card.addView(desc);

        titleRow.setOnClickListener(v -> sw.setChecked(!sw.isChecked()));
        desc.setOnClickListener(v -> sw.setChecked(!sw.isChecked()));
    }

    /** 写入「状态栏图标跟随时间颜色」开关（SystemUI 持 WRITE_SECURE_SETTINGS 代写）；
     *  耗电测试也复用此重载，便于在记录里标记阶段切换是否真正生效。 */
    private void applyStatusIconGradientConfig(boolean on,
                                               java.util.function.Consumer<Boolean> after) {
        Intent intent = new Intent(ClockSecondsConfig.ACTION_SET_STATUS_ICON_GRADIENT)
                .putExtra(ClockSecondsConfig.EXTRA_ENABLED, on ? 1 : 0);
        applyConfig(ClockSecondsConfig.STATUS_ICON_GRADIENT_KEY, on ? 1 : 0, intent, after);
    }

    /** vc550：状态栏时间加粗，默认关闭；点标题或描述也能切换。 */
    private void buildClockBoldSection(LinearLayout card) {
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText(R.string.settings_clock_bold_title);
        title.setTextSize(15f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(text());
        titleRow.addView(title);

        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        titleRow.addView(spacer);

        Switch sw = new Switch(this);
        styleSwitch(sw);
        bindGuardedSwitch(sw, ClockSecondsConfig.isClockBoldEnabled(getContentResolver()),
                (checked, done) -> applyClockBoldConfig(checked, done));
        titleRow.addView(sw);
        card.addView(titleRow);

        TextView desc = new TextView(this);
        desc.setText(R.string.settings_clock_bold_desc);
        desc.setTextSize(11f);
        desc.setTextColor(text2());
        desc.setPadding(0, dp(6), 0, 0);
        card.addView(desc);

        titleRow.setOnClickListener(v -> sw.setChecked(!sw.isChecked()));
        desc.setOnClickListener(v -> sw.setChecked(!sw.isChecked()));
    }

    /** 写入「状态栏时间加粗」开关（SystemUI 持 WRITE_SECURE_SETTINGS 代写）。 */
    private void applyClockBoldConfig(boolean on, java.util.function.Consumer<Boolean> done) {
        Intent intent = new Intent(ClockSecondsConfig.ACTION_SET_CLOCK_BOLD)
                .putExtra(ClockSecondsConfig.EXTRA_ENABLED, on ? 1 : 0);
        applyConfig(ClockSecondsConfig.CLOCK_BOLD_KEY, on ? 1 : 0, intent, done);
    }

    /** vc769：长按状态栏时间是否弹出悬浮时间，默认开启。 */
    private void buildFloatPreviewSection(LinearLayout card) {
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText(R.string.settings_float_preview_title);
        title.setTextSize(15f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(text());
        titleRow.addView(title);

        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        titleRow.addView(spacer);

        Switch sw = new Switch(this);
        styleSwitch(sw);
        bindGuardedSwitch(sw, ClockSecondsConfig.isFloatPreviewEnabled(getContentResolver()),
                (checked, done) -> applyFloatPreviewConfig(checked, done));
        titleRow.addView(sw);
        card.addView(titleRow);

        TextView desc = new TextView(this);
        desc.setText(R.string.settings_float_preview_desc);
        desc.setTextSize(11f);
        desc.setTextColor(text2());
        desc.setPadding(0, dp(6), 0, 0);
        card.addView(desc);

        titleRow.setOnClickListener(v -> sw.setChecked(!sw.isChecked()));
        desc.setOnClickListener(v -> sw.setChecked(!sw.isChecked()));
    }

    /** 写入长按悬浮窗开关（SystemUI 持 WRITE_SECURE_SETTINGS 代写）；失败由 bindGuardedSwitch 回滚。 */
    private void applyFloatPreviewConfig(boolean on, java.util.function.Consumer<Boolean> done) {
        Intent intent = new Intent(ClockSecondsConfig.ACTION_SET_FLOAT_PREVIEW_ENABLED)
                .putExtra(ClockSecondsConfig.EXTRA_ENABLED, on ? 1 : 0);
        applyConfig(ClockSecondsConfig.FLOAT_PREVIEW_ENABLED_KEY, on ? 1 : 0, intent, done);
    }

    /** vc766：数字字形三态——默认 tnum / tnum 且关闭斜杠零 / 关闭 tnum。 */
    private void buildFontFeatureSection(LinearLayout card) {
        TextView title = new TextView(this);
        title.setText(R.string.settings_font_feature_title);
        title.setTextSize(15f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(text());
        card.addView(title);

        mFontFeatureGroup = new android.widget.RadioGroup(this);
        mFontFeatureGroup.setOrientation(android.widget.RadioGroup.HORIZONTAL);
        mFontFeatureGroup.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        int current = ClockSecondsConfig.getFontFeatureMode(getContentResolver());
        String[] labels = {
                getString(R.string.settings_font_feature_default),
                getString(R.string.settings_font_feature_zero_off),
                getString(R.string.settings_font_feature_proportional)
        };
        for (int i = 0; i < labels.length; i++) {
            android.widget.RadioButton rb = new android.widget.RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setTag(Integer.valueOf(i));
            rb.setText(labels[i]);
            rb.setTextSize(12f);
            rb.setTextColor(text());
            rb.setPadding(rb.getPaddingLeft(), dp(2), rb.getPaddingRight(), dp(2));
            rb.setChecked(i == current);
            mFontFeatureGroup.addView(rb);
        }
        mFontFeatureGroup.setOnCheckedChangeListener((group, checkedId) -> {
            android.widget.RadioButton rb = group.findViewById(checkedId);
            if (rb == null || !(rb.getTag() instanceof Integer)) return;
            applyFontFeatureMode(((Integer) rb.getTag()).intValue());
        });
        card.addView(mFontFeatureGroup);

        TextView desc = new TextView(this);
        desc.setText(R.string.settings_font_feature_desc);
        desc.setTextSize(11f);
        desc.setTextColor(text2());
        desc.setPadding(0, dp(6), 0, 0);
        card.addView(desc);
    }

    /** 写入字形模式；失败时把单选项恢复到 Secure 里的真实值。 */
    private void applyFontFeatureMode(int mode) {
        Intent intent = new Intent(ClockSecondsConfig.ACTION_SET_FONT_FEATURE_MODE)
                .putExtra(ClockSecondsConfig.EXTRA_FONT_FEATURE_MODE, mode);
        applyConfig(ClockSecondsConfig.FONT_FEATURE_MODE_KEY, mode, intent, ok -> {
            if (!ok) {
                toastWriteFailed();
                if (mFontFeatureGroup != null) {
                    int real = ClockSecondsConfig.getFontFeatureMode(getContentResolver());
                    for (int i = 0; i < mFontFeatureGroup.getChildCount(); i++) {
                        android.widget.RadioButton rb =
                                (android.widget.RadioButton) mFontFeatureGroup.getChildAt(i);
                        if (rb.getTag() instanceof Integer && ((Integer) rb.getTag()).intValue() == real) {
                            rb.setChecked(true);
                            break;
                        }
                    }
                }
                return;
            }
            updatePreview();
        });
    }

    // ==================================================================
    // 耗电测试（仅测试包显示）
    // ==================================================================

    /** 「耗电测试」卡：总开关关闭 = 不测试；开启后选模式，并按所选模式显示用法与时长。 */
    private void buildBatteryTestCard(LinearLayout root) {
        LinearLayout card = card();
        buildBatteryTestSection(card);
        root.addView(card);
    }

    /** 「耗电测试」条目：开关 + 模式 + 会话语义（仅测试包显示）。 */
    private void buildBatteryTestSection(LinearLayout card) {
        boolean enabled = prefs().getBoolean(KEY_BATTERY_TEST_ENABLED, false);
        boolean running = isBatteryTestRunning();

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText(R.string.settings_battery_test_switch_title);
        title.setTextSize(15f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(text());
        titleRow.addView(title);

        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        titleRow.addView(spacer);

        Switch sw = new Switch(this);
        sw.setChecked(enabled);
        sw.setEnabled(!running);
        styleSwitch(sw);
        sw.setOnCheckedChangeListener((button, checked) -> {
            prefs().edit().putBoolean(KEY_BATTERY_TEST_ENABLED, checked).apply();
            refreshBatteryTestSection();
        });
        titleRow.addView(sw);
        card.addView(titleRow);
        mBatteryTestSwitch = sw;

        TextView desc = new TextView(this);
        desc.setText(!enabled
                ? R.string.settings_battery_test_switch_desc_off
                : isStandbyMode()
                        ? R.string.settings_battery_test_switch_desc_standby
                        : R.string.settings_battery_test_switch_desc_on);
        desc.setTextSize(11f);
        desc.setTextColor(text2());
        desc.setPadding(0, dp(6), 0, 0);
        mBatteryTestDesc = desc;
        card.addView(desc);

        TextView modeLabel = new TextView(this);
        modeLabel.setText(R.string.settings_battery_test_mode_label);
        modeLabel.setTextSize(11f);
        modeLabel.setTextColor(text2());
        modeLabel.setPadding(0, dp(10), 0, dp(4));

        LinearLayout optionsBox = new LinearLayout(this);
        optionsBox.setOrientation(LinearLayout.VERTICAL);
        optionsBox.setVisibility(enabled ? View.VISIBLE : View.GONE);
        optionsBox.addView(modeLabel);

        final RadioGroup group = new RadioGroup(this);
        group.setOrientation(RadioGroup.VERTICAL);
        mBatteryTestModeGroup = group;

        final RadioButton rbIdle = makeRadio(R.string.settings_battery_test_mode_idle);
        rbIdle.setId(View.generateViewId());
        final RadioButton rbUsage = makeRadio(R.string.settings_battery_test_mode_usage);
        rbUsage.setId(View.generateViewId());
        final RadioButton rbStandby = makeRadio(R.string.settings_battery_test_mode_standby);
        rbStandby.setId(View.generateViewId());

        group.addView(rbIdle);
        group.addView(rbUsage);
        group.addView(rbStandby);
        group.setEnabled(!running);
        rbIdle.setEnabled(!running);
        rbUsage.setEnabled(!running);
        rbStandby.setEnabled(!running);

        if ("usage".equals(batteryTestMode())) {
            rbUsage.setChecked(true);
        } else if (BatteryTestRecorder.MODE_STANDBY.equals(batteryTestMode())) {
            rbStandby.setChecked(true);
        } else {
            rbIdle.setChecked(true);
        }

        group.setOnCheckedChangeListener((g, checkedId) -> {
            if (checkedId == rbIdle.getId()) {
                prefs().edit().putString(KEY_BATTERY_TEST_MODE, "idle").apply();
            } else if (checkedId == rbUsage.getId()) {
                prefs().edit().putString(KEY_BATTERY_TEST_MODE, "usage").apply();
            } else if (checkedId == rbStandby.getId()) {
                prefs().edit().putString(KEY_BATTERY_TEST_MODE, BatteryTestRecorder.MODE_STANDBY).apply();
            }
            onBatteryTestModeChanged();
        });

        optionsBox.addView(group);
        card.addView(optionsBox);
        mBatteryTestOptions = optionsBox;

        mBatteryTestHint = new TextView(this);
        mBatteryTestHint.setTextSize(11f);
        mBatteryTestHint.setTextColor(text2());
        mBatteryTestHint.setPadding(0, dp(8), 0, 0);
        card.addView(mBatteryTestHint);
        refreshBatteryTestHint();

        buildBatteryTestSessionControls(card);
        refreshBatteryTestSessionUi();

        titleRow.setOnClickListener(v -> {
            if (sw.isEnabled()) sw.setChecked(!sw.isChecked());
        });
        desc.setOnClickListener(v -> {
            if (sw.isEnabled()) sw.setChecked(!sw.isChecked());
        });
    }

    /** 模式切换：未开始测试时同步默认每段时长；运行中不允许改模式。 */
    private void onBatteryTestModeChanged() {
        if (mBatteryTestMinutesInput != null && !isBatteryTestRunning()) {
            mBatteryTestMinutesInput.setText(String.valueOf(
                    BatteryTestRecorder.defaultMinutes(batteryTestMode())));
        }
        if (mBatteryTestScreenBox != null) mBatteryTestScreenBox.setText(batteryTestCheckText());
        refreshBatteryTestHint();
        refreshBatteryTestSessionUi();
    }

    /** 建立会话控制区；实际显示/隐藏由 {@link #refreshBatteryTestSessionUi()} 决定。 */
    private void buildBatteryTestSessionControls(LinearLayout card) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(12), 0, 0);
        mBatteryTestSessionBox = box;

        TextView status = new TextView(this);
        status.setTextSize(12f);
        status.setTextColor(text());
        status.setLineSpacing(dp(2), 1f);
        mBatteryTestSessionView = status;
        box.addView(status);

        LinearLayout minutesRow = new LinearLayout(this);
        minutesRow.setOrientation(LinearLayout.HORIZONTAL);
        minutesRow.setGravity(Gravity.CENTER_VERTICAL);
        minutesRow.setPadding(0, dp(10), 0, dp(2));
        TextView minutesLabel = new TextView(this);
        minutesLabel.setText("每段时长（分钟，5–240）");
        minutesLabel.setTextSize(11f);
        minutesLabel.setTextColor(text2());
        minutesRow.addView(minutesLabel, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        EditText minutesInput = new EditText(this);
        minutesInput.setText(String.valueOf(prefs().getInt(KEY_BATTERY_TEST_SEGMENT_MIN,
                (int) BatteryTestRecorder.defaultMinutes(batteryTestMode()))));
        minutesInput.setTextSize(13f);
        minutesInput.setTextColor(text());
        minutesInput.setGravity(Gravity.CENTER);
        minutesInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        minutesInput.setFilters(new android.text.InputFilter[]{
                new android.text.InputFilter.LengthFilter(3)});
        minutesInput.setSingleLine(true);
        minutesInput.setWidth(dp(76));
        mBatteryTestMinutesInput = minutesInput;
        minutesRow.addView(minutesInput);
        box.addView(minutesRow);

        mBatteryTestUnpluggedBox = makeBatteryTestCheck("已断开 USB 充电");
        mBatteryTestHotspotBox = makeBatteryTestCheck("已关闭个人热点");
        mBatteryTestScreenBox = makeBatteryTestCheck(batteryTestCheckText());
        box.addView(mBatteryTestUnpluggedBox);
        box.addView(mBatteryTestHotspotBox);
        box.addView(mBatteryTestScreenBox);

        TextView guide = new TextView(this);
        guide.setTextSize(11f);
        guide.setTextColor(text2());
        guide.setLineSpacing(dp(2), 1f);
        guide.setPadding(0, dp(8), 0, dp(4));
        mBatteryTestGuideView = guide;
        box.addView(guide);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        buttons.setPadding(0, dp(4), 0, 0);

        TextView start = pillButton("开始测试");
        mBatteryTestStartBtn = start;
        start.setOnClickListener(v -> startBatteryTestSession());
        buttons.addView(start, weightedButtonParams());

        TextView next = pillButton("切到不上色段");
        mBatteryTestNextBtn = next;
        next.setOnClickListener(v -> {
            if (!isBatteryTestRunning()) return;
            String phase = prefs().getString(KEY_BATTERY_TEST_SESSION_PHASE,
                    BatteryTestRecorder.PHASE_TINTED);
            if (BatteryTestRecorder.PHASE_TINTED.equals(phase)) {
                applyBatteryTestPhase(1, false, false, System.currentTimeMillis());
            } else {
                stopBatteryTestSession("manual_end", System.currentTimeMillis());
            }
        });
        buttons.addView(next, weightedButtonParams());

        TextView end = pillButton("结束并保存");
        mBatteryTestEndBtn = end;
        end.setOnClickListener(v -> stopBatteryTestSession("manual_end", System.currentTimeMillis()));
        buttons.addView(end, weightedButtonParams());

        TextView export = pillButton("导出记录");
        mBatteryTestExportBtn = export;
        export.setOnClickListener(v -> saveBatteryTestLogToDownloads());
        buttons.addView(export, weightedButtonParams());

        box.addView(buttons);

        TextView path = new TextView(this);
        path.setTextSize(10f);
        path.setTextColor(text2());
        path.setPadding(0, dp(6), 0, 0);
        mBatteryTestPathView = path;
        box.addView(path);

        card.addView(box);
    }

    private CheckBox makeBatteryTestCheck(String text) {
        CheckBox cb = new CheckBox(this);
        cb.setText(text);
        cb.setTextSize(11f);
        cb.setTextColor(text2());
        cb.setPadding(0, dp(2), 0, dp(2));
        return cb;
    }

    private LinearLayout.LayoutParams weightedButtonParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(3), 0, dp(3), 0);
        return lp;
    }

    /** 开关切换后同步描述、模式区可见性与说明，避免旧文案残留。 */
    private void refreshBatteryTestSection() {
        boolean enabled = prefs().getBoolean(KEY_BATTERY_TEST_ENABLED, false);
        if (mBatteryTestDesc != null) {
            mBatteryTestDesc.setText(!enabled
                    ? R.string.settings_battery_test_switch_desc_off
                    : isStandbyMode()
                            ? R.string.settings_battery_test_switch_desc_standby
                            : R.string.settings_battery_test_switch_desc_on);
        }
        if (mBatteryTestOptions != null) {
            mBatteryTestOptions.setVisibility(enabled ? View.VISIBLE : View.GONE);
        }
        if (mBatteryTestHint != null) {
            mBatteryTestHint.setVisibility(enabled ? View.VISIBLE : View.GONE);
        }
        refreshBatteryTestHint();
        refreshBatteryTestSessionUi();
    }

    private String batteryTestMode() {
        return prefs().getString(KEY_BATTERY_TEST_MODE, "idle");
    }

    private boolean isStandbyMode() {
        return BatteryTestRecorder.isStandby(batteryTestMode());
    }

    private boolean isStandbySessionMode() {
        return BatteryTestRecorder.isStandby(prefs().getString(
                KEY_BATTERY_TEST_SESSION_MODE, batteryTestMode()));
    }

    private String batteryTestModeLabel(String mode) {
        if ("usage".equals(mode)) return "真实使用模拟";
        if (BatteryTestRecorder.isStandby(mode)) return "息屏待机测试";
        return "待机/静止亮屏";
    }

    private String batteryTestCheckText() {
        return isStandbyMode()
                ? getString(R.string.settings_battery_test_standby_check)
                : "我会保持亮屏并尽量不操作（真实使用模式按提示操作）";
    }

    /** 按开关与所选模式显示使用说明和所需时间。 */
    private void refreshBatteryTestHint() {
        if (mBatteryTestHint == null) return;
        boolean enabled = mBatteryTestSwitch != null && mBatteryTestSwitch.isChecked();
        if (!enabled) {
            mBatteryTestHint.setText(R.string.settings_battery_test_hint_off);
            return;
        }
        if ("usage".equals(batteryTestMode())) {
            mBatteryTestHint.setText(R.string.settings_battery_test_hint_usage);
        } else if (isStandbyMode()) {
            mBatteryTestHint.setText(R.string.settings_battery_test_hint_standby);
        } else {
            mBatteryTestHint.setText(R.string.settings_battery_test_hint_idle);
        }
    }

    // ==================================================================
    // 耗电测试会话：开始/阶段/结束/导出（不清理系统电池历史）
    // ==================================================================

    private boolean isBatteryTestRunning() {
        return prefs().getBoolean(KEY_BATTERY_TEST_SESSION_RUNNING, false);
    }

    private long batteryTestSegmentMillis() {
        int minutes = prefs().getInt(KEY_BATTERY_TEST_SEGMENT_MIN,
                (int) BatteryTestRecorder.defaultMinutes(batteryTestMode()));
        if (minutes < BatteryTestRecorder.MIN_MINUTES || minutes > BatteryTestRecorder.MAX_MINUTES) {
            minutes = (int) BatteryTestRecorder.defaultMinutes(batteryTestMode());
        }
        return minutes * 60_000L;
    }

    private boolean isScreenInteractive() {
        return BatteryTestAlarmReceiver.isInteractive(this);
    }

    private int batteryPlugged() {
        return BatteryTestAlarmReceiver.plugged(this);
    }

    /** 统一快照：充电、电量、温度、亮屏、亮度、当前实际是否上色。 */
    private String batterySnapshot() {
        String snap = BatteryTestAlarmReceiver.snapshot(this);
        if (snap.contains("interactive=false") && isBatteryTestRunning()) {
            prefs().edit().putBoolean(KEY_BATTERY_TEST_SESSION_SCREEN_OFF_SEEN, true).apply();
        }
        return snap;
    }

    private String batteryTestChecks() {
        return "unplugged=" + (mBatteryTestUnpluggedBox != null && mBatteryTestUnpluggedBox.isChecked())
                + " hotspot=" + (mBatteryTestHotspotBox != null && mBatteryTestHotspotBox.isChecked())
                + " keepScreen=" + (mBatteryTestScreenBox != null && mBatteryTestScreenBox.isChecked())
                + " screenPolicy=" + (isStandbyMode() ? "standby" : "screen-on");
    }

    private void appendBatteryTestLog(String event, String detail) {
        String old = prefs().getString(KEY_BATTERY_TEST_SESSION_LOG, "");
        prefs().edit().putString(KEY_BATTERY_TEST_SESSION_LOG,
                old + BatteryTestRecorder.line(event, detail) + "\n").apply();
    }

    private void startBatteryTestSession() {
        if (isBatteryTestRunning()) return;
        String mode = batteryTestMode();
        long fallback = BatteryTestRecorder.defaultMinutes(mode);
        long minutes = BatteryTestRecorder.clampMinutes(
                mBatteryTestMinutesInput == null ? null : mBatteryTestMinutesInput.getText().toString(),
                fallback);
        if (mBatteryTestMinutesInput != null) {
            mBatteryTestMinutesInput.setText(String.valueOf(minutes));
        }
        long now = System.currentTimeMillis();
        String id = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date(now));
        boolean plugged = batteryPlugged() > 0;
        boolean interactive = isScreenInteractive();
        String startSnapshot = batterySnapshot();
        String checks = batteryTestChecks();
        String header = BatteryTestRecorder.header(id, mode, minutes,
                Build.MODEL + "/" + Build.DEVICE,
                BuildConfig.VERSION_NAME + "/vc" + BuildConfig.VERSION_CODE);
        prefs().edit()
                .putBoolean(KEY_BATTERY_TEST_ENABLED, true)
                .putLong(KEY_BATTERY_TEST_SESSION_START_MS, now)
                .putBoolean(KEY_BATTERY_TEST_SESSION_RUNNING, true)
                .putString(KEY_BATTERY_TEST_SESSION_ID, id)
                .putString(KEY_BATTERY_TEST_SESSION_MODE, mode)
                .putInt(KEY_BATTERY_TEST_SEGMENT_MIN, (int) minutes)
                .putInt(KEY_BATTERY_TEST_SESSION_MIN, (int) minutes)
                .putString(KEY_BATTERY_TEST_SESSION_PHASE, BatteryTestRecorder.PHASE_TINTED)
                .putLong(KEY_BATTERY_TEST_SESSION_PHASE_START_MS, now)
                .putLong(KEY_BATTERY_TEST_SESSION_ON_MS, 0L)
                .putLong(KEY_BATTERY_TEST_SESSION_OFF_MS, 0L)
                .putBoolean(KEY_BATTERY_TEST_SESSION_START_PLUGGED, plugged)
                .putBoolean(KEY_BATTERY_TEST_SESSION_START_INTERACTIVE, interactive)
                .putBoolean(KEY_BATTERY_TEST_SESSION_START_UNPLUGGED_CHECK,
                        mBatteryTestUnpluggedBox != null && mBatteryTestUnpluggedBox.isChecked())
                .putBoolean(KEY_BATTERY_TEST_SESSION_START_HOTSPOT_CHECK,
                        mBatteryTestHotspotBox != null && mBatteryTestHotspotBox.isChecked())
                .putBoolean(KEY_BATTERY_TEST_SESSION_START_SCREEN_CHECK,
                        mBatteryTestScreenBox != null && mBatteryTestScreenBox.isChecked())
                .putString(KEY_BATTERY_TEST_SESSION_START_SNAPSHOT, startSnapshot)
                .putString(KEY_BATTERY_TEST_SESSION_LOG, header)
                .putString(KEY_BATTERY_TEST_SESSION_PATH, "")
                .putBoolean(KEY_BATTERY_TEST_SESSION_SCREEN_OFF_SEEN, false)
                .putBoolean(KEY_BATTERY_TEST_SESSION_TINT_APPLY_FAILED, false)
                .putInt(KEY_BATTERY_TEST_SESSION_GUIDE_STEP, -1)
                .apply();
        appendBatteryTestLog("START", "mode=" + mode + " segment_min=" + minutes
                + " " + startSnapshot + " " + checks);
        appendBatteryTestLog("HISTORY_POLICY", "只读取 batterystats；不执行 --reset，不清空系统电池历史");
        boolean standby = BatteryTestRecorder.isStandby(mode);
        if (!standby) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        applyBatteryTestPhase(0, false, false, now);
        if (standby) {
            BatteryTestAlarmReceiver.scheduleNext(this);
        } else {
            BatteryTestAlarmReceiver.cancel(this);
            mBatteryTestHandler.removeCallbacks(mBatteryTestTick);
            mBatteryTestHandler.postDelayed(mBatteryTestTick, 10_000L);
        }
        refreshBatteryTestSessionUi();
        Toast.makeText(this, "测试已开始；两段完成后自动结束，也可手动结束。", Toast.LENGTH_LONG).show();
    }

    /** 切换阶段；dueMs 是计划时间，用于 App 被挂起后按时间轴补齐记录。 */
    private void applyBatteryTestPhase(int index, boolean auto, boolean reconciled, long dueMs) {
        if (!isBatteryTestRunning()) return;
        long now = dueMs > 0 ? dueMs : System.currentTimeMillis();
        String oldPhase = prefs().getString(KEY_BATTERY_TEST_SESSION_PHASE,
                BatteryTestRecorder.PHASE_TINTED);
        if (index == 1 && BatteryTestRecorder.PHASE_PLAIN.equals(oldPhase)) return;
        long oldStart = prefs().getLong(KEY_BATTERY_TEST_SESSION_PHASE_START_MS, now);
        long elapsed = Math.max(0L, now - oldStart);
        long onMs = prefs().getLong(KEY_BATTERY_TEST_SESSION_ON_MS, 0L);
        long offMs = prefs().getLong(KEY_BATTERY_TEST_SESSION_OFF_MS, 0L);
        if (BatteryTestRecorder.PHASE_TINTED.equals(oldPhase)) onMs += elapsed;
        else offMs += elapsed;

        String phase = index == 0 ? BatteryTestRecorder.PHASE_TINTED : BatteryTestRecorder.PHASE_PLAIN;
        boolean tint = index == 0;
        prefs().edit()
                .putString(KEY_BATTERY_TEST_SESSION_PHASE, phase)
                .putLong(KEY_BATTERY_TEST_SESSION_PHASE_START_MS, now)
                .putLong(KEY_BATTERY_TEST_SESSION_ON_MS, onMs)
                .putLong(KEY_BATTERY_TEST_SESSION_OFF_MS, offMs)
                .putInt(KEY_BATTERY_TEST_SESSION_GUIDE_STEP, -1)
                .apply();
        appendBatteryTestLog("PHASE_SWITCH", "phase=" + phase + " auto=" + auto
                + " reconciled=" + reconciled + " " + batterySnapshot());
        applyStatusIconGradientConfig(tint, ok -> {
            boolean actual = ClockSecondsConfig.isStatusIconGradientEnabled(getContentResolver());
            if (!tint && actual) {
                prefs().edit().putBoolean(KEY_BATTERY_TEST_SESSION_TINT_APPLY_FAILED, true).apply();
            }
            appendBatteryTestLog("PHASE_APPLY", "phase=" + phase + " requested=" + (tint ? 1 : 0)
                    + " apply_ok=" + ok + " actual=" + (actual ? 1 : 0));
            refreshBatteryTestSessionUi();
        });
        refreshBatteryTestSessionUi();
    }

    private void checkBatteryTestSchedule(long now) {
        if (!isBatteryTestRunning()) return;
        if (isStandbySessionMode()) return;
        long seg = batteryTestSegmentMillis();
        long phaseStart = prefs().getLong(KEY_BATTERY_TEST_SESSION_PHASE_START_MS, now);
        if (now - phaseStart < seg) return;
        String phase = prefs().getString(KEY_BATTERY_TEST_SESSION_PHASE,
                BatteryTestRecorder.PHASE_TINTED);
        long due = phaseStart + seg;
        if (BatteryTestRecorder.PHASE_TINTED.equals(phase)) {
            applyBatteryTestPhase(1, true, false, due);
        } else {
            stopBatteryTestSession("auto_complete", due);
        }
    }

    /** App 被切走/进程被回收后，回来按时间轴补齐阶段；不依赖后台常驻。 */
    private void reconcileBatteryTestSession() {
        if (!BuildConfig.ENABLE_DIAGNOSTICS) return;
        if (!isBatteryTestRunning()) return;
        long now = System.currentTimeMillis();
        for (int guard = 0; guard < 4 && isBatteryTestRunning(); guard++) {
            long seg = batteryTestSegmentMillis();
            long start = prefs().getLong(KEY_BATTERY_TEST_SESSION_PHASE_START_MS, now);
            if (now - start < seg) break;
            String phase = prefs().getString(KEY_BATTERY_TEST_SESSION_PHASE,
                    BatteryTestRecorder.PHASE_TINTED);
            long due = start + seg;
            if (BatteryTestRecorder.PHASE_TINTED.equals(phase)) {
                applyBatteryTestPhase(1, true, true, due);
            } else {
                stopBatteryTestSession("auto_complete", due);
            }
        }
        if (isBatteryTestRunning()) {
            if (isStandbySessionMode()) {
                BatteryTestAlarmReceiver.scheduleNext(this);
            }
            mBatteryTestHandler.removeCallbacks(mBatteryTestTick);
            mBatteryTestHandler.postDelayed(mBatteryTestTick, 10_000L);
        }
    }

    private void stopBatteryTestSession(String reason, long endMs) {
        if (!isBatteryTestRunning()) return;
        BatteryTestAlarmReceiver.cancel(this);
        long now = endMs > 0 ? endMs : System.currentTimeMillis();
        long startMs = prefs().getLong(KEY_BATTERY_TEST_SESSION_START_MS, now);
        long seg = batteryTestSegmentMillis();
        String phase = prefs().getString(KEY_BATTERY_TEST_SESSION_PHASE,
                BatteryTestRecorder.PHASE_TINTED);
        long phaseStart = prefs().getLong(KEY_BATTERY_TEST_SESSION_PHASE_START_MS, now);
        long onMs = prefs().getLong(KEY_BATTERY_TEST_SESSION_ON_MS, 0L);
        long offMs = prefs().getLong(KEY_BATTERY_TEST_SESSION_OFF_MS, 0L);
        long elapsed = Math.max(0L, now - phaseStart);
        if (BatteryTestRecorder.PHASE_TINTED.equals(phase)) onMs += elapsed;
        else offMs += elapsed;

        boolean startPlugged = prefs().getBoolean(KEY_BATTERY_TEST_SESSION_START_PLUGGED, false);
        boolean endPlugged = batteryPlugged() > 0;
        boolean startInteractive = prefs().getBoolean(
                KEY_BATTERY_TEST_SESSION_START_INTERACTIVE, false);
        boolean endInteractive = isScreenInteractive();
        boolean checkedUnplugged = prefs().getBoolean(
                KEY_BATTERY_TEST_SESSION_START_UNPLUGGED_CHECK, false);
        boolean checkedHotspot = prefs().getBoolean(
                KEY_BATTERY_TEST_SESSION_START_HOTSPOT_CHECK, false);
        boolean checkedScreen = prefs().getBoolean(
                KEY_BATTERY_TEST_SESSION_START_SCREEN_CHECK, false);
        boolean tintAtEnd = ClockSecondsConfig.isStatusIconGradientEnabled(getContentResolver());
        boolean screenOffSeen = prefs().getBoolean(KEY_BATTERY_TEST_SESSION_SCREEN_OFF_SEEN, false);
        boolean tintApplyFailed = prefs().getBoolean(KEY_BATTERY_TEST_SESSION_TINT_APPLY_FAILED, false);
        boolean standby = isStandbySessionMode();
        long minMs = seg * 80L / 100L;
        List<String> invalid;
        if (standby) {
            invalid = BatteryTestRecorder.standbyInvalidReasons(startPlugged, endPlugged,
                    checkedUnplugged, checkedHotspot, screenOffSeen, tintAtEnd,
                    tintApplyFailed, onMs, offMs, minMs);
        } else {
            invalid = new ArrayList<>();
            if (startPlugged || endPlugged) invalid.add("充电状态不符");
            if (!checkedUnplugged) invalid.add("开始前未确认断开充电");
            if (!checkedHotspot) invalid.add("未确认关闭个人热点");
            if (!checkedScreen) invalid.add("未确认保持亮屏");
            if (!startInteractive || !endInteractive) invalid.add("屏幕非亮屏");
            if (onMs < minMs) invalid.add("上色段不足计划时长");
            if (offMs < minMs) invalid.add("不上色段不足计划时长");
            if (tintAtEnd) invalid.add("结束时仍处于上色状态");
        }

        String endSnapshot = batterySnapshot();
        appendBatteryTestLog("END", "reason=" + reason + " " + endSnapshot
                + " total_ms=" + (now - startMs) + " on_ms=" + onMs + " off_ms=" + offMs
                + " tint_at_end=" + (tintAtEnd ? 1 : 0));
        LinkedHashMap<String, String> summary = new LinkedHashMap<>();
        summary.put("conclusion", invalid.isEmpty() ? "有效" : "无效");
        summary.put("invalid_reasons", invalid.isEmpty() ? "无" : TextUtils.join("；", invalid));
        summary.put("reason", reason);
        summary.put("mode", prefs().getString(KEY_BATTERY_TEST_SESSION_MODE,
                BatteryTestRecorder.PHASE_TINTED));
        summary.put("segment_minutes", String.valueOf(seg / 60_000L));
        summary.put("total_elapsed", BatteryTestRecorder.formatElapsed(now - startMs));
        summary.put("tinted_elapsed", BatteryTestRecorder.formatElapsed(onMs));
        summary.put("plain_elapsed", BatteryTestRecorder.formatElapsed(offMs));
        summary.put("start_plugged", String.valueOf(startPlugged));
        summary.put("end_plugged", String.valueOf(endPlugged));
        summary.put("start_interactive", String.valueOf(startInteractive));
        summary.put("end_interactive", String.valueOf(endInteractive));
        summary.put("screen_off_seen", String.valueOf(screenOffSeen));
        summary.put("tint_apply_failed", String.valueOf(tintApplyFailed));
        summary.put("screen_policy", standby ? "standby" : "screen-on");
        summary.put("start_snapshot", prefs().getString(
                KEY_BATTERY_TEST_SESSION_START_SNAPSHOT, ""));
        summary.put("end_snapshot", endSnapshot);
        summary.put("history_policy", "只读取 batterystats；未执行 --reset");
        String oldLog = prefs().getString(KEY_BATTERY_TEST_SESSION_LOG, "");
        prefs().edit()
                .putBoolean(KEY_BATTERY_TEST_SESSION_RUNNING, false)
                .putLong(KEY_BATTERY_TEST_SESSION_ON_MS, onMs)
                .putLong(KEY_BATTERY_TEST_SESSION_OFF_MS, offMs)
                .putString(KEY_BATTERY_TEST_SESSION_LOG, oldLog + BatteryTestRecorder.summary(summary))
                .apply();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        mBatteryTestHandler.removeCallbacks(mBatteryTestTick);
        refreshBatteryTestSessionUi();
        Toast.makeText(this, invalid.isEmpty()
                ? "测试结束：记录有效，可导出。" : "测试结束：记录标记为无效，原因已写入文件。",
                Toast.LENGTH_LONG).show();
    }

    /** 刷新控制区状态、剩余时间和真实使用节奏提示。 */
    private void refreshBatteryTestSessionUi() {
        if (mBatteryTestSessionBox == null) return;
        boolean enabled = prefs().getBoolean(KEY_BATTERY_TEST_ENABLED, false);
        mBatteryTestSessionBox.setVisibility(enabled ? View.VISIBLE : View.GONE);
        if (!enabled) return;

        boolean running = isBatteryTestRunning();
        if (mBatteryTestSwitch != null) mBatteryTestSwitch.setEnabled(!running);
        if (mBatteryTestModeGroup != null) {
            for (int i = 0; i < mBatteryTestModeGroup.getChildCount(); i++) {
                mBatteryTestModeGroup.getChildAt(i).setEnabled(!running);
            }
        }
        if (mBatteryTestMinutesInput != null) mBatteryTestMinutesInput.setEnabled(!running);
        if (mBatteryTestUnpluggedBox != null) mBatteryTestUnpluggedBox.setEnabled(!running);
        if (mBatteryTestHotspotBox != null) mBatteryTestHotspotBox.setEnabled(!running);
        if (mBatteryTestScreenBox != null) mBatteryTestScreenBox.setEnabled(!running);
        if (mBatteryTestStartBtn != null) {
            mBatteryTestStartBtn.setVisibility(running ? View.GONE : View.VISIBLE);
            mBatteryTestStartBtn.setEnabled(!running);
        }
        String phase = prefs().getString(KEY_BATTERY_TEST_SESSION_PHASE,
                BatteryTestRecorder.PHASE_TINTED);
        if (mBatteryTestNextBtn != null) {
            boolean show = running && !isStandbySessionMode()
                    && BatteryTestRecorder.PHASE_TINTED.equals(phase);
            mBatteryTestNextBtn.setVisibility(show ? View.VISIBLE : View.GONE);
            mBatteryTestNextBtn.setText("切到不上色段");
        }
        if (mBatteryTestEndBtn != null) {
            mBatteryTestEndBtn.setVisibility(running ? View.VISIBLE : View.GONE);
        }
        String log = prefs().getString(KEY_BATTERY_TEST_SESSION_LOG, "");
        if (mBatteryTestExportBtn != null) {
            mBatteryTestExportBtn.setEnabled(log != null && !log.isEmpty());
        }

        if (running) {
            long seg = batteryTestSegmentMillis();
            long start = prefs().getLong(KEY_BATTERY_TEST_SESSION_START_MS,
                    System.currentTimeMillis());
            long phaseStart = prefs().getLong(KEY_BATTERY_TEST_SESSION_PHASE_START_MS,
                    System.currentTimeMillis());
            long now = System.currentTimeMillis();
            long remain = Math.max(0L, seg - (now - phaseStart));
            String mode = batteryTestModeLabel(prefs().getString(
                    KEY_BATTERY_TEST_SESSION_MODE, batteryTestMode()));
            mBatteryTestSessionView.setText("进行中｜" + mode + "｜"
                    + BatteryTestRecorder.phaseLabel(phase) + "\n"
                    + "总时长 " + BatteryTestRecorder.formatElapsed(now - start)
                    + "；本段剩余 " + BatteryTestRecorder.formatElapsed(remain)
                    + "（每段 " + (seg / 60_000L) + " 分钟）\n"
                    + batterySnapshot());
            refreshBatteryTestGuide(phase, now - phaseStart);
        } else {
            long last = log == null ? 0L : log.length();
            mBatteryTestSessionView.setText(last > 0
                    ? "未运行。上次记录已保留，可点「导出记录」。"
                    : "未开始。上色段 → 不上色段，每段时长可改；开始后按时间自动切换。");
            if (mBatteryTestGuideView != null) {
                mBatteryTestGuideView.setText("开始后此处显示当前阶段、剩余时间和真实使用节奏提示。");
            }
        }
        String saved = prefs().getString(KEY_BATTERY_TEST_SESSION_PATH, "");
        if (mBatteryTestPathView != null) {
            mBatteryTestPathView.setText(saved == null || saved.isEmpty()
                    ? "保存位置：尚未导出" : "测试记录：" + saved);
        }
    }

    private void refreshBatteryTestGuide(String phase, long elapsedInPhase) {
        if (mBatteryTestGuideView == null) return;
        String mode = prefs().getString(KEY_BATTERY_TEST_SESSION_MODE,
                BatteryTestRecorder.PHASE_TINTED);
        if ("usage".equals(mode)) {
            int step = BatteryTestRecorder.usageStepIndex(elapsedInPhase);
            int old = prefs().getInt(KEY_BATTERY_TEST_SESSION_GUIDE_STEP, -1);
            if (step != old) {
                prefs().edit().putInt(KEY_BATTERY_TEST_SESSION_GUIDE_STEP, step).apply();
                appendBatteryTestLog("GUIDE", "step=" + step + " prompt="
                        + BatteryTestRecorder.usagePrompt(step) + " phase=" + phase);
            }
            mBatteryTestGuideView.setText("真实使用节奏（每 10 分钟换一步，两段保持同样操作）：\n"
                    + "第 " + (step + 1) + " 步：" + BatteryTestRecorder.usagePrompt(step)
                    + "\n当前阶段：" + BatteryTestRecorder.phaseLabel(phase)
                    + "；请保持亮屏并尽量贴近日常。");
        } else if (BatteryTestRecorder.isStandby(mode)) {
            mBatteryTestGuideView.setText("息屏待机：开始后直接锁屏睡觉，不要操作手机；"
                    + "段末由一次精确闹钟自动切换，结束后自动恢复不上色。"
                    + "\n当前阶段：" + BatteryTestRecorder.phaseLabel(phase)
                    + "；系统会在 SCREEN_OFF / SCREEN_ON 时写入快照。\n" + batterySnapshot());
        } else {
            mBatteryTestGuideView.setText("静止亮屏：不要操作，保持屏幕点亮；每段结束会自动切换。"
                    + "\n当前阶段：" + BatteryTestRecorder.phaseLabel(phase)
                    + "。若自动切换未发生，可点「切到不上色段」。");
        }
    }

    private void saveBatteryTestLogToDownloads() {
        String log = prefs().getString(KEY_BATTERY_TEST_SESSION_LOG, "");
        if (log == null || log.isEmpty()) {
            Toast.makeText(this, "还没有测试记录", Toast.LENGTH_SHORT).show();
            return;
        }
        String id = prefs().getString(KEY_BATTERY_TEST_SESSION_ID, "session");
        String name = "ClockSeconds-battery-" + safeFileName(id) + ".txt";
        String path = saveTextToDownloads(name, log, mBatteryTestPathView, "测试记录：");
        if (path != null) {
            prefs().edit().putString(KEY_BATTERY_TEST_SESSION_PATH, path).apply();
        }
    }

    /** 把文本写入公共 Download/ClockSeconds，返回人类可读路径。 */
    private String saveTextToDownloads(String name, String content, TextView pathView, String label) {
        try {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            values.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
            values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/ClockSeconds");
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            ContentResolver cr = getContentResolver();
            Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new IllegalStateException("无法创建下载文件");
            OutputStream os = cr.openOutputStream(uri);
            if (os == null) throw new IllegalStateException("无法写入下载文件");
            try {
                os.write(content.getBytes("UTF-8"));
                os.flush();
            } finally {
                os.close();
            }
            values.clear();
            values.put(MediaStore.MediaColumns.IS_PENDING, 0);
            cr.update(uri, values, null, null);
            String path = "内部存储/" + Environment.DIRECTORY_DOWNLOADS + "/ClockSeconds/" + name;
            if (pathView != null) pathView.setText(label + path);
            Toast.makeText(this, "已保存到下载目录", Toast.LENGTH_SHORT).show();
            return path;
        } catch (Throwable t) {
            Toast.makeText(this, "保存失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
            return null;
        }
    }

    // ==================================================================
    // 时间后缀：周几 / 时段
    // ==================================================================

    /**
     * 「时间前后缀」卡片：默认关闭。标题行右侧开关控制总开关；卡片上直接放
     * 「时段 | 周几 | 年月日 | 自定义」四选一页签（点页签即选中并自动打开），
     * 以及「时间前面 / 时间后面」「正常 / 较小」两组切换。
     */
    private void buildMarkSection(LinearLayout card) {
        mCfgMarkOn = ClockSecondsConfig.isMarkEnabled(getContentResolver());
        mCfgMarkMode = ClockSecondsConfig.getMarkMode(getContentResolver());
        mCfgMarkPeriods = ClockSecondsConfig.getMarkPeriodsCsv(getContentResolver());
        mCfgMarkPosition = ClockSecondsConfig.getMarkPosition(getContentResolver());
        ClockSecondsConfig.migrateMarkSlots(getContentResolver());
        mCfgMarkPrefixMode = ClockSecondsConfig.getMarkPrefixMode(getContentResolver());
        mCfgMarkSuffixMode = ClockSecondsConfig.getMarkSuffixMode(getContentResolver());
        // vc796: old migration left suffix=时段 with no chosen content; clear ghost before building UI.
        boolean markSlotRepaired = false;
        if (mCfgMarkPrefixMode == ClockSecondsConfig.MARK_SLOT_NONE
                && mCfgMarkSuffixMode == ClockSecondsConfig.MARK_MODE_PERIOD
                && mCfgMarkMode != ClockSecondsConfig.MARK_MODE_PERIOD) {
            mCfgMarkSuffixMode = ClockSecondsConfig.MARK_SLOT_NONE;
            markSlotRepaired = true;
        }
        mCfgMarkPercent = ClockSecondsConfig.getMarkSizePercent(getContentResolver());
        mMarkSizePending = mCfgMarkPercent;
        mCfgMarkCustom = ClockSecondsConfig.getMarkCustomText(getContentResolver());
        mCfgMarkCustomBefore = ClockSecondsConfig.getMarkCustomTextBefore(getContentResolver());
        mCfgMarkColor = ClockSecondsConfig.isMarkColorEnabled(getContentResolver());
        mCfgMarkHideWhenSecondsOff = ClockSecondsConfig.isMarkHiddenWhenSecondsOff(getContentResolver());

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText(R.string.settings_mark_title);
        title.setTextSize(15f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(text());
        titleRow.addView(title);

        TextView badge = new TextView(this);
        badge.setText(R.string.settings_digit_new);
        badge.setTextSize(9f);
        badge.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        badge.setTextColor(accent());
        badge.setPadding(dp(6), dp(1), dp(6), dp(1));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(999));
        badgeBg.setColor(night ? 0xFF3A2F5C : 0xFFE7DFFF);
        badge.setBackground(badgeBg);
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeLp.leftMargin = dp(6);
        badge.setLayoutParams(badgeLp);
        titleRow.addView(badge);

        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        titleRow.addView(spacer);

        mMarkSwitch = new Switch(this);
        mMarkSwitch.setChecked(mCfgMarkOn);
        styleSwitch(mMarkSwitch);
        mMarkSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (mMarkSyncing) {
                return;
            }
            mCfgMarkOn = checked;
            applyMarkConfig();
        });
        titleRow.addView(mMarkSwitch);
        card.addView(titleRow);

        // 内容五选一：与数字颜色卡的单色 / 渐变页签同款，直接在卡片上选。
        LinearLayout markTrack = new LinearLayout(this);
        markTrack.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams mtlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mtlp.topMargin = dp(10);
        markTrack.setLayoutParams(mtlp);
        GradientDrawable markTrackBg = new GradientDrawable();
        markTrackBg.setCornerRadius(dp(999));
        markTrackBg.setColor(night ? 0xFF2A2340 : 0xFFF1EDFB);
        markTrack.setBackground(markTrackBg);
        markTrack.setPadding(dp(3), dp(3), dp(3), dp(3));
        mMarkTabPeriod = makeTab(getString(R.string.settings_mark_mode_period));
        mMarkTabWeekday = makeTab(getString(R.string.settings_mark_mode_weekday));
        mMarkTabDate = makeTab(getString(R.string.settings_mark_mode_date));
        mMarkTabLunar = makeTab(getString(R.string.settings_mark_mode_lunar));
        mMarkTabCustom = makeTab(getString(R.string.settings_mark_mode_custom));
        TextView[] contentTabs = {mMarkTabPeriod, mMarkTabWeekday, mMarkTabDate,
                mMarkTabLunar, mMarkTabCustom};
        for (int i = 0; i < contentTabs.length; i++) {
            contentTabs[i].setTag(PressTiltEffect.NO_TILT_TAG);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) {
                lp.leftMargin = dp(3);
            }
            contentTabs[i].setLayoutParams(lp);
            markTrack.addView(contentTabs[i]);
        }
        mMarkTabPeriod.setOnClickListener(v -> selectMarkMode(ClockSecondsConfig.MARK_MODE_PERIOD));
        mMarkTabWeekday.setOnClickListener(v -> selectMarkMode(ClockSecondsConfig.MARK_MODE_WEEKDAY));
        mMarkTabDate.setOnClickListener(v -> selectMarkMode(ClockSecondsConfig.MARK_MODE_DATE));
        mMarkTabLunar.setOnClickListener(v -> selectMarkMode(ClockSecondsConfig.MARK_MODE_LUNAR));
        mMarkTabCustom.setOnClickListener(v -> selectMarkMode(ClockSecondsConfig.MARK_MODE_CUSTOM));
        mMarkTabsView = markTrack;
        card.addView(markTrack);

        // 位置：文字在时间前面 / 后面。
        addMarkCaption(card, getString(R.string.settings_mark_position_label));
        mMarkPositionTrack = makeMarkToggleTrack();
        mMarkPosBefore = makeTab(getString(R.string.settings_mark_position_before));
        mMarkPosAfter = makeTab(getString(R.string.settings_mark_position_after));
        // vc709: 删除「前后都有」第三档，只保留前缀 / 后缀两个槽位按钮。
        addMarkToggleTab(mMarkPositionTrack, mMarkPosBefore, 0);
        addMarkToggleTab(mMarkPositionTrack, mMarkPosAfter, 3);
        mMarkPosBefore.setTag(PressTiltEffect.NO_TILT_TAG);
        mMarkPosAfter.setTag(PressTiltEffect.NO_TILT_TAG);
        mMarkPosBefore.setOnClickListener(v -> assignMarkSlot(true));
        mMarkPosAfter.setOnClickListener(v -> assignMarkSlot(false));
        card.addView(mMarkPositionTrack);

        // 字号（vc596/vc602）：滑块上方只有这一行标题，100% = 与状态栏时间同大。
        // 旧版这里另有一个 addMarkCaption，和下方 sizeRow 的标题重复，已删。
        LinearLayout sizeRow = new LinearLayout(this);
        sizeRow.setOrientation(LinearLayout.HORIZONTAL);
        sizeRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams sizeRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sizeRowLp.topMargin = dp(10);
        sizeRow.setLayoutParams(sizeRowLp);
        TextView sizeCaption = new TextView(this);
        sizeCaption.setText(R.string.settings_mark_size_label);
        sizeCaption.setTextSize(11f);
        sizeCaption.setTextColor(text2());
        sizeRow.addView(sizeCaption, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        mMarkSizeValue = new TextView(this);
        mMarkSizeValue.setTextSize(12f);
        mMarkSizeValue.setTextColor(accent());
        mMarkSizeValue.setGravity(Gravity.END);
        sizeRow.addView(mMarkSizeValue);
        mMarkSizeRow = sizeRow;
        card.addView(sizeRow);
        mMarkSizeSlider = makeMarkSizeSlider();
        mMarkSizeValue.setText(mCfgMarkPercent + "%");
        mMarkSizeSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int percent = ClockSecondsConfig.clampMarkSizePercent(
                        ClockSecondsConfig.MARK_SIZE_PERCENT_MIN + progress);
                if (mMarkSizeValue != null) {
                    mMarkSizeValue.setText(percent + "%");
                }
                if (fromUser) {
                    mMarkSizePending = percent;
                    scheduleMarkSizeCommit();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
                mMarkSizeTracking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                mMarkSizeTracking = false;
                if (mMarkSizeCommit != null) {
                    mMarkSizeHandler.removeCallbacks(mMarkSizeCommit);
                    mMarkSizeCommit = null;
                }
                mMarkSizeLastApply = android.os.SystemClock.uptimeMillis();
                applyMarkSizePercent(mMarkSizePending);
            }
        });
        card.addView(mMarkSizeSlider);

        // 显示颜色：默认关闭；开启后渐变时间整排一起渐变，单色时间取时间颜色。
        LinearLayout colorRow = new LinearLayout(this);
        colorRow.setOrientation(LinearLayout.HORIZONTAL);
        colorRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams colorLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        colorLp.topMargin = dp(10);
        colorRow.setLayoutParams(colorLp);
        TextView colorTitle = new TextView(this);
        colorTitle.setText(R.string.settings_mark_color_label);
        colorTitle.setTextSize(13f);
        colorTitle.setTextColor(text());
        colorRow.addView(colorTitle);
        View colorSpacer = new View(this);
        colorSpacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        colorRow.addView(colorSpacer);
        mMarkColorSwitch = new Switch(this);
        mMarkColorSwitch.setChecked(mCfgMarkColor);
        styleSwitch(mMarkColorSwitch);
        mMarkColorSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (mMarkSyncing) {
                return;
            }
            mCfgMarkColor = checked;
            applyMarkConfig();
        });
        colorRow.addView(mMarkColorSwitch);
        card.addView(colorRow);

        // vc811: 显秒关闭时隐藏前后缀内容页；默认关闭，保持旧行为。
        LinearLayout hideRow = new LinearLayout(this);
        hideRow.setOrientation(LinearLayout.HORIZONTAL);
        hideRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hideLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hideLp.topMargin = dp(10);
        hideRow.setLayoutParams(hideLp);
        TextView hideTitle = new TextView(this);
        hideTitle.setText(R.string.settings_mark_hide_when_seconds_off);
        hideTitle.setTextSize(13f);
        hideTitle.setTextColor(text());
        hideRow.addView(hideTitle);
        View hideSpacer = new View(this);
        hideSpacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        hideRow.addView(hideSpacer);
        mMarkHideWhenSecondsOffSwitch = new Switch(this);
        mMarkHideWhenSecondsOffSwitch.setChecked(mCfgMarkHideWhenSecondsOff);
        styleSwitch(mMarkHideWhenSecondsOffSwitch);
        mMarkHideWhenSecondsOffSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (mMarkSyncing) {
                return;
            }
            mCfgMarkHideWhenSecondsOff = checked;
            applyMarkConfig();
        });
        hideRow.addView(mMarkHideWhenSecondsOffSwitch);
        card.addView(hideRow);

        // 自定义文字（仅选中「自定义」时显示）：输入即生效，失焦/收起输入法时提交。
        mMarkCustomRow = new LinearLayout(this);
        mMarkCustomRow.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams crlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        crlp.topMargin = dp(8);
        mMarkCustomRow.setLayoutParams(crlp);
        // vc599: 自定义文字分「时间前面 / 时间后面」两套，各自独立保存；当前位置用哪套就显示哪套。
        mMarkCustomRow.addView(makeMarkCustomCaption(R.string.settings_mark_position_before));
        mMarkCustomInputBefore = createMarkCustomInput(mCfgMarkCustomBefore, true);
        mMarkCustomRow.addView(mMarkCustomInputBefore);
        mMarkCustomRow.addView(makeMarkCustomCaption(R.string.settings_mark_position_after));
        mMarkCustomInput = createMarkCustomInput(mCfgMarkCustom, false);
        mMarkCustomRow.addView(mMarkCustomInput);
        card.addView(mMarkCustomRow);

        // 输入法收起（返回键 / 点空白）后 EditText 仍可能持有焦点，光标会继续闪。
        // 监听根布局高度差：键盘从“显示”变“隐藏”时主动清焦点并隐藏光标。
        try {
            final View root = findViewById(android.R.id.content);
            final int imeThreshold = dp(150);
            final boolean[] imeShown = {false};
            root.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
                try {
                    android.graphics.Rect visible = new android.graphics.Rect();
                    root.getWindowVisibleDisplayFrame(visible);
                    int hidden = root.getRootView().getHeight() - visible.bottom;
                    boolean shown = hidden > imeThreshold;
                    if (imeShown[0] && !shown) {
                        for (EditText input : new EditText[]{mMarkCustomInput, mMarkCustomInputBefore}) {
                            if (input != null && input.hasFocus()) {
                                input.clearFocus();
                                input.setCursorVisible(false);
                            }
                        }
                    }
                    imeShown[0] = shown;
                } catch (Throwable ignored) {
                }
            });
        } catch (Throwable ignored) {
        }

        mMarkSummary = new TextView(this);
        mMarkSummary.setTextSize(11f);
        mMarkSummary.setTextColor(text2());
        mMarkSummary.setPadding(0, dp(8), 0, 0);
        card.addView(mMarkSummary);

        syncMarkCard();
        if (markSlotRepaired) applyMarkConfig();
    }

    /** 小标题：位置 / 字号。 */
    private void addMarkCaption(LinearLayout card, String label) {
        TextView caption = new TextView(this);
        caption.setText(label);
        caption.setTextSize(11f);
        caption.setTextColor(text2());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        caption.setLayoutParams(lp);
        card.addView(caption);
    }

    /** 位置 / 字号共用的圆角浅底两段式轨道。 */
    private LinearLayout makeMarkToggleTrack() {
        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(5);
        track.setLayoutParams(lp);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(999));
        bg.setColor(night ? 0xFF2A2340 : 0xFFF1EDFB);
        track.setBackground(bg);
        track.setPadding(dp(3), dp(3), dp(3), dp(3));
        return track;
    }

    private void addMarkToggleTab(LinearLayout track, TextView tab, int leftMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(leftMarginDp);
        tab.setLayoutParams(lp);
        track.addView(tab);
    }

    /** vc599: 自定义输入框上方的小标题（复用「时间前面 / 时间后面」文案）。 */
    private TextView makeMarkCustomCaption(int textRes) {
        TextView caption = new TextView(this);
        caption.setText(textRes);
        caption.setTextSize(11f);
        caption.setTextColor(text2());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        caption.setLayoutParams(lp);
        return caption;
    }

    /** vc599: 建一个自定义文字输入框（前面 / 后面两套共用同一套外观与行为）。 */
    private EditText createMarkCustomInput(String text, final boolean before) {
        EditText input = new EditText(this);
        input.setTextSize(13f);
        input.setTextColor(text());
        input.setHintTextColor(text2());
        input.setHint(R.string.settings_mark_custom_hint);
        input.setSingleLine(true);
        input.setFilters(new android.text.InputFilter[]{
                new android.text.InputFilter.LengthFilter(ClockSecondsConfig.MARK_CUSTOM_MAX)});
        input.setPadding(dp(10), dp(8), dp(10), dp(8));
        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setCornerRadius(dp(10));
        inputBg.setColor(night ? 0xFF2A2340 : 0xFFF7F4FF);
        inputBg.setStroke(dp(1), night ? 0x33FFFFFF : 0x1A5B3FD6);
        input.setBackground(inputBg);
        mMarkCustomSyncing = true;
        input.setText(text == null ? "" : text);
        mMarkCustomSyncing = false;
        input.setCursorVisible(false);
        input.setOnFocusChangeListener((v, hasFocus) -> {
            input.setCursorVisible(hasFocus);
            if (!hasFocus) {
                commitMarkCustom();
                hideMarkKeyboard();
            }
        });
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        input.setOnEditorActionListener((v, actionId, event) -> {
            commitMarkCustom();
            input.clearFocus();
            input.setCursorVisible(false);
            hideMarkKeyboard();
            return true;
        });
        input.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }
            @Override public void onTextChanged(CharSequence s, int start, int before2, int count) {
                if (mMarkCustomSyncing) {
                    return;
                }
                String norm = ClockSecondsConfig.normalizeMarkCustomText(
                        s == null ? "" : s.toString());
                if (before) {
                    mCfgMarkCustomBefore = norm;
                } else {
                    mCfgMarkCustom = norm;
                }
                updateMarkSummary();
                scheduleMarkCustomCommit();
            }
            @Override public void afterTextChanged(android.text.Editable s) {
            }
        });
        return input;
    }

    /** 读取「时间前面」输入框并清洗。 */
    private String readMarkCustomInputBefore() {
        if (mMarkCustomInputBefore == null) {
            return mCfgMarkCustomBefore == null ? "" : mCfgMarkCustomBefore;
        }
        return ClockSecondsConfig.normalizeMarkCustomText(
                mMarkCustomInputBefore.getText().toString());
    }

    /** 读取输入框并清洗（输入过程中只更新缓存，不写盘）。 */
    private String readMarkCustomInput() {
        if (mMarkCustomInput == null) {
            return mCfgMarkCustom == null ? "" : mCfgMarkCustom;
        }
        return ClockSecondsConfig.normalizeMarkCustomText(
                mMarkCustomInput.getText().toString());
    }

    /** 输入中防抖提交：停止输入约 150ms 后立即生效，状态栏不再等失焦。 */
    private void scheduleMarkCustomCommit() {
        if (mMarkCustomCommit != null) {
            mMarkCustomHandler.removeCallbacks(mMarkCustomCommit);
        }
        mMarkCustomCommit = () -> {
            mMarkCustomCommit = null;
            if (mCfgMarkMode == ClockSecondsConfig.MARK_MODE_CUSTOM) {
                applyMarkConfig();
            }
        };
        mMarkCustomHandler.postDelayed(mMarkCustomCommit, 150);
    }

    /** 收起输入法，避免退出后光标还在闪。 */
    private void hideMarkKeyboard() {
        try {
            android.view.inputmethod.InputMethodManager imm =
                    (android.view.inputmethod.InputMethodManager)
                            getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null && mMarkCustomInput != null) {
                imm.hideSoftInputFromWindow(mMarkCustomInput.getWindowToken(), 0);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 输入框失焦：文字变化才提交，避免无谓 Secure 写入与时钟重绘。 */
    private void commitMarkCustom() {
        if (mMarkCustomCommit != null) {
            mMarkCustomHandler.removeCallbacks(mMarkCustomCommit);
            mMarkCustomCommit = null;
        }
        String text = readMarkCustomInput();
        String textBefore = readMarkCustomInputBefore();
        boolean changed = !text.equals(mCfgMarkCustom)
                || !textBefore.equals(mCfgMarkCustomBefore);
        if (!changed) {
            return;
        }
        mCfgMarkCustom = text;
        mCfgMarkCustomBefore = textBefore;
        applyMarkConfig();
    }

    /** 位置切换；点任意一项即视为要用前后缀并顺手打开总开关。 */
    /** vc600: 位置 → 文案资源（0 前 / 1 后 / 2 前后都有）。 */
    private int markPositionNameRes(int position) {
        if (position == ClockSecondsConfig.MARK_POSITION_BEFORE) {
            return R.string.settings_mark_position_before;
        }
        if (position == ClockSecondsConfig.MARK_POSITION_BOTH) {
            return R.string.settings_mark_position_both;
        }
        return R.string.settings_mark_position_after;
    }

    /** vc600: 当前位置下自定义文字是否为空（前后都有要两段都空）。 */
    private boolean isMarkCustomEmpty(int position) {
        boolean beforeEmpty = mCfgMarkCustomBefore == null || mCfgMarkCustomBefore.isEmpty();
        boolean afterEmpty = mCfgMarkCustom == null || mCfgMarkCustom.isEmpty();
        if (position == ClockSecondsConfig.MARK_POSITION_BEFORE) {
            return beforeEmpty;
        }
        if (position == ClockSecondsConfig.MARK_POSITION_BOTH) {
            return beforeEmpty && afterEmpty;
        }
        return afterEmpty;
    }

    private String modeName(int mode) {
        if (mode == ClockSecondsConfig.MARK_SLOT_NONE) {
            return getString(R.string.settings_mark_position_none);
        }
        if (mode == ClockSecondsConfig.MARK_MODE_WEEKDAY) {
            return getString(R.string.settings_mark_mode_weekday);
        }
        if (mode == ClockSecondsConfig.MARK_MODE_DATE) {
            return getString(R.string.settings_mark_mode_date);
        }
        if (mode == ClockSecondsConfig.MARK_MODE_LUNAR) {
            return getString(R.string.settings_mark_mode_lunar);
        }
        if (mode == ClockSecondsConfig.MARK_MODE_CUSTOM) {
            return getString(R.string.settings_mark_mode_custom);
        }
        return getString(R.string.settings_mark_mode_period);
    }

    /** vc608: 诊断里的时钟文本去掉零宽字符并限长，避免撑爆一屏。 */
    private String trimDiagText(String text) {
        if (text == null) {
            return "";
        }
        String s = text.replace(String.valueOf((char) 0x200B), "").trim();
        return s.length() > 32 ? s.substring(0, 32) + "…" : s;
    }

    /** vc709: 前缀 / 后缀各一个槽位；同一侧后设置的内容覆盖前一个。 */
    private void assignMarkSlot(boolean prefix) {
        mCfgMarkCustom = readMarkCustomInput();
        mCfgMarkCustomBefore = readMarkCustomInputBefore();
        int slotMode = prefix ? mCfgMarkPrefixMode : mCfgMarkSuffixMode;
        int assigned = slotMode == mCfgMarkMode
                ? ClockSecondsConfig.MARK_SLOT_NONE : mCfgMarkMode;
        if (prefix) mCfgMarkPrefixMode = assigned; else mCfgMarkSuffixMode = assigned;
        mCfgMarkOn = true;
        applyMarkConfig();
    }

    private void selectMarkPosition(int position) {
        mCfgMarkCustom = readMarkCustomInput();
        if (mCfgMarkPosition == position && mCfgMarkOn) {
            syncMarkCard();
            return;
        }
        mCfgMarkPosition = position;
        mCfgMarkOn = true;
        mCfgMarkCustom = readMarkCustomInput();
        mCfgMarkCustomBefore = readMarkCustomInputBefore();
        applyMarkConfig();
    }

    /** 字号变化：拖动时防抖生效，松手立刻提交。 */
    private void applyMarkSizePercent(int percent) {
        int clamped = ClockSecondsConfig.clampMarkSizePercent(percent);
        mCfgMarkCustom = readMarkCustomInput();
        mCfgMarkCustomBefore = readMarkCustomInputBefore();
        if (mCfgMarkPercent == clamped && mCfgMarkOn) {
            syncMarkCard();
            return;
        }
        mCfgMarkPercent = clamped;
        mCfgMarkOn = true;
        applyMarkConfig();
    }

    /**
     * vc597: 拖动中实时生效。
     *
     * <p>原来用 120ms 防抖——连续拖动时每次都被下一次取消，等于「停手才变」。
     * 现在改成节流：第一次变化立刻提交，之后每 {@link #MARK_SIZE_APPLY_THROTTLE_MS}
     * 最多提交一次；节流窗口内的最后一次变化会补发一次，保证最终值一定落盘。</p>
     */
    private void scheduleMarkSizeCommit() {
        long now = android.os.SystemClock.uptimeMillis();
        if (mMarkSizeLastApply == 0L || now - mMarkSizeLastApply >= MARK_SIZE_APPLY_THROTTLE_MS) {
            if (mMarkSizeCommit != null) {
                mMarkSizeHandler.removeCallbacks(mMarkSizeCommit);
                mMarkSizeCommit = null;
            }
            mMarkSizeLastApply = now;
            applyMarkSizePercent(mMarkSizePending);
            return;
        }
        if (mMarkSizeCommit != null) {
            mMarkSizeHandler.removeCallbacks(mMarkSizeCommit);
        }
        mMarkSizeCommit = () -> {
            mMarkSizeCommit = null;
            mMarkSizeLastApply = android.os.SystemClock.uptimeMillis();
            applyMarkSizePercent(mMarkSizePending);
        };
        mMarkSizeHandler.postDelayed(mMarkSizeCommit, MARK_SIZE_APPLY_THROTTLE_MS - (now - mMarkSizeLastApply));
    }

    /** 字号滑块：40%–140%，拇指加大方便单手拖。 */
    private SeekBar makeMarkSizeSlider() {
        SeekBar bar = new SeekBar(this);
        bar.setMax(ClockSecondsConfig.MARK_SIZE_PERCENT_MAX
                - ClockSecondsConfig.MARK_SIZE_PERCENT_MIN);
        bar.setProgress(ClockSecondsConfig.clampMarkSizePercent(mCfgMarkPercent)
                - ClockSecondsConfig.MARK_SIZE_PERCENT_MIN);
        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setColor(accent());
        thumb.setStroke(dp(2), 0xFFFFFFFF);
        thumb.setSize(dp(26), dp(26));
        bar.setThumb(thumb);
        bar.setThumbOffset(0);
        bar.setSplitTrack(false);
        bar.setPadding(dp(14), dp(8), dp(14), dp(8));
        bar.setMinimumHeight(dp(46));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(2);
        bar.setLayoutParams(lp);
        return bar;
    }

    /** 页签即开关：点内容选项就等于要用前后缀，选中并顺手打开总开关（重复点不重复写盘）。 */
    private void selectMarkMode(int mode) {
        mCfgMarkCustom = readMarkCustomInput();
        mCfgMarkCustomBefore = readMarkCustomInputBefore();
        boolean changed = mCfgMarkMode != mode || !mCfgMarkOn;
        mCfgMarkMode = mode;
        mCfgMarkOn = true;
        // vc799: content tab only changes the selected content. Prefix/suffix slots are
        // changed only by the explicit 时间前面 / 时间后面 buttons.
        if (!changed) {
            syncMarkCard();
            return;
        }
        applyMarkConfig();
    }

    /** 把前后缀的开关 / 内容 / 位置 / 字号 / 文案推给模块（模块拿不到本应用的资源）。 */
    private void applyMarkConfig() {
        final String periods = markPeriodsCsv();
        final String custom = readMarkCustomInput();
        final String customBefore = readMarkCustomInputBefore();
        mCfgMarkCustom = custom;
        mCfgMarkCustomBefore = customBefore;
        Intent intent = new Intent(ClockSecondsConfig.ACTION_SET_MARK)
                .putExtra(ClockSecondsConfig.EXTRA_ENABLED, mCfgMarkOn ? 1 : 0)
                .putExtra(ClockSecondsConfig.EXTRA_MODE, mCfgMarkMode)
                .putExtra(ClockSecondsConfig.EXTRA_MARK_POSITION, mCfgMarkPosition)
                .putExtra(ClockSecondsConfig.EXTRA_MARK_PREFIX_MODE, mCfgMarkPrefixMode)
                .putExtra(ClockSecondsConfig.EXTRA_MARK_SUFFIX_MODE, mCfgMarkSuffixMode)
                .putExtra(ClockSecondsConfig.EXTRA_MARK_SIZE, mCfgMarkPercent)
                .putExtra(ClockSecondsConfig.EXTRA_MARK_COLOR, mCfgMarkColor ? 1 : 0)
                .putExtra(ClockSecondsConfig.EXTRA_MARK_HIDE_WHEN_SECONDS_OFF,
                        mCfgMarkHideWhenSecondsOff ? 1 : 0)
                .putExtra(ClockSecondsConfig.EXTRA_MARK_TEXT, custom)
                .putExtra(ClockSecondsConfig.EXTRA_MARK_TEXT_BEFORE, customBefore)
                .putExtra(ClockSecondsConfig.EXTRA_MARK_PERIODS, periods);
        applyConfig(ClockSecondsConfig.MARK_ENABLED_KEY, mCfgMarkOn ? 1 : 0, intent, ok -> {
            if (!ok) {
                toastWriteFailed();
            }
            // 其余键不是整数总开关：有 WRITE_SECURE_SETTINGS 时直写（失败无所谓，
            // 模块已经按广播 extras 生效；下次开界面由模块自己回写）。
            try {
                Settings.Secure.putInt(getContentResolver(),
                        ClockSecondsConfig.MARK_MODE_KEY, mCfgMarkMode);
                Settings.Secure.putInt(getContentResolver(),
                        ClockSecondsConfig.MARK_POSITION_KEY, mCfgMarkPosition);
                Settings.Secure.putInt(getContentResolver(),
                        ClockSecondsConfig.MARK_PREFIX_MODE_KEY, mCfgMarkPrefixMode);
                Settings.Secure.putInt(getContentResolver(),
                        ClockSecondsConfig.MARK_SUFFIX_MODE_KEY, mCfgMarkSuffixMode);
                Settings.Secure.putInt(getContentResolver(),
                        ClockSecondsConfig.MARK_SIZE_KEY, mCfgMarkPercent);
                Settings.Secure.putInt(getContentResolver(),
                        ClockSecondsConfig.MARK_COLOR_KEY, mCfgMarkColor ? 1 : 0);
                Settings.Secure.putInt(getContentResolver(),
                        ClockSecondsConfig.MARK_HIDE_WHEN_SECONDS_OFF_KEY,
                        mCfgMarkHideWhenSecondsOff ? 1 : 0);
                Settings.Secure.putString(getContentResolver(),
                        ClockSecondsConfig.MARK_PERIODS_KEY, periods);
                Settings.Secure.putString(getContentResolver(),
                        ClockSecondsConfig.MARK_CUSTOM_KEY, custom);
                Settings.Secure.putString(getContentResolver(),
                        ClockSecondsConfig.MARK_CUSTOM_BEFORE_KEY, customBefore);
            } catch (Throwable ignored) {
            }
            syncMarkCard();
        });
    }

    /** 当前语言的 7 档时段文案（CSV，顺序固定：凌晨 … 深夜）。 */
    private String markPeriodsCsv() {
        return getString(R.string.settings_mark_periods).trim();
    }

    /** 刷新「时间前后缀」卡片：开关、五选一、位置、字号、自定义输入与摘要，并让预览立刻跟着变。 */
    private void syncMarkCard() {
        if (mMarkSizeTracking) {
            // vc598: 拖动中只刷新摘要。原来每次都 setProgress(mCfgMarkPercent)，而 mCfgMarkPercent
            // 是「上一次已提交」的值，滞后于手指 → 拇指被拉回、手指再拖动，来回拉扯像卡死，
            // 最终值也可能不是手指停下的位置。
            updateMarkSummary();
            return;
        }
        if (mMarkSwitch != null) {
            mMarkSyncing = true;
            mMarkSwitch.setChecked(mCfgMarkOn);
            mMarkSyncing = false;
        }
        if (mMarkTabsView != null) {
            // 开关关着时整组控件压暗，但仍保留选中态供记忆；点任意选项即重新打开。
            float alpha = mCfgMarkOn ? 1f : 0.45f;
            mMarkTabsView.setAlpha(alpha);
            if (mMarkPositionTrack != null) {
                mMarkPositionTrack.setAlpha(alpha);
            }
            if (mMarkSizeSlider != null) {
                mMarkSizeSlider.setAlpha(alpha);
                // setProgress 触发的回调 fromUser=false，不会被当成用户操作
                mMarkSizeSlider.setProgress(mCfgMarkPercent
                        - ClockSecondsConfig.MARK_SIZE_PERCENT_MIN);
                if (mMarkSizeValue != null) {
                    mMarkSizeValue.setText(mCfgMarkPercent + "%");
                    mMarkSizeValue.setAlpha(alpha);
                }
                if (mMarkSizeRow != null) {
                    mMarkSizeRow.setAlpha(alpha);
                }
            }
            if (mMarkColorSwitch != null) {
                mMarkSyncing = true;
                mMarkColorSwitch.setChecked(mCfgMarkColor);
                mMarkSyncing = false;
                mMarkColorSwitch.setAlpha(alpha);
            }
            if (mMarkHideWhenSecondsOffSwitch != null) {
                mMarkSyncing = true;
                mMarkHideWhenSecondsOffSwitch.setChecked(mCfgMarkHideWhenSecondsOff);
                mMarkSyncing = false;
                mMarkHideWhenSecondsOffSwitch.setAlpha(alpha);
            }
            styleTab(mMarkTabPeriod, mCfgMarkMode == ClockSecondsConfig.MARK_MODE_PERIOD);
            styleTab(mMarkTabWeekday, mCfgMarkMode == ClockSecondsConfig.MARK_MODE_WEEKDAY);
            styleTab(mMarkTabDate, mCfgMarkMode == ClockSecondsConfig.MARK_MODE_DATE);
            styleTab(mMarkTabLunar, mCfgMarkMode == ClockSecondsConfig.MARK_MODE_LUNAR);
            styleTab(mMarkTabCustom, mCfgMarkMode == ClockSecondsConfig.MARK_MODE_CUSTOM);
            styleTab(mMarkPosBefore, mCfgMarkPrefixMode == mCfgMarkMode);
            styleTab(mMarkPosAfter, mCfgMarkSuffixMode == mCfgMarkMode);

        }
        if (mMarkCustomRow != null) {
            boolean show = mCfgMarkMode == ClockSecondsConfig.MARK_MODE_CUSTOM;
            mMarkCustomRow.setVisibility(show ? View.VISIBLE : View.GONE);
            if (!show) {
                for (EditText input : new EditText[]{mMarkCustomInput, mMarkCustomInputBefore}) {
                    if (input != null && input.hasFocus()) {
                        input.clearFocus();
                        input.setCursorVisible(false);
                    }
                }
                hideMarkKeyboard();
            }
            if (show) {
                if (mMarkCustomInput != null && !mMarkCustomInput.hasFocus()
                        && !readMarkCustomInput().equals(mCfgMarkCustom)) {
                    mMarkCustomSyncing = true;
                    mMarkCustomInput.setText(mCfgMarkCustom);
                    mMarkCustomSyncing = false;
                }
                if (mMarkCustomInputBefore != null && !mMarkCustomInputBefore.hasFocus()
                        && !readMarkCustomInputBefore().equals(mCfgMarkCustomBefore)) {
                    mMarkCustomSyncing = true;
                    mMarkCustomInputBefore.setText(mCfgMarkCustomBefore);
                    mMarkCustomSyncing = false;
                }
            }
        }
        updateMarkSummary();
        updatePreview();
    }

    /** 摘要：内容 · 位置 · 字号；自定义为空时明确提示不会显示。 */
    private void updateMarkSummary() {
        if (mMarkSummary == null) {
            return;
        }
        if (!mCfgMarkOn) {
            mMarkSummary.setText(R.string.settings_mark_summary_off);
            return;
        }
        // M12：摘要判空必须按当前 prefix/suffix 槽位，不再看旧 mCfgMarkPosition。
        if (mCfgMarkMode == ClockSecondsConfig.MARK_MODE_CUSTOM
                && isCustomSlotEmpty(mCfgMarkPrefixMode, mCfgMarkCustomBefore)
                && isCustomSlotEmpty(mCfgMarkSuffixMode, mCfgMarkCustom)) {
            mMarkSummary.setText(R.string.settings_mark_custom_empty);
            return;
        }
        int modeRes;
        switch (mCfgMarkMode) {
            case ClockSecondsConfig.MARK_MODE_WEEKDAY:
                modeRes = R.string.settings_mark_mode_weekday;
                break;
            case ClockSecondsConfig.MARK_MODE_DATE:
                modeRes = R.string.settings_mark_mode_date;
                break;
            case ClockSecondsConfig.MARK_MODE_LUNAR:
                modeRes = R.string.settings_mark_mode_lunar;
                break;
            case ClockSecondsConfig.MARK_MODE_CUSTOM:
                modeRes = R.string.settings_mark_mode_custom;
                break;
            default:
                modeRes = R.string.settings_mark_mode_period;
                break;
        }
        String slotText = getString(R.string.settings_mark_position_before) + ":"
                + modeName(mCfgMarkPrefixMode) + " "
                + getString(R.string.settings_mark_position_after) + ":"
                + modeName(mCfgMarkSuffixMode);
        String placementHint = (mCfgMarkPrefixMode == ClockSecondsConfig.MARK_SLOT_NONE
                && mCfgMarkSuffixMode == ClockSecondsConfig.MARK_SLOT_NONE)
                ? chineseText(" · 请点“时间前面/时间后面”放置才会显示",
                        " · Tap Time prefix/suffix to display")
                : "";
        mMarkSummary.setText(getString(modeRes) + " · " + slotText + " · "
                + mCfgMarkPercent + "%" + placementHint);
    }

        // 数字颜色：预览卡展开取色 / 六位分别上色
    // ==================================================================

    /** 点预览时间：展开成逐位取色（数字放大拉开，下方两张统计卡让位）。 */
    private void expandDigits() {
        if (mDigitsExpanded || previewView == null) {
            return;
        }
        mDigitsExpanded = true;
        mExpandingAnim = true;   // 光晕压到动画结束再点亮
        // 先站平：抬高动作要等数字摊开之后才开始（否则展开动画里那一位是斜着飞上去的）。
        mLiftNow = 0;
        if (previewPlate != null) {
            // 与 buildPreviewCard 里保持一致，两态卡片内部布局完全相同 → 长弧位置一致。
            previewPlate.setPadding(dp(2), dp(0), dp(2), dp(26));
        }
        // 「预览卡不下拉延伸、不覆盖切换手势/小时颜色卡」：卡片高度完全不动，
        // 展开只是把数字在原有卡片里放大拉开（内容自行排版），下面两张统计卡也照常显示。
        mColorCoverPx = 0;
        // 折叠高用 buildPreviewCard 里 post 快照的值；万一还没量到再兜底取一次当前高度。
        if (mCardHFold <= 0) {
            mCardHFold = (mPreviewCard != null) ? mPreviewCard.getHeight() : 0;
        }
        // 锁死预览卡高度：数字放大后若让 WRAP_CONTENT 自己撑，卡片会长高去盖住下面两张统计卡。
        // 展开的字号由 computeExpandedMetrics 按「卡片当前可用宽度」算，字放得下，不需要变高。
        if (mPreviewCard != null && mCardHFold > 0
                && mPreviewCard.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            final LinearLayout.LayoutParams clp =
                    (LinearLayout.LayoutParams) mPreviewCard.getLayoutParams();
            clp.height = mCardHFold;
            mPreviewCard.setLayoutParams(clp);
        }
        mStatsH = (mStatsRow != null) ? mStatsRow.getHeight() : 0;
        mStatsStartH = mStatsH;
        mXSpace = 0;
        if (mDigitDoneView != null) {
            mDigitDoneView.setVisibility(View.VISIBLE);
        }
        // X 与刻度弧立刻显示（不再等长高动画）。
        setDecorAlpha(1f);
        // 锁死预览区高度=折叠态自然高度：否则展开时字号变大把 plate 撑高，
        // 下方的「网络时间」行被顶出卡片底边、随即又被 fitExpandedText 缩回来，肉眼就是"闪一下"。
        if (previewPlate != null && mPlateFoldH <= 0) {
            mPlateFoldH = previewPlate.getHeight();
        }
        if (previewPlate != null && mPlateFoldH > 0
                && previewPlate.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            final LinearLayout.LayoutParams plp =
                    (LinearLayout.LayoutParams) previewPlate.getLayoutParams();
            plp.height = mPlateFoldH;
            previewPlate.setLayoutParams(plp);
        }
        // 数字放大后会把原位置的弧顶盖住 → 展开时把长弧压到卡片下半部分（0.62 处起、占 0.38）。
        // 两态长弧位置必须一致 → 展开不改变弧的几何，始终整卡（1f, 0f）。
        // 用下面的「展开字号限高」保证数字不压到弧顶。
        if (mArcTicks != null) {
            mArcTicks.setHeightFactor(1f, 0f);
        }
        if (BuildConfig.DEBUG) {
            previewView.postDelayed(() -> android.util.Log.d("CS-ARC",
                    "EXPAND card=" + (mPreviewCard == null ? -1 : mPreviewCard.getHeight())
                    + " plate=" + (previewPlate == null ? -1 : previewPlate.getHeight())
                    + " padB=" + (mPreviewCard == null ? -1 : mPreviewCard.getPaddingBottom())), 600L);
        }
        if (previewHintView != null) {
            previewHintView.setVisibility(View.INVISIBLE);
        }
        mFitGuard = 0;
        mFitSafety = 0.99f;
        mSizeShrink = 1f;
        if (mMarkView != null) {
            mMarkView.setVisibility(View.GONE);   // 展开动画期间先不画线，等数字落位
        }
        stopGlowLoop();
        setPreviewGap(true);
        animateTilt(true);
        beginSmoothLayout();
        animateDigits(true);
        refreshDigitSwatches();
        previewView.postDelayed(this::fitExpandedText, 300L);
        previewView.setContentDescription(getString(R.string.settings_digit_sum));
        // L6：首次展开预览时提示一次「点数字取色」，随后 3 秒自动收起。
        if (!mPreviewHintShown) {
            mPreviewHintShown = true;
            showPreviewHint();
        }
    }

    /** 「完成」：收起预览，下面两张统计卡回归。 */
    private void collapseDigits() {
        if (!mDigitsExpanded) {
            return;
        }
        mDigitsExpanded = false;
        mExpandingAnim = false;
        // 卡片变矮时刻度弧会跟着缩、往上爬到数字上，先把它和 X 淡出去，落定后再淡回来。
        fadeDecorTo(0f, 120L);
        // 不要在这里直接重置内边距，否则收起动画（animateGrow(0)）会失效、卡片瞬间弹回。
        animateTilt(false);
        setPreviewGap(false);
        beginSmoothLayout();
        if (mMarkView != null) {
            mMarkView.setVisibility(View.GONE);
        }
        if (mDigitDoneView != null) {
            mDigitDoneView.setVisibility(View.GONE);
        }
        if (mColorCard != null) {
            mColorCard.setTranslationY(0);
        }
        if (previewPlate != null
                && previewPlate.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            final LinearLayout.LayoutParams plp =
                    (LinearLayout.LayoutParams) previewPlate.getLayoutParams();
            plp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            previewPlate.setLayoutParams(plp);
        }
        if (mPreviewCard != null
                && mPreviewCard.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            final LinearLayout.LayoutParams clp =
                    (LinearLayout.LayoutParams) mPreviewCard.getLayoutParams();
            clp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            mPreviewCard.setLayoutParams(clp);
        }
        // 长弧恢复整卡比例。
        if (mArcTicks != null) {
            mArcTicks.setHeightFactor(1f, 0f);
        }
        if (BuildConfig.DEBUG && mPreviewCard != null) {
            mPreviewCard.postDelayed(() -> android.util.Log.d("CS-ARC",
                    "COLLAPSE card=" + mPreviewCard.getHeight()
                    + " plate=" + (previewPlate == null ? -1 : previewPlate.getHeight())
                    + " padB=" + mPreviewCard.getPaddingBottom()), 700L);
        }
        stopGlowLoop();
        // 先落回与其他位同一条基线，再缩回默认大小（用户要求：别一边缩一边降）。
        animateLift(false, () -> animateDigits(false));
    }

    /** 展开态下沿单侧削掉的宽度（px）：与下沿成 20 度。 */
    private float mSlantCutPx;

    /** 展开态预览卡向下延伸的像素（给隐藏掉的两张统计卡让位），动画逐帧累加。 */
    private int mGrowPx;
    private android.animation.ValueAnimator mGrowAnim;
    /**
     * 选中位当前的抬高量（px）。
     *
     * <p>不是常量：展开时先让数字摊开（字号/字距动画），摊好了才把它抬起来；收起时反过来，
     * 先让它落回与其他位同一基线，再缩回默认大小。用户明确要求这两个动作不要同时发生。</p>
     */
    private int mLiftNow;
    private android.animation.ValueAnimator mLiftAnim;

    /**
     * 取色时把预览卡的**下端向内倾斜 20 度**：卡片底板下沿两个角被斜着削掉一块。
     *
     * <p>早先试过整卡 3D 旋转（rotationX + 透视），内容会被压扁、底部整块被裁掉，不可用；
     * 现在改成改底板形状：内容位置一点不动，只是卡片轮廓的下沿变斜，收起时斜切收回到 0。</p>
     */
    private void animateTilt(final boolean tilt) {
        // 卡片倾斜方案已按用户要求撤掉（「不用倾斜了，弄回原来样子」）：底板恢复普通圆角矩形。
        // 保留这个空方法，两个调用点（展开/收起）不必改，将来要再做倾斜时只在这里接回来。
        if (mSlantCard == null) {
            return;
        }
        mSlantCutPx = 0f;
        mSlantCard.setRise(0f);
    }

    /**
     * 展开时让预览卡**慢慢向下延伸**到原来两张统计卡的底部位置（收起时收回）。
     *
     * <p>做法是给 {@code previewPlate} 加下内边距：卡片高度由内容撑，下内边距一变就整体变高，
     * 用 ValueAnimator 逐帧改，视觉上就是卡片自己往下长。不走 TransitionManager，
     * 因为 ChangeBounds 会把整张卡一起缩放，圆角和数字都会跟着变形。</p>
     */
    private void animateGrow(final int targetPx) {
        if (previewPlate == null) {
            return;
        }
        if (mGrowAnim != null) {
            mGrowAnim.cancel();
            mGrowAnim = null;
        }
        final boolean expand = mDigitsExpanded;
        // 直接写死卡片高度，而不是改内边距让内容自己撑：
        // 展开动画期间数字还在变大、提示行还在变，内容一抖卡片就跟着抖，下面的卡片就被顶下去再弹回来
        // （vc86/87 实测跳 42px）。高度由我们逐帧给定，内容就再也影响不到别人。
        final int fromH = (mPreviewCard != null) ? mPreviewCard.getHeight() : 0;
        // 展开：长 targetPx 这么多；收起：缩回折叠态高度（mCardHFold）。
        final int toH = expand ? (fromH + targetPx)
                : (mCardHFold > 0 ? mCardHFold : fromH);
        final int statsFrom = (mStatsRow != null) ? mStatsRow.getHeight() : 0;
        final int statsTo = expand ? 0 : (mStatsStartH > 0 ? mStatsStartH : mStatsH);
        final int statsH = mStatsStartH > 0 ? mStatsStartH : (mStatsH > 0 ? mStatsH : 0);
        // 收起时先把统计卡以「0 高 + 全透明」放回来，它再跟着卡片变矮一路长高、显形。
        if (!expand && mStatsRow != null && statsH > 0) {
            mStatsRow.setVisibility(View.VISIBLE);
            mStatsRow.setAlpha(0f);
            if (mStatsRow.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                final LinearLayout.LayoutParams lp =
                        (LinearLayout.LayoutParams) mStatsRow.getLayoutParams();
                lp.height = 0;
                mStatsRow.setLayoutParams(lp);
            }
        }
        final android.animation.ValueAnimator anim =
                android.animation.ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(420L);
        anim.setInterpolator(new android.view.animation.DecelerateInterpolator());
        anim.addUpdateListener(a -> {
            final float t = (float) (Float) a.getAnimatedValue();
            mGrowPx = Math.round((toH - fromH) * t);
            // 卡片高度逐帧给定；统计卡与之反向等量变化（两者之和恒定）→ 下面那张卡一动不动。
            if (mPreviewCard != null
                    && mPreviewCard.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                final LinearLayout.LayoutParams clp =
                        (LinearLayout.LayoutParams) mPreviewCard.getLayoutParams();
                clp.height = Math.round(fromH + (toH - fromH) * t);
                mPreviewCard.setLayoutParams(clp);
            }
            if (mStatsRow != null && statsH > 0
                    && mStatsRow.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                final LinearLayout.LayoutParams lp =
                        (LinearLayout.LayoutParams) mStatsRow.getLayoutParams();
                lp.height = Math.round(statsFrom + (statsTo - statsFrom) * t);
                mStatsRow.setLayoutParams(lp);
                mStatsRow.setAlpha(expand ? (1f - t) : t);
            }
            if (mColorCard != null && mColorCoverPx > 0) {
                mColorCard.setTranslationY(mColorCoverPx * t);
            }
        });
        anim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator a) {
                if (mGrowAnim == a) {
                    mGrowAnim = null;
                }
                // 只在收起结束时把高度交还给内容；展开态保持固定高度，
                // 否则「内容自己撑」和「固定高度」两种模式一切换，卡片会瞬间缩回去（vc90 实测矮了 130px）。
                if (!mDigitsExpanded && mPreviewCard != null
                        && mPreviewCard.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                    final LinearLayout.LayoutParams clp =
                            (LinearLayout.LayoutParams) mPreviewCard.getLayoutParams();
                    clp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    mPreviewCard.setLayoutParams(clp);
                }
                if (mColorCard != null) {
                    mColorCard.setTranslationY(mDigitsExpanded ? mColorCoverPx : 0);
                }
                if (BuildConfig.DEBUG) {
                    android.util.Log.d("ColorOSClockSeconds", "CS-GROW end grow=" + mGrowPx
                            + " cardH=" + (mPreviewCard == null ? -1 : mPreviewCard.getHeight())
                            + " plateH=" + (previewPlate == null ? -1 : previewPlate.getHeight())
                            + " platePadB=" + (previewPlate == null ? -1 : previewPlate.getPaddingBottom()));
                }
                if (mStatsRow != null && mStatsRow.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                    final LinearLayout.LayoutParams lp =
                            (LinearLayout.LayoutParams) mStatsRow.getLayoutParams();
                    if (mDigitsExpanded) {
                        lp.height = 0;
                        mStatsRow.setLayoutParams(lp);
                        mStatsRow.setVisibility(View.GONE);   // 长完了，位置已让给预览卡
                    } else {
                        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;   // 收回了，交还正常高度
                        mStatsRow.setLayoutParams(lp);
                        mStatsRow.setVisibility(View.VISIBLE);
                        mStatsRow.setAlpha(1f);
                    }
                }
                if (mDigitDoneView != null) {
                    if (mDigitsExpanded) {
                        mDigitDoneView.setVisibility(View.VISIBLE);
                    } else {
                        mDigitDoneView.setVisibility(View.GONE); // X 等缩回去再撤掉，否则卡片瞬间矮一截
                        if (mNetRow != null) {
                            mNetRow.setVisibility(View.VISIBLE);   // 网络时间回到原位
                        }
                    }
                }
                // 卡片高度落定后再把刻度弧 / X 淡进来（高度动画期间它们会跑到数字上）。
                fadeDecorTo(1f, 200L);
            }
        });
        mGrowAnim = anim;
        anim.start();
    }

    /** 统计卡的原始高度（展开时记下，收起时按这个高度长回来）。 */
    private int mStatsH;
    /** 统计卡在「X 已经占掉 44dp」之后的起始高度（动画从这个值开始缩）。 */
    private int mStatsStartH;
    /** X 圆钮占掉的竖向空间（34dp 高 + 10dp 上外边距）。 */
    private int mXSpace;
    /** 折叠态预览卡的高度（收起动画要缩回这个高度）。 */
    private int mCardHFold;
    /** 折叠态预览区(previewPlate)自然高度；展开时锁定它，防止字号变大把「网络时间」行顶出卡片（闪一下）。 */
    private int mPlateFoldH;
    /** 展开取色时把「数字颜色」卡向下补位的像素（保持它在屏幕上固定位置，不用下滚）。 */
    private int mColorCoverPx;

    /** 刻度弧 + X 圆钮当前的透明度（展开/收起动画期间淡出，避免刻度爬上数字）。 */
    private float mDecorAlpha = 1f;
    private android.animation.ValueAnimator mDecorAnim;

    private void setDecorAlpha(float alpha) {
        mDecorAlpha = Math.max(0f, Math.min(1f, alpha));
        if (mDigitDoneView != null) {
            mDigitDoneView.setAlpha(mDecorAlpha);
        }
        // 用户要求：长弧不做淡入淡出，位置始终与卡片绑定、恒定可见。
        // 所以这里不再把 mDecorAlpha 传给弧（否则展开/收起期间会被淡成透明）。
        if (mArcTicks != null) {
            mArcTicks.setGlobalAlpha(1f);
        }
    }

    private void fadeDecorTo(final float target, final long duration) {
        if (mDecorAnim != null) {
            mDecorAnim.cancel();
            mDecorAnim = null;
        }
        if (Math.abs(mDecorAlpha - target) < 0.01f) {
            setDecorAlpha(target);
            return;
        }
        final float from = mDecorAlpha;
        final android.animation.ValueAnimator anim =
                android.animation.ValueAnimator.ofFloat(from, target);
        anim.setDuration(duration);
        anim.addUpdateListener(a -> setDecorAlpha((float) (Float) a.getAnimatedValue()));
        mDecorAnim = anim;
        anim.start();
    }

    /**
     * 展开时预览卡要向下延伸多少：一直长到原来两张统计卡的**底边**（用户画红线的位置）。
     *
     * <p>直接按几何算：(统计卡顶 − 预览卡底) + 统计卡高。比按「高度 + margin」拼更准，
     * 外面的 margin 怎么改都自动跟上。</p>
     */
    private int statsRowSpace() {
        if (mStatsRow == null || mPreviewCard == null) {
            return 0;
        }
        final int rowTop = mStatsRow.getTop() - mPreviewCard.getTop();
        final int cardBottom = mPreviewCard.getHeight();
        final int extra = (rowTop - cardBottom) + mStatsRow.getHeight();
        if (BuildConfig.DEBUG) {
            android.util.Log.d("ColorOSClockSeconds",
                    "CS-GROW rowTop=" + rowTop + " cardH=" + cardBottom
                            + " cardTopAbs=" + mPreviewCard.getTop() + " rowTopAbs=" + mStatsRow.getTop()
                            + " rowH=" + mStatsRow.getHeight() + " extra=" + extra);
        }
        return Math.max(0, extra + dp(2));
    }

    /** 预览卡与「数字颜色」卡之间拉开间隙：取色时卡片倾斜后会贴上去，留白要更大。 */
    private void setPreviewGap(boolean expanded) {
        if (mPreviewCard == null) {
            return;
        }
        final ViewGroup.LayoutParams raw = mPreviewCard.getLayoutParams();
        if (!(raw instanceof LinearLayout.LayoutParams)) {
            return;
        }
        final LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) raw;
        lp.bottomMargin = dp(12);   // 卡片之间保持和平时一样的间隙，不再为倾斜额外留白
        mPreviewCard.setLayoutParams(lp);
    }

    /** 展开/收起动画：字号 44sp → 铺满卡片的最大字号，字距 0 → 铺满后的最大间隙（约 260ms，数字被拉开）。 */
    /**
     * 抬起 / 落下选中那一位（带一点动画，避免突兀）。
     *
     * @param after 动画结束后要接着做的事（收起时用来串「先落下、再缩小」）
     */
    private void animateLift(final boolean up, final Runnable after) {
        final int target = up ? liftPx() : 0;
        if (mLiftAnim != null) {
            mLiftAnim.cancel();
            mLiftAnim = null;
        }
        if (mLiftNow == target) {
            if (after != null) {
                after.run();
            }
            return;
        }
        final ValueAnimator anim = ValueAnimator.ofInt(mLiftNow, target);
        anim.setDuration(up ? 220L : 160L);
        anim.setInterpolator(new android.view.animation.DecelerateInterpolator());
        anim.addUpdateListener(a -> {
            mLiftNow = (int) a.getAnimatedValue();
            updatePreview();                 // 重排 span：基线跟着变
            if (previewView != null) {
                previewView.post(this::positionMark);   // 下划线/光晕一起跟手
            }
        });
        anim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                mLiftNow = target;
                if (after != null) {
                    after.run();
                }
            }
        });
        mLiftAnim = anim;
        anim.start();
    }

    private void animateDigits(final boolean expand) {
        if (previewView == null) {
            return;
        }
        // 起点读当前真实字号（fitExpandedText 可能已经把展开字号收小过），终点按展开/收起算，
        // 这样来回切换不会跳变。
        final float base = sp(44);
        final float from = previewView.getTextSize();
        if (expand) {
            computeExpandedMetrics();   // 先算出「铺满整卡 + 间隙最大化」的字号和字距
        }
        final float to = expand ? mExpandedSizePx : base;
        final float spacingFrom = previewView.getLetterSpacing();
        final float spacingTo = expand ? mExpandedSpacingEm : 0f;
        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(260L);
        anim.setInterpolator(new android.view.animation.DecelerateInterpolator());
        anim.addUpdateListener(a -> {
            final float t = (float) a.getAnimatedValue();
            previewView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, from + (to - from) * t);
            previewView.setLetterSpacing(spacingFrom + (spacingTo - spacingFrom) * t);
            // 动画期间不追光晕：等数字完全展开再点亮呼吸灯（否则一路上抖着追字）。
        });
        anim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (expand && mDigitsExpanded) {
                    mExpandingAnim = false;   // 数字落位，恢复光晕
                    positionMark();     // 数字落位后才画下划线、摆光晕
                    previewView.post(ModuleSettingsActivity.this::fitExpandedText);   // 兜一层：真换行了就收字距/字号
                    startGlowLoop();    // 再开始呼吸
                    // 摊开之后再抬起选中那一位（用户要求：先拉开间隙，再抬高）。
                    animateLift(true, null);
                } else if (!expand && !mDigitsExpanded) {
                    // 收起收尾：collapseDigits 开头把刻度弧淡到 0（避免缩卡时爬到数字上），
                    // 而恢复 alpha=1 原本只挂在 animateGrow 的 onAnimationEnd 上——收起路径不经过那个动画，
                    // 于是弧停在全透明、收起后整条长弧消失（用户反馈「点开预览收起后弧不见了」）。
                    // 在这里（真正缩回默认字号的结束点）把弧淡回来。
                    fadeDecorTo(1f, 200L);
                }
            }
        });
        anim.start();
    }

    /** 预览文本「每 1px 字号」占的宽度（实测，避免不同机型字体宽度偏差）。 */
    private float measurePerUnitWidth() {
        // 必须用副本：previewView.getPaint() 是 TextView 自己的 TextPaint。
        final android.text.TextPaint tp = new android.text.TextPaint(previewView.getPaint());
        tp.setTextSize(100f);
        tp.setLetterSpacing(0f);   // 量「纯字形宽度」，字距由调用方自己加，否则会重复计算
        final CharSequence txt = previewView.getText();
        final String sample = (txt == null || txt.length() == 0) ? "00:00:00" : txt.toString();
        return Math.max(0.1f, tp.measureText(sample) / 100f);
    }

    /** 预览区可用宽度（px）。 */
    private int previewAvailWidth() {
        return previewView.getWidth()
                - previewView.getPaddingLeft() - previewView.getPaddingRight();
    }

    /**
     * 字距要乘的份数。
     *
     * <p>Android 的 letterSpacing 是「每个字符后面都加一份」，最后一个字符后面也加，
     * 所以这里必须用字符总数、不能用「间隙数 = 字符数 - 1」。少算这一份会让整行比可用
     * 宽度多出一个字距，正好触发换行（vc41 在 PHP110 上「10:18:1 / 3」两行的事故）。</p>
     */
    private int previewGapCount() {
        final CharSequence txt = previewView.getText();
        return Math.max(1, txt == null ? 8 : txt.length());
    }

    /**
     * 展开态排版：数字间隙最大化 + 整行刚好铺满卡片可用宽度。
     *
     * <p>先假设间隙 = {@link #EXPAND_GAP_EM} 个字号宽，反解出字号；字号被上下限夹住后，
     * 剩余宽度全部补给间隙（avail = size × (每 px 字宽 + 字距 × 间隙数)）。</p>
     */
    private void computeExpandedMetrics() {
        if (previewView == null) {
            return;
        }
        final int avail = previewAvailWidth();
        final int gaps = previewGapCount();
        if (avail <= 0) {
            // 还没 layout 完（宽度读成 0）：这次先不设，等 previewView 的 onLayoutChange 再算。
            // 以前这里退化成「sp(52) + 0.14 字距」，在某些机型上正好比可用宽度多出一个字距，
            // 展开后偶发变成两行（真机复现：「15:45 / :34」）。
            return;
        }
        final float perUnit = measurePerUnitWidth();
        // 留余量：字体 hinting、亚像素取整、Layout 在行尾多算的一份字距都会让实测比解析式宽
        // 一点，压线就会换行。mFitSafety 会在 fitExpandedText 里逐次收紧。
        final float fit = avail * mFitSafety;
        float size = fit / (perUnit + EXPAND_GAP_EM * gaps);
        size = Math.max(sp(34), Math.min(sp(80), size)) * mSizeShrink;
        // 高度上限（vc185 重做）：展开时 previewPlate 高度被锁为折叠态自然高度（约一行字高），
        // 数字放大后字形墨迹高会超过 plate 可见高度 → 被 TextView/父容器裁掉下半段
        // （「个别分辨率下预览时间数字下段没了一半」的真因）。
        // 旧逻辑用 cardH*0.46，在矮卡上仍偏大（实测 320 密度：plate=169px 而字形 159px+上移 20px 已超）。
        // 改为：按「字形墨迹高 / 字号」的实测比例，反推能完整放进 plate 的最大字号。
        if (previewView != null) {
            // 参考高度：优先用锁定的折叠态 plate 高（展开时就锁这个高），否则用当前 plate 高。
            int plateHForFit = (mPlateFoldH > 0) ? mPlateFoldH : previewPlate.getHeight();
            if (plateHForFit > 0) {
                // plate 可见高 = plate 高 − 上下 padding（plate padding 底 26dp 是给下划线留的，
                // 数字仍可与它重叠，所以只扣上下 padding，不额外扣）。
                final int platePadT = previewPlate.getPaddingTop();
                final int platePadB = previewPlate.getPaddingBottom();
                final int usableH = plateHForFit - platePadT - platePadB;
                if (usableH > 0) {
                    // vc235：不再用「字号 × 0.82」这类经验系数（个别密度/机型上偏大，展开后
                    // 数字下半段会被下方「网络时间」行盖住）。直接量这串字符在当前字号下的
                    // 真实墨迹高度（Paint.getTextBounds，与字体/机型/密度无关），按 plate 可用
                    // 高等比缩字号，任何分辨率都不会超出。
                    final float preCapSize = size;
                    final float inkH = measureInkHeight(previewView.getText(), size);
                    final float maxInk = Math.max(0f, usableH - dp(2));
                    if (inkH > maxInk) {
                        size = size * (maxInk / inkH);
                    }
                    if (BuildConfig.DEBUG) {
                        appendFitLog("cap avail=" + avail + " preSize=" + Math.round(preCapSize)
                                + " ink=" + Math.round(inkH) + " usableH=" + usableH
                                + " postSize=" + Math.round(size) + " plateH=" + plateHForFit
                                + " padT=" + platePadT + " padB=" + platePadB);
                    }
                }
            }
        }
        mExpandedSizePx = size;
        // 铺满整卡：把（可能剩下的）宽度全部灌进间隙。
        mExpandedSpacingEm = Math.max(0f, Math.min(0.90f, (fit / size - perUnit) / gaps));
        if (BuildConfig.DEBUG) {
            android.util.Log.d("CS-FIT", "avail=" + avail + " gaps=" + gaps + " perUnit=" + perUnit
                    + " size=" + Math.round(size) + " spacing=" + mExpandedSpacingEm
                    + " min34=" + Math.round(sp(34)) + " max58=" + Math.round(sp(58)));
        }
    }

    /** 量「text 在当前字号下」的真实墨迹高度（px）。用 Paint.getTextBounds，不依赖 Layout。 */
    private float measureInkHeight(CharSequence text, float sizePx) {
        if (text == null || text.length() == 0 || sizePx <= 0f) {
            return 0f;
        }
        final android.text.TextPaint tp = new android.text.TextPaint(previewView.getPaint());
        tp.setTextSize(sizePx);
        final android.graphics.Rect r = new android.graphics.Rect();
        tp.getTextBounds(text.toString(), 0, text.length(), r);
        return r.height() > 0 ? r.height() : sizePx * 0.72f;
    }

    /** 仅 DEBUG：把展开排版尺寸追加写进 files/fit.log（ColorOS 会丢应用 logcat，只能写文件取证）。 */
    private void appendFitLog(String line) {
        if (!BuildConfig.DEBUG) {
            return;
        }
        try {
            java.io.File f = new java.io.File(getFilesDir(), "fit.log");
            if (f.length() > 64 * 1024) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
            java.io.FileWriter w = new java.io.FileWriter(f, true);
            w.write(System.currentTimeMillis() + " " + line + "\n");
            w.close();
        } catch (Throwable ignored) {
        }
    }

    /** 仅 DEBUG：把窗口 inset 判定写进 files/insets.log（用于确认「多一条空白带」的机器走的是哪条分支）。 */
    private void appendInsetLog(String line) {
        if (!BuildConfig.DEBUG) {
            return;
        }
        try {
            java.io.File f = new java.io.File(getFilesDir(), "insets.log");
            if (f.length() > 32 * 1024) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
            java.io.FileWriter w = new java.io.FileWriter(f, true);
            w.write(System.currentTimeMillis() + " " + line + "\n");
            w.close();
        } catch (Throwable ignored) {
        }
    }

    /**
     * 展开态下字符数变了（显秒开关被外部切换：5 位 ⇄ 8 位）时的整套重排。
     *
     * <p>为什么必须重排：展开态的排版指标全是「按当前这串字符的宽度反解」出来的 ——
     * {@link #measurePerUnitWidth()} 量的是预览当前文本每 1px 字号占多宽，
     * {@link #previewGapCount()} 用的是当前字符总数。字符数从 5 变 8 后如果沿用旧指标，
     * 字号偏大、字距份数偏少，整行要么超出可用宽度被裁、要么缩成一团挤在一起，
     * 下划线和光晕也会按旧的字形墨迹落在错位的数字下面（真机反馈：数字「错乱」）。</p>
     *
     * <p>所以这里把展开入口处的那套初值原样恢复一遍，再按新文本重新算字号与字距，
     * 最后重新定位下划线与光晕。</p>
     */
    private void relayoutExpanded() {
        if (!mDigitsExpanded || previewView == null) {
            return;
        }
        mFitGuard = 0;
        mFitSafety = 0.99f;
        mSizeShrink = 1f;
        computeExpandedMetrics();
        previewView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, mExpandedSizePx);
        previewView.setLetterSpacing(mExpandedSpacingEm);
        balanceExpandedWidth();
        // 点击选中的那一位在长度变化后可能已经越界（8 位 → 5 位时 slot4/slot5 消失），夹回合法范围，
        // 否则下划线和光晕会挂在一个不存在的字符上，表现为「线不见了 / 光晕停在半空」。
        final int len = previewView.getText() == null ? 0 : previewView.getText().length();
        final int maxSlot = len <= 0 ? 0 : len - 1;
        mSelSlot = Math.max(0, Math.min(mSelSlot, maxSlot));
        if (mMarkView != null) {
            mMarkView.setVisibility(View.VISIBLE);
        }
        previewView.post(() -> {
            fitExpandedText();
            positionMark();
            positionGlow();
            if (BuildConfig.DEBUG) {
                android.util.Log.d("CS-RELAYOUT", "len=" + len + " size=" + Math.round(mExpandedSizePx)
                        + " spacing=" + mExpandedSpacingEm + " sel=" + mSelSlot);
            }
        });
    }

    /**
     * 展开后的兜底收尾：按「实际行数」校验，还换行就先收紧宽度安全系数（重算字号与字距，
     * 整行仍然铺满），收到 0.80 还会换行才压字号。最多 8 次。
     *
     * <p>只降字号的旧做法会让整行缩得比折叠态还小，所以优先收字距。</p>
     */
    private void fitExpandedText() {
        if (!mDigitsExpanded || previewView == null || mFitGuard >= 8) {
            return;
        }
        final android.text.Layout layout = previewView.getLayout();
        if (layout == null) {
            return;
        }
        if (layout.getLineCount() <= 1) {
            // vc235：行数没问题还要确认「字高」没超出 plate 可用高（矮卡/个别分辨率下数字
            // 下段会被下方「网络时间」行盖住）。超了按比例缩字号重排。
            final int plateUsable = ((mPlateFoldH > 0 ? mPlateFoldH
                    : (previewPlate == null ? 0 : previewPlate.getHeight()))
                    - (previewPlate == null ? 0 : previewPlate.getPaddingTop())
                    - (previewPlate == null ? 0 : previewPlate.getPaddingBottom()));
            final float inkNow = measureInkHeight(previewView.getText(),
                    previewView.getTextSize());
            if (plateUsable > 0 && inkNow > plateUsable - dp(1) && mFitGuard < 8) {
                mFitGuard++;
                mSizeShrink *= Math.max(0.80f, (plateUsable - dp(1)) / inkNow);
                computeExpandedMetrics();
                previewView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, mExpandedSizePx);
                previewView.setLetterSpacing(mExpandedSpacingEm);
                if (BuildConfig.DEBUG) {
                    appendFitLog("shrink ink=" + Math.round(inkNow) + " usable=" + plateUsable
                            + " -> size=" + Math.round(mExpandedSizePx));
                }
                previewView.post(this::fitExpandedText);
                return;
            }
            mFitGuard = 0;
            // 字号/字距可能在上一轮被收紧过（含显秒开关切换引发的重排），
            // 下划线与光晕是按「当前字形墨迹」定位的，这里必须跟着重算一次，
            // 否则会停在按旧字号算出来的位置上（真机表现为「线跑到数字左边/光晕飘在外面」）。
            positionMark();
            positionGlow();
            return;
        }
        mFitGuard++;
        if (mFitSafety > 0.80f) {
            mFitSafety -= 0.03f;
        } else {
            mSizeShrink *= 0.94f;
        }
        computeExpandedMetrics();
        previewView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, mExpandedSizePx);
        previewView.setLetterSpacing(mExpandedSpacingEm);
        if (BuildConfig.DEBUG) {
            android.util.Log.d("CS-LAYOUT", "retry=" + mFitGuard + " safety=" + mFitSafety
                    + " shrink=" + mSizeShrink + " size=" + Math.round(mExpandedSizePx)
                    + " spacing=" + mExpandedSpacingEm);
        }
        previewView.post(this::fitExpandedText);
    }

    /**
     * 把展开态的（字号, 字距）调成「整行刚好铺满可用宽度」。
     *
     * <p>解析式反解出来的值总差一点点（字体 hinting、每字符后多加的一份字距、
     * 亚像素取整），所以这里再按实测宽度二分校正一次：只调字距不动字号，
     * 字号是视觉主角，字距只是把剩余空间铺开。</p>
     */
    private void balanceExpandedWidth() {
        if (!mDigitsExpanded || previewView == null || mExpandedSizePx <= 0f) {
            return;
        }
        final CharSequence txt = previewView.getText();
        if (txt == null || txt.length() == 0) {
            return;
        }
        final int avail = previewAvailWidth();
        if (avail <= 0) {
            return;
        }
        final android.text.TextPaint tp = new android.text.TextPaint(previewView.getPaint());
        tp.setTextSize(mExpandedSizePx);
        tp.setLetterSpacing(0f);
        final int n = txt.length();
        final float glyph = tp.measureText(txt.toString());
        // letterSpacing 的单位是 em（相对字号），每个字符后面各加一份（含最后一个）。
        final float want = Math.max(0f, (avail - glyph) / (float) n);
        final float em = Math.max(0f, Math.min(0.90f, want / mExpandedSizePx));
        if (Math.abs(em - mExpandedSpacingEm) < 0.002f) {
            return;
        }
        mExpandedSpacingEm = em;
        previewView.setLetterSpacing(em);
        if (BuildConfig.DEBUG) {
            android.util.Log.d("CS-BALANCE", "n=" + n + " glyph=" + Math.round(glyph) + " avail=" + avail
                    + " em=" + em);
        }
    }

    /** sp → px。 */
    private float sp(float value) {
        return value * getResources().getDisplayMetrics().scaledDensity;
    }

    /** 展开态下点预览：命中的是第几位数字，就切到那一位。 */
    private void pickDigitAt(float x, float y) {
        if (previewView == null) {
            return;
        }
        final CharSequence text = previewView.getText();
        if (text == null || text.length() == 0) {
            return;
        }
        // 同 measureSelInk()：不能走 Layout，singleLine 的 Layout 宽度是 1048576px，
        // getOffsetForHorizontal 会把任何点击都算到行首附近，于是「点其他数字没反应」。
        final String whole = text.toString();
        final TextPaint tp = new TextPaint(previewView.getPaint());
        tp.setLetterSpacing(previewView.getLetterSpacing());
        final float avail = previewView.getWidth() - previewView.getTotalPaddingLeft()
                - previewView.getTotalPaddingRight();
        final float lineStart = Math.max(0f, (avail - tp.measureText(whole)) / 2f);
        final float lx = Math.max(0f, x - previewView.getTotalPaddingLeft());
        int offset = -1;
        for (int i = 0; i < whole.length(); i++) {
            final float x0 = lineStart + tp.measureText(whole, 0, i);
            final float x1 = lineStart + tp.measureText(whole, 0, i + 1);
            if (lx >= x0 && lx < x1) {
                offset = i;
                break;
            }
        }
        if (offset < 0) {
            return;   // 点在整行之外：保持当前选中位
        }
        int slot = ClockSecondsConfig.slotOfChar(text, offset);
        if (slot < 0 && offset > 0) {
            slot = ClockSecondsConfig.slotOfChar(text, offset - 1);
        }
        if (slot < 0 || slot >= ClockSecondsConfig.DIGIT_COUNT) {
            return;   // 点在冒号或空白处：保持当前选中位
        }
        mSelSlot = slot;
        mGradTarget = -1;   // 点了某一位数字 → 回到「按位取色」
        refreshDigitSwatches();
        updatePreview();           // 未选中位变淡，要重排一次
        if (previewView != null) {
            previewView.post(this::positionMark);
        }
        startGlowLoop();           // 手一点就挪光晕（已经在呼吸就不打断节拍）
    }

    /** 选中位数字在 previewPlate 坐标系里的墨迹框（下划线与水滴落点都靠它定位）。 */
    private final android.graphics.RectF mSelInk = new android.graphics.RectF();
    /** 选中位字符的笔位（X 起点，已含字距）：下划线按它居中，避免墨迹左右不均导致歪线。 */
    private float mSelPenX;

    /**
     * 算出「正在取色的那一位数字」的墨迹框。
     *
     * <p>必须用 Layout 的笔位 + 行基线算，字距（letterSpacing）会改变笔位，所以每次
     * 字号/字距/文本一变都要重算，不能缓存。</p>
     *
     * @return false 表示当前算不出来（未展开 / 文本为空 / 位下标越界）
     */
    private boolean measureSelInk() {
        if (previewView == null || previewPlate == null) {
            return false;
        }
        final android.text.Layout layout = previewView.getLayout();
        final CharSequence text = previewView.getText();
        if (layout == null || text == null || text.length() == 0) {
            return false;
        }
        final int idx = indexOfSlot(mSelSlot);
        if (idx < 0 || idx >= text.length()) {
            return false;
        }
        final int line = layout.getLineForOffset(idx);
        final String glyph = String.valueOf(text.charAt(idx));
        // 必须用 paint 的【副本】量墨迹：previewView.getPaint() 返回的是 TextView 内部那个
        // TextPaint 实例，直接 setTextSize() 会改掉预览本身的字号 —— 每次刷新乘一个系数，
        // 几百毫秒内指数暴涨、数字换行、卡片撑爆屏幕（vc39 真机事故）。
        final TextPaint tp = new TextPaint(previewView.getPaint());
        // 量墨迹必须把字距清零：letterSpacing 会算进 getTextBounds/measureText 的宽度里，
        // 展开态字距有 0.2em 以上，带进去会让墨迹框整体变宽、下划线歪到一边（真机反馈）。
        tp.setLetterSpacing(0f);
        final Rect ink = new Rect();
        tp.getTextBounds(glyph, 0, glyph.length(), ink);
        // 必须补上 layout.getLineLeft()：居中排版的文本，TextView 画的时候会把整行平移
        // lineLeft，而 getPrimaryHorizontal() 返回的是相对行首的笔位，不含这段平移。
        // 少了它，下划线和光晕会整体偏左约 lineLeft（vc73~75 真机反馈「线对不上数字」）。
        // 不能用 layout.getPrimaryHorizontal/getLineLeft：vc87 给预览文字加了 setSingleLine(true) 之后，
        // TextView 会用一个 1048576px 宽的「超宽行」来排版再居中绘制（layoutW=1048576、lineL=523824），
        // 于是笔位和行左偏移都变成天文数字，下划线/光晕被推到屏幕外（vc92 真机：ink.x=1047676）。
        // 改成自己按 paint 量：整行宽度居中后累加各位宽度，跟 TextView 的实际绘制一致。
        final String whole = text.toString();
        final float avail = previewView.getWidth() - previewView.getTotalPaddingLeft()
                - previewView.getTotalPaddingRight();
        // 行宽和笔位必须用「带字距」的 paint 来量：TextView 排版时 letterSpacing 会算进
        // 每一个字符的步进（含最后一个），而上面 tp 为了量墨迹把字距清零了。拿零字距的
        // 行宽去算居中偏移，会把整行往右推大半个字符宽 —— 光晕/下划线整体偏到旁边那一位
        // 数字上（vc102 真机：ink 偏右 114px，正好一个步进）。
        final TextPaint tpL = new TextPaint(previewView.getPaint());
        tpL.setLetterSpacing(previewView.getLetterSpacing());
        final float lineW = tpL.measureText(whole);
        final float lineStart = Math.max(0f, (avail - lineW) / 2f);
        final float penX = previewView.getLeft() + previewView.getTotalPaddingLeft() + lineStart
                + tpL.measureText(whole, 0, idx);
        final float baseline = previewView.getTop() + previewView.getTotalPaddingTop()
                + layout.getLineBaseline(line);
        // 字距（letterSpacing）下，TextView 把每个字形画在「步进框」里，
        // 而 ink 是用字距清零的 paint 量的、只含字形本身，所以整体要往右补一段。
        // 补多少是逐位实测拟出来的：
        //   vc117 补 0.5 个字距 → 光晕/线仍偏左 12~18px；
        //   vc118 补 1.5 个字距 → 变成偏右 11~15px；
        //   斜率正好一个字距（0.22em × 153px ≈ 34px），最优点在 1.03 处：
        //   vc119 真机 6 位里 5 位误差 ≤1.5px。
        // 唯一例外是**第一位**：它的笔位就是行首，前面没有字距要补，
        //   1.03 个字距会让它偏右整整 33px（vc119 真机），所以首位的补偿单独去掉。
        // （vc120 试过直接用 layout.getPrimaryHorizontal 校真值，但 singleLine 下那段是
        //   天文数字的 layout，差值整体偏了 57px，已回退，别再走这条路。）
        final float lsUnit = previewView.getLetterSpacing() * previewView.getTextSize();
        final float penFix = (idx == 0) ? 0f : lsUnit * 1.03f;
        mSelInk.set(penX + penFix + ink.left, baseline + ink.top,
                penX + penFix + ink.right, baseline + ink.bottom);
        mSelPenX = penX + penFix;
        if (BuildConfig.DEBUG) {
            final int[] pvLoc = new int[2];
            previewView.getLocationOnScreen(pvLoc);
            // 用 Layout 的「真实」行宽/笔位做对照（singleLine 下 layout 宽度是天文数字，
            // 但 getLineRight-getLineLeft 的差值仍反映 TextView 实际排版的整行宽度）。
            final float realLineW = layout.getLineRight(line) - layout.getLineLeft(line);
            android.util.Log.d("CS-INK", "idx=" + idx + " g=[" + glyph + "]"
                    + " vw=" + previewView.getWidth() + " padL=" + previewView.getTotalPaddingLeft()
                    + " lineW=" + lineW + " realLineW=" + realLineW + " avail=" + avail
                    + " lineStart=" + lineStart
                    + " penX=" + penX + " inkL=" + ink.left + " inkR=" + ink.right
                    + " paintW=" + previewView.getPaint().measureText(whole)
                    + " sp=" + previewView.getLetterSpacing()
                    + " screenInkL=" + (pvLoc[0] + penX + ink.left)
                    + " screenInkR=" + (pvLoc[0] + penX + ink.right)
                    + " primaryH=" + layout.getPrimaryHorizontal(idx)
                    + " lineL=" + layout.getLineLeft(line)
                    + " lineR=" + layout.getLineRight(line)
                    + " lineW=" + layout.getWidth()
                    + " layoutAlgn=" + layout.getParagraphAlignment(line)
                    + " tvLeft=" + previewView.getLeft()
                    + " tvPadL=" + previewView.getPaddingLeft()
                    + " pvLoc=" + pvLoc[0] + "," + pvLoc[1]
                    + " realPenRelView=" + (layout.getPrimaryHorizontal(idx) - layout.getLineLeft(line))
                    + " myPenRelView=" + (penX - previewView.getLeft() - previewView.getTotalPaddingLeft()));
        }
        // 这里保持「未抬高」的原始墨迹（抬起量只存在 mLiftNow 里）：下划线直接用原墨迹
        // 落位（用户要求线不跟抬，vc112），光晕则自己减去当前 lift 贴到抬起的字形上。
        return true;
    }

    /** 把短色线摆到选中数字下面（宽度取字形的 62%，位置随字号/字距变化重算）。 */
    private void positionMark() {
        if (mMarkView == null || previewView == null || previewPlate == null || !mDigitsExpanded) {
            return;
        }
        if (mGradTarget >= 0) {
            // 正在编辑渐变端点：选中标记（下划线 / 光晕 / X）都无处可落，先全部隐藏。
            mMarkView.setVisibility(View.GONE);
            if (mGlowView != null) {
                mGlowView.setVisibility(View.GONE);
            }
            if (mDigitDoneView != null) {
                mDigitDoneView.setVisibility(View.GONE);
            }
            return;
        }
        if (!measureSelInk()) {
            mMarkView.setVisibility(View.GONE);
            return;
        }
        // 下划线用中性色（深色模式白、浅色模式黑）：跟着数字颜色走时，深色数字配深色线
        // 在白卡上几乎看不见，反而丢掉了「选中哪一位」的提示。
        final int color = night ? 0xFFFFFFFF : 0xFF000000;
        if (mMarkDrawable == null) {
            mMarkDrawable = new UnderlineDrawable(color);
            mMarkView.setBackground(mMarkDrawable);
        } else {
            mMarkDrawable.setColor(color);
        }
        // 横线要压在这位数字的「步进中心」上，不能用字形墨迹中心：像「1」这种带左上小旗
        // 的字，墨迹框整体偏左，按墨迹居中会让人看着横线歪到一边。
        // 横线**必须压在这位数字字形的视觉中心**（墨迹中心）上：用字宽/步进居中时，
        // 「4」「1」这类字形在步进框里左右不均，线会歪到数字旁边（vc73 真机反馈）。
        final float markCx = mSelInk.centerX();
        final int w = Math.max(dp(12), Math.round(mSelInk.width() * 0.92f));
        final int h = Math.max(dp(2), dp(3));
        // 下划线跟着选中数字一起抬高（用户 vc174 要求：数字抬了线也要抬）。
        // mLiftNow 是当前选中位的抬起像素（LiftSpan 抬高同一数值）。
        int top = Math.round(mSelInk.bottom + dp(10)) - mLiftNow;
        final int plateH = previewPlate.getHeight();
        if (plateH > 0) {
            top = Math.min(top, plateH - h - dp(2));
        }
        final FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) mMarkView.getLayoutParams();
        lp.width = w;
        lp.height = h;
        lp.leftMargin = Math.round(markCx - w / 2f) - previewPlate.getPaddingLeft();
        lp.topMargin = top - previewPlate.getPaddingTop();
        mMarkView.setLayoutParams(lp);
        mMarkView.setVisibility(View.VISIBLE);
        positionGlow();   // 光晕跟下划线共用同一套墨迹框，一起落位
        // X 圆钮：落在「数字下方到刻度弧顶之间」那条空带里（用户用绿笔圈出来的位置），
        // 也就是下划线再往下一点。它在卡片里不占高度，靠 translationY 挪过去。
        // X 圆钮：用户指定「放在长弧内部的正中」。刻度弧的弧顶在卡片高度的 0.48 处
        // （见 ArcTickDrawable.peakY），弧两端落在卡片底边，所以内部中线 = (弧顶 + 卡片底)/2。
        // 注意：X 默认 GONE，首帧 getHeight()==0，若等高度再算会漏设 translationY，
        // X 先停在卡片底部原生位置、淡入后跳到弧内 —— 看起来就是"卡闪一下"。所以用固定 dp(26) 高度算。
        // X 已改挂 previewPlate：直接用 plate 内坐标设 topMargin 居中，不再用 translationY。
        // 目标中心 = 数字墨迹底(下划线)往下一点，落在弧顶与卡底之间的空带里（用户要求「X 下移一下」）。
        if (mDigitDoneView != null && previewPlate != null
                && mDigitDoneView.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            final int xH = dp(26);
            // plateH 复用上面已算好的值。
            // 用户要求：X 放到「弧顶红点」位置。实测红点 ≈ 下划线下方 20dp
            // （真机 density 3.5，红点距下划线约 72px）。之前 +44dp 偏下、
            // plateH*0.48 会落到数字后面，均不可取。
            // X 中心 = 下划线基线 + 20dp（vc170 的位置），再按用户要求整体下移 15dp = +35dp。
            // 纵向：X 中心落在弧顶红点处。弧是卡片背景 LayerDrawable 子项，bounds 高度
            // = 卡片内容高（cardH - padT - padB），弧顶在该高度的 0.48 处（ArcTickDrawable.peakY）。
            // X 挂在 previewPlate 内，需把「卡片坐标的弧顶」换算到 plate 坐标：减去 previewPlate.getTop()。
            // 用户要求（vc180）：X 圆钮的**底边**与「网络时间」行顶边相差 dp(1)。
            // 网络时间行(mNetRow)和 previewPlate 都是卡片里的兄弟 View，用屏幕坐标换算最稳：
            // X 挂 plate 内，bottomMargin 反推 —— targetBottomScreen = netRowTopScreen - dp(1)。
            // 拿不到 netRow 时退回「下划线底 + 固定间距」。
            int targetCenterY;
            if (netTimeView != null && netTimeView.getHeight() > 0) {
                // 用「网络时间文字」本身的屏幕顶边做锚（netRow 容器顶离文字还有 padding/netSlot 空间）。
                final int[] ntAbs = new int[2];
                netTimeView.getLocationOnScreen(ntAbs);
                final int[] plateAbs = new int[2];
                previewPlate.getLocationOnScreen(plateAbs);
                int targetBottomScreen = ntAbs[1] - dp(1);              // X 底边目标屏幕 y（文字顶上方 1dp）
                int xBottomInPlate = targetBottomScreen - plateAbs[1];  // 换算到 plate 内
                targetCenterY = xBottomInPlate - Math.round(xH / 2f);   // 圆心 = 底边 - 半径
            } else {
                int markBottomPlateY = top - previewPlate.getPaddingTop() + h;
                targetCenterY = markBottomPlateY + dp(8) + Math.round(xH / 2f);
            }
            // 只兜底「别顶出 plate 上边」；下边界不限制 —— X 要能伸出 previewPlate
            // （plate 只有数字那一行高），靠 plate / card / netSlot 的 clipChildren=false 画到网络时间行上方。
            targetCenterY = Math.max(Math.round(xH / 2f), targetCenterY);
            final FrameLayout.LayoutParams dlp =
                    (FrameLayout.LayoutParams) mDigitDoneView.getLayoutParams();
            int plateW = previewPlate.getWidth();
            int xW = dp(26);
            dlp.width = xW;
            dlp.height = xH;
            dlp.gravity = android.view.Gravity.NO_GRAVITY;
            dlp.leftMargin = Math.round((plateW - previewPlate.getPaddingLeft()
                    - previewPlate.getPaddingRight()) / 2f - xW / 2f);
            dlp.topMargin = targetCenterY - Math.round(xH / 2f) - previewPlate.getPaddingTop();
            mDigitDoneView.setLayoutParams(dlp);
            mDigitDoneView.setTranslationY(0f);
            // 【X 点击修复 vc181】X 伸出 previewPlate 的部分收不到点击（命中测试按父边界裁）。
            // 在 previewPlate 上用 TouchDelegate 把它所在矩形（含伸出部分）的触摸转交给 X。
            // 【X 点击修复 vc181】X 大半伸到 previewPlate 边界外（plate 只有 296px 高），
            // 点在 plate 外时 previewPlate.dispatchTouchEvent 直接判「不在我 bounds」不处理，
            // 挂 previewPlate 的 TouchDelegate 也就永不触发 → 用户「X 按不了」。
            // 改挂整张预览卡 mPreviewCard（纵向完整覆盖 X，且已 setClipChildren(false)），
            // hit 矩形从 plate 坐标换算成 card 坐标（两者左上角屏幕偏移相减）。
            if (mPreviewCard != null) {
                mPreviewCard.post(() -> {
                    if (mPreviewCard == null || mDigitDoneView == null) return;
                    final int[] pa = new int[2];
                    previewPlate.getLocationOnScreen(pa);
                    final int[] ca = new int[2];
                    mPreviewCard.getLocationOnScreen(ca);
                    final int offX = pa[0] - ca[0];
                    final int offY = pa[1] - ca[1];
                    final int pad = dp(12);
                    android.graphics.Rect hit = new android.graphics.Rect(
                            offX + dlp.leftMargin - pad,
                            offY + dlp.topMargin - pad,
                            offX + dlp.leftMargin + dlp.width + pad,
                            offY + dlp.topMargin + dlp.height + pad);
                    mPreviewCard.setTouchDelegate(new android.view.TouchDelegate(hit, mDigitDoneView));
                });
            }
        }
        if (BuildConfig.DEBUG) {
            android.util.Log.d("CS-MARK", "mark slot=" + mSelSlot + " ink=" + mSelInk
                    + " lp=" + w + "x" + h + "@" + lp.leftMargin + "," + lp.topMargin
                    + " plate=" + previewPlate.getWidth() + "x" + previewPlate.getHeight());
        }
    }

    // ------------------------------------------------------------------
    // 呼吸光晕：选中那位数字自己发光（不是垫一块色板，是字形模糊两遍画在字底下）
    // ------------------------------------------------------------------

    private static final long GLOW_PERIOD_MS = 2000L;

    /** 展开后稍等一下再点亮（等数字落位与下划线画好）。 */
    private void startGlowLoop() {
        if (!mDigitsExpanded || mGlowView == null || mGlowDrawable == null) {
            return;
        }
        if (mGlowAnim != null) {
            return;              // 已经在呼吸：换位/换色只需重新定位，别打断节拍
        }
        // 暗端 0.06 会让光晕整段熄灭再亮回来，真机上读成「闪烁」不是呼吸（vc111 反馈）；
        // 0.30 起步既保留明显的明暗差，又保证任何时刻光晕都在、数字始终像在发光。
        // 谷底 0.42 → 峰值 1.0：雾在 0.30 时会淡到看不出形状，抬到 0.42 才既有呼吸又不散架。
        final ValueAnimator anim = ValueAnimator.ofFloat(0.42f, 1f);
        anim.setDuration(GLOW_PERIOD_MS);
        anim.setRepeatCount(ValueAnimator.INFINITE);
        anim.setRepeatMode(ValueAnimator.REVERSE);
        anim.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        anim.addUpdateListener(a -> {
            final float v = (float) a.getAnimatedValue();
            if (BuildConfig.DEBUG && (mGlowProbe++ % 30L) == 0L) {
                android.util.Log.d("CS-GLOW", "breath tick v=" + v);
            }
            if (mGlowDrawable != null) {
                mGlowDrawable.setBreath(v);
            }
        });
        mGlowAnim = anim;
        if (BuildConfig.DEBUG) {
            android.util.Log.d("CS-GLOW", "glowLoop start floor=0.42 period=" + GLOW_PERIOD_MS);
        }
        anim.start();
    }

    private void stopGlowLoop() {
        if (BuildConfig.DEBUG) {
            android.util.Log.d("CS-GLOW", "glowLoop stop anim=" + (mGlowAnim != null));
        }
        if (mGlowAnim != null) {
            mGlowAnim.cancel();
            mGlowAnim = null;
        }
        if (mGlowView != null) {
            mGlowView.setVisibility(View.GONE);
        }
    }

    /**
     * 把光晕摆到选中那位的字形上（跟着字号、字距、选中位一起动）。
     *
     * <p>光晕 View 的大小 = 字形墨迹 + 两侧留白，留白 = {@link DigitGlowDrawable#pad(float)}，
     * 不然模糊出来的光会被自己的 bounds 裁掉。</p>
     */
    private void positionGlow() {
        if (mExpandingAnim) {
            return;   // 展开动画期间不按飞行中的位置画光晕（残影）
        }
        if (mGlowView == null || mGlowDrawable == null || previewView == null
                || previewPlate == null || !mDigitsExpanded) {
            return;
        }
        if (!measureSelInk() || !glowAllowed()) {
            // 跟随系统色、或数字颜色开关关着：都不该有光晕（用户明确要求）。
            mGlowView.setVisibility(View.GONE);
            return;
        }
        final CharSequence text = previewView.getText();
        final int idx = indexOfSlot(mSelSlot);
        final String glyph = (text == null || idx < 0 || idx >= text.length())
                ? "" : String.valueOf(text.charAt(idx));
        final float size = previewView.getTextSize();
        final float pad = DigitGlowDrawable.pad(size);
        // 光晕外框尺寸与字形无关：否则「1」这种窄字光晕只有宽字的一半大，
        // 换一位就换个大小，读成「每位的光晕都不一样」（vc112 真机反馈）。
        // 基准取 max(墨迹宽, 0.62 字号) —— 等宽数字的步进框大约就是 0.6 字号。
        final float baseW = Math.max(mSelInk.width(), size * 0.62f);
        final float baseH = Math.max(mSelInk.height(), size * 0.86f);
        final int w = Math.max(1, Math.round(baseW + pad * 2f));
        final int h = Math.max(1, Math.round(baseH + pad * 2f));
        final FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) mGlowView.getLayoutParams();
        lp.width = w;
        lp.height = h;
        // 光晕跟着数字一起抬高：LiftSpan 只改绘制基线、墨迹框是「未抬高」的，
        // 这里必须补上抬起量，否则数字抬上去、光晕留在下面，两者错开半个字。
        // 下划线则相反 —— 用户明确要求「线保持原来位置，不用也抬高」（vc112），
        // 所以 positionMark() 不补这个偏移，两者分工不同。
        lp.leftMargin = Math.round(mSelInk.centerX() - w / 2f) - previewPlate.getPaddingLeft();
        // 光晕跟着「整组数字」上移：previewView 设了 translationY=-10dp（数字整体上移），
        // 但光晕是 previewPlate 下另一个子 View，不吃 previewView 的平移，必须手动补 -10dp。
        // 下划线 positionMark() 不补 —— 用户要求线保持原位。
        lp.topMargin = Math.round(mSelInk.centerY() - h / 2f) - previewPlate.getPaddingTop()
                - mLiftNow - dp(10);
        mGlowView.setLayoutParams(lp);
        mGlowDrawable.setGlyph(glyph, size, previewView.getTypeface());
        if (BuildConfig.DEBUG) {
            final int[] pv = new int[2];
            final int[] gp = new int[2];
            final int[] pl = new int[2];
            previewView.getLocationOnScreen(pv);
            mGlowView.getLocationOnScreen(gp);
            previewPlate.getLocationOnScreen(pl);
            android.util.Log.d("CS-GLOW", "slot=" + mSelSlot + " idx=" + idx + " glyph=[" + glyph + "]"
                    + " ink=" + mSelInk + " size=" + size + " w=" + w + " h=" + h
                    + " cx=" + Math.round(mSelInk.centerX()) + " cy=" + Math.round(mSelInk.centerY())
                    + " glowBox=" + w + "x" + h + "@" + Math.round(mSelInk.centerX() - w / 2f)
                    + "," + Math.round(mSelInk.centerY() - h / 2f)
                    + " lp=" + lp.leftMargin + "," + lp.topMargin + " lift=" + mLiftNow
                    + " pv=" + pv[0] + "," + pv[1] + " plate=" + pl[0] + "," + pl[1]
                    + " glow=" + gp[0] + "," + gp[1]
                    + " padL=" + previewPlate.getPaddingLeft() + " padT=" + previewPlate.getPaddingTop());
        }
        // 光晕配色（浅色/深色两套完全不同的读法）：
        //
        // 深色模式：背景是深紫，光晕要「比背景亮」，所以取数字色并保证够亮，
        //           靠亮度差说「这个数字在发光」。
        // 浅色模式：背景是白卡，亮度已经到顶 —— 之前把光晕提亮到 0.55 亮度，
        //           结果光晕和白底几乎同色，真机看着就是「没光晕」。这里改成
        //           「数字本色往外晕开一圈」：颜色用数字自己的深色（不做任何提亮），
        //           半径与透明度由 DigitGlowDrawable.setLightTheme 那套参数负责。
        // 浅色下光晕 = 数字色**再提亮一档**：数字本身已经被推亮到 0.72，
        // 光晕要更亮才像「光从数字里透出来」；同色才不会被看成两种颜色。
        // vc145：光晕色 = 数字色**原样**，任何主题下都不做提亮。
        //
        // 起因：浅色模式下「数字提亮到 0.72 + 光晕提到 0.92」这套，对明度已经顶到头的
        // 纯色（纯黄 #FFFF00、纯青、纯洋红）根本不成立 —— 混白只会把颜色冲淡，
        // 之前试图靠挪色相补救，被用户判为「颜色不一样，误导用户」。所以浅色模式索性
        // 两种提亮全砍：数字和光晕都用用户选的同一个颜色，靠**光晕的量和半径**（见
        // DigitGlowDrawable 的 LIGHT_GAIN / 半径）来补可见度。颜色零偏差是硬要求，
        // 亮度可以妥协。
        final int glowBase = adaptPreviewColor(selColor());
        mGlowDrawable.setLightTheme(!night);
        mGlowDrawable.setColor(glowBase);
        mGlowView.setVisibility(View.VISIBLE);
    }

    /**
     * 选中那位该不该亮光晕。
     *
     * <p>两种情况不亮：①「数字颜色」总开关关着（此时整卡只是普通时间，没有逐位取色可言）；
     * ②这一位是「跟随系统」——它的颜色由系统主题决定，发光会跟状态栏对不上，用户不要。</p>
     */
    private boolean glowAllowed() {
        if (!ClockSecondsConfig.isHourColorEnabled(getContentResolver())) {
            return false;
        }
        return selColor() != ClockSecondsConfig.DIGIT_COLOR_FOLLOW;
    }

    /** 预览文本里第 slot 位数字的字符下标（预览是实时文本，不能缓存）。 */
    private int indexOfSlot(int slot) {
        final CharSequence text = previewView == null ? null : previewView.getText();
        if (text == null) {
            return -1;
        }
        for (int i = 0; i < text.length(); i++) {
            if (ClockSecondsConfig.slotOfChar(text, i) == slot) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 预览里的颜色按背景做对比度补偿，保证「预览看到的 = 状态栏显示的」。
     *
     * <p>浅底：见下方浅色分支——直接返回原色，不做任何提亮或压暗（vc145）。</p>
     *
     * <p>深底：深色数字（如深绿 #183419）几乎和卡片融成一片，光晕也就没东西可发光 →
     * 向白色混合到亮度 0.30 以上，色相保留、明度提上来（vc66 修）。</p>
     */
        /**
     * 预览卡配色：**直接复刻状态栏此刻的配色**，不再自己按卡片明暗另算一套。
     *
     * <p>状态栏会按壁纸明暗自适应：背景偏亮时把亮度 &gt; 0.55 的颜色各通道 ×0.42 压暗。
     * 以前预览按「白卡/深卡」自己算（浅色主题原样、深色主题提亮），于是亮度两头的颜色
     * （琥珀、青、lime 这类亮色，或深绿这类暗色）在预览里和状态栏里就不一样了 ——
     * 用户看到的就是「个别颜色有色差」。</p>
     *
     * <p>现在两边共用 {@link ClockSecondsConfig#adaptColorForBackground}，并且用模块每秒
     * 采样写入的「状态栏当前文字色」（{@link ClockSecondsConfig#SYS_TEXT_COLOR_KEY}）判断
     * 背景明暗 —— 状态栏画成什么样，预览就显示什么样。</p>
     */
    private int adaptPreviewColor(int color) {
        final int sys = ClockSecondsConfig.getSystemTextColor(getContentResolver(), text());
        if (color == ClockSecondsConfig.DIGIT_COLOR_FOLLOW) {
            return sys;
        }
        return ClockSecondsConfig.adaptColorForBackground(color, sys);
    }
    /**
     * 浅色调色板当前是否参与显示（U-20261115⑭）：与模块 effectiveSlotColor/gradientRawStart/End
     * 完全同语义——epoch 已置位 && 自适应开 && 系统浅色模式（secure ui_night_mode 为准，
     * 页面 Resources uiMode 只作键缺失时的回落）。
     */
    private boolean lightPaletteActive() {
        if (!mAdaptiveColor
                || !ClockSecondsConfig.isLightPaletteUsed(getContentResolver())) {
            return false;
        }
        return ClockSecondsConfig.isSystemLightMode(getContentResolver(),
                (getResources().getConfiguration().uiMode
                        & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                        != android.content.res.Configuration.UI_MODE_NIGHT_YES);
    }


    /** 选中位被抬起的高度：向上移动一点点，一眼看出「正在编辑这一位」。 */
    private int liftPx() {
        // vc240：brightenForDark 已删除 —— 预览不再自己提亮，改为完全复刻状态栏配色。
        return dp(10);
    }

    /** 只抬高绘制基线、不参与排版测量的 span（用 baselineShift，行高不变）。 */
    private static final class LiftSpan extends android.text.style.CharacterStyle
            implements android.text.style.UpdateAppearance {
        private final int mLift;
        LiftSpan(int lift) {
            mLift = lift;
        }
        @Override
        public void updateDrawState(android.text.TextPaint tp) {
            // 注意方向：这条绘制路径上 baselineShift 取正值是往下走，取负值才是抬高（真机实测）。
            tp.baselineShift -= mLift;
        }
    }

    /**
     * 未选中的位变淡。
     *
     * <p>浅底：保留色相只降不透明度，看起来就是「同一颜色的浅版」（用户要的形态）。
     * 深底：半透明叠在深色卡片上等于「直接消失」（vc65 实测），改成向卡片底色混 58%，
     * 既保留色相又能看出这是「同一行里的弱化位」。</p>
     *
     * <p>vc146 回改：vc143 为了配合「选中位提亮到 0.72」，把浅色的未选中位改成混 62% 的
     * 深色文字色 —— 结果未选中位变成一整片暗色，看着像「被涂黑了」而不是「变淡了」
     * （用户反馈：「为什么没有选中的数字变色了，而不是像以前一样变淡」）。现在选中位
     * 已经是原色不做提亮，未选中位也回到「同色半透明」这套：色相完全一致，只是淡下去。</p>
     */
    private int dimColor(int color) {
        if (night) {
            return blendColor(color, DARK_CARD, 0.58f);
        }
        return (color & 0x00FFFFFF) | 0x4D000000;   // 30% 不透明度：同色淡下去
    }

    /** 给「正在编辑的那一位」设色（-1 = 跟随系统），写 Secure 设置并由 SystemUI 立即生效。 */
    private void applyDigitColor(final int slot, final int color) {
        if (slot < 0 || slot >= ClockSecondsConfig.DIGIT_COUNT) {
            return;
        }
        // U-20261115⑧：单色取色即「用单色」——若渐变总开关还开着（如在高级页切过页签后脱同步），
        // 状态栏仍按渐变渲染、本次改色不可见；先关渐变再写色，保证立即生效。
        if (ClockSecondsConfig.isGradientEnabled(getContentResolver())) {
            mCfgGradientOn = false;
            Intent gi = new Intent(ClockSecondsConfig.ACTION_SET_GRADIENT)
                    .putExtra(ClockSecondsConfig.EXTRA_ENABLED, 0);
            applyConfig(ClockSecondsConfig.GRADIENT_ENABLED_KEY, 0, gi,
                    ok -> { if (!ok) { toastWriteFailed(); } });
        }
        // 改色即进入设置状态：同步展开，不等写配置回调（否则拖色相滑条每帧等一次写盘往返，展开明显滞后）。
        if (!mDigitsExpanded) {
            expandDigits();
        }
        // 明暗自适应浅色页：写「_light 副键」，不动常规键（issue #11）。
        // U-20261116b + U-20261116x：浅色页点「跟随系统」= 副键写 FOLLOW(0)，
        // 浅色模式下该位跟随系统文字色（effectiveSlotColor/slotColor 同步解析），
        // 深色模式继续用主键色；副键 null 只保留「未设置回落常规键」原义。
        if (mAdaptiveColor && mLightMode) {
            final boolean follow = color == ClockSecondsConfig.DIGIT_COLOR_FOLLOW;
            Integer light = follow ? ClockSecondsConfig.DIGIT_COLOR_FOLLOW : color;
            Intent li = new Intent(ClockSecondsConfig.ACTION_SET_DIGIT_LIGHT_COLOR)
                    .putExtra(ClockSecondsConfig.EXTRA_SLOT, slot)
                    .putExtra(ClockSecondsConfig.EXTRA_COLOR, color);
            applyLightConfig(ClockSecondsConfig.digitLightKey(slot), light, li, ok -> {
                if (!ok) {
                    toastWriteFailed();
                    return;
                }
                mCfgDigitLightColors = loadDigitLightColors();
                updatePreview();
            });
            return;
        }
        Intent intent = new Intent(ClockSecondsConfig.ACTION_SET_DIGIT_COLOR)
                .putExtra(ClockSecondsConfig.EXTRA_SLOT, slot)
                .putExtra(ClockSecondsConfig.EXTRA_COLOR, color);
        applyConfig(ClockSecondsConfig.DIGIT_COLOR_KEYS[slot], color, intent, ok -> {
            if (!ok) {
                toastWriteFailed();
                return;
            }
            mCfgDigitColors = ClockSecondsConfig.getDigitColors(getContentResolver());
            // 取色即视为启用：否则选了颜色看不到效果（开关只负责整体启停）。
            if (!mCfgHourColorOn && mDigitSwitch != null && !mDigitSwitch.isChecked()) {
                mDigitSwitch.setChecked(true);   // 监听里会写入启用状态并刷新界面
            }
            updatePreview();            // 字色 / 下划线 / 水滴颜色一起跟着变
            if (previewView != null) {
                previewView.post(this::positionMark);
            }
        });
    }

    /** 刷新预设色块的选中环 + 「正在编辑」行 + 底部摘要。 */
    private void refreshDigitSwatches() {
        final boolean enabled = mCfgHourColorOn;
        final int current = selColor();
        if (mPresetWrap != null) {
            int idx = 0;
            for (int r = 0; r < mPresetWrap.getChildCount(); r++) {
                android.view.ViewGroup row = (android.view.ViewGroup) mPresetWrap.getChildAt(r);
                for (int i = 0; i < row.getChildCount() && idx < HOUR_COLORS.length; i++, idx++) {
                    final View child = row.getChildAt(i);
                    child.setClickable(enabled);
                    final boolean selected = HOUR_COLORS[idx] == current;
                    child.setBackground(swatchDrawable(swatchColor(HOUR_COLORS[idx], enabled), selected));
                    child.setSelected(selected);
                }
            }
        }
        if (mCornerArcs != null) {
            mCornerArcs.setAlpha(255);
        }
        if (mDigitEditingView != null) {
            mDigitEditingView.setText(getString(R.string.settings_digit_editing, slotName(mSelSlot)));
        }
        if (mDigitSummaryView != null) {
            mDigitSummaryView.setText(getString(R.string.settings_digit_summary,
                    fieldLabel(0, 1), fieldLabel(2, 3), fieldLabel(4, 5)));
        }
        refreshGradientDots();
        if (mFollowDot != null) {
            final boolean followSel = current == ClockSecondsConfig.DIGIT_COLOR_FOLLOW;
            mFollowDot.setClickable(enabled);
            mFollowDot.setBackground(new FollowSwatchDrawable(enabled, followSel));
            mFollowDot.setSelected(followSel);
        }
    }

    /**
     * 一排预设色点的托盘容器：横向 LinearLayout，背景是自绘的浅色圆角托盘。
     * 让 10 颗圆看起来是「同一组色板」，而不是散在卡片上的圆点。
     */
    private class DigitPaletteRow extends LinearLayout {
        private final android.graphics.Paint tray = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF rf = new android.graphics.RectF();

        DigitPaletteRow(Context ctx) {
            super(ctx);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setWillNotDraw(false);
            tray.setColor(night ? 0xFF2B2440 : 0xFFF5F4FA);
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            // 手动等分：每排的圆均匀铺满整行，两端贴齐（SpaceBetween 效果）。
            final int n = getChildCount();
            if (n == 0) return;
            final int pt = getPaddingTop(), pb = getPaddingBottom();
            final int left = getPaddingLeft(), right = getWidth() - getPaddingRight();
            final int availW = right - left;
            final int childW = getChildAt(0).getMeasuredWidth();
            int gap = n > 1 ? (availW - childW * n) / (n - 1) : 0;
            if (gap < 0) gap = 0;
            int x = left;
            final int areaH = b - t - pt - pb;
            for (int i = 0; i < n; i++) {
                View c = getChildAt(i);
                int cw = c.getMeasuredWidth();
                int ch = c.getMeasuredHeight();
                int top = pt + (areaH - ch) / 2;
                c.layout(x, top, x + cw, top + ch);
                x += cw + gap;
            }
        }

        @Override
        protected void onDraw(android.graphics.Canvas canvas) {
            // 预设不加背景板：直接让圆点落在卡片底色上。
            super.onDraw(canvas);
        }
    }

    /** 某一位当前的颜色（FOLLOW = 跟随系统）。自适应浅色页优先读浅色副键：真色优先；副键显式 FOLLOW(0) = 浅色下跟随系统；未设（null）回落常规键。 */
    private int slotColor(int slot) {
        // U-20261115⑬ + U-20261116d + U-20261116x：预览与模块同语义——浅色副键真色永远优先
        // （含常规键=FOLLOW 位）；副键显式 FOLLOW(0)（浅色页点过「跟随系统」）返回 FOLLOW，
        // 预览按系统文字色渲染、「跟随系统」圆点选中态正确；副键未设（null）回落常规键。
        if (mCfgDigitColors == null || slot < 0 || slot >= mCfgDigitColors.length) {
            return ClockSecondsConfig.DIGIT_COLOR_FOLLOW;
        }
        int normal = mCfgDigitColors[slot];
        if (lightPaletteActive()) {
            Integer[] light = mCfgDigitLightColors;
            Integer c = light != null && slot >= 0 && slot < light.length ? light[slot] : null;
            if (c != null && c != ClockSecondsConfig.DIGIT_COLOR_FOLLOW) {
                return c;
            }
            if (c != null) {
                return ClockSecondsConfig.DIGIT_COLOR_FOLLOW;   // U-20261116x：浅色下跟随系统
            }
        }
        return normal;
    }

    /** 位名（时十/时个/分十/分个/秒十/秒个），随语言走 settings_digit_slots 的逗号分隔列表。 */
    private String slotName(int slot) {
        final String[] parts = getString(R.string.settings_digit_slots).split(",");
        if (slot >= 0 && slot < parts.length && parts[slot].trim().length() > 0) {
            return parts[slot].trim();
        }
        return ClockSecondsConfig.DIGIT_LABELS[
                Math.max(0, Math.min(ClockSecondsConfig.DIGIT_LABELS.length - 1, slot))];
    }

    /** 单个字段（时/分/秒）的摘要文案：两位数同色显示一个色号，不同色显示 a/b。 */
    private String fieldLabel(int a, int b) {
        final String left = colorLabel(slotColor(a));
        final String right = colorLabel(slotColor(b));
        return left.equals(right) ? left : left + "/" + right;
    }

    private String colorLabel(int color) {
        return color == ClockSecondsConfig.DIGIT_COLOR_FOLLOW
                ? getString(R.string.settings_digit_follow) : hexOf(color);
    }

    /** 调色盘：自绘 HSV 面板 + 色相条，确定后立即生效。 */
    private void showPaletteDialog(final int slot) {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(14), dp(18), dp(2));

        final HsvPickerView panel = new HsvPickerView(this, HsvPickerView.MODE_SV);
        panel.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(170)));
        final HsvPickerView hueBar = new HsvPickerView(this, HsvPickerView.MODE_HUE);
        LinearLayout.LayoutParams hueLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(26));
        hueLp.topMargin = dp(14);
        hueBar.setLayoutParams(hueLp);
        box.addView(panel);
        box.addView(hueBar);

        final TextView hex = new TextView(this);
        hex.setTextSize(13f);
        hex.setTextColor(text2());
        hex.setPadding(0, dp(12), 0, 0);
        box.addView(hex);

        // 起始色：该位当前色；跟随系统时从默认红起步。
        int start = slotColor(slot);
        if (start == ClockSecondsConfig.DIGIT_COLOR_FOLLOW) {
            start = HOUR_COLORS[0];
        }
        panel.setColor(start);
        hueBar.setColor(start);
        final Runnable syncHex = () -> hex.setText(swatchDesc(panel.getColor()));
        panel.setOnColorChanged(c -> syncHex.run());
        hueBar.setOnColorChanged(c -> {
            panel.setHue(hueBar.getHue());
            syncHex.run();
        });
        syncHex.run();

        new AlertDialog.Builder(this)
                .setTitle(R.string.settings_digit_palette)
                .setView(box)
                .setNegativeButton(R.string.settings_cancel, null)
                .setPositiveButton(android.R.string.ok,
                        (dialog, which) -> applyDigitColor(slot, panel.getColor()))
                .show();
    }

    /**
     * 测试卡片（诊断）：列出模块检测到的候选时钟，逐个勾选，找出「唯独哪个时钟让状态栏显示秒」。
     * 取消勾选的时钟模块不再接管（不显秒、不标红），可直接关掉通知栏/锁屏等误命中的时钟。
     */
    private void buildClockTestCard(LinearLayout root) {
        // 本卡片屏蔽整卡按压：只有「刷新列表」按钮保留按压反馈。
        LinearLayout card = cardNoPress();

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("时钟探测（测试）");
        title.setTextSize(15f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(text());
        title.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleRow.addView(title);

        // 刷新按钮：让 SystemUI 重新扫描并发布候选清单，再重读刷新（显示「刷新中/刷新完成」提示）。
        TextView refresh = new TextView(this);
        refresh.setText("刷新列表");
        refresh.setTextSize(12f);
        refresh.setTextColor(accent());
        refresh.setPadding(dp(10), dp(6), dp(10), dp(6));
        GradientDrawable rbg = new GradientDrawable();
        rbg.setCornerRadius(dp(999));
        rbg.setColor(night ? 0x33A98CFF : 0x336C4CF1);
        refresh.setBackground(rbg);
        mRefreshBtn = refresh;
        // 卡片整体不再按压，仅「刷新列表」按钮保留按压反馈（裁到胶囊圆角，避免高光溢出）。
        refresh.setClipToOutline(true);
        mPressTilt.register(refresh, accent());
        refresh.setOnClickListener(v -> refreshClockList());
        titleRow.addView(refresh);
        card.addView(titleRow);

        TextView sub = new TextView(this);
        sub.setText("模块会自动识别状态栏候选时钟。逐個勾选/取消，观察状态栏与通知栏秒数变化，"
                + "找出真正控制状态栏的那个；通知栏等不需要的取消勾选即可。");
        sub.setTextSize(11f);
        sub.setTextColor(text2());
        sub.setPadding(0, dp(6), 0, 0);
        card.addView(sub);

        mClockTestList = new LinearLayout(this);
        mClockTestList.setOrientation(LinearLayout.VERTICAL);
        mClockTestList.setPadding(0, dp(10), 0, 0);
        card.addView(mClockTestList);

        root.addView(card);
        refreshClockTestList();
    }

    /** 触发 SystemUI 重新扫描并发布候选清单，同时切换按钮文案为「刷新中…」。 */
    private void refreshClockList() {
        if (mRefreshBtn != null) {
            cancelRefreshCallbacks();
        }
        mRefreshPending = true;
        if (mRefreshBtn != null) {
            mRefreshBtn.setText("刷新中…");
            mRefreshBtn.setTextColor(accent());   // 复位颜色（防止上次「刷新完成」的红色残留）
        }
        try {
            Intent it = new Intent(ClockSecondsConfig.ACTION_REFRESH_CLOCK_LIST);
            it.setPackage(ClockSecondsConfig.SYSTEM_UI_PACKAGE);
            sendBroadcast(it);
        } catch (Throwable t) {
            mRefreshPending = false;
            if (mRefreshBtn != null) {
                mRefreshBtn.setText("刷新列表");
            }
            Toast.makeText(this, "刷新失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
            return;
        }
        // 兜底：即便 SystemUI 的结果广播未回（跨进程偶发丢失），也主动重读并收尾，
        // 保证按钮不会一直停在「刷新中…」。
        if (mRefreshBtn != null) {
            mRefreshFallback = this::finishClockRefresh;
            mRefreshBtn.postDelayed(mRefreshFallback, 900L);
        }
    }

    /** L8：撤销尚未执行的刷新兜底与按钮还原回调。 */
    private void cancelRefreshCallbacks() {
        if (mRefreshBtn == null) {
            return;
        }
        if (mRefreshFallback != null) {
            mRefreshBtn.removeCallbacks(mRefreshFallback);
            mRefreshFallback = null;
        }
        if (mRefreshRestore != null) {
            mRefreshBtn.removeCallbacks(mRefreshRestore);
            mRefreshRestore = null;
        }
    }

    /** 收尾一次刷新：重读候选清单、按钮显示「刷新完成」，1.5s 后还原「刷新列表」。 */
    private void finishClockRefresh() {
        if (!mRefreshPending) {
            return;
        }
        mRefreshPending = false;
        refreshClockTestList();
        if (mRefreshBtn != null) {
            if (mRefreshFallback != null) {
                mRefreshBtn.removeCallbacks(mRefreshFallback);
                mRefreshFallback = null;
            }
            if (mRefreshRestore != null) {
                mRefreshBtn.removeCallbacks(mRefreshRestore);
            }
            mRefreshBtn.setText("刷新完成");
            mRefreshBtn.setTextColor(0xFFE53935);   // 红色提醒「已刷新」
            mRefreshRestore = () -> {
                if (mRefreshBtn != null) {
                    mRefreshBtn.setText("刷新列表");
                    mRefreshBtn.setTextColor(accent());  // 恢复强调色
                }
            };
            mRefreshBtn.postDelayed(mRefreshRestore, 1500L);
        }
    }

    /** 从 SystemUI 读取候选清单与启用选择，重建列表行。 */
    private void refreshClockTestList() {
        List<Pair<String, String>> list = loadClockTestList();
        mClockEnabled.clear();
        for (Pair<String, String> e : list) {
            mClockEnabled.put(e.first, true);
        }
        Map<String, Boolean> stored = loadClockEnabledMap();
        for (Map.Entry<String, Boolean> e : stored.entrySet()) {
            mClockEnabled.put(e.getKey(), e.getValue());
        }
        mClockTestList.removeAllViews();
        if (list.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("尚未检测到时钟。请先让状态栏/通知栏时间显示出来，再点「刷新列表」。");
            empty.setTextSize(12f);
            empty.setTextColor(text3());
            empty.setPadding(0, dp(4), 0, 0);
            mClockTestList.addView(empty);
            return;
        }
        for (Pair<String, String> e : list) {
            mClockTestList.addView(makeClockTestRow(e.first, e.second));
        }
    }

    /** 一行：标签 + 开关。开关直接写 Secure（有权限）或经广播让 SystemUI 代写。 */
    private LinearLayout makeClockTestRow(final String key, String label) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(12f);
        tv.setTextColor(text());
        tv.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(tv);

        final Switch sw = new Switch(this);
        boolean on = mClockEnabled.getOrDefault(key, true);
        sw.setChecked(on);
        styleSwitch(sw);
        sw.setOnCheckedChangeListener((v, checked) -> applyClockTest(key, checked));
        row.addView(sw);
        return row;
    }

    /** 写入某候选时钟的启用/停用选择（本地合并后写 Secure，无权限则走广播）。 */
    private void applyClockTest(final String key, final boolean enabled) {
        mClockEnabled.put(key, enabled);
        JSONObject obj = new JSONObject();
        try {
            for (Map.Entry<String, Boolean> e : mClockEnabled.entrySet()) {
                obj.put(e.getKey(), e.getValue());
            }
        } catch (Throwable ignored) {
            // 构建 JSON 失败不打断交互
        }
        String json = obj.toString();
        // 始终以广播把「全量启用映射」发给 SystemUI（即便本应用恰好有 WRITE_SECURE_SETTINGS 也发，
        // 不再 return 提前返回），避免 SystemUI 未收到通知、或只收到单键而丢失其它勾选状态。
        if (BuildConfig.DEBUG) {
            android.util.Log.d("ClockSeconds",
                    "applyClockTest key=" + key + " enabled=" + enabled + " map=" + json);
        }
        try {
            Intent it = new Intent(ClockSecondsConfig.ACTION_SET_CLOCK_TEST)
                    .putExtra(ClockSecondsConfig.EXTRA_CLOCK_KEY, key)
                    .putExtra(ClockSecondsConfig.EXTRA_CLOCK_ENABLED, enabled ? 1 : 0)
                    .putExtra(ClockSecondsConfig.EXTRA_CLOCK_ENABLED_MAP, json);
            it.setPackage(ClockSecondsConfig.SYSTEM_UI_PACKAGE);
            sendBroadcast(it);
        } catch (Throwable t) {
            Toast.makeText(this, "切换失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    /** 读取候选时钟清单：Secure 中的 JSON 数组 [{"k":key,"l":label}]。 */
    private List<Pair<String, String>> loadClockTestList() {
        List<Pair<String, String>> out = new ArrayList<>();
        try {
            String s = Settings.Secure.getString(getContentResolver(),
                    ClockSecondsConfig.CLOCK_TEST_LIST_KEY);
            if (s != null && !s.isEmpty()) {
                JSONArray arr = new JSONArray(s);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    out.add(new Pair<>(o.getString("k"), o.getString("l")));
                }
            }
        } catch (Throwable ignored) {
            // 读取失败按空列表处理
        }
        return out;
    }

    /** 读取用户对候选时钟的启用选择：Secure 中的 JSON 对象 {key:bool}。 */
    private Map<String, Boolean> loadClockEnabledMap() {
        Map<String, Boolean> m = new HashMap<>();
        try {
            String s = Settings.Secure.getString(getContentResolver(),
                    ClockSecondsConfig.CLOCK_TEST_ENABLED_KEY);
            if (s != null && !s.isEmpty()) {
                JSONObject o = new JSONObject(s);
                Iterator<String> it = o.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    m.put(k, o.getBoolean(k));
                }
            }
        } catch (Throwable ignored) {
            // 读取失败按全启用处理
        }
        return m;
    }

    // ==================================================================
    // 诊断卡片：一键重启 SystemUI + 一次性全量诊断（无需翻 logcat）
    // ==================================================================

    private void buildDiagnosticCard(LinearLayout root) {
        // 本卡片屏蔽整卡按压：只有「重启 SystemUI / 运行诊断」按钮保留按压反馈。
        LinearLayout card = cardNoPress();
        card.setPadding(dp(18), dp(16), dp(18), dp(16));

        TextView title = new TextView(this);
        title.setText("诊断与工具");
        title.setTextSize(15f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(text());
        card.addView(title);

        TextView hint = new TextView(this);
        hint.setText("一键诊断可一次性定位「时钟未识别 / 边界算错 / 触摸被拦截」；重启 SystemUI 免 adb 重新加载模块。"
                + "诊断状态栏前先点一下状态栏；诊断通知栏时间时，点「运行诊断」后立即下拉通知栏，3 秒后自动取样。");
        hint.setTextSize(11f);
        hint.setTextColor(text2());
        hint.setPadding(0, dp(4), 0, dp(10));
        hint.setLineSpacing(dp(2), 1f);
        card.addView(hint);

        // 本机字体「冒号对齐」体检（vc347）：与模块是否注入无关，直接按预览钟同款字体量字形边界，
        // 方便用户（尤其换机型 / 非 ColorOS 用户）反馈冒号偏移时提供数据。
        TextView fontInfo = new TextView(this);
        fontInfo.setTextSize(11f);
        fontInfo.setTextColor(text2());
        fontInfo.setPadding(0, dp(2), 0, dp(8));
        fontInfo.setText("本机预览字体：" + describePreviewColonMetrics());
        card.addView(fontInfo);

        // 按钮行：重启 / 诊断。
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView restartBtn = pillButton("重启 SystemUI");
        restartBtn.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) {{
            setMarginEnd(dp(8));
        }});
        restartBtn.setOnClickListener(v -> {
            // 记录重启前的心跳时间戳，用于重启后确认模块真的重新加载了。
            long beforeTs = ClockSecondsConfig.parseActiveTs(
                    ClockSecondsConfig.readActiveHeartbeat(getContentResolver()));
            try {
                Intent it = new Intent(ClockSecondsConfig.ACTION_RESTART_SYSTEMUI);
                it.setPackage(ClockSecondsConfig.SYSTEM_UI_PACKAGE);
                sendBroadcast(it);
                Toast.makeText(this, "正在重启 SystemUI…", Toast.LENGTH_SHORT).show();
            } catch (Throwable t) {
                Toast.makeText(this, "重启失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
                return;
            }
            pollRestartConfirm(beforeTs, 0);
        });
        row.addView(restartBtn);
        restartBtn.setClipToOutline(true);
        mPressTilt.register(restartBtn, 0xFFFFFFFF);   // 实心强调色底：白色高光才有反馈

        TextView diagBtn = pillButton("运行诊断");
        diagBtn.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        diagBtn.setOnClickListener(v -> {
            mDiagPending = true;
            if (mDiagView != null) {
                mDiagView.setText("3 秒后取样：请立即下拉通知栏（诊断状态栏则点一下状态栏）…");
            }
            mPingHandler.removeCallbacks(mDiagSendRunnable);
            mDiagSendRunnable = () -> {
                if (!mDiagPending) {
                    return;
                }
                try {
                    Intent it = new Intent(ClockSecondsConfig.ACTION_RUN_DIAGNOSTIC);
                    it.setPackage(ClockSecondsConfig.SYSTEM_UI_PACKAGE);
                    sendBroadcast(it);
                } catch (Throwable t) {
                    mDiagPending = false;
                    mPingHandler.removeCallbacks(mDiagTimeout);
                    Toast.makeText(this, "诊断失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
                }
            };
            // 超时兜底：模块未就绪时避免一直停在「诊断中…」。
            mPingHandler.removeCallbacks(mDiagTimeout);
            mPingHandler.postDelayed(mDiagSendRunnable, 3000L);
            mPingHandler.postDelayed(mDiagTimeout, 8000L);
        });
        row.addView(diagBtn);
        diagBtn.setClipToOutline(true);
        mPressTilt.register(diagBtn, 0xFFFFFFFF);   // 实心强调色底：白色高光才有反馈
        card.addView(row);

        // 更新后一键生效：重启 SystemUI（模块新代码）+ 重开本应用（界面新代码），免手动两步。
        TextView fullRestartBtn = new TextView(this);
        fullRestartBtn.setText("更新后一键生效（重启系统界面 + 重开应用）");
        fullRestartBtn.setTextSize(12f);
        fullRestartBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        fullRestartBtn.setTextColor(accent());
        fullRestartBtn.setGravity(Gravity.CENTER);
        fullRestartBtn.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable frBg = new GradientDrawable();
        frBg.setCornerRadius(dp(999));
        frBg.setColor(night ? 0x33A98CFF : 0x336C4CF1);
        fullRestartBtn.setBackground(frBg);
        fullRestartBtn.setClickable(true);
        fullRestartBtn.setClipToOutline(true);
        mPressTilt.register(fullRestartBtn, accent());
        LinearLayout.LayoutParams frLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        frLp.topMargin = dp(10);
        fullRestartBtn.setLayoutParams(frLp);
        fullRestartBtn.setOnClickListener(v -> showFullRestartDialog());
        card.addView(fullRestartBtn);

        mDiagView = new TextView(this);
        mDiagView.setTextSize(11f);
        mDiagView.setTypeface(Typeface.create("monospace", Typeface.NORMAL));
        mDiagView.setTextColor(text2());
        mDiagView.setPadding(dp(8), dp(10), dp(8), dp(4));
        GradientDrawable diagBg = new GradientDrawable();
        diagBg.setCornerRadius(dp(10));
        diagBg.setColor(night ? 0xFF1A1A22 : 0xFFF2F2F7);
        mDiagView.setBackground(diagBg);
        mDiagView.setText("点「运行诊断」查看结果。");
        card.addView(mDiagView);

        // 诊断结果直接保存到手机「下载/ClockSeconds」，并显示路径，方便用户找到文件回传。
        TextView saveBtn = pillButton("下载诊断结果");
        LinearLayout.LayoutParams cpLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cpLp.topMargin = dp(8);
        saveBtn.setLayoutParams(cpLp);
        saveBtn.setOnClickListener(v -> saveDiagnosticToDownloads());
        saveBtn.setClipToOutline(true);
        mPressTilt.register(saveBtn, 0xFFFFFFFF);
        card.addView(saveBtn);

        mDiagPathView = new TextView(this);
        mDiagPathView.setTextSize(11f);
        mDiagPathView.setTextColor(text2());
        mDiagPathView.setPadding(dp(8), dp(2), dp(8), dp(6));
        mDiagPathView.setText("诊断文件保存位置：尚未保存");
        card.addView(mDiagPathView);

        root.addView(card);
    }

    /** vc727: 诊断摘要里只显示类名最后一段。 */
    private static String shortClass(String s) {
        if (s == null) return "?";
        int i = s.lastIndexOf('.');
        return i >= 0 ? s.substring(i + 1) : s;
    }

    /** vc429：把诊断 JSON 保存到公共 Download/ClockSeconds，文件名=机型+模块版本+时间。 */
    private static String safeFileName(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            b.append(Character.isLetterOrDigit(c) || c == '-' || c == '_' || c == '.' ? c : '_');
        }
        return b.toString();
    }

    private void saveDiagnosticToDownloads() {
        if (mDiagJson.isEmpty()) {
            // vc614：模块未响应时也允许下载本地激活自检
            mDiagJson = buildLocalDiagnosticJson(false);
        }
        try {
            String model = safeFileName(Build.MODEL);
            String version = safeFileName(BuildConfig.VERSION_NAME);
            String time = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault()).format(new Date());
            // vc431: <时间>-vc<versionCode>-<模块版本>-ClockSeconds-<机型>.txt
            String name = time + "-vc" + BuildConfig.VERSION_CODE
                    + "-" + version + "-ClockSeconds-" + model + ".txt";
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            values.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
            values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/ClockSeconds");
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            ContentResolver cr = getContentResolver();
            Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new IllegalStateException("无法创建下载文件");
            OutputStream os = cr.openOutputStream(uri);
            if (os == null) throw new IllegalStateException("无法写入下载文件");
            try {
                os.write(mDiagJson.getBytes("UTF-8"));
                os.flush();
            } finally {
                os.close();
            }
            values.clear();
            values.put(MediaStore.MediaColumns.IS_PENDING, 0);
            cr.update(uri, values, null, null);
            String path = "内部存储/" + Environment.DIRECTORY_DOWNLOADS + "/ClockSeconds/" + name;
            if (mDiagPathView != null) mDiagPathView.setText("诊断文件：" + path);
            Toast.makeText(this, "已保存到下载目录", Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(this, "保存失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    // ==================================================================
    // 激活状态卡片：一键探测模块是否已注入 SystemUI 并正在运行
    // ==================================================================

    private void buildActivationCard(LinearLayout root) {
        LinearLayout card = card();
        card.setPadding(dp(18), dp(14), dp(18), dp(14));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        mActiveDot = new View(this);
        int dotSize = dp(12);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(0xFFFFB300);
        dot.setSize(dotSize, dotSize);
        mActiveDot.setBackground(dot);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dotSize, dotSize);
        dotLp.setMarginEnd(dp(10));
        mActiveDot.setLayoutParams(dotLp);
        row.addView(mActiveDot);

        mActiveText = new TextView(this);
        mActiveText.setTextSize(13f);
        mActiveText.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        mActiveText.setTextColor(text());
        mActiveText.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        mActiveText.setText(chineseText("正在检测模块状态…", "Checking module status…"));
        row.addView(mActiveText);

        TextView recheck = pillButton(chineseText("重新检测", "Recheck"));
        recheck.setTextSize(12f);
        recheck.setPadding(dp(14), dp(6), dp(14), dp(6));
        recheck.setOnClickListener(v -> pingModule());
        row.addView(recheck);

        card.addView(row);



        root.addView(card);
        mActivationCard = card;
        // 默认隐藏：已激活时不占位置；只有真检测出未激活，setActiveState 才把它放出来。
        card.setVisibility(View.GONE);
        setActiveState(ACTIVE_CHECKING, null, false);
    }

    /** vc614：把设置页本地激活自检写入诊断 JSON（与模块回传的 activation 块互补）。 */
    private void appendActivationSelfCheck(org.json.JSONObject target) {
        try {
            org.json.JSONObject a = new org.json.JSONObject();
            a.put("state", mActiveText != null ? mActiveText.getText().toString() : "");
            a.put("installedVersion", BuildConfig.VERSION_NAME);
            a.put("installedVersionCode", BuildConfig.VERSION_CODE);
            String hb = ClockSecondsConfig.readActiveHeartbeat(getContentResolver());
            long ts = ClockSecondsConfig.parseActiveTs(hb);
            long now = System.currentTimeMillis();
            a.put("heartbeatRaw", hb);
            a.put("heartbeatVersion", ClockSecondsConfig.parseActiveVersion(hb));
            a.put("heartbeatTs", ts);
            a.put("heartbeatAgeSec", ts > 0 ? (now - ts) / 1000L : -1);
            a.put("lsposedApiLevel", ClockSecondsConfig.getLsposedApiLevel(getContentResolver()));
            a.put("package", getPackageName());
            a.put("model", Build.MANUFACTURER + " " + Build.MODEL);
            a.put("android", Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")");
            a.put("buildTags", Build.TAGS);
            a.put("suDetected", suDetected());
            a.put("lsposedManagerDetected", lsposedManagerDetected());
            a.put("otherPongPackage", mOtherPongPackage);
            target.put("activationLocal", a);
        } catch (Throwable ignored) {
            // 自检写入失败不影响主诊断
        }
    }

    /** vc614：人读版激活自检，追加在「运行诊断」结果下方。 */
    private String activationSummaryText() {
        final String nl = System.lineSeparator();
        StringBuilder sb = new StringBuilder();
        sb.append(nl).append("【激活自检】").append(nl);
        sb.append("状态：").append(mActiveText != null ? mActiveText.getText() : "").append(nl);
        String hb = ClockSecondsConfig.readActiveHeartbeat(getContentResolver());
        long ts = ClockSecondsConfig.parseActiveTs(hb);
        long now = System.currentTimeMillis();
        sb.append("心跳：").append(hb.isEmpty() ? "(无)" : hb).append(nl);
        sb.append("心跳版本：").append(ClockSecondsConfig.parseActiveVersion(hb)).append(nl);
        sb.append("心跳年龄：").append(ts > 0 ? ((now - ts) / 1000L) + "s" : "-").append(nl);
        int api = ClockSecondsConfig.getLsposedApiLevel(getContentResolver());
        sb.append("LSPosed API：").append(api > 0 ? api : "未知").append(nl);
        sb.append("补丁版本：v").append(BuildConfig.VERSION_NAME)
                .append(" (vc").append(BuildConfig.VERSION_CODE).append(")").append(nl);
        sb.append("环境：").append(suDetected() ? "检测到 su" : "未检测到 su")
                .append("；").append(lsposedManagerDetected() ? "LSPosed 管理器已安装" : "未检测到 LSPosed 管理器")
                .append("；Build.TAGS=").append(Build.TAGS).append(nl);
        return sb.toString();
    }

    /** vc614：模块未响应时也生成一份可下载的本地激活诊断文档。 */
    private String buildLocalDiagnosticJson(boolean timeout) {
        org.json.JSONObject root = new org.json.JSONObject();
        try {
            root.put("diagnosticType", "activation-only");
            root.put("moduleResponded", false);
            root.put("timeout", timeout);
            root.put("timestamp", new java.util.Date().toString());
            appendActivationSelfCheck(root);
        } catch (Throwable ignored) {
            // 字段失败时仍返回至少一个 JSON
        }
        return root.toString();
    }

    /** 简单探测常见 su 路径（只作为排障提示，不代表 LSPosed 一定生效）。 */
    private static boolean suDetected() {
        String[] paths = {"/system/bin/su", "/system/xbin/su", "/sbin/su",
                "/vendor/bin/su", "/system/sd/xbin/su", "/system/app/Superuser.apk"};
        for (String p : paths) {
            try {
                if (new java.io.File(p).exists()) return true;
            } catch (Throwable ignored) {
                // 单个路径不可读不影响其它路径
            }
        }
        return false;
    }

    /** 是否安装了 LSPosed 管理器（未安装/被隐藏时只作提示）。 */
    private boolean lsposedManagerDetected() {
        try {
            getPackageManager().getPackageInfo("org.lsposed.manager", 0);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    // ==================================================================
    // 双版本共存强制提醒：legacy 与 API 102 同时安装时，两份模块都会 hook SystemUI，
    // 每秒各自写一次时钟文本 → 时间闪烁、颜色来回跳、秒数看起来卡住，现象很像「模块坏了」。
    // 因此设置页顶部常驻红色提醒卡（不可关闭），另在打开设置页时弹一次 Toast。
    // ==================================================================

    /** 另一个 flavor 的包名：legacy 与 modern 互为兄弟（modern 带 .modern 后缀）。 */
    private String siblingPackage() {
        String self = BuildConfig.APPLICATION_ID;
        return self.endsWith(".modern")
                ? "io.github.kelebao.colorosclockseconds"
                : "io.github.kelebao.colorosclockseconds.modern";
    }

    /** 兄弟版本是否已安装（Android 11+ 需要 AndroidManifest 的 <queries> 才看得见对方）。 */
    private boolean isSiblingInstalled() {
        try {
            getPackageManager().getPackageInfo(siblingPackage(), 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private void buildDualInstallCard(LinearLayout root) {
        if (!isSiblingInstalled()) {
            return;
        }
        final String other = siblingPackage();
        LinearLayout card = card();
        card.setPadding(dp(16), dp(14), dp(16), dp(14));

        TextView title = new TextView(this);
        title.setText(chineseText("⚠ 同时安装了两个版本", "⚠ Two versions installed"));
        title.setTextSize(14f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setTextColor(0xFFE53935);
        card.addView(title);

        TextView body = new TextView(this);
        body.setText(chineseText(
                "检测到另一个版本也已安装：" + other
                        + "\n两个版本都会 hook 系统界面，同一秒各写一次时钟文本，会出现时间闪烁、颜色来回跳、秒数卡住等问题。请只保留一个版本。",
                "Another version is also installed: " + other
                        + "\nBoth hook SystemUI and write the clock text twice per second, causing flicker, color jumps and stuck seconds. Keep only one version."));
        body.setTextSize(12.5f);
        body.setTextColor(text2());
        body.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bodyLp.topMargin = dp(6);
        body.setLayoutParams(bodyLp);
        card.addView(body);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(10);
        row.setLayoutParams(rowLp);

        TextView uninstall = pillButton(chineseText("卸载另一个版本", "Uninstall the other"));
        uninstall.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + other)));
            } catch (Throwable t) {
                Toast.makeText(this, chineseText("无法调起卸载：", "Cannot open uninstall: ") + t.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
        row.addView(uninstall);

        TextView recheck = new TextView(this);
        recheck.setText(chineseText("已卸载，重新检测", "Uninstalled, recheck"));
        recheck.setTextSize(12f);
        recheck.setTextColor(text3());
        recheck.setPadding(dp(12), dp(8), dp(12), dp(8));
        recheck.setOnClickListener(v -> {
            if (!isSiblingInstalled()) {
                card.setVisibility(View.GONE);
                Toast.makeText(this, chineseText("已只剩一个版本 ✓", "Only one version left ✓"), Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, chineseText("另一个版本仍在：请先在系统里卸载", "The other version is still installed: uninstall it in Settings first"), Toast.LENGTH_LONG).show();
            }
        });
        LinearLayout.LayoutParams reLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        reLp.leftMargin = dp(10);
        recheck.setLayoutParams(reLp);
        row.addView(recheck);

        card.addView(row);
        root.addView(card);
        card.post(() -> Toast.makeText(this,
                chineseText(
                        "检测到同时安装了 legacy 与 API 102 两个版本，请卸载其中一个（两份会同时 hook 系统界面）",
                        "Both legacy and API 102 are installed; uninstall one (both hook SystemUI)"),
                Toast.LENGTH_LONG).show());
    }

    /** PING 发出时间：仅用于 debug 日志定位回传时序。 */
    private volatile long mPingSentAt;
    /** 最近一次 PONG 来自另一个包时的包名。 */
    private volatile String mOtherPongPackage = "";
    /** 超时兜底后是否已用心跳重判，避免重复提示。 */
    private volatile boolean mPingFallbackUsed;

    /**
     * vc614：向 SystemUI 发 PING 探测激活。
     * 4s 内收到 PONG 直接判激活；超时后读心跳二次判定——心跳落在本次开机之后说明
     * 本 boot 内模块确实注入过，只是回传丢失/延迟（常见于刚重启 SystemUI 或 ROM 限制广播），
     * 不再误报「未激活」。
     */
    private void pingModule() {
        setActiveState(ACTIVE_CHECKING, null, false);
        mPingHandler.removeCallbacks(mPingTimeout);
        mPingHandler.removeCallbacks(mPingRetryRunnable);
        mPingAttempt = 0;
        mPingFallbackUsed = false;
        mOtherPongPackage = "";
        sendPingAttempt();
    }

    /** 发一次 PING；首次等 4s，重试等 2.5s。 */
    private void sendPingAttempt() {
        mPingSentAt = System.currentTimeMillis();
        try {
            Intent it = new Intent(ClockSecondsConfig.ACTION_PING_MODULE);
            it.setPackage(ClockSecondsConfig.SYSTEM_UI_PACKAGE);
            sendBroadcast(it);
        } catch (Throwable t) {
            onPingAttemptTimeout();
            return;
        }
        mPingHandler.removeCallbacks(mPingTimeout);
        mPingHandler.postDelayed(mPingTimeout, mPingAttempt == 0 ? 4000L : 2500L);
    }

    /**
     * vc616：首次 PING 超时后不立刻报黄色提示，自动再重试 2 次（共 3 次）。
     * 刚重启 SystemUI / 广播延迟时，后面一次通常就能收到 PONG，避免短暂误报吓到用户。
     */
    private void onPingAttemptTimeout() {
        if (mPingFallbackUsed) return;
        if (mPingAttempt < PING_MAX_RETRIES) {
            mPingAttempt++;
            if (mActiveText != null) {
                mActiveText.setText(zhLocale()
                        ? "正在重试检测（" + (mPingAttempt + 1) + "/" + (PING_MAX_RETRIES + 1) + "）…"
                        : "Retrying (" + (mPingAttempt + 1) + "/" + (PING_MAX_RETRIES + 1) + ")…");
            }
            mPingHandler.removeCallbacks(mPingRetryRunnable);
            mPingHandler.postDelayed(mPingRetryRunnable, 400L);
            return;
        }
        applyActivationVerdict();
    }

    /** 收到 SystemUI 的 PONG：先看包名/版本码，防止把另一个包或旧代码误判成当前版本。 */
    private void onModulePong(String version, boolean secondsOn, int code, String pkg) {
        mPingHandler.removeCallbacks(mPingTimeout);
        mPingHandler.removeCallbacks(mPingRetryRunnable);
        mPingAttempt = 0;
        String self = getPackageName();
        if (pkg != null && !pkg.isEmpty() && !pkg.equals(self)) {
            mOtherPongPackage = pkg;
            setActiveState(ACTIVE_OTHER_FLAVOR, version, secondsOn);
            return;
        }
        mOtherPongPackage = "";
        if (code > 0 && code != BuildConfig.VERSION_CODE) {
            setActiveState(ACTIVE_NO_MISMATCH, version, secondsOn);
            return;
        }
        setActiveState(ACTIVE_YES, version, secondsOn);
    }

    /**
     * vc614：超时/异常后的分层判定。按心跳是否落在本次开机之后、版本是否匹配
     * 给出 2/3/1 三种结论，替代旧的单次 PONG 判决。
     */
    private void applyActivationVerdict() {
        if (mPingFallbackUsed) return;
        mPingFallbackUsed = true;
        String hb = ClockSecondsConfig.readActiveHeartbeat(getContentResolver());
        long now = System.currentTimeMillis();
        long bootTime = now - android.os.SystemClock.elapsedRealtime();
        int verdict = ClockSecondsConfig.activationVerdict(false, hb, now, bootTime,
                BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME);
        if (verdict == 2) {
            setActiveState(ACTIVE_LIKELY, ClockSecondsConfig.parseActiveVersion(hb), false);
        } else if (verdict == 3) {
            setActiveState(ACTIVE_NO_MISMATCH, ClockSecondsConfig.parseActiveVersion(hb), false);
        } else {
            setActiveState(ACTIVE_NO, null, false);
        }
    }

    private void setActiveState(int state, String version, boolean secondsOn) {
        // vc614：PONG 回来但版本与已安装包不一致 → SystemUI 里仍是旧注入代码
        // （覆盖安装后未重启 SystemUI / LSPosed 仍缓存旧 APK 路径），不能显示绿色已激活。
        if (state == ACTIVE_YES && version != null && !version.isEmpty()
                && !version.equals(BuildConfig.VERSION_NAME)) {
            state = ACTIVE_NO_MISMATCH;
        }
        int color;
        String msg;
        if (state == ACTIVE_YES) {
            color = 0xFF4CAF50;
            StringBuilder sb = new StringBuilder(chineseText("模块已激活", "Module active"));
            if (version != null && !version.isEmpty()) {
                sb.append(" · v").append(version);
            }
            sb.append(chineseText("（显秒", " (seconds: "))
                    .append(chineseText(secondsOn ? "开" : "关", secondsOn ? "on" : "off"))
                    .append(chineseText("）", ")"));
            msg = sb.toString();
        } else if (state == ACTIVE_OTHER_FLAVOR) {
            color = 0xFFFFB300;
            StringBuilder sb = new StringBuilder(chineseText("检测到另一个版本仍在系统界面运行", "Another version is still running in SystemUI"));
            if (version != null && !version.isEmpty()) sb.append(" (v").append(version).append(")");
            if (mOtherPongPackage != null && !mOtherPongPackage.isEmpty()) {
                sb.append(" (").append(mOtherPongPackage).append(")");
            }
            sb.append(chineseText(
                    "。如果已经卸载/切换版本，SystemUI 仍持有旧代码，必须重启 SystemUI 或手机；如果两个版本都装着，请只保留一个",
                    ". If it was uninstalled or switched, SystemUI still holds old code: restart SystemUI or the device; if both are installed, keep only one"));
            msg = sb.toString();
        } else if (state == ACTIVE_LIKELY) {
            color = 0xFFFFB300;
            StringBuilder sb = new StringBuilder(chineseText("本次开机后模块注入过", "Module was injected this boot"));
            if (version != null && !version.isEmpty()) sb.append(" (heartbeat v").append(version).append(")");
            sb.append(chineseText(
                    "，但本次 PING 无响应：SystemUI 可能刚重启/正忙，或回传被系统拦截。请点「重新检测」；仍不行用「重启 SystemUI」",
                    ", but PING got no reply: SystemUI may have just restarted, be busy, or the reply was blocked. Tap Recheck; if it still fails, restart SystemUI"));
            msg = sb.toString();
        } else if (state == ACTIVE_NO_MISMATCH) {
            color = 0xFFFFB300;
            StringBuilder sb = new StringBuilder(chineseText("模块在运行，但运行的是旧版本", "Module is running an old version"));
            if (version != null && !version.isEmpty()) sb.append(" v").append(version);
            sb.append(" (installed v").append(BuildConfig.VERSION_NAME).append("). ");
            sb.append(chineseText("覆盖更新后请点「重启 SystemUI」或重启手机，再重新检测", "After an update, restart SystemUI or the device, then recheck"));
            msg = sb.toString();
        } else if (state == ACTIVE_NO) {
            color = 0xFFE53935;
            msg = chineseText(
                    "未检测到模块运行。若已勾选仍提示：① 临时 root 重启后 LSPosed 未生效，请先恢复 root 再重启手机；② LSPosed 未勾选「系统界面」作用域；③ LSPosed 安全模式（重启手机恢复）；④ modern/legacy 包装反了。检查后点「重新检测」",
                    "Module not detected. If still shown after enabling it: (1) temporary root can leave LSPosed inactive, restore root and reboot; (2) enable the SystemUI scope in LSPosed; (3) LSPosed safe mode (reboot to recover); (4) modern/legacy packages are swapped. Fix these and tap Recheck");
        } else {
            color = 0xFFFFB300;
            msg = chineseText("正在检测模块状态…", "Checking module status…");
        }
        if (mActiveDot != null && mActiveDot.getBackground() instanceof GradientDrawable) {
            ((GradientDrawable) mActiveDot.getBackground()).setColor(color);
        }
        if (mActiveText != null) {
            mActiveText.setText(msg);
        }
        // 已激活 → 整张卡收掉（用户明确要求：激活了就别显示）；未激活 → 才提示。
        if (mActivationCard != null) {
            if (state == ACTIVE_YES || state == ACTIVE_NO
                    || state == ACTIVE_NO_MISMATCH || state == ACTIVE_LIKELY
                    || state == ACTIVE_OTHER_FLAVOR) {
                final int want = (state == ACTIVE_YES) ? View.GONE : View.VISIBLE;
                if (mActivationCard.getVisibility() != want) {
                    beginSmoothLayout();
                    mActivationCard.setVisibility(want);
                }
            }
        }
        // DEBUG 构建把本地判定结果打到 logcat，便于 adb 读取验证 PONG 是否真正送达应用
        // （uiautomator dump 因持续呼吸灯动画无法稳定抓帧，改用 logcat 信号更可靠）。
        if (BuildConfig.DEBUG) {
            String tag = "ClockSeconds";
            String code = state == ACTIVE_YES ? "ACTIVE_YES"
                    : state == ACTIVE_NO ? "ACTIVE_NO"
                    : state == ACTIVE_NO_MISMATCH ? "ACTIVE_NO_MISMATCH"
                    : state == ACTIVE_LIKELY ? "ACTIVE_LIKELY"
                    : state == ACTIVE_OTHER_FLAVOR ? "ACTIVE_OTHER_FLAVOR" : "ACTIVE_CHECKING";
            String hb = ClockSecondsConfig.readActiveHeartbeat(getContentResolver());
            android.util.Log.d(tag, "[activation] state=" + code + " msg=" + msg
                    + " ver=" + (version != null ? version : "") + " secondsOn=" + secondsOn
                    + " hb=" + hb + " sentAt=" + mPingSentAt
                    + " attempt=" + mPingAttempt);
        }
    }

    /** 统一药丸按钮样式（同「自动检测」主按钮）。 */
    private TextView pillButton(String text) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(13f);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setTextColor(0xFFFFFFFF);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(999));
        bg.setColor(accent());
        b.setBackground(bg);
        b.setClickable(true);
        return b;
    }

    /** 按预览钟同款字体测量冒号字形，返回字号与需要抬升的像素数（仅用于诊断展示）。 */
    private String describePreviewColonMetrics() {
        try {
            android.text.TextPaint tp = new android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            tp.setTextSize(44f * getResources().getDisplayMetrics().scaledDensity);
            tp.setFakeBoldText(true);
            tp.setFontFeatureSettings("tnum");
            android.graphics.Rect digit = new android.graphics.Rect();
            android.graphics.Rect colon = new android.graphics.Rect();
            tp.getTextBounds("0", 0, 1, digit);
            tp.getTextBounds(":", 0, 1, colon);
            int lift = io.github.kelebao.colorosclockseconds.ColonLiftSpan.computeLift(tp);
            return "字号 " + (int) tp.getTextSize() + "px，数字 0 [" + digit.top + "," + digit.bottom
                    + "]，冒号 [" + colon.top + "," + colon.bottom + "]，抬升 " + lift + "px";
        } catch (Throwable t) {
            return "测量失败：" + t;
        }
    }

    /** 把 SystemUI 回传的诊断 JSON 渲染成易读文本。 */
    /** 颜色体检结果是否属于「掉色」（no_span / stripped）——跨机型诊断时优先展示。 */
    private static boolean isColorLost(JSONObject d) {
        JSONObject cc = d.optJSONObject("colorCheck");
        if (cc == null) {
            return false;
        }
        String st = cc.optString("state", "");
        return "no_span".equals(st) || "stripped".equals(st);
    }

    /** vc360：通知栏时钟掉色（no_span / stripped）优先于状态栏结论展示。 */
    private static boolean isQsColorLost(JSONObject d) {
        JSONObject q = d.optJSONObject("qsCheck");
        return q != null && q.optBoolean("colorLost", false);
    }

    /** vc360：候选里是否存在「看起来像时钟但没识别为通知栏」的视图。 */
    private static boolean sQsUnrecognizedCandidate(JSONObject d) {
        org.json.JSONArray arr = d.optJSONArray("candidates");
        if (arr == null) {
            return false;
        }
        for (int i = 0; i < arr.length(); i++) {
            JSONObject c = arr.optJSONObject(i);
            if (c != null && !c.optBoolean("isStatusBar", false) && c.optString("qsMatch", "").isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** vc360：把通知栏颜色体检的 state 翻成用户能看懂的话。 */
    private static String qsColorText(JSONObject c) {
        String st = c.optString("state", "");
        if ("ok_gradient".equals(st)) {
            return "正常 ✓（渐变整串色带）";
        }
        if ("ok".equals(st)) {
            return "正常 ✓（色标 " + colorHex(c.optInt("spanColor", -1)) + "）";
        }
        if ("no_span".equals(st)) {
            return "⚠ 掉色：文本还在，颜色标记没了";
        }
        if ("stripped".equals(st)) {
            return "⚠ 掉色：文本被洗成纯文本";
        }
        if ("follow_only".equals(st)) {
            return "未设自定义色，跟随系统（正常）";
        }
        if ("qs_off".equals(st)) {
            return "通知栏跟随开关未开";
        }
        if ("hour_color_off".equals(st)) {
            return "小时颜色总开关未开";
        }
        if ("disabled".equals(st)) {
            return "测试卡里已关闭该时钟";
        }
        return "未知状态：" + st;
    }

    private void renderDiagnostic(String json) {
        if (mDiagView == null) {
            return;
        }
        if (!isModuleDiagnostic(json)) {
            showInvalidDiagnostic();
            return;
        }
        try {
            JSONObject d = new JSONObject(json);
            mDiagJson = json;
            try {
                JSONObject merged = new JSONObject(json);
                merged.put("moduleResponded", true);
                appendActivationSelfCheck(merged);
                merged.put("widgetCheck", io.github.kelebao.colorosclockseconds.widget.DesktopClockWidgetProvider.healthJson(this));
                merged.put("weatherWidgetCheck", io.github.kelebao.colorosclockseconds.widget.WeatherClockWidgetProvider.buildWidgetReport());
                // vc577: 把本机屏幕/字体与每个组件的真实槽位、缩放系数并进诊断，
                // 跨机型排版问题据此精确定位（不再靠截图反推）。
                try {
                    merged.put("deviceLayout",
                            io.github.kelebao.colorosclockseconds.widget.DeviceLayoutReport.toJson(this));
                } catch (Throwable ignored) {}
                mDiagJson = merged.toString();
            } catch (Throwable ignored) {}
            StringBuilder sb = new StringBuilder();
            String doneTime = new java.text.SimpleDateFormat("HH:mm:ss",
                    java.util.Locale.getDefault()).format(new java.util.Date());
            sb.append("✅ 诊断完成 ").append(doneTime).append("\n\n");
            try {
                String weatherWidget = new JSONObject(mDiagJson).optString("weatherWidgetCheck", "");
                if (!weatherWidget.isEmpty()) {
                    sb.append("【天气组件空白检测】\n");
                    for (String line : weatherWidget.split("\n")) {
                        if (line.startsWith("VERDICT=") || line.startsWith("WIDGET_IDS=")
                                || line.startsWith("WIDGET id=") || line.startsWith("DENSITY=")
                                || line.startsWith("SIC-WIDGET-RAW") || line.startsWith("SIC-WIDGET-FAIL")
                                || line.startsWith("(empty)")) {
                            sb.append(line).append("\n");
                        }
                    }
                    sb.append("\n");
                }
            } catch (Throwable ignored) {}
            try {
                JSONObject dl = new JSONObject(mDiagJson).optJSONObject("deviceLayout");
                if (dl != null) {
                    sb.append("【设备与槽位参数】\n");
                    sb.append(dl.optString("device", "")).append("\n");
                    String widgets = dl.optString("widgets", "");
                    if (!widgets.isEmpty()) {
                        for (String line : widgets.split("\n")) {
                            sb.append(line).append("\n");
                        }
                    }
                    sb.append("\n");
                }
            } catch (Throwable ignored) {}
            sb.append("【环境与版本】\n");
            sb.append("应用：").append(d.optString("appVersion", "?")).append(" (vc")
                    .append(d.optInt("appVersionCode", 0)).append(")\n");
            sb.append("设备：").append(d.optString("manufacturer", "?")).append(" ")
                    .append(d.optString("brand", "?")).append(" ").append(d.optString("model", "?"))
                    .append(" / Android ").append(d.optInt("sdk", 0)).append("\n");
            sb.append("系统：").append(d.optString("display", "?")).append("\n");
            try {
                JSONObject wj = new JSONObject(mDiagJson).optJSONObject("widgetCheck");
                if (wj != null) {
                    sb.append("桌面组件：开关").append(wj.optBoolean("enabled", false) ? "开" : "关")
                            .append("，数量 ").append(wj.optInt("widgets", 0))
                            .append("，判定 ").append(wj.optString("verdict", "?")).append("\n");
                    long startedAgo = wj.optLong("startedAgo", -1);
                    long uptime = wj.optLong("serviceUptimeSec", -1);
                    long restarts = wj.optLong("serviceRestarts", 0);
                    sb.append("  服务：");
                    if (startedAgo >= 0) sb.append("启动 ").append(startedAgo).append(" 秒前，");
                    if (uptime >= 0) sb.append("已运行 ").append(uptime).append(" 秒，");
                    sb.append("累计重启 ").append(restarts).append(" 次\n");
                    long session = wj.optLong("tickSession", 0);
                    long total = wj.optLong("tickTotal", 0);
                    sb.append("  刷新：上次 tick ").append(wj.optLong("lastTickAgo", -1)).append(" 秒前")
                            .append("，本次会话 ").append(session).append(" 次")
                            .append("，累计 ").append(total).append(" 次\n");
                    long prevAgo = wj.optLong("diagPrevAgo", -1);
                    long delta = wj.optLong("tickDelta", -1);
                    if (prevAgo >= 0 && delta >= 0) {
                        sb.append("  增长：距上次诊断 ").append(prevAgo).append(" 秒，累计 tick ")
                                .append(delta > 0 ? "增加 " + delta + " 次" : "没有增长（⚠ 服务可能已停）")
                                .append("\n");
                    } else {
                        sb.append("  增长：首次采样；过 15 秒再点一次「运行诊断」，看累计 tick 是否继续增加\n");
                    }
                    sb.append("  提示：").append(wj.optString("hint", "")).append("\n");
                    int lag = wj.optInt("displayLagSec", -1);
                    if (lag >= 0) {
                        sb.append("  提交时间：").append(wj.optString("displayHms", "?"))
                                .append("，滞后 ").append(lag).append(" 秒")
                                .append("（只代表模块已提交给系统，不代表桌面实际显示；桌面不动请截屏对照）\n");
                    }
                }
            } catch (Throwable ignored) {}
            sb.append("小米系=").append(d.optBoolean("xiaomi", false) ? "是" : "否")
                    .append("，OPlus系=").append(d.optBoolean("oplus", false) ? "是" : "否").append("\n");
            if (d.optBoolean("selfDisabled", false)) {
                sb.append("⚠ 模块自保护已触发（hook 异常 ").append(d.optInt("errorCount", 0))
                        .append(" 次）：本模块逻辑已暂停，重启手机后重试。\n");
            }
            sb.append("\n");

            int n = d.optInt("candidateCount", 0);
            int sbLaid = d.optInt("statusBarLaidCount", 0);
            JSONObject pick = d.optJSONObject("pick");
            boolean pickedEmpty = pick == null || pick.optBoolean("pickedEmpty", true);
            boolean lastHit = d.optBoolean("lastHit", false);
            boolean secondsOn = d.optBoolean("secondsEnabled", false);
            int gesture = d.optInt("gesture", ClockSecondsConfig.GESTURE_CLICK);

            // 一句话结论（尽量说人话，不堆术语）
            String conclusion;
            if (n == 0) {
                conclusion = "没有检测到任何时钟，模块可能没生效。请确认 LSPosed 里已启用本模块并勾选"
                        + "「系统界面」，然后重启 SystemUI。";
            } else if (sbLaid == 0) {
                conclusion = "检测到时间控件，但没认出哪个是状态栏时钟。请把诊断结果发给开发者补规则。";
            } else if (pickedEmpty) {
                conclusion = "认出了状态栏时钟，但它现在没有位置信息（可能还没显示出来）。"
                        + "先下拉一次通知栏，再点「运行诊断」。";
            } else if (isColorLost(d)) {
                // 掉色优先于「点击没命中」：跨机型反馈里最常见的就是「时间能走但不变色」。
                conclusion = "时钟已识别、秒数正常，但颜色被系统洗掉了（掉色）。"
                        + "请把这份诊断发给开发者，并按【环境与版本】里的机型补适配。";
            } else if (!lastHit && d.optBoolean("lastTouchOnText", false)) {
                // vc358：右半段时间点不中——点在文字上却没进热区，命中区比文字窄，需看热区对比。
                conclusion = "点在时间文字上，但没进模块热区：时钟 View 宽度比实际文字窄，右半段点空。"
                        + "请看【点击热区】对比，把诊断回传即可按实测文字宽度修。";
            } else if (!lastHit) {
                conclusion = "状态栏时钟识别正常，但上次点击没落在时钟上。点时间时请按准「时:分」数字区域。";
            } else {
                conclusion = "一切正常：状态栏时钟已识别，点击能命中。";
            }
            if (isQsColorLost(d)) {
                conclusion = "通知栏时间（下拉面板）识别到了，但颜色在面板里被洗掉了：这是通知栏掉色。"
                        + "状态栏正常不代表通知栏正常，请把这份诊断回传。";
            } else if (d.optJSONObject("qsCheck") != null
                    && d.optJSONObject("qsCheck").optBoolean("on", false)
                    && d.optJSONObject("qsCheck").optInt("checked", 0) == 0) {
                conclusion = "没抓到通知栏时间：请下拉通知栏停留 3 秒再收起，然后点「运行诊断」；"
                        + "仍抓不到就把候选时钟列表回传，补 OriginOS / MIUI 识别规则。";
            } else if (d.optJSONObject("qsCheck") != null
                    && d.optJSONObject("qsCheck").optBoolean("on", false)
                    && d.optJSONObject("qsCheck").optBoolean("unrecognized", false)) {
                conclusion = "抓到了面板里的时间样式控件，但还没认出哪个是通知栏大钟。"
                        + "请把【通知栏时间体检】里的 res / cls / qsMatch 回传，补跨机型识别规则。";
            }
            sb.append("【结论】\n").append(conclusion).append("\n\n");

            // 状态栏时钟概况
            sb.append("【状态栏时钟】\n");
            sb.append("识别到 ").append(n).append(" 个时间控件，其中状态栏 ")
                    .append(sbLaid).append(" 个。\n");
            if (pick != null && !pickedEmpty) {
                String label = pick.optString("pickedLabel", "");
                if (!label.isEmpty() && !"null".equals(label)) {
                    sb.append("当前接管：").append(label).append("\n");
                }
                String rectPlain = plainRect(pick.optString("rect", ""));
                if (!rectPlain.isEmpty()) {
                    sb.append("点击有效范围：").append(rectPlain).append("\n");
                }
            }
            sb.append("点击手势：")
                    .append(gesture == ClockSecondsConfig.GESTURE_CLICK ? "单击" : "双击").append("\n");
            sb.append("显秒：").append(secondsOn ? "已开启" : "已关闭").append("\n");
            if (pick != null) {
                String textRect = "横向 " + pick.optInt("textLeft", -1) + "~" + pick.optInt("textRight", -1)
                        + "（宽 " + pick.optInt("textWidth", -1) + "）";
                sb.append("文字绘制：").append(textRect).append("\n");
                sb.append("点击热区：").append(plainRect(pick.optString("hitArea", ""))).append("\n");
                String txt = pick.optString("text", "");
                if (!txt.isEmpty()) {
                    sb.append("当前文本：").append(txt).append("\n");
                }
                if (d.has("lastTouchOnText")) {
                    sb.append("上次点击是否落在文字上（含边缘容差）：")
                            .append(d.optBoolean("lastTouchOnText", false) ? "是" : "否")
                            .append("，字符位置=").append(d.optInt("lastTouchTextIndex", -1))
                            .append("；文字纵向=").append(pick.optInt("textTop", -1)).append("~")
                            .append(pick.optInt("textBottom", -1)).append("\n");
                }
            }
            sb.append("\n");

            // vc598：前后缀字号体检——滑块改了字号到底有没有生效，这里一眼看出来。
            JSONObject mc = d.optJSONObject("markCheck");
            if (mc != null) {
                sb.append("【时间前后缀字号】\n");
                int setP = mc.optInt("settingsPercent", -1);
                int loadedP = mc.optInt("loadedPercent", -1);
                int clockPx = mc.optInt("clockPx", -1);
                int appliedPx = mc.optInt("appliedPx", -1);
                int expectedPx = mc.optInt("expectedPx", -1);
                boolean fit = mc.optBoolean("fit", false);
                long ageMs = mc.optLong("ageMs", -1);
                String state = mc.optString("state", "");
                int mcPos = mc.optInt("position", -1);
                if (mcPos >= 0) {
                    sb.append("位置：").append(mcPos == ClockSecondsConfig.MARK_POSITION_BEFORE ? "时间前面"
                            : (mcPos == ClockSecondsConfig.MARK_POSITION_BOTH ? "前后都有" : "时间后面"))
                            .append("\n");
                }
                boolean mcColorOn = mc.optBoolean("colorOn", false);
                int mcSysColor = mc.optInt("viewTextColor", -1);
                int mcMarkColor = mc.optInt("markColor", -1);
                boolean mcAdaptive = mc.optBoolean("adaptiveColor", false);
                sb.append("前后缀颜色：").append(mcColorOn ? "自定义" : "跟随系统")
                        .append("（背景自适应").append(mcAdaptive ? "开" : "关").append("）")
                        .append("\n");
                sb.append("系统文字色：").append(mcSysColor < 0 ? "未知"
                        : String.format(java.util.Locale.US, "#%08X", mcSysColor))
                        .append("，前后缀实际色：").append(mcMarkColor < 0 ? "未知"
                        : String.format(java.util.Locale.US, "#%08X", mcMarkColor)).append("\n");
                long mcUnlockAge = mc.optLong("unlockAgeMs", -1);
                if (mcUnlockAge >= 0) {
                    sb.append("上次解锁回补：").append(mcUnlockAge / 1000).append(" 秒前")
                            .append("，回补前「").append(trimDiagText(mc.optString("unlockBefore", "")))
                            .append("」→ 回补后「").append(trimDiagText(mc.optString("unlockAfter", "")))
                            .append("」，写入=").append(mc.optBoolean("unlockWrote", false) ? "是" : "否")
                            .append("，累计 ").append(mc.optInt("unlockCount", 0)).append(" 次")
                            .append("\n");
                }
                sb.append("滑块设置：").append(setP < 0 ? "未知" : setP + "%").append("\n");
                if (loadedP >= 0) {
                    sb.append("模块已用：").append(loadedP).append("%\n");
                }
                if (clockPx > 0) {
                    sb.append("状态栏时间字号：").append(clockPx).append("px")
                            .append(expectedPx > 0 ? "（按设置应为 " + expectedPx + "px）" : "")
                            .append("\n");
                }
                if (appliedPx > 0) {
                    sb.append("实际应用字号：").append(appliedPx).append("px");
                    if (ageMs >= 0) {
                        sb.append("（").append(ageMs / 1000).append(" 秒前）");
                    }
                    sb.append("\n");
                }
                if (fit) {
                    sb.append("槽位压缩：是（长文字被压缩到剩余槽位，时间字号不变）\n");
                }
                String verdict;
                if ("off".equals(state)) {
                    verdict = "前后缀总开关是关闭的，字号本来就不会显示 ✓（打开「时间前后缀」再看）";
                } else if ("no_mark".equals(state)) {
                    verdict = "还没画出附加文字：确认「时间前后缀」已打开、内容不为空（自定义为空时不会显示）";
                } else if ("stale".equals(state)) {
                    verdict = "没生效 ✗ 模块仍在用 " + loadedP + "%（设置是 " + setP
                            + "%）——广播/写盘没到：重启 SystemUI，或关掉再打开一次「时间前后缀」";
                } else if ("mismatch".equals(state)) {
                    verdict = "没生效 ✗ 应为 " + expectedPx + "px，实际 " + appliedPx
                            + "px——时钟没按新字号重绘：重启 SystemUI 后再看";
                } else if ("ok_fit".equals(state)) {
                    verdict = "已生效 ✓（附加文字被槽位压缩到 " + appliedPx + "px）";
                } else {
                    verdict = "已生效 ✓";
                }
                sb.append("结论：").append(verdict).append("\n\n");
            }

            // 颜色体检：直接判断小时颜色是否还在（ColorOS 17 掉色可一眼看出，无需抓日志）
            JSONObject cc = d.optJSONObject("colorCheck");
            if (cc != null) {
                sb.append("【颜色体检】\n");
                String st = cc.optString("state", "");
                String msg;
                if ("ok_gradient".equals(st)) {
                    msg = "颜色正常 ✓（渐变上色中，整串色带；逐位色标不适用）";
                } else if ("ok".equals(st)) {
                    msg = "颜色正常 ✓（十位数带色 " + colorHex(cc.optInt("spanColor", -1)) + "）";
                } else if ("stripped".equals(st)) {
                    msg = "⚠ 颜色被系统洗掉了（掉色）：文本已变成纯文本，颜色丢失";
                } else if ("no_span".equals(st)) {
                    msg = "⚠ 颜色丢失：文本还在，但颜色标记被去掉了（掉色）";
                } else if ("disabled".equals(st)) {
                    msg = "该时钟已在测试卡里关闭，不接管、不上色（正常）";
                } else if ("hour_color_off".equals(st)) {
                    msg = "小时颜色总开关已关闭，不上色（正常）";
                } else if ("no_clock".equals(st)) {
                    msg = "暂未识别到状态栏时钟，无法检测颜色";
                } else {
                    msg = "未知状态：" + st;
                }
                sb.append(msg).append("\n");
                if (cc.optBoolean("applicable", false)) {
                    String txt = cc.optString("text", "");
                    if (!txt.isEmpty()) {
                        sb.append("当前文本：").append(txt).append("\n");
                    }
                }
                sb.append("\n");
            }

            // vc360：通知栏时间（下拉面板）专项体检——OriginOS / MIUI 用户反馈的掉色发生在这里。
            JSONObject qsCheck = d.optJSONObject("qsCheck");
            org.json.JSONArray qsArr = d.optJSONArray("qsColorChecks");
            if (qsCheck != null) {
                sb.append("【通知栏时间体检】\n");
                if (!qsCheck.optBoolean("on", false)) {
                    sb.append("「通知栏时间跟随状态栏」未开启，面板时间由系统自己画（正常）。\n");
                } else if (qsArr == null || qsArr.length() == 0) {
                    sb.append("未捕获到面板时钟：请先下拉通知栏停留 3 秒，收起后再点「运行诊断」。\n");
                } else {
                    for (int qi = 0; qi < qsArr.length(); qi++) {
                        JSONObject q = qsArr.optJSONObject(qi);
                        if (q == null) {
                            continue;
                        }
                        JSONObject qc = q.optJSONObject("colorCheck");
                        String label = q.optString("label", "");
                        sb.append("· ").append(label.isEmpty() ? q.optString("key", "?") : label)
                                .append("（").append(q.optString("source", "?")).append("）");
                        String match = q.optString("qsMatch", "");
                        sb.append(match.isEmpty() ? "，未识别" : "，识别=").append(match);
                        sb.append("，显示=").append(q.optBoolean("shown", false) ? "是" : "否");
                        sb.append("\n");
                        sb.append("  res=").append(q.optString("res", "?"))
                                .append(" cls=").append(q.optString("cls", "?"));
                        sb.append("\n");
                        if (qc != null) {
                            sb.append("  颜色：").append(qsColorText(qc));
                            sb.append("；span=").append(qc.optInt("spanStart", -1)).append("~")
                                    .append(qc.optInt("spanEnd", -1));
                            sb.append("；预期=").append(qc.optString("expectedDigitColors", "?"));
                            sb.append("\n");
                        }
                        String qtext = q.optString("text", "");
                        if (!qtext.isEmpty()) {
                            sb.append("  文本：").append(qtext).append("\n");
                        }
                    }
                    if (sQsUnrecognizedCandidate(d)) {
                        sb.append("  提示：候选里有未识别的时间控件，请回传 res/cls 补规则。\n");
                    }
                }
                sb.append("\n");
            }

            // vc401/vc451：状态栏右侧图标体检——系统/通知/未知分类，含未上色原因。
            org.json.JSONObject iconCheck = d.optJSONObject("statusIconCheck");
            if (iconCheck != null) {
                sb.append("【状态栏图标体检】\n");
                sb.append("开关：").append(iconCheck.optBoolean("switch", false) ? "开" : "关")
                        .append("，抓到 ").append(iconCheck.optInt("captured", 0))
                        .append(" 个系统元素，已建立颜色映射 ")
                        .append(iconCheck.optInt("mappedCount", 0)).append(" 个\n");
                sb.append("判定：").append(iconCheck.optString("verdict", ""))
                        .append("，已上色 ").append(iconCheck.optInt("tintedCount", 0))
                        .append(" 个，通知拦截 ").append(iconCheck.optInt("notifBlocked", 0))
                        .append(" 个，未知跳过 ").append(iconCheck.optInt("unknownSkipped", 0))
                        .append(iconCheck.optInt("structuralSkipped", 0))
                        .append(" 个，复合图标 ").append(iconCheck.optInt("compositeCount", 0)).append(" 个\n");
                String cls = iconCheck.optString("classification", "");
                if (!cls.isEmpty()) {
                    sb.append("分类：").append(cls)
                            .append("，宿主=").append(iconCheck.optString("rowHostRes", "?"))
                            .append(" / ").append(iconCheck.optString("rowHostCls", "?"))
                            .append("，依据=").append(iconCheck.optString("rowHostBasis", "geometry"))
                            .append("\n");
                }
                if (iconCheck.optBoolean("panelMode", false)) {
                    sb.append("来源：横屏通知栏/控制中心顶部图标行（假状态栏）\n");
                } else if (iconCheck.optBoolean("panelFound", false)) {
                    sb.append("来源：真状态栏（检测到控制中心顶部行，但可上色元素不足 2 个）\n");
                }
                String iconHint = iconCheck.optString("hint", "");
                if (!iconHint.isEmpty()) sb.append("建议：").append(iconHint).append("\n");
                org.json.JSONArray iconArr = iconCheck.optJSONArray("items");
                if (iconArr == null || iconArr.length() == 0) {
                    sb.append("未抓到右侧系统图标；请确认状态栏时钟已被模块识别。\n");
                } else {
                    for (int ii = 0; ii < iconArr.length(); ii++) {
                        org.json.JSONObject it = iconArr.optJSONObject(ii);
                        if (it == null) continue;
                        sb.append("· ").append(it.optString("res", "?"))
                                .append(" / ").append(it.optString("cls", "?"))
                                .append(" @").append(it.optInt("x", 0)).append(",")
                                .append(it.optInt("y", 0))
                                .append(" ").append(it.optInt("w", 0)).append("x")
                                .append(it.optInt("h", 0))
                                .append(it.optBoolean("composite", false) ? "，复合" : "")
                                .append("，").append(it.optString("type", "?"))
                                .append(it.optBoolean("battery", false) ? "，电池" : "")
                                .append("，t=").append(it.optDouble("t", 0d))
                                .append("，映射=").append(it.optBoolean("mapped", false) ? "是" : "否")
                                .append("，上色=").append(it.optBoolean("tinted", false) ? "是" : "否")
                                .append("，原因=").append(it.optString("reason", "?"))
                                .append("\n");
                    }
                }
                org.json.JSONArray skippedArr = iconCheck.optJSONArray("skipped");
                if (skippedArr != null && skippedArr.length() > 0) {
                    sb.append("【跳过元素（结构保守规则）】\n");
                    for (int si = 0; si < skippedArr.length(); si++) {
                        JSONObject sk = skippedArr.optJSONObject(si);
                        if (sk == null) continue;
                        sb.append("· ").append(sk.optString("res", "?"))
                                .append(" / ").append(sk.optString("cls", "?"))
                                .append(" @").append(sk.optInt("x", 0)).append(",")
                                .append(sk.optInt("y", 0))
                                .append("，原因=").append(sk.optString("reason", "?")).append("\n");
                        String skText = sk.optString("text", "");
                        if (!skText.isEmpty()) sb.append("  文本=").append(skText).append("\n");
                    }
                }
                org.json.JSONObject panelSnap = iconCheck.optJSONObject("panelSnapshot");
                if (panelSnap != null) {
                    long snapAge = iconCheck.optLong("panelSnapshotAgeSec", -1L);
                    sb.append("【横屏通知栏/控制中心图标快照").append(snapAge >= 0 ? "（" + snapAge + " 秒前）" : "").append("】\n");
                    org.json.JSONArray snapItems = panelSnap.optJSONArray("items");
                    if (snapItems != null) {
                        for (int pi = 0; pi < snapItems.length(); pi++) {
                            JSONObject piObj = snapItems.optJSONObject(pi);
                            if (piObj == null) continue;
                            sb.append("· ").append(piObj.optString("res", "?"))
                                    .append(" / ").append(piObj.optString("cls", "?"))
                                    .append(" @").append(piObj.optInt("x", 0)).append(",")
                                    .append(piObj.optInt("y", 0))
                                    .append(" t=").append(piObj.optDouble("t", 0d))
                                    .append("，映射=").append(piObj.optBoolean("mapped", false) ? "是" : "否")
                                    .append("，上色=").append(piObj.optBoolean("tinted", false) ? "是" : "否")
                                    .append("，颜色=").append(piObj.optString("color", ""));
                            String ptext = piObj.optString("text", "");
                            if (!ptext.isEmpty()) sb.append(" 文本=").append(ptext);
                            sb.append("\n");
                        }
                    }
                    org.json.JSONArray snapTiles = panelSnap.optJSONArray("tiles");
                    if (snapTiles != null && snapTiles.length() > 0) {
                        sb.append("  磁贴图标 ").append(snapTiles.length()).append(" 个（仅诊断，未上色）\n");
                    }
                }
                org.json.JSONArray tileArr = iconCheck.optJSONArray("panelTiles");
                if (tileArr != null && tileArr.length() > 0) {
                    sb.append("【控制中心磁贴图标（仅诊断，未上色）】\n");
                    for (int ti = 0; ti < tileArr.length(); ti++) {
                        JSONObject tile = tileArr.optJSONObject(ti);
                        if (tile == null) continue;
                        sb.append("· ").append(tile.optString("res", "?"))
                                .append(" / ").append(tile.optString("cls", "?"))
                                .append(" @").append(tile.optInt("x", 0)).append(",")
                                .append(tile.optInt("y", 0))
                                .append(" ").append(tile.optInt("w", 0)).append("x")
                                .append(tile.optInt("h", 0));
                        String tileText = tile.optString("text", "");
                        String tileCd = tile.optString("cd", "");
                        if (!tileText.isEmpty()) sb.append(" 文本=").append(tileText);
                        if (!tileCd.isEmpty()) sb.append(" 描述=").append(tileCd);
                        sb.append("\n");
                    }
                }
                JSONObject bat = iconCheck.optJSONObject("batteryCheck");
                if (bat != null) {
                    sb.append("电池图标：识别 ").append(bat.optInt("count", 0)).append(" 个，已上色 ")
                            .append(bat.optInt("tinted", 0)).append(" 个；")
                            .append(bat.optString("hint", "")).append("\n");
                    sb.append("充电闪电：识别 ").append(bat.optInt("bolt", 0)).append(" 个；")
                            .append(bat.optString("boltHint", "")).append("\n");
                    org.json.JSONArray batItems = bat.optJSONArray("items");
                    if (batItems != null) {
                        for (int bi = 0; bi < batItems.length(); bi++) {
                            JSONObject bo = batItems.optJSONObject(bi);
                            if (bo == null || !bo.optBoolean("bolt", false)) continue;
                            sb.append("  · ").append(bo.optString("res", "?"))
                                    .append(" 闪电颜色 ").append(bo.optString("boltColor", "")).append("\n");
                        }
                    }
                }
                sb.append("\n");
            }

            // vc651: 锁屏/AOD 电池专项诊断。普通 statusIconCheck 只覆盖状态栏，锁屏候选在 lockscreenBatteryCheck。
            JSONObject lockBat = d.optJSONObject("lockscreenBatteryCheck");
            if (lockBat != null) {
                sb.append("【锁屏电池诊断】\n");
                sb.append("可用：").append(lockBat.optBoolean("available", false) ? "是" : "否")
                        .append("，快照：").append(lockBat.optLong("snapshotAt", 0) > 0
                                ? mFmtSec.format(new java.util.Date(lockBat.optLong("snapshotAt", 0))) : "无")
                        .append("，age=").append(lockBat.optInt("ageSec", -1)).append("s\n");
                JSONObject lockSnap = lockBat.optJSONObject("snapshot");
                if (lockSnap != null) {
                    sb.append("keyguard=").append(lockSnap.optBoolean("keyguardLocked", false) ? "true" : "false")
                            .append("，电量=").append(lockSnap.optInt("level", -1)).append("%")
                            .append("，充电=").append(lockSnap.optBoolean("charging", false) ? "true" : "false")
                            .append("，窗口根=").append(lockSnap.optInt("rootCount", 0))
                            .append("，候选=").append(lockSnap.optInt("count", 0)).append("\n");
                    JSONArray lockItems = lockSnap.optJSONArray("items");
                    if (lockItems == null || lockItems.length() == 0) {
                        sb.append("  未捕获锁屏电池候选\n");
                    } else {
                        int lockShown = 0;
                        for (int li = 0; li < lockItems.length() && lockShown < 20; li++) {
                            JSONObject lo = lockItems.optJSONObject(li);
                            if (lo == null) continue;
                            String lres = lo.optString("res", "?");
                            String lcls = lo.optString("cls", "?");
                            String lid = (lres + " " + lcls).toLowerCase(java.util.Locale.ROOT);
                            if (!lid.contains("battery") && !lid.contains("aod")) continue;
                            lockShown++;
                            sb.append("  · ").append(lres).append(" / ").append(lcls)
                                    .append(" @").append(lo.optInt("x", 0)).append(",").append(lo.optInt("y", 0))
                                    .append(" ").append(lo.optInt("w", 0)).append("x").append(lo.optInt("h", 0))
                                    .append("，vis=").append(lo.optInt("visibility", -1))
                                    .append("，alpha=").append(lo.optDouble("alpha", 0d))
                                    .append("，drawHits=").append(lo.optInt("drawHits", 0))
                                    .append("，tinted=").append(lo.optBoolean("tinted", false) ? "是" : "否");
                            JSONObject lps = lo.optJSONObject("pixelStats");
                            if (lps != null && lps.has("opaquePixels")) {
                                sb.append("，pixels=").append(lps.optInt("opaquePixels", 0))
                                        .append("/neutral=").append(lps.optInt("neutralWhitePixels", 0))
                                        .append("/fill=").append(lps.optInt("coloredFillPixels", 0));
                            }
                            sb.append("\n");
                        }
                    }
                }
                sb.append("\n");
            }

            // 冒号对齐体检（vc347）：换机型/字体时冒号可能偏高或偏低，这里直接给出字号与抬升量，
            // vc373：掉色事件记录。快照式体检抓不到沉浸全屏/锁屏/下拉面板里的瞬时掉色，
            // 这里显示最近 50 条「掉色 → 恢复」事件（测试包有明细，正式包只有计数）。
            JSONObject loss = d.optJSONObject("colorLossCheck");
            if (loss != null) {
                sb.append("【掉色记录】\n");
                int losses = loss.optInt("losses", 0);
                int recovers = loss.optInt("recovers", 0);
                if (!loss.optBoolean("needsColor", false)) {
                    sb.append("当前没有设置自定义颜色（全跟随系统），无需上色，不记录掉色。\n");
                } else if (losses == 0) {
                    sb.append("最近没有检测到掉色 ✓（沉浸全屏/锁屏/下拉面板等场景持续监控中）\n");
                } else {
                    sb.append("检测到掉色 ").append(losses).append(" 次，其中已自动恢复 ")
                            .append(recovers).append(" 次。\n");
                    long lastLoss = loss.optLong("lastLossAt", 0);
                    if (lastLoss > 0) {
                        sb.append("最近一次：").append(mFmtSec.format(new java.util.Date(lastLoss)));
                        String lt = loss.optString("lastLossText", "");
                        if (!lt.isEmpty()) {
                            sb.append("，文本=").append(lt);
                        }
                        sb.append("\n");
                    }
                }
                org.json.JSONArray events = loss.optJSONArray("events");
                if (events != null && events.length() > 0) {
                    sb.append("最近事件（新→旧）：\n");
                    for (int i = events.length() - 1; i >= 0; i--) {
                        JSONObject ev = events.optJSONObject(i);
                        if (ev == null) {
                            continue;
                        }
                        long at = ev.optLong("at", 0);
                        sb.append("  ").append(at > 0 ? mFmtSec.format(new java.util.Date(at)) : "?")
                                .append(" ").append("recovered".equals(ev.optString("kind", ""))
                                        ? "恢复" : "掉色");
                        String et = ev.optString("text", "");
                        if (!et.isEmpty()) {
                            sb.append(" 文本=").append(et);
                        }
                        String scene = ev.optBoolean("keyguard", false) ? "锁屏"
                                : (!ev.optBoolean("barLive", true) ? "时钟不可见(面板/沉浸)"
                                : (ev.optBoolean("sysLight", false) ? "浅色模式" : "常规"));
                        sb.append(" 场景=").append(scene);
                        if (ev.has("gapMs")) {
                            sb.append(" 历时=").append(ev.optLong("gapMs", 0)).append("ms");
                        }
                        sb.append("\n");
                    }
                }
                sb.append("\n");
            }

            // 用户反馈「冒号偏移」时点一次「运行诊断」就能提供数据。
            JSONObject colon = d.optJSONObject("colonCheck");
            if (colon != null && colon.optBoolean("applicable", false)) {
                sb.append("【冒号对齐】\n");
                sb.append("机型：").append(colon.optString("device", "?"))
                        .append(" / SDK ").append(colon.optInt("sdk", 0)).append("\n");
                sb.append("字号：").append(colon.optInt("textSize", 0)).append("px，抬升：")
                        .append(colon.optInt("lift", 0)).append("px\n");
                sb.append("数字 0：").append(colon.optInt("digitTop", 0)).append(" ~ ")
                        .append(colon.optInt("digitBottom", 0)).append("；冒号：")
                        .append(colon.optInt("colonTop", 0)).append(" ~ ")
                        .append(colon.optInt("colonBottom", 0)).append("\n\n");
            }

            // vc727: 灵动岛 / 状态栏 App 图标专项摘要（完整明细仍在下载 JSON 的 islandCheck）。
            JSONObject island = d.optJSONObject("islandCheck");
            if (island != null) {
                sb.append("【灵动岛 / 状态栏图标】\n");
                JSONArray iarr = island.optJSONArray("items");
                int icount = iarr == null ? 0 : iarr.length();
                int members = 0, tinted = 0, hidden = 0;
                String iverdict = island.optString("verdict", "");
                if ("island-clean".equals(iverdict)) {
                    sb.append("结论：灵动岛已排除，模块没有再上色/接管这些图标 ✓\n");
                } else if ("island-touched".equals(iverdict)) {
                    sb.append("⚠ 结论：仍有灵动岛节点被模块上色或绘制接管，请把本诊断发给开发者\n");
                } else if ("no-island-view".equals(iverdict)) {
                    sb.append("本次没抓到灵动岛节点（可能当前没显示胶囊/灵动岛）\n");
                }
                sb.append("状态栏区域节点 ").append(icount).append(" 个；");
                if (iarr != null) {
                    for (int ii = 0; ii < iarr.length(); ii++) {
                        JSONObject io = iarr.optJSONObject(ii);
                        if (io == null) continue;
                        if (io.optBoolean("statusIconMember", false)) members++;
                        if (io.optBoolean("tinted", false)) tinted++;
                        if (io.has("shown") && !io.optBoolean("shown", true)) hidden++;
                    }
                }
                sb.append("模块成员 ").append(members).append(" 个，已上色 ")
                        .append(tinted).append(" 个，隐藏 ").append(hidden).append(" 个\n");
                int shownLines = 0;
                if (iarr != null) {
                    for (int ii = 0; ii < iarr.length() && shownLines < 12; ii++) {
                        JSONObject io = iarr.optJSONObject(ii);
                        if (io == null) continue;
                        boolean candidate = io.optBoolean("islandCandidate", false)
                                || io.optBoolean("notificationIcon", false)
                                || io.optBoolean("statusIconMember", false)
                                || io.optBoolean("isClockView", false);
                        if (!candidate) continue;
                        if (io.optInt("w", 0) <= 0 || io.optInt("h", 0) <= 0) continue;
                        sb.append("  ").append(io.optString("res", "?"))
                                .append(" · ").append(shortClass(io.optString("cls", "?")))
                                .append(" @").append(io.optInt("x", 0)).append(",")
                                .append(io.optInt("y", 0)).append(" ")
                                .append(io.optInt("w", 0)).append("x").append(io.optInt("h", 0))
                                .append(" shown=").append(io.optBoolean("shown", true))
                                .append(" vis=").append(io.optInt("visibility", 0))
                                .append(" member=").append(io.optBoolean("statusIconMember", false))
                                .append(" tinted=").append(io.optBoolean("tinted", false))
                                .append(" drawHits=").append(io.optInt("drawHits", 0));
                        String itext = io.optString("text", "");
                        if (!itext.isEmpty()) sb.append(" text=[").append(itext).append("]");
                        sb.append("\n");
                        shownLines++;
                    }
                }
                sb.append("\n");
            }

            // vc731: 通知弹窗（Heads-up）专项摘要。
            JSONObject hu = d.optJSONObject("headsUpCheck");
            if (hu != null) {
                String hv = hu.optString("verdict", "");
                sb.append("【通知弹窗】\n");
                if ("heads-up-clean".equals(hv)) {
                    sb.append("结论：通知弹窗已排除，模块没有再上色/接管 ✓\n");
                } else if ("heads-up-touched".equals(hv)) {
                    sb.append("⚠ 结论：仍有通知弹窗节点被模块上色或绘制接管，请把本诊断发给开发者\n");
                } else if ("no-heads-up".equals(hv)) {
                    sb.append("本次没抓到通知弹窗（可能当前没有 Heads-up）\n");
                }
                sb.append("节点 ").append(hu.optInt("count", 0)).append(" 个，显示 ")
                        .append(hu.optInt("shownCount", 0)).append(" 个，模块成员/已上色 ")
                        .append(hu.optInt("touchedCount", 0)).append(" 个，绘制接管 ")
                        .append(hu.optInt("drawnCount", 0)).append(" 个\n");
                JSONArray harr = hu.optJSONArray("items");
                int hlines = 0;
                if (harr != null) {
                    for (int hi = 0; hi < harr.length() && hlines < 8; hi++) {
                        JSONObject ho = harr.optJSONObject(hi);
                        if (ho == null || ho.optInt("w", 0) <= 0 || ho.optInt("h", 0) <= 0) continue;
                        sb.append("  ").append(ho.optString("res", "?"))
                                .append(" · ").append(shortClass(ho.optString("cls", "?")))
                                .append(" ").append(ho.optInt("w", 0)).append("x")
                                .append(ho.optInt("h", 0)).append(" shown=")
                                .append(ho.optBoolean("shown", true))
                                .append(" tinted=").append(ho.optBoolean("tinted", false))
                                .append(" drawHits=").append(ho.optInt("drawHits", 0));
                        String htext = ho.optString("text", "");
                        if (!htext.isEmpty()) sb.append(" text=[").append(htext).append("]");
                        sb.append("\n");
                        hlines++;
                    }
                }
                sb.append("\n");
            }

            // 上次点击（含时间，时分秒）
            sb.append("【上次点击】\n");
            long t = d.optLong("lastTouchTime", 0L);
            if (t > 0) {
                String touchTime = new java.text.SimpleDateFormat("HH:mm:ss",
                        java.util.Locale.getDefault()).format(new java.util.Date(t));
                sb.append("时间：").append(touchTime).append("\n");
            } else {
                sb.append("时间：暂无（还没点过状态栏时间）\n");
            }
            int tx = d.optInt("lastTouchX", -1), ty = d.optInt("lastTouchY", -1);
            if (tx >= 0 && ty >= 0) {
                sb.append("位置：(").append(tx).append(", ").append(ty).append(")\n");
            }
            sb.append("是否点中时钟：").append(lastHit ? "是 ✓" : "否 ✗（没按到时钟上）").append("\n\n");

            // 识别到的时钟清单（简要，供普通用户判断哪个是状态栏时钟）
            JSONArray arr = d.optJSONArray("candidates");
            if (arr != null && arr.length() > 0) {
                sb.append("【识别到的时钟】\n");
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    sb.append(i + 1).append(". ").append(o.optString("label", "未知"));
                    if (o.optBoolean("isStatusBar")) {
                        sb.append("（状态栏）");
                    }
                    sb.append(o.optBoolean("enabled") ? " — 已启用" : " — 已关闭").append("\n");
                    String ctext = o.optString("text", "");
                    if (!ctext.isEmpty()) {
                        sb.append("    文本：[").append(ctext).append("]\n");
                    }
                    if (o.optBoolean("dateLike")) {
                        sb.append("    已按日期行排除（不会追加秒）\n");
                    }
                }
            }
            sb.append(activationSummaryText());
            mDiagView.setText(sb.toString());
        } catch (Throwable t) {
            mDiagView.setText("解析失败：" + t + "\n" + json);
        }
    }

    /** 把命中区 "57,22,278,126" / "Rect(57, 22 - 278, 126)" 转成「横向 a~b，纵向 c~d」。 */
    private static String plainRect(String s) {
        if (s == null || s.isEmpty()) {
            return "";
        }
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("-?\\d+").matcher(s);
            java.util.List<Integer> nums = new java.util.ArrayList<>();
            while (m.find() && nums.size() < 4) {
                nums.add(Integer.parseInt(m.group()));
            }
            if (nums.size() == 4) {
                return "横向 " + nums.get(0) + "~" + nums.get(2)
                        + "，纵向 " + nums.get(1) + "~" + nums.get(3);
            }
        } catch (Throwable ignored) {
            // 解析失败则原样返回
        }
        return s;
    }

    /** ARGB int → "#AARRGGBB"。 */
    private static String colorHex(int c) {
        return String.format(java.util.Locale.US, "#%08X", c);
    }

    /**
     * 重启后轮询心跳：SystemUI 重新加载模块会写新的心跳时间戳，据此确认「真的重启了」。
     * 最多等约 12 秒；成功则提示并顺带刷新激活状态。
     */
    private void pollRestartConfirm(final long beforeTs, final int attempt) {
        mPingHandler.postDelayed(() -> {
            long now = ClockSecondsConfig.parseActiveTs(
                    ClockSecondsConfig.readActiveHeartbeat(getContentResolver()));
            if (now > beforeTs) {
                Toast.makeText(this, "SystemUI 已重启 ✓", Toast.LENGTH_SHORT).show();
                pingModule();
            } else if (attempt < 12) {
                pollRestartConfirm(beforeTs, attempt + 1);
            } else {
                Toast.makeText(this, "重启未确认，请稍候查看激活状态，或手动重启 SystemUI",
                        Toast.LENGTH_LONG).show();
            }
        }, 1000L);
    }

    /**
     * 「更新后一键生效」：确认后重启 SystemUI（让模块新代码生效）并重开本应用（让界面新代码生效）。
     * 仅在升级安装新版本后需要；平时改设置/开关时钟无需重启。
     */
    private void showFullRestartDialog() {
        new android.app.AlertDialog.Builder(this)
                .setTitle("更新后一键生效")
                .setMessage("将重启系统界面（让模块新代码生效）并重新打开本应用（让界面新代码生效）。\n\n"
                        + "仅升级安装新版本后需要；平时改设置、开关时钟、刷新、诊断都无需重启。\n\n"
                        + "⚠ 请勿连续多次使用：频繁强杀 SystemUI 会让 LSPosed 判定「崩溃过多」进入安全模式，"
                        + "届时所有模块会被停用，需重启手机才能恢复。")
                .setNegativeButton("取消", null)
                .setPositiveButton("确定重启", (d, w) -> {
                    try {
                        Intent it = new Intent(ClockSecondsConfig.ACTION_RESTART_SYSTEMUI);
                        it.setPackage(ClockSecondsConfig.SYSTEM_UI_PACKAGE);
                        sendBroadcast(it);
                    } catch (Throwable ignored) {
                        // 广播失败也继续重开应用
                    }
                    Toast.makeText(this, "正在重启系统界面并重开应用…", Toast.LENGTH_SHORT).show();
                    // 稍等再重开应用，避免与系统界面重启抢资源。
                    mPingHandler.postDelayed(this::relaunchApp, 600L);
                })
                .show();
    }

    /** 重新打开本应用（新进程加载新代码）。 */
    private void relaunchApp() {
        try {
            Intent re = new Intent(this, ModuleSettingsActivity.class);
            re.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(re);
        } catch (Throwable ignored) {
            // 启动失败则仅退出，用户手动重开
        }
        // 稍等让新 Activity 启动请求生效，再结束当前进程。
        mPingHandler.postDelayed(() -> {
            android.os.Process.killProcess(android.os.Process.myPid());
            System.exit(0);
        }, 250L);
    }

    // ------------------------------------------------------------------
    // 桌面图标（vc423：永久显示，不再提供开关）
    // ------------------------------------------------------------------

    /** 桌面图标（activity-alias）在桌面上的组件名。 */
    private static final String LAUNCHER_ALIAS_CLASS =
            "io.github.kelebao.colorosclockseconds.settings.LauncherAlias";

    /** 桌面图标当前是否被用户隐藏。 */
    private boolean isModuleIconHidden() {
        try {
            int state = getPackageManager().getComponentEnabledSetting(
                    new ComponentName(this, LAUNCHER_ALIAS_CLASS));
            return state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                    || state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 隐藏/显示模块桌面图标；只切换 LauncherAlias，不影响 LSPosed 模块入口。 */
    private boolean setModuleIconHidden(boolean hidden) {
        try {
            getPackageManager().setComponentEnabledSetting(
                    new ComponentName(this, LAUNCHER_ALIAS_CLASS),
                    hidden ? PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                            : PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
                    PackageManager.DONT_KILL_APP);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 设置页「隐藏模块 App 图标」行：标题、说明与开关。 */
    private View buildModuleIconRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, dp(12));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(this);
        title.setText(R.string.settings_hide_module_icon);
        title.setTextSize(15f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(text());
        texts.addView(title);

        TextView desc = new TextView(this);
        desc.setText(R.string.settings_hide_module_icon_sum);
        desc.setTextSize(11f);
        desc.setTextColor(text2());
        desc.setPadding(0, dp(3), 0, 0);
        texts.addView(desc);
        row.addView(texts);

        final Switch sw = new Switch(this);
        sw.setChecked(isModuleIconHidden());
        styleSwitch(sw);
        sw.setOnCheckedChangeListener((button, checked) -> {
            if (!setModuleIconHidden(checked)) {
                button.setChecked(!checked);
                Toast.makeText(this, R.string.settings_hide_module_icon_failed,
                        Toast.LENGTH_LONG).show();
            }
        });
        row.addView(sw);
        row.setOnClickListener(v -> sw.setChecked(!sw.isChecked()));
        title.setOnClickListener(v -> sw.setChecked(!sw.isChecked()));
        desc.setOnClickListener(v -> sw.setChecked(!sw.isChecked()));
        return row;
    }

    private void buildUpdateCard(LinearLayout root) {
        LinearLayout card = card();
        card.setPadding(dp(18), dp(6), dp(18), dp(6));

        LinearLayout autoRow = new LinearLayout(this);
        autoRow.setOrientation(LinearLayout.HORIZONTAL);
        autoRow.setGravity(Gravity.CENTER_VERTICAL);
        autoRow.setPadding(0, dp(12), 0, dp(12));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView t1 = new TextView(this);
        t1.setText(R.string.settings_update_auto);
        t1.setTextSize(15f);
        t1.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t1.setTextColor(text());
        texts.addView(t1);
        TextView t2 = new TextView(this);
        t2.setText(R.string.settings_update_auto_sum);
        t2.setTextSize(11f);
        t2.setTextColor(text2());
        t2.setPadding(0, dp(3), 0, 0);
        texts.addView(t2);
        autoRow.addView(texts);

        Switch autoSwitch = new Switch(this);
        autoSwitch.setChecked(prefs().getBoolean(KEY_AUTO_UPDATE, true));
        styleSwitch(autoSwitch);
        autoSwitch.setOnCheckedChangeListener((v, checked) -> {
            prefs().edit().putBoolean(KEY_AUTO_UPDATE, checked).apply();
            if (checked) {
                runUpdateCheck(true);
            }
        });
        autoRow.addView(autoSwitch);
        card.addView(autoRow);
        card.addView(divider());
        card.addView(linkRow(R.string.settings_update_open, R.string.settings_update_open_sum,
                v -> openUrl(RELEASES_URL)));
        root.addView(card);
    }

    private void buildAboutCard(LinearLayout root) {
        LinearLayout card = card();
        card.setPadding(dp(18), dp(6), dp(18), dp(6));

        card.addView(valueRow(getString(R.string.settings_about_version,
                BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE), null));
        card.addView(divider());
        card.addView(linkRow(R.string.settings_about_github, R.string.settings_about_github_sum,
                v -> openUrl(REPO_URL)));
        card.addView(divider());
        card.addView(linkRow(R.string.settings_about_licenses,
                R.string.settings_about_licenses_sum, v -> showLicensesDialog()));
        card.addView(divider());
        card.addView(linkRow(R.string.settings_about_guide, R.string.settings_about_guide_sum,
                v -> showGuideDialog()));
        card.addView(divider());
        card.addView(linkRow(R.string.settings_about_author, R.string.settings_about_author_sum,
                v -> openUrl(COOLAPK_URL)));
        root.addView(card);
    }

    private void buildPrimaryButton(LinearLayout root) {
        TextView button = new TextView(this);
        button.setText(R.string.settings_update_check);
        button.setTextSize(15f);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setTextColor(0xFFFFFFFF);
        button.setGravity(Gravity.CENTER);
        button.setPadding(0, dp(14), 0, dp(14));

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(999));
        bg.setColor(accent());
        button.setBackground(bg);
        button.setElevation(dp(2));
        button.setOnClickListener(v -> runUpdateCheck(true));
        button.setClickable(true);   // 无障碍

        // 主按钮「检查更新」也套用按压倾斜 + 高光 + 按压音，与各卡片一致。
        // 实心强调色底上再叠强调色高光不可见，故传白色 → 35% 径向白光才有反馈。
        button.setClipToOutline(true);        // 高光裁到胶囊圆角，避免溢出
        mPressTilt.register(button, 0xFFFFFFFF);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        button.setLayoutParams(lp);
        root.addView(button);
    }

    private void buildFooter(LinearLayout root) {
        TextView footer = new TextView(this);
        footer.setText(R.string.settings_hint);
        footer.setTextSize(11f);
        footer.setTextColor(text3());
        footer.setPadding(dp(4), dp(14), dp(4), 0);
        root.addView(footer);
    }

    // ==================================================================
    // 预览与状态
    // ==================================================================

    /** 每秒刷新预览：显秒开时 HH:mm:ss，关时 HH:mm；小时十位用所选颜色；同时刷新状态胶囊。 */
    private void updatePreview() {
        if (previewView == null) {
            return;
        }
        // 已注册观察者 → 用缓存值（免每秒多次 binder 读取）；没注册上 → 退回直读，保证状态实时。
        final boolean seconds;
        final boolean hourOn;
        if (mObserverOk) {
            seconds = mCfgSeconds;
            hourOn = mCfgHourColorOn;
        } else {
            seconds = ClockSecondsConfig.isEnabled(getContentResolver());
            hourOn = ClockSecondsConfig.isHourColorEnabled(getContentResolver());
        }
        // 任务窗口会临时把显秒翻面（如整点前 2 分钟自动开秒）：优先用模块发布的「此刻是否真的显秒」，
        // 未写过（-1）时回落到总开关。预览文本与状态胶囊共用同一判据。
        final int effectiveSeconds = ClockSecondsConfig.getEffectiveSeconds(getContentResolver());
        final boolean showSec = effectiveSeconds >= 0 ? (effectiveSeconds == 1) : seconds;
        if (mCfgDigitColors == null || mCfgDigitColors.length < ClockSecondsConfig.DIGIT_COUNT) {
            mCfgDigitColors = ClockSecondsConfig.getDigitColors(getContentResolver());
        }
        mCfgGradientOn = ClockSecondsConfig.isGradientEnabled(getContentResolver());
        mCfgGradStart = ClockSecondsConfig.getGradientStartColor(getContentResolver());
        mCfgGradEnd = ClockSecondsConfig.getGradientEndColor(getContentResolver());
        mCfgGradientDir = ClockSecondsConfig.getGradientDirection(getContentResolver());
        mNowDate.setTime(System.currentTimeMillis());
        final String text = SettingsPreviewClock.formatPreviewTime(this,
                System.currentTimeMillis(), showSec);
        // 时间后缀只在状态栏显示（用户 m26480：悬浮时间与预览卡都不要后缀）。
        final SpannableStringBuilder sb = new SpannableStringBuilder(text);
        // 总开关关掉时整串回到默认文字色（用户 m19679 反馈「关闭颜色开关预览还是彩色」）：
        // 渐变同样受 hourOn 门控，与状态栏 applyDigitColors 里「先判 hourColorEnabled 再判 sGradientOn」保持一致。
        if (mCfgGradientOn && hourOn) {
            // 渐变模式：整串一个 GradientTextSpan（与状态栏同一份实现），端点色取自定义值或首位/末位数字色。
            // 预览卡是居中显示的，文字并不从 x=0 起画；色带必须按文字左边缘对齐，否则只会画到色带
            // 的后半段、被 MIRROR 翻成反向渐变（真机表现：预览绿→红，状态栏红→绿）。
            // vc199 真机扫参结论：居中 TextView 里色带的绘制原点比文字左边缘偏左**正好一个文字宽度**，
            // 所以要传「文字实测宽度」而不是「文字左偏移 (view 宽 - 文字宽) / 2」。
            // 传左偏移或传 0（vc194 之前）时，文字都落在 MIRROR 色带的后半段，渐变整个反向
            // （真机表现：预览卡绿→红，状态栏红→绿）。改布局方式后必须重新扫参确认。
            final float gradXOff = 0f;   // 色带由 SettingsPreviewClock 按文字边界自己铺，不需要偏移
            float gradXOffUse = gradXOff;
            if (BuildConfig.DEBUG) {
                // 调试钩子：settings put secure coloros_clock_seconds_debug_xoff <float> 可强制覆盖色带偏移。
                try {
                    String dbg = android.provider.Settings.Secure.getString(getContentResolver(),
                            "coloros_clock_seconds_debug_xoff");
                    if (dbg != null && dbg.length() > 0) {
                        gradXOffUse = Float.parseFloat(dbg);
                    }
                } catch (Throwable ignored) {
                }
            }
            // 自己画（见 SettingsPreviewClock 注释）：色带起点 = 文字左边缘，不再依赖 shader 原点。

            ((SettingsPreviewClock) previewView).setGradientDirection(mCfgGradientDir);
            ((SettingsPreviewClock) previewView).setGradientShift(gradXOffUse);
            ((SettingsPreviewClock) previewView).setGradientColors(
                    adaptPreviewColor(gradientTargetColor(0)),
                    adaptPreviewColor(gradientTargetColor(1)));

        } else {
            ((SettingsPreviewClock) previewView).clearGradient();
            // 六位逐位上色：与状态栏里的 applyDigitColors 同一套 slot 映射，预览即所写。
            // 展开取色时，没被选中的位一律变淡（不放大），一眼看出正在改哪一位。
            for (int i = 0; i < sb.length(); i++) {
                final char ch = sb.charAt(i);
                if (ch == ':' || ch == '：') {
                    // 冒号光学居中：逐位上色把文本切成多个 run 后，冒号会落到基线上，
                    // 比「渐变页 / 未上色」低约 0.11em（用户 m20412 反馈「四个小点下移」）。
                    sb.setSpan(new ColonLiftSpan(),
                            i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    continue;
                }
                final int slot = ClockSecondsConfig.slotOfChar(sb, i);
                if (slot < 0) {
                    continue;
                }
                final boolean dim = mDigitsExpanded && slot != mSelSlot;
                // 自适应开时按当前页签（浅色/暗色）取对应副键，预览即所写（issue #11）。
                final int color = mAdaptiveColor ? slotColor(slot) : mCfgDigitColors[slot];
                final boolean follow = !hourOn || color == ClockSecondsConfig.DIGIT_COLOR_FOLLOW;
                // 「抬高」是几何变换，跟有没有颜色无关，必须先挂：vc83 之前它写在「跟随系统且不淡就
                // continue」后面，于是选中跟随系统的那一位永远抬不起来（真机反馈「3 也没抬高」）。
                if (mDigitsExpanded && slot == mSelSlot && mLiftNow > 0) {
                    sb.setSpan(new LiftSpan(mLiftNow), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                if (follow && !dim) {
                    continue;   // 跟随系统且不淡：用默认文字色，不必加 span
                }
                // 「跟随系统」时用状态栏采样回来的文字色，才和状态栏一模一样。
                final int shown = follow
                        ? (color == ClockSecondsConfig.DIGIT_COLOR_FOLLOW
                                ? adaptPreviewColor(color) : text())
                        : adaptPreviewColor(color);
                sb.setSpan(new ForegroundColorSpan(dim ? dimColor(shown) : shown), i, i + 1,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        previewView.setText(sb);
        previewView.setFontFeatureSettings(ClockSecondsConfig.fontFeaturesForMode(
                ClockSecondsConfig.getFontFeatureMode(getContentResolver()), null));

        // 状态胶囊也每秒跟随：用户在状态栏点击切换后，页面能立刻反映真实状态。
        if (chipView != null) {
            // M15：任务窗口覆盖以 getEffectiveSeconds() 为准，状态胶囊不能只看总开关。
            chipView.setText(showSec ? R.string.settings_enabled : R.string.settings_disabled);
        }
        updateNetworkTimeLine();
        if (mDigitsExpanded) {
            positionMark();
        }
    }

    /** 网络时间 = 本地时间 + 采样得到的偏移，每秒跟着走。 */
    private void updateNetworkTimeLine() {
        if (netTimeView == null || netDriftMs == Long.MIN_VALUE) {
            return;
        }
        long localNow = System.currentTimeMillis();
        long netNow = localNow + netDriftMs;
        String netText = SettingsPreviewClock.formatPreviewTime(this, netNow, true);
        // 用「本地 快/慢」的直观含义：正值 = 本地比网络快。
        long diffSec = Math.round((localNow - netNow) / 1000.0);
        String diff = (diffSec > 0 ? "+" : "") + diffSec + "s";
        netTimeView.setText(getString(R.string.settings_network_time, netText, diff));
    }

    /**
     * 一键对时：应用无权直接修改系统时钟（SET_TIME 是系统权限），
     * 这里让 SystemUI 打开系统的「自动设置时间」，由系统自己向网络校准。
     */
    private void syncNetworkTime() {
        try {
            Intent intent = new Intent(ClockSecondsConfig.ACTION_SYNC_TIME);
            intent.setPackage(ClockSecondsConfig.SYSTEM_UI_PACKAGE);
            sendBroadcast(intent);
            Toast.makeText(this, R.string.settings_sync_requested, Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            toastWriteFailed();
        }
    }

    /** 后台取一次网络时间（HTTP Date 头），按 RTT 折半校正请求延迟；点按可重新获取。 */
    private void fetchNetworkTime() {
        if (netTimeView == null) {
            return;
        }
        new Thread(() -> {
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
            final long drift = bestDrift;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || netTimeView == null) {
                    return;
                }
                if (drift == Long.MIN_VALUE) {
                    netDriftMs = Long.MIN_VALUE;
                    netTimeView.setText(R.string.settings_network_time_fail);
                    return;
                }
                netDriftMs = drift;
                updateNetworkTimeLine();
                saveNetOffset(drift);
            });
        }).start();
    }

    /**
     * 把测得的网络时间偏移（网络 - 系统）写入 Secure，保留作诊断参考；浮窗已改按系统时间与状态栏/预览同秒。
     * 无 WRITE_SECURE_SETTINGS 时改发广播，由 SystemUI 代写。
     */
    private void saveNetOffset(long drift) {
        try {
            ClockSecondsConfig.setNetOffset(getContentResolver(), drift);
            return;
        } catch (SecurityException ignored) {
            // 无权限，走广播路径
        }
        try {
            Intent intent = new Intent(ClockSecondsConfig.ACTION_SET_NET_OFFSET);
            intent.setPackage(ClockSecondsConfig.SYSTEM_UI_PACKAGE);
            intent.putExtra(ClockSecondsConfig.EXTRA_NET_OFFSET, drift);
            sendBroadcast(intent);
        } catch (Throwable ignored) {
            // 写不进就下次再测，浮窗会退回按系统时间显示
        }
    }

    private Long headDate(String urlStr) {
        java.net.HttpURLConnection conn = null;
        try {
            java.net.URL url = new java.net.URL(urlStr);
            conn = (java.net.HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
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

    private void refreshStatus() {
        updatePreview();
    }

    /** 自定义任务卡右下角那行：没有任务写「无任务」，有任务写启用条数。 */
    private void refreshTaskSummary() {
        List<ClockTask> tasks = ClockTask.parse(ClockSecondsConfig.getTasksJson(getContentResolver()));
        mTasks = tasks;
        updateTaskSummary(tasks);
    }

    /** 只用给定的内存列表刷新任务卡文字（不回读 Secure，避免写盘还没落地时读到旧值）。 */
    private void updateTaskSummary(List<ClockTask> tasks) {
        if (mTaskValueView == null) {
            return;
        }
        if (tasks == null || tasks.isEmpty()) {
            mTaskValueView.setText(R.string.settings_task_empty);
            mTaskValueView.setAlpha(0.55f);
            return;
        }
        int enabled = 0;
        for (ClockTask t : tasks) {
            if (t.enabled) {
                enabled++;
            }
        }
        mTaskValueView.setAlpha(1f);
        if (enabled == 0) {
            mTaskValueView.setText(R.string.settings_task_all_off);
        } else {
            mTaskValueView.setText(getString(R.string.settings_task_count, enabled));
        }
    }

    /** 任务编辑器里的滑杆：加大拇指、加高触摸区，单手也好拖（原来裸 SeekBar 拇指只有 ~20dp）。 */
    private SeekBar makeTaskSlider(int max, int progress) {
        SeekBar bar = new SeekBar(this);
        bar.setMax(max);
        bar.setProgress(progress);
        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setColor(accent());
        thumb.setStroke(dp(2), 0xFFFFFFFF);
        thumb.setSize(dp(30), dp(30));
        bar.setThumb(thumb);
        bar.setThumbOffset(0);
        bar.setSplitTrack(false);
        bar.setPadding(dp(16), dp(12), dp(16), dp(12));
        bar.setMinimumHeight(dp(52));
        return bar;
    }

    /** U-20261118⑧：按渐变方向绘制小胶囊（共享工厂，dir=-1 由调用方回落当前方向）。 */
    private View directionGradientBar(final int[] cs, final int dir, final float radiusDp) {
        return new View(this) {
            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                float w = getWidth(), h = getHeight();
                if (w <= 0 || h <= 0) return;
                float r = Math.min(dp((int) radiusDp), Math.min(w, h) / 2f);
                Path path = new Path();
                path.addRoundRect(0, 0, w, h, r, r, Path.Direction.CW);
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setShader(GradientShaderFactory.build(cs, dir, 0f, w, 0f, h));
                canvas.drawPath(path, p);
                p.setShader(null);
            }
        };
    }

    /** U-20261118⑧：单色方案的六段纯色小胶囊（FOLLOW 位回落首位实色）。 */
    private View monoSegmentsBar(final int[] colors, final float radiusDp) {
        final int[] cs = colors == null || colors.length == 0
                ? new int[]{0xFFF44336, 0xFFF44336, 0xFFF44336, 0xFFF44336, 0xFFF44336, 0xFFF44336}
                : colors;
        return new View(this) {
            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                float w = getWidth(), h = getHeight();
                if (w <= 0 || h <= 0) return;
                float r = Math.min(dp((int) radiusDp), Math.min(w, h) / 2f);
                Path path = new Path();
                path.addRoundRect(0, 0, w, h, r, r, Path.Direction.CW);
                canvas.save();
                canvas.clipPath(path);
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setStyle(Paint.Style.FILL);
                int first = 0xFFF44336;
                for (int c : cs) {
                    if (c != ClockSecondsConfig.DIGIT_COLOR_FOLLOW) { first = c; break; }
                }
                float seg = w / (float) cs.length;
                for (int i = 0; i < cs.length; i++) {
                    p.setColor(cs[i] == ClockSecondsConfig.DIGIT_COLOR_FOLLOW ? first : cs[i]);
                    canvas.drawRect(i * seg, 0, (i + 1) * seg + (i == cs.length - 1 ? 1 : 0), h, p);
                }
                canvas.restore();
            }
        };
    }
    /** U-20261118⑧：任务行配色预览按方案方向绘制，不再固定 LEFT_RIGHT。 */
    private View buildScheduleSwatchRow(ClockTask task) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, 0);
        boolean any = false;
        final int curDir = ClockSecondsConfig.getGradientDirection(getContentResolver());
        ClockTask.Scheme[] details = task.schemeList != null && task.schemeList.length > 0
                ? task.schemeList : null;
        if (details != null) {
            for (ClockTask.Scheme sch : details) {
                if (sch == null) continue;
                View bar = sch.gradient
                        ? directionGradientBar(new int[]{
                                sch.gradStart == ClockSecondsConfig.GRADIENT_COLOR_AUTO ? 0xFF888888 : sch.gradStart,
                                sch.gradEnd == ClockSecondsConfig.GRADIENT_COLOR_AUTO ? 0xFF888888 : sch.gradEnd},
                                sch.dir >= 0 ? sch.dir : curDir, 999f)
                        : monoSegmentsBar(sch.colors, 999f);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(40), dp(14));
                if (any) lp.leftMargin = dp(6);
                row.addView(bar, lp);
                any = true;
            }
        }
        if (!any && task.schemes != null) {
            for (int[] one : task.schemes) {
                if (one == null || one.length < 2) continue;
                row.addView(directionGradientBar(new int[]{one[0], one[one.length - 1]}, curDir, 999f),
                        new LinearLayout.LayoutParams(dp(40), dp(14)));
                any = true;
            }
        }
        if (!any && (task.gradStart != ClockSecondsConfig.GRADIENT_COLOR_AUTO
                || task.gradEnd != ClockSecondsConfig.GRADIENT_COLOR_AUTO)) {
            row.addView(directionGradientBar(new int[]{
                    task.gradStart == ClockSecondsConfig.GRADIENT_COLOR_AUTO ? 0xFF888888 : task.gradStart,
                    task.gradEnd == ClockSecondsConfig.GRADIENT_COLOR_AUTO ? 0xFF888888 : task.gradEnd},
                    curDir, 999f), new LinearLayout.LayoutParams(dp(40), dp(14)));
        }
        return row;
    }
    /**
     * 「自定义任务」弹窗：从点卡片的那一点圆形展开，铺满一张卡片。
     *
     * <p>里面分两页：列表页（右下角「＋」新建）与编辑页（新建 / 修改同一条任务）。</p>
     */
    private void showTaskDialog() {
        mTasks = ClockTask.parse(ClockSecondsConfig.getTasksJson(getContentResolver()));
        final Dialog dialog = new Dialog(this,
                android.R.style.Theme_Translucent_NoTitleBar_Fullscreen);
        final FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(0x99000000);
        overlay.setOnClickListener(v -> dialog.dismiss());

        final LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(20), dp(16), dp(20), dp(12));
        GradientDrawable sheetBg = new GradientDrawable();
        sheetBg.setCornerRadius(dp(28));
        sheetBg.setColor(night ? DARK_CARD : LIGHT_CARD);
        sheet.setBackground(sheetBg);
        sheet.setClickable(true);
        FrameLayout.LayoutParams sheetLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        sheetLp.setMargins(dp(14), dp(96), dp(14), dp(96));
        overlay.addView(sheet, sheetLp);

        // 标题行
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(R.string.settings_task_title);
        title.setTextSize(20f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(text());
        header.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = new TextView(this);
        close.setText("\u2715");
        close.setTextSize(16f);
        close.setTextColor(text2());
        close.setGravity(Gravity.CENTER);
        close.setBackground(circleBg(dp(32), night ? 0x22FFFFFF : 0x11000000));
        close.setOnClickListener(v -> dialog.dismiss());
        header.addView(close, new LinearLayout.LayoutParams(dp(32), dp(32)));
        sheet.addView(header);

        // 内容宿主：列表页 / 编辑页互斥
        mTaskHost = new FrameLayout(this);
        sheet.addView(mTaskHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        mTaskHost.addView(buildTaskListPage(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        refreshTaskList();

        dialog.setOnDismissListener(d -> mTaskHost = null);
        dialog.setContentView(overlay);
        // Theme_Translucent_NoTitleBar_Fullscreen 自带 FLAG_FULLSCREEN，会把状态栏整条隐藏
        // （用户反馈「进自定义任务界面状态栏没了」）。这里显式清掉全屏标志，并让状态栏
        // 图标颜色跟随日/夜间，保持与设置页一致。
        android.view.Window win = dialog.getWindow();
        if (win != null) {
            win.clearFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
            win.addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            win.setStatusBarColor(android.graphics.Color.TRANSPARENT);
            win.setLayout(android.view.WindowManager.LayoutParams.MATCH_PARENT,
                    android.view.WindowManager.LayoutParams.MATCH_PARENT);
            android.view.View dialogDecor = win.getDecorView();
            int uiFlags = dialogDecor.getSystemUiVisibility();
            uiFlags &= ~android.view.View.SYSTEM_UI_FLAG_FULLSCREEN;
            if (night) {
                uiFlags &= ~android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            } else {
                uiFlags |= android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            }
            dialogDecor.setSystemUiVisibility(uiFlags);
        }
        sheet.setVisibility(View.INVISIBLE);
        dialog.show();
        // 圆形展开：圆心 = 按下那一点相对 sheet 的坐标，半径 = 圆心到最远角的距离。
        sheet.post(() -> {
            int[] loc = new int[2];
            sheet.getLocationOnScreen(loc);
            int cx = Math.max(0, Math.min(sheet.getWidth(), mTaskTapX - loc[0]));
            int cy = Math.max(0, Math.min(sheet.getHeight(), mTaskTapY - loc[1]));
            sheet.setVisibility(View.VISIBLE);
            float radius = (float) Math.hypot(
                    Math.max(cx, sheet.getWidth() - cx),
                    Math.max(cy, sheet.getHeight() - cy));
            if (radius <= 0f) {
                return;
            }
            android.animation.Animator anim = android.view.ViewAnimationUtils
                    .createCircularReveal(sheet, cx, cy, 0f, radius);
            anim.setDuration(280L);
            anim.start();
        });
    }

    /** 任务弹窗的列表页：滚动列表 + 右下角「＋」。 */
    private FrameLayout buildTaskListPage() {
        FrameLayout page = new FrameLayout(this);
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        mTaskListContainer = new LinearLayout(this);
        mTaskListContainer.setOrientation(LinearLayout.VERTICAL);
        mTaskListContainer.setPadding(0, dp(12), 0, dp(88));
        sv.addView(mTaskListContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        page.addView(sv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TextView add = new TextView(this);
        add.setText("\uFF0B");
        add.setTextSize(26f);
        add.setTextColor(0xFFFFFFFF);
        add.setGravity(Gravity.CENTER);
        GradientDrawable addBg = new GradientDrawable();
        addBg.setShape(GradientDrawable.OVAL);
        addBg.setColor(accent());
        add.setBackground(addBg);
        add.setElevation(dp(6));
        FrameLayout.LayoutParams addLp = new FrameLayout.LayoutParams(dp(56), dp(56));
        addLp.gravity = Gravity.BOTTOM | Gravity.END;
        addLp.setMargins(0, 0, dp(2), dp(10));
        page.addView(add, addLp);
        add.setOnClickListener(v -> openTaskEditor(null));
        return page;
    }

    /** 回到列表页（保存 / 删除之后）。 */
    private void showTaskListPage() {
        if (mTaskHost == null) {
            return;
        }
        FrameLayout page = buildTaskListPage();
        mTaskHost.removeAllViews();
        mTaskHost.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        page.setAlpha(0f);
        page.animate().alpha(1f).setDuration(160L).start();
        refreshTaskList();
    }

    /** 重建任务行。 */
    private void refreshTaskList() {
        if (mTaskListContainer == null) {
            return;
        }
        mTaskListContainer.removeAllViews();
        if (mTasks.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.settings_task_empty_hint);
            empty.setTextSize(14f);
            empty.setTextColor(text2());
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(8), dp(56), dp(8), dp(56));
            mTaskListContainer.addView(empty);
            return;
        }
        for (int i = 0; i < mTasks.size(); i++) {
            mTaskListContainer.addView(makeTaskRow(mTasks.get(i), i));
        }
    }

    private View makeTaskRow(final ClockTask task, final int index) {
        LinearLayout rowView = new LinearLayout(this);
        rowView.setOrientation(LinearLayout.VERTICAL);
        rowView.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(16));
        bg.setColor(night ? 0xFF1E1E1E : 0xFFF4F4F6);
        rowView.setBackground(bg);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.bottomMargin = dp(10);
        rowView.setLayoutParams(rowLp);
        rowView.setAlpha(task.enabled ? 1f : 0.55f);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = new TextView(this);
        name.setText(TextUtils.isEmpty(task.name)
                ? getString(R.string.settings_task_default_name, index + 1) : task.name);
        name.setTextSize(16f);
        name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        name.setTextColor(text());
        name.setMaxLines(1);
        name.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(name, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = new Switch(this);
        sw.setChecked(task.enabled);
        sw.setOnCheckedChangeListener((v, checked) -> {
            task.enabled = checked;
            applyTasks(new ArrayList<>(mTasks), this::refreshTaskList);
        });
        top.addView(sw, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        rowView.addView(top);

        TextView sum = new TextView(this);
        sum.setText(task.summary(this));
        sum.setTextSize(13f);
        sum.setTextColor(text2());
        sum.setPadding(0, dp(4), 0, 0);
        rowView.addView(sum);
        if (task.action == ClockTask.ACTION_COLOR) {
            rowView.addView(buildScheduleSwatchRow(task));
        }
        rowView.setOnClickListener(v -> openTaskEditor(task));
        return rowView;
    }

    /** 编辑页：新建（existing == null）或修改一条任务。 */
    private void openTaskEditor(final ClockTask existing) {
        if (mTaskHost == null) {
            return;
        }
        final boolean isNew = existing == null;
        final ClockTask draft = isNew ? new ClockTask() : existing.copy();
        if (isNew) {
            draft.id = System.currentTimeMillis();
            draft.durationMin = 5;
            draft.enabled = true;
        }

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(4), 0, dp(12));
        sv.addView(box, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 名称行：标签在左，「返回」在最右（与保存同款胶囊）；不保存退出走这里
        LinearLayout nameHead = new LinearLayout(this);
        nameHead.setOrientation(LinearLayout.HORIZONTAL);
        nameHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView nameLabel = new TextView(this);
        nameLabel.setText(R.string.settings_task_name);
        nameLabel.setTextSize(13f);
        nameLabel.setTextColor(text2());
        nameHead.addView(nameLabel, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView back = new TextView(this);
        back.setText(R.string.settings_task_back);
        // U-20261117d：返回胶囊与配色面板统一缩小（字号 14->12，内边距 16/8 -> 12/5）。
        back.setTextSize(12f);
        back.setTextColor(0xFFFFFFFF);
        back.setGravity(Gravity.CENTER);
        back.setPadding(dp(12), dp(5), dp(12), dp(5));
        GradientDrawable backBg = new GradientDrawable();
        backBg.setCornerRadius(dp(999));
        backBg.setColor(accent());
        back.setBackground(backBg);
        back.setOnClickListener(v -> showTaskListPage());
        nameHead.addView(back, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(nameHead);
        final EditText nameInput = new EditText(this);
        nameInput.setText(taskText(draft.name));
        nameInput.setHint(R.string.settings_task_name_hint);
        nameInput.setTextSize(15f);
        nameInput.setTextColor(text());
        nameInput.setSingleLine(true);
        box.addView(nameInput);

        // 触发方式：2×2 网格（整点|时间 / 每天|7 天）；手动互斥。
        // 旧「一次性」入口已按需求移除，ClockTask.TRIGGER_ONCE 引擎保留兼容历史数据；
        // 打开旧 once 任务按「时间」显示，保存时归为每天。
        box.addView(editorLabel(R.string.settings_task_trigger));
        final RadioButton rbHourly = makeRadio(R.string.settings_task_trigger_hourly);
        final RadioButton rbDaily = makeRadio(R.string.settings_task_trigger_daily);
        final RadioButton rbWeekly = makeRadio(R.string.settings_task_trigger_weekly);
        final RadioButton rbOnce = makeRadio(R.string.settings_task_trigger_once);
        LinearLayout trigRow1 = new LinearLayout(this);
        trigRow1.setOrientation(LinearLayout.HORIZONTAL);
        trigRow1.addView(rbHourly, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        trigRow1.addView(rbOnce, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(trigRow1);
        LinearLayout trigRow2 = new LinearLayout(this);
        trigRow2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams trigRow2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        trigRow2Lp.topMargin = dp(2);
        trigRow2.addView(rbDaily, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        trigRow2.addView(rbWeekly, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(trigRow2, trigRow2Lp);
        final int[] mTriggerHolder = {draft.trigger};
        // 自定义时间（只有「自定义时间」时才显示）
        final LinearLayout timeRow = new LinearLayout(this);
        timeRow.setOrientation(LinearLayout.HORIZONTAL);
        timeRow.setGravity(Gravity.CENTER_VERTICAL);
        final EditText hourInput = makeNumberInput(draft.hour);
        final EditText minuteInput = makeNumberInput(draft.minute);
        timeRow.addView(hourInput, new LinearLayout.LayoutParams(0, dp(52), 1f));
        TextView colon = new TextView(this);
        colon.setText(":");
        colon.setTextSize(18f);
        colon.setTextColor(text2());
        colon.setPadding(dp(6), 0, dp(6), 0);
        timeRow.addView(colon);
        timeRow.addView(minuteInput, new LinearLayout.LayoutParams(0, dp(52), 1f));
        timeRow.setVisibility(draft.trigger == ClockTask.TRIGGER_HOURLY ? View.GONE : View.VISIBLE);
        box.addView(timeRow);
        // 星期选择（每 7 天触发时显示）
        final int[] wdHolder = {draft.weekDay};
        final LinearLayout weekdayRow = new LinearLayout(this);
        weekdayRow.setOrientation(LinearLayout.HORIZONTAL);
        final TextView[] wdTabs = new TextView[7];
        final int[] wdIds = {Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY,
                Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY, Calendar.SUNDAY};
        final Runnable renderWd = () -> {
            for (int i = 0; i < wdTabs.length; i++) {
                TextView tab = wdTabs[i];
                if (tab == null) {
                    continue;
                }
                boolean sel = wdIds[i] == wdHolder[0];
                GradientDrawable bg2 = new GradientDrawable();
                bg2.setCornerRadius(dp(999));
                bg2.setColor(sel ? accent() : (night ? 0x22FFFFFF : 0x11000000));
                tab.setBackground(bg2);
                tab.setTextColor(sel ? 0xFFFFFFFF : text2());
            }
        };
        for (int i = 0; i < wdIds.length; i++) {
            final int idx = i;
            TextView tab = new TextView(this);
            tab.setText(weekDayShort(wdIds[i]));
            tab.setTextSize(13f);
            tab.setGravity(Gravity.CENTER);
            tab.setPadding(dp(12), dp(6), dp(12), dp(6));
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tlp.rightMargin = dp(6);
            tab.setOnClickListener(v -> {
                wdHolder[0] = wdIds[idx];
                renderWd.run();
            });
            wdTabs[i] = tab;
            weekdayRow.addView(tab, tlp);
        }
        renderWd.run();
        weekdayRow.setVisibility(draft.trigger == ClockTask.TRIGGER_WEEKLY
                ? View.VISIBLE : View.GONE);
        box.addView(weekdayRow);
        // 指定日期（一次性任务）：月 / 日
        Calendar seedC = Calendar.getInstance();
        if (draft.trigger == ClockTask.TRIGGER_ONCE && draft.onceAt > 0L) {
            seedC.setTimeInMillis(draft.onceAt);
        }
        final LinearLayout dateRow = new LinearLayout(this);
        dateRow.setOrientation(LinearLayout.HORIZONTAL);
        dateRow.setGravity(Gravity.CENTER_VERTICAL);
        final EditText monthInput = makeNumberInput(seedC.get(Calendar.MONTH) + 1);
        final EditText dayInput = makeNumberInput(seedC.get(Calendar.DAY_OF_MONTH));
        TextView dateLabel = new TextView(this);
        dateLabel.setText(R.string.settings_task_date);
        dateLabel.setTextSize(13f);
        dateLabel.setTextColor(text2());
        dateLabel.setPadding(0, dp(10), 0, dp(2));
        dateRow.addView(monthInput, new LinearLayout.LayoutParams(0, dp(52), 1f));
        TextView slash = new TextView(this);
        slash.setText("/");
        slash.setTextSize(18f);
        slash.setTextColor(text2());
        slash.setPadding(dp(6), 0, dp(6), 0);
        dateRow.addView(slash);
        dateRow.addView(dayInput, new LinearLayout.LayoutParams(0, dp(52), 1f));
        dateRow.setVisibility(draft.trigger == ClockTask.TRIGGER_ONCE
                ? View.VISIBLE : View.GONE);
        dateLabel.setVisibility(dateRow.getVisibility());
        box.addView(dateLabel);
        box.addView(dateRow);

        // 触发方式切换：互斥选中 + 时刻/星期行显隐
        final java.util.function.IntConsumer pickTrigger = t -> {
            mTriggerHolder[0] = t;
            rbHourly.setChecked(t == ClockTask.TRIGGER_HOURLY);
            rbDaily.setChecked(t == ClockTask.TRIGGER_DAILY);
            rbWeekly.setChecked(t == ClockTask.TRIGGER_WEEKLY);
            rbOnce.setChecked(t == ClockTask.TRIGGER_ONCE);
            timeRow.setVisibility(t == ClockTask.TRIGGER_HOURLY ? View.GONE : View.VISIBLE);
            weekdayRow.setVisibility(t == ClockTask.TRIGGER_WEEKLY ? View.VISIBLE : View.GONE);
            dateRow.setVisibility(t == ClockTask.TRIGGER_ONCE ? View.VISIBLE : View.GONE);
            dateLabel.setVisibility(dateRow.getVisibility());
        };
        rbHourly.setOnClickListener(v -> pickTrigger.accept(ClockTask.TRIGGER_HOURLY));
        rbDaily.setOnClickListener(v -> pickTrigger.accept(ClockTask.TRIGGER_DAILY));
        rbWeekly.setOnClickListener(v -> pickTrigger.accept(ClockTask.TRIGGER_WEEKLY));
        rbOnce.setOnClickListener(v -> pickTrigger.accept(ClockTask.TRIGGER_ONCE));
        pickTrigger.accept(mTriggerHolder[0]);



        // 提前开始
        final TextView advValue = new TextView(this);
        advValue.setTextSize(13f);
        advValue.setTextColor(text2());
        final LinearLayout advRow = editorLabelRow(R.string.settings_task_advance, advValue);
        box.addView(advRow);
        final SeekBar advBar = makeTaskSlider(ClockTask.ADVANCE_MAX, draft.advanceMin);
        box.addView(advBar);
        updateAdvanceLabel(advValue, advBar.getProgress());
        advBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                updateAdvanceLabel(advValue, progress);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        // 持续时长
        final TextView durValue = new TextView(this);
        durValue.setTextSize(13f);
        durValue.setTextColor(text2());
        final LinearLayout durRow = editorLabelRow(R.string.settings_task_duration, durValue);
        box.addView(durRow);
        final SeekBar durBar = makeTaskSlider(ClockTask.DURATION_MAX - ClockTask.DURATION_MIN,
                Math.max(0, draft.durationMin - ClockTask.DURATION_MIN));
        box.addView(durBar);
        updateDurationLabel(durValue, durBar.getProgress());
        durBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                updateDurationLabel(durValue, progress);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        // 动作（目前只有「开启显秒」一种；保留单选结构，便于以后加「关闭显秒」等）
        box.addView(editorLabel(R.string.settings_task_action));
        final RadioGroup actionGroup = new RadioGroup(this);
        actionGroup.setOrientation(RadioGroup.HORIZONTAL);
        final RadioButton rbShow = makeRadio(R.string.settings_task_action_show);
        rbShow.setChecked(true);
        actionGroup.addView(rbShow);
        box.addView(actionGroup);
        final RadioButton rbColor = makeRadio(R.string.settings_task_action_color);
        (draft.action == ClockTask.ACTION_COLOR ? rbColor : rbShow).setChecked(true);
        actionGroup.addView(rbColor);
        // 换配色：记录当前配色（六位数字色 + 渐变起止），到点整包写回
        final boolean fromTask = draft.action == ClockTask.ACTION_COLOR && draft.colors != null;
        final int[][] colorsHolder = {fromTask ? draft.colors.clone()
                : ClockSecondsConfig.getDigitColors(getContentResolver())};
        final int[][][] schemesHolder = {fromTask ? draft.schemes : null};
        final ClockTask.Scheme[][] detailHolder = {
                fromTask && draft.schemeList != null ? draft.schemeList.clone() : null};
        final int[] edgeHolder = {fromTask ? draft.gradStart
                : ClockSecondsConfig.getGradientStartColor(getContentResolver()),
                fromTask ? draft.gradEnd
                : ClockSecondsConfig.getGradientEndColor(getContentResolver())};
        final LinearLayout colorArea = new LinearLayout(this);
        colorArea.setOrientation(LinearLayout.VERTICAL);
        // 选择配色：进入配色选择页（渐变自存 + 内置预设 + 小预览 + 右下角勾选 + 保存）
        TextView pickBtn = new TextView(this);
        pickBtn.setText(R.string.settings_task_pick);
        pickBtn.setTextSize(14f);
        pickBtn.setTextColor(accent());
        pickBtn.setGravity(Gravity.CENTER);
        pickBtn.setPadding(dp(18), dp(10), dp(18), dp(10));
        GradientDrawable pickBg = new GradientDrawable();
        pickBg.setCornerRadius(dp(999));
        pickBg.setColor(night ? 0x22FFFFFF : 0x11000000);
        pickBtn.setBackground(pickBg);
        LinearLayout.LayoutParams pickLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pickLp.topMargin = dp(10);
        colorArea.addView(pickBtn, pickLp);
        final LinearLayout swatchRow = new LinearLayout(this);
        swatchRow.setOrientation(LinearLayout.HORIZONTAL);
        swatchRow.setGravity(Gravity.CENTER_VERTICAL);
        colorArea.addView(swatchRow);
        final Runnable renderSwatch = () -> {
            swatchRow.removeAllViews();
            boolean drew = false;
            final int curDir = ClockSecondsConfig.getGradientDirection(getContentResolver());
            ClockTask.Scheme[] details = detailHolder[0];
            if (details != null && details.length > 0) {
                for (ClockTask.Scheme sch : details) {
                    if (sch == null) continue;
                    View bar = sch.gradient
                            ? directionGradientBar(new int[]{
                                    sch.gradStart == ClockSecondsConfig.GRADIENT_COLOR_AUTO ? 0xFF888888 : sch.gradStart,
                                    sch.gradEnd == ClockSecondsConfig.GRADIENT_COLOR_AUTO ? 0xFF888888 : sch.gradEnd},
                                    sch.dir >= 0 ? sch.dir : curDir, 10f)
                            : monoSegmentsBar(sch.colors, 10f);
                    LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, dp(36), 1f);
                    if (drew) slp.leftMargin = dp(6);
                    slp.topMargin = dp(8);
                    swatchRow.addView(bar, slp);
                    drew = true;
                }
            }
            if (!drew && schemesHolder[0] != null && schemesHolder[0].length > 0) {
                for (int[] one : schemesHolder[0]) {
                    if (one == null || one.length < 2) continue;
                    View bar = directionGradientBar(new int[]{one[0], one[one.length - 1]}, curDir, 10f);
                    LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, dp(36), 1f);
                    if (drew) slp.leftMargin = dp(6);
                    slp.topMargin = dp(8);
                    swatchRow.addView(bar, slp);
                    drew = true;
                }
            }
            if (!drew) {
                View bar = directionGradientBar(new int[]{edgeHolder[0], edgeHolder[1]}, curDir, 10f);
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(36));
                slp.topMargin = dp(8);
                swatchRow.addView(bar, slp);
            }
        };
        renderSwatch.run();
        final Runnable openPicker = () -> {
            LinearLayout pick = new LinearLayout(this);
            pick.setOrientation(LinearLayout.VERTICAL);
            pick.setPadding(0, dp(4), 0, dp(12));
            // U-20261117b：去掉面板整体深浅背景（不随页签切换，透出弹窗底色），仅预览背景板随页签。
            LinearLayout pickHead = new LinearLayout(this);
            pickHead.setOrientation(LinearLayout.HORIZONTAL);
            pickHead.setGravity(Gravity.CENTER_VERTICAL);
            TextView pickTitle = new TextView(this);
            pickTitle.setText(R.string.settings_task_pick);
            pickTitle.setTextSize(13f);
            pickTitle.setTextColor(text2());
            // U-20261117d：标题按内容宽度，右侧补弹性占位——「?」紧跟标题，返回按钮仍靠右。
            pickHead.addView(pickTitle, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            pickHead.addView(new View(this), new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView pickBack = new TextView(this);
            pickBack.setText(R.string.settings_task_back);
            // U-20261117d：返回按钮缩小（字号 14->12，内边距 16/8 -> 12/5）。
            pickBack.setTextSize(12f);
            pickBack.setTextColor(0xFFFFFFFF);
            pickBack.setGravity(Gravity.CENTER);
            pickBack.setPadding(dp(12), dp(5), dp(12), dp(5));
            GradientDrawable pbbg = new GradientDrawable();
            pbbg.setCornerRadius(dp(999));
            pbbg.setColor(accent());
            pickBack.setBackground(pbbg);
            pickHead.addView(pickBack, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            pickBack.setOnClickListener(v -> {
                sv.removeAllViews();
                sv.addView(box, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            });
            pick.addView(pickHead);
            // 小预览时间：跟随选中套装实时着色（GradientTextSpan，与状态栏同款渐变）
            final TextView prev = new TextView(this);
            prev.setText("12:34:56");
            // U-20261118⑨：预览时间放大加粗，并在背景板内水平/垂直都居中。
            prev.setTextSize(30f);
            prev.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            prev.setGravity(Gravity.CENTER);
            prev.setFontFeatureSettings("tnum");
            prev.setPadding(0, 0, 0, 0);
            prev.setIncludeFontPadding(false);
            // U-20261117a：预览时间背景板——深浅随「深色模式/浅色模式」页签切换
            // （深色页签=深底板衬托深色组颜色，浅色页签=浅底板衬托浅色组颜色）。
            final FrameLayout prevHost = new FrameLayout(this);
            final GradientDrawable prevBg = new GradientDrawable();
            prevBg.setCornerRadius(dp(14));
            prevBg.setColor(0xFF161226);
            prevHost.setBackground(prevBg);
            // U-20261118⑨：固定背景板高度并让文字 gravity=CENTER，解决左右/上下不居中。
            FrameLayout.LayoutParams prevLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
            prevLp.gravity = Gravity.CENTER;
            prevHost.addView(prev, prevLp);
            // U-20261117c：预览板与深色/浅色页签行之间加呼吸间距（用户反馈「这挨的太近了」）。
            LinearLayout.LayoutParams prevHostLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            prevHostLp.bottomMargin = dp(14);
            // U-20261117e：预览时间背景板整体下移一点（顶部留出与标题行的呼吸间距）。
            prevHostLp.topMargin = dp(12);
            pick.addView(prevHost, prevHostLp);
            // U-20261115⑯：预设清单 = 高级设置存的用户预设（深浅两组、单色/渐变都读），
            // 按深色/浅色页签切换显示，单色与渐变分组列出。
            // U-20261115⑲④：不再混入内置渐变预设与首页旧自定义渐变预设，只列「我的预设颜色」。
            final java.util.List<ClockTask.Scheme> entries = new ArrayList<>();
            final java.util.List<String> names = new ArrayList<>();
            java.util.List<AdvancedSettingsActivity.Preset>[] saved =
                    AdvancedSettingsActivity.loadPresets(this);
            for (AdvancedSettingsActivity.Preset p : saved[1]) {
                ClockTask.Scheme g = new ClockTask.Scheme();
                g.gradient = p.grad != null;
                g.light = true;
                g.name = p.name;
                g.dir = p.dir;
                if (g.gradient) {
                    g.gradStart = p.grad[0];
                    g.gradEnd = p.grad[1];
                } else {
                    g.colors = p.colors.clone();
                }
                entries.add(g);
                names.add(p.name);
            }
            for (AdvancedSettingsActivity.Preset p : saved[0]) {
                ClockTask.Scheme g = new ClockTask.Scheme();
                g.gradient = p.grad != null;
                g.light = false;
                g.name = p.name;
                g.dir = p.dir;
                if (g.gradient) {
                    g.gradStart = p.grad[0];
                    g.gradEnd = p.grad[1];
                } else {
                    g.colors = p.colors.clone();
                }
                entries.add(g);
                names.add(p.name);
            }
            // 任务里已存、但不在预设列表中的方案补进来，保证重开时全部可见可保留
            final ClockTask.Scheme[] existList = detailHolder[0];
            if (existList != null) {
                for (ClockTask.Scheme one : existList) {
                    boolean found = false;
                    for (ClockTask.Scheme pv : entries) {
                        if (pv.gradient == one.gradient
                                && pv.light == one.light
                                && pv.dir == one.dir
                                && (one.gradient
                                        ? (pv.gradStart == one.gradStart
                                            && pv.gradEnd == one.gradEnd)
                                        : java.util.Arrays.equals(pv.colors, one.colors))) {
                            found = true;
                            break;
                        }
                    }
                    if (!found) {
                        entries.add(one.copy());
                        names.add(one.name);
                    }
                }
            } else if (schemesHolder[0] != null) {
                for (int[] one : schemesHolder[0]) {
                    if (one == null || one.length < 2) {
                        continue;
                    }
                    boolean found = false;
                    for (ClockTask.Scheme pv : entries) {
                        if (pv.gradient && pv.gradStart == one[0] && pv.gradEnd == one[1]) {
                            found = true;
                            break;
                        }
                    }
                    if (!found) {
                        ClockTask.Scheme g = new ClockTask.Scheme();
                        g.gradient = true;
                        g.gradStart = one[0];
                        g.gradEnd = one[1];
                        entries.add(g);
                        names.add("");
                    }
                }
            }
            final java.util.Set<Integer> selSet = new java.util.LinkedHashSet<>();
            final int[] previewIdx = {-1};
            final int[] pickLight = {0};
            final Runnable[] renderGridRef = new Runnable[1];
            final TextView tabDark = makeTabPill(R.string.settings_tab_dark, this, night);
            final TextView tabLight = makeTabPill(R.string.settings_tab_light, this, night);
            LinearLayout tabRow = new LinearLayout(this);
            tabRow.setOrientation(LinearLayout.HORIZONTAL);
            tabRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = dp(6);
            tlp.rightMargin = dp(6);
            tabRow.addView(tabDark, tlp);
            tabRow.addView(tabLight, tlp);
        // U-20261116e：深浅色模式帮助图标，解释两个模式及"一个任务只保存当前模式"的语义。
        // U-20261117d：位置由页签行改到标题行（紧跟「添加配色」）。
        final TextView tabHelp = new TextView(this);
        tabHelp.setText("?");
        tabHelp.setTextSize(12f);
        tabHelp.setTypeface(Typeface.create("sans-serif-bold", Typeface.NORMAL));
        tabHelp.setTextColor(accent());
        GradientDrawable hbg = new GradientDrawable();
        hbg.setCornerRadius(dp(999));
        hbg.setColor(night ? 0x5CA98CFF : 0x1F6C4CF1);
        hbg.setStroke(dp(1), night ? 0xFFA98CFF : 0xFF6C4CF1);
        tabHelp.setBackground(hbg);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(17), dp(17));
        hlp.leftMargin = dp(6);
        tabHelp.setLayoutParams(hlp);
        tabHelp.setPadding(0, 0, 0, 1);
        tabHelp.setGravity(Gravity.CENTER);
        final Runnable showTabHelp = () -> new AlertDialog.Builder(this)
            .setTitle(getString(R.string.settings_tab_dark) + " / " + getString(R.string.settings_tab_light))
            .setMessage(R.string.settings_task_mode_help)
            .setPositiveButton(android.R.string.ok, null)
            .show();
        tabHelp.setOnClickListener(v -> showTabHelp.run());
        tabHelp.setOnLongClickListener(v -> {
            showTabHelp.run();
            return true;
        });
        // U-20261117d：问号从页签行移到标题行（紧跟「添加配色」，插在标题与弹性占位之间）；
        // 页签行尾部补等宽占位，保持两枚页签胶囊宽度与原先一致（只有「?」换位置）。
        pickHead.addView(tabHelp, 1);
        tabRow.addView(new View(this), new LinearLayout.LayoutParams(dp(23),
                ViewGroup.LayoutParams.WRAP_CONTENT));
            final Runnable applyTabStyle = () -> {
                // U-20261115⑲③：当前页签用 accent 紫实底 + 白字，未选中保持弱化灰底。
                // U-20261117b：页签胶囊配色回归应用主题，面板不再随页签变底色/文字色；
                // 仅预览背景板跟随页签深浅（U-20261117a）。
                final boolean pn = pickLight[0] == 0;
                final int off = night ? 0xFFC3C4EC : 0xFF666666;
                final int dim = night ? 0x22FFFFFF : 0x11000000;
                ((GradientDrawable) tabDark.getBackground().mutate())
                        .setColor(pn ? accent() : dim);
                ((GradientDrawable) tabLight.getBackground().mutate())
                        .setColor(pn ? dim : accent());
                tabDark.setTextColor(pn ? 0xFFFFFFFF : off);
                tabLight.setTextColor(pn ? off : 0xFFFFFFFF);
                // U-20261117a：预览背景板跟随页签深浅。
                prevBg.setColor(pn ? 0xFF161226 : 0xFFF1EEF9);
            };
            tabDark.setOnClickListener(v -> {
                pickLight[0] = 0;
                applyTabStyle.run();
                renderGridRef[0].run();
            });
            tabLight.setOnClickListener(v -> {
                pickLight[0] = 1;
                applyTabStyle.run();
                renderGridRef[0].run();
            });
            LinearLayout grid = new LinearLayout(this);
            grid.setOrientation(LinearLayout.VERTICAL);
            pick.addView(tabRow);
            pick.addView(grid);
            final java.util.List<TextView> badges = new ArrayList<>();
            final Runnable renderPreview = () -> {
                SpannableStringBuilder psb = new SpannableStringBuilder("12:34:56");
                if (previewIdx[0] >= 0) {
                    ClockTask.Scheme sc = entries.get(previewIdx[0]);
                    float w = prev.getPaint().measureText(psb, 0, psb.length());
                    if (sc.gradient) {
                        // U-20261118⑩：预览时间必须体现当前勾选方案的渐变方向，不能固定水平。
                        // xOffset 用 TextView 实际宽度与文字宽度之差的一半（居中 TextView 的文字左缘）；
                        // 方向缺失的老方案回落系统当前方向，和状态栏/预设胶囊渲染保持一致。
                        float xOff = prev.getWidth() > 0 ? Math.max(0f, (prev.getWidth() - w) / 2f) : 0f;
                        int dir = sc.dir >= 0 ? sc.dir
                                : ClockSecondsConfig.getGradientDirection(getContentResolver());
                        psb.setSpan(new GradientTextSpan(prev, psb,
                                        new int[]{adaptPreviewColor(sc.gradStart),
                                                adaptPreviewColor(sc.gradEnd)}, xOff, dir),
                                0, psb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    } else {
                        // U-20261116o4：单色方案按 6 位逐位着色，呈现所选方案的完整配色，
                        // 而不是只把首位色铺满整段预览（此前预览与所选单色不一致）。
                        final int[] cols = sc.colors == null ? new int[6] : sc.colors;
                        final int[] digPos = {0, 1, 3, 4, 6, 7};
                        final boolean pnp = pickLight[0] == 0;
                        for (int d = 0; d < 6; d++) {
                            int dc = d < cols.length ? cols[d] : ClockSecondsConfig.DIGIT_COLOR_FOLLOW;
                            psb.setSpan(new ForegroundColorSpan(adaptPreviewColor(dc)),
                                    digPos[d], digPos[d] + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        }
                        psb.setSpan(new ForegroundColorSpan(pnp ? DARK_TEXT_2 : LIGHT_TEXT_2),
                                2, 3, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        psb.setSpan(new ForegroundColorSpan(pnp ? DARK_TEXT_2 : LIGHT_TEXT_2),
                                5, 6, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                }
                prev.setText(psb);
            };
            final Runnable updateBadges = () -> {
                // U-20261115⑲②：徽标按各自单元格的 entries 下标（setTag）判定，
                // 修复此前把 entries 下标当徽标序号导致的勾选错位/丢显。
                // U-20261122a：徽标改为显示勾选顺序数字，第一个勾选=1。
                java.util.List<Integer> order = new ArrayList<>(selSet);
                for (TextView b : badges) {
                    Integer own = (Integer) b.getTag();
                    int pos = own == null ? -1 : order.indexOf(own);
                    boolean on = pos >= 0;
                    b.setVisibility(on ? View.VISIBLE : View.GONE);
                    if (on) b.setText(String.valueOf(pos + 1));
                }
            };
            final Runnable renderGrid = () -> {
                grid.removeAllViews();
                badges.clear();
                final boolean pn = pickLight[0] == 0;
                java.util.List<Integer> visIdx = new ArrayList<>();
                for (int i = 0; i < entries.size(); i++) {
                    if (entries.get(i).light != (pickLight[0] == 1)) {
                        continue;
                    }
                    visIdx.add(i);
                }
                selSet.clear();
                if (existList != null) {
                    for (ClockTask.Scheme one : existList) {
                        if (one.light != (pickLight[0] == 1)) {
                            continue;
                        }
                        for (int idx : visIdx) {
                            ClockTask.Scheme pv = entries.get(idx);
                            if (pv.gradient == one.gradient && pv.dir == one.dir
                                    && (one.gradient
                                        ? (pv.gradStart == one.gradStart
                                            && pv.gradEnd == one.gradEnd)
                                        : java.util.Arrays.equals(pv.colors, one.colors))) {
                                selSet.add(idx);
                                if (previewIdx[0] < 0) {
                                    previewIdx[0] = idx;
                                }
                                break;
                            }
                        }
                    }
                }
                if (previewIdx[0] < 0 && !selSet.isEmpty()) {
                    previewIdx[0] = selSet.iterator().next();
                }
                java.util.List<Integer> gradIdx = new ArrayList<>();
                java.util.List<Integer> monoIdx = new ArrayList<>();
                for (int idx : visIdx) {
                    if (entries.get(idx).gradient) {
                        gradIdx.add(idx);
                    } else {
                        monoIdx.add(idx);
                    }
                }
                addSectionLabel(grid, getString(R.string.settings_tab_gradient), pn);
                LinearLayout curRow = null;
                int gi = 0;
                for (int idx : gradIdx) {
                    curRow = buildPickerCell(grid, curRow, gi, idx, entries, names, selSet,
                            pn, badges, previewIdx, renderPreview, updateBadges);
                    gi++;
                }
                if (!monoIdx.isEmpty()) {
                    addSectionLabel(grid, getString(R.string.settings_tab_mono), pn);
                    curRow = null;
                    gi = 0;
                    for (int idx : monoIdx) {
                        curRow = buildPickerCell(grid, curRow, gi, idx, entries, names, selSet,
                                pn, badges, previewIdx, renderPreview, updateBadges);
                        gi++;
                    }
                }
                updateBadges.run();
                renderPreview.run();
                applyTabStyle.run();
            };
            renderGridRef[0] = renderGrid;
            renderGrid.run();
            TextView pickSave = new TextView(this);
            pickSave.setText(R.string.settings_task_save);
            pickSave.setTextSize(15f);
            pickSave.setTextColor(0xFFFFFFFF);
            pickSave.setGravity(Gravity.CENTER);
            pickSave.setPadding(dp(18), dp(12), dp(18), dp(12));
            GradientDrawable psg = new GradientDrawable();
            psg.setCornerRadius(dp(999));
            psg.setColor(accent());
            pickSave.setBackground(psg);
            LinearLayout.LayoutParams pslp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pslp.topMargin = dp(14);
            pickSave.setOnClickListener(v -> {
                if (!selSet.isEmpty()) {
                    // U-20261122a: LinkedHashSet 保存勾选先后顺序：第一个勾选的方案排第一位。
                    java.util.List<ClockTask.Scheme> picked = new ArrayList<>();
                    for (int idx : selSet) {
                        picked.add(entries.get(idx).copy());
                    }
                    int[][] schemes = new int[picked.size()][2];
                    for (int k = 0; k < picked.size(); k++) {
                        ClockTask.Scheme pr = picked.get(k);
                        if (pr.gradient) {
                            schemes[k][0] = pr.gradStart;
                            schemes[k][1] = pr.gradEnd;
                        } else {
                            int first = pr.colors == null ? ClockSecondsConfig.DIGIT_COLOR_FOLLOW
                                    : pr.colors[0];
                            int last = pr.colors == null ? ClockSecondsConfig.DIGIT_COLOR_FOLLOW
                                    : pr.colors[pr.colors.length - 1];
                            schemes[k][0] = first;
                            schemes[k][1] = last;
                        }
                    }
                    schemesHolder[0] = schemes;
                    detailHolder[0] = picked.toArray(new ClockTask.Scheme[0]);
                    if (picked.get(0).gradient) {
                        edgeHolder[0] = picked.get(0).gradStart;
                        edgeHolder[1] = picked.get(0).gradEnd;
                    }
                    renderSwatch.run();
                }
                sv.removeAllViews();
                sv.addView(box, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            });
            pick.addView(pickSave, pslp);
            sv.removeAllViews();
            sv.addView(pick, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        };
        pickBtn.setOnClickListener(v -> openPicker.run());
        box.addView(colorArea);
        final boolean colorInit = draft.action == ClockTask.ACTION_COLOR;
        advRow.setVisibility(colorInit ? View.GONE : View.VISIBLE);
        advBar.setVisibility(colorInit ? View.GONE : View.VISIBLE);
        durRow.setVisibility(colorInit ? View.GONE : View.VISIBLE);
        durBar.setVisibility(colorInit ? View.GONE : View.VISIBLE);
        colorArea.setVisibility(colorInit ? View.VISIBLE : View.GONE);
        actionGroup.setOnCheckedChangeListener((g, id) -> {
            boolean color = id == rbColor.getId();
            advRow.setVisibility(color ? View.GONE : View.VISIBLE);
            advBar.setVisibility(color ? View.GONE : View.VISIBLE);
            durRow.setVisibility(color ? View.GONE : View.VISIBLE);
            durBar.setVisibility(color ? View.GONE : View.VISIBLE);
            colorArea.setVisibility(color ? View.VISIBLE : View.GONE);
        });


        // 底部：删除（仅编辑已有）/ 保存
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        buttons.setPadding(0, dp(10), 0, 0);
        if (!isNew) {
            TextView del = new TextView(this);
            del.setText(R.string.settings_task_delete);
            del.setTextSize(15f);
            del.setTextColor(0xFFE5484D);
            del.setGravity(Gravity.CENTER);
            del.setPadding(dp(18), dp(12), dp(18), dp(12));
            del.setOnClickListener(v -> {
                List<ClockTask> next = new ArrayList<>();
                for (ClockTask t : mTasks) {
                    if (t.id != draft.id) {
                        next.add(t);
                    }
                }
                applyTasks(next, this::showTaskListPage);
            });
            buttons.addView(del, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        TextView save = new TextView(this);
        save.setText(R.string.settings_task_save);
        save.setTextSize(15f);
        save.setTextColor(0xFFFFFFFF);
        save.setGravity(Gravity.CENTER);
        save.setPadding(dp(18), dp(12), dp(18), dp(12));
        GradientDrawable saveBg = new GradientDrawable();
        saveBg.setCornerRadius(dp(999));
        saveBg.setColor(accent());
        save.setBackground(saveBg);
        save.setOnClickListener(v -> {
            draft.name = nameInput.getText().toString().trim();
            draft.trigger = mTriggerHolder[0];
            draft.hour = parseIntOr(hourInput.getText().toString(), draft.hour);
            draft.minute = parseIntOr(minuteInput.getText().toString(), draft.minute);
            if (mTriggerHolder[0] == ClockTask.TRIGGER_ONCE) {
                Calendar c2 = Calendar.getInstance();
                int yr = c2.get(Calendar.YEAR);
                int mo = parseIntOr(monthInput.getText().toString(), c2.get(Calendar.MONTH) + 1);
                int dy = parseIntOr(dayInput.getText().toString(), c2.get(Calendar.DAY_OF_MONTH));
                c2.clear();
                c2.set(yr, mo - 1, dy, draft.hour, draft.minute, 0);
                if (c2.getTimeInMillis() <= System.currentTimeMillis()) {
                    c2.set(Calendar.YEAR, yr + 1);
                }
                draft.onceAt = c2.getTimeInMillis();
            }
            draft.weekDay = wdHolder[0];
            draft.hour = parseIntOr(hourInput.getText().toString(), draft.hour);
            draft.minute = parseIntOr(minuteInput.getText().toString(), draft.minute);
            draft.advanceMin = advBar.getProgress();
            draft.durationMin = durBar.getProgress() + ClockTask.DURATION_MIN;
            draft.action = rbColor.isChecked() ? ClockTask.ACTION_COLOR : ClockTask.ACTION_SHOW;
            if (rbColor.isChecked()) {
                draft.colors = colorsHolder[0];
                draft.gradStart = edgeHolder[0];
                draft.gradEnd = edgeHolder[1];
                draft.schemes = schemesHolder[0];
                draft.schemeList = detailHolder[0];
            }
            draft.normalize();
            List<ClockTask> next = new ArrayList<>(mTasks);
            boolean replaced = false;
            for (int i = 0; i < next.size(); i++) {
                if (next.get(i).id == draft.id) {
                    next.set(i, draft);
                    replaced = true;
                    break;
                }
            }
            if (!replaced) {
                next.add(draft);
            }
            applyTasks(next, this::showTaskListPage);
        });
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        saveLp.leftMargin = isNew ? 0 : dp(10);
        buttons.addView(save, saveLp);
        box.addView(buttons);

        FrameLayout editorPage = new FrameLayout(this);
        editorPage.addView(sv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        mTaskHost.removeAllViews();
        mTaskHost.addView(editorPage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        editorPage.setAlpha(0f);
        editorPage.animate().alpha(1f).setDuration(160L).start();
    }

    private String taskText(String value) {
        return value == null ? "" : value;
    }



    /** 沿渐变取插值色（t∈[0,1]）；任务「选择配色」用套装端点生成六位数字色。 */
    private static int lerpColor(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg2 = (b >> 8) & 0xFF, bb = b & 0xFF;
        int r = Math.round(ar + (br - ar) * t);
        int g = Math.round(ag + (bg2 - ag) * t);
        int bl = Math.round(ab + (bb - ab) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }
    /** 星期几的本地短名（「周一」/「Mon」），编辑器星期胶囊用。 */
    private String weekDayShort(int weekDay) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.DAY_OF_WEEK, weekDay);
        String n = c.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, java.util.Locale.getDefault());
        return n == null ? String.valueOf(weekDay) : n;
    }
    private TextView editorLabel(int textRes) {
        TextView label = new TextView(this);
        label.setText(textRes);
        label.setTextSize(13f);
        label.setTextColor(text2());
        label.setPadding(0, dp(10), 0, dp(2));
        return label;
    }

    private LinearLayout editorLabelRow(int textRes, TextView valueView) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(2));
        TextView label = new TextView(this);
        label.setText(textRes);
        label.setTextSize(13f);
        label.setTextColor(text2());
        row.addView(label, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(valueView);
        return row;
    }

    /** 选色面板的深色/浅色页签。 */
    private TextView makeTabPill(int textRes, Context ctx, boolean night) {
        TextView t = new TextView(ctx);
        t.setText(textRes);
        t.setTextSize(13f);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(18), dp(9), dp(18), dp(9));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(999));
        bg.setColor(night ? 0x22FFFFFF : 0x11000000);
        t.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        t.setLayoutParams(lp);
        return t;
    }

    /** 分组小标题。 */
    private void addSectionLabel(LinearLayout host, String label, boolean pn) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(12f);
        tv.setTextColor(text3()); // U-20261117b
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        lp.bottomMargin = dp(6);
        host.addView(tv, lp);
    }

    /** 选色面板里的一个预设单元格：色条 + 勾选 + 名称。 */
    private LinearLayout buildPickerCell(LinearLayout grid, LinearLayout curRow, int i, int idx,
                                         java.util.List<ClockTask.Scheme> entries,
                                         java.util.List<String> names,
                                         java.util.Set<Integer> selSet,
                                         boolean pn,
                                         java.util.List<TextView> badges,
                                         int[] previewIdx, Runnable renderPreview,
                                         Runnable updateBadges) {
        if (i % 2 == 0) {
            LinearLayout rowF = new LinearLayout(this);
            rowF.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = dp(8);
            grid.addView(rowF, rlp);
            curRow = rowF;
        }
        final LinearLayout rowRef = curRow;
        ClockTask.Scheme pr = entries.get(idx);
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        FrameLayout box = new FrameLayout(this);
        // U-20261115⑳：单色预设胶囊=六位等分纯色条（FOLLOW 位回落首位实色），不再画成
        // colors[0]→colors[last] 的双色渐变条（用户反馈「单色预设显示的是渐变的」）；
        // 渐变预设维持左→右渐变胶囊；圆角由外层 box 裁切，选中描边统一画在 box 上。
        if (pr.gradient) {
            // U-20261118⑦：预设胶囊按预设记录的渐变方向绘制（dir=-1 用当前全局方向），
            // 不再固定 LEFT_RIGHT——共享工厂保证 0..25 方向与实际渲染一致。
            final int[] gColors = new int[]{
                    pr.gradStart == ClockSecondsConfig.GRADIENT_COLOR_AUTO ? 0xFFF44336 : pr.gradStart,
                    pr.gradEnd == ClockSecondsConfig.GRADIENT_COLOR_AUTO ? 0xFF667DD1 : pr.gradEnd};
            final int gDir = pr.dir >= 0 ? pr.dir
                    : ClockSecondsConfig.getGradientDirection(getContentResolver());
            View capsule = new View(this) {
                @Override protected void onDraw(Canvas canvas) {
                    super.onDraw(canvas);
                    float w = getWidth(), h = getHeight();
                    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                    p.setShader(GradientShaderFactory.build(gColors, gDir, 0f, w, 0f, h));
                    canvas.drawRect(0, 0, w, h, p);
                    p.setShader(null);
                }
            };
            box.addView(capsule, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(40)));
        } else {
            final int[] monoColors = pr.colors == null
                    ? new int[]{ClockSecondsConfig.DIGIT_COLOR_FOLLOW,
                        ClockSecondsConfig.DIGIT_COLOR_FOLLOW, ClockSecondsConfig.DIGIT_COLOR_FOLLOW,
                        ClockSecondsConfig.DIGIT_COLOR_FOLLOW, ClockSecondsConfig.DIGIT_COLOR_FOLLOW,
                        ClockSecondsConfig.DIGIT_COLOR_FOLLOW}
                    : pr.colors;
            View capsule = new View(this) {
                @Override protected void onDraw(Canvas canvas) {
                    super.onDraw(canvas);
                    int first = 0xFFF44336;
                    for (int c : monoColors) {
                        if (c != ClockSecondsConfig.DIGIT_COLOR_FOLLOW) {
                            first = c;
                            break;
                        }
                    }
                    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                    p.setStyle(Paint.Style.FILL);
                    int n = monoColors.length;
                    float seg = getWidth() / (float) n;
                    for (int i = 0; i < n; i++) {
                        p.setColor(monoColors[i] == ClockSecondsConfig.DIGIT_COLOR_FOLLOW
                                ? first : monoColors[i]);
                        canvas.drawRect(i * seg, 0, (i + 1) * seg + (i == n - 1 ? 1 : 0),
                                getHeight(), p);
                    }
                }
            };
            box.addView(capsule, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(40)));
        }
        GradientDrawable cg2 = new GradientDrawable();
        cg2.setCornerRadius(dp(12));
        cg2.setColor(0x00000000);
        if (selSet.contains(idx)) {
            // U-20261115⑲②：选中态胶囊加 accent 描边，比仅靠角标更明显。
            cg2.setStroke(dp(2), accent()); // U-20261117b
        }
        box.setBackground(cg2);
        box.setClipToOutline(true);   // 圆角裁切内部色条（单色 6 段为直角矩形）
        final TextView badge = new TextView(this);
        badge.setText("");
        badge.setTextSize(10f);
        badge.setTextColor(0xFFFFFFFF);
        badge.setGravity(Gravity.CENTER);
        GradientDrawable bdg = new GradientDrawable();
        bdg.setShape(GradientDrawable.OVAL);
        bdg.setColor(accent()); // U-20261117b
        badge.setBackground(bdg);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(dp(18), dp(18));
        blp.gravity = Gravity.BOTTOM | Gravity.END;
        blp.setMargins(0, 0, dp(6), dp(4));
        badge.setTag(idx);
        badge.setVisibility(selSet.contains(idx) ? View.VISIBLE : View.GONE);
        box.addView(badge, blp);
        badges.add(badge);
        cell.addView(box, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        String name = idx < names.size() ? names.get(idx) : "";
        if (!name.isEmpty()) {
            TextView nm = new TextView(this);
            nm.setText(name);
            nm.setTextSize(11f);
            nm.setTextColor(text3()); // U-20261117b
            nm.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nlp.topMargin = dp(4);
            cell.addView(nm, nlp);
        }
        cell.setOnClickListener(v -> {
            boolean nowSel;
            if (!selSet.remove(idx)) {
                selSet.add(idx);
                nowSel = true;
            } else {
                nowSel = false;
            }
            // U-20261115⑲②：选中态描边即时跟随点击。
            if (nowSel) {
                cg2.setStroke(dp(2), accent()); // U-20261117b
            } else {
                cg2.setStroke(0, 0);
            }
            if (selSet.contains(idx)) {
                previewIdx[0] = idx;
            } else if (previewIdx[0] == idx) {
                previewIdx[0] = selSet.isEmpty() ? -1 : selSet.iterator().next();
            }
            updateBadges.run();
            renderPreview.run();
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.rightMargin = (i % 2 == 0) ? dp(6) : 0;
        rowRef.addView(cell, clp);
        return curRow;
    }

    private RadioButton makeRadio(int textRes) {
        RadioButton rb = new RadioButton(this);
        rb.setText(textRes);
        rb.setTextSize(15f);
        rb.setTextColor(text());
        rb.setId(View.generateViewId());
        return rb;
    }

    private EditText makeNumberInput(int value) {
        EditText input = new EditText(this);
        input.setText(String.format(Locale.US, "%02d", value));
        input.setTextSize(18f);
        input.setTextColor(text());
        input.setGravity(Gravity.CENTER);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setMaxLines(1);
        input.setFilters(new android.text.InputFilter[]{
                new android.text.InputFilter.LengthFilter(2)});
        return input;
    }

    private void updateAdvanceLabel(TextView view, int minutes) {
        if (view == null) {
            return;
        }
        view.setText(minutes <= 0
                ? getString(R.string.settings_task_advance_zero)
                : getString(R.string.settings_task_advance_value, minutes));
    }

    private void updateDurationLabel(TextView view, int progress) {
        if (view == null) {
            return;
        }
        view.setText(getString(R.string.settings_task_duration_value,
                progress + ClockTask.DURATION_MIN));
    }

    private int parseIntOr(String raw, int fallback) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private GradientDrawable circleBg(int size, int color) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(color);
        bg.setSize(size, size);
        return bg;
    }

    /**
     * 写任务列表：先试直写 Secure；没有 WRITE_SECURE_SETTINGS 时广播给 SystemUI 里的模块代写。
     *
     * <p>任务列表是字符串，所以另有一个 {@link #verifyWriteString} 做轮询校验。</p>
     */
    private void applyTasks(final List<ClockTask> tasks, final Runnable afterOk) {
        final String json = ClockTask.toJson(tasks);
        // 乐观更新：先用内存里的新列表刷新卡片与列表页，再去写盘。
        // 旧版这里调 refreshTaskSummary()，它会从 Secure 回读（此刻还没写进去，读到的是旧列表）
        // 并把 mTasks 覆盖掉 —— 表现就是「开关点两次才生效」「保存后看不到新任务」。
        mTasks = tasks;
        updateTaskSummary(tasks);
        if (afterOk != null) {
            afterOk.run();
        }
        final int seq = mWriteSeq.incrementAndGet();
        Intent broadcast = new Intent(ClockSecondsConfig.ACTION_SET_TASKS)
                .putExtra(ClockSecondsConfig.EXTRA_TASKS, json)
                .setPackage(ClockSecondsConfig.SYSTEM_UI_PACKAGE);
        try {
            Settings.Secure.putString(getContentResolver(), ClockSecondsConfig.TASKS_KEY, json);
            // 直写成功也广播一次，让 SystemUI 里的模块立刻重算（不靠轮询）。
            try {
                sendBroadcast(broadcast);
            } catch (Throwable ignored2) {
                // 广播失败不影响直写结果
            }
            return;
        } catch (SecurityException ignored) {
            // 无 WRITE_SECURE_SETTINGS：走广播路径
        }
        try {
            sendBroadcast(broadcast);
        } catch (Throwable t) {
            toastWriteFailed();
            return;
        }
        verifyWriteString(ClockSecondsConfig.TASKS_KEY, json, 0, seq, ok -> {
            if (!ok && mWriteSeq.get() == seq) {
                // 写盘真失败：回滚成 Secure 里的真实状态，别让界面显示假成功
                mTasks = ClockTask.parse(ClockSecondsConfig.getTasksJson(getContentResolver()));
                updateTaskSummary(mTasks);
                if (afterOk != null) {
                    afterOk.run();
                }
                toastWriteFailed();
            }
        });
    }

    private void verifyWriteString(final String key, final String expected, final int attempt, final int seq,
                                   final java.util.function.Consumer<Boolean> onResult) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (mWriteSeq.get() != seq) {
            return;
        }
        String actual = null;
        try {
            actual = Settings.Secure.getString(getContentResolver(), key);
        } catch (Throwable ignored) {
            // 读取失败按未生效处理
        }
        if (expected.equals(actual)) {
            onResult.accept(true);
            return;
        }
        if (attempt >= 8) {
            onResult.accept(false);
            return;
        }
        final Runnable poll = () -> verifyWriteString(key, expected, attempt + 1, seq, onResult);
        mPendingWritePolls.add(poll);
        new Handler(Looper.getMainLooper()).postDelayed(poll, 250);
    }

    // ==================================================================
    // 自定义任务
    // ==================================================================

    /**
     * 预设色点：老老实实一颗圆（选中时套一圈强调色描边，没有任何数字角标）。
     * 点一下立即生效（无「应用」按钮），与其余调色入口行为一致。
     */
    /**
     * 色板里的第 10 颗：「跟随系统」。原来是一整行胶囊按钮，太占位置；改成和其他预设一样大的
     * 一颗圆（圆环 + 一条斜线表示「不指定颜色」），混在第二排末尾，语义就是「色板里的一种选择」。
     */
    private View makeFollowDot() {
        final int size = dp(30);
        View dot = new View(this) {
            @Override
            protected void onMeasure(int wSpec, int hSpec) {
                setMeasuredDimension(size, size);
            }
        };
        dot.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        final boolean followSel = selColor() == ClockSecondsConfig.DIGIT_COLOR_FOLLOW;
        dot.setBackground(new FollowSwatchDrawable(mCfgHourColorOn, followSel));
        dot.setOnClickListener(v -> applyColor(selTarget(), ClockSecondsConfig.DIGIT_COLOR_FOLLOW));
        dot.setContentDescription(getString(R.string.settings_digit_follow));
        dot.setSelected(followSel);
        dot.setClickable(true);
        return dot;
    }

    /** 「跟随系统」色点的绘制：灰色圆环 + 斜线，选中时外面加一圈主题色环（与其他预设一致）。 */
    private class FollowSwatchDrawable extends android.graphics.drawable.Drawable {
        private final boolean enabled;
        private final boolean selected;
        private final android.graphics.Paint ring = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint slash = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint selRing = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

        FollowSwatchDrawable(boolean enabled, boolean selected) {
            this.enabled = enabled;
            this.selected = selected;
            final int c = enabled ? text2() : blendColor(text2(), night ? DARK_CARD : LIGHT_CARD, 0.6f);
            ring.setStyle(android.graphics.Paint.Style.STROKE);
            ring.setStrokeWidth(dp(2));
            ring.setColor(c);
            slash.setStyle(android.graphics.Paint.Style.STROKE);
            slash.setStrokeWidth(dp(2));
            slash.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            slash.setColor(c);
            selRing.setStyle(android.graphics.Paint.Style.STROKE);
            selRing.setStrokeWidth(dp(3));
            selRing.setColor(accent());
        }

        @Override
        public void draw(android.graphics.Canvas canvas) {
            final int w = getBounds().width();
            final int h = getBounds().height();
            if (w <= 0 || h <= 0) {
                return;
            }
            final float cx = w / 2f;
            final float cy = h / 2f;
            final float inset = selected ? dp(4) : dp(2);
            final float r = Math.min(w, h) / 2f - inset;
            canvas.drawCircle(cx, cy, r, ring);
            final float d = r * 0.62f;
            canvas.drawLine(cx - d, cy + d, cx + d, cy - d, slash);
            if (selected) {
                canvas.drawCircle(cx, cy, r + dp(2), selRing);
            }
        }

        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(android.graphics.ColorFilter cf) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    private View makePresetDot(int color) {
        // 预设横向铺满整张卡片：每颗用 weight 均分宽度，高度取「测量到的宽度」做成正方形，
        // 这样圆的大小自动跟着卡片宽度伸缩，10 颗正好排满一行。
        final int size = dp(30);
        View dot = new View(this) {
            @Override
            protected void onMeasure(int wSpec, int hSpec) {
                setMeasuredDimension(size, size);
            }
        };
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        dot.setLayoutParams(lp);
        // onLayout 手动排布，这里不需要 weight/margin。
        dot.setBackground(swatchDrawable(color, color == selColor()));
        dot.setOnClickListener(v -> applyColor(selTarget(), color));
        // 无障碍：色块是纯色 View，读屏读不出内容 → 补 contentDescription（色号）；
        // setSelected 让 TalkBack 自动播报“已选中”；setClickable 让它被识别为可操作项。
        dot.setContentDescription(swatchDesc(color));
        dot.setSelected(color == selColor());
        dot.setClickable(true);
        return dot;
    }

    /** 颜色转 "#RRGGBB"（用于色块朗读描述与色号显示）。 */
    private static String hexOf(int color) {
        return String.format(Locale.US, "#%06X", color & 0xFFFFFF);
    }

    /** 色块的无障碍朗读描述：本地化颜色名 + 色号（如「红色 #F44336」）。 */
    private String swatchDesc(int color) {
        final String name = colorNameOf(color);
        final String hex = hexOf(color);
        return name.isEmpty() ? hex : name + " " + hex;
    }

    /** 小时颜色的本地化名称（用于 TalkBack 朗读）；未知色返回空串。 */
    private String colorNameOf(int color) {
        final int res;
        switch (color) {
            case 0xFFF44336: res = R.string.swatch_red; break;
            case 0xFFFF9800: res = R.string.swatch_orange; break;
            case 0xFFD4A017: res = R.string.swatch_amber; break;
            case 0xFF4CAF50: res = R.string.swatch_green; break;
            case 0xFF00BCD4: res = R.string.swatch_cyan; break;
            case 0xFF2196F3: res = R.string.swatch_blue; break;
            case 0xFF9C27B0: res = R.string.swatch_purple; break;
            case 0xFFE91E63: res = R.string.swatch_pink; break;
            case 0xFF795548: res = R.string.swatch_brown; break;
            case 0xFFFFFFFF: res = R.string.swatch_white; break;
            case 0xFF9E9E9E: res = R.string.swatch_grey; break;
            default: return "";
        }
        return getString(res);
    }

    private GradientDrawable swatchDrawable(int color, boolean selected) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        if (selected) {
            d.setStroke(dp(3), accent());
        }
        // 非选中不再描边（旧版 dp(1) 细描边在抗锯齿下会让圆看着像被切了角）。
        
        return d;
    }

        /** 禁用态色块色：向卡片底色混合成「不透明淡彩」（替代原来的 view alpha 半透明）。 */
    private int swatchColor(int color, boolean enabled) {
        if (enabled) return color;
        return blendColor(color, night ? DARK_CARD : LIGHT_CARD, 0.68f);
    }

    private static int blendColor(int a, int b, float t) {
        final int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        final int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        final int r = Math.round(ar + (br - ar) * t);
        final int g = Math.round(ag + (bg - ag) * t);
        final int bl = Math.round(ab + (bb - ab) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

        private CharSequence makeGestureItem(int titleRes, String hint) {
        String title = getString(titleRes);
        SpannableStringBuilder sb = new SpannableStringBuilder(title);
        sb.append("\n");
        int start = sb.length();
        sb.append(hint);
        int end = sb.length();
        sb.setSpan(new AbsoluteSizeSpan(11, true), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new ForegroundColorSpan(text3()), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    private void showGestureDialog(TextView gestureValue) {
        final int current = ClockSecondsConfig.getGesture(getContentResolver());
        final String hint = getString(R.string.settings_gesture_hint);
        // 列表只有两项：index 0 = 单击，1 = 双击。
        final int checkedIndex = current == ClockSecondsConfig.GESTURE_DOUBLE_TAP ? 1 : 0;
        new AlertDialog.Builder(this)
                .setTitle(R.string.settings_gesture_title)
                .setSingleChoiceItems(new CharSequence[]{
                        makeGestureItem(R.string.settings_gesture_click, hint),
                        makeGestureItem(R.string.settings_gesture_double_tap, hint)},
                        checkedIndex,
                        (dialog, which) -> {
                            dialog.dismiss();
                            // 列表只有两项：0 = 单击，1 = 双击。
                            final int gesture = which == 1
                                    ? ClockSecondsConfig.GESTURE_DOUBLE_TAP
                                    : ClockSecondsConfig.GESTURE_CLICK;
                            Intent intent = new Intent(ClockSecondsConfig.ACTION_SET_GESTURE)
                                    .putExtra(ClockSecondsConfig.EXTRA_GESTURE, gesture);
                            applyConfig(ClockSecondsConfig.TOGGLE_GESTURE_KEY, gesture, intent,
                                    ok -> {
                                        if (ok) {
                                            int nameRes = gestureNameRes(gesture);
                                            gestureValue.setText(nameRes);
                                            Toast.makeText(this, getString(
                                                    R.string.settings_gesture_applied,
                                                    getString(nameRes)),
                                                    Toast.LENGTH_LONG).show();
                                        } else {
                                            toastWriteFailed();
                                        }
                                    });
                        })
                .show();
    }

    private int gestureNameRes(int gesture) {
        switch (gesture) {
            case ClockSecondsConfig.GESTURE_DOUBLE_TAP:
                return R.string.settings_gesture_double_tap;
            default:
                return R.string.settings_gesture_click;
        }
    }

    // ==================================================================
    // 视图工具
    // ==================================================================

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(24));
        bg.setColor(night ? DARK_CARD : LIGHT_CARD);
        card.setBackground(bg);
        card.setElevation(dp(3));
        card.setClipToOutline(true);   // 裁剪到圆角轮廓，防止按压高光(前景)溢出到卡片圆角外
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);
        mPressTilt.register(card, accent());
        return card;
    }

    /** 同 {@link #card()}，但**不**注册按压倾斜效果（卡片背景按压无反馈，只让内部按钮自带按压）。 */
    private LinearLayout cardNoPress() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(24));
        bg.setColor(night ? DARK_CARD : LIGHT_CARD);
        card.setBackground(bg);
        card.setElevation(dp(3));
        card.setClipToOutline(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);
        return card;
    }

    private LinearLayout statCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(20));
        bg.setColor(night ? DARK_CARD : LIGHT_CARD);
        card.setBackground(bg);
        card.setElevation(dp(2));
        card.setClickable(true);
        card.setClipToOutline(true);   // 裁剪到圆角轮廓，防止按压高光溢出圆角
        mPressTilt.register(card, accent());
        return card;
    }

    private TextView statLabel(int textRes) {
        TextView t = new TextView(this);
        t.setText(textRes);
        t.setTextSize(11f);
        t.setTextColor(text2());
        // 宽度跟随卡片：长译文在卡内换行（最多三行）+ 省略号，不会把卡片撑宽。
        t.setMaxLines(3);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return t;
    }

    private View divider() {
        WavyLineView v = new WavyLineView(this);
        v.setLineColor(WAVE_COLOR);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3));
        v.setLayoutParams(lp);
        return v;
    }

    /** 可点击行：标题 + 可选副标题 + 右侧箭头。 */
    private LinearLayout linkRow(int titleRes, Integer subtitleRes, View.OnClickListener l) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(13), 0, dp(13));
        row.setClickable(true);
        row.setFocusable(true);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView t = new TextView(this);
        t.setText(titleRes);
        t.setTextSize(14f);
        t.setTextColor(text());
        texts.addView(t);
        if (subtitleRes != null) {
            TextView s = new TextView(this);
            s.setText(subtitleRes);
            s.setTextSize(11f);
            s.setTextColor(text2());
            s.setPadding(0, dp(3), 0, 0);
            texts.addView(s);
        }
        row.addView(texts);

        TextView arrow = new TextView(this);
        arrow.setText("›");
        arrow.setTextSize(18f);
        arrow.setTextColor(text3());
        row.addView(arrow);
        row.setOnClickListener(l);
        return row;
    }

    /** 只读行：标题 + 可选右侧值。 */
    private LinearLayout valueRow(CharSequence title, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(13), 0, dp(13));

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(14f);
        t.setTextColor(text());
        t.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(t);

        if (value != null) {
            TextView v = new TextView(this);
            v.setText(value);
            v.setTextSize(13f);
            v.setTextColor(text2());
            row.addView(v);
        }
        return row;
    }

    private void styleSwitch(Switch sw) {
        int[][] states = new int[][]{
                new int[]{android.R.attr.state_checked},
                new int[]{},
        };
        sw.setThumbTintList(new ColorStateList(states,
                new int[]{accent(), night ? 0xFF6A6187 : 0xFFD9D3E8}));
        sw.setTrackTintList(new ColorStateList(states,
                new int[]{withAlpha(accent(), 0x66), night ? 0xFF3A3352 : 0xFFE4DFF0}));
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    private int accent() {
        return night ? ACCENT_DARK : ACCENT_LIGHT;
    }

    private int text() {
        return night ? DARK_TEXT : LIGHT_TEXT;
    }

    private int text2() {
        return night ? DARK_TEXT_2 : LIGHT_TEXT_2;
    }

    private int text3() {
        return night ? DARK_TEXT_3 : LIGHT_TEXT_3;
    }

    // ==================================================================
    // 更新检查
    // ==================================================================

    private UpdateChecker.Handle mUpdateCheckHandle;

    private void maybeAutoCheckUpdate() {
        if (prefs().getBoolean(KEY_AUTO_UPDATE, true)) {
            runUpdateCheck(false);
        }
    }

    private void runUpdateCheck(final boolean manual) {
        if (manual) {
            Toast.makeText(this, R.string.update_checking, Toast.LENGTH_SHORT).show();
        }
        mUpdateCheckHandle = UpdateChecker.check(this, (remoteVersion, failed) -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (failed) {
                if (manual) {
                    Toast.makeText(this, R.string.update_failed, Toast.LENGTH_LONG).show();
                }
                return;
            }
            if (remoteVersion != null
                    && UpdateChecker.compareVersions(remoteVersion,
                    BuildConfig.VERSION_NAME) > 0) {
                showUpdateDialog(remoteVersion);
            } else if (manual) {
                Toast.makeText(this, R.string.update_latest, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showUpdateDialog(String remoteVersion) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.update_dialog_title)
                .setMessage(getString(R.string.update_dialog_msg,
                        remoteVersion, BuildConfig.VERSION_NAME))
                .setPositiveButton(R.string.update_go, (d, w) -> openUrl(RELEASES_URL))
                .setNegativeButton(R.string.update_later, null)
                .show();
    }

    private void showLicensesDialog() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.settings_about_licenses)
                .setMessage(R.string.licenses_text)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    /**
     * legacy 包且检测到本机 LSPosed/libxposed API ≥ 102 时，每装一次（含同版本覆盖安装）弹一次提示：
     * 本机支持 API 102，可换用 API 102 版本模块，点「前往 GitHub」跳转下载页。
     * 记账用本次安装的 lastUpdateTime：同一次安装内只弹一次，重装/升级后 lastUpdateTime 变化会再弹一次；
     * 检测不到（键缺失 / &lt; 102）绝不打扰。
     */
    private void maybeShowApi102Notice() {
        if (!"legacy".equals(BuildConfig.FLAVOR)) {
            return;
        }
        if (ClockSecondsConfig.getLsposedApiLevel(getContentResolver()) < 102) {
            return;
        }
        long installTime = 0L;
        try {
            installTime = getPackageManager()
                    .getPackageInfo(getPackageName(), 0).lastUpdateTime;
        } catch (Exception ignored) {
            // 取不到安装时间就退回按 versionCode 记账，宁可少弹一次也不重复打扰。
            installTime = BuildConfig.VERSION_CODE;
        }
        SharedPreferences sp = prefs();
        // 历史版本把该键写成 int，直接 getLong 会抛 ClassCastException，这里按 Number 统一取值。
        Object seen = sp.getAll().get(PREF_SEEN_API102_INSTALL);
        long seenAt = seen instanceof Number ? ((Number) seen).longValue() : -1L;
        if (seenAt == installTime) {
            return;
        }
        sp.edit().putLong(PREF_SEEN_API102_INSTALL, installTime).apply();
        new AlertDialog.Builder(this)
                .setTitle(R.string.settings_api102_notice_title)
                .setMessage(R.string.settings_api102_notice_msg)
                .setPositiveButton(R.string.settings_api102_notice_open,
                        (d, w) -> openUrl(REPO_URL + "/releases"))
                .setNegativeButton(R.string.update_later, null)
                .show();
    }

    /** 首次启动弹出操作说明（看过即不再弹）。 */
    private void maybeShowIntro() {
        SharedPreferences sp = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        if (sp.getBoolean(PREF_SEEN_INTRO, false)) {
            return;
        }
        sp.edit().putBoolean(PREF_SEEN_INTRO, true).apply();
        showGuideDialog();
    }

    /** 操作说明对话框（首次安装引导与「关于」里的「操作说明」入口共用）。 */
    private void showGuideDialog() {
        ScrollView scroll = new ScrollView(this);
        scroll.setPadding(dp(22), dp(10), dp(22), dp(6));
        TextView msg = new TextView(this);
        msg.setText(R.string.settings_intro_msg);
        msg.setTextSize(14f);
        msg.setLineSpacing(dp(6), 1f);
        msg.setTextColor(text2());
        scroll.addView(msg);
        new AlertDialog.Builder(this)
                .setTitle(R.string.settings_intro_title)
                .setView(scroll)
                .setPositiveButton(R.string.settings_intro_ok, null)
                .show();
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, url, Toast.LENGTH_LONG).show();
        }
    }

    private SharedPreferences prefs() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
    }

    // ==================================================================
    // 配置写入（无权限时由 SystemUI 代写）
    // ==================================================================

    private void applyConfig(final String key, final int value, final Intent broadcast,
                             final java.util.function.Consumer<Boolean> onResult) {
        // 序列号守卫：只有最新操作的结果会回调，旧操作被新操作取代时静默（避免误报失败）。
        final int seq = mWriteSeq.incrementAndGet();
        final java.util.function.Consumer<Boolean> guarded = ok -> {
            if (mWriteSeq.get() == seq) {
                onResult.accept(ok);
            }
        };
        try {
            Settings.Secure.putInt(getContentResolver(), key, value);
            guarded.accept(true);
            // 双保险：即便直写成功，也广播一次让 SystemUI 模块即时感知。
            // 否则模块只靠「广播」更新内存态，而 App 有 WRITE_SECURE_SETTINGS 时直写不广播 → 状态漂移。
            try {
                broadcast.setPackage(ClockSecondsConfig.SYSTEM_UI_PACKAGE);
                sendBroadcast(broadcast);
            } catch (Throwable ignored2) {
                // 广播失败不影响直写结果
            }
            return;
        } catch (SecurityException ignored) {
            // 无 WRITE_SECURE_SETTINGS：走广播路径
        }
        try {
            broadcast.setPackage(ClockSecondsConfig.SYSTEM_UI_PACKAGE);
            sendBroadcast(broadcast);
        } catch (Throwable t) {
            guarded.accept(false);
            return;
        }
        verifyWrite(key, value, 0, guarded);
    }

    private void verifyWrite(final String key, final int value, final int attempt,
                             final java.util.function.Consumer<Boolean> onResult) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        int actual = Integer.MIN_VALUE;
        try {
            actual = Settings.Secure.getInt(getContentResolver(), key, Integer.MIN_VALUE);
        } catch (Throwable ignored) {
            // 读取失败按未生效处理
        }
        if (actual == value) {
            onResult.accept(true);
            return;
        }
        if (attempt >= 8) {
            onResult.accept(false);
            return;
        }
        final Runnable poll = () -> verifyWrite(key, value, attempt + 1, onResult);
        mPendingWritePolls.add(poll);
        new Handler(Looper.getMainLooper()).postDelayed(poll, 250);
    }

    /**
     * 「_light 副键」写入：与 {@link #applyConfig} 同一套「直写优先 + 广播回落 + 轮询确认」，
     * 但副键是 String 键（null = 清除，回落常规键），直写用 putString/getString。
     * 直写失败（App 无 WRITE_SECURE_SETTINGS 时 putString 抛 SecurityException）不能让页面崩溃。
     */
    private void applyLightConfig(final String key, final Integer value, final Intent broadcast,
                                  final java.util.function.Consumer<Boolean> onResult) {
        final int seq = mWriteSeq.incrementAndGet();
        final java.util.function.Consumer<Boolean> guarded = ok -> {
            if (mWriteSeq.get() == seq) {
                onResult.accept(ok);
            }
        };
        try {
            if (value == null) {
                Settings.Secure.putString(getContentResolver(), key, null);
            } else {
                Settings.Secure.putString(getContentResolver(), key, String.valueOf(value));
            }
            guarded.accept(true);
            // 双保险：直写成功也广播一次，让 SystemUI 立即重读缓存生效。
            try {
                broadcast.setPackage(ClockSecondsConfig.SYSTEM_UI_PACKAGE);
                sendBroadcast(broadcast);
            } catch (Throwable ignored2) {
                // 广播失败不影响直写结果
            }
            return;
        } catch (SecurityException ignored) {
            // 无 WRITE_SECURE_SETTINGS：走广播路径（SystemUI 代写）
        } catch (Throwable ignored) {
            // 其他写失败同样回落广播
        }
        try {
            broadcast.setPackage(ClockSecondsConfig.SYSTEM_UI_PACKAGE);
            sendBroadcast(broadcast);
        } catch (Throwable t) {
            guarded.accept(false);
            return;
        }
        verifyLightWrite(key, value, 0, guarded);
    }

    /** 轮询确认「_light 副键」是否已被 SystemUI 代写成功（null = 期望键不存在）。 */
    private void verifyLightWrite(final String key, final Integer value, final int attempt,
                                  final java.util.function.Consumer<Boolean> onResult) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        String actual = null;
        try {
            actual = Settings.Secure.getString(getContentResolver(), key);
        } catch (Throwable ignored) {
            // 读取失败按未生效处理
        }
        boolean match = value == null ? actual == null
                : actual != null && actual.equals(String.valueOf(value));
        if (match) {
            onResult.accept(true);
            return;
        }
        if (attempt >= 8) {
            onResult.accept(false);
            return;
        }
        final Runnable poll = () -> verifyLightWrite(key, value, attempt + 1, onResult);
        mPendingWritePolls.add(poll);
        new Handler(Looper.getMainLooper()).postDelayed(poll, 250);
    }

    private void toastWriteFailed() {
        Toast.makeText(this, R.string.settings_write_failed, Toast.LENGTH_LONG).show();
    }

    /** M14：撤销并清空仍在排队的写入确认轮询。 */
    private void cancelPendingWritePolls() {
        for (Runnable poll : mPendingWritePolls) {
            new Handler(Looper.getMainLooper()).removeCallbacks(poll);
        }
        mPendingWritePolls.clear();
    }

    private int dp(int value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }
}