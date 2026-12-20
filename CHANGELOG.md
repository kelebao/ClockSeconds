# 更新日志（Changelog）

## [vc811] 1.8.17

### 新增
- 时间前后缀新增「显秒关闭时隐藏内容页」开关，默认关闭；打开后，当状态栏显秒关闭时，时间旁边的前后缀内容页同步隐藏。
- 新项目规则启动包、工程速查、规范检查脚本、清理脚本与全项目审计模式已沉淀到仓库/本地交付物。

### 修复
- 选择年月日显示在状态栏时间旁边后，关闭时间前后缀总开关会残留大片空白：年月测宽桥现在受总开关和新隐藏开关双重门控，隐藏时不再撑宽时钟；关闭开关后主动 requestLayout 重新测量。真机验证时钟宽度由 291px 回落至 227px（正常防抖动 minWidth）。

### 工程
- 新增 `StackedDateWidthGate` 纯函数门控与单测；i18n、四包构建、check_specs、check_i18n、release isolation 均通过。

## [vc810] 1.8.16

### 诊断（仅诊断包）
- 听音乐灵动岛出现后状态栏时间消失：新增 debug-only `SIC-CLOCK-VIS` 探针，hook `View.setVisibility`，只记录 `StatClock` 及其祖先的变化（旧/新可见性、alpha、坐标、父链、文本、线程、调用栈）。
- 诊断 JSON 新增 `clockVisibilityCheck`：当前缓存时钟/候选/祖先链可见性 + 最近可见性变化事件与 verdict，用于判断是系统隐藏、模块误操作还是父布局遮挡。
- 新增 `SIC-CLOCK-HIDDEN` 探针，hook `HiddenIconDispatcherImpl.setHiddenIconAreas/setHiddenStatusBarIcon` 与 `StatClock.onHiddenChanged`，输出 hidden Rect、时钟屏幕矩形、是否相交和调用栈；诊断 JSON 增加 `hiddenAreaCheck`。
- 直接 hook `StatClock.setVisibility`（重写方法，基类 `View.setVisibility` 捕不到），记录旧/新可见性与调用栈。
- 诊断版试验宽度避让：`onHiddenChanged` 检测到胶囊 hiddenRect 与时钟相交时，按 `hiddenRect.left - 8dp` 临时压缩 `StatClock` 横向比例，区域清空后恢复原 `textScaleX`，并延迟强制重建一次前后缀 Span，避免时钟变窄期间生成的小字号残留；每个灵动岛周期只压缩一次，并按灵动岛真实可见性轮询，岛消失后即使隐藏区残留成宽度 0 的空矩形也主动恢复；新增 `SIC-CLOCK-FIT` 与 `fitCheck` 诊断，仅在 debug 包运行。
- 已抓到现场：灵动岛胶囊隐藏区 `[430,0][810,139]`（宽380），时钟 `[60,22][454,126]`，重叠24px，随后 `StatClock.setVisibility(4)`；调用栈为 `CapsulePluginContainerController.notifyHomeRect ← ChangeListenerManager.notifyPlaceHolderWidth`。时钟缩窄到 `[59,25][309,129]` 后同一隐藏区 `overlap=false`，时钟恢复可见。
- 该探针受 `BuildConfig.ENABLE_DIAGNOSTICS` 保护，正式 release 包不包含，行为不变；本次只做诊断，不改正式版行为。

## [vc809] 1.8.15

### 修复
- 横屏转竖屏后状态栏系统图标先变纯色、数秒后才恢复渐变：方向切换时 `sStatusIconOrientation` 的更新只在 `!panelMode` 分支执行，`STATUS_ICON_PENDING` 从不随旋转清理；旧方向 View 混入新 `STATUS_ICON_VIEWS`（实测 captured 25→47），并把 row band 从正常 504 拉到 574。
- 旋转后 view 绝对坐标从横屏 x2173→2677 变为竖屏 x666→1170，两段宽度都为 504；但旧 sample 在 2 秒窗口内未过期，union 取 min(666)…max(2677)=2011。渐变按 2011 宽采样后右侧图标局部全是同一绿色，直到旧 sample 过期才恢复（实测纯色窗约 1.2–2.1 秒，色相跨度仅 9°）。
- 现在 apply 入口无条件检测 orientation：变化时清空 row sample、清空 PENDING、强制重绘，并禁止新方向首次采样使用旧方向 band/坐标作为种子；实测旋转后首个 row band 直接为 504，1.3 秒时色相跨度已是完整 162°。
- 注册 `Intent.ACTION_CONFIGURATION_CHANGED`，旋转/配置变化后按 0/150/400/800/1500/2500ms 多次主动重算，不再只等 1 秒 ticker 逐次追。
- statusIconCheck 新增 orientation / pendingCount / rowSampleCount / rowOrientation，便于远程确认切换后的状态。

## [vc808] 1.8.14

### 修复
- 横屏控制中心的磁贴内容（如“蓝牙”“手电筒”“计算器”“NFC”等文字，以及磁贴图标）被状态图标渐变上色：这些文字属于 `label_group`/`tile_label`，但横屏布局把它们放在顶部 300px 内，`handleStatusIconDraw` 的“小型顶部 TextView”几何兜底把它们误认成状态图标。
- 修复：识别整个控制中心磁贴内容的 `qs_tile_container` / `qs_fix_tile_container` / `qs_view_pager` / `separate_hl_tile` / `label_group` / `tile_label` 祖先，在 `isPlausibleStatusIconShape`、`statusIconList` 和绘制入口统一排除；诊断新增 `statusIconCheck.qsTileCheck`，列出磁贴文字并标记 `isQsControlCenterTileView=true`、`tinted=false`。

## [vc807] 1.8.13

### 修复
- 横屏 Heads-up 弹窗偶尔被上色：ColorOS 16 使用 `HeadsUpContainerWindow` / `HeadsUpLayout` / `NotificationCompactHeadsUpTemplateViewWrapper`，旧判定只认 `headsupnotification` / `headsupwindow` / `heads_up_notification`；现补充这些新容器名并将 `isInsideNotificationRow` 作为兜底。
- 修复 Heads-up 负缓存过期：通知 View 会复用，先前未挂载或位于旧父容器/旧 root 时缓存的 false 不再永久生效，父容器或 root 变化会重新判定。
- `headsUpCheck` 每项新增 `headsUpReason`（`headsup-container-window` / `compact-headsup-template` / `notification-row` 等），便于远程确认弹窗判定命中了哪条路径。

## [vc806] 1.8.12

### 修复
- 电池文字识别从“任意 2–5 位数字 + %”收紧到状态栏电池区：通知行/Heads-up 排除；AOD、锁屏电池容器保留；顶部状态栏内还要求父链属于 battery/charge 或状态栏图标区。避免图标颜色开启时误伤通知里的 “100%”。

### 工程
- 新增 LunarText 作为月/日名称唯一数据源；LunarMarkText、HolidayCalendar、WeatherClockWidgetProvider 共用，保留“冬月/腊月”和“十一月/十二月”两种既有显示。
- 新增 LunarTextTest 覆盖三种月份风格与日期边界。

## [vc805] 1.8.11

### 修复
- 系统图标颜色开关未开时电池百分比数字被强制白色：TextView.onDraw 的 isBatteryTextLike 分支没有受 sStatusIconGradientOn 门控，batteryPercentShader 返回 null 后仍执行 setTextColor(0xFFFFFFFF) 并 setBackgroundColor(TRANSPARENT)。现在整块仅开关打开时运行；开关关闭恢复原文字色/原背景。
- statusIconCheck 新增 batteryTextCheck：输出电池文字的 textColor / isWhite / forcedWhiteByModule / backgroundChangedByModule 与 switch，可直接判定 off-battery-text-forced。

## [vc804] 1.8.10

### 修复
- 关闭通知栏时钟开关后 QS 颜色要过很久才消失：disableQsClocks 只清已被上一次关闭清空的 QS_CLOCKS，隐藏的 OplusQSClock 仍由 QS_CONFIGURED/候选池持有，颜色 span 被漏清；现合并 QS_CLOCKS + QS_CONFIGURED + 候选池(isQsClock) + QS_TIME_PROBES 全部 stopTicker/restore。restoreQsClockText 在纯文本已等于系统原样时也 stripColorSpans 并 invalidate，不依赖下一次重绘。

## [vc803] 1.8.09

### 修复
- 进程重启后 reloadDigitColors 读回 hourColor=false 时同步 stripKnownClockColors()，避免默认 true 期间给 QS 上色的旧 span 残留。

## [vc802] 1.8.08

### 修复
- 关色广播时除可见 QS 外，同步 strip 所有 QS_CLOCKS（含 shown=false 隐藏实例）的旧 ForegroundColorSpan/GradientTextSpan，修掉隐藏面板时钟残留颜色。

## [vc801] 1.8.07

### 修复
- 关闭数字颜色后，通知栏时钟仍保留旧 FCS/Gradient span：小时颜色关时 applyRedToBaseText 直接返回，未清旧颜色；现在会 stripColorSpans 并在下次展开时恢复系统色。
- 通知栏时钟开关仍只控制 QS 是否跟随状态栏，不改变状态栏显秒总开关。

## [vc800] 1.8.06

### 修复
- 年月日前后缀不显示：L10 的自定义文案清洗会过滤数字，误把日期模式的占位符 "0" 清成空串；现在仅自定义文案走该清洗，日期占位符保留。

## [vc799] 1.8.05

### 修复
- 彻底回退内容页签改槽位：点击时段/周几/年月日/农历/自定义只更新内容选择，前/后缀槽位必须由“时间前面/时间后面”按钮显式设置。
- 空槽位时摘要行提示需要点“时间前面/时间后面”。
- 保留幽灵时段清理和 12 小时制不自动显示上午/下午。

## [vc798] 1.8.04

### 修复
- 回退 vc797：内容页签只选择内容，不再自动写入前/后缀槽位；是否显示由“时间前面/时间后面”按钮决定。
- 前后/后缀都未放置时，摘要行显示提示，说明需要点“时间前面/时间后面”。
- 保留 vc796 的旧时段幽灵值清理与 12 小时制不自动显示上午/下午。

## [vc797] 1.8.03

### 修复
- 时间前后缀：当前后/后缀槽位都为空时，点击“时段/周几/年月日/农历/自定义”内容页签会自动分配到当前位置槽位并立即显示。
- 保留 vc796 的幽灵时段清理与切换内容同步槽位行为。

## [vc796] 1.8.02

### 修复
- 时间前后缀默认值：未选择内容时不再默认显示“时段”后缀；旧迁移遗留的 suffix=时段 在模块加载和设置页打开时自动清理。
- 切换内容（周几/年月日/农历/自定义）时同步已启用的前后缀槽位，不再被旧时段值污染。
- 12 小时制实时预览与悬浮窗不再自动带出系统 hms 的上午/下午；时段文案只由“时段”前后缀选项控制。

## [vc795] 1.8.01

### 修复
- 悬浮时间（长按浮窗）在系统 12 小时制下仍固定 HH:mm:ss：改用系统 is24HourFormat + locale 的 Hms/hms 模式，与设置页实时预览一致。

## [vc794] 1.8.00

### 修复与清理
- L1–L4 运行时：诊断事件正式包不构造、mark 字号每轮只记一次、时钟信息有上限、skip reason 与计数仅诊断包写入。
- L5–L9 设置页：返回/帮助触控区补 48dp、预览空白点不选位、CheckBox 免倾斜、首次展开提示、默认预设/英文文案、诊断刷新回调去重、预设使用中徽章检查开关。
- L10–L13 时钟：自定义文案按 code point 截断并过滤冒号/数字；统一不可见填充字符；删除死代码；readMarkSlot 非法值回落 fallback。
- L14–L16 文档：README 源码计数/JDK 口径、UpdateChecker 过时注释、build.gradle 乱码、gitignore 交付目录说明。
- 新增手动测试清单 docs/手动测试清单-vc794-1.8.00.md。

## [vc793] 1.7.99

### 修复
- M1–M7 运行时：状态图标快照诊断门控、候选弱引用清理、QS 双 ticker 去重、解锁补写单任务化、alpha hook 写重入保护、像素统计限流、状态图标 ticker 互动判断。
- M8–M15 设置页：autoTick 停止/清理、渐变页签回滚、预设分组取色、旧方向胶囊、值摘要槽位、硬编码中文、延迟回调、状态胶囊一致。
- M16–M23 时钟：周日误判、渐变/单色语义、日期前缀测宽、前置日期保留、主题原色刷新、裸 icons、通知栏头角色、缓存失效。
- M24–M33 发布/文档：独立版本门禁、applicationId 校验、README/规范纠错、create_release 幂等、vc790 说明、i18n 检查、工具单测、工具链固定、文档去绝对路径。

## [vc792] 1.7.98

### 修复
- MH1/MH2：通知栏时钟、状态栏图标、时间加粗、悬浮窗四个开关写入失败时回滚 UI；回滚时屏蔽 Switch 回调，避免回滚再次触发写入/循环。
- MH3：首页/高级页预览钟与网络时间行跟随系统 12/24 小时制和 locale，不再固定 HH:mm:ss。
- MH4：watchdog 自愈改为单次跳过测量补宽，写完恢复，不再永久关闭补宽 hook。
- MH5：12 小时制 3:43 PM / 3:43:20 PM、PM 与周几混排、NBSP/NNBSP 文本可正常解析，并补单测。

## [vc791] 1.7.97

### 修复
- H1–H4 运行时热路径：电池判色诊断、QS 颜色快照、充电诊断、全局触摸 JSON 全部收进正式包诊断门控；触摸按事件去重，手势设置每次按下只读一次。
- H5 预设应用：暗色/渐变预设现在真正启用对应颜色开关并用 Secure 回读确认，启动失败明确提示不再假成功。
- H6 日期模式自产文本（日期占位 0 / 右贴 U+E000 / 尾部 U+200B）解析失败时回退 BASE_TEXT，状态栏角色与 live 守卫不再失效。
- H7 时间后的日期占位/自定义数字不再被算进分钟/秒槽位，slotOfChar 支持时间区间重载。

### 构建与门禁
- H8–H10：versionName 纯数字点分断言、dist 四包文件名/数量/SHA256SUMS 校验、release 隔离（诊断标记 0）与 isShrinkResources 门禁。
- H11：.gitignore 覆盖 /.tmp*/、/.tmp-*、/dist/、*.log，未跟踪路径从 5,880 降到 16。

## [vc790] 1.7.96

### 优化
- 事件文件与灵动岛快照改为诊断包专用，正式包不再落盘/重采样；内存环形缓冲保留。
- 状态图标 ticker 重读 Secure 后确认开关关闭立即停止，不再空转重试 6 次。

## [vc789] 1.7.95

### 诊断
- 正式包不再在亮屏/解锁/息屏时做电池视图采样；诊断包保留采样能力，诊断请求仍可抓电池现场。
- 三个电池诊断字段补 scope，修正“取样并应用”的过时注释，避免状态图标行与全窗口电池快照被误读为同一范围。

## [vc788] 1.7.94

### 修复
- 修正 vc787 免倾斜判断：只有触点落在前后缀按钮自身范围时才跳过整卡倾斜，卡片空白处和其它卡片倾斜效果保留。

## [vc787] 1.7.93

### 修复
- 时间前后缀的所有内容页签与位置按钮不再触发整卡按压倾斜，保留各自选中反馈。
- 修复“年月日放时间前缀时，单色模式下时十槽位被日期占位数字抢走、改不了颜色”的问题。

## [vc780] 1.7.92

### 新增
- 时间前后缀新增「农历」内容模式，显示中文农历月日（如「腊月廿六」，闰月如「闰六月廿三」）；前缀和后缀槽位均可选择，非中文系统语言仍显示中文农历。
- 本轮只改代码与门禁，不装机、不发版。

## [vc779] 1.7.91

### 回滚
- 撤销 vc778 的“日期测宽安全余量 16dp → 8dp”实验，恢复为 16dp。
- 真机像素对比：ColorOS15 在 99%/120%/140% 三档日期字号下，日期模式右侧空白在 16dp 与 8dp 都是 65px，8dp 没有缩小空白；时段模式为 31px。原因是 ColorOS 的 `88:88:88` minWidth 决定了时钟宽度，16dp 安全余量不是瓶颈。
- 本版本保留 vc776 BASE_TEXT 修复与 vc777 多实例看门狗，仅回滚无效实验。

### 发布
- GitHub 主仓库：tag `v1.7.91`，Release https://github.com/kelebao/ClockSeconds/releases/tag/v1.7.91 ，附件为 modern/legacy 正式包与中英文完整说明。
- Xposed-Modules-Repo 模块仓库：tag `779-1.7.91`，Release https://github.com/Xposed-Modules-Repo/io.github.kelebao.colorosclockseconds/releases/tag/779-1.7.91 ，附件为 legacy 正式包（模块仓库命名）与同一份中英文说明。
- 两处 Release 均已置 draft=false；附件均无 `-test.clockprobe` 诊断包；正文 SHA-256 一致。

## [vc777] 1.7.89

### 改进
- 状态栏时钟冻结看门狗从只监控 ColorOS StatClock 的单一 sClockView，扩展到模块识别到的所有状态栏时钟实例；HyperOS/AOSP/Pixel/三星等 MiuiClock、policy.Clock 实例按身份独立计时。
- 每个时钟实例有独立“最后写入心跳”；多个存活实例中任意一个停更都可单独恢复，不会只修其中一个。
- 新识别实例从发现时开始计时；即使系统从未发出第一次 setText，90 秒后也能自愈。
- 正常路径只读时间戳；只有超过 90 秒且实例仍可见、启用且文本像时间时才写当前时间。

### 验证
- 四包门禁 777/1.7.89 全绿（modern/legacy × debug/release + 单测 + i18n + 生产签名）；dist/vc777 四包归档。
- ColorOS15/16 真机三组合回归：关秒+年月日前缀、关秒无日期、开秒+年月日前缀，均跨分钟正常。
- ColorOS15 连续 10 分钟采样（14:52:41→15:01:54，每 60 秒一张）：分钟依次为 14:52、14:53、…、15:01，全部递增；系统每分钟正常写入，看门狗未误触发。
- 两台最终包均确认 versionCode=777 / versionName=1.7.89-api102。

### 限制
- ColorOS 15/16 已真机验证；其它 ROM 无真机，按“模块能识别的状态栏时钟”兜底，未做跨厂商实机验证。
- ColorOS16 在“年月日前缀 + 开秒 + 99% 字号”截图中秒位仍显示省略点；分钟持续推进，本次改动只涉及看门狗，未改测宽/秒位逻辑。

## [vc776] 1.7.88

### 修复
- 秒关闭时状态栏分钟冻结：`setText` after hook 在 `writeMinuteOnly` 前没有刷新 `BASE_TEXT`，会把系统刚写入的新分钟用旧缓存改回旧分钟；vc776 在重建前先把系统本次写入的时钟文本写回 `BASE_TEXT`。
- 该 bug 位于 vc700 起的无秒回补路径，不是 vc773-vc775 的测宽 hook 引入；测宽 hook 仅影响日期宽度。

### 验证
- 四包门禁 776/1.7.88 全绿（modern/legacy × debug/release + 单测 + i18n + 生产签名）；dist/vc776 四包归档。
- ColorOS15（PHK110，关秒 + 年月日前缀）：修复前 13:06 跨到 13:07 仍显示 13:06；修复后 13:10→13:12、13:17→13:19 正常。
- ColorOS15/16 最终包同时跨 13:21→13:23 正常；ColorOS16 日期宽度与显秒未回退。
- ColorOS15 连续 10 分钟采样（13:24:07→13:33:23，每 60 秒一张）：状态栏分钟依次为 13:24、13:25、…、13:33，全部递增，无冻结。
- 看门狗从 hook 安装时开始计时，覆盖“系统从未发出第一次 setText”的启动边界；90 秒无写入则关闭测宽 hook 并按当前时间重写。

## [vc775] 1.7.87

### 修复
- ColorOS16 的 StatClock 在年月日大字号下仍省略时间：vc775 不再使用“原 measured width + extra”，改为按 `时间真实宽度 + 日期真实宽度×数量 + 16dp 安全余量` 直接给目标宽度。
- 候选类保护、MiuiClock/policy.Clock 回退、其它模式与显秒/渐变/图标路径均不变。

### 验证
- 四包门禁 775/1.7.87 全绿，i18n 与单测通过；dist/vc775 四包归档。
- ColorOS16 真机 120%/140%：时间秒位完整、年月日显示，不再出现 `01:4...` 省略；验证方式为 TextView.onMeasure before-hook 把候选时钟宽度 spec 直接设为“时间+日期+16dp 余量”。
- ColorOS15（PHK110）真机 120%/140%：时间秒位完整、年月日显示；已恢复原“后缀年月日”与字号 99%，并装回正式版 1.7.87-api102。
- ColorOS16 已恢复正式版 vc775/1.7.87 与年月日字号 69%。

## [vc774] 1.7.86

### 实验
- vc773 的测宽桥扩展为候选类识别：`com.oplus.systemui.statusbar.widget.StatClock`、`com.android.systemui.statusbar.views.MiuiClock`、`com.android.systemui.statusbar.policy.Clock`。
- 每个候选类先 `Class.forName`，找到 `onMeasure(II)` 或继承 `TextView.onMeasure` 才 hook；找不到/反射异常自动跳过，其它机型默认不动。

### 验证
- 四包门禁 774/1.7.86 全绿，i18n 与单测通过；dist/vc774 四包归档，modern 诊断版已装机。
- ColorOS 真机 WRITE-CHECK：日期模式下时钟宽度由旧 264 提升到 316，时间秒位完整，证明 StatClock 测宽桥生效；其它候选类缺失时按保护逻辑跳过。

## [vc773] 1.7.85

### 实验
- 从 vc771 增加受保护的测宽桥：仅在 ColorOS `com.oplus.systemui.statusbar.widget.StatClock` 类存在且 `onMeasure(II)` 可 hook 时，按年月日 `StackedDateSpan` 真实宽度补 measured width；类/方法不存在或调用异常自动回退，不影响其它 ROM。
- 目的：让系统按年月日真实宽度布局，日期可放大且时间秒位不被裁；不固定两格宽、不改日期绘制。

### 验证
- 四包门禁 773/1.7.85 全绿，i18n 与单测通过；dist/vc773 四包归档，modern 诊断版已装机。
- 真机 120%/140% 截图：年月日日期可增大、两行仍各自水平居中，状态栏时间秒位完整显示；hook 仅命中 ColorOS StatClock，失败时自动回退。

## [vc771] 1.7.83

### 修复
- 年月日两行日期改为各自水平居中：年份居中、月/日居中，占位宽度仍按最长行动态计算，不固定两格。
- 诊断记录：日期前缀字号拉到 140% 时，状态栏固定槽位内时间会被裁掉；当前 `styleMarkRanges` 对 StackedDateSpan 只按占位 `0` 估宽，未计入两行实际宽度，导致 `markScaleForWidth` 没有按预期缩小日期，这是可修复的宽度测量问题，本次只记录未改缩放逻辑。

### 验证
- 四包门禁 771/1.7.83 全绿，i18n 与单测通过；dist/vc771 四包归档，modern 正式版已装机。
- vc771 状态栏截图：年月日两行已各自水平居中；用户原设置（年月日、120%）下时间秒位仍会被裁掉，确认是 StackedDateSpan 实际宽度未计入 markScaleForWidth 的测量问题，本次只记录未改缩放逻辑。

## [vc770] 1.7.82

### 变更
- 正式版全线去掉桌面组件：modern release、legacy release、legacy debug 不再包含五个 AppWidget、DesktopClockWidgetService、DesktopClockWatchdogReceiver、WeatherWidgetActivity 及组件入口；组件与前台服务只保留在 modern api102 诊断版（modern debug / test.clockprobe）。
- 正式版权限清单只保留 INTERNET（及内部 signature CONFIG）：去掉定位、前台服务/特殊前台服务、精确闹钟、开机广播、WRITE_SECURE_SETTINGS；设置写入走 SystemUI 广播兜底。诊断版保留 WRITE_SECURE_SETTINGS、电池测试与组件相关能力。
- 设置页组件入口按 `modern + debug` 门控；电池测试仍在诊断版显示。

### 验证
- 四包门禁 770/1.7.82 全绿，i18n 与单测通过；dist/vc770 四包归档。
- 四包实际 Manifest 核对：modern debug 与 legacy debug 均保留组件/前台服务/定位/开机/精确闹钟/WRITE_SECURE_SETTINGS/电池测试；modern release 与 legacy release 只剩 INTERNET + CONFIG。
- modern api102 诊断版已装机并重启 SystemUI；正式版无组件入口与权限，待用户装机复验。

## [vc769] 1.7.81

### 新增
- 设置页“时间显示”卡新增“长按显示悬浮时间”开关，默认开启，位于“状态栏时间加粗”下面；关闭后长按状态栏时间不再弹出 FloatTimeView 悬浮窗，开启后恢复。
- 现有长按手势、悬浮窗渲染、数字颜色、显秒、数字字形与图标路径均不改。

### 验证
- 四包门禁 769/1.7.81 全绿，i18n 与单测通过；dist/vc769 四包归档，api102 test 已装机并重启 SystemUI。
- Secure 键 `coloros_clock_seconds_float_preview_enabled` 未写入时按默认 1（开启）处理，老用户升级行为不变。
- 用户真机复验：开关位于“状态栏时间加粗”下面，升级后默认开启；关闭后长按状态栏时间不再弹出悬浮窗。

## [vc768] 1.7.80

### 修复
- 修复关色/前后缀切换序列后冒号不上色：关色或数字全跟随系统时 `noteGradientResult` 不再把“预期无渐变 span”计成失败；重新打开数字颜色时清除旧 `GRADIENT_MISSES` / `GRADIENT_UNRELIABLE`，时钟恢复走整串渐变，冒号随整串上色。
- 不改 FCS 退化路径、冒号抬升、电池、显秒、旋转过渡和数字字形三态。

### 验证
- 四包门禁 768/1.7.80 全绿，i18n 与单测通过；dist/vc768 四包归档，api102 test 包已装机并重启 SystemUI。
- 用户真机复验：按原开关序列后冒号已上色；数字字形三态选项点击不再带动卡片倾斜。

## [vc767] 1.7.79

### 修复
- 数字字形三态选项自带 RadioButton 按压反馈，vc767 将其加入 PressTiltEffect 的自有反馈控件过滤，点击选项不再带动整张卡片倾斜/缩放。

### 诊断
- 用户在“不显秒时关数字颜色 → 开前后缀 → 开显秒 → 关前后缀 → 开数字颜色”后看到冒号不上色。代码路径确认：关色期间 `applyDigitColors` 不挂任何 span，`noteGradientResult` 会把该时钟计入缺失；连续 5 次后视图进入 `GRADIENT_UNRELIABLE`，之后改走 `applyGradientAsForeground`，该路径按设计跳过非数字位（冒号）只加 `ColonLiftSpan`，所以冒号没有颜色。本轮只诊断，未改上色逻辑。

### 验证
- 四包门禁 767/1.7.79 全绿，i18n 与单测通过；dist/vc767 四包归档，api102 test 包已装机并重启 SystemUI。
- RadioButton 已加入 PressTiltEffect 自有反馈控件过滤，数字字形三态点击不再触发整卡按压倾斜。

## [vc766] 1.7.78

### 修复
- 远程用户反馈时钟 0 带斜线：模块此前对状态栏时钟和设置预览强制 `tnum`，部分字体的等宽数字字形自带斜杠零。vc766 新增“数字字形”三态设置：默认 tnum / tnum 且 `'zero' 0` / 关闭 tnum 恢复比例数字，状态栏和设置预览同步生效。
- 数字颜色广播关色后，立即从 Secure 重载 `sHourColorOn` 再重写时钟，避免绘制期旧缓存仍为真、被 vc701 shader 兜底补回颜色。
- 不改电池内部、电量百分比、显秒、旋转过渡与图标渐变路径。

### 验证
- 四包门禁 766/1.7.78 全绿，签名 2850e82a… 一致，i18n 22 语言与单测通过；dist/vc766 四包归档。
- 真机 Secure 直写三态 0/1/2 并重启 SystemUI，回读键分别为 0/1/2；状态栏时钟与两处设置预览均改为共用 fontFeaturesForMode。
- 限制：adb shell 广播被应用内非导出接收器拦截，不能代表设置页自身同 UID 广播；ColorOS 拦截 shell 直接启动设置页，三态视觉截图未取得。sHourColorOn 立即重载分支已按代码路径实现，但未做端到端截图。

## [vc754] 1.7.74

### 调整
- 按 G53 移除 ColorOS 状态栏显秒路径对秒数段的 equalizeSecondsDigits() 细空格补偿，保留系统原始文本；函数体、fontSecondsPadCount/digitSpreadPx 诊断、equalizeClockWidth()、前后缀、渐变和图标路径均不改。
- 目标是确认第三方字体下 10~19 秒的 1px 抖动是否由该补偿引入；不动 vc753 的状态栏图标去重修复。

### 验证
- 四包门禁、i18n、单测通过，dist/vc754 归档；真机 10~19 秒截图左边界恒为 x=68，但诊断 writeTrace 的 pin 仍在 211/226 间交替，说明仅移除细空格不足以稳定布局宽度；保留为实验记录，继续 vc755。

## [vc757] 1.7.77

### 修复
- 显秒 + 前后缀 + 数字颜色关闭时，状态栏秒数消失并持续抖动：onDraw 在显秒刷新节流窗口内仍因 sMarkOn 调用 applyRedToBaseText，后者固定以 withSeconds=false 重建文本并在有前后缀时 setText，覆盖带秒文本。vc757 给该兜底分支增加 !secondsOn() 门控。
- 不显秒的前后缀回补、数字颜色关闭恢复系统色、状态栏图标与电池路径均不改。

### 验证
- 四包门禁 757/1.7.77 同签名 2850e82a…、i18n、单测通过，dist/vc757 四包归档。
- PHK110 真机四态：显秒+周五后缀+关色=8 帧持续显示秒；显秒+下午前缀+关色=8 帧持续显示秒；不显秒+周几前缀=HH:mm 与前后缀稳定；显秒+无前后缀+关色=系统灰白且带秒稳定。
- 测试期间 Secure 配置已完成恢复。

## [vc756] 1.7.76

### 修复
- 无显秒时关闭数字颜色总开关，状态栏时间仍保持渐变：vc701 的 TextView.onDraw 兜底只判断 sGradientOn，没有判断 sHourColorOn；系统重建纯文本后又把 shader 画回去。vc756 在兜底条件中加入 sHourColorOn 缓存，关色后不再补 shader，时间回到系统默认色。
- 不动状态栏图标、电池图标/百分比、秒数固定 advance、通知/闹钟/灵动岛路径。

### 验证
- 待四包门禁、i18n、单测与真机显秒开/关 A/B 验证。

## [vc755] 1.7.75

### 修复
- 按 G55：ColorOS 状态栏显秒且字体数字实测不等宽时，只对两位秒数套 ScaleXSpan 固定 advance；不固定 View/LayoutParams 宽度，不影响关闭显秒、前后缀、冒号、渐变、电池或其他 ROM。
- 保留 vc753 状态栏图标去重修复与 vc754 的“移除细空格”结果；新增只读 fontFixedAdvanceCount 诊断。

### 验证
- 四包门禁 755/1.7.75 同签名 2850e82a…、i18n、单测通过，dist/vc755 四包归档。
- PHK110 真机 10~19 秒截图：左边界 x=67、右边界 x=238 恒定；20 秒后十位从 1 变 2，右缘 241 属正常字形变化。fontFixedAdvanceCount=158 证明 span 生效。
- 关闭显秒：仅显示 18:16，状态栏图标紧贴时间，无残留宽槽。日期前缀：2026 / 12/10 两行完整显示，秒数与渐变正常，无三个点。测试设置已恢复。

## [vc753] 1.7.73

### 修复
- 撤销 vc736 引入的 2ms 同帧绘制去重（SIC_DRAW_LAST_AT）。版本抓帧确认 vc735 正常、vc736 起 WiFi/5G 出现白色帧：全局 View.draw 与类 draw/dispatchDraw 同帧回调时，去重可能吞掉真正着笔的那一次，导致首帧不上色、下一轮才渐变。
- 只移除去重门；保留 vc737/vc738 之后的电池路径、vc744 NFC 父链修正、vc748 诊断、vc749 周期锁定和 vc750 持久兜底。电池图标与数字百分比行为不变。

### 验证
- PHK110 抓帧对比 vc735/736/737/738/740/741/742：vc735 无白帧，vc736 起出现；vc753 装机后 SystemUI 重启 12 帧、自动切 App 30 帧的 WiFi/5G 全程渐变，无白色/单色帧。
- 四包门禁 753/1.7.73 同签名 2850e82a… 与 i18n 通过。

## [vc750] 1.7.70

### 修复
- 抓帧确认切 App 时 WiFi/5G 有白色帧：这些 ImageView 不是 statusicons 直接子节点，绘制钩子偶发漏帧时没有持久颜色。vc750 让 StatusIconContainer 子孙 ImageView 也进入 tintStatusIcon 的 ColorFilter 兜底，电池图标继续排除。
- 不改电池百分比、电池图标、通知/闹钟/灵动岛逻辑。
- PHK110 抓帧：无白色帧；切换后短暂单色再接渐变，已撤销 vc751 条纹闪烁实验。四包门禁/i18n/单测通过。

## [vc749] 1.7.69

### 修复
- 切 App 时 WiFi/5G 看起来“逐渐上色”的根因是色带周期每秒按当前时钟文本宽度重算，秒数宽度微调让图标采样位置漂移；vc749 对 8px 内的周期变化沿用上一值，布局真变化才更新。
- 电池图标/百分比不改；整排状态图标颜色更稳定。

## [vc748] 1.7.68

### 诊断
- 新增仅测试包 `SIC-NEWDRAW` / `SIC-NEWICON-SKIP`：每个新状态图标第一次绘制打印 res/cls/宽高/坐标/ownRow/notif/结构判定/StatusIconContainer 命中，用于定位切 App 首帧未上色。

## [vc747] 1.7.67

### 修复
- 切 App 时新出现的 StatusIconContainer 系统图标要等到下一轮 1 秒 ticker 才上色，出现可见的“先白后上色”过程；vc745/746 的排序/反射缓存不影响该时序。
- vc747 允许 StatusIconContainer 子节点首帧进入结构判定，并在 noteNewStatusIcon 中立即采样上色；真正的通知图标仍排除。

### 验证
- PHK110 已安装 1.7.67-api102-test.clockprobe，静态状态栏/锁屏图标显示正常。
- 四包门禁/i18n/单测通过；切换 App 首帧需用户实际再切一次复验。

## [vc746] 1.7.66

### 性能
- `drawMethodForTint()` 每次绘制都用反射查找 `draw(Canvas)`；vc746 按 View 类缓存「是否声明 draw」与对应 Method，避免状态图标每帧重复反射。
- 不改任何视觉、上色、电池、通知、显秒行为。

### 验证
- PHK110 已安装 1.7.66-api102-test.clockprobe；编译/安装成功，状态栏图标显示正常。
- 四包门禁/i18n/单测通过。

## [vc745] 1.7.65

### 性能
- `statusIconList()` 排序时每个比较都重复调用 `getLocationOnScreen`；vc745 先预计算每个图标的 x 坐标，再排序和计算最大间隙，减少重复取坐标。
- 排序结果和行带分割逻辑不变；设置页 50ms 呼吸/弧动画已在 onPause/onResume 收口，不改动画节奏。

### 验证
- PHK110 已安装 1.7.65-api102-test.clockprobe；通知栏截图确认图标行与通知内容正常，NFC 图标仍上色。
- 四包门禁/i18n/单测通过。

## [vc744] 1.7.64

### 修复
- 下拉通知栏顶部 quick_qs_status_icons 里的 NFC/HD 等系统图标处于 StatusIconContainer，但父链含通用 notification_container_parent / NotificationPanelView，被 isNotificationIcon() 误判为通知图标而未上色。
- vc744 忽略这两个通用面板祖先；真正的 NotificationIconContainer / NotificationRow / NotificationContentView 通知图标仍保持排除。

### 验证
- PHK110 vc744 真机下拉通知栏截图：NFC `N` 图标已从白色恢复为绿色渐变，其他系统图标正常；通知内容未受影响。
- 四包门禁/i18n/单测通过。

## [vc743] 1.7.63

### 性能
- `isNotificationIcon()` 在通知图标、Heads-up、灵动岛判断里反复扫类名/父链/contentDescription；vc743 增加 View 身份缓存，减少通知列表更新和绘制路径重复判断。
- 不改通知内容、状态图标上色、灵动岛/闹钟/弹窗排除行为。

### 验证
- PHK110 已安装 1.7.63-api102-test.clockprobe，通知栏截图确认通知头时间仍为 `10分钟前/11:54/刚刚`，无秒数；电池/整排图标正常。
- 四包门禁/i18n/单测通过。

## [vc742] 1.7.62

### 性能
- `isBatteryIcon()` 在每次 `View.draw` 中会被多次调用，原先每次都取资源名/类名/contentDescription；vc742 增加 View 身份缓存，减少状态栏绘制热路径的字符串分配。
- 不改电池上色、数字、图标、显秒、QS、闹钟/灵动岛/通知弹窗行为。

### 验证
- PHK110 已安装 1.7.62-api102-test.clockprobe，截图确认电池与整排状态图标仍为渐变。
- 四包门禁/i18n/单测通过。

## [vc741] 1.7.61

### 修复
- 修复显秒时通知头时间被追加秒/上色：OplusNotificationDateTimeView 被角色分类器判为 NOTIFICATION_HEADER，而 isQsClock() 将 NOTIFICATION_HEADER 当面板时钟，导致 writeTime 写入秒。
- vc741 在 isQsClock() 明确拒绝无 QS 名称的 NOTIFICATION_HEADER；isInsideNotificationRow() 补上 notificationtopline/notificationheader；QS 探针池也跳过通知行时间。
- 小米/ColorOS 真正识别到的 big_time / qs_footer_clock / oplus_qs_clock 仍保留。

### 验证
- PHK110 vc741 真机：通知栏头时间恢复 `13:24`/`12:31`/`12:23`，不再追加秒或上色；顶部 QS 大钟仍 `15:08:33`，状态栏/QS 显秒正常。
- 四包门禁/i18n/单测通过。

## [vc740] 1.7.60

### 性能
- 全局 `TextView.setText` 对每个 SystemUI 文本更新都会做日期/角色/候选分类；vc740 把 `looksLikeClockText` 前置为门槛，非时间文本直接返回。配置接收器注册与状态加载仍在门槛之前，避免首次注册丢失。
- 不改时钟、QS、前后缀、电池、灵动岛/闹钟/弹窗排除行为。

### 验证
- PHK110 已安装 1.7.60-api102-test.clockprobe；临时开显秒显示 14:47:33 后恢复原关闭状态，电池/整排图标仍为渐变。
- 四包门禁/i18n/单测通过。

## [vc739] 1.7.59

### 性能
- 状态图标主绘制路径每帧都会 new Gradient Shader；vc739 增加按 View + 色标/方向/坐标参数缓存的 `SIC_SHADER_CACHE`，参数不变直接复用，面板模式/关闭上色时清空缓存。
- 低频 Shader 调用点保持原样，降低回归风险；视觉和排除规则不变。

### 验证
- PHK110 已安装 1.7.59-api102-test.clockprobe，截图确认电池及整排图标仍为渐变，未退回系统绿色。
- 四包门禁/i18n/单测通过。

## [vc738] 1.7.58

### 修复
- vc737 只放过了 `dispatchDraw`，但 PHK110 的电池节点实际是 `android.widget.ImageView`，走同名 `draw`；同帧去重仍会拦掉第二次回调，导致最终着笔被跳过、电池保持系统绿色。
- vc738 对 `isBatteryIcon(v)` 完全不做同帧去重，恢复 vc735 的多次回调行为；其它状态图标继续保留去重优化。

### 验证
- PHK110 截图对比：vc737 电池为系统绿色；vc738 电池已恢复为整排渐变色。
- 四包门禁/i18n/单测通过。

## [vc737] 1.7.57

### 修复
- 修复 vc736 电池图标不上色：vc736 的 2ms 同帧重复 draw 保护把电池 `StatBatteryMeterView` 的 `dispatchDraw` 也拦掉了；电池真实绘制在 `dispatchDraw`，而全局 `View.draw` 先占用了同帧时间戳。
- vc737 只对同名 `draw` 方法做同帧去重，`dispatchDraw` 永不拦截，恢复电池图标上色；其他重复回调保护保留。

### 验证
- 四包门禁/i18n/单测通过；真机电池截图待设备重连复验（当前 adb 无设备）。

## [vc736] 1.7.56

### 性能
- 状态图标绘制同时存在全局 `View.draw` 和各类 `draw/dispatchDraw` 钩子，同一 View 可能同帧进入两次；vc736 加 2ms 同帧重复回调保护，同一次绘制只处理一次，避免重复离屏 bitmap/取色。
- 不改视觉、上色范围、显秒、闹钟/灵动岛/通知弹窗排除行为。

### 验证
- 四包门禁/i18n/单测通过；PHP110（ColorOS16）已安装 1.7.56-api102-test.clockprobe，控制中心两次展开/收起无崩溃。

## [vc735] 1.7.55

### 性能
- `TextView.onDraw` 每帧调用 `refreshClock` / QS `writeTime` 改为同一 View 同一秒只刷新一次；系统 `setText` 路径仍立即写秒，保证 0 秒跳变。
- 去掉 QS 分支重复的两次 `refreshClock` 调用。
- `isBatteryTextLike` 在每个 TextView 每帧都会取资源名/描述，改为 View 身份缓存。
- 不改视觉、显秒、前后缀、QS、电池上色和闹钟/灵动岛行为。

### 验证
- 四包门禁/i18n/单测通过；PHK110 安装 1.7.55-api102-test.clockprobe 后控制中心两次展开/收起无崩溃。显秒文本仍按系统 setText 立即补写，主观 QS 流畅度待用户复测。

## [vc734] 1.7.54

### 诊断/排除
- vc730 的 `islandCheck` 已检测到小米 `ongoing_activity_chip_*`、`TimerTextEffectView focus_content`，但 `islandCount` 只按 `islandCandidate` 统计，漏掉 `coreIsland` 的 `focus_content`（用户文件显示 islandCount=1）。
- vc734 把 `ongoing / chip / marquee / media` 纳入 `isDynamicIslandView` 与 `isCoreIslandView`，并让时钟候选/QS 探针也跳过灵动岛视图；`islandCount` 统计完整。
- 不改变闹钟、状态栏图标、显秒和通知弹窗行为。

### 验证
- PHK110 vc734 真机：`islandCheck.verdict=island-clean`、`islandCount=18`（含 `ongoing_activity_chip_*`）、`islandTouchedCount=0`、`islandDrawnCount=0`；四包门禁/i18n/单测通过。

## [vc733] 1.7.53

### 性能
- 在 vc732 的“先几何过滤 + View 身份缓存”之上，增加 `SIC_CLASS_EXCLUDED` 快速路径：已判定为灵动岛/通知弹窗/闹钟的 View，下一帧在宽高/坐标计算之前只做一次 `WeakHashMap` 查表就返回。
- 面板/控制中心模式切换时先清类缓存，避免跨模式误用旧结论。
- 不改任何视觉、排除范围、闹钟/灵动岛行为。

### 验证
- 四包门禁/i18n/单测通过；PHK110 安装 1.7.53-api102-test.clockprobe 后控制中心两次展开/收起无崩溃；主观流畅度待用户复测。

## [vc732] 1.7.52

### 修复性能
- vc730/vc731 把 `isDynamicIslandView()` / `isHeadsUpNotificationView()` 放在 `handleStatusIconDraw` 最前面，每次 `View.draw` 都构造类名、资源名和父链字符串；QS/控制中心下拉动画每帧几十个 View 都要执行，导致明显变慢。
- vc732 把这两类判断移到宽高/屏幕坐标的便宜过滤之后，并用 View 身份缓存（WeakHashMap）避免重复计算；视觉、排除范围、闹钟/灵动岛行为不变。

### 验证
- 四包门禁/i18n/单测通过；设备在安装阶段掉线，真机 QS 手感复测待设备重连后补。

## [vc731] 1.7.51

### 修复
- 通知抬头/弹窗（Heads-up）被状态图标上色/绘制接管：新增 `headsUpCheck` 诊断，并在时钟候选、状态图标成员、`tintStatusIcon`、`handleStatusIconDraw` 四处排除 `HeadsUpNotification*`、`NotificationContentView`、`NotificationRow`、`NotificationHeader`、`NotificationTopLine` 等整棵通知视图树。
- 通知正文 TextView 的父链含 `NotificationContentView` 也会被识别，避免只拦容器、漏掉标题/正文。
- `headsUpCheck` 输出每个节点的 res/cls/text/w/h/x/y/shown/alpha/statusIconMember/tinted/drawHits/mappedColor，并给出 `verdict`（`heads-up-clean` / `heads-up-touched` / `no-heads-up`）。

### 验证
- 远程用户已确认弹窗不再被上色；本机 vc731 诊断 `headsUpCheck.verdict=heads-up-clean`，通知节点 `touchedCount=0`、`drawnCount=0`；四包门禁/i18n/单测通过。

## [vc730] 1.7.50

### 修复
- 根据小米 HyperOS 远程诊断，灵动岛/焦点通知闹钟是 `miuix.colorful.texteffect.TimerTextEffectView`：`focus_title`（07:54）、`focus_content`（闹钟再响）、`island_title`（07:54再响）。vc729 只排除了名字含 `island` 的 `island_title`，`focus_title` 仍会被当成时钟候选。
- vc730 将 `TimerTextEffectView` / `focus_title` / `focus_content` / `island_title` 加入时钟候选、闹钟视图和灵动岛排除规则，避免小米灵动岛闹钟被加秒/上色。
- `notificationAlarmCheck` 新增 `clockExcluded` / `alarmUiExcluded` / `clockCandidate`，远程诊断可直接确认该闹钟视图是否已被排除。

### 验证
- 四包门禁/i18n/单测通过，四包正式签名 2850e82a…；真机 vc730 诊断 `islandCheck.verdict=island-clean`（14 个核心灵动岛节点，touched=0、drawn=0），`notificationAlarmCheck` 新字段正常输出。
- 现有 `23127PN0CC` vc726 诊断已确认三处闹钟：下拉面板 `focus_content=闹钟再响`、灵动岛 `island_title=07:54再响`/`focus_title=07:54`、锁屏 `Chronometer alarm_display=07:54`；vc730 规则全部覆盖。

## [vc729] 1.7.49

### 诊断
- `islandCheck` 新增汇总结论：`islandCount` / `islandLaidOutCount` / `islandTouchedCount` / `islandDrawnCount` / `exclusionActive` / `verdict`（`island-clean` = 模块已完全不碰灵动岛，`island-touched` = 仍有节点被上色或绘制接管）。
- 采集上限 140→240 个节点，状态栏根依旧优先，避免远程用户灵动岛展开时关键节点被截断。
- App 诊断摘要顶部直接显示这块结论，远程用户不用自己看明细。

## [vc728] 1.7.48

### 修复
- 根据 vc727 诊断结果，定位到灵动岛胶囊里的 `CircleImageLottieView`（drawHits=424）仍被状态图标绘制钩子接管；它不在状态图标成员列表中，但绘制层仍会重绘整个胶囊 App 图标。
- vc728 将 `CapsuleView`/`CapsuleContainer`/`seeding`/`dynamic_icon`/`CircleImageView`/`CircleImageLottieView` 等灵动岛整棵视图树从时钟候选、状态图标成员、tintStatusIcon 和 handleStatusIconDraw 四处跳过；不改其他状态图标、电池、显秒、前后缀。

### 验证
- PHK110 真机验证：`islandCheck.items` 里胶囊 `CircleImageLottieView.drawHits` 从 424 变为 0，胶囊节点仍 `shown=true`；四包门禁、i18n、单测通过，四包均为正式签名 2850e82a…。

## [vc727] 1.7.47

### 诊断
- 新增只读 `islandCheck`：扫描状态栏/灵动岛区域的 TextView、ImageView 与胶囊/媒体节点，记录 res/cls/文本/坐标/宽高/可见性/alpha/isShown、是否被模块当作状态图标成员、是否上色、drawHits；并在显秒开关变化时保留最近 10 次快照。
- App 诊断摘要新增「灵动岛 / 状态栏图标」一栏，直接显示成员数、已上色数、隐藏数和关键节点，完整明细仍在下载 JSON。

### 验证
- 四包门禁、i18n、单测通过；真机 vc727 诊断输出 `islandCheck`，包含 StatusBarWindowView/NotificationShadeWindowView 根、notification_icon_area、dynamic_icon_group、privacy_chip 等节点及 shown/member/tinted/drawHits 字段。仅新增诊断，不改可视觉行为。

## [vc726] 1.7.46

### 修复
- 修复「运行诊断」只能下载 1992 字节本地自检、界面大量 `?` 的问题。根因是 vc722 起把完整诊断 JSON 写进 `Settings.Secure`，而 Android 单项上限为 32768 字符，写入失败后只剩旧的 `{}`。
- 完整诊断改为：小结果直接随广播回传；大结果压缩为 `gz:` Base64 写入 Secure，必要时按 `chunks:N` 分块。App 侧自动解压/分块重组。
- App 收到空/无效 JSON 时明确提示「没有收到模块的有效诊断」，不再把本地自检显示成「诊断完成」并大量输出 `?`。

### 验证
- vc726 modern debug 真机（PHK110）验证：Secure 诊断为 `gz:` 压缩的 339,116 字符完整 JSON；下载文件 713,923 字节；`notificationAlarmCheck` 抓到 `SimpleMarqueeView` 闹钟文本 `04:51` 与「稍后提醒 | 起床闹铃」。

## [vc725] 1.7.45

### 第一步
- 删除“前后都有”第三档；设置页只保留前缀 / 后缀两个按钮。
- 新增两个槽位键与模块只读诊断 SIC-MARK-SLOTS；渲染暂未切换，先验证模块读到的槽位正确。

## [vc702] 1.7.22

### 优化
- A72：hue-mismatch 触发的整根 `requestLayout` 最多 1.5 秒一次，减少 `SIC-GATE force=true` 的重复重绘；成员数/行带逻辑不变。

### 验证
- 四包门禁、i18n、单测通过；真机 SIC-GATE force 频率与 band 待复验。仅本地提交，不 push/tag/Release。

## [vc701] 1.7.21

### 修复
- 仅无显秒时：StatClock 绘制前若当前文本没有 GradientTextSpan，直接用同色标 shader 设置到 TextPaint，绘制后恢复；不依赖系统是否保留 span，不改文本/布局。显秒、AOD/锁屏不走该路径。

### 验证
- 四包门禁、i18n、单测通过；浅色模式最近任务路径复测。仅本地提交，不 push/tag/Release。

## [vc700] 1.7.20

### 修复
- 在基础 `TextView.setText` after 中，对 StatClock 的纯文本写入同步调用 `writeMinuteOnly()`；不使用 `view.post`，避免转场动画消息队列导致补色延迟。保留 vc693 的同步 alpha 补色作为兜底。
- 不改 AOD/锁屏、电池百分比、行带。

### 验证
- 四包门禁、i18n、单测通过；按底部上划最近任务路径复测。仅本地提交，不 push/tag/Release。

## [vc693] 1.7.13

### 修复
- 针对 vc692 日志里的 alpha/span 反相：状态栏 StatClock 在 `alpha=1.0` 可见帧被系统洗掉 `GradientTextSpan` 时，调用 `writeMinuteOnly()` 在同一帧重建渐变；只限状态栏、无显秒、alpha≥0.99 且 gs=0。
- 不改 AOD/锁屏、电池百分比、横竖屏行带、节流逻辑。

### 验证
- 四包门禁、i18n、单测通过；按底部上划最近任务路径复测。仅本地提交，不 push/tag/Release。

## [vc692] 1.7.12

### 诊断
- 新增只读 `SIC-CLOCK-ALPHA`：hook `View.setAlpha`，过滤 `StatClock`，记录 alpha、父容器 alpha、可见区域、layerType、span 数量和实例 ID。
- 不改视觉、不改补色/节流逻辑，用于定位最近任务转场黑字发生在哪一层。

## [vc691] 1.7.11

### 诊断
- 撤销 vc684–vc690 的时钟修复，回到 vc682 基线，仅新增只读诊断：`SIC-CLOCK-DRAW`（StatClock 实例/status/span/textColor）、`SIC-CLOCK-LOST`、`SIC-CLOCK-ALIVE`。不改视觉、不改补色逻辑，由用户手动复现后分析。

## [vc682] 1.7.02

### 修复
- 锁屏状态栏电量百分比被 `isKeyguardWindowView()` 误判为“锁屏电池文字”，直接强制白字，没走整排 shader。
- 新增 `isKeyguardStatusBarBatteryText()`：只放行 keyguard 状态栏里的百分比走 `batteryPercentShader()`；AOD/锁屏大电池文字继续白字。

### 验证
- 四包门禁、i18n、单测通过；当前 PHK110 无停留锁屏，锁屏实拍待有锁屏密码的设备复验。仅本地提交，不 push/tag/Release。

## [vc681] 1.7.01

### 修复
- vc680 的百分比 shader 在文字自身宽度上重新起渐变，和整排图标不连续；同时行带右边界把 70px 高的百分比排除，渐变在 1071 就结束。
- vc681 把百分比纳入行带，并用整排屏幕坐标（本地 canvas 减去 view 屏幕位置）取样同一 shader，WiFi→5G→电池→百分比路线连续。

### 验证
- 四包门禁、i18n、单测通过；真机截图确认路线衔接。仅本地提交，不 push/tag/Release。

## [vc680] 1.7.00

### 修复
- 状态栏成员集合此前会在“6 个父容器”和“21/22 个父容器+嵌套叶”之间交替；容器本身 drawHits=0，真正绘制的是叶子。统一把复合图标折叠成可见叶子，消除 9/17/20 抖动，不再依赖成员缓存。

### 修复
- 外部电量百分比此前虽进入整排成员，但 `tintStatusIcon` 只给它单个 `setTextColor` 纯色，不是渐变。新增 TextView 本地渐变 shader：只在该 TextView 的绘制期间设置，不 `setText`、不改布局，绘制后恢复原 shader；AOD/锁屏仍走白字路径。

### 验证
- 四包门禁、i18n、单测通过；真机确认状态栏/控制中心外部百分比出现渐变。仅本地提交，不 push/tag/Release。

## [vc679] 1.6.99

### 修复
- 状态栏电池图标外的百分比不再由 `onDraw` 强制白/黑；它和整排系统图标走同一套 `tintStatusIcon` 渐变/单色，避免“跟随图标上色”与“强制白/黑”两条路径打架。
- AOD/锁屏电量文字仍保留白字，避免深色面板上看不清；电池内部位图数字路径不变。

### 验证
- 四包门禁、i18n、单测通过；真机确认外部百分比与整排同色/同渐变、无黑字、无闪烁。仅本地提交，不 push/tag/Release。

## [vc678] 1.6.98

### 修复
- vc677 在横屏时把竖屏 `left` 与横屏 `right` 混在同一个窗口，产生 `band=1831`。方向变化时清空窗口，并用上一帧带宽在新坐标系做种子；面板过渡仍保留同坐标系窗口。

### 验证
- 四包门禁、i18n、单测通过；真机下拉/收起与横竖屏待复验。仅本地提交，不 push/tag/Release。

## [vc677] 1.6.97

### 修复
- 面板停留超过 2 秒会让行窗口为空，旋转/收起后的第一拍仍可能塌成 `band=91`。窗口为空时用上一帧已生效的行带做种子，只桥接这一拍，随后仍按新样本收敛。

### 验证
- 四包门禁、i18n、单测通过；真机下拉/收起与横屏待复验。仅本地提交，不 push/tag/Release。

## [vc676] 1.6.96

### 修复
- 下拉通知栏/控制中心过渡时，电池锚点会把其他状态图标筛掉，`right` 从 1067 跳到 1018，旧的行窗口因 `right` 变化立即清空，`band` 塌成 91 再跳回 243/324。
- 行窗口不再按 `right` 变化清空，只按 2 秒时间淘汰样本；过渡期间保留整排宽度，稳定后自然收敛。只影响非面板 ColorOS 状态栏的渐变取色。

### 验证
- 四包门禁、i18n、单测通过；真机下拉/收起与横屏待复验。仅本地提交，不 push/tag/Release。

## [vc673] 1.6.93

### 修复
- vc672 在真机把启动瞬态 `left=670` 永久锁进缓存，band 固定成 401，取色范围偏宽。
- 改为 2 秒滑动窗口：只合并最近 2 秒出现过的 left/right，瞬态会自然过期；744 持续出现时 band 固定，消失超过 2 秒才收缩。仍只影响非面板 ColorOS 状态栏的渐变取色。

### 验证
- 四包门禁、i18n、单测通过；真机 `SIC-ROW2` 待复验。仅本地提交，不 push/tag/Release。

## [vc672] 1.6.92

### 修复
- 修正 vc671 行边界稳定缓存未把更小 `left` 写回的问题；否则缓存仍是 752，下一轮又跳回 319。现在右侧不变时 `left` 单调取最小，`band` 固定。

### 验证
- 四包门禁、i18n、单测通过；真机 `SIC-ROW2` 待复验。仅本地提交，不 push/tag/Release。

## [vc671] 1.6.91

### 修复
- 状态栏图标行成员在一次采集到下一次采集之间会少一组（典型 `left=747 band=324` / `left=828 band=243`），导致整排渐变取色位置反复变化、图标闪烁。
- 非面板 ColorOS 状态栏增加行边界稳定缓存：右侧不变时保留最小 left，右侧变化才重置；只影响渐变取色，不改布局、成员 tint 或电池内部位图路径。

### 验证
- 四包门禁、i18n 与单测通过；真机 `SIC-ROW2` band 稳定性待复验。仅本地提交，不 push/tag/Release。

## [vc670] 1.6.90

### 诊断
- 新增只读 `statusIconCheck.rowTrace`：最近 120 次图标行的 `left/right/band/top/bottom`、电池 anchor/leaf 的 id/资源名/宽高，以及成员 `viewId/res/cls/x/y/w/h`。
- logcat 新增 `SIC-ROW2`，直接显示每次行宽与 anchor/leaf，用于定位 `243x56`/`91x56` band 交替。
- 仅诊断，不改颜色、布局、电池路径或显秒逻辑。

### 验证
- 四包门禁、i18n 与单测通过；真机行 trace 待复验。仅本地提交，不 push/tag/Release。

## [vc662] 1.6.82

### 诊断
- 新增只读 `clockWidth.writeTrace`：每次时钟写入记录 `viewId`、父容器 id、文本与细空格数量、`pin/w/mw/lp/tw`、`fontFeatures`、`digitSpreadPx`、`tnumEffective`，用于定位第三方比例字体下 10~19 秒图标抖动。
- `WRITE-CHECK` 日志同步增加 `viewId`、`parentId`、`pad`。
- 仅诊断，不改宽度补偿、布局、显秒或上色行为。

### 验证
- 四包门禁、i18n 与单测通过；真机 10~19 秒日志待复验。仅本地提交，不 push/tag/Release。

## [vc661] 1.6.81

### 修复
- HyperOS 下拉面板大钟 `big_time · MiuiNotificationHeaderClock` 在旧的候选启用映射中被关掉时，模块会跳过写入，表现为下拉过程不显示秒、完全展开稳定后才显示。
- 仅对 HyperOS 品牌族（Xiaomi / Redmi / POCO）且资源名 `big_time`、类名 `MiuiNotificationHeaderClock` 的面板大钟强制视为启用，忽略旧的禁用记录；其他 ROM、其他候选、动画防抖与显秒/上色逻辑均不变。

### 验证
- 四包门禁、i18n 与单测通过；M154FF 真机复验待用户回传。仅本地提交，不 push/tag/Release。

## [vc660] 1.6.80

### 诊断
- 关键显秒/时钟事件滚动写入 App 内部 `clockEventLog/events.jsonl`，上限 1MB，超出后转存备份；只记录 toggle、set_enabled、secure_observer、task_show、module_start 与时钟触摸/点击，不记录 ping 心跳。
- 用户点现有“下载诊断结果”时，事件日志作为 `clockEventLog` 字段并入同一个诊断文件；不新增按钮，远程用户无需 adb 抓 logcat。
- 仅诊断，不改显秒/上色/点击/手势行为。

### 验证
- 四包门禁、i18n 与单测通过；用户正常使用后导出诊断待分析。仅本地提交，不 push/tag/Release。

## [vc659] 1.6.79

### 诊断
- `clockEventTrace` 新增 MotionEvent 物理字段：pressure、size、touchMajor、touchMinor、deviceId、source/sourceName、flags、pointerCount、motionClass；用于判断显秒被关闭时是真实触摸还是注入事件。
- 同一 MotionEvent 沿 View 树多次进入 `dispatchTouchEvent` 时只记录一次，避免一次触摸被误记为多次点击。
- `clock_tap` 事件附带 `lastMotion` 摘要，保留原有调用栈与坐标热区字段。
- 仅诊断，不改显秒/上色/点击/手势行为。

### 验证
- 四包门禁、i18n 与单测通过；用户复现后导出新诊断待分析。仅本地提交，不 push/tag/Release。

## [vc658] 1.6.78

### 修复
- M154FF 锁屏/AOD 电量数字看不清：根因是模块 `TextView.onDraw()` 的“电池文字”规则在 `charging=false` 时统一写 `0xFF101010`，而 `aod_battery_digital` 也被该规则命中，形成深色字压黑底。
- 新增精准识别 `aod_battery_digital` 的条件，只在 AOD 电量数字上强制白字；状态栏电量百分比、充电百分比、充电闪电、时钟、网速与其他百分比文字仍走原规则。
- 白字在 `onDraw` 每次绘制时写入，避免被系统 AOD 后续刷新覆盖。

### 验证
- 四包门禁、i18n 与单测通过；M154FF 真机复验待用户回传诊断。仅本地提交，不 push/tag/Release。

## [vc657] 1.6.77

### 回退
- 撤销 vc651 引入、vc656 仍保留的锁屏/AOD 电池百分比 TextView 高对比白字+阴影修复线；M154FF vc656 诊断显示 `aod_battery_digital` 仍为 `#FF101010`（textLuma=16、背景 luma=0、屏幕亮度 62），修复线无效。
- 保留 SCREEN_OFF 后延迟抓 AOD、`glyphCandidatesLowAlpha`、`SIC-AOD-TEXT` 等诊断字段，诊断行为不变。

### 验证
- 四包门禁、i18n 与单测通过；仅本地提交，不 push/tag/Release。

## [vc656] 1.6.76

### 诊断
- SCREEN_OFF 后 1.2 秒自动抓一次锁屏/AOD 电池，避免 AOD 数字尚未显示时错过。
- glyphProbe 新增 glyphCandidatesLowAlpha，记录 alpha 200~239 的中性白数字候选，判断 MIUI 数字是否被 vc649 的 240 门槛过滤。

### 修复
- 锁屏/AOD 电池百分比 TextView 在捕获时套用高对比白字+深色阴影；该改动独立，便于无效时撤销。

### 验证
- 四包门禁、i18n 与单测通过；用户手机 AOD 修复效果待复验。仅本地提交，不 push/tag/Release。

## [vc655] 1.6.75

### 诊断
- 锁屏电池 glyphProbe 增加亮度字段：opaque 像素平均 luma、暗/亮像素数、TextView 文字色/文字 luma、ColorDrawable 背景色/背景 luma、系统屏幕亮度与亮度模式。
- DEBUG 构建新增 SIC-AOD-TEXT 日志：当锁屏/AOD 电池百分比 TextView 的 textColor/background 被改动时记录方法、旧值、新值和调用栈，用于定位“谁在改”。
- 仅诊断，不改任何视觉或上色行为。

### 验证
- 四包门禁、i18n 与单测通过；用户手机亮度/改动来源诊断待该用户安装 vc655 后导出复验。仅本地提交，不 push/tag/Release。

## [vc654] 1.6.74

### 诊断
- lockscreenBatteryCheck 的每个候选新增 glyphProbe：只读离屏渲染后统计 opaquePixels、glyphCandidates 与 extractWhiteDigits glyphCount，用来确认锁屏电量数字是否真的在位图里且可被现有字形分离逻辑保留。
- 不改任何视觉/绘制/上色行为。

### 验证
- 四包门禁、i18n 与单测通过；真实锁屏导出诊断确认 glyphProbe 待用户复测。仅本地提交，不 push/tag/Release。

## [vc653] 1.6.73

### 修复
- 修复诊断结果里的 lockscreenBatteryCheck 是旧快照的问题：RUN_DIAGNOSTIC 先回传初始结果，3 秒后重新抓取锁屏并回传第二份 DIAG_RESULT，使快照的 keyguardLocked/坐标/drawHits/tinted 与本次诊断对应。

### 验证
- 四包门禁、i18n 与单测通过；设备 logcat 已出现第二份 DIAG refreshed；App 文件级锁屏快照仍需再点一次诊断复验。仅本地提交，不 push/tag/Release。

## [vc652] 1.6.72

### 修复
- 修复“点运行诊断后锁屏，再亮屏显示诊断超时”的链路：设置页诊断结果接收器原来在 onPause 注销，锁屏导致 Activity pause 后 SystemUI 回传结果丢失。现在接收器保留到 onDestroy，锁屏期间仍能收诊断结果。

### 验证
- 四包门禁、i18n 与单测通过；超时根因已确认：设置页 onPause 注销诊断接收器，锁屏导致结果回传丢失。仅本地提交，不 push/tag/Release。

## [vc651] 1.6.71

### 诊断
- 设置页新增“锁屏电池诊断”段落：显示 lockscreenBatteryCheck 是否可用、快照时间、keyguard/电量/充电状态、候选数量，以及锁屏/AOD 电池候选的 res/cls、坐标、尺寸、drawHits、tinted、pixelStats。

### 修复
- 锁屏/AOD 电量数字高对比度处理：对电池百分比文字设置高对比白色和深色阴影，改善 M154FF 类机型锁屏低电量数字看不清。

### 验证
- 四包门禁、i18n 与单测通过；M154FF 真机锁屏效果仍需该用户安装 vc651 后复验（本机无该机型）。仅本地提交，不 push/tag/Release。

## [vc650] 1.6.70

### 修复
- 充电态高电量数字消失：充电时电池容器 contentDescription 含“充电”，旧 isBatteryBodyIcon() 将电池本体排除，字形提取被跳过，数字与本体一起被渐变压成同色。现改为 isBatteryIcon && !isChargeBoltIconView，仅排除真正的闪电视图。
- 保留 vc649 的 alpha 240 字形阈值，继续避免未充电白色填充被当成数字。

### 验证
- 真实 AC 充电 100% 与真实未充电 100% 截图数字均可见；受控充电/未充电矩阵 100/90/80/30/10 全部有数字；四包门禁、i18n 与单测通过。仅本地提交，不 push/tag/Release。

## [vc649] 1.6.69

### 修复
- 在 vc648 的电池 dispatchDraw 接管基础上，修正 extractWhiteDigits：真实高电量未充电时系统白色填充会被误判为数字并原样画回，形成白横带。诊断实测 opaque=2517、neutral=1882、glyphCount=962（约 38%），将字形 alpha 下限从 200 提到 240，排除实测约 220 的半透明白色填充；真实 255 alpha 数字仍保留。
- 其他状态栏图标、数字颜色、充电闪电、显秒与布局不变。

### 验证
- 真实未充电 80%（AC/USB/Wireless powered=false，status=3）截图白块消失，近白像素 near_white_200=0，数字清楚；四包门禁与 i18n 通过。仅本地提交，不 push/tag/Release。

## [vc648] 1.6.68

### 修复
- 修复 ColorOS16 深色模式未充电电池的白色块：根因是 StatBatteryMeterView 只重写 dispatchDraw()，而模块只挂 draw()，电池 drawHits=0，未充电空槽仍由系统按白色绘制。
- 仅为电池视图类补 dispatchDraw 接管，其他状态栏图标继续走原 draw 路径；不改数字颜色、充电闪电、显秒、布局或渐变行为。

### 验证
- 该版本仅用模拟 28% 验证；用户真实 100%/高电量未充电仍有白块，结论作废。保留提交用于审计。

## [vc637] 1.6.57

### 修复
- 按用户要求把电池未填充条 alpha 从 150 调回约 120/255；填充/描边仍 255，亮度差约 2.1×。数字颜色、充电闪电、显秒、布局不变。

### 验证
- 单测恢复 2× 亮度差下限；四包门禁与 i18n 通过。仅本地提交，不 push/tag/Release。
## [vc636] 1.6.56

### 修复
- 按用户要求试验把电池未填充条 alpha 提到约 150/255，填充/描边仍 255；数字颜色、充电闪电、显秒、布局不变。150 vs 255 亮度差约 1.7×，比 vc635 的 2.4× 更亮但电量条区分度更低。

### 验证
- 单测更新空槽/填充亮度差为 1.5× 下限；四包门禁与 i18n 通过。仅本地提交，不 push/tag/Release。
## [vc635] 1.6.55

### 修复
- 提亮电池未填充条：空槽 alpha 从约 69 提到约 105，填充/描边仍为 255，保留至少 2× 亮度差；系统深色电量数字落在空槽上更清楚。数字颜色、充电闪电逻辑、显秒、布局均不变。

### 验证
- 单测更新空槽/填充亮度差；四包门禁与 i18n 通过。仅本地提交，不 push/tag/Release。
## [vc634] 1.6.54

### 诊断
- 小米/HyperOS 锁屏电池专项：锁屏抓取补加 WindowManagerGlobal 全部窗口根，记录 roots（class/windowType/keyguardWindow/w/h/attached）；每个电池候选视图增加 rootClass、windowType、离屏 pixelStats 和最多 80 个节点的 subtree，覆盖 MiuiBatteryMeterView / MiuiHollowBatteryMeterIconView 等 MIUI 结构。
- vivo/OriginOS 显秒专项：新增 clockEventTrace，记录每次 ACTION_DOWN/UP/CANCEL/POINTER_UP 的坐标、hit、gesture、pendingTap、时钟 rect/hitArea，以及每次 clock_tap toggle 的触发视图、时间、调用栈和 keyguard/panel 状态。
- 仅诊断，不改上色、显秒、布局或重建行为。

### 验证
- 四包门禁与 i18n 通过；仅本地提交，不 push/tag/Release。
## [vc633] 1.6.53

### 修复
- 修正 vc632 未充电态白填充残留：部分 ROM 的白色填充是 17–21px 宽、1–8px 高的扁平横条，宽度低于 vc632 的行阈值，仍会被画成白色。extractWhiteDigits 增加连通块几何过滤：剔除扁平横条、过大/过宽/过高块，只保留高窄的数字笔画；真实数字仍按系统白色保留。
- 闪电视图继续完全跳过字形提取，跟随渐变上色。

### 验证
- 新增单测覆盖扁平白填充横条剔除与高窄数字保留；四包门禁与 i18n 通过。仅本地提交，不推送/不打 tag/不发 Release。
## [vc632] 1.6.52

### 修复
- **充电插拔时电池填充/数字/闪电量层分离**：电池本体不再依赖瞬时的 isDeviceCharging() 决定字形提取；新增 extractWhiteDigits() 只把横向过宽的中性白填充还回渐变遮罩，实心数字笔画继续按系统白色单独画回，避免 vc630 用 split() 把数字误判成填充而与本体同色。
- 充电闪电 ImageView 完全跳过字形提取，直接跟随整排渐变上色，不再常白。

### 诊断
- batteryToggleCheck 的每个候选视图新增 glyphDiag（mode / glyphCount / bolt / charging / at），可直接确认数字层没有被误判。

### 验证
- 新增单测锁定「实心数字保留、宽白填充被过滤、整块白填充不产生字形层」；四包门禁与 i18n 通过。仅本地提交，不推送/不打 tag/不发 Release。
## [vc631] 1.6.51

### 诊断
- 新增电池ToggleCheck：在每秒 ticker 检测充电状态变化，并在诊断时立即抓当前状态；只读记录 charging/status/level/scale/plugged/health。
- 对 battery/numberText/chargeBolt 候选 View 记录 res/cls/text/color/attach/drawHits/mapped/tinted，并用离屏 Canvas 读取系统原始像素，统计 neutralWhite、coloredFill、dimBody、brightBody、最大中性白行宽，用于判断数字白字与电量填充是否被同一提取规则误判。
- 本版只诊断，不改任何上色、字形提取、重建或布局行为。
## [vc628] 1.6.48

### 诊断
- 新增 lockscreenBatteryCheck 专项诊断：运行诊断后会延迟 3 秒只读抓取锁屏/Keyguard 相关电池视图；再次运行诊断并下载即可看到快照。
- 记录电池视图 res/cls/text/parent/x/y/w/h、attached/visibility/alpha、currentTextColor/paintColor/textSize/background、是否 battery/numberText/chargeBolt、是否 insideKeyguard/keyguardWindow、mappedColor/drawHits/tinted、charging/level/scale/keyguardLocked。
- 仅观察，不写删锁屏目录，不修改上色/布局/显秒行为。

### 远程用户步骤
- 打开设置页 → 点「运行诊断」→ 立即按电源键锁屏，等待 3 秒以上 → 解锁 → 再点「运行诊断」→ 点「下载诊断结果」并回传文件。
## [vc627] 1.6.47

### 诊断
- 新增 secondsStateTrace 事件环形记录：记录显秒开关变化的时间、PID、来源（clock_tap / broadcast_set_enabled / secure_observer / task_window / systemui_start / ping）和变化前后值，供远程用户导出诊断文件后判断“谁把显秒关了”。
- 诊断根新增 moduleSecondsKey、effectiveSecondsKey；仅记录事件，不改变显秒/task/Secure 行为。

### 说明
- 该版本面向 OriginOS 5 / Android 15 远程诊断；不依赖 ColorOS17 原生显秒控制器。本地 ColorOS16 导出验证：moduleSecondsKey=1、effectiveSecondsKey=-1，secondsStateTrace 含 module_start/ping_heartbeat 事件，字段正常出现。
## [vc626] 1.6.46

### 修复
- vc625 在 ColorOS16 默认字体上出现初始化一帧 fontSecondsPadCount=1：字体尚未加载完成时误判不等宽。vc626 增加连续 3 帧不稳定门槛，稳定字体立即清零并跳过补偿，确保默认字体零触发。

### 验证
- 四包门禁 vc626 / 1.6.46 全绿，i18n 通过；dist/vc626 归档。ColorOS16 默认字体诊断：digitSpreadPx=0、tnumEffective=true、fontSecondsPadCount=0、fontUnstableFrames=0，零触发。ColorOS15 不等宽字体 12 帧：通知 app 图标位置从原先 15px 级跳变降到最多 1–2px 边缘差异，未再出现左右大跳。仅本地提交，不推送/不打 tag/不发 Release。
## [vc625] 1.6.45

### 修复
- **第三方字体导致通知 app 图标抖动**：在 ColorOS 状态栏显秒路径增加字体能力检测，实测 0~9 的最大/最小数字宽度差；差值≤0.6px 的默认/有效 tnum 字体直接跳过，完全保持 vc616 行为。只有数字不等宽时才对秒数段每个数字补不可见细空格，把 :ss 宽度补到当前字体最大数字宽度，不改 HH:mm、不改前后缀、不改字形、不换字体。
- 诊断 clockWidth 新增 typeface、digitSpreadPx、tnumEffective、fontSecondsPadCount；configSignature 加入字体指纹。

### 验证
- 四包门禁 vc625 / 1.6.45 全绿，i18n 通过；dist/vc625 归档（仅本地提交，不推送/不打 tag/不发 Release）。
- PHK110 / ColorOS15 真机验证：当前字体实测 digitSpreadPx=15、tnumEffective=false，vc625 触发补偿；连续 12 帧 pin 基本恒为 324、tw 基本恒为 293，通知 app 图标包围盒仅 1 帧 1px 差异，秒数抖动基本消除。ColorOS16 零触发复验待设备重新连接。
## [vc624] 1.6.44

### 修复
- vc623 诊断的 notificationAppIcons 采集使用 IdentityHashMap.keySet()，add() 抛 UnsupportedOperationException；vc624 改为 Collections.newSetFromMap(IdentityHashMap)。诊断字段不变，仍不改布局行为。

### 验证
- 四包门禁 vc624 / 1.6.44 全绿，i18n 通过；dist/vc624 归档。PHK110 真机运行诊断下载文件确认 clockWidth 完整输出：text=16:16:44、tw=180、widestTw=210、minWidth=211、layoutWidth=-2、fontFeatures=tnum、cls=StatClock，并采到 notification_icon_area/NotificationIconContainer/StatusBarIconView 坐标；error=null。仅本地提交，不推送/不打 tag/不发 Release。
## [vc623] 1.6.43

### 诊断
- 在 vc616 基线上只增加“时钟宽度/通知 app 图标位置”只读诊断，不改布局行为。运行诊断新增 clockWidth 块：text/baseText/tw/widestTw/minWidth/maxWidth/width/measuredWidth/layoutWidth/textScaleX/fontFeatures/res/cls/statusBarClock/oplus/xiaomi/configSignature/notificationAppIcons。
- configSignature 记录显秒、前后缀开关/模式/位置/位置排版/字号/自定义文字/日期、加粗、字体缩放、横竖屏、12/24 小时制，用于区分“配置变化应重排”和“秒跳不应重排”。
- 本版只收集证据，不修复宽度；用于多机型确认秒数变化与图标位移的因果关系。

### 验证
- 四包门禁 vc623 / 1.6.43 全绿，i18n 通过；dist/vc623 归档（本轮仅本地提交，不推送/不打 tag/不发 Release）。

## [vc616] 1.6.36

### 优化
- **激活检测自动重试**：首次 PING 4 秒无回传后自动再重试 2 次（每次 2.5 秒），共 3 次；只有第 3 次仍无响应才显示黄色「本次开机注入过但 PING 无响应」，避免刚重启 SystemUI 时短暂提示吓到用户。重试期间显示「正在重试检测（2/3）…」。
- 收到 PONG、切走页面或点「重新检测」都会取消未完成的重试，不重复打扰。

### 验证
- 四包门禁 vc616 / 1.6.36 全绿，i18n 通过；dist/vc616 归档。
- PHK110 安装 legacy vc616，root 重启 SystemUI 后设置页收到 `v1.6.36-test.clockprobe`，显示 ACTIVE_YES；自动重试逻辑编译与正常路径验证通过。

## [vc615] 1.6.35

### 修复
- **重启后模块直接加载失败，设置页误报旧版本/未激活**：ClockSecondsModule 的静态字段 QS_HANDLER 在类初始化时就执行 new Handler(Looper.getMainLooper())。LSPosed 在 zygote specialize 早期加载模块类时主 Looper 可能还是 null，抛 ExceptionInInitializerError，整个模块类加载失败，SystemUI 里没有任何 hook。日志现场：ClockSecondsModule.<clinit>(ClockSecondsModule.java:1844) / Attempt to read from field 'android.os.MessageQueue android.os.Looper.mQueue' on a null object reference。
- 改为 qsHandler() 懒初始化：主 Looper 未就绪时返回 null，ticker 等主 Looper 可用后再创建；runQsTicker 与 ensureQsTicker 全部改走懒加载，不再在类初始化阶段创建 Handler。

### 验证
- 修复后必须冷启动/重启手机验证，不能只覆盖安装；LSPosed 日志不应再出现 Failed to load class ... ClockSecondsModule。
- 四包门禁 vc615 / 1.6.35 全绿，i18n 通过；dist/vc615 归档。
- PHK110 真机：root kill 旧 SystemUI（PID 4636→25791）后，LSPosed 不再报 `Failed to load class ... ClockSecondsModule`，设置页收到 `v1.6.35-test.clockprobe` 并显示 ACTIVE_YES。注意该机 `am force-stop com.android.systemui` 不会真正杀掉进程（PID 不变）。

## [vc614] 1.6.34

### 新增
- **激活自检分层判定**：PING 等待从 2.5 秒放宽到 4 秒；超时后读模块心跳二次判定，区分「本次开机从未注入」「本次开机注入过但 PING 无响应（回传延迟/被拦）」「运行版本与已安装版本不一致（更新后未重启 SystemUI）」。后两种用黄色提醒并给出对应处理建议，不再一律红字「未激活」。
- **临时 root 提示**：未检测到心跳时，提示中明确说明「临时 root 重启后 LSPosed 未生效」这一常见原因，并提示检查作用域、安全模式与 modern/legacy 包装反了。
- **激活自检并入诊断文档**：运行诊断会同时输出设置页本地激活自检（状态/心跳/版本/LSPosed API/su/LSPosed 管理器/Build.TAGS），并写入同一份可下载诊断文件；模块未响应时也会生成本地激活诊断文档，用户只需发一份文件，不再需要手动复制。
- **区分「另一个版本仍在运行」**：PONG 现在回传包名；设置页发现回传包不是当前包时，不再误报「旧版本」，而是提示已卸载/切换的另一个版本仍被 SystemUI 持有，需重启 SystemUI 或手机清除。

### 诊断
- 「运行诊断」新增 `activation` 自检块：心跳原文/时间戳/版本/年龄、模块运行版本与 versionCode、LSPosed API level、当前包名与进程名、selfDisabled、设备 Build.TAGS、debug 构建标记。模块未注入时诊断仍会超时，但激活卡会显示心跳判定结果。

### 测试
- 新增 `ActivationVerdictTest` 6 项：PONG 到达、心跳在本次开机后、无心跳、心跳早于本次开机、版本不匹配、四种文案覆盖。

### 验证
- 四包门禁 vc614 / 1.6.34 全绿，i18n 通过；dist/vc614 归档。
- PHK110 真机安装 debug 包，设置页激活检测日志确认 ACTIVE_YES。
- 真机现场抓到修复前的真实场景：设置页已是 vc614，PONG 仍返回 `1.6.32/vc612`（覆盖安装后 SystemUI 未完成重载）；补上 PONG 版本对比后，这类情况会显示黄色「运行的是旧版本」而不是绿色已激活。

## [vc613] 1.6.33

### 发布
- 将 vc612 之后的「隐藏模块桌面图标」与「充电状态电量数字」修复合并为正式版本；代码修复与 vc612 一致，版本号递增用于更新检查与 Xposed-Modules-Repo 同步。

### 验证
- PHK110 真机 `AC powered=true / status=2 / level=100`：重启 SystemUI 后电池内显示白色 `100`，右侧充电闪电保留。
- 四包 versionCode=613 / 1.6.33 正式签名门禁全绿，i18n 通过；dist/vc613 归档。

## [vc612] 1.6.32

### 修复
- **未充电时电量填充条发白/白条、数字发黑**：vc594 把「不透明 + 中性白」像素从电池渐变遮罩里分离，单独按系统白色绘制电量数字。未充电时系统的填充条本身也是白色（真实截图呈横向白条），被同一规则误判为数字，因此填充条绕过整排渐变、显示白色；深色数字不在候选里，反而留在渐变层上变成黑字。充电时填充是绿色、色度高，不会触发该规则，所以问题只在未充电状态可见。
- 分步验证：只加连通块尺寸过滤仍是一整块白填充；再加「整行白色覆盖率 ≥25%」识别填充带后，填充回到渐变遮罩，数字层只保留小笔画。
- **充电状态下电池内电量数字消失**：充电时系统会把电池填充改成绿色/红色，数字仍为白色；旧逻辑把白色数字一起铺成渐变，和电池本体同色后不可见。现在充电时先提取「不透明 + 中性白」的字形像素单独绘制，电量数字始终保留白色；未充电仍走原有填充/数字分离逻辑，不产生白条。

> **覆盖安装 / 更新模块后必须重启 SystemUI 或设备**，否则已注入 SystemUI 的旧模块代码不会退出，状态栏仍按旧逻辑运行；设置项改动不需要重启。

### 验证
- 新增/扩展 StatusIconBatteryGlyphTest：白色宽填充（含被深色数字切成多段的情况）进入渐变遮罩，白色小数字继续单独绘制；单测通过。
- 四包 versionCode=612 / 1.6.32 正式签名门禁全绿，i18n 通过；dist/vc612 归档。
- PHK110 真机：610 原版复现白条/黑字；610 基线 + 仅连通块过滤仍白；610 基线 + 整行覆盖率修正后重启 SystemUI，填充为红色渐变、空槽浅粉、白色数字保留。debug/正式包均已复核。
- 已发布到 GitHub 主仓库：main、注解 tag `v1.6.32`、Release 附件已更新；本次未改 Xposed-Modules-Repo 模块仓库。

## [vc610] 1.6.30-theme-color-sync

### 修复
- **深浅色场景切换时前后缀颜色比系统时间慢一拍**：前后缀颜色 Span 在写入时取 view.getCurrentTextColor()，系统换主题时只改文字色、不重写文本，Span 保留旧色，要等下一次 setText/触摸才更新。现在在状态栏 onDraw 里按视图记录系统文字色，检测到变化就立即重建前后缀 Span（字符相同也重写一次），与时间同帧变色。

### 验证
- 四包 versionCode=610 / 1.6.30-theme-color-sync 正式签名门禁全绿，i18n 通过；dist/vc610 归档。
- 真机深浅色切换对比待对方用户确认。

## [vc609] 1.6.29-unlock-force-mark

### 修复
- **解锁后回补被角色守卫挡掉**：vc608 诊断显示 unlockBefore/unlockAfter 都是 18:44（纯时间），说明回补跑了但没写入——解锁瞬间视图尚未被分类为 writable，applyRedToBaseText 提前返回。现在解锁/亮屏后会按 350ms / 1200ms / 2500ms 重试，普通回补后文本未变时再走一次「仅状态栏时钟 + 文本像时钟」的强制重建（幂等，相同不写）。
- unlockWrote 改为「文本确实变了」才为 true，不再把“尝试过”当成“写入成功”。

### 验证
- 四包 versionCode=609 / 1.6.29-unlock-force-mark 正式签名门禁全绿，i18n 通过；dist/vc609 归档。
- 待对方用户装机后锁屏解锁一次并导出诊断确认 unlockAfter 带日期。

## [vc608] 1.6.28-unlock-diag

### 新增
- **解锁回补现场记录**：模块在 ACTION_USER_PRESENT / ACTION_SCREEN_ON 广播里主动补一次前后缀（vc607），并把这一次的「回补前文本 / 回补后文本 / 是否识别为状态栏时钟 / 是否已启用 / 是否真的写入 / 累计次数」记进诊断。用户手机不在开发者身边时，只要锁屏解锁一次再导出诊断，就能判断是「没回写」还是「写了又被系统洗掉」。
- 设置页【时间前后缀字号】新增「上次解锁回补」一行，直接显示上述结论。

### 验证
- 四包 versionCode=608 / 1.6.28-unlock-diag 正式签名门禁全绿，i18n 通过；dist/vc608 归档。
- 真机锁屏/解锁验证待另一用户导出 vc608 诊断后进行。

## [vc606] 1.6.26-unlock-mark-reapply

### 修复
- **锁屏解锁后前后缀不显示，触摸屏幕才出现**：关闭显秒时，状态栏时钟的 onDraw 只补颜色、不补前后缀；解锁后 SystemUI 重建时钟文本但不再 setText，前后缀会一直缺席到触摸触发 refreshClock。现在状态栏 onDraw 在不开显秒、前后缀开启时走一次幂等的 applyRedToBaseText（文字一致就零 setText），解锁后首帧即补回前后缀。

### 验证
- 四包 versionCode=606 / 1.6.26-unlock-mark-reapply 正式签名门禁全绿，i18n 通过。
- 真机锁屏/解锁复核需用户手动操作确认（锁屏测试只观察，不自动解锁）。

## [vc605] 1.6.25-leading-date-parse

### 修复
- **年月日放在时间前面时前后缀直接消失**：M098FE 的 vc604 诊断显示，时钟文本变成「2026/12/5 18:01」后，解析器 timeLike=false、roleReasons=no-time-text、writable=false——因为 ClockTextParser 要求文本开头就是 HH:mm，前置日期让整串被判成非时钟，模块停止回写，系统一重写文本前后缀就没了。现在解析器会先剥掉前置日期（2026/12/5、12/5、2026年12月5日等）再匹配时间，Parsed.original 仍保留完整原文供前后缀重建。

### 验证
- 新增 ClockTextParserTest 两项：前置日期 + 时间、前置日期 + 时间 + 周后缀；四变体单测通过。
- 四包 versionCode=605 / 1.6.25-leading-date-parse 正式签名门禁全绿；dist/vc605 归档。
- 真机复验待设备重新连接后进行（本次收口时 adb 设备断开）。

## [vc604] 1.6.24-mark-adaptive-color

### 修复
- **时间没上色、前后缀也没上色时，前后缀默认色与时间不一致、不随背景自适应**：旧逻辑在字号小于 100% 时给前后缀套 70% 黑色淡化，和时间不是同一套颜色。现在关闭「前后缀颜色」就完全跟随系统文字色，由系统按背景自适应黑白；开启时仍按用户颜色。

### 诊断增强
- 运行诊断的 markCheck 新增 colorOn / hourColorOn / gradientOn / adaptiveColor / viewTextColor / markColor / followsSystem 字段。
- 设置页【时间前后缀字号】新增「前后缀颜色（跟随系统/自定义、背景自适应开关）」和「系统文字色 / 前后缀实际色」两行，一眼能看出是否同色。

### 验证
- PHK110 真机：mark_color=0、时间渐变关闭、白底时，时间与两行日期同为黑色；诊断回读 viewTextColor 与 markColor 完全一致、followsSystem=true。
- 四包 versionCode=604 / 1.6.24-mark-adaptive-color 正式签名门禁全绿。

## [vc603] 1.6.23-date-gradient

### 修复
- **「年月日」上色退化成固定红色，没跟上时间的渐变**：GradientTextSpan 是 CharacterStyle，不会把 shader 传给 ReplacementSpan 的 draw()，因此自定义两行绘制拿不到渐变。现在由日期 Span 用与时间相同的起止色自建一条渐变（水平方向），实拍日期从绿到紫、与时间同一套色；纯色/淡化场景仍用实色。
- **设置页自定义文字的「时间前面 / 时间后面」输入框点击/聚焦会带动整张卡片倾斜**：把 EditText 加入 PressTiltEffect 的自带反馈控件排除列表，与 Switch / SeekBar 一致；卡片其它区域按压倾斜不变。

### 验证
- PHK110 真机：mark_color=1 + 时间渐变开启时，年月日两行呈绿→紫渐变，时间渐变不受影响；两行与时间保持居中对齐。
- 四包 versionCode=603 / 1.6.23-date-gradient 正式签名门禁全绿，i18n 一致性通过。

## [vc602] 1.6.22-date-align-color

### 修复
- **两行年月日偏低**：日期两行整体中心与时间数字中心对齐（按时间基线偏移计算），不再落在时间下方。
- **年月日不随前后缀颜色上色**：渐变为画笔挂的 shader 会盖住自定义绘制的 setColor；日期的两行绘制先清 shader 再用「前后缀颜色」对应的实色（渐变时取端点色、单色时取首位色），实拍开启后日期与时间数字一起上色。
- **设置页字号滑块上方出现两行相同的字号标题**：删掉重复的 addMarkCaption，只保留滑块行内的那一个。

### 验证
- PHK110 真机：年月日两行与时间居中对齐；mark_color=1 时日期显示红色（时间首位色），时间渐变不受影响。
- 四包 versionCode=602 / 1.6.22-date-align-color 正式签名门禁全绿，i18n 一致性通过。

## [vc601] 1.6.21-mark-persist-stacked-date

### 修复
- **关闭状态栏显秒时，时间前后缀用一会就消失、切一个界面就没了**：另一用户（M098FE / Xiaomi）的诊断里 markCheck.state=ok、loadedPercent=70，但 pick.text 只有 16:56——模块曾写过前后缀，随后被系统重写纯文本丢了。根因是关闭显秒时唯一的回补路径 applyRedToBaseText() 在「没有需要维护的颜色 span」（所有数字位都是跟随系统）时提前 return，把前后缀一起跳过了。现在这条路径也会维护前后缀：文字一致时短路不写，文字被洗掉时立即写回；只有前后缀需要维护时不会误报掉色、也不会触发兜底 ticker。

### 新增
- **「年月日」模式改成两行显示**：按用户给的效果，年份在上（如 2026）、月/日在下（如 12/5），位置仍由「时间前面 / 时间后面 / 前后都有」决定。用 ReplacementSpan 在原有单行行高内画两行，不改变状态栏时钟布局、不受 TextView singleLine 影响；两行日期的实际宽度按单行估算的约 55% 参与槽位缩放。

### 验证
- PHK110 真机（状态栏显秒全程关闭）：t0、t+45s、下拉面板切换后三次截图都保留两行日期，时间按分钟正常走；开关回读 enabled=0 三次均为关。
- 四包 versionCode=601 / 1.6.21-mark-persist-stacked-date 正式签名 2850e82a… 门禁全绿，i18n 245 键通过。

## [vc600] 1.6.20-mark-text-both-sides

### 新增
- **位置新增「前后都有」**：时间前后可同时显示自定义文字，效果为「前面文字 时间 后面文字」。自定义模式下前面取「时间前面」那套、后面取「时间后面」那套；周几 / 时段 / 日期等内置内容只在前面出现一次，不重复两遍。
- **两段文字共用同一个缩放**：按两段总宽度算槽位余量，不会出现前面被压缩、后面不缩（那样看起来像两套字号）。

### 验证
- PHK110 真机：position=2 且 100% 时显示「AB 16:21:10 YZ」，60% 时两段一起缩小；设置页位置三个页签（前面 / 后面 / 前后都有），摘要显示「自定义 · 前后都有 · xx%」。
- 22 种语言新增 settings_mark_position_both；i18n 一致性通过，4 变体单测全部通过。

## [vc599] 1.6.19-mark-text-per-position

### 修复
- **NX741J 等机型「字号调不了大小」**：用户导出的诊断里 `markCheck` 显示 `settingsPercent=140 / loadedPercent=140`（设置确实送到了模块），但 `clockPx=39 / expectedPx=55 / appliedPx=19 / fit=true`——被槽位自适应压回 0.49 倍。根因是这类机型的时钟 View 是 `wrap_content`（NX741J 的 AOSP `statusbar.policy.Clock` 宽 143px、时间本身已占 140px），模块却把「视图当前宽度」当槽位余量，结果任何字号都会被压回原样。现在识别到 `wrap_content` 的时钟就交给布局自己撑开，不再按视图宽度压缩；运行诊断的 `markCheck` 也新增 `wrapClock` 字段，下次一眼能看出是不是这种时钟。

### 新增
- **自定义文字支持「时间前面 / 时间后面」两套**：`自定义` 模式下出现两个输入框（沿用「时间前面 / 时间后面」文案，不新增语言键），各自独立保存（新键 `coloros_clock_seconds_mark_custom_before`，旧键继续作为「后面」），状态栏按当前位置取对应那套；升级前只有一套文案的用户，若当时选的是「前面」会自动沿用旧文案，不会突然变空。

### 验证
- PHK110 真机：`position=before` 显示「早安 15:49:31」、`position=after` 显示「15:49:46 晚安」，两套文案互不干扰；设置页实拍两个输入框与摘要「自定义 · 时间后面 · 71%」。
- NX741J 侧修复需用户装机复验（本次只在本机回归：固定宽度时钟行为不变）。

## [vc598] 1.6.18-size-effect-check

### 修复
- **拖动字号滑块时卡片状态回写把拇指拉回，手感像卡死**：`syncMarkCard()` 在每次应用后都会 `setProgress(mCfgMarkPercent)`，而 `mCfgMarkPercent` 是「上一次已提交」的值、滞后于手指——手指往前拖、代码把拇指拉回，来回拉扯看起来就是卡住，最终值也可能不是手指停下的位置。现在拖动中（`mMarkSizeTracking`）只刷新摘要行，不再回写滑块进度；松手后统一同步。

### 新增
- **运行诊断新增【时间前后缀字号】体检**（用户 2026-12-05 要求「检测字号有没有生效」）：
  - 模块在每次真正写 Span 时记录「时间字号 px / 实际应用 px / 是否被槽位压缩 / 时间戳」，随诊断 JSON 的 `markCheck` 一起回传；
  - 设置页把「滑块设置值 / 模块已用值 / 状态栏时间字号 / 应为 px / 实际 px / 槽位压缩」逐行列出，并给结论：
    - `off`：前后缀总开关关着，字号本来就不会显示；
    - `no_mark`：还没画出附加文字（内容为空或时钟未重绘）；
    - `stale`：模块仍在用旧百分比 → 广播/写盘没到；
    - `mismatch`：百分比一致但实际 px 对不上 → 时钟没按新字号重绘；
    - `ok_fit`：生效，但被状态栏槽位压缩；
    - `ok`：生效。

### 验证
- PHK110 真机（vc598）：用户导出的诊断结果里 `markCheck` 为 `state=ok, settingsPercent=69, loadedPercent=69, clockPx=46, expectedPx=32, appliedPx=32, fit=false`，对应界面文字：「滑块设置 69% / 模块已用 69% / 状态栏时间字号 46px（应为 32px）/ 实际应用 32px / 结论：已生效 ✓」。
- 拖动复测：慢拖 2.5s 存储值 65 → 76 → 89 → 100 → 112 → 124 → 130，松手落盘 130；点按轨道 66 → 121 → 65 同样生效。
- 四包 vc598/1.6.18-size-effect-check 门禁全绿。

## [vc597] 1.6.17-slider-live-tilt-off

### 调整
- **拖动字号滑块时实时生效**（用户 2026-12-05 要求）：原来用 120ms 防抖——连续拖动时每次都被下一次取消，实际是「松手才变」。改为节流：第一次变化立刻提交，之后最多每 60ms 提交一次，节流窗口内的最后一次变化补发一次，保证最终值落盘。真机拖动一次 2.5s，存储值在拖动过程中按 60 → 75 → 89 → 104 → 121 → 133 连续变化，状态栏字号跟着变。
- **滑块不再触发卡片按压 3D 倾斜**（与开关一致）：`PressTiltEffect` 原来只对 `Switch` 跳过整卡倾斜/缩放，现在把 `SeekBar` 一并纳入「自带反馈控件」。真机对照：按住滑块 1s 时整屏只有 9 千像素变化（状态栏秒数与拇指光晕），按住卡片其它位置有 139 万像素变化（整卡倾斜），说明倾斜只对滑块禁用、其它区域保持原样。

### 验证
- PHK110 真机：`input swipe` 慢拖 2.5s 跨越整条轨道，每 250ms 读回 Secure 值持续变化；松手后最终值 122% 已落盘。
- 按压倾斜对照截图（base / 按滑块 / 按卡片）像素差异统计见上。
- 四包 vc597/1.6.17-slider-live-tilt-off 门禁全绿。

## [vc596] 1.6.16-mark-size-slider

### 调整
- **后台文字字号从「正常 / 较小」两档改成滑块**（用户 2026-12-05 要求）：范围 40%–140%，默认停在 **100% = 状态栏时间的字号**；拖动时数值实时显示（如「100%」），停手约 120ms 即生效，不用松手等提交。
- 字号存储从「0 = 正常 / 1 = 较小」改为百分比。升级时旧值自动迁移：0 → 100%、1 → 62%（老用户观感不变）；缺省值改为 100%。
- 前后缀字号依旧**自动跟随状态栏时间的实际字号**：模块每次都读时钟 View 的 `getTextSize()`（真机 PHK110 / 密度 560 实测 46.0px ≈ 13.1sp），再乘以滑块百分比；系统改字体大小后前后缀同步变化。
- 小于 100% 时保留 70% 不透明度淡化（原「较小」档观感）；≥100% 用时间同色。
- 槽位不足时仍然只缩附加文字、时间字号不动（vc593 的秒末位裁切修复保留），并且修掉一个首帧问题：视图还没布局（宽度 0）时不再用 `minWidth` 猜槽位，避免前后缀瞬间被压到 30%。

### 验证
- PHK110 真机：滑块点按 2 处分别写入 64% / 50%，再点左端得到 40%，落盘值随点击变化；把存储值设成 45% / 100% / 130% 后重启 SystemUI，状态栏「周六」随之变小（淡灰）/ 与时间同大 / 明显大于时间，时间本身字号始终不变。
- 设置页实拍：卡片内「字号」一行右侧显示「100%」，下方为滑块，拇指停在 60%（100 在 40–140 区间的位置），摘要显示「周几 · 时间后面 · 100%」。
- 单测新增 `markSizePercent_legacyValuesMigrate`（0→100、1→62）与 `markSizePercent_clampedToSliderRange`（负值/超范围夹紧），并更新原默认值断言为 100%。

## [vc595] 1.6.15-battery-level-kept

### 修复
- **开色后电池看起来永远满电**（用户 2026-12-05 反馈：才 7% 的电量，上色后电池里面却整块填满，关色时只有一小段绿色）。原因是 vc590 为了避免电池比相邻图标浅，把电池所有非透明像素的 alpha 都拉满，空槽和电量填充被压成同一层，铺上同一条渐变后就看不出充了多少。
- 真机实测 `battery_icon_view`（91×56 共 5096 像素）的真实构成：空槽是**白色 alpha 69**（2384 px）、外框描边白色 alpha≈122（129 px）、电量填充是**绿色 alpha≈220**（400 px，如 `#DC69CB73`）、电量数字白色 alpha 255。空槽与填充的亮度都是满值，**只能按 alpha 区分**——先后试过的「按亮度分类」「按色度分类」都会把这颗电池整块判成不透明，实测已排除。
- `StatusIconBatteryGlyph.bodyAlpha()` 改为两档：alpha ≥ 110（外框描边、电量填充）保持 255 满色；alpha < 110（空槽）沿用系统自身的 69/255（约 27%），按比例保留抗锯齿边缘。于是开色后的电量条长短与关色一致，同时边框和填充仍是饱和不透明色，不会回到「电池整块发浅」的老问题。
- 电量数字仍由 vc594 的字形层单独绘制（白色、任何电量都可读）。

### 验证
- PHK110 真机开色：60% 时电池左侧约 60% 是亮粉填充、右侧是暗紫空槽；5%（真实电量）时整块都是暗紫空槽、只剩一小段填充，与关色状态的电量表现一致。
- 逐列亮度剖面：空槽列 67-71、填充段列 88-150，两者差值 ≥2 倍；与关色参考帧的空槽亮度（66-82）基本相同。
- 9 项 `StatusIconBatteryGlyphTest` 更新为真机 alpha 样本（0/34/69/122/220/255），并断言单调与「填充 ≥ 2×空槽」。

## [vc594] 1.6.14-battery-digit-visible

### 修复
- **低电量时开色后电池电量数字消失**（用户 2026-12-05 反馈：约 20% 时上色状态看不见数字、不上色状态可见）。真机实测：ColorOS 把百分比数字直接画进 `battery_icon_view` 位图，本体是 `#45FFFFFF`（alpha 69 的白）、外框描边 alpha 约 153、数字是 `#FFFFFFFF`（alpha 255 的白）——**本体与数字同为白色，只靠 alpha 区分**；电量填充是绿色 `#24B232`。
- 根因是上色口径把 alpha 压平：整排渐变按 alpha 遮罩铺色，vc590 又把电池非透明像素 alpha 拉满、vc478 再把亮字形像素压到 alpha 64，两者叠加后整颗电池（含数字）都落到约 25% alpha。电量高时本体本来就亮，暗数字还能辨认；低电量本体是暗底，数字与背景同色，于是彻底消失。这段 alpha 压缩同时也是「充电时电池整块发浅」的根因。
- 新增 `StatusIconBatteryGlyph`：把「不透明（alpha ≥ 200）+ 中性白（色度差 ≤ 24）+ 不在贴边描边上（内缩 3px）」的字形像素从渐变遮罩里摘出来单独成层，用系统原色（白）画在渐变本体之上；本体仍按 vc590 口径整块上色。若字形像素超过不透明像素的 45%（整颗图标都不透明、无法区分），自动放弃分层、退回原本的整块上色。
- 移除 vc478 的「把亮字形像素 alpha 压到 64」与随之失效的 `isChargingBatteryBodyView`/`isChargingBatteryBody` 死代码；电量数字的 `battery_percentage_view` 不再参与图标上色，保持系统文字色。

### 验证
- PHK110 真机三态截图（开色）：充电 60% → 白字「60」、不充电 20% → 白字「20」、真实电量 7% → 白字「7」；闪电与 WiFi/5G 仍按整排渐变上色。
- 开色 / 关色对照：状态栏纯白像素数 155 / 155（数字像素完全一致，说明数字既没被压透明也没被染色）。
- 新增 9 项单测 `StatusIconBatteryGlyphTest`，样本直接取真机实测色值与 alpha。
- 已知取舍（vc595 已解决）：本次仍沿用 vc590 的 alpha 拉满口径，开色后电池填充段与空槽同为整块渐变，看不出充了多少；vc595 改为按原始 alpha 分档，电量条恢复。

## [vc593] 1.6.13-prefix-suffix-modes

### 新增
- 状态栏时间「时间前后缀」支持四种内容：时段 / 周几 / 年月日 / 自定义，四种模式互斥单选；位置支持「时间前面 / 时间后面」，字号支持「正常 / 较小」。
- 新增「显示颜色」开关，默认关闭。开启后：时间使用渐变时，前后缀与时间共用同一条整排渐变色带；时间为单色时，前后缀自动取时间上色颜色。关闭时保持系统文字颜色，较小档仍按 70% 淡化。
- 年月日改为数字斜杠且不补零（如 2026/12/5），替代原先按当前语言生成的完整长日期。

### 修复与优化
- 前后缀字号改为读取时间实际字号换算：正常 = 与时间同大，较小 = 时间的 0.62 倍；年月日等长前缀只按槽位余量缩小附加文字，时间字号不变、秒末位不裁切（按整串 shaping 实测宽度与可见裁剪区计算）。
- 自定义文字输入改为 150 ms 防抖即时生效，不再等输入框失焦；输入法收起（返回键或点空白）后主动清焦点并隐藏光标，避免退出输入法后光标继续闪烁。
- 页签文案「自定义文字」缩短为「自定义」。
- 真机验证：PHK110 年月日前缀完整显示 2026/12/5 02:51:32，日期与时间处于同一条整排渐变；关闭渐变时后缀取到时间首位颜色；设置页显示「自定义 / 时间后面 / 正常 / 显示颜色」开关。
- 四包门禁：vc593 / 1.6.13-prefix-suffix-modes 四变体各 166 项单测通过、i18n 243 键一致、四包 versionCode=593 且正式签名 2850e82a… 一致；dist/vc593 四个版本化 APK 与构建产物逐字节一致。

## [vc592] 1.6.12-wave-flat-halves

### 调整
- 波浪切割不再使用横向渐变：用户明确要求波浪切割也不要横向渐变。`GradientShaderFactory.waveBitmap()` 从「上半 c0→中点、下半 c1→中点」改为「上半纯 c0、下半纯 c1」，只保留正弦波浪分界；不再有横向渐变、towardWhite 或混合中点。
- 修改落在共享工厂一处：设置页预览、状态栏时间/图标、通知栏、桌面数字时钟等所有使用波浪切割的调用方一起生效；其他 10 种渐变形式不动。
- 验证：用截图端点 #F8325C → #0000FE 做本地渲染，vc591 右端仍变化、vc592 上半纯红下半纯蓝；PHK110 vc592 真机主预览与状态栏实拍确认每位上半同色、下半同色，横向无渐变，波浪分界仍在。四包 vc592/1.6.12-wave-flat-halves 正式签名 2850e82a… 门禁全绿（232 键 i18n、四变体单测），dist/vc592 四个版本化 APK 与构建产物逐字节一致。只本地提交，不推送、不 tag、不发 Release。

## [vc591] 1.6.11-wave-no-fade

### 修复
- 波浪切割渐变从左到右逐渐变浅：共享 `GradientShaderFactory.waveBitmap()` 原来把上下两半各自从端色渐变到 `towardWhite(..., 0.55)` 的亮伴色，右端必然被洗白。现在两半都过渡到两端色的混合中点，仍保留横向渐变和正弦波浪分界，但不再向白色变浅。
- 修改落在共享工厂一处：设置页预览、状态栏时间/图标、通知栏、桌面数字时钟等所有使用波浪切割的调用方一起生效；其他 10 种渐变形式不动。
- 验证：用截图端点 #F8325C → #0000FE 做本地渲染，旧版右端粉白/浅蓝，新版右端饱和紫色；PHK110 vc591 主设置页大预览与状态栏实拍确认右端不发白、波浪分界仍在。四包 vc591/1.6.11-wave-no-fade 正式签名 2850e82a… 门禁全绿（232 键 i18n、四变体单测），dist/vc591 四个版本化 APK 与构建产物逐字节一致。只本地提交，不推送、不 tag、不发 Release。

## [vc590] 1.6.10-gradient-battery

### 修复
- 状态栏图标恢复整排渐变：vc589 误把「电池偶发变浅」判断为渐变中间色问题，改成每个图标纯色；实际整体渐变才是设计。vc590 撤销 vc589 的每图标纯色绘制与图标色标去浅化，恢复 vc588 的整排渐变 shader + DST_IN 遮罩，图标行颜色回到原样。
- 电池偶发变浅的真实根因：ColorOS 的电池本体/充电闪电位图自带半透明填充，整排渐变用 DST_IN 只按 alpha 遮罩，电池整块会与浅色壁纸混成粉白；相邻不透明的 WiFi/5G 则正常。vc590 只对电池类图标的非透明像素把 alpha 拉满，电量数字仍是 alpha=0 的镂空，外形、位置和整排渐变不变；充电态原有的白字缺口逻辑保留。
- 验证：PHK110 真机 vc590 连拍三帧，图标区除网速数字外逐像素一致，电池主色三帧完全相同；电池轮廓/闪电与相邻 5G/WiFi 一样饱和不透明，数字 77 清晰。四包 vc590/1.6.10-gradient-battery 正式签名 2850e82a… 门禁全绿（232 键 i18n、四变体单测），dist/vc590 四个版本化 APK 与构建产物逐字节一致。只本地提交，不推送、不 tag、不发 Release。

## [vc589] 1.6.9-icon-vivid-location

### 修复
- （这条图标结论在 vc590 被纠正：整体渐变不能改，vc590 已恢复；真实变浅根因是电池位图半透明，详见 vc590。）状态栏图标上色有时变浅：图标行沿用时钟的 11 段渐变（红→蓝/绿），过渡中间色饱和度低，细线图标（WiFi、4G、信号）落在中间色上就发粉/发浅；色标里的半透明白色端也会让图标整体变浅。现在图标行色标统一做去浅化（饱和度≥0.70、亮度≤0.95、强制不透明，近白色标改用主色相），并且每个图标改为单色绘制（颜色仍按位置从整排渐变取，图标内部不再做红蓝渐变）。真机两帧采样颜色完全一致。
- 组件定位地址有两个市时只显示一个：vc575 曾为修「金华市 · 义乌市」把两个市合成一个。现按用户要求改回两个市都显示：`PlaceNames.fromApi/fromCache` 保留地级市与县级市，两个不同市会输出「金华市 · 义乌市」，完全相同只显示一次；普通「深圳市 · 龙华区」保持原样。PlaceNamesTest 7 项覆盖。
- 验证：临时注入「金华市 / 义乌市」缓存，绿意组件预览显示「金华市 · 义乌市」；恢复真实缓存后正常。四包 vc589/1.6.9-icon-vivid-location 正式签名 2850e82a… 门禁全绿（232 键 i18n、四变体单测），dist/vc589 四个版本化 APK 与构建产物逐字节一致。只本地提交，不推送、不 tag、不发 Release。

## [vc588] 1.6.8-review-size

### 独立复评后的字号收尾
- 第二轮独立复评（只看真机截图）量化结论：vc587 绿意大时间墨迹高 26.2% 卡高，原版 26.8%；时间/地点行高度比 3.41，原版 3.71；其余项目（无遮挡、表盘间隙、HH:mm:ss 完整性、天气/海岸票）全部通过。
- 修复：绿意大时间设计字号 420→456、宽度约束 1740→1800（设计坐标），时间行顶部 padding 保持设计坐标 150。截图中数字墨迹与原版层级相当，且仍与地点行、右侧天气文字、底部预报圆互不遮挡。
- 验证：四包 vc588/1.6.8-review-size 正式签名 2850e82a… 门禁全绿（232 键 i18n、四变体单测），dist/vc588 四个版本化 APK 与构建产物逐字节一致。只本地提交，不推送、不 tag、不发 Release。

## [vc587] 1.6.7-review-fix

### 独立视觉评审与修复
- 按用户要求重新做独立视觉评审：由只读子代理仅看真机截图、不读源码，对五个组件逐张判定并给出 PASS/FAIL；同时把原版参考图（477×194）与 vc586 绿意卡归一化对比。
- 评审结论：桌面数字时钟、天气时钟、海岸票通过；绿意天气时钟 FAIL——大时间字号实测已达原版约 96%，但时钟整体下移约 15% 卡高，地点行到时钟之间空出约 22% 卡高，数字底边与第一枚预报圆相碰。秋树时钟的刻度出界、留白与小时贴左缘经用户确认属于其多次指定保留的构图，本轮不改。
- 修复：LimeWeatherClockWidgetProvider.applyTextClock() 保持 420 设计字号不变，把时间行顶部 padding 由设计坐标 300 上移到 150。数字墨迹顶/底约占卡高 21%/46%（原版约 20%/46%），与预报圆上沿留出明显间隙，地点行到时钟只留短空档；不再用缩小字号规避遮挡，vc586 的字号恢复不回退。
- 验证：PHK110 真机预览页重新截图确认时钟、地点行、右侧天气区与底部预报行互不遮挡；四包 vc587/1.6.7-review-fix 正式签名 2850e82a… 门禁全绿（232 键 i18n、四变体单测），dist/vc587 四个版本化 APK 与构建产物逐字节一致。只本地提交，不推送、不 tag、不发 Release。

## [vc586] 1.6.6-preview-time-lime-size

### 修复（vc585 反馈）
- 组件预览页第一张「桌面数字时钟」只显示日期、不显示时间：离屏 RemoteViews 里 TextClock 和普通 TextView 都没有窗口可 attach，实测 text 有值、宽高正常、颜色正常，但位图上就是没有字形（只剩背景）。现在预览把当前时间用 Canvas 画成一张文字位图，由同位置的 ImageView（新增 widget_preview_time）承载；桌面路径完全不变，仍由 TextClock 自走。
- 绿意天气时钟的大时间字号比原版明显变小：LimeWeatherClockWidgetProvider.applyTextClock() 调 WidgetTextClock.fitSize(context, 420f, "00:00:00", 1740f * s)，字号测量发生在 420 设计字号下，宽度约束却用了已经乘过缩放比的槽位像素，缩小系数被多除一次缩放比后被压到 MIN_FACTOR（0.55）下限。现在宽度约束同样用设计坐标 1740f，缩小系数回到 1.0。
- 验证：PHK110 真机预览页第一张卡显示 22:55:31（此前只有「12月4日 星期五」）；绿意大时间墨迹高度 144px ≈ 420 设计字号 × 0.43 卡宽比例 × 0.8 完整字高（旧口径被压到 0.55 系数时约 79px，字号恢复约 82%）；位置行墨迹 0.060 卡宽比，与用户原版 0.064 基本一致。

## [vc585] 1.6.5-dial-rotation

### 修复（续 vc584 反馈）
- 去掉秋树时钟多出来的金色秒针：秒针是 vc584 引入的、原设计（vc581）并没有，用户明确反馈「我没这个要求」。现在删除秒针，秒针相关绘制与独立视图全部移除。
- 修复秋树外圈刻度盘不旋转：vc582 为省电把公共服务 ticker 从每秒降成 60 秒，秋树卡片位图不再逐秒重画，外圈秒刻度盘（vc582 起还错用了分钟角）看起来完全静止。现在外圈恢复 vc581 原设计的秒角（每秒 6°、60 秒一圈）、内圈分钟角；公共服务在「秋树在台且亮屏」时恢复每秒 tick 并调用 `AutumnTreeClockWidgetProvider.refreshTime()` 重画卡片位图，其余组件仍由桌面 TextClock 自走、维持 60 秒低频。
- 补齐 vc584 遗漏的 1 秒驱动：`refreshTime()` 恢复 vc581 成熟口径（700ms 去重、screenOn/ids 判断）；`scheduleFastTick()` 恢复 setExact（无精确闹钟权限时降级 set(RTC)）作为兜底。
- 验证：PHK110 真机确认 `dumpsys appwidget` 里秋树 id=29 的 RemoteViews 句柄**每秒变化**（5 次采样 5 个不同句柄），公共服务 isForeground=true，说明卡片位图在逐秒重绘、外圈刻度盘在转；秒针已消失。四包 vc585/1.6.5-dial-rotation 门禁全绿（正式签名 2850e82a…、i18n 232 键、四变体单测）。只本地提交，不推送、不 tag、不发 Release。

## [vc584] 1.6.4-clock-regression

### 修复
- 修复秋树时钟组件在桌面整块消失（回归自 vc582）：根因是秒针用 `ViewFlipper` 自走，`RemoteViews.setBoolean(id, "startFlipping", true)` 会去找 `startFlipping(boolean)`，而 `ViewFlipper.startFlipping()` 是无参方法，桌面 inflate 时抛 `RemoteViews$ActionException: view: android.widget.ViewFlipper doesn't have method: startFlipping(boolean)`，整卡渲染失败（实机日志 `AppWidgetHostView: Error inflating RemoteViews`）。现在秒针改为单张 ImageView，由 App 的 1 秒闹钟驱动刷新，并保留失败降级（无秒针也要把卡渲染出来）。
- 修复绿意天气时钟的时间字号被系统字体缩放二次缩小：vc583 把全部组件的 TextClock 字号改成 sp，但绿意与秋树的字号是按槽位像素算出的设计字号，再被系统 fontScale 缩一次就偏小。现在 `WidgetTextClock.apply()`（排印字号，sp）与 `applyPx()`（设计像素字号，px）分开：桌面数字/天气/海岸票用 sp 跟随系统字体，绿意/秋树用 px 保持设计比例。
- 修复桌面数字时钟的秒数被截断成省略号：`widget_text_clock` 改为 `match_parent` 整行宽，避免在窄槽位里按 wrap_content 被裁掉尾数。
- 修复秋树时钟的小时与分钟数字重叠成一团：`WidgetTextClock` 默认把时间格式设成完整的 `HH:mm:ss`，会覆盖秋树布局里声明的 `HH`/`mm`，导致小时位显示成「20:39:23」、分钟位显示成「39:23」。现在 `WidgetTextClock` 支持按调用方指定格式，秋树小时用 `HH`、分钟用 `mm`。
- 修复秋树时钟的数字与刻度盘错位：刻度盘在位图里先 `translate(-CLOCK_BLOCK_LEFT_X)` 再绘制，圆心实际落在设计坐标 `DIAL_CX - CLOCK_BLOCK_LEFT_X`；而 `TextClock` 是独立视图不吃这个位移，现在两者使用同一基准。
- 修复秋树秒针不可见：秒针原先是独立视图（`ImageView`/`ViewFlipper`），与位图里的刻度盘不在同一坐标系，怎么摆都对不齐。现在秒针直接画进卡片位图，和刻度盘共用同一套坐标，顺时针 6°/秒；1 秒 fast tick 逐秒重画卡片位图驱动走针，与省电规范「1 秒 fast tick 用于刻度圈旋转」的约定一致。
- 秋树每次更新的 RemoteViews 负载从 60 张秒针帧降到 1 张，交付更稳。
- 单测：移除 vc583 的 px→sp 换算护栏（该换算已不再使用），WidgetWideSlotTest 保留 12 项。
- 验证：四包 vc584/1.6.4-clock-regression 正式签名 2850e82a… 门禁全绿（四变体单测、i18n 232 键）；dist/vc584 四个版本化 APK 与构建产物逐字节一致。只本地提交，不推送、不 tag、不发 Release。

## [vc583] 1.6.3-clock-font-scale

### 修复
- 修复五个桌面组件的时间文字偏大（约大 18%）、与状态栏和其它组件字号不一致：根因是 vc582 的 `WidgetTextClock.apply` 接收 sp 语义的字号却用 `COMPLEX_UNIT_PX` 写入，同时调用方把设计像素先乘了 density，等于绕开了系统的字体缩放。努比亚 NX741J 的 `fontScale=0.85`、`density=3.25`，因此文字按 100% 字号渲染、比设计稿大 17.8%。
- `WidgetTextClock.apply` 改用 `COMPLEX_UNIT_SP`，字号由系统按当前字体缩放系数换算；新增 `WidgetTextClock.pxToSp()` 纯函数，供原本以设计像素计算的绿意天气时钟与秋树时钟换算后传入。桌面数字时钟、天气时钟、海岸票直接改传 sp 语义值。
- 不改变任何行为：时间仍由桌面 TextClock 自走、颜色与对比度校正逻辑不变、省电策略不变。
- 单测：WidgetWideSlotTest 新增 2 项护栏（density=1 时 px→sp 恒等、非法密度回退；NX741J 实测 3.25 密度的换算值）。
- 验证：四包 vc583/1.6.3-clock-font-scale 正式签名 2850e82a… 门禁全绿（四变体单测、i18n 232 键）；dist/vc583 四个版本化 APK 与构建产物逐字节一致。只本地提交，不推送、不 tag、不发 Release。

## [vc582] 1.6.2-launcher-clock

### 优化
- 五个桌面组件的时间层改由桌面进程原生的 TextClock 驱动：可见时每秒自走、切走/息屏自动停，不再依赖 App 的秒级闹钟或前台服务推送；状态栏与组件读同一个系统时钟，不存在累计不同步。
- 用户确认的取舍：TextClock 无法承载逐位渐变，时间统一纯色；秋树外环改成分钟一圈，秒针用桌面自带 60 帧 ViewFlipper 自走，不用 App 每秒唤醒。
- 停止五个组件的 1 秒 AlarmManager 与每秒位图推送；刷新服务降到 60 秒低频存活，天气数据仍按小时/回调更新，日期随静态层刷新。
- 新增 WidgetTextClock 共享辅助与格式护栏单测（24/12 小时口径锁定）；布局层桌面数字/天气/海岸票换成 TextClock，绿意/秋树叠加 TextClock。
- 验证：四包 vc582/1.6.2-launcher-clock 正式签名 2850e82a… 门禁全绿（四变体单测、i18n 232 键）；dist/vc582 四个版本化 APK 与构建产物逐字节一致。只本地提交，不推送、不 tag、不发 Release。

## [vc581] 1.6.1-diagnostic-raw

### 改进
- 运行诊断的设备参数采集从「只取 4 个固定键」升级为「保留原始数据交叉验证」：每个组件 dump 全部 AppWidget options 键值（排序输出、超长截断），新增 OPTION_APPWIDGET_SIZES（API 31+ launcher 上报的完整尺寸列表）、AppWidgetProviderInfo 的 minWidth/minHeight/resizeMode/targetCellWidth/Height，用于核对 349×108 上报与截图 333×184 的差异来源。
- 设备信息补读 xdpi/ydpi/scaledDensity、fontScale、getCurrentWindowMetrics 当前窗口像素、厂商/型号/设备/SDK、默认桌面包名与版本；新增 filterSlotLines 纯函数与 2 项单测（只挑槽位键、空输入安全）。
- 背景：vc580 的槽位高度校正基于「截图反推 333×184dp」与「诊断上报 349×108dp」的差异；vc581 用于让用户在同一台机器上直接读到官方 SIZES 与原始 options，验证或推翻该推断，再决定 vc580 是否保留。
- 验证：四包 vc581/1.6.1-diagnostic-raw 正式签名 2850e82a… 门禁全绿（四变体单测、i18n 232 键）；dist/vc581 四包逐字节一致。只本地提交，不推送、不 tag、不发 Release。

## [vc580] 1.6.0-slot-height-correct

### 修复
- 修复努比亚 NebulaAIOS（NX741J）桌面组件整体偏宽、文字被拉伸变形：根因是桌面下发的 OPTION_APPWIDGET_MIN_HEIGHT=108dp 只是可拉伸范围的下限（MAX 为 201dp），组件按 108dp 生成卡片位图后由 fitXY 铺进 launcher 实际渲染的约 184dp 卡片，纵向被拉伸约 1.7 倍（绿意/天气卡片实测 333×184dp、比例 1.81，而上报槽位 349×108dp、比例 3.23）。
- 新增共享纯函数 WidgetScaling.correctedHeight()：上报宽高比 > 2.5 时按目标比例 1.9 反推真实高度（只增不减），五个组件（桌面数字/天气/海岸票/绿意/秋树）在 sizeDp() 统一接入；PHK110 等正常槽位（346×165、比例 2.10 ≤ 2.5）完全不触发，尺寸与渲染零变化。
- 单测：WidgetWideSlotTest 增至 12 项（新增 PHK110 零变化、NX741J 349×108→349×184、只增不减与退化输入三组护栏）。
- 验证：四包 vc580/1.6.0-slot-height-correct 正式签名 2850e82a… 门禁全绿（四变体单测、i18n 232 键）；dist/vc580 四个版本化 APK 与构建产物逐字节一致。只本地提交，不推送、不 tag、不发 Release。

## [vc579] 1.5.9-card-bg-inset-fix

### 修复
- 天气时钟紫卡丢失（努比亚 NebulaAIOS 桌面）：卡片背景原先挂在布局根节点 `android:background`，该桌面不绘制 RemoteViews 根节点背景，导致深紫渐变卡片整块不显示、文字直接压在亮壁纸上（NX741J 截图取样卡片区全是壁纸青色，同 APK 在 PHK110 上为 41,32,110 / 55,40,137 的紫色渐变）。现改为根 FrameLayout 内第一个子 ImageView 承载卡片位图（22dp 圆角 + #241D63→#3B2A91→#6D3FBE 渐变 + 1dp 高光描边），内容内衬移到内容层；与桌面/绿意/秋树/海岸票同一条已验证的位图渲染路径。
- 秋树时钟扁格子不再贴左缘：vc578 用 px=0 重排后「14」与刻度盘距卡片左缘仅约 4.7dp，视觉上像被切掉；现加 8dp 左内衬（WidgetWideSlot.leftInsetPx），日期右锚定不变。
- 桌面数字时钟玻璃卡按真实槽位像素绘制：原来按「设计宽×scale」出图再被 centerCrop 放大裁切，圆角被裁掉、卡片比内容更宽（NX741J 上 300×108dp 的卡被拉到 349×108dp）；现在卡片按槽位 1:1 生成。
- 单测：WidgetWideSlotTest 增至 9 项（新增 leftInsetPx 密度换≤/异常密度回退/永不为负）。
- 验证：四包 vc579/1.5.9-card-bg-inset-fix 正式签名 2850e82a… 门禁全绿（四变体单测、i18n 232 键）；dist/vc579 四包版本化归档并逐字节核对；PHK110 装机确认正常槽位零回归。只本地提交，不推送、不 tag、不发 Release。

## [vc578] 1.5.8-wide-slot-reflow

### 优化
- 扁格子横向重排：依据 vc577 检测包在 NX741J（努比亚，349×108dp，槽位比例 3.23）的实测数据，当桌面下发的槽位明显比组件设计稿更扁（wideFactor ≥ 1.34，共享判定 WidgetWideSlot）时，绿意天气/秋树时钟把内容横向拉开铺满槽位（左缘贴边、右侧组贴右缘，坐标线性重映射封顶 1.8），字号仍按槽位高等比缩放、不变形；天气时钟在扁格子下把主时间字号按宽度富余放大（最多 1.3 倍，仍有列宽收缩保护）。海岸票（1.317）与桌面数字时钟（1.217）在 NX741J 上低于阈值，保持原布局。
- PHK110 等正常槽位（wideFactor ≈ 1.0~1.1）完全不触发重排，渲染路径与 vc577 逐位一致；WidgetWideSlotTest 8 项护栏把 NX741J/PHK110 实测值锁进单测防止阈值漂移。
- 静态位图缓存键升级 v578（绿意 base、天气 bits/time），旧缓存不残留居中布局。
- 验证：四包正式签名门禁通过（578/1.5.8-wide-slot-reflow，2850e82a…，四变体单测、i18n 232 键）；dist/vc578 四个版本化 APK 与构建产物逐字节一致；PHK110 真机确认正常槽位渲染与基线一致。只本地提交，不推送、不 tag、不发 Release。

## [vc577] 1.5.7-device-layout-report

### 新增（诊断）
- 「运行诊断」新增「设备与槽位参数」输出：屏幕分辨率/密度/深浅主题/系统语言/字体实测宽度，以及每个已添加组件的真实桌面槽位（OPTION_APPWIDGET_MIN/MAX_WIDTH/HEIGHT）和按槽位推导的缩放参数（sx、boost、sy、绘制宽高、纵向留白/超出）。用于跨机型排版问题（组件偏宽、文字偏移缩小）的精确定位，替代靠截图反推。
- 新增 `DeviceLayoutReport`（纯采集，无写入、无网络），集成进现有运行诊断 JSON 的 `deviceLayout` 字段，debug 变体可用；新增 `DeviceLayoutReportTest` 5 项纯逻辑护栏（海岸票高瘦槽位留白、boost 封顶 1.2、扁槽位不放大、绿意/秋树同槽不同高、绘制宽不超槽位）。
- 验证：四包正式签名门禁通过（577/1.5.7-device-layout-report，2850e82a…，四变体单测、i18n 232 键）；`dist/vc577` 四个版本化 APK 与构建产物逐字节一致。只本地提交，不推送、不 tag、不发 Release。

## [vc576] 1.5.6-battery-toggle-tint

### 修复
- 修复 G17：关闭再打开「状态栏图标跟随时间颜色」后，电池图标不会立即跟随上色、必须再切换一次渐变形式才生效。根因是 G22 快照重绘先调用 `applyStatusIconGradient()`，后者会把 `sStatusIconPaintedMembers` 覆盖成重建后的新列表，导致“重绘上一轮成员”实际没有覆盖屏幕上的真实电池子 View。
- 在开关接收器中先把切换前成员快照保存到局部变量，显式传给 `repaintPaintedStatusIconRow()`；重绘目标为“切换前快照 + 本轮列表”的身份去重并集，避免旧电池成员被新列表吞掉。
- 新增 `StatusIconRepaintTargets` 纯函数与 4 项单测：旧电池成员保留、新成员保留、空旧快照退化、按对象身份去重且忽略 null。
- 验证：四包正式签名门禁通过（576/1.5.6-battery-toggle-tint，2850e82a…，四变体单测、i18n 232 键）；`dist/vc576` 四个版本化 APK 与构建产物逐字节一致。PHK110（ab8b3a49）modern debug 真机关→开复测：`SIC-TOG on=true prev=false`、`SIC-REPAINT members=7`、电池 dirty 0→2；状态栏电池像素从关态系统绿 `(9,187,27)` 变为开态色带混合 `(122,173,74)`。只本地提交，不推送、不 tag、不发 Release。

## [vc575] 1.5.5-place-one-city

### 修复/优化
- 反地理地点统一只显示「最细的一级市 + 更细区县」：县级市（如义乌）不再出现「金华市 · 义乌市」两个市，改为只显示「义乌市」；有更细行政层级时仍显示「深圳市 · 龙华区」。
- 新增共享纯函数 `PlaceNames.fromApi/fromCache/simplify`，统一繁体地名转简体；三个天气组件不再各自维护不一致的兜底替换表。
- 海岸票、绿意天气、天气时钟的静态位图缓存键同步升到 v575，避免旧地名缓存继续显示。
- 新增 `PlaceNamesTest` 6 项护栏：县级市、县级市带区县、深圳市辖区、无行政层级兜底、旧缓存归一化、繁简转换。
- 验证：四包正式签名门禁通过（575/1.5.5-place-one-city，2850e82a…，四变体单测、i18n 232 键）；`dist/vc575` 四个版本化 APK 与构建产物逐字节一致。只本地提交，不推送、不 tag、不发 Release。

## [vc574] 1.5.4-boost-cap-1.2

### 优化
- 五组件纵向自适应上限 1.6 → 1.2（WidgetScaling.verticalBoost 共享函数，一处生效）：远程用户机型槽位比 PHK110 更接近方形，天气时钟/绿意/海岸票/桌面数字时钟的内容按 boost 放大到 1.6 显得偏肥；收敛后内容相对缩小约 11%，PHK110 原本 1.22 → 1.2 基本不变。秋树无纵向放大，不受影响。
- WidgetScalingVerticalBoostTest / WeatherClockVerticalBoostTest 护栏断言同步改为 1.2 封顶。
## [vc573] 1.5.3-natural-digit-shape

### 修复/优化
- 桌面数字时钟：数字字形保持自然比例，去掉「横向拉伸填满槽位」（此前最多拉到 1.9 倍）。宽槽位（网格列宽更大的机型）不再出现数字被拉宽显肥；宽出来的余量改为字形居中留白。窄槽位仍保留既有压回保护，不会把秒数顶出组件。
- 背景说明：用户远程反馈他机型「组件很宽、选择器无名字」。核查结论：槽位尺寸由各手机桌面以 dp 实时下发（OPTION_APPWIDGET_MIN_WIDTH/HEIGHT），代码按 scale 等比适配，无需按分辨率单独适配；「宽」根因即上述横向拉伸。选择器无名字为该桌面读 label（vc567 已按要求置零宽空格），经确认保持空白不改。
## [vc572] 1.5.2-corner-clip-picker-names

### 修复/优化
- 秋树时钟：整卡合成后统一圆角裁切——背景、日期与每秒重绘的旋转刻度盘都在同一圆角路径内合成，刻度线不再伸出卡片圆角（vc570 只裁了背景，刻度盘裸绘在外）；圆角半径、左移 166 构图与小时边隙保持不变。
- 组件选择器：五个组件的 android:description 从长描述改为短名（天气时钟 / 海岸票 / 绿意天气时钟 / 秋树时钟 / 桌面数字时钟），选择器里只显示组件名，不再显示具体描述；全部复用现有 label 字符串，22 语言自动一致，无新增 key。
- 顺手修复门禁脚本在 Windows/Git Bash 下的 apksigner 探测：SDK 只带 apksigner.bat 且 -x 不认 .bat，增加 .bat 回退；此前因 build-tools 升到 36.0.0 首跑报 apksigner not found。
- 真机验证：PHK110 截图确认秋树刻线在左上/左下圆角处被裁断、不再伸出卡外；选择器五项均只显示短名；四包 572 同签 2850e82a…、i18n 232 键、单测全绿；dist/vc572 四包字节一致；只本地提交，不推送、不 tag、不发 Release。

## [vc571] 1.5.1-adaptive-all-widgets

### 优化
- C 方案机型自适应第二版收尾，五个桌面组件全部接入同一套槽位自适应机制：
  - WidgetScaling 新增共享纯函数 verticalBoost(widthDp, heightDp, designW, designH)：槽位纵横比高于设计稿时返回放大系数（上限 1.6），扁槽位恒为 1；天气时钟改为委托共享函数（行为不变）。
  - 海岸票：整票按 sy = sx × boost 纵向放大（票面背景/沙滩/条码/打孔位高度与全部纵向坐标同步），高大槽位整票铺满不再上下留白；全部位图缓存键混入 boost（v571|bxx|）。
  - 绿意：逐小时行绕圆心等比放大 k = 1 + (boost-1)×0.85（圆圈/图标/小时/温度/虚线起点同步），构图不变内容铺满；缓存键 v568→v571。
  - 桌面数字时钟：字形字号随 boost 放大（boost 经 applyTime 新参数传入，preview 同源）；扁横条槽位保持原样。
  - 秋树/天气时钟沿用 vc570 的圆角遮罩与纵向放大。
- 新增 WidgetScalingVerticalBoostTest 5 项护栏单测（高大 1.21、同比例 1.0、极端 1.6 封顶、非法输入安全、天气委托一致）。
- 四包正式签名门禁通过（571/1.5.1-adaptive-all-widgets，2850e82a…）；PHK110 装机确认绿意/秋树常规槽位无回归、秒数正常；只本地提交，不推送、不 tag、不发 Release。

## [vc570] 1.5.0-adaptive-relayout

### 优化
- C 方案机型自适应第一版（秋树+天气时钟）：
  - 秋树：背景自带抗锯齿圆角遮罩（半径 = max(18, 28×density) px，随槽位密度换算），第三方桌面不再出现直角贴边；ColorOS 再遮罩一次不冲突。背景缓存键 v566→v570 并混入圆角密度。
  - 天气时钟：卡片铺满真实槽位、去掉居中 padding 留白；新增 verticalBoost 纯函数按槽位纵横比等比放大字号/图标/图表（cap 1.6，扁槽位恒为 1），消除近方形槽位的"内容挤上半截"大留白；横向宽度约束保留，字体超宽仍自动缩。
  - 新增 WeatherClockVerticalBoostTest 3 项护栏单测（高大槽位 1.21、同比例 1.0、极端 1.6 封顶）。
- 四包正式签名门禁通过（570/1.5.0-adaptive-relayout，2850e82a…，121+ 单测）；PHK110 装机确认秋树圆角生效、绿意/秋树常规槽位无回归；C 方案第二版（海岸票/绿意/桌面数字时钟）待续。
- 只本地提交，不推送、不 tag、不发 Release。

## [vc569] 1.4.5-widget-labels-hidden

### 优化
- 按 EditHere 标注（①删除「海岸票」②删除全部组件在桌面的名字）：把天气时钟/海岸票/绿意天气时钟/秋树时钟四个 widget receiver 的 Manifest android:label 统一改指已有的零宽空格资源 widget_desktop_label（桌面数字时钟此前已用同一做法）。设置页预览名、WeatherWidgetActivity 标题、LSPosed 模块名不受影响。
- PHK110（ab8b3a49）vc569 装机后桌面立见效果：绿意/秋树组件下方名字消失，launcher 更新包后自动重读 provider 标签，无需重新添加；海岸票/天气时钟未挂载的桌面无可见实例。
- 四包正式签名门禁通过（569/1.4.5-widget-labels-hidden，2850e82a…）；只本地提交，不推送、不 tag、不发 Release。

## [vc568] 1.4.4-lime-dots-to-edge

### 修复
- 绿意逐小时虚线到不了卡片底缘：根因是静态位图只覆盖设计画布等比区域，根布局底部 padding 留白露出背景，虚线在位图边缘被裁。vc568 改为背景按真实槽位 w×h 整幅绘制（圆角 18dp 随比例换算），设计内容平移居中，根布局 padding 归零；虚线终点按可见卡片底缘动态计算（(h-py)/s-6），点数自适应。
- 动态时间层与静态层使用同一平移缩放变换，避免两层错位。
- 静态层缓存键 v567→v568；四包正式签名门禁通过（568/1.4.4-lime-dots-to-edge，2850e82a…）；PHK110（ab8b3a49）真机像素扫描确认最后一枚虚线点 y≈748、卡片底缘 y=750；只本地提交，不推送、不 tag、不发 Release。

## [vc567] 1.4.3-lime-hourly-scale

### 优化
- 按 EditHere 标注（整体变大点 / 温度对准上面时间中间 / 虚线没有到边缘）调整绿意逐小时预报行：圆圈半径 140→158、逐小时图标 150→170 且上移对齐圆心、小时字号 54→60、温度字号 68→74，时间线加粗 6→7。
- 新增 textInkCenter：小时与温度都按实际墨迹包围盒水平居中，修复「24°」因度数符号导致的视觉偏移。
- 静态层缓存键 v560→v567；四包正式签名门禁通过（567/1.4.3-lime-hourly-scale，2850e82a…）；真机截图确认放大与对齐生效（虚线到底缘由 vc568 完成）。

## [vc566] 1.4.2-autumn-dial-left-half-again

### 优化
- 按用户“再移动19左边边缘距离的一半”继续整体左移时钟块：累计平移量 108+58=166 设计px（vc565 的 19 左缘 ≈116，一半为 58）。真机连通域测得“19”左缘 design x≈116→≈64。
- 小时单独右移 60、分钟与金色读点锚定读窗保持不变；时分墨迹 64–285 / 354–504，间距约 69 设计px，无碰撞。日期与背景铺满不受影响。
- 静态层缓存键 v565→v566；四包正式签名门禁通过（566/1.4.2-autumn-dial-left-half-again，2850e82a…）；PHK110（ab8b3a49）modern debug 装机截图确认；只本地提交，不推送、不 tag、不发 Release。

## [vc565] 1.4.1-autumn-dial-left-half

### 优化
- 按用户再次纠正：整个时钟块（双环刻度+金色读点+时分数字）向左平移 108 设计px，即上一版「19」左缘到组件左缘距离（≈217）的一半；平移后小时墨迹从 design x≈217 移到 ≈116，刻度盘圆心从 112 移到约 4，双环恰好约一半被左缘裁切，与参考构图一致。
- vc564 的小时单独右移 60 保留：小时仍与左缘留空隙，且不与分钟碰撞（实测时分墨迹 116–337 / 413–554，间距约 76 设计px）。日期与背景铺满不受影响。
- 静态层缓存键 v564→v565；四包正式签名门禁通过（565/1.4.1-autumn-dial-left-half，2850e82a…）；PHK110（ab8b3a49）modern debug 装机截图确认半露刻度盘与小时空隙；只本地提交，不推送、不 tag、不发 Release。

## [vc564] 1.4.0-autumn-dial-half

### 修复
- 撤销 vc563 的时钟块整体右移 150 设计px：刻度盘恢复 vc562/参考图构图，外环左半藏进组件边缘、只露出约一半；日期、背景铺满与四角圆角均不受影响。
- 保留「小时数字与左缘留空隙」：仅把小时单独右移 60 设计px（HOUR_GAP_X），分钟与金色读点仍锚在原刻度读窗；vc563 实测右移 120 会把小时与分钟挤到一起，因此收至 60。
- 静态层缓存键 v563→v564；真机连通域测量：小时墨迹 design x≈217–436、分钟从 ≈528 起，间距约 92 设计px，小时左缘较 vc562 的 160 右移约 57。
- 四包正式签名门禁通过（564/1.4.0-autumn-dial-half，2850e82a…）；PHK110（ab8b3a49）modern debug 装机截图确认半裁切刻度盘与小时空隙；只本地提交，不推送、不 tag、不发 Release。

## [vc563] 1.3.99-autumn-clock-gap

### 优化
- 秋树时钟：整个时钟块（双环刻度+金色读点+时分数字）向组件内侧平移 150 设计px，「17」数字与左缘留出空隙，不再贴边；外环左侧出血构图保留；日期与背景不动。
- 四角铺满背景（vc562）保持不变。

## 1.3.98-autumn-corner-fix (vc562)

- 复核 vc561 后修正残留问题：vc561 的边缘像素延伸在画布圆角区取到抗锯齿半透明像素，放大后出现浅灰楔形、角部黑线与台阶。vc562 改为分层渲染：背景（天空渐变+雪地）按槽位尺寸整幅绘制铺满 w×h，日期层与动态刻度/时间仍按设计画布等比缩放居中，不再做任何边缘拼接；根背景兜底改透明。
- 秋树缓存键拆分：背景层 `v562|bg|w|h`（尺寸变化才重建），日期层 `v562|date|cw|ch|字体指纹|日期|星期`；版本升至 versionCode=562 / versionName=1.3.98-autumn-corner-fix。
- 验证：PHK110（ab8b3a49）modern debug 装机截图确认四角圆角完整、左右边缘与画布连续、无黑线/楔形/台阶；四包正式签名门禁通过（562/1.3.98-autumn-corner-fix，2850e82a…，全变体单测、i18n 232 键）；只本地提交，不推送、不 tag、不发 Release。

本项目遵循语义化版本。版本号格式 `versionCode-versionName`，与 LSPosed 模块仓库的 Release tag 对应。

## 1.3.97-autumn-edge-fix (vc561)

- 修复秋树时钟桌面组件左右两侧的深紫黑边：vc559 统一等比缩放后画布居中留白，露出布局根背景 #241426 形成黑边。vc561 起渲染输出铺满整个槽位的位图，取画布内侧（避开圆角透明区）四边像素把留白区横向/纵向拉伸填满，四角用对应角像素，根布局不再设置 padding；画布构图、刻度、时间、日期位置与 vc560 完全一致。
- 秋树静态层缓存键 v560→v561；版本升至 versionCode=561 / versionName=1.3.97-autumn-edge-fix。
- 验证：四包正式签名门禁通过（561/1.3.97-autumn-edge-fix，2850e82a…，全变体单测、i18n 232 键）；PHK110（ab8b3a49）modern debug 装机截图确认左右边缘像素与画布连续（左 #3D2939→画布深紫、右 #DD9C8B→画布晚霞、下 #888596 雪灰），黑边消失；只本地提交，不推送、不 tag、不发 Release。

## 1.3.96-font-adaptive (vc560)

- 五个桌面组件字体样式自适应：新增共享工具 WidgetTextFit（实测字形宽度→超槽位按比例缩字号，最低 55%），海岸票大时间/地点徽章/日期/节日/湿度风速/副券温度天气/逐小时行全部按槽位约束；绿意温度天气行与逐小时文字按设计宽度约束、大时间缩放改走统一纯函数；秋树日期星期/小时/分钟/盘面标签按实测缩字；桌面数字时钟与天气时钟缓存键混入字体指纹。
- 全组件位图缓存键 v559→v560；绿意/秋树静态层缓存键混入字体指纹，切换字体样式后旧缓存自动失效并按新字形重绘。
- 新增 WidgetTextFitTest 3 项纯函数单测；四包 vc560/1.3.96-font-adaptive 正式签名 2850e82a… 门禁通过（全变体单测、i18n 232 键）。

## vc559（2026-12-03）— 五个桌面组件统一等比自适应

- 新增 `WidgetScaling` 统一缩放纯函数与单测：五个桌面组件全部按 `min(width/designW, height/designH)` 等比缩放，多余空间通过根布局 `setViewPadding` 居中留白，不再按宽高分别拉伸。
- 海岸票：移除 API31 `setViewLayoutMargin` 依赖，改用 API16+ 的 `setViewPadding` 动态定位；时间、副券、条码、沙滩等静态层缓存键升版 v559，避免复用旧拉伸位图。
- 绿意天气时钟与秋树时钟：静态画布与动态时间使用同一个等比因子，根布局留白居中；缓存键升版 v559。
- 桌面数字时钟与天气时钟：设计画布固定为 250×90dp / 320×150dp，字号、日期位图、天气位图与图表按同一因子缩放；天气静态位图与刷新图标缓存键升版 v559。
- 秒级刷新、700ms 去重、亮屏快闹钟、15 分钟看门狗、省电组件清单与公共服务活动判断均未改动。
- 版本升至 versionCode=559 / versionName=1.3.95-widget-adaptive。
- 验证：四包正式签名门禁通过（559/1.3.95-widget-adaptive，2850e82a…，424+ 单测、i18n 232 键）；PHK110（ab8b3a49）modern release→debug 装机并核对 versionCode=559，桌面两帧 12:40:18→22 数字与海岸票秒数同步，五个组件同源预览均无重叠/挤压；按用户选择本轮未接 65DUBAJFWKWSVGXS，第二台主测机尚未核验。

## vc558（2026-12-03）— 时间后缀恢复经典样式

- 按用户反馈撤回 vc557 的「短日期填充」默认：后缀不再追加年月日（如「周四 · 12/03」），恢复为经典「空格 + 周四/时段」样式，状态栏只显示时间与后缀本身。
- 删除短日期填充分支；Secure 键 `coloros_clock_seconds_mark_layout` 仅保留 0=经典、1=右侧垫片（实验性），默认仍为经典。实测两种模式均无法把图标推近后缀：空白位于 ColorOS 固定时钟槽位之外的图标区，槽内排版影响不到它，属系统布局行为。
- 版本升至 versionCode=558 / versionName=1.3.94-suffix-classic；四包正式签名 2850e82a… 门禁通过（424+ 单测、i18n 232 键）；modern debug/release 双机装机、Secure 键为 null、WRITE 日志为经典后缀，最终保留 debug。只本地提交，不推送、不 tag、不发 Release。

## vc557（2026-12-03）— 时间后缀填满固定时钟槽位

- 修复开启「时间后缀（周几 / 时段）」后，后缀与状态栏图标之间出现大片空白的问题：ColorOS 时钟槽位宽度固定，不能收缩（vc285 曾导致时钟消失），改为在后缀后追加短日期（如「周四 · 12/03」）填满槽位。
- 后缀排版默认改为「短日期填充」；保留经典空格与右侧垫片两种模式，可通过 Secure 键 `coloros_clock_seconds_mark_layout`（0/1/2）切换，并把该键加入 Secure 监听，外部直写后即时重绘时钟。
- 新增后缀排版纯函数单测与默认布局回归断言。
- 真机（65DUBAJFWKWSVGXS）像素测量：经典模式后缀右缘到通知胶囊约 67px，填充模式约 21px；三帧时钟左右边缘一致（69/423），时钟未消失、图标无抖动。
- 四包 versionCode=557 / versionName=1.3.93-suffix-fill，正式签名 2850e82a… 门禁通过；只本地提交，不推送、不 tag、不发 Release。

## vc555（2026-12-02）— 构建与发布审计修复

- 构建门禁：`app/build.gradle.kts` 升至 versionCode 555 / versionName 1.3.91-audit-fixes；所有四个变体（modern/legacy × debug/release）强制使用正式签名，缺少任一 `RELEASE_*` 环境变量时配置阶段直接失败，不再生成 unsigned 包。
- 四包门禁：新增 `tools/verify_four_packages.sh`，统一执行四个 assemble、四个单测任务、i18n 检查、四个 APK 的 versionCode/versionName 与 aapt/apksigner 正式签名指纹校验；CI 与 tag workflow 均调用同一脚本。
- 发布安全：`tools/create_release.py` 改为参数驱动，要求 `--tag --apk --body` 且必须显式 `--confirm` 或 `--dry-run`；发布前校验 tag 与 APK 实际版本、签名证书指纹，移除旧 tag/旧 APK 绝对路径。
- 测试覆盖：`WidgetLayoutCompatibilityTest` 改为 glob 覆盖全部 `widget_*.xml`，并显式包含桌面数字、秋树、海岸票、绿意天气与天气时钟布局。
- 工具可移植性：`tools/check_i18n.py` 固定 22 个 locale 目录并从 README 真实特性表取行数；`tools/regression_tint.sh` 与 `tools/gen_icon.py` 去掉写死绝对路径和占位 SERIAL。
- 文档：README 同步当前版本与门禁说明，省电规范更新到 vc555 当前状态。

## vc554（2026-12-02）— 预览工具条收尾优化

- 刷新天气时状态文案改为「正在刷新天气…」，定位文案只在定位时使用。
- “更新于”改用实际天气抓取时间，不再显示定位时间。
- 天气错误只显示本地化友好提示；状态区固定两行高度，错误时不撑高固定顶部。
- 工具条底色、描边、分隔线也跟随系统主题；按钮补按压 ripple。
- 新增纯函数与单测覆盖 WCAG 对比度与三态颜色；清理废弃的 previewAccent()。

## vc553（2026-12-02）— 工具条图标自适应上色

- 工具条返回、定位、刷新图标改为从主题属性取色，跟随系统深浅主题。
- 图标与文字统一走项目 WCAG 对比度校正，对工具条底色至少 3:1；按下态提高到 4.5:1，禁用态半透明。
- 用 ColorStateList 承载默认/按下/禁用三态，按钮状态变化时自动换色。

## vc552（2026-12-02）— 预览页工具条分栏

- 组件预览页顶部三颗独立按钮合并为一体化工具条：返回段、获取定位、刷新天气用细分隔线分区。
- 刷新段使用青绿色轻强调，保留返回、定位与刷新三个入口及原有重试逻辑。

## vc551（2026-12-02）— 预览按钮与天气重试

- 组件预览页顶部按钮重新排布：左侧新增返回图标按钮，获取定位 / 刷新天气按钮统一胶囊样式。
- 顶部按钮区适配状态栏安全区，避免被状态栏遮挡导致无法点击。
- 刷新天气失败时自动重试 2 次，重试过程显示进度，仍失败后才显示失败原因。

## vc550（2026-12-02）— 设置页与预览页整理

- 状态栏时间加粗开关改为默认关闭。
- 删除「状态栏时间识别名」设置卡、自动检测、自定义规则配置与相关广播/文案；内置时钟识别保持不变。
- 组件预览页：按钮和更新于固定在顶部、组件名称居中、删除“组件预览”标题、按钮改为与其他设置按钮同色；秋树预览按桌面组件做 28dp 圆角裁剪。

## vc549（2026-12-02）— 组件预览补齐海岸票并标注名称

- 组件预览页新增海岸票预览位，沿用 CoastTicketWidgetProvider.buildViews 同源渲染。
- 数字时钟、天气时钟、海岸票、绿意天气时钟、秋树时钟五个预览均显示名称；名称只用于预览页，桌面组件 label 不变。

## vc548（2026-12-02）— 修复息屏待机耗电测试的数据有效性

- standby 补段只调度下一阶段闹钟，重复 alarm 不再重复累计时长。
- 阶段快照中的 <code>interactive=false</code> 也可作为息屏证据，不再只依赖 SCREEN_OFF 广播。
- 请求关闭上色但未真正生效时写入 <code>tint_apply_failed</code>，摘要直接判无效，避免污染 A/B 数据。
- 同步更新省电规范、单元测试与四包门禁；原有亮屏待机与真实使用模式判定不变。

## vc547（2026-12-02）— 耗电测试新增息屏待机模式

- 设置页耗电测试卡新增“息屏待机耗电测试”，按上色段 / 不上色段做熄屏 A/B 对照，每段默认 240 分钟。
- 段末由一次精确闹钟切换阶段、第二次闹钟结束；记录 SCREEN_OFF / SCREEN_ON 快照，有效判定改为不要求亮屏但必须有息屏证据。
- 原有亮屏待机与真实使用模式判定不变；同步补齐 22 语言文案、省电规范、单元测试与四包门禁。

## v1.3.2（正式版 vc355 / 2026-11-19）— 修复 modern 包更新误提示

> 版本关系：正式版 versionCode **355** / versionName **1.3.2**（modern 版为 `1.3.2-api102`）。上一正式版为 v1.3.1（vc354）。本版只修复更新检查，不含功能变更。

### 修复

- **更新误提示**：modern 包版本名带 `-api102` 后缀，旧比对逻辑把第三段 `1-api102` 解析为 0，导致已安装 1.3.1 仍提示「发现新版本 1.3.1」。现在比较前先剥离 `-` / `+` 后缀与 `v` 前缀，数字段只取开头数字；新增回归测试覆盖 `1.3.1` 与 `1.3.1-api102`。

### 升级注意

- v1.3.1 正式版可直接覆盖安装；签名证书不变，SHA-256 仍为 `2850e82a5c4e001eb19e1d4d340bfaca049ebea1abc4f1940c02c8065137b82e`。

## v1.3.1（正式版 vc354 / 2026-11-19）— 冒号自动排版、预览取景框对位、更新检查回退

> 版本关系：正式版 versionCode **354** / versionName **1.3.1**（modern 版为 `1.3.1-api102`）。上一正式版为 v1.3.0（vc346）；本版汇总 vc347–vc353 的改动。

### 主要变化

- **冒号按字形自动排版**：状态栏时间、单色预览、渐变预览统一用当前字体实测的数字 / 冒号字形中心与 advance 计算冒号宽度和抬升，不再依赖写死偏移（vc347–vc350）。
- **单色预览取景框对位**：去掉重复的 `lineLeft` 偏移，取景框准确落在正在编辑的数字上；四角短线缩短、整体高度恢复（vc351–vc353）。
- **更新检查更稳**：GitHub API 限流时增加网页 / Atom 回退，避免误报「无更新」（b23c314）。

### 升级注意

- v1.3.0 正式版可直接覆盖安装；如从测试包覆盖时安装器提示签名冲突，请先备份预设 / 任务，卸载后再装。
- 签名证书不变，SHA-256 仍为 `2850e82a5c4e001eb19e1d4d340bfaca049ebea1abc4f1940c02c8065137b82e`。

## v1.3.0（正式版 vc346 / 2026-11-19）— 从 v1.2 直接跃迁；预设 20 组、内置 4+4、色号框与三项回归修复

> 版本关系：正式版 versionCode **346** / versionName **1.3.0**（modern 版为 `1.3.0-api102`）。上一对外发布的正式版是 v1.2.0（vc249）；v1.3.0 汇总 vc250–vc346 的全部改动，先前的 1.3 / 1.3.4 名称均未对外发布。

### v1.2 → v1.3.0 主要变化

- **预设扩到 20 组**：深色 / 浅色两组各自的上限从 12 提升到 20；「预设已满」提示文案同步改为 20 组（22 个语言目录）。
- **内置默认预设**：首次使用（还没有保存过任何预设）时自动带入深色 4 套 + 浅色 4 套（各 2 渐变 + 2 单色），开箱即有多套可用配色；已有预设的用户完全不受影响，不会被覆盖。
- **色号输入并入编辑行**：16 进制色号框移到「正在编辑：① 起点色 · 浅色模式」同一行右侧，边输边生效，不再需要单独一行。
- **精简描述**：高级设置页顶部与卡片内的说明文字收紧，首屏能多露出一行控件。
- **色号框光标行为**：点击框外或拖动滑杆时自动结束编辑并收起光标，避免光标一直闪在色号中间。
- **关于卡片作者信息**：最下面的「关于」卡片新增作者行「作者：阿不1299」，点击跳转酷安主页 <https://www.coolapk.com/u/609816>。

### 修复

- **单色页预览时间被撑到整屏**：预览光晕是纯装饰层，被测量成整屏可用高度，导致合并卡高达 2300+px、调色盘与我的预设被挤出屏幕。改为固定 96dp 色带后恢复正常（vc336 引入的回归）。
- **色号框删空后不能重新输入**：用户清空色号后「正在输入」标志没有复位，回填逻辑把刚敲的字符整段覆盖，且 7 位长度上限已满，表现为再也输不进去。输入期间改为跳过回填。
- **拖色相滑杆时渐变圆圈不实时变色**：无 WRITE_SECURE_SETTINGS 时写色走广播、由 SystemUI 代写，Secure 回读在当下仍是旧值，圆圈与预览比手指慢一拍。改为写色后先用本地值撑住圆圈与预览，1.2 秒回读窗口结束后回到以 Secure 为准。

### v1.3 开发基线（vc342，内部未发布）— 高级设置页、系统主题、预设与调色板

> 历史内部基线：versionCode **342** / 内部名 v1.3.0（modern 版为 `1.3.0-api102`），未对外发布；其改动已并入上面的 v1.3.0。vc250–vc326 的逐版明细保留在下方 v1.2.0 章节，vc327–vc341 明细见本节末尾。

### 1.2.0 → 1.3.0 主要变化

- **高级设置页**：新增单色 / 渐变双分页，顶部返回与页签合并为固定胶囊；「系统模式自适应」与「预览时间」合并为一张光晕卡，大号实时预览钟编辑即所见；单色页相机取景框按字形墨迹绘制。
- **我的预设**：暗 / 浅两组各 12 颗（v1.3.0 起上限 20 颗），支持保存当前颜色、长按重命名 / 删除、「使用中」徽标与全量管理页；预设保存渐变方向，套用时按记录方向还原。
- **渐变**：采用起点 / 终点双端点，提供 11 种形式——上→下、左→右、象限光晕、颗粒噪点、镀铬金属、斜纹糖果、波浪切割、低多边形、水磨石、二维码、液态水银；旧方向值保留兼容。
- **系统主题**：新增「系统模式自适应」，暗 / 浅两套颜色随系统深色 / 浅色模式切换；高级页可直接切换系统主题（失败回退 Settings.Secure）。
- **自定义任务**：新增「换配色」动作，支持整点 / 每天 / 每 7 天 / 自定义时刻；任务可保存多套渐变并按序轮换，任务编辑页与配色选择页改版。
- **调色板**：HSV 三条滑杆 + 16 进制色号输入（#RGB / RGB / #RRGGBB / RRGGBB）；渐变端点选中后再点一次打开 HSV 调色盘；饱和度 / 明度滑杆渐变随色相重绘。
- **兼容与稳定性**：legacy（Xposed API 82）与 modern（libxposed API 102）双 flavor；ColorOS 16 等宽数字与图标抖动、HyperOS 3 状态栏 / 通知栏时钟、浮窗渐变与居中、预设假成功、浅色页签取色不生效等问题修复；同时安装两版时设置页显示红色提醒。
- **破坏性变更**：按用户要求移除「锁屏时间显秒」功能；双版本只能启用其中一个，避免双份 hook。

### 高级设置页重构（单色 / 渐变分页）

- 高级设置入口拆成「单色 — 高级」「渐变 — 高级」两页（同一 `AdvancedSettingsActivity`，`EXTRA_PAGE` 路由，Manifest 零改动）：单色页 = 逐位 HSV 调色 + 我的预设；渐变页 = 起点 / 终点双端点 + 11 种渐变形式 + 我的预设。
- 新增共享实时预览钟 `SettingsPreviewClock`（首页数字颜色卡与高级页复用），编辑即所见；支持逐位上色与渐变两种模式。
- HSV 取色状态与写入逻辑抽成可复用的 `HsvColorController`；高级页三滑杆保留（色相 × 饱和 × 明度）。
- 「我的预设」标题行右侧常驻「保存当前」「更多 ›」胶囊；暗 / 浅两组横滑，全量管理页（3 列网格、每组上限 12、「使用中」徽标、长按重命名 / 删除、底部虚线保存按钮）。

### 渐变形态（双端点 + 11 种）

- **11 种形式**：上→下、左→右、象限光晕、颗粒噪点、镀铬金属、斜纹糖果、波浪切割、低多边形、水磨石、二维码、液态水银；方向胶囊单行横滑，标题行保留动态 ⇆ 提示。
- **双端点编辑**：渐变页用起点 / 终点两枚圆圈编辑，选中涟漪为双层同心环；端点再次点击直接打开 HSV 调色盘；浅色端点收敛到顶部「暗色 / 浅色」页签。
- **运行时**：`GradientShaderFactory` 统一生成 shader；状态栏、HyperOS 3 退化路径、浮窗 `FloatTimeView`、设置页预览钟共用同一套方向与颜色语义，旧方向值 0..9 保留兼容。

### 测试线 vc327 ~ vc341 增量

**高级设置页**
- 顶部导航固定居中：返回 ‹ + 单色 / 渐变页签合并为一颗铺满整排的胶囊，选中态改为紫色文字 + 底部 2dp 指示线（vc331）；滚动卡片时页签固定不动。
- 「系统模式自适应」与「预览时间」合并为一张光晕卡：标题与问号居中、大号时间、紫红渐变光晕托底，卡片底部裁剪贴近时间（vc336 ~ vc338）。
- 单色页预览时间的相机取景框改为按字形墨迹边界绘制，长度贴合数字、四角完整（vc340）。
- 渐变页起点 / 终点圆圈居中均分，删除 ①② 文字标签；选中涟漪改为双层同心环扩散。
- 预设支持暗 / 浅两组共 12 颗；长按可重命名 / 删除（写盘确认后才提示成功），标题旁「?」说明用法；换配色面板里的单色预设改为 6 段纯色条，不再画成渐变。

**系统主题 / 明暗**
- 新增「系统模式自适应」：页签通过 UiModeManager 切换系统深色 / 浅色（失败回退 Settings.Secure.ui_night_mode），ColorOS 16 真机验证通过。
- 明暗状态收敛为单一 mLightMode 真源（移除 page_night / theme_touched 过渡键），修复进页时页签高亮不镜像、浅色页签调色盘写副键但显示仍走常规键等问题。

**自定义任务 / 换配色**
- 换配色面板：页签选中态加强、勾选徽标与所点胶囊精确对应、单色 / 渐变预设分组展示；移除面板整块深色背景（保留预览背景板随页签切换）。

**调色板 / 16 进制（issue #12、PR #13）**
- 高级设置调色板三条 HSV 滑杆下新增「色号」输入框，支持 #RGB / RGB / #RRGGBB / RRGGBB，输入即时写键并同步预览；饱和度 / 明度滑杆的渐变随色相重绘。
- 渐变端点已选中后再点一次打开 HSV 调色盘；首页卡片拖动不再整卡倾斜（移除 PressTiltEffect 的 applyMove）。

**视觉与交互**
- 渐变方向提示改为动态箭头 ⇆，放在「渐变方向」标题行，不再常驻压住方向胶囊。
- 首页删除「渐变方向」区域，方向选择只保留高级设置页；首页移除「+」自定义渐变入口。

**i18n**
- 新增 settings_digit_hex / settings_preset_saved / settings_preset_full / settings_dir_swipe_hint 等键，22 语言同步；tools/check_i18n.py 增加重复键、XML 良构、代码引用覆盖三道门禁（当前 206 keys，reference coverage OK）。
- 补齐 ar / ja / ko / ru / zh-rTW 与英文同值的存量文案（仅 settings_about_github 品牌名保留英文）。
## v1.2.0（测试线 versionCode 37 ~ 326）— 时分秒逐位取色、预览卡展开取色

> **状态：已发布。** 正式版本 versionCode **249** / versionName **1.2.0**，GitHub tag `v1.2.0`。测试线从 vc37 累积到 vc326，下面按版本记录。

### vc326（明暗自适应稳定性修复：设置页写副键崩溃 + 开关初态）

- **真机崩溃修复（PHK110 / ColorOS15）**：本机模块 App 未被授予 WRITE_SECURE_SETTINGS，设置页浅色页取色直写 `_light` 副键（`Settings.Secure.putString`）抛 SecurityException 连崩三次。三处浅色写入（逐位副键 / 渐变副键 / 渐变预设对）全部改为与常规键同款「直写 try/catch → 广播 SystemUI 代写 → 轮询读键确认」链路（新增 `applyLightConfig`/`verifyLightWrite`），写失败只 toast 不崩页。
- **开关初态修复**：数字颜色卡在 `setContentView` 阶段构建，早于 `onResume` 的 `refreshConfigCache`，`mAdaptiveColor` 在构建时尚未加载 → 已开启自适应的用户重启设置页看到开关关闭、页签消失。构建卡片前的直读块补读自适应开关与 `_light` 缓存。
- 版本 **vc326** / versionName 1.2.0-test.20261113-0115（modern 版带 -api102 后缀）。

### vc325（明暗自适应取色：浅色/暗色背景分别设色，issue #11）

- **需求（issue #11，用户拍板方案 A）**：状态栏时钟在浅色壁纸上用深色数字、深色壁纸上用浅色数字是系统行为；逐位上色后固定色只有一套，浅色背景看不清。给六位数字色各加一套「浅色背景用」颜色，系统按背景明暗自动切换。
- **配置模型**：新增 Secure 键 `coloros_clock_seconds_adaptive_color`（总开关，默认关）；六位各加 `digit_color_N_light` 副键、渐变两端加 `gradient_start/_end_light` 副键。**完全兼容**：副键未设置时回落常规键，「跟随系统」位与自适应开关完全解耦；开关关闭时行为与 vc324 逐字节一致。
- **运行时（ClockSecondsModule）**：渲染时按 `view.getCurrentTextColor()` 的亮度判断底色明暗（系统文字偏暗 = 浅色背景），自适应开启且浅底时改用浅色副键；逐位上色与两条渐变路径（span shader / HyperOS3 退化 FCS 插值）共用同一判定；AUTO 渐变端点在浅底时解析「浅色生效后」的数字色。缓存同批重读，渲染路径零新增 binder。
- **设置页**：逐位颜色卡新增「明暗自适应」开关；开启后出现「暗色 / 浅色」双页签，预设色板、HSV 滑杆、跟随系统圆点在两个页签下分别写常规键 / 副键（浅色页点「跟随系统」= 清除副键回落常规键）；预览即所写。
- **默认色回退**：vc324 曾把默认小时色改为蓝色（#2196F3），用户裁定「本来就有这功能，不用改」，本版回退为红色 #F44336（与 vc323 一致）。
- **i18n**：新增 4 条文案（adaptive_color / adaptive_color_sum / tab_dark / tab_light），22 语言全同步。
- 版本 **vc325** / versionName 1.2.0-test.20261113-0025（modern 版带 -api102 后缀）。

### vc324（默认小时色改回蓝色 + 关闭首批 issue）

- **用户决策**：默认小时色不再是红色 #F44336，改回 Material Blue 500 #2196F3（对应 issue #3 的「标红观感」反馈）。已手动改过色的用户不受影响（Secure 键优先于默认值）。
- **改动**：`ClockSecondsConfig.HOUR_COLOR_DEFAULT` 与设置页色板首位 `HOUR_COLORS[0]` 同步替换；红色仍保留在色板中可手动选择。取色兜底链（`HOUR_COLOR_FALLBACK`/`sFloatHourColor`/`ACTION_SET_HOUR_COLOR` 默认值）全部引用同一常量，无需另改。
- 版本 **vc324** / versionName 1.2.0-test.20261112-2320（modern 版带 -api102 后缀）。

### vc323（悬浮窗时间垂直居中 + 随窗口缩放）

- **用户反馈**：「悬浮时间还有问题，时间没有随悬浮时间窗口大小而变化，一直在上面」（ColorOS 15 悬浮窗）。
- **根因**：vc322 新增的自绘 FloatTimeView 在 onDraw 里用 `getLayout().getLineBaseline(0)` 当基线，那是「行内基线」，不含 TextView 按 Gravity.CENTER 施加的竖直偏移（TextView.onDraw 内部的 extendedPaddingTop + voffset），所以渐变文字被画到视图上沿。
- **修复**：基线改为按视图高度算垂直居中 `(getHeight() - (descent - ascent)) / 2 - ascent`；水平也改为在 padding 内容盒内居中（`cx = (paddingLeft + width - paddingRight) / 2`，色带 sx0 = cx - band/2）。
- **ColorOS16 真机验证**：默认 560×224 窗口下 FLOAT `size=95 band=428`，文字水平居中、垂直居中；拖动左下 ◣ 放大到 762×545 后 `size=145 band=650`，字号随窗口变大（27sp→41sp）、文字仍居中且横向填满，无截断、无块状。
- 版本 **vc323** / versionName 1.2.0-test.20261102-1500（modern 版带 -api102 后缀）。

### vc322（悬浮窗渐变改为自绘 + 多套配色按序轮换）

- **用户反馈**：①ColorOS 15 上悬浮时间（长按状态栏时钟弹出的大号时钟）有颜色但没有渐变；②自定义任务「换配色」里选了多套渐变，到点只应用第一套，不按顺序轮换；另反馈任务列表/编辑页只显示一套渐变、仍在显示单色。
- **根因 1（浮窗无渐变）**：浮窗走的是 GradientTextSpan 的 shader，而该 shader 在「居中排版」的视图里色带原点会整体漂移（ColorOS 15 偏一个文字宽、ColorOS 16 又不同），色带落到文字范围之外，只画出几块纯色。设置页预览卡的 GradientTimeView 早就记录过同一现象。
- **修复 1**：新增 FloatTimeView extends TextView，改为自绘渐变（band=measureText、baseline 取 Layout 第一行基线、LinearGradient 用 CLAMP、支持水平/竖直/对角三种方向、先取 clipBounds 再 translate 后 drawText），不再依赖 span 的 shader 坐标；浮窗渐变统一走这条路径，非渐变时 clearGradient()，原 span 路径保留为兜底。
- **根因 2（不轮换）**：轮换下标 sSchemeTick 只存在内存里，SystemUI 一重启就归零，所以每次都从第一套开始；同一分钟内的多次 tick 还会重复进位。
- **修复 2**：新增 Secure 持久化键 coloros_clock_seconds_scheme_state（{\"任务id\": [下一套下标, 上次应用的分钟桶]}），applyTaskColors 按分钟桶去重，取当前下标对应的渐变端色应用，再写回 (下标+1) 与当前分钟桶，SystemUI 重启后继续从上次位置轮换。
- **真机验证（ColorOS 15 / PHK110）**：长按状态栏时钟弹浮窗实测「14:18:06」为橙→粉→紫连续渐变，无块状无反向；把任务触发临时改到 14:30 并预置下标=1，到点后 gradient_start/end 变为该任务第 2 套（0xffe94f8c→0xff164fa3 粉→靛蓝），状态写回 [2, 分钟桶]，状态栏实拍即为粉→靛蓝渐变，确认按序轮换生效。验证后已把该任务触发恢复为「每天 00:00」、删除测试用状态键、恢复原渐变端色。
- **顺带确认**：vc321/322 上任务列表行与编辑器已只画渐变胶囊（每套一条 40×14dp 胶囊），不再出现单色圆点；用户截图里的单色显示属旧版本现象。
- 版本 **vc322** / versionName 1.2.0-test.20261102-1430（modern 版带 -api102 后缀）。

### vc321（ColorOS 状态栏图标左右抖动修复）

- **现象**：ColorOS 显秒后，状态栏时钟右侧的通知图标每秒左右抖动一下。
- **根因**：侧边图标跟随的是时钟**文本的实际渲染宽度**，而不是 View 宽度——即使 setMinWidth 把 View 钉死，比例数字（每个数字宽度不同）仍让文字墨迹宽度每秒变化十几像素；而 StatClock 覆写了 getMaxWidth/onMeasure，setMaxWidth 也无效。
- **修复**：ColorOS 分支在 setMinWidth 之后追加 applyTnumKeepingExisting(view)（等宽数字，宽度恒定）与 setTextScaleX(0.92f)（整体压缩 8%，收回 tnum 多出的宽度）。
- **实测**：连续 10 帧里图标位置一帧未动；时钟墨迹总宽 188px（修复前每秒在 348~361px 间摆动）。
- 版本 **vc321** / versionName 1.2.0-test.20261102-1358（modern 版带 -api102 后缀）。

### vc316~vc320（图标抖动排查中的中间版本）

- 依次尝试：钉住 View 宽度（无效，图标跟文字墨迹走）；给秒单独挂 MetricAffectingSpan 设 tnum（会污染整串 paint，测量值每秒漂移）；在字符串尾部补不同宽度的细空格把宽度补成定值（抖动从 13px 降到 4px，精度不够）。这些方案最终被 vc321 取代，仅作记录。
- 版本 **vc316~vc320** / versionName 1.2.0-test.20261102-1xxx（未单独发布）。

### vc315（双版本共存强制提醒）

- **背景**：vc311 起的 legacy（API 82）与 modern（API 102）是两个不同包名，可以同时安装。但两份都会 hook `com.android.systemui`，每秒各写一次时钟文本 → 时间闪烁、颜色来回跳、秒数看起来卡住，用户很难判断是模块 bug 还是装重了。
- **实现**（`ModuleSettingsActivity`）：新增 `buildDualInstallCard()`，在设置页最顶部（激活状态卡之前）渲染一张常驻红色提醒卡：标题「⚠ 同时安装了两个版本」、正文给出另一个版本的包名与后果说明，并提供「卸载另一个版本」（`Intent.ACTION_DELETE` 调系统卸载页）与「已卸载，重新检测」两个按钮；打开设置页时另弹一次 `Toast` 长提示。卡片不可关闭，只有对方包真的卸载后才会消失。
- **包可见性**：Android 11+ 查不到未声明的包，`app/src/main/AndroidManifest.xml` 增加 `<queries>` 声明 legacy 与 modern 两个包名（`aapt2 dump xmltree` 已确认合并进 APK）。兄弟包名由 `siblingPackage()` 按 `BuildConfig.APPLICATION_ID` 是否以 `.modern` 结尾推导。
- **验证**：两个 flavor 均 `BUILD SUCCESSFUL`、`javac` 0 error，APK 内 versionCode 315 且 `<queries>` 已合并。⚠️ 真机验证未做（2026-11-02 11:13 本机测试设备掉线，`adb devices` 为空），需在同时装两个版本时确认红色卡片与 Toast 是否出现、「卸载另一个版本」能否调起系统卸载页。
- 版本 **vc315** / versionName 1.2.0-test.20261102-1113（modern 版带 -api102 后缀）。

### vc314（HyperOS 渐变降级路径补冒号光学抬升）

- **用户反馈续**：vc313 修了单 0 与字形特性后，仍需处理「冒号下移」。根因是 HyperOS 上 GradientTextSpan 会被系统吞掉（用户日志实测该视图 fcs=0 grad=0），我们降级到 FCS 逐字符插值：数字各成一个 run，冒号被单独切出来画在基线上，比整串一个 run 低约 0.11em。
- **修复**：applyGradientAsForeground() 里遇到冒号也补一个 ColonLiftSpan（与逐位上色路径一致的光学抬升），不再只对数字上色。
- **ColorOS16 回归**：状态栏 WRITE-CHECK: fcs=1 grad=1 cls=StatClock stored=[02:05:37 凌晨]，设置页版本 314 正常显示，渐变与秒跳动无异常。
- 版本 **vc314** / versionName 1.2.0-test.20261102-0204（modern 版带 -api102 后缀）。

### vc313（小米 HyperOS：小时补前导零 + 保留系统字形特性）

- **用户反馈**（小米 24069RA21C / HyperOS 3.0.305，反馈包 LSPosed_20261102_005602）：①状态栏小时只显示一个 0（手机系统自己显示 00）；②冒号位置下移、数字不圆润，怀疑深色模式导致。
- **根因 1（单 0）**：小米 statusbar.policy.Clock 交给我们的系统文本本身不带前导零（日志实测 text=[0:53]），我们直接拼秒就变成 stored=[0:55:00]，状态栏就只剩一个 0。系统自己显示 00:54 是它内部另做了补零，我们拼秒后没有补回。
- **根因 2（不圆润 / 冒号变方）**：vc302 为修 issue #10 的宽度抖动，对小米时钟直接 setFontFeatureSettings("tnum")，这是覆盖式写入，把 MIUI 自己设置的字形特性（圆角数字、冒号字形等）整个抹掉了。
- **修复**：新增 applyTnumKeepingExisting(TextView)——读取 getFontFeatureSettings()，已含 tnum 则跳过，否则在原有特性后追加 ,tnum；configureQsClockView() 与 configureClockView() 的小米分支改用该方法（ColorOS 分支同样受益）。新增 padHourIfNeeded(String)——第一个冒号在下标 1 时前面补 0，用于 writeTime()、writeMinuteOnly()、applyRedToBaseText() 与 forceReapplyColors() 四处所有拼时间文本的位置，保证显秒/不显秒/掉色重补三条路径一致。
- **ColorOS16 回归**：状态栏 WRITE-CHECK: fcs=1 grad=1 cls=StatClock stored=[02:02:04 凌晨]，渐变与秒跳动正常，两处 tnum 调用改为追加式后无异常。
- 版本 **vc313** / versionName 1.2.0-test.20261102-0159（modern 版带 -api102 后缀）。
- ⚠️ 小米 HyperOS 3 待真机复验：重点看小时是否恢复两位 00、数字圆润度与冒号位置是否回到系统原生。

### vc312（modern 版「模块未激活」修复：回传广播的模块包名）

- **现象**：modern（API 102）版功能其实正常（状态栏与下拉面板都在跳秒、有颜色），但模块设置页顶部一直显示「未激活（请在 LSPosed 勾选系统界面后重启）」。
- **根因**：`ClockSecondsConfig.MODULE_PACKAGE` 硬编码为 `io.github.kelebao.colorosclockseconds`，SystemUI 回传 PONG / 主动回包（`res.setPackage(...)`）都用它定向发送。modern flavor 的 applicationId 带 `.modern` 后缀，于是广播发给了不存在的旧包名，设置页永远收不到 PONG → 判定未激活。
- **修复**：`MODULE_PACKAGE` 改为 `BuildConfig.APPLICATION_ID`（构建期真实包名，legacy / modern 各自正确）。5 处 `setPackage` 与权限自检同时受益。
- **验证（ColorOS16，modern vc312）**：设置页顶部不再出现「未激活」卡片（已激活时整卡隐藏），预览卡与开关正常；状态栏实拍 `00:45:40 凌晨` 跳秒且渐变上色。
- 版本 **vc312** / versionName `1.2.0-test.20261102-0042`（modern 为 `...-api102`）。

### vc311（双版本发布：legacy Xposed API 82 + modern libxposed API 102）

- **新增 productFlavors**：`legacy`（老框架，入口 `assets/xposed_init`，`compileOnly de.robv.android.xposed:api:82`）与 `modern`（libxposed，入口 `META-INF/xposed/java_init.list` + `module.prop`（minApiVersion/targetApiVersion=102、staticScope=true）+ `scope.list`，`compileOnly io.github.libxposed:api:102.0.0`，`applicationIdSuffix ".modern"`、`versionNameSuffix "-api102"`，可与旧版并存）。
- **业务代码零改动**：modern flavor 内置 `de.robv.android.xposed.*` 兼容 shim（`XposedBridge` / `XC_MethodHook` / `IXposedHookLoadPackage` / `XC_LoadPackage`），把 `hookAllMethods` 与 `before/after` 语义翻译成 libxposed 的 `Hooker` / `Chain`；`ModernEntry extends XposedModule`，在 `onPackageLoaded` 里构造 legacy 形状的 `LoadPackageParam` 调用 `ClockSecondsModule.handleLoadPackage`，因此 4300 行业务代码两个 flavor 共用一份。
- **ColorOS16 真机验证**：modern 包在 LSPosed 管理器显示 **「API 102」** 徽章（版本 `1.2.0-test.20261101-2351-api102 (311)`）；状态栏 `WRITE-CHECK: gradientOn=true fcs=1 grad=1 cls=StatClock`、下拉面板 `cls=OplusQSClock grad=1`，日志标签为 `io.github.kelebao.colorosclockseconds.modern`；legacy 包同样 `fcs=1 grad=1`。
- **产物**：`app/build/outputs/apk/legacy/debug/app-legacy-debug.apk`、`app/build/outputs/apk/modern/debug/app-modern-debug.apk`。两版包名不同可同时安装，但**只应启用其中一个**，否则会双份 hook。
- **注意**：modern 版要求框架支持 Xposed API 102（LSPosed 1.9.x 之后的新版）；老框架用户请装 legacy 版。构建脚本的 `testDebugUnitTest` 因 flavor 歧义改为 `testLegacyDebugUnitTest`。
- 版本 **vc311** / versionName `1.2.0-test.20261101-2351`（modern 版带 `-api102` 后缀）。

### vc310（锁屏时钟误接管修复 + 收起动画判定改为看屏幕位置）

- **锁屏时间被改（vc304 起就存在）**：HyperOS 的锁屏 / AOD 玻璃时钟 `com.miui.clock.MiuiTextGlassView`（资源名 `time_view` / `colon_view`）的祖先链同样经过面板容器，`isInsideShade()` 判定为真，于是被 vc304 的 `isXiaomiShadeClock()` 当成面板大钟接管了。用户日志 `LSPosed_20261101_215726` 里 `cls=MiuiTextGlassView` 有 142 次 `WRITE-CHECK`，另有 `XIAOMI shade clock: time_view|com.miui.clock.miuitextglassview` 记录，即为证据。
- **修复**：`isXiaomiShadeClock()` 增加两道排除——类名含 `miuitextglassview`，或新增的 `isInsideKeyguard(view)` 为真（祖先链类名含 `keyguard` / `bouncer` / `lockscreen`）。锁屏时钟从此不再被接管。
- **收起动画仍抖动**：vc309 只按「宽度变化」判动画，但 MIUI 收起是把大钟**整体平移 + 缩放**飞回状态栏，缩放不改变 `getWidth()`，所以判不出来、动画期间仍在每秒写入。`isQsClockAnimating()` 改为同时追踪屏幕位置 `{w, x, y, time}`：`dw > max(8, prevW/10) || dx > 2 || dy > 2` 且距今 <1.5s 即判定动画中，`writeTime()` 对面板时钟直接跳过。
- **ColorOS16 实测**：状态栏 `fcs=1 grad=1 cls=StatClock` 不变；下拉/收起操作后无异常；无新增崩溃。
- 版本 **vc310** / versionName `1.2.0-test.20261101-2215`。
- ⚠️ HyperOS 3 待真机复验：重点看新日志里 `cls=MiuiTextGlassView` 的 `WRITE-CHECK` 是否归零、收起动画是否还平移抖动。

### vc309（面板大钟：等宽数字 + 收起动画期间跳过写入）

- **现象**：用户反馈（HyperOS 3）下拉面板上拉收起、大钟缩小飞回状态栏位置的过程中，时间「向右抖、变长」。
- **根因**：①面板大钟此前没有切等宽数字（`configureClockView` 只处理状态栏时钟），比例字形下秒位每秒变化会让文本总宽每秒变化，动画每帧都要重新测量 → 抖动 + 位移（与 issue #10 同源）；②收起动画期间我们的每秒写入会让动画不断重新测量布局。
- **修复**：新增 `configureQsClockView()` 给面板时钟（含 HyperOS `big_time`）一次性设置 `setFontFeatureSettings("tnum")`；新增 `isQsClockAnimating()`（宽度变化 >10% 且距上次采样 <1.5s 判定为动画中），`writeTime()` 对面板时钟在动画期间直接跳过写入。
- **ColorOS16 实测**：状态栏 `fcs=1 grad=1` 不变；下拉面板 `cls=OplusQSClock stored=[21:35:33] grad=1 spannable=true`（tnum 生效、渐变正常）；全量日志 `FATAL` 计数 0。
- 版本 **vc309** / versionName `1.2.0-test.20261101-2134`。
- ⚠️ HyperOS 3 收起动画待真机复验。

### vc308（澎湃OS3 大钟排版修复：系统文本尾随空格）

- **现象**：用户装 vc307 后澎湃OS3 的通知栏大钟已经显秒、也有颜色了，但「排版没挨着」——数字、冒号之间断开。
- **根因（日志实证）**：HyperOS 的大钟（`MiuiNotificationHeaderClock`，资源名 `big_time`）系统给的文本自带**尾随空格**，日志里 `stored=[20:50 :35]`。`toHourMinute()` 只截「第二个冒号之前」，没有清理首尾填充字符，于是 `"20:50 " + ":35"` 拼成了 `20:50 :35`，冒号被空格顶开。状态栏时钟（`MiuiClock` / `policy.Clock`）的文本没有这个问题，日志里是干净的 `20:51:19`。
- **修复**：`toHourMinute()` 先去掉首尾填充字符（空白、不换行空格 U+00A0、零宽空格 U+200B、ZWNJ/ZWJ、BOM），新增 `isClockPadding(char)`；再做原有的「截到第二个冒号之前」逻辑。其它 ROM 无填充字符，行为不变。
- 版本 **vc308** / versionName `1.2.0-test.20261101-2104`。ColorOS16 实测状态栏仍为 `fcs=1 grad=1`，文本不变。
- ⚠️ 澎湃OS3 大钟排版待真机复验。

### vc305 / vc306 / vc307（按用户反馈日志修正澎湃OS3：大钟识别 + 渐变被吞自愈）

- **确认用户日志来自 vc303**：反馈包 `LSPosed_20261101_201050` 里 `XIAOMI` 关键字计数为 0（vc304 在小米上必然打印 `XIAOMI class missing` / `XIAOMI reapply hook`），设备为 Xiaomi/Redmi、HyperOS `OS3.0.305.0.WNPCNXM`(Android 16)。
- **大钟的真实身份（日志实证）**：`TIMETV: big_time | com.android.systemui.statusbar.views.MiuiNotificationHeaderClock` 与 `TIMETV: big_time | com.android.systemui.statusbar.views.MiuiClock`。vc303 的识别规则里 `big_time` 一条都不匹配 → 大钟既不显秒也不上色，这正是用户说的「通知栏时间不变色不显秒」。vc304 猜的 `NotificationShadeFakeStatusBarClock` 在该机型上不存在，已删除；改为按**资源名 `big_time`** 认定（不依赖各版本不同的容器类名），并新增 `MiuiNotificationHeaderClock`、`MiuiStatusBarClockController` 两个真实类到补色列表。
- **渐变被吞（日志实证）**：`gradientOn=true` 的 69 次写入里 43 次 `grad=0`，而且是「先好后永久失败」——MiuiClock 连续 29 次丢失、policy.Clock 连续 13 次丢失；同一次写入里 `ForegroundColorSpan` 始终存活（`fcs=1`）。洗 span 的混淆类这一版叫 `android.util.FleirkClaFlurlr`（上一版是 `android.hardware.Pailrk`，逐版本随机），故不硬编码，只挂稳定的 `updateTime` / `updateClock` 入口。
- **两级自愈**：①每次写入后若渐变 span 没留住，先**原地重写一次**（日志显示同一秒重写往往能留住）；②连续 5 次仍丢失才把该视图标记为「渐变不可靠」，改走 `applyGradientAsForeground()` —— 用 `ForegroundColorSpan` 按字符插值做分段渐变，FCS 在所有 ROM 上都能存活，保证颜色一定出现。
- **vc306 修的回归**：vc305 首次实现是「一次丢失就永久降级」，导致 ColorOS16 也被误判（`fcs=7 grad=0`，真渐变变成 7 段 FCS）。vc306 改为连续 5 次 + 重写重试 + 未布局/不可见时不计数。
- **ColorOS16 真机实测**：vc305 复现了上述回归；vc306/vc307 恢复 `WRITE-CHECK: gradientOn=true fcs=1 grad=1 cls=StatClock`、无 `GRADIENT-MISS` 日志、写入频率仍为每秒 1 次（无额外开销）。
- 版本：vc305 `1.2.0-test.20261101-2037`、vc306 `20261101-2041`、vc307 `20261101-2043`。
- ⚠️ 澎湃OS3 仍待真机验证：需要用户装 vc307、打开「通知栏时间跟随状态栏」，再回传日志；关键看 `XIAOMI shade clock`（大钟是否被识别）、`GRADIENT-MISS`（渐变是否降级）。

### vc304（澎湃OS3：状态栏小钟 + 通知栏大钟双修）

- **状态栏小钟（HyperOS 3）**：新增 `installXiaomiClockReapplyHooks()`，对 `statusbar.policy.Clock#updateClock`、`statusbar.views.MiuiClock#updateTime` 等「系统本轮刷新结束」的方法挂 after 补色。之所以不再只靠 `setText` 的 after：HyperOS 3 的混淆类 `android.hardware.Pailrk` 会在 `TextView.setText` 之外再把 CharSequence 重建成纯 String，setText 结束那一刻颜色已被洗掉。
- **通知栏大钟（HyperOS 3）**：新增 `isInsideShade()`（沿祖先链判断视图是否位于下拉面板/控制中心内）与 `isXiaomiShadeClock()`，把 HyperOS 的通知栏大钟纳入既有面板时钟通道 —— 与状态栏同样显秒、同样走逐位取色/渐变；并 hook `NotificationShadeFakeStatusBarClock#updateHeaderColor`（HyperCeiler 强制大钟着色的同款入口），在系统重新着色之后再补一次。
- **补色范围放宽**：`forceReapplyColors()` 原先只服务状态栏时钟，现改为「状态栏时钟 或（通知栏跟随开关开启 且 是面板时钟）」都走同一条补色路径。
- **识别规则**：`isStatusBarClockBuiltin()` 增加小米 `statusbar.views.MiuiClock` 分支（`isXiaomiDevice() && !isInsideShade()`）；`isQsClock()` 增加 `isXiaomiShadeClock()`。同一 MiuiClock 类在状态栏与通知面板都有实例，用祖先链区分。
- **不影响其它 ROM**：所有新逻辑由 `isXiaomiDevice()` 门控。ColorOS16（一加 PHP110）实测：`hook installed in SystemUI` 正常、`WRITE-CHECK fcs=1 grad=1 cls=StatClock`、模块日志里没有任何 `XIAOMI reapply hook` 行、全量日志 FATAL EXCEPTION 计数为 0。
- 新增诊断日志（DEBUG）：`XIAOMI reapply hook: 类名#方法名`、`XIAOMI class missing: 类名`、`XIAOMI shade clock: 资源名 | 类名`。
- 版本 **vc304** / versionName `1.2.0-test.20261101-1936`。
- ⚠️ 澎湃OS3 真机尚未验证：需要小米用户安装本版并回传 `/data/adb/lspd/log/modules_*.log`；若大钟仍不上色，日志里的 `XIAOMI class missing` / `XIAOMI shade clock` 会直接给出真实类名与资源名，下一版按日志补。

### vc303（ColorOS16 时钟数字等宽修复：消除每秒宽度抖动）

- **修复 ColorOS16 时钟每秒宽度抖动**：`configureClockView` 的 `isOplusDevice()` 分支此前只用最大数字宽计算并 `setMinWidth`（锁定的是**容器**最小宽），容器内的数字仍是比例字形（`1` 窄、`8` 宽），秒位每秒变化时文字墨迹宽度在 **348~361px** 间摆动（实测约 13px），渐变按文字实测宽度铺设 → 可见右缘每秒抖动、推移旁边图标。在该分支内追加 `view.setFontFeatureSettings("tnum")`（等宽数字），不动已锁定的容器宽度。
- **真机实测（ColorOS16 / 一加 PHP110）**：tnum 生效后 8 帧连续采样，秒数持续跳动而时钟暖色数字左缘恒 151、右缘恒 403、宽度恒 **253px，零摆动**（修复前为 348~361px 摆动）。
- 另注：抓帧期间观察到通知图标数量变化（2→3 个）会让时钟整体平移约 49px，属通知图标增删造成的正常重排，与秒数抖动无关。
- 版本 **vc303** / versionName `1.2.0-test.20261101-1343`。

### vc302（撤销后缀视觉间隔 + 小米 HyperOS 等宽数字修复 issue #10）

- **撤销 vc301 的后缀视觉间隔**：`appendMark` 恢复为 `timeText + suffix`（后缀只保留 `markSuffixText` 自带的一个前置空格），删除三个空格的视觉分离实现。后置于时间旁仍由系统原样渲染。
- **修复 issue #10（小米 HyperOS 显秒后每秒宽度抖动）**：`configureClockView` 原稳宽逻辑 `setMinWidth` 仅限 OPPO/一加/realme（`isOplusDevice()`），小米被跳过 → MiuiClock 比例数字宽度随秒数变化，时钟每秒左右伸缩并推挤旁边图标。新增 `else if (isXiaomiDevice())` 分支，仅对小米/红米/POCO 设 `view.setFontFeatureSettings("tnum")`（等宽数字），不改锁宽（规避 issue #2 锁宽导致时间消失的风险）。
- 新增 `isXiaomiDevice()`（MANUFACTURER+BRAND 含 xiaomi/redmi/poco）。
- 版本 **vc302** / versionName `1.2.0-test.20261101-1318`。ColorOS16 真机验证：后缀恢复原样、非小米机不回归（走 isOplus 分支不受影响）；小米 HyperOS 待用户实机确认宽度恒定。

### vc301（设置页合并卡 + 触发 2×2 网格 + 后缀视觉间隔）

- **任务编辑页触发方式改 2×2 网格**：「时间」不再独占一行，改为 整点｜时间、每天｜7 天 两行四项，编辑页更紧凑。
- **设置页四卡合一**：「通知栏显秒」「时间后缀」「状态栏时间识别名」「桌面显示图标」合并为一张卡片，区块间用虚线分隔（新增 `dashedDivider()`），原四张独立卡移除；信息密度更高、页面更短。
- **状态栏后缀与时间的视觉间隔**：时段/周几后缀前加三个空格（随 0.62 倍缩放约等于 1.5 个普通空格的视觉间隙），后缀缩小且弱色，与渐变时间主体明显分离；零宽防护、逐位色、渐变带边界不受影响。通知面板大钟不拼后缀的逻辑保持不变。
- **ColorOS16 真机验证**：合并卡四区块渲染正常、任务编辑 2×2 触发网格正常、状态栏 `01:54:02 凌晨` 间距清晰；显秒、渐变、时段切换均正常。
- 版本：vc301 `1.2.0-test.20261101-0126`。

### vc297 / vc298 / vc299 / vc300（澎湃OS3 掉色适配 + CPU 优化）

- **澎湃OS3（HyperOS 3.0 / Android 16）掉色修复**：小米 ROM 在 `TextView.setText` 层把带色 `Spanned` 重建成纯文本（日志 `SPAN after-system ... (not Spanned)` / `n=0` 恒定），导致逐位取色与渐变全部丢失。新增 `forceReapplyColors()`：系统写完文本后，优先把颜色 Span 直接打到 `view.getText()` 的 `Spannable` 实例上（`trySpanExisting`，不触发重排），不可写时再 `setText(带色 sb)` 回落；并在应用 `setText` after 钩子与 `onDraw` before 钩子里调用。
- **vc300 CPU 优化**：`forceReapplyColors` 开头加「颜色还在就立即短路」（`colorsAlive` 检查当前文本上是否已有 FCS/渐变 Span），健康 ROM（ColorOS）零额外开销，只有真被洗色的澎湃OS3 才进入重补流程。
- **ColorOS16（Android 16 / SDK36）真机验证通过**：状态栏秒数跳动、绿→灰渐变、时段后缀（凌晨）随午夜切换正常；设置页预览/12 色预设/单色渐变切换/起止色选择齐全；`fcs=1 grad=1` 颜色稳定、`FATAL=0`、CPU ~0.15 核。
- ⚠️ 澎湃OS3 真机尚未验证（需用户安装本版 APK 并回传新日志确认 span 是否存活）。

### vc294 / vc295（配色多方案显示修复）

- **任务列表行预览**：「换配色」任务不再画六位单色小圆点（用户要求删除单色显示），改为按任务已存方案逐条渲染渐变胶囊——有几套画几套；旧任务无方案时回落为单条渐变。
- **编辑页色卡**：由原来一条渐变条，改为并排渲染全部已存方案。
- **「添加配色」选择页**：修复重开时只预选第一套（旧逻辑匹配到第一套就 break，看起来像「只保存了一个」）；改为预选全部已存方案，并把任务里已存、但不在预设列表里的方案自动补进候选，保证全部可见、保存时不丢失。
- 实测：任务 3 已存 8 套渐变（Secure `sc` 8 条），重开选择页 8 个 ✓ 全部勾选；列表行不再出现单色圆点；crash FATAL = 0。
- 版本：vc294 `1.2.0-test.20261031-1936`（首次修复）、vc295 `1.2.0-test.20261031-1958`（补充方案回填）。

### vc293（换配色只支持渐变 + 一次性任务保存时刻修复）

- **「换配色」改为纯渐变**：按用户要求删掉单色相关代码——任务到点不再逐位写六位数字色，只写渐变起点/终点并打开渐变（`setGradientEdgeColor` ×2 + `setGradientEnabled(true)`）；`ClockTask.schemes` 每套只存 2 个 int（[0] 起点、[1] 终点），`normalize` 只覆盖 `gradStart/gradEnd`；编辑页色卡预览从六色圆点改成一整条 36dp 渐变胶囊。
- **配色选择页只显示渐变**：网格里全部是渐变胶囊（内置 6 套 + 用户自存），不再出现单色块；文案「选择配色」改为「添加配色」（22 种语言 `settings_task_pick`）。
- **修复（关键）**：一次性任务保存时用了陈旧的 `draft.hour/minute`——`c2.set(yr, mo-1, dy, draft.hour, draft.minute, 0)` 在解析 `hourInput/minuteInput` 之前执行，导致把当天 00:00 写进 `onceAt`，随后又判定「已过去」再加一年（实测存成 2027-10-31 00:00）。现在在 ONCE 分支前先解析时/分。
- 真机验证：编辑页「添加配色」文案与渐变胶囊到位；选择页预览 12:34:56、返回可用、多选勾选 1→2→3→2 成立；一次性任务存 18:38 → 到点 `TASK eval inWin=true` → `TASK colors applied` → 自动停用回写；改存 18:44 再次触发时按顺序换到第 2 套渐变（Secure `gradient_start/end` 由 `-3934173/-10603778` 变为 `-172527/-15084034`，状态栏像素左端 #EC8351 → 右端 #5FD4AD，渐变可见）；crash FATAL = 0。
- 版本：vc293 `1.2.0-test.20261031-1806`。

### vc292（按用户要求删分钟翻页动画 + 触发项文案与配色多选）

- **删除分钟翻页动画**：vc291 加的「跨分钟整串上下翻」按用户要求整体撤下（`sLastFlipHhmm` / `sFlipAnimators` 字段、writeTime 里的跨分钟检测块、`startMinuteFlip` 全部移除），时钟回到纯文本重写，无任何旋转动画。
- **触发项文案**：「自定义时间」→「时间」，「现在的时间（每天）」→「每天」；四项触发（整点 / 每天 / 7 天 / 时间）恢复，选「时间」才出现日期（月/日）输入行。
- **修复**：日期标签没跟着日期行一起隐藏（`dateLabel` 是独立 addView，`dateRow` GONE 时它仍显示）；「时间」单选从未挂 OnClickListener（点了没反应）。
- **配色多选**：配色选择页改为批量选图式多选——点一下打勾、再点取消，勾选数实时变化，保存时按选择顺序写回任务。
- **预览时间带秒**：配色选择页的小预览从 `12:34` 改成 `12:34:56`，与状态栏真实形态一致；「返回」按钮补上点击事件（此前点了没反应）。
- 真机验证：四项触发可切换、「时间」出现日期输入、7 天显示周一~周六胶囊、选择页多选与返回全部成立；crash FATAL = 0。
- 版本：vc292 `1.2.0-test.20261031-1741`。
### vc291（分钟翻页动画 + 自定义任务编辑页改版 + 配色选择页）

- **分钟切换「上下翻」动画**：状态栏时钟每次跨分钟，数字整串从 -70° 翻正落定（220ms，DecelerateInterpolator），只渲染不占布局、动画即停不做常驻。检测挂在 writeTime（显秒路径）：per-view 记录上一次 HH:mm，真跨分钟且时钟可见才触发；首次写入、同一分钟幂等重写、通知栏面板时钟、熄屏都不翻。
- **任务编辑页改版**：「返回」从顶部移到「任务名称」同一行最右侧（与保存同款强调色胶囊）；触发方式精简为三项——「整点」（一排）、「时间（每天）」「7 天」（二排），旧「自定义时间到」入口按需求移除（TRIGGER_ONCE 引擎保留兼容历史数据，打开旧任务按「时间」处理）；删除月/日输入行；整体间距收紧。
- **「选择配色」取代「记录当前配色」**：换配色任务的编辑页改为进入配色选择页——加载内置 6 套渐变预设与用户自存渐变（SharedPreferences），2 列网格，选中的胶囊右下角出现打勾（批量选图样式）；页内有小号预览时间（12:34，GradientTextSpan 实时着色，与状态栏同款渐变渲染）；点「保存」把所选渐变按等距插值生成六位数字色 + 渐变端点写回任务草稿并回到编辑页（色点行同步刷新）。新增 `lerpColor` 插值 helper。
- **修复**：openTaskEditor 中 colorArea 被 addView 两次（脚本切割残留）导致「The specified child already has a parent」崩溃，进入编辑页即闪退——已修。
- 真机验证：编辑页新布局（名称行+返回/两排触发/无月日行/选择配色）与选择页（预览、勾选、保存回写）全部到位；换配色任务保存后 Secure 落盘 colors 六位插值 + gs/ge 与所选预设一致（琥珀 0xFFFFBB27 → 紫 0xFF7411FF）；crash FATAL = 0（修复后）。
- 版本：vc291 `1.2.0-test.20261031-1540`。
### vc287 ~ vc290（按时段换色并入自定义任务：换配色动作 + 每天 / 每 7 天 / 自定义时间）

- **「换配色」成为自定义任务的一种动作**：按用户要求撤掉独立「按时段换色」卡片（vc287 短暂存在过独立入口，vc288 起并入），在「自定义任务」编辑页的动作里新增「换配色」——保存时把此刻的六位数字色与渐变起止一起记录进任务，到点整包写回 Secure 并立即刷新（与手动取色同一落盘路径）。任务列表行会显示该任务的配色预览（六位色小圆点，跟随系统画空心圈 + 渐变端点小胶囊）；编辑页有「记录当前配色」按钮可随时重抓。换配色是瞬时动作，提前量/持续时长自动隐藏（normalize 强制 1 分钟窗口，只用于跨点判定）。
- **触发周期扩展**：在原有「每整点 / 自定义时间(每天)」基础上新增「每 7 天」（星期几胶囊单选，星期名走系统本地化）与「自定义时间到」（月/日 + 时:分，到点一次后模块自动停用并回写）。旧的每天式「自定义时间」文案与新的「自定义时间到」在中文里同为「自定义时间」，靠单选位置区分。
- **关键修复（vc290）**：换配色任务在窗口外时，evaluateTasks 只把窗口内的 nextTransition 并入调度时刻 → next 恒为 MAX_VALUE → 兜底定时器不排 → 任务永远不被评估（实测任务到点无任何反应）。修复为换配色任务的 nextTransition 无条件并入 next（窗口外返回未来切换点、窗口内返回结束点、全过返回 MAX）。
- **一次性任务自动停用**：TRIGGER_ONCE 的任务在开始点一过就置 enabled=false 并回写 Secure，之后不再参与调度。
- **实现**：ClockTask 扩展 TRIGGER_WEEKLY=2 / TRIGGER_ONCE=3 / ACTION_COLOR=2 与 colors[6]/gradStart/gradEnd 字段（JSON 键 +wd/+once/+colors/+gs/+ge，向后兼容）；模块 evaluateTasks 按任务分流：换配色任务跨进窗口应用一次（sColorApplied 去重，出窗口摘标记，窗口内重启重应用一次无害）、显秒任务维持原窗口翻转；设置页删独立时段卡（含 Secure 键 COLOR_SCHEDULE_* 与广播/observer 全套），任务编辑器加触发单选/星期胶囊/日期输入/换配色 capture 区（「记录当前配色」按钮 + 色点预览），verifyWriteString 泛化出 key 参数；独立 ColorScheduleEntry 类与单测删除（能力并入 ClockTask）。
- **真机验证（vc289 诊断日志 → vc290 修复后端到端）**：广播写入换配色任务（once=8 秒后、记录全红配色）→ 任务加载 `tasks loaded=1` → 评估 `TASK eval id=.. inWin=false` → 切换点 tick `inWin=true` → `TASK colors applied id=..` → digit_color_0 由 lime 变 -65536（任务应用成立）→ 任务 enabled 自动变 false（一次性停用回写成立）；crash FATAL = 0。
- **i18n**：22 种语言删 settings_schedule_title/none/all_off/count/empty_hint 5 键、增 task_when_weekly/task_when_once/task_fmt_color/settings_task_trigger_weekly/settings_task_trigger_once/settings_task_action_color/settings_task_date 7 键，`tools/check_i18n.py` 一致。
- 版本：vc287 `1.2.0-test.20261031-1245` → vc290 `1.2.0-test.20261031-1400`。
### vc283 ~ vc286（时间后缀页签直选 + 通知栏时钟防掉色兜底）

- **时间后缀卡改版**：「时段 | 周几」两段式页签直接放在卡片上（与数字颜色卡的单色 / 渐变页签同款），点页签即选中并自动打开总开关，不再需要点进弹窗；开关关着时整条页签压暗但仍显示记忆中的选中项。原二选一弹窗删除。
- **通知栏时钟防掉色兜底**：显秒关闭时，面板收起期间系统每分钟的 setText 都在「面板未显示」门控处提前返回、不补色，重新展开面板时文本已是 HH:mm、不再触发 setText → 颜色一直缺到下一分钟（用户反馈「通知栏时钟颜色有时不生效」即此）。现在 onDraw 兜底分支对「文本已是 HH:mm」的情况也补一次色（幂等短路，颜色还在时零成本），真掉色时挂上与状态栏同款的自适应守护 ticker。
- **「时间后缀打开后状态栏有一大块空白」的结论**：实测 ColorOS 给状态栏时钟分配的槽位宽度是固定的（~232-240px，与文本内容无关），显秒关闭时文本只占 ~145-190px，剩下的就是空白；显秒开着时文本几乎占满槽位，所以看不出来。尝试把槽位宽度强制收缩到文本宽度（vc285）会导致时钟从状态栏消失（系统用运营商名顶替），已完整回退——该空白是系统布局行为，模块不安全可改。
- 真机验证：页签切换即写盘（时段=1 / 周几=0）；面板收起超过一分钟再展开时钟立即带渐变色；crash FATAL = 0。
- 版本：vc283 `1.2.0-test.20261031-1112` → vc286 `1.2.0-test.20261031-1131`。
### vc282（渐变预设可自存：把当前渐变存成胶囊）

- **新功能**：渐变页预设区第三行多一个「＋」胶囊 —— 点一下就把当前的起点色/终点色存成一套自定义预设，跟内置 6 套排在一起；**长按自定义胶囊删除**（内置 6 套不可删），上限 9 套，存满会提示。
- **实现**：自定义预设存应用私有 SharedPreferences（JSON 数组），纯设置页功能、不进 Secure、不走 SystemUI；胶囊行改为按「内置 + 自定义 + ＋」动态重建，空位放隐形占位保持三列等宽；选中描边 / 开关联动置灰逻辑与内置预设一致。
- **真机验证**：点「＋」出现 lime→violet 自定义胶囊（取色恰为两端渐变中点）；长按删除后「＋」回到第一格；force-stop 重启 App 后自定义胶囊仍在（持久化成立）；crash FATAL = 0。
- **i18n**：22 种语言各加 3 键（saved / deleted / full），`tools/check_i18n.py` 一致。
- 版本：vc282 `1.2.0-test.20261031-1003`。
### vc280 ~ vc281（渐变方向可选：左→右 / 上→下 / 对角）

- **新功能**：「数字颜色」卡的渐变页新增「渐变方向」一行，三个胶囊「左→右 / 上→下 / 对角」，默认左→右；状态栏、通知栏、悬浮时间与设置页预览卡同时生效。
- **实现**：`ClockSecondsConfig` 新增 `GRADIENT_DIRECTION_KEY`（int 0/1/2，默认水平）与 `ACTION_SET_GRADIENT_DIRECTION` 广播；`GradientTextSpan` 按方向构造 shader（竖直 = 纵向色带、对角 = 45° 斜向），色带宽度仍按 `measureText` 实测，几何/端点色不变时不重建 shader；模块 `reloadDigitColors` 缓存方向；设置页方向胶囊行与渐变预设并排。
- **修复（vc281）**：设置页预览卡不跟随方向——`updatePreview` 漏调 `setGradientDirection`（编辑丢失），补上后预览卡与状态栏方向一致。
- **真机验证**：状态栏三方向像素投影全部符合预期（水平 t=0.20→0.74、竖直顶 0.33→底 0.68、对角 TL 0.28 / TR 0.67 / BL 0.32 / BR 0.74，端点 lime→violet）；预览卡竖直「上绿下紫」与状态栏一致；crash FATAL = 0。
- 版本：vc280 `1.2.0-test.20261031-0930` → vc281 `1.2.0-test.20261031-0945`。
### vc279（按用户要求删除「锁屏时间显秒」功能）

- **整个功能撤下**：设置页「锁屏时间显秒」卡片、锁屏四个时钟视图（时十 / 时个 / 冒号 / 分）的识别与接管、显秒追加、整排等比缩小、Secure 开关与广播、22 种语言的文案全部删除；代码在锁屏维度回到 vc262（v1.2.0 正式版基线）形态——与 vc262 的 diff 中没有任何新增 keyguard 代码（仅保留 vc262 就有的候选池排除词）。
- 真机验证：锁屏时钟显示系统原样 HH:mm（无小号秒、无模块痕迹）；状态栏 / 通知栏时钟不受影响；crash 为 0；Secure 残留键已清理。

### vc272 ~ vc278（锁屏时间：显秒保留，上色确认不可行后撤下）

- **锁屏时间颜色实测上不了色（vc273 ~ vc277 逐层排除 + 最终判定）**：ColorOS 锁屏大时钟（四个 `CustomizedTextView`）的填充色被系统的「跟随壁纸」渲染接管，模块侧所有改色手段全部无效，均已实证——
  - `ForegroundColorSpan` / `GradientTextSpan`（span 存进去了，像素不变）；
  - `view.setTextColor()`（vc274，原色已记录、可还原，同样无效）；
  - 在 `onDraw` 之后、乃至 hook 具体类 `CustomizedTextView.draw()` 之后，用同一 Layout 的位置与字体把文字按模块颜色**整段重描一遍**（vc275/vc276）；
  - **终判实验（vc277）**：调试开关下在整个视图 bounds 上画一层 40% 透明红色矩形 —— 锁屏上**完全不可见**（red=0）。连半透明色块都被吞掉，说明该控件的绘制结果会被按壁纸取色重新着色，外部画上去的任何颜色都会被压平。
- **结论与处理（vc278）**：锁屏时钟只保留「显秒」（分视图追加小号秒、整排等比缩小、等宽数字、AOD/解锁自动停，全部照旧工作）；颜色部分整体撤下——移除 `colorKeyguardOnly` / `colorKeyguardText` / `applyKeyguardViewColor` / `keyguardGradientSlice` / 画布重描与全部相关缓存、探针。显秒关闭时立即把「分」视图文本还原为系统原样（不再残留 `:ss`）。
- 设置页「锁屏时间显秒」卡片描述补充说明：「颜色跟随壁纸，系统限制改不了」。

### vc263 ~ vc271（通知栏时间 / 锁屏时间各加一个开关）

- **新功能（需求 m26879 / m26923）**：「数字颜色」卡下面依次多两张卡片 ——「通知栏时间显秒」与「锁屏时间显秒」，**都默认关闭**，描述统一写「功能跟随状态栏时间状态一样」：打开后对应的时钟与状态栏完全一致（显秒 + 逐位颜色 / 渐变 + 任务窗口生效），关掉立刻恢复系统原样。
- **通知栏**：面板顶部大时钟 `qs_footer_clock` / `oplus_qs_clock` 由 `isQsClock()` 识别、`QS_CLOCKS` 弱引用登记；面板收起（`isShown()` 为假）ticker 立刻摘掉，展开时由 setText / onDraw 钩子重新接管。
- **锁屏（本次重点）**：ColorOS 的锁屏大时钟**不是单个 TextView**，而是「时十 / 时个 / 冒号 / 分」四个 `com.oplus.keyguard.clock.base.widget.CustomizedTextView`（resource id：`clock_time_hour_first_txt`、`clock_time_hour_second_txt`、`clock_time_symbol_text`、`clock_time_minutes_txt`）。模块接管这四个视图：给「分」追加 `:ss`，四个视图统一上色。
- **AOD / 解锁自动停**：`isLiveKeyguardClock()` 要求 `isShown()` + `isInteractive()` —— 息屏显示（AOD）上不刷新（省电 + 避免烧屏），解锁后 ticker 立即摘除。
- **换行修复（vc265）**：整排宽度已被系统占满（实测父容器 876px、字号 289px），秒固定 0.5 倍会被挤到第二行。
- **整排等比缩小（vc268）**：先按「HH:mm:ss 需要多宽」反算缩放系数（下限 0.55），四个视图一起 `setTextSize`，秒再按剩余空间取值 —— 晚间的锁屏时钟整体只小一圈，秒清楚可读；关闭开关时按记录的系统原始字号还原。
- **缩放预算修正（vc269）**：不能用「分」视图自身宽度当预算（它是 `wrap_content`，宽度会随我们写的文本一起变）—— 实测那样会一路缩到 0.2 倍、秒只有 44px 高。改用父容器可用宽度减去时/冒号宽度后再算秒的字号比例。
- **等宽数字（vc270）**：分钟视图补 `setFontFeatureSettings("tnum")`，否则秒每秒变化时整排 `wrap_content` 重新量宽 → 锁屏时钟左右抖动。
- **上色不再被吞（vc266）**：`colorKeyguardOnly()` 原来用 `TextUtils.equals()` 判幂等 —— 它不比较 span，而「时 / 冒号」视图文本每分钟才变，结果首次上色后再也进不来（实测「0」一直是系统灰）。改为 `keyguardColored()`：字符相同且渐变时确有 `GradientTextSpan`、逐位时 `ForegroundColorSpan` 数 ≥ 数字数 才跳过。
- **渐变切片**：锁屏四个视图各取整条渐变上的一小段（按视图在整排里的横向位置插值），拼起来是一条完整渐变，而不是每个视图各画一整条。
- **i18n**：22 个 `strings.xml` 各加 4 键（`settings_qs_clock_title/desc`、`settings_keyguard_clock_title/desc`）；`tools/check_i18n.py` 141 键 × 22 文件一致。
- **真机验证（ColorOS 16 / PHP110）**：模块日志 `KG fit avail=1006 base=289 need=1129 factor=0.891 target=258`、`KG write=08:19 scale=0.52 lines=1`；锁屏 `uiautomator dump` 读到 `clock_time_minutes_txt="50:27"`（秒已追加）；卡片开关点击后 Secure `coloros_clock_seconds_keyguard_clock_enabled` = 1；`logcat -b crash` FATAL = 0。
- 版本：vc263 `1.2.0-test.20261031-0215` → vc271 `1.2.0-test.20261031-0420`。
### vc257 ~ vc262（下拉通知面板的时间也显秒、也上色）

- **需求**：通知栏（下拉面板）上的时间要和状态栏一模一样 —— 同样显秒、同样的逐位颜色 / 渐变，并且点状态栏时间切换显秒时，面板时间自动跟着变。
- **目标控件（ColorOS 15 / 16 两台真机实测一致）**：面板顶部那个大时钟是 `qs_footer_clock` / `com.oplus.systemui.qs.widget.SimpleQsClock`；二次下拉的控制中心大时钟是 `oplus_qs_clock` / `OplusQSClock`。两者都接管。锁屏时钟 `keyguard_status_bar_clock`、QS 底部小时钟与通知里的计时器不碰。
- **为什么以前不生效**：面板时钟被 `isClockNameExcluded` 刻意排除（当年怕它抢走 `sClockView` → 面板收起时尺寸为 0 → 长按热区变空）。现在改用独立通道：`isQsClock()` 识别、`QS_CLOCKS` 弱引用集合登记，**只写文本/颜色，绝不写 `sClockView`**，触摸与长按仍只认状态栏时钟。
- **真凶（vc260）**：`refreshClock()` 原来的门是 `isStatusBarClock(view) && …`，面板时钟不是状态栏时钟 → ticker 装上了却永远不写秒。改成同时放行 `isQsClock(view)` 后立即生效。
- **面板收起自动停**：`isLiveQsClock()` 用 `isShown()` 判定，面板一收起 ticker 立刻摘掉（不会在不可见视图上永久每秒 setText）；再展开时由 `setText` / `onDraw` 钩子重新接管。
- **后缀不重复**：面板时钟旁边本来就有「10月31日 星期六」，所以「时间后缀（周几/时段）」只加给状态栏，面板不加。
- **关显秒时回退**：面板收着时不会收到 setText，再展开会残留上一帧的带秒文本；`onDraw` 钩子补了一条「发现还有 2 个冒号就改回 HH:mm（保留颜色）」的兜底，改完不再触发。
- **真机验证（ColorOS 16 / PHP110 与 ColorOS 15 / PHK110）**：模块日志每秒 `WRITE: [01:20:28] baseRed=true qs=qs_footer_clock`；面板时钟显示 `01:20:28` 且呈橙→粉→紫渐变（与状态栏端点色一致），右侧日期不重叠；关闭显秒后面板变 `01:25`（颜色保留）；面板收起后 6 秒内无新增写入；`logcat -b crash` FATAL = 0。
- 版本：vc257 `1.2.0-test.20261031-0110` → vc262 `1.2.0-test.20261031-0155`。

### vc256（时间后缀只保留在状态栏）

- **按用户要求（m26480）**：悬浮时间浮窗、设置页预览卡都不再显示周几 / 时段，**只有状态栏时间后面显示**。
- 浮窗回退为纯时间：移除后缀拼接与 `styleMark`，字号自适应恢复按純时间长度估算（实测字号 95、宽度 428px），vc255 那次「按整串宽度二次收缩」也随之不再需要但保留（无害）。
- 预览卡回退为纯时间：移除 `previewMarkSuffix()`、逐位分支的 `RelativeSizeSpan` / 弱化色、`GradientTimeView.setMark()` 与自绘后缀分支（整块删除，不留死代码）。预览实测墨迹 280..962、宽 683px、中心 621 = 屏幕中心，确认没有后缀。
- 状态栏不变：`WRITE: [00:51:34 周六]`（末尾零宽空格仍在），crash FATAL = 0。
- 版本：versionCode 256 / `1.2.0-test.20261031-0050`。
### vc254 ~ vc255（时间后缀：状态栏时间后面显示周几 / 时段）

- **新功能**：新增卡片「时间后缀」，放在「数字颜色」卡下面，**默认关闭**。点卡片弹出「时间后面显示什么」二选一：**周几**（系统语言下的周一到周日，如「周六」）或**时段**（7 档：凌晨 / 早上 / 上午 / 中午 / 下午 / 晚上 / 深夜），两者互斥，都显示在时间后面。
- **样式**：后缀用 0.62 倍字号 + 70% 不透明度的系统文字色，宽度约占两个数字，不会把右侧图标挤走。
- **零宽空格防护不减**：后缀永远拼在时间后面、`U+200B` 仍严格留在整串最末尾 —— ColorOS 17 的全串 `HH:mm(:ss)` 模式匹配因此继续失败，掉色修法照旧生效（顺序颠倒会丢这层防护，代码里已注释锁定）。
- **只覆盖时间部分**：渐变模式下色带只铺到时间末尾，后缀不参与渐变、用弱化色单独绘制；逐位上色循环同样只走时间区间，后缀不会被当成第 7/8 个数字位。
- **三处同步**：状态栏（`SpannableStringBuilder` + `RelativeSizeSpan`）、悬浮时间浮窗、设置页预览卡（渐变页走自绘 `GradientTimeView.setMark`，逐位页用 span）。
- **文案来源**：周几取自系统 `DateFormatSymbols`（跟随系统语言，无需翻译）；7 档时段由设置页按当前语言生成 CSV，随 `ACTION_SET_MARK` 广播推给模块并落到 Secure。
- **i18n**：22 个 `strings.xml` 补 8 个新键；`tools/check_i18n.py` 137 键 × 22 文件一致。
- **浮窗补一次宽度收缩（vc255）**：字号自适应本来就只按「时间」长度估算，加后缀后整串实测 638px > 窗口 560px，后缀会被右边缘裁掉；补一次按整串实测宽度的收缩后降到 451px（字号 95 → 67），完整可见。
- **真机验证（ColorOS 16 / PHP110 与 ColorOS 15 / PHK110 各一台，均装 vc255）**：模块日志 `WRITE: [00:15:50 周六]` 与 `WRITE: [00:16:13 凌晨]`（末尾零宽空格在）；状态栏时钟矩形由 `208x104` 变 `326x104`，后缀占 118px，不挤压右侧图标、不裁切；`logcat -b crash` FATAL = 0；设置页点卡片弹出二选一，选「周几」后 Secure `mark_enabled=1`、`mark_mode=0` 立即生效。
- 版本：vc254 `1.2.0-test.20261031-0010`、vc255 `1.2.0-test.20261031-0030`。
### vc253（点击热区外扩 + 单击去抖 + 双击窗口放宽：修「有时点得出来、有时点不出来」）

- **用户反馈（澎湃OS 3，第二位用户）**：「有时候双击时间出秒数，有时候就不显示」；补充「在桌面随便怎么点都可以，但到酷安或者 QQ 其它软件里点就好像点不动，很难点出来」。
- **日志量化（`反馈日志/澎湃os3/LSPosed_20261030_214645`，21:31 那次会话）**：`touch DOWN` 3232 条 → 去重后 497 次物理点击（其中 488 次落在状态栏区域），命中 474 次、落空 14 次；**落空全部是「点偏 4~12px」**（x 58~68 落在 rect 左边界 70 之外，y 96~106 落在 rect 下边界 94 之下），`inside rect but hit=false` 与 `outside rect but hit=true` 均为 0，说明命中判定本身是准的，问题在「可点区域太小」。
- **第二个根因：手势设置不匹配**。该机 `gesture=0`（默认「单击」），而用户习惯双击 → 两次点击各触发一次切换 =「开→关」，净效果等于没变；只有当第二次点击因卡顿/点偏丢掉时才停在「有秒」，于是出现「有时出秒、有时不出」。
- **修复**：
  - 新增 `tappableClockArea()`（`hook/ClockSecondsModule.java`）：真实时钟矩形外扩左/右各 16dp、上方 6dp、下方 18dp，左/上夹到 ≥0，下沿夹到 `statusBarHeight()` 以内（避免抢走应用内手势）。DOWN 的命中判定改用它。
  - 单击判定放宽：按下时长上限 400ms → **480ms**、位移上限 16px → **24px**（长按 500ms 仍可区分）。
  - 双击配对窗口 350ms → **450ms**（卡顿设备上第二次点击常超过 350ms）。
  - 单击模式下新增 **220ms 去抖**：顺手双击只触发一次切换，不再「开→关」自我抵消。
- **真机验证（ColorOS 15 / PHK110 / vc253 Probe）**：时钟真实矩形 `Rect(59,22-267,126)`，外扩热区 `Rect(3,1-323,139)`；点正中 (160,74) 命中并切换；**点下边界之外 (160,135) 现在也能命中并切换**（旧版这里必落空）；点左侧 (30,74) 命中；点远处 (160,240) 不触发；两次快速连点只产生 1 次切换（去抖生效）；`logcat -b crash` FATAL = 0。
- **Probe 包**：`deliverables/ClockSeconds-Probe-v253-2026-10-30-2230.apk`（versionCode 253 / `1.2.0-probe.20261030-2230`），请该用户安装复验；若仍点不出来，建议先把「点击手势」在设置页改成「双击」——与他的使用习惯一致。
- 版本：versionCode 253 / `1.2.0-probe.20261030-2230`。

### vc250 ~ vc252（第三方 ROM 兼容：HyperOS「点时间关显秒后秒数卡住」修复 + Probe 版）

- **用户反馈（澎湃OS 3.305，另一台小米设备）**：状态栏正在显秒时点一下时间，理论上是关闭显秒，实际效果是「秒数卡住不动」，有时几秒恢复、极限一分钟才恢复。
- **日志定位（用户提供的 LSPosed 日志，模块日志前缀 `ColorOSClockSeconds: `）**：
  - 该机状态栏同时存在多个时钟实例：`CONFIG CLOCK: clock | com.android.systemui.statusbar.policy.Clock` 与 `com.android.systemui.statusbar.views.MiuiClock`；`pickClockView: total=3 laid=2 inBar=2`。
  - 外部每秒 3 次 setText 全部落在**尺寸 0x0 的隐藏实例**上（`PROBE setText res=clock cls=...statusbar.policy.Clock` + `refreshClockRect: bounds=Rect(0,0-0,0) size=0x0 attached=true`）。
  - 旧版 `configureClockView` 无条件 `sClockView = view`，缓存每秒被这个隐藏实例劫持；用户点一下关显秒时，文本写进了不可见的视图，真正显示的时钟停在最后一次带秒的文本上 → 几秒到一分钟（等系统下一次分钟更新）才自愈。
  - 秒关窗口内一条 `WRITE:` 都没有；日志还留下 `color-keepalive: seconds off, delay=16000ms lastWrote=0`。
- **修复（通用路径，所有 ROM 受益）**：
  - `configureClockView`：只在「真的显示在状态栏上」时抢占缓存（已挂载 / 可见 / alpha≥0.2 / 宽高>0 / 屏幕 y∈[0,220]），`sClockView == null` 时仍允许兜底缓存。
  - `pickClockView`：跳过不可见或近乎全透明的「双胞胎」实例。
  - 新增 `liveStatusBarClocks()`（所有存活时钟实例快照）、`writeSecondsStateNow()`（按当前显秒状态对**每个**存活实例各写一次）与 `applySecondsToAllClocks()`（先写一次，再在 250ms / 800ms 各补写一次，用 `sApplySeq` 序号保证只对最后一次切换生效）。
  - 点击切换显秒（`toggleSeconds`）、任务到点切换（`applyTaskState`）、配置变更重写（`refreshClockNow`）全部改为走 `writeSecondsStateNow()`，不再只写 `sClockView`。
  - `writeMinuteOnly` / `applyRedToBaseText` 改用 `toHourMinute(base)`：系统（AOSP Clock）按 `HH:mm:ss` 写入时，关闭显秒写回去的文本也要把秒截掉，否则秒数看起来根本没关。
- **ColorOS 15 回归验证（PHK110 / Android 15，vc251 Probe）**：点击一次 → 模块日志 `seconds toggled -> false`，状态栏立刻变 `21:51`（渐变与逐位颜色均保留）；再点一次 → `seconds toggled -> true`，立刻变 `21:51:47`；`logcat -b crash` FATAL = 0。
- **Probe 包**：`deliverables/ClockSeconds-Probe-v251-2026-10-30-2147.apk`（vc251，首个修复）与 `deliverables/ClockSeconds-Probe-v252-2026-10-30-2154.apk`（vc252，含两处修复，请该澎湃用户装这个复验）；若仍卡住需再取一份 LSPosed 日志（重点看 `clock view cached; bounds=` 与 `WRITE:` 是否落在同一个 rect 上）。
- **vc252 补第二个根因（用户复看视频补充）**：「没显秒时点一下时间，秒数出现了但不动，几秒到几十秒后才开始走」。原因是显秒关闭时已有 ticker 跑在「自适应补色」模式（每次翻倍，最长 30 秒），切回显秒时 `installTicker` 因 `ACTIVE.containsKey(view)` 直接返回，那条长延时被原样保留 → 秒数盯着不动。新增 `restartTicker()`（stop + install），显秒开启分支改用它，切换瞬间就恢复 1 秒节拍。
- **vc252 验证（ColorOS 15）**：先把显秒关掉等 32 秒（让 ticker 延时涨到秒级以上的长延时），点一下打开 → 连续三帧 `21:58:24` → `21:58:26` → `21:58:28`，秒数立刻走动；再点关闭 → 立刻回到 `21:58`；crash FATAL = 0。
- 版本：versionCode 250（Probe，`1.2.0-probe.20261030-2050`，无代码改动，纯交付包）→ 251（隐藏实例劫持修复）→ 252（ticker 长延时重置修复，交付包 `deliverables/ClockSeconds-Probe-v252-2026-10-30-2154.apk`）。


### vc249（正式发版 1.2.0：README 21 语言重写 + 两张颜色效果图）

- 版本号去掉测试后缀：versionCode 249 / versionName `1.2.0`（测试线最后一版为 vc248 / 1.2.0-test.20261030-1930）。
- README 正文重写为当前真实功能：11 行功能表、颜色效果两图、安装 / 使用 / 原理 / 耗电 / 编译 / 备份 / 排查共七节。
- 其余 20 种语言 README 全部重写为同一新结构与当前内容（English、繁體中文、日本語、한국어、Türkçe、Русский、Tiếng Việt、ไทย、Deutsch、Español、Français、Українська、Polski、Português (Brasil)、فارسی、العربية、Bahasa Indonesia、Italiano、Ελληνικά、ქართული）。`tools/readme_l10n_a..u.py` 换成新 schema，21 份 slot 键必须完全一致，缺一即 `KeyError`。
- README 新增「颜色效果」段：`docs/screenshots/colors-digit.png`（逐位颜色）与 `docs/screenshots/colors-gradient.png`（整串渐变），真机截图裁切合成（状态栏 + 预览卡两段），由 `tools/gen_readme_i18n.py` 统一插入，README.md 仍是生成物、禁止手改。
- 生成器徽章：版本 1.0.9 → 1.2.0，ColorOS 15 → ColorOS 15/16（PHP110 ColorOS 16 / PHK110 ColorOS 15 两台真机验证）。


### vc248（任务编辑页恢复「动作」行：显秒，默认选中）

- 用户要求「任务编辑页的显秒动作要有，默认选上」（vc247 把整个动作单选删掉了，这里按新需求加回来）。
- 任务编辑页在「持续时长」滑杆之后新增「动作」行：一个单选组，只有一个选项 `settings_task_action_show`（开启显秒），`setChecked(true)` 默认选中；保存时 `draft.action` 仍取单选结果（目前恒定 = `ClockTask.ACTION_SHOW`），保留读取便于以后再加别种动作。
- 22 个 `strings.xml` 补回两键并本地化：`settings_task_action`（Action / 动作 / 動作 / 動作 / 동작 / Действие / …）、`settings_task_action_show`（Turn seconds on / 开启显秒 / 開啟顯秒 / 秒を表示 / 초 표시 / Включить секунды / …）。
- 校验：`tools/check_i18n.py` 通过（22 个文件 × 129 键一致，退出码 0）；单测通过。
- 版本：versionCode 248 / `1.2.0-test.20261030-1930`。

### vc247（21 种语言补齐 + 删除「关闭显秒」任务动作）

- **App 界面多语言真正补齐（用户要求「把 app 里多国语言适配了」）**：
  - 之前 22 个 `values*/strings.xml` 的**键集合**是一致的，但最新两批文案（渐变 / 数字颜色页签 / 自定义任务 / 新色板名等 30 个键）在除中文外的 19 个语言里都是**英文原文**，等于没翻译；Turkish 整个任务卡 31 键全部是英文。
  - 本次把这 31 个键在 19 个语言里**全部人工翻译**（ja/ko/zh-TW/ru/uk/pl/de/fr/it/es/pt-BR/vi/th/in/ar/fa/el/ka/tr），并修掉 8 处历史漏译（de 的 Version/Sync/Cyan/Palette、fr 的 Cyan/Palette、es 的 General、in 的 Amber）。
  - `values/`（默认兜底）原本是**中文**，系统语言不在 21 种内时会跳中文 —— 改为**英文兜底**（= values-en 全文）。
  - 字符串里的**未转义撇号**会让 aapt2 直接编译失败（韩语任务 toast 报 `unescaped apostrophe`），已全部按 `\'` 转义。
  - 校验：`tools/check_i18n.py` 通过（22 个文件 × 127 键完全一致，退出码 0）。
- **任务 toast 跟随界面语言**：模块跑在 SystemUI 进程，读不到本模块的资源，因此新增 `ACTION_SET_TOAST_TEXT` 广播，由设置页把当前语言的「任务进行中：显秒已由「自定义任务」接管」推给模块；模块缓存后弹 Toast，为空时回退中文。
- **删除「关闭显秒」动作（用户要求）**：任务编辑页整段「动作」单选（开启/关闭显秒）已移除，任务现在只做**到点开启秒**；`ClockTask.ACTION_HIDE` 改名 `ACTION_LEGACY_HIDE` 并在 `normalize()` 里把旧数据的 `action=1` 归一到显秒，历史任务不会失效（只是语义变成显秒）。模块侧删除 `sTaskHide` 字段与所有分支，`secondsOn()` / `publishEffectiveSeconds()` / `evaluateTasks()` / `buildDiagnostic` / `toggleSeconds()` 同步精简。
- 版本：versionCode 247 / `1.2.0-test.20261030-1920`；单测通过；装机后心跳 `1793358661303|1.2.0-test.20261030-1920|247`，crash FATAL = 0。
### vc246（ColorOS 15 上「预览卡渐变不均匀」彻底修好：预览改成自绘）

- **现象**：ColorOS 15（PHK110 / Android 15）机器上，设置页预览卡的时间渐变**不均匀**——每个数字像是被单独灌了一个纯色，整串只有 3 档颜色跳变（用户原话「随机渐变」）；同一台机器的**状态栏**渐变正常，ColorOS 17 机器上预览也正常。
- **定位（像素证据）**：把预览文字按逐字形投影到「起点色→终点色」直线上算 t 值：
  - ColorOS 17：`0.06, 0.18, 0.28, 0.36, 0.52, 0.43, 0.53, 0.64, 0.75, 0.88` —— 连续平滑；
  - ColorOS 15：`0.01, 0.01, 0.01, 0.48, 0.50, 0.50, 0.50, 0.96` —— 只有 3 档，而且同一字形内 6 段采样全部相同（= 一个字一个纯色）。
- **根因**：设置页预览走的是硬件画布的 `ForegroundColorSpan` + `TextPaint.setShader` 路径，ColorOS 15 的硬件文本渲染会把 shader 按「绘制 run」量化，一个 run 取一个色。状态栏那条路径（系统自己的 TextView）不受影响。
- **修法**：不再给预览挂 span，改成**预览用自绘**——新增私有内部类 `GradientTimeView extends TextView`，渐变开启时 `onDraw` 自己 `canvas.drawText` 整串一次，shader 用 `CLAMP` 模式的 `LinearGradient(文字左边缘 → 右边缘)`。色带严格按 `paint.measureText` 实测宽度铺，天然对齐、跨机型不需要任何「偏移常量」。
- **踩坑（重要，写进代码注释）**：首版画出来是**整块空白**——这个 TextView 拿到的画布原点不是视图原点，`clip` 会带上父容器里的绝对位置（本机实测 `clip.left=523801`），按 `(0,0)` 画整条落到视图外面。修法是 `canvas.translate(clip.left, clip.top)`；被父容器裁掉一部分时 `clip` 与视图矩形不再等大，退回 `(0,0)`（那块本来在可视区外）。`setLayerType(SOFTWARE)` 对 `clip` 没有影响，已弃用。
- **验证**（同一份代码、两台机器）：预览渐变逐列 t 值 ColorOS 15 `0.03→0.98`、ColorOS 17 `0.04→0.98`，都是单调平滑、无 MIRROR 折返；显秒关（`HH:mm`）时 `0.06→0.94`；关掉渐变开关回到逐位上色，三档数字色正常。
- **顺带回答的疑问**：色带不再依赖 vc245 的 `SDK_INT >= 36 ? 文字宽 : 0` 分支——该分支保留为死代码外的兼容注释后已删除（自绘不需要）。

### vc243 ~ vc245（修「另一台手机的预览渐变方向反了」）

- **现象**：第二台测试机（PHK110 / ColorOS 15 / Android 15）上，设置页预览卡的渐变**方向是反的**（左端为终点色、右端为起点色），同一时刻状态栏时钟的渐变方向正常。
- **根因**：预览卡是**居中** TextView，文字不从画布 x=0 起画，而渐变 shader 是按画布坐标铺的 —— 色带起点必须落在「文字左边缘」才会正向，偏出半个色带就会被 MIRROR 折返成反向。vc199 只在一台机器上扫参，把结论写死成「起点 = 一个文字宽」。
- **关键实测**（两台机器分辨率 1240x2772、字号 154px、布局完全相同，同一份代码）：
  - 位码 36 / Android 16 / ColorOS 17：`xoff = 0` → t 值 0.95→0.10（反向）；`xoff = 文字宽(706)` → 0.04→0.89（正向）。
  - 位码 35 / Android 15 / ColorOS 15：`xoff = 0` → 0.01→1.00（正向）；`xoff = 文字宽` → 反向。
  - 也就是说两台机器对「同一个固定公式」的结论正好相反，任何常量/公式都无法同时满足。
- **走过的弯路（已废弃，勿回退）**：先用离屏渲染一个同参 TextView 量「最左一列墨迹」当起点 —— 两台机器都量出 0，因为软件绘制路径不体现这个差异（真机差异来自硬件文本绘制对 paint shader 坐标的处理）。
- **修法（vc245）**：按 `Build.VERSION.SDK_INT >= 36 ? 文字宽 : 0` 分支，并把这段实测数据写进方法注释；保留 DEBUG 钩子 `settings put secure coloros_clock_seconds_debug_xoff <float>` 供换机型时扫参。
- **验证**：两台机器同一时刻预览卡渐变逐十分位 t 值分别为 0.05→0.90（ColorOS 17）、0.01→0.99（ColorOS 15），均正向；状态栏（另一条路径，传 0）方向照旧正常；单测通过。

### vc242（任务窗口内点击状态栏时间：给出提示、不再偷改总开关）

- **现象**：点状态栏时间「没反应」。用户复现时刻是 16:58:00–17:00:00 —— 正好是他自己那条「每整点提前 2 分钟、持续 2 分钟」的自定义任务窗口。
- **根因**：任务窗口会**接管**此刻显不显秒（secondsOn() 先看 sTaskShow / sTaskHide）。此时点击只改了总开关 coloros_clock_seconds_enabled，状态栏却仍按任务显示 → 看起来毫无反应；更糟的是窗口结束后总开关已经悄悄变了，用户会认为「它自己乱变」。
- **修法**：toggleSeconds() 开头判断 sTaskShow || sTaskHide，命中则**不改开关**，只弹一条 Toast：「任务进行中：显秒已由「自定义任务」接管」（隐藏类任务显示对应文案）。
- **验证**（真机 65DUBAJFWKWSVGXS）：临时任务覆盖当前时间 → 日志 TASK state show=true，点时钟后 settings get secure coloros_clock_seconds_enabled 保持 1 不变，dumpsys window 里出现 mDrawState=HAS_DRAWN 的 Toast 窗（com.android.systemui，BOTTOM CENTER）；测完已还原用户原任务。

### vc240 ~ vc241（修「预览渐变与状态栏渐变有色差」）

- **现象**：设置页预览里的渐变，和状态栏时钟的渐变色对不上；而且**只有个别颜色**对不上（琥珀、黄、青、lime 这类亮色）。
- **根因**：状态栏有一条「按背景明暗自适应颜色」的规则 —— 背景偏亮（系统文字是深色）时，把**亮度 > 0.55** 的颜色各通道 ×0.42 压暗。琥珀 `#FFBB27`（亮度 0.66）就这样被压成 `#6B4E10` 深棕，而设置页预览直接画原色 → 两边不一致。暗色（紫 `#7411FF` 亮度 0.19）不触发这条规则，所以「只有个别颜色」。
- **修法一（vc241，去掉误伤）**：阈值 **0.55 → 0.85**。只有接近纯白的颜色才真的会在浅色壁纸上消失，琥珀/黄/lime 在浅底上依然清楚，不该被压暗。
- **修法二（vc240，彻底同源）**：把配色规则收敛到唯一实现 `ClockSecondsConfig.adaptColorForBackground`（模块与设置页共用）；模块每秒把状态栏时钟**当前文字色**采样写进 Secure（`coloros_clock_seconds_sys_text_color`，只在变化时写一次），设置页预览用同一个函数 + 这个真实文字色来判断背景明暗、复现同一套配色。同时删掉了设置页自己那套「深色主题提亮到 0.32 / 浅色主题原样」的逻辑 —— 那正是暗色在深色主题下对不上的原因。
- **实测**：琥珀→紫（`#FFBB27` → `#7411FF`）时，状态栏时钟取样左端 `(226,179,93)`、右端 `(135,70,235)`；预览卡取样左端 `(247,179,58)`、右端 `(132,38,234)` —— 同一组颜色（差值来自抗锯齿与背景混色），此前状态栏左端是压暗后的 `(107,78,16)`。


### vc239（粉尘炸开不再被「框住」）

- **现象**：vc238 把标题位置对齐后，粉尘炸不开了 —— 全挤在一个文字大小的小框里。
- **根因**：vc238 为了对齐位置把标题 View 的宽高都改成了 `WRAP_CONTENT`，画布就只有文字那么宽，飞出去的粉尘被 View 自己的边界切掉了（vc237 时它是 MATCH_PARENT 满行宽，所以显得放得开）。
- **修法**：宽度改回 `MATCH_PARENT`（位置仍靠粉尘内部横向左对齐保证，不靠 WRAP_CONTENT）；并把 `texts` / `row` / `root` 三层的 `clipChildren`、`clipToPadding` 全部关掉，粉尘可以飞出这几层的 padding 区。
- **实测**：静止时墨迹仍是 `(87,224)`（与原 TextView 的 `(85,223)` 差 2px）；点击炸开后点云范围 `x 28..879, y 170..355`，明显飞出原来的字形框（改前被限制在 `x≈85..400` 内）。


### vc238（修「粉尘标题位置偏移」）

- **现象**：标题换成粉尘点阵后位置变了 —— 往右挪了约 58dp，不再贴着原来的左边。
- **根因有两层**：①**竖直 LinearLayout 的默认子 LayoutParams 是 MATCH_PARENT**（不是 WRAP_CONTENT），粉尘 View 于是被撑满一整行，粉尘又在自己内部做了水平居中，标题整体就滑到中间去了；②粉尘位图横向留白用了 2dp，比原 TextView 的字形左边距多出十几 px。
- **修法**：显式给 `LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)`；粉尘的绘制原点改为**横向左对齐**（`ox = padL`），且横向留白从 2dp 收到 **2px**（只够容纳抗锯齿），纵向仍留 4dp 防裁字。
- **实测**：改前标题墨迹左上角 `(x=85, y=223)`（原 TextView）→ 改后 `(x=87, y=224)`，差 2px/1px（约 0.6dp），肉眼不可辨。


### vc237（设置页标题「时间显秒」改成粉尘点阵效果）

- **效果**：标题不再是普通文字，而是由约 9 千个微小圆点组成 —— 进入设置页时从随机散点**从左到右聚拢成字**；**点一下会炸开再聚回来**；按住会像被推开一样散开。移植自 `D:\MyApp\TextDust` 的原型（纯代码、零素材、零依赖）。
- **实现**：新增 `app/src/main/java/io/github/kelebao/colorosclockseconds/DustTitleView.java`（约 380 行）。四步：①把文字光栅化到 Bitmap，拿 alpha 当「这格被墨覆盖多少」；②按 1px 网格 + 抖动采样，用「覆盖率 vs 白噪声阈值」把边缘稀成粉尘、字心留密实；③每个点是弹簧质点，**固定步长 1/120s 积分**（直接用帧 dt 掉帧会发散）；④按粗细分 3 桶，**一次 `drawPoints`** 提交，几千点不掉帧。
- **相对原型做的适配**：透明背景（设置页是渐变底）；用标题文字色 + 三档透明度（150/212/255）代替灰阶；字号固定为标题字号（不再缩放到屏宽 86%）；`wrap_content` 自适应尺寸；**拖动超过 touchSlop 就把事件让回 ScrollView**，不影响页面滚动；`settled()` 判定静止后停止 `postInvalidateOnAnimation`，闲置零开销。
- 采样间距 `step = max(1, round(字号/90))` + 总格数封顶 4 万：小字号（24sp，约 84px）用 step=1 才像粉尘而不是马赛克；点数与标题字号平方相关，以后调大标题要留意。


### vc236（修「设置页顶部多出一条空白带」）

- **现象**：部分机器上进入设置页，状态栏图标下面还有一条**和状态栏一样高的空白**，页面标题「时间显秒」被压到它下面。
- **根因**：设置页给 `ScrollView` 按 `WindowInsets.systemBars().top` 留白。这个留白只对**真边到边**（targetSdk 35 / Android 15）的窗口才需要 —— 那种窗口从屏幕 y=0 开始，内容必须避开状态栏。而 Android 15 以下（或厂商没开强制边到边）时，窗口本身已经**从状态栏下方开始**，系统仍会把状态栏高度当 inset 发下来，于是同一段高度被留了两次，多出一条空白带。
- **修法**：inset 监听里先判断窗口到底有没有画到状态栏下面 —— 用两个独立信号：①根视图 `getLocationOnScreen()` 的 y 偏移 > 8dp；②根视图高度比整屏高度矮 8dp 以上。任一命中就说明窗口已被系统下移，此时 `top/bottom` 直接取 0（不再留白）；两个信号都取不到时才按老行为留白。真机日志（本机 Android 15）：`rootH=2772 screenH=2772 decorY=0 below=false padT=139` → 行为不变；被下移的机器会得到 `padT=0`，标题直接贴在状态栏下面。
- DEBUG 版会把判定写进 `files/insets.log`（`run-as ... cat files/insets.log` 可读），便于用户机器上取证。


### vc235（修「个别分辨率下预览卡数字下段被切」+ 悬浮时间渐变对齐预览）

- **修 bug：个别分辨率（尤其横屏 / 超宽屏）下，预览卡展开后的时间数字下段被切掉**。根因是展开字号的限高用的是「可用高 × 0.82」经验系数，且当算出的高度上限不足 30sp 时**完全跳过限高**；宽屏里字号先撞到 80sp 上限（墨迹高 224px），而卡片可用的竖直空间只有 205px，墨迹下缘就被下面的行盖住。现在改为用 `Paint.getTextBounds` **实测墨迹高度**再按可用高精确收缩，并去掉「不足 30sp 就不限高」的漏洞；`fitExpandedText()` 里再补一层运行时兜底：真算完还溢出就继续按比例缩字号重排（最多 8 次），任何分辨率 / 字体大小下都不再切字。
- **悬浮时间的渐变现在与预览卡同一条曲线**。之前浮窗是「中间蓝顶、两端回退」的帐篷形（MIRROR 色带折在文字中心），因为浮窗是居中 TextView，色带偏移要取**半个文字宽度**：`xoff = 文字实测宽度 × 0.5`，此时文字正好铺满 0→1 整条色带，实测 t 值 0.08/0.20/0.32/0.41/0.55/0.67/0.76/0.81 与预览卡的 0.11/0.20/0.29/0.45/0.60/0.71/0.79 一致。三处偏移规则不同，**不要统一**：状态栏 = 0、预览卡 = 1.0×文字宽、悬浮时间 = 0.5×文字宽。
- 验证：竖屏 6 种分辨率 / 密度 / 字体（1240x2772@560、1080x2400@440、720x1600@320、1440x3200@560、fs1.3、@480）墨迹高均远小于可用高；横屏 2772x1240@560（280→248px）与 2400x1080@440（280→253px）限高正确触发，截图确认数字完整、无裁切。

### vc234（修「悬浮时间的渐变会流动」）

- **现象**：浮窗里的渐变看起来在流动，像是旧「流动」功能残留。
- **结论：不是流动代码残留**（`FlowAnimator` / `GRADIENT_FLOW` 全项目 grep 命中 0，vc212 已整段删除）。真因是浮窗 TextView **漏了等宽数字**：`sans-serif-medium` 下 `1` 比 `8` 窄，秒数每跳一次整串文字宽度就变（实测 `band` 在 345 / 363 / 385 / 386 之间跳），而色带宽度 = 文字实测宽度，于是每秒重建 shader、色带被拉伸，肉眼就成了「渐变在滑动」。设置页预览卡早就有 `setFontFeatureSettings("tnum")`，所以只有浮窗会流动。
- **修法**：浮窗 `TextView` 补 `setFontFeatureSettings("tnum")`（表格数字 / 等宽数字）。修后 `band` 恒定 428px，相隔 1 秒的两帧在同一批像素点上取色：L(105,79,153) / L40(66,79,157) / M(36,79,159) 完全一致，R 只差 1 个色阶 —— 渐变彻底静止。

### vc229 ~ vc233（悬浮时间支持渐变）

- **长按状态栏时钟弹出的「悬浮时间」现在跟随渐变色**：之前浮窗里的时间是纯白色，和状态栏的渐变对不上。现在浮窗走与状态栏同一套 `GradientTextSpan`，起止色取「渐变」页的起点色/终点色（AUTO 时回落第一位/最后一位数字色），并按背景亮度做同样的压暗适配。
- **方向修正（关键）**：浮窗是居中的 TextView，一开始按「色带偏移 = 文字实测宽度」传参，结果渐变整体反向（左=终点色、右=起点色）。真机实测确认浮窗的着色原点就是视图原点，**传 0 才是正向**（与状态栏一致）；设置页预览卡因为布局路径不同才需要传文字宽度。两处不要统一。
- 排查记录：中途试过自绘 `FloatClockView`（在 `onDraw` 里自己 `drawText` + `LinearGradient`），发现 `TextPaint.setShader` 在自建视图里的坐标原点无法稳定推导、扫参结果帧间乱跳，已回退为 span 方案并删掉该类；另有一次浮窗「整个窗口 isOnScreen=false」的现象，实为同一 SystemUI 进程内反复长按/关闭导致的窗口状态卡死，重启 SystemUI 即恢复，与渐变代码无关。

### vc227 ~ vc228（端点色点呼吸改成「双涟漪」）

- **按用户选择把「旋转亮弧」换成「双涟漪」**：选中起点色/终点色时，色点外圈不再是绕圈转的亮弧，而是**两圈同心圆环从色点边缘向外扩散**，相位错开半圈（0.5），边扩边淡（透明度按 `(1-k)^0.7` 衰减），一圈 1.6 秒。两圈错相保证任何时刻都至少有一圈处在可见的中段，像水面涟漪一样持续外扩。
- 参数：环线粗细按色块半径等比缩放（`max(2.5px, r*0.095)`）、最大扩散半径 `0.98r`（不越界）、峰值不透明度 255。实现仍在 `BreathSwatchDrawable` 里，由设置页的 50ms `breathTick` 推进相位，**不新增定时器、不额外占用 CPU**。
- 调试过程：第一版用 `(1-k)^1.2` 衰减 + 从 `0.96×实心半径` 起扩，结果最亮的时候正好被实心圆盖住、肉眼只剩一闪；改成从 `1.02×实心半径` 起扩 + 指数 0.7 后，环在扩散中段就清楚可见。

### vc225 ~ vc226（任务开关/保存修复 + 大滑块 + 预览跟随任务显秒 + 到点秒数不再僵住）

- **修 bug：任务开关要点两次才生效、保存后列表里看不到新任务**。根因是 `applyTasks()` 先更新内存列表紧接着调 `refreshTaskSummary()`，后者又从 Secure 回读（此时写盘还没落地）把内存列表冲回旧值。现在拆成 `updateTaskSummary(tasks)` 只刷 UI 不读盘，`applyTasks()` 改为**乐观更新**（先内存 + UI，再写盘，写失败才回滚并提示）。
- **「提前开始」「持续时长」两条滑杆的滑块改大**：新增 `makeTaskSlider()`，滑块 30dp 紫圆 + 白描边、轨道两端留 16dp 内边距、控件最小高度 52dp，好按也好拖。
- **到点显秒时，设置页预览也显示秒**：模块新增 Secure `coloros_clock_seconds_effective`（**任务窗口的覆盖值**：-1 = 没有任务命中、跟随总开关；1 = 强制显秒；0 = 强制关秒），由 SystemUI 侧在任务状态变化/总开关变化时写入；设置页预览据此覆盖总开关显示，不再是「状态栏带秒、预览却不带秒」。
- **修 bug：任务到点开显秒后，秒数要僵十几秒才恢复跳动**。根因是显秒关闭时 ticker 处于「自适应补色」模式，`tickDelay` 已衰减到 30 秒且已 `postDelayed`，而 `installTicker()` 开头发现该 View 已在 ACTIVE 表里就直接早退，于是旧的慢节拍一直沿用。现在 `applyTaskState()` 先 `stopTicker()` 再按目标状态重装 ticker。
- **实测结论（配任务 vs 不配任务）**：都关显秒、窗口未命中时，10 秒窗口内 SystemUI 的 utime+stime —— 有 2 条任务 72 jiffies ≈ 7.2% 单核，清空任务 77 jiffies ≈ 7.7% 单核，**60 秒兜底重算的开销在噪声内**（纯算术、无唤醒锁、无 AlarmManager）。
- 端到端实测：任务窗口内模块日志 `WRITE: [12:44:05] … [12:44:06] … [12:44:07]` 每秒一条连续；开关一次点击即写盘（`enabled:false`）；保存后列表立刻出现 2 个开关。


### vc224（旋转亮弧呼吸 + 任务弹窗状态栏修复 + 任务调度修复）

- **端点色点的呼吸效果改成「旋转亮弧」**：原来的径向散光只是明暗变化，用户反馈「不够明显，看不清楚」。现在选中起点色/终点色时，色点外圈是一条**暗色轨道环 + 一段 105° 亮弧 + 45° 拖尾 + 弧头光点**，绕圈旋转，2.2 秒一圈（人眼对位置变化比明暗更敏感）。轨道、拖尾、亮弧、光点的粗细都按色点半径等比缩放。
- **修 bug：进入「自定义任务」弹窗时状态栏整条消失**。根因是弹窗主题 `Theme_Translucent_NoTitleBar_Fullscreen` 自带 `FLAG_FULLSCREEN`，把状态栏隐藏了。现在给弹窗窗口清掉 fullscreen 标志、加 `FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS`、状态栏设透明，并按深浅色分别设置/清除 `SYSTEM_UI_FLAG_LIGHT_STATUS_BAR`，弹窗打开时状态栏正常显示。
- **修 bug：改了系统时间后任务不生效**。定时器用的是 `postDelayed`（按 `uptimeMillis` 计），改系统时间/时区不会让它重算，于是任务窗口永远等不到。现在监听 `ACTION_TIME_CHANGED` / `ACTION_TIMEZONE_CHANGED` / `ACTION_DATE_CHANGED` 立即重算任务并重新排定时器；同时把下一次重算的等待上限从 6 小时压到 **60 秒**（每分钟兜底一次，休眠唤醒/跨时区也能自愈，开销可忽略）。
- **修 bug：任务到点该显秒、状态栏却没变化**。若到点那一刻还没拿到时钟 View（`sClockView == null`），状态会被记成「已生效」而之后不再重试。现在即使状态没变化，只要当前任务是「显秒/关秒」就再兜底执行一次应用。

### vc223（自定义任务 + 散光最亮 + 删「小时颜色」卡）

- **统计行右卡换成「自定义任务」**：原来那张「小时颜色」小卡（色点 + 色号）整卡删除，相关的 `refreshColorSummary()`、`colorDotView` / `colorValueView` 字段与呼吸分支一并删除。新卡没任务时显示「无任务」，有任务时显示「N 个任务」，全部关闭时显示「已全部关闭」。
- **点卡片弹出「自定义任务」弹窗**：从点击的那一点**圆形展开**铺满一张卡片（`ViewAnimationUtils.createCircularReveal`，280ms），里面是任务列表 + 右下角圆形「＋」按钮；点「＋」进编辑页，点任务行进同一条的编辑页。
- **任务能做什么**：触发方式可选**每整点**或**自定义时间（HH:mm）**；可设**提前 N 分钟**开始（0~59）；可设**持续 M 分钟**（1~180）；动作可选**显秒**或**关闭显秒**——即「到点自动开秒 / 到点自动关秒」，两条规则同时命中时「关闭」优先。
- **落地方式**：任务列表以 JSON 存 Secure `coloros_clock_seconds_tasks`；设置页无 `WRITE_SECURE_SETTINGS` 时走广播 `ACTION_SET_TASKS` 由 SystemUI 里的模块代写并轮询校验。模块侧新增任务引擎（`reloadTasks` / `evaluateTasks` / `applyTaskState` + 精确定时器），把「是否显秒」统一收口到 `secondsOn()`（任务命中 > 总开关）。
- **散光呼吸亮度调到最亮**：端点色点的散光中间色 35% → 65% 不透明度，呼吸亮度从平方衰减改为线性（峰值满亮），谷底强度 0.45 → 0.68，扩散半径谷底 0.58 → 0.72，看起来更亮、起伏仍明显。
- **i18n 补齐**：新增 28 条任务相关文案（22 条界面 + 6 条摘要模板），并把此前遗漏的 6 个键（`settings_digit_sum_v2` / `settings_digit_tab_digit` / `settings_gradient_title` / `settings_gradient_start` / `settings_gradient_end` / `swatch_brown`）补进全部 20 个语言目录——`tools/check_i18n.py` 从「6 键不一致」恢复为 **130 键 × 22 文件全部一致**。
### vc222（渐变预设换色）

- 第一套预设（黄绿 `#C3F823` → 紫 `#5E32FE`）保持不变，其余五套按用户指定换色：
  - 琥珀 `#FFBB27` → 紫 `#7411FF`
  - 玫红 `#E94F8C` → 藏蓝 `#164FA3`
  - 橙 `#FD5E11` → 青 `#19D5FE`
  - 品红 `#F01996` → 米黄 `#FEDF80`
  - 金 `#F2B635` → 橄榄 `#4B5D16`
- 说明：用户给的「#FFB27」只有 5 位，按 `#FFBB27`（琥珀）实现，若原意是别的值再改。

### vc221（散光呼吸 + 删「省电自适应」+ 单色页冒号居中）

- **端点色点改为散光呼吸**：起点色 / 终点色的色点外圈从「一圈描边」改成**径向散光**（向内到外由实到虚），呼吸周期 1.2 秒，谷底 0.45、峰值最亮；色点容器 40dp → 48dp，实心圆仍 28dp，外圈 10dp 全部留给散光。
- **删掉「省电自适应」**：此前系统省电模式开启时会暂停秒级刷新（秒数冻结）。按用户要求整段删除该行为——现在省电模式下照常走秒，只在**熄屏**时暂停/降频。`isPowerSaveMode()` 方法一并删除。
- **修 bug：单色页预览的冒号下移**。逐位上色时整串被切成多个绘制 run，宿主给冒号选的字形基线更低（实测冒号中心比数字中心低 16.5px，第二个点底边正好落在基线上）；整串一个 run（渐变模式）时冒号会被抬高约 0.11em。新增 `ColonLiftSpan`，在逐位分支给每个 `:` 抬 `0.11em`，冒号中心回到数字中心（实测 456..542 vs 459..545）。
- **渐变页删掉说明小字**「把第一位与最后一位的颜色连成渐变」，页面更紧凑。
- README 21 种语言的特性表同步删除「省电自适应」一行（`tools/readme_l10n_*.py` 里删源、重新生成 README.md 与 docs/i18n/README_*.md）。

### vc220（单色预设精简为 10 颗）

- **删掉棕色 `#795548`**：单色页预设从 10 颗变 9 颗，加上「跟随系统」正好 10 颗，两排各 5 颗、间距统一（此前第二排挤 6 颗）。
- 选它删的理由：棕色在深色状态栏上几乎看不见，是这套预设里可用性最差的一个。

### vc219（渐变页禁止展开预览 + 页签改名「单色」+ 跟随系统并入色板）

- **渐变页点预览不再展开**：点击与触摸事件都被拦掉——渐变是整串一个色带，没有「逐位」可编辑对象，展开没有意义。
- **切页自动收回**：从单色页切到渐变页时，若预览正处展开态会自动折叠；切回单色页同样从折叠开始。
- **页签名**「逐位颜色」改为「单色」（英文 `Digits` → `Single`）。
- **「跟随系统」整行胶囊删除**，改成色板里的一颗圆（灰色圆环 + 一条斜线），点它 = 把当前位设为跟随系统；省下一整行高度。

### vc218（撤回四色渐变，回到两色）

- 四色渐变试做版（vc217）按用户要求整段撤回，渐变仍为「起点色 → 终点色」两色。
- 清掉 Secure 里残留的 `gradient_mid1` / `gradient_mid2` 键（新代码不读它们）。

### vc216（渐变预设胶囊）

- 渐变页新增两排共 6 套**渐变预设胶囊**（左起色 → 右终色的渐变长条），一点即同时写入起点色与终点色，胶囊上不显示色值。
- 单色页的实心预设点在渐变页隐藏，两套不混用。

### vc215（关掉颜色总开关，预览回到默认色）

- **修 bug**：关掉「数字颜色」总开关后，预览卡仍按已选颜色渲染；改为总开关关闭时预览一律回默认系统色，与状态栏行为一致。

### vc214（页签即开关 + 端点色呼吸光晕）

- **删掉渐变页的「启用渐变」开关**：停在渐变页 = 启用渐变，回到单色页 = 关闭渐变，页签本身就是开关。
- **端点色呼吸光晕**：点起点色 / 终点色胶囊时，那颗色点外面出现呼吸光晕（周期 1.2 秒，谷底 0.45、峰值最亮），与数字位的光晕呼应。


### vc213（数字颜色卡改为「逐位颜色 / 渐变」两页签）

- **页签切换**：数字颜色卡标题行下新增两段式页签「逐位颜色 | 渐变」，按 m19412 手绘示意图重做。**预设两排 10 颗色点与三条色相/饱和度/明度滑杆两页共用**，切页只换上半部分的说明行与渐变端点行，卡片下半部分不动。
- **渐变页**：启用渐变开关 + 起点色 / 终点色两胶囊 + 说明「把第一位与最后一位的颜色连成渐变」；点胶囊后下面的预设色点与滑杆即改为编辑该端点色。
- **逐位页**：保留「点预览时间，可编辑颜色」提示；取色目标回到正在编辑的那一位数字。
- **默认落在哪页**：渐变已启用时直接停在渐变页（此时逐位颜色不参与渲染），否则停在逐位页。
- **取色标记**：切到渐变页时预览卡的下划线 / 光晕 / X 圆钮自动隐藏（无处可落），切回逐位页自动恢复。

### vc212（删除「流动」，只保留静态渐变）

- **按用户要求整段移除「流动」**：渐变只保留「起点色 → 终点色」的固定渐变，不再有流动/流动速度滑杆。
- **删掉的代码**：`GradientTextSpan` 里的相位计算、`Matrix` 平移、`isFlowing()`；模块里的 `FlowAnimator`/`FLOW_ANIM`/帧率自适应/逐帧 `invalidate` 驱动；设置页的「流动」开关、「流动速度」滑杆与读数；`ClockSecondsConfig` 里全部 `GRADIENT_FLOW_*` 键与广播动作。
- **效果**：状态栏 CPU 占用回到基线（实测 SystemUI 单核 ~7%，此前开流动时 ~40%）；渐变外观、起点/终点取色、预览卡同步全部不变。
- **旧配置键清理**：`coloros_clock_seconds_gradient_flow` / `..._gradient_period` 不再读取，残留值无影响。

### vc204 ~ vc211（渐变流动改为逐帧，与秒解绑）— 已于 vc212 整段移除

> 以下内容仅作历史记录：vc212 已按用户要求删除「流动」功能，这一节的实现代码不复存在。

- **流动不再跟秒跳（vc204）**：相位从「当前秒」改成单调时钟 `SystemClock.uptimeMillis()`，肉眼是连续推进的，不再一秒跳一格。
- **色带逐帧平移（vc204）**：不再每帧重建 `LinearGradient`，改为一次建好再用 `Shader.setLocalMatrix` 平移；位移不足 0.35px 时不重设，避免抖动与无谓开销。
- **帧率自适应（vc206/vc208）**：帧间隔 = 周期/240，夹在 **50~120ms（8~20fps）**；周期越长帧率越低，60 秒/圈时约 8fps。
- **修「流动时 CPU 吃满一个核」（vc207）**：原实现让 `TextUtils.equals` 短路失效 → `setText` → `invalidate` → `onDraw` 钩子 → 再 `setText`，闭合成死循环（真机实测 SystemUI 单核 96%，且与帧间隔无关）。改为显式 `sForceRewrite` 标记，只在配置变更时强制重写一次。
- **流动期间跳过每帧重算文本（vc208）**：`onDraw` 钩子在流动时不再调用 `refreshClock`（秒数由 1 秒 ticker 负责），省掉每秒 20 次的字符串与 Span 重建。
- **熄屏 / 全屏时自动停、恢复后自动续（vc210/vc211）**：改用「状态栏时钟最近是否真的出过帧」判断（`PowerManager.isInteractive` 在 ColorOS 上会误报），3 秒没出帧就停掉动画器；每秒的 ticker 会重新检查一次，条件恢复自动挂回。
- **实测开销**：20fps 时 SystemUI 单核约 +25~35%（关闭流动时约 15%）；这是状态栏窗口整体重新合成的成本，模块侧已无冗余工作。流动默认关闭，属可选功能。
- **设置页预览同步流动（vc204）**：预览卡用 `postOnAnimation` 驱动，改色/改周期立即反映。

### vc201 ~ vc203（流动速度可调）

- **流动速度滑杆（vc201）**：渐变卡「流动」开关下新增「流动速度」滑杆 + 右侧实时读数（如 `4.0 秒/圈`），可调范围 **1.5 ~ 60 秒一个来回**（vc203 起上限从 10 秒抬到 60 秒，每格 500ms）。松开滑杆才写盘（`coloros_clock_seconds_gradient_period`），拖动过程只更新预览，避免拖动期间反复广播。
- **只搭在现有 1Hz 重绘上（vc201）**：周期只是改变相位步进量，不加定时器、不加 invalidate 循环，额外开销仍≈0。
- **滑杆与开关联动（vc201）**：仅「渐变 + 流动」都开启时可用，否则置灰（alpha 0.4）。
- **读数与实际生效值对齐（vc203）**：SeekBar 松手瞬间的最终进位原来只写盘不更新读数，会出现「显示 27.5 秒、实际写 42.5 秒」的错位；现在 `onStopTrackingTouch` 与 `onProgressChanged(fromUser=false)` 都同步内存值与读数。

### vc192 ~ vc193（数字颜色渐变 + 流动）

- **渐变（vc192）**：状态栏时间支持「起点色 → 终点色」的整串渐变，默认**关闭**。实现方式是给整串文本挂一个自定义 `CharacterStyle`（`GradientTextSpan`），在 `updateDrawState` 里给画笔设 `LinearGradient`——**不自绘、不新建 View、不额外定时器**；相位取自墙钟，完全搭在时钟本来就有的每秒重绘上，额外开销≈0。
- **起点色 / 终点色可自定义（vc192）**：渐变行下新增「起点色」「终点色」两个色点，点一下即把下面的预设色板与三条 HSV 滑杆切换为编辑该端点色；未自定义时自动沿用「第一位数字色」与「最后一位数字色」，零配置也有渐变。取色即自动启用渐变。
- **流动（vc192）**：可选的色带流动，渐变关闭时置灰。色带用 `Shader.TileMode.MIRROR` 对称循环，避免「终点色 → 起点色」处出现硬接缝。
- **渐变按文字实际宽度铺（vc193）**：改用 `Layout` 的行左右边界而不是 View 宽度；设置页预览卡是 match_parent + 居中，按 View 宽度铺只会露出色带中段（真机表现为「颜色被冲淡成一片粉」）。
- **设置页预览卡同步渐变（vc192）**：预览时间与状态栏共用同一个 `GradientTextSpan`，做到「预览即所写」；编辑渐变端点时隐藏选中位的下划线 / 光晕 / X 圆钮。

### vc189 ~ vc190（改色展开手感收尾）

- **vc189**：折叠态点颜色改为**同步展开**（`expandDigits()` 挪到 `applyDigitColor` 顶部，不等写配置回调往返，拖色相滑条展开不再滞后）；新增 `mExpandingAnim` 标记，展开动画期间光晕不按飞行中的位置绘制，数字落定后才点亮，消除展开瞬间的光晕残影。
- **vc190**：「数字颜色」卡副标题文案改为「点预览时间，可编辑颜色」（中英同步），提示用户通过点击预览时间进入编辑态。
- **vc191**：删除「数字颜色」卡内的「正在编辑：时十」行（该行与预览卡选中位光晕重复；设置页为 Probe 版与普通版共用，两个包同步生效）。

### vc186 ~ vc187（改色时的预览卡形态）

- **vc186（已回退）**：曾把「点预设/拖滑杆改色时预览卡自动收起」当作修复，方向搞反。
- **vc187**：恢复改色时的展开取色反馈——在「数字颜色」卡点预设圆或拖色相/饱和度/明度滑杆时，预览时间卡进入「设置颜色」状态（选中位抬高发光、下划线常驻、X 圆钮挂在弧顶），改色效果当场可见；这是预期行为，不是 bug。
- **vc188**：折叠态点颜色仍不展开 → 在改色成功回调里主动 `expandDigits()`；现在点预设圆、拖色相/饱和度/明度滑杆、调色盘确认，预览卡都自动进入逐位取色态。

### vc148 ~ vc168（数字颜色卡改版）

- **「数字颜色」卡重做（vc149）**：预设改成 **两排、每排 5 颗**小圆点（点一下立即生效，不再需要「应用」按钮，也不显示选中角标）；去掉「预设」两字与「调色盘」按钮，只保留「跟随系统」；新增 **色相 / 饱和度 / 明度** 三条滑杆做精细调色。
- **预览卡折叠/展开尺寸一致（vc150~vc162）**：展开时锁定预览卡高度为折叠态快照值（`mCardHFold`），长弧几何两态统一（`setHeightFactor(1f, 0f)`），展开字号加高度上限 `availH*0.46` 防止盖住长弧。
- **修复冷启动首屏两张卡贴死（vc165）**：卡片间隙原来只在 `setPreviewGap()` 里给，冷启动首次进设置页该方法未跑过 → 预览卡与「切换显示秒数手势」卡之间无间距。改为在 `addView` 时即显式给 `bottomMargin = dp(12)`。
- **修复收起后长弧消失（vc166）**：收起路径不经过 `animateGrow`，弧停在 `fadeDecorTo(0f)` 的全透明状态；在 `animateDigits(false)` 结束回调里补 `fadeDecorTo(1f, 200L)`。
- **长弧不再随展开/收起淡出（vc167）**：`setDecorAlpha` 不再把装饰透明度传给长弧，弧恒为不透明，位置与卡片绑定。
- **修复点开预览时「网络时间」行闪一下（vc168）**：展开时字号变大把 `previewPlate` 撑高、把网络时间行顶出锁定的卡片高度再缩回；改为锁定 `previewPlate` 高度为折叠态快照值 `mPlateFoldH`，收起时归还 `WRAP_CONTENT`。

### vc169 ~ vc171（预览卡元素位置微调）

- **X 圆钮下移、时间整体上移（vc169~vc170）**：X 关闭钮改为挂在 `previewPlate` 内、用 `topMargin` 定位到「下划线下方、弧内空带」，不再用 `translationY`（避免每帧 `positionMark()` 重算把它拉回原位导致「跳动」）；网络时间行上移。
- **三处位置精调（vc171）**：按真机调参结果固化——整组数字 `translationY = -10dp`、X 圆钮 `targetCenterY = 下划线 + dp(20) + dp(17)`、网络时间行 `padding-top = dp(19)`。临时的 DEBUG 三滑杆调参卡已删除。


### vc172 ~ vc181（X 关闭钮定位与点击修复）

- **光晕跟随数字上移（vc172）**：数字整体上移 10dp 后，光晕（独立子 View）不吃翻译位移，改为在 `positionGlow()` 里补 `- dp(10)` 与数字同步。
- **预设白色改棕色（vc172）**：预设色里的纯白在白卡上看不见，换成棕 `#795548`（亮度 0.29 ≤ 0.55，符合状态栏取色阈值）。
- **下划线跟随数字抬高（vc174）**：`positionMark()` 里 `top = mSelInk.bottom + dp(10) - mLiftNow`，与 `LiftSpan` 抬高等量。
- **X 圆钮位置调整并锚定网络时间行（vc174~vc180）**：X 改为按「网络时间文字顶边 - 1dp」定位（用 `netTimeView.getLocationOnScreen()` 而非容器顶，避开 padding 误差）。
- **修复 X 按钮点不动（vc181）**：X 挂在只有 296px 高的 `previewPlate` 内，却有一大半伸出其边界。Android 触摸命中测试先按父容器 bounds 裁剪，点在 `previewPlate` 外时它不处理触摸，挂在其上的 `TouchDelegate` 也不触发。改把 `TouchDelegate` 挂到整张预览卡 `mPreviewCard`（纵向完整覆盖 X 且已 `setClipChildren(false)`），hit 矩形从 plate 坐标换算成 card 坐标。真机验证：点 X 能正常收起预览卡、再展开正常。


### vc182（跨分辨率防溢出）

- **修复高密度（density ≥ 720）下「网络时间」行被挤出卡片（vc182）**：网络时间文字原为 `WRAP_CONTENT` 且无宽度约束，高密度时整行「网络时间 xx:xx:xx（本地 Ns）」比卡片还宽，`LinearLayout(CENTER)` 把它挤出左边界、并把右侧「同步」按钮压成半个字。改为 `weight=1` 可伸缩 + `singleLine` + 超宽省略号（`TruncateAt.END`），「同步」按钮固定 `WRAP_CONTENT` 不再被压。真机验证 density 400/560/640/720 均正常。
- 顺带确认：下划线、光晕、X 圆钮的定位全部基于运行时实测（墨迹框 / 字号 / 网络时间文字屏幕位置 / dp），换分辨率不会错位（density 400/480/560/640/720 逐一截图核对）。


### vc183（网络时间行居中修回）

- **修复 vc182 引入的网络时间位置偏移（vc183）**：`weight=1` 让网络时间 TextView 占满剩余宽度后文字默认左对齐、贴到卡片左边。补 `setGravity(Gravity.CENTER)` 让文字在自身框内居中，位置恢复原样，同时保留高密度防溢出（省略号）能力。


### vc184（同步按钮位置修回）

- **修复「同步」按钮被推到最右、盖在长弧上（vc184）**：vc182 的 `weight=1` 把「网络时间」文字撑满整行、把「同步」挤到卡片最右缘。回到 `WRAP_CONTENT` + 整组 `Gravity.CENTER` 居中（同步紧跟文字之后，位置恢复原样）；防高密度溢出改用 `netRow` 布局后动态给 `netTimeView.setMaxWidth(行宽−同步宽−间距)`，超宽仍在自身框内省略号截断，但不改变整组居中位置。


### vc185（个别分辨率预览数字下半被裁）

- **修复「个别分辨率下预览时间数字下段没了一半」（vc185）**：展开时 previewPlate 高度被锁为折叠态一行高，数字放大后字形墨迹高（≈字号×1.17）加上整体上移 10dp 超出 plate 可见高度 → 被裁掉下半段。
- 旧的字号高度上限用 `cardH×0.46`，在矮卡上（如 density 320：plate 仅 169px、字形 159px+上移 20px）仍偏大导致裁字。
- 改为按「plate 实际可用高（mPlateFoldH − 上下 padding）」反推字号上限（系数 0.82≈1/1.17 留亚像素余量），保证字形始终完整落在 plate 内。
- 真机 320/400/480/560/640/720 六档展开验证：数字下半段全部完整、无裁切。

### vc186（改颜色不再让预览卡进入取色态）

- **修复「在数字颜色卡上点预设 / 拖色相滑杆，预览时间卡的数字自动进入设置颜色状态」（vc186）**：用户先点过预览数字展开取色后，再回到颜色卡换色，预览卡会**一直停在**展开取色态——选中位抬高发光、其余位变淡、下划线常驻、X 圆钮挂在弧顶 Garamond。实际换色时视觉重心被这一大堆"正在编辑"的装饰干扰，读不出新颜色的效果。
- 修法：`applyDigitColor()` 的写配置成功回调里，进 `refreshDigitSwatches()` 之前补 `if (mDigitsExpanded) collapseDigits();`。点预设圆、拖色相 / 饱和度 / 明度滑杆、在调色盘对话框确认取色都走这一条路径，切完颜色预览卡立即回到紧凑单行，只保留改色结果。
- 真机验证（density 560）：①紧凑 → 点预设，保持紧凑；②展开 → 点预设，自动收起为紧凑；③展开 → 拖色相滑杆，同样自动收起；对比 vc185 同操作会一直停在展开取色态。

### vc172（光晕跟随 / X 再下移 / 预设白色改棕）

- **光晕跟随数字上移**：整组数字设了 `translationY=-10dp`，但光晕是 previewPlate 下独立子 View 不吃该平移，`positionGlow()` 的 `topMargin` 补 `- dp(10)`，避免数字抬上去、光晕留在下面。
- **X 圆钮再下移 7dp**：`targetCenterY = 下划线 + dp(20) + dp(24)`（原 +17）。
- **预设白色改棕**：`HOUR_COLORS` 里 `0xFFFFFFFF` 换成 `0xFF795548`（棕），白圆在白卡上看不见；`colorNameOf` 与 `swatch_brown` 字符串（中/英）同步。

### vc173（X 圆钮移到弧顶红点、贴近网络时间）

- **X 圆钮定位到弧顶红点**：X 关闭钮中心改为按视觉位置固化 —— 由「下划线 + 20dp」（vc170/171 的弧顶近似位）整体下移到「下划线 + dp(125)」，让 X 落在长弧中央、并与下方「网络时间」行之间留约 10dp 间隙。改用 `topMargin` 直接算入定位（每帧重算也不会跳动）。
- **清理调试脚手架**：移除 X 定位的临时 `CS-X` 日志、`targetCY_dbg` / `locStr` 辅助方法。

### 新增

- **「数字颜色」逐位取色**：原来只能给「小时十位」上色，现在时/分/秒的 **6 位数字各自独立选色**（预设 10 色 + 调色盘 HSV 取色 + 跟随系统）。颜色写在 `Settings.Secure` 的 `coloros_clock_seconds_digit_color_0..5`，SystemUI 侧按位补 `ForegroundColorSpan`，与原有小时标红共存。
- **预览卡展开取色**：轻点预览卡，数字放大并拉开字距、**把剩余宽度全部灌进字距**（8 个字符刚好铺满卡片可用宽度），下面两张统计卡收起，整体用 `ChangeBounds` 平滑过渡。展开后**直接点某一位数字**即选中该位。
- **选中位下划线**：选中数字下方画一根按其字形宽度取的短色线（颜色跟随该位当前颜色），随选中位实时移动，比「放大」这种改变字形的手法更稳、也不会撑破排版。
- **未选中的位变淡**：展开取色时其余 5 位降到 35% 不透明度，一眼看出正在调哪一位。
- **选中位发光呼吸（选中谁，谁在发亮）**：展开态被选中的那一位数字在 **2s 一个来回** 里呼吸发光。做法是把同一个字形用 `BlurMaskFilter` 模糊三遍画在数字底下（`drawText`，半径 0.30 / 0.15 / 0.08 字号，alpha 200 / 255 / 240 乘呼吸值）——外层大半径低透明度铺成整片光雾，中层贴着笔画，内层是芯光；数字本身由 TextView 画在最上层，于是看起来只有**笔画自己在发光**，不会出现一块方形色斑。**字形本身保持原本颜色**，光全在字外面。颜色跟随该位当前颜色：亮色（粉、橙、绿）是霓虹感，深色（深青、深灰）在白卡上读成柔和光环。展开动画期间不亮，动画结束才开始呼吸；换位、换色不打断节奏。（vc103 定稿，vc140 按用户要求回到这套形态。）
- **呼吸亮度曲线（vc123~vc139 真机调参）**：外层 alpha 走 `breath^1.6`（谷底收得干净），内层走 `breath^1.2`（峰值更亮、跟得更紧），动画区间 0.42 → 1.0。vc139 真机连拍量到的光晕像素量 15598 : 2890，约 **5 倍落差**——看得出清楚的呼吸，谷底也不会整段熄灭。
- **光晕方框 bug 的排查与修复（vc131~vc138）**：早期实现依赖 `BlurMaskFilter` 做模糊，真机上出现两个问题——①模糊半径从 0.85 字号改到 3.0 字号、屏幕上一个像素都不变，说明 ColorOS 硬件加速路径下 View 背景的 `BlurMaskFilter` 被直接忽略；②光晕被切出一个带直角的亮方框。根因是 `ViewGroup` 的 `clipToPadding` 默认为 true，即使 `setClipChildren(false)`，子 View 的绘制仍会被裁到 padding 内（硬边正好落在 padding 左沿）。修法：改用 `RadialGradient` 自绘柔光（不再依赖模糊），并把预览卡与 `previewPlate` 两层都设 `setClipChildren(false)` + `setClipToPadding(false)`。这条记在这里，避免以后又改回模糊。
- **等宽数字**：预览卡改用 tnum（tabular figures），秒数跳动时整行不再左右抖，下划线和光晕因此也钉在字上不动。
- **收起圆钮（X）**：展开态在**刻度长弧内部正中**出现圆形 X 按钮，点一下收回到默认字号与位置；展开时「网络时间」行隐藏、由 X 顶替（位置由用户指定），收起后恢复。
- **预览卡缓缓下拉（vc74）**：展开时预览卡以 420ms DecelerateInterpolator 拉长到「切换手势 / 小时颜色」两张统计卡的底边，统计卡暂时收起，收起时再回来——卡片间距保持 12dp 不变。
- **深色模式可读性（vc66~68）**：深色主题下配置的深色数字自动提亮到可读亮度（HSV 提 V，不再向白色混合掉饱和度）；未选中位的变淡在深色下改为向卡片底色混合，不再直接消失。
- **浅色模式「数字自身发光」（vc143 起，vc145 定稿）**：白卡上靠「加亮」做不出发光——背景已是最高亮度。试过三轮，最后落在**颜色零偏差 + 光晕加量**：数字和光晕都用用户选的原色（不压暗、不提亮、不挪色相），可见度全部由光晕来扛——半径 0.46/0.24/0.11 字号、三条通道各叠画两遍、外加一圈 0.022 字号描边勾出笔画轮廓；真机验证青、红、黄几位都能在白卡上看到明确的一圈光。
- **未选中位恢复「同色变淡」（vc146，用户反馈）**：vc143 为了配合「选中位提亮到 0.72」，把未选中位改成向深色文字色混 62%，结果未选中位变成一整片暗色，读起来是「被涂黑了」而不是「变淡了」。现在选中位已是原色、不再提亮，未选中位也回到同色半透明：保留色相、只降到 30% 不透明度，整行看过去是「同一个颜色的深浅版」，选中的那位因为有一圈光而凸出来。**色相一律不动**（vc144 修正）：vc143 第一版为了让「明度已顶到头」的纯色（纯黄 `#FFFF00`、纯青、纯洋红）在白卡上亮得起来，先挪 22° 色相再提亮，结果选的黄显示成琥珀橙、选的青显示成天蓝 —— 预览颜色和状态栏实际生效的颜色对不上，等于误导用户（用户反馈「改回去吧，颜色不一样，误导用户」）。整段色相搬迁已删除：提不动的颜色就停在它能到的亮度，宁可光晕弱一点也不显示成另一个颜色。光晕半径从 0.30/0.15/0.08 放大到 0.42/0.22/0.10 字号。
- **预选色去掉「暗橄榄琥珀」（vc147，用户反馈）**：状态栏会按背景明暗自适配颜色——浅色背景上亮度超过 0.55 的颜色各通道 ×0.42 压暗。原来的琥珀 `#FFC107` 亮度 0.594，压暗后变成 `#6B5102` 的暗橄榄，用户在设置里点了「琥珀」、状态栏却画出一个脏暗黄绿，前后完全对不上。改成**暗琥珀金 `#D4A017`（亮度 0.392）**：视觉上仍是同一支黄色，但任何背景上都原样输出，设置里看到什么、状态栏就是什么。已把「预选色亮度必须 ≤ 0.55」写进 `HOUR_COLORS` 的注释作为硬性规则，以后加色先算 `Color.luminance()`。
- **卡片按压 3D 倾斜统一减到 2°（用户反馈）**。
- **展开/收起布局动画**：卡片位置变化走 DecelerateInterpolator，实测（10× 慢放逐帧测量）单调收敛、无回弹。

### 修复

- **下划线与光晕左右偏到数字旁边（vc112~vc121 真机事故，用户三次反馈）**：展开态字距被拉到 0.22em（约 34px），而墨迹框是用**字距清零**的 paint 量的、只含字形本身；TextView 却把字形画在含字距的步进框里，于是每位的「墨迹中心」都比真实字形偏左，下划线和光晕跟着一起歪。修法：按 `letterSpacing x textSize x 1.03` 把墨迹框右移补齐，**且首位不补**（首位的笔位就是行首，前面没有字距可补，补了会偏右整整一个字距）。逐位实测后六位误差全部不超过 1px。（vc117 补 0.5、vc118 补 1.5 都不对；vc120 试过直接用 `layout.getPrimaryHorizontal - getLineLeft` 校真值，但单行模式下那段 layout 是 1MB 宽的虚拟行，差值整体偏 57px，已回退。）
- **光晕外框随字形大小变（vc112）**：原来光晕 View 的尺寸取「墨迹宽 + 2 倍 pad」，于是窄字（如「1」）的光晕只有宽字的一半大，换一位就换个大小，读成「每位的光晕都不一样」。改为按 `max(墨迹宽, 0.62 x 字号)` 取基准，六位外框统一 223x260px。
- **下划线跟随抬起（vc111，已在 vc112 按用户要求回退）**：vc111 曾让下划线跟着数字抬 10dp，用户反馈「线是保持原来位置，不用也抬高」。vc112 起下划线**钉在未抬高的原位**，光晕同样不跟抬——数字自己抬走、光晕与线留在原位并保持同心。
- **呼吸节奏读成闪烁（vc111）**：呼吸周期 1.5s 偏快、谷底 6% 太暗，肉眼看成「亮—灭—亮」的闪烁而非呼吸。改为 2s 周期、谷底 30%，真机连拍确认整段平滑振荡。
- **预览卡数字字号指数暴涨（vc39 真机事故）**：`positionGlow()` 用 `previewView.getPaint()` 量字形墨迹后直接 `setTextSize()`，而该实例就是 TextView 自己的 `TextPaint`——字号被改成「当前字号 × 1.22」，下一帧 `getTextSize()` 读到放大值再乘 1.22，几百毫秒内涨到几百 px，数字换行、卡片撑爆屏幕。改为在 **paint 副本**上量墨迹（`new TextPaint(previewView.getPaint())`），顺带把 `expandedTextSizePx()` 里同类的临时改字号也换成副本。
- **「激活状态」卡只在未激活时出现**：已激活时不再占位，页面顶部直接是预览卡。
- **展开态数字被挤成两行（vc41 真机事故）**：Android 的 `letterSpacing` 是「每个字符后面都加一份」，最后一个字符后也加；原实现按 `长度-1` 算份数，整行恰好比可用宽度多出一个字距 → 必然换行。改为按 `长度` 计份，并给可用宽度留 3% 余量。
- **展开态「有时」还是两行（vc54 真机事故）**：computeExpandedMetrics() 在预览区还没 layout 完时（avail <= 0）退化成 sp(52) + 0.14 字距，这个组合在窄屏上必然超出可用宽度 → 偶发换行。改为此时直接返回、等 onLayoutChange 重算；并加了两级兜底：先收紧可用宽度（0.97 → 0.80，每次 −0.03），仍不够才压字号，最多重试 8 次。
- **下划线与数字不居中（vc73~77 真机事故）**：getPrimaryHorizontal(idx) 返回的是相对行首的笔位，TextView 居中排版还会再加整行平移；漏掉 layout.getLineLeft(line) 会让线整体偏左 23~31px。已补上，并改为按墨迹中心取位（宽 92%）。
- **发光与字形错位（vc55 / vc102 两次真机事故）**：vc55 是光晕按行盒（ascent/descent）居中、字形按墨迹居中，差半格 → 数字下方重影，改用墨迹框居中；vc102 是量整行宽度时把 letterSpacing 关成 0，导致 lineStart 高估一个字距（实测 114px），光晕与下划线整体右移一位——量整行必须用**带字距的 paint 副本**，量字形墨迹才用零字距。
- **单行模式把坐标算崩（vc87~94 真机事故）**：为防换行加的 setSingleLine(true) 让 TextView 把整行排在 1MB 宽的虚拟行上，layout.getLineLeft() 等全部失效（实测 523824px），下划线跑到屏幕外、点数字全被识别成第一位。改为**弃用 Layout 手动测量**：按 paint 量整行宽度求 lineStart，再按 measureText(whole, 0, idx) 逐字符求笔位；点击命中同法。
- **深色模式下数字几乎看不见**：adaptPreviewColor 深色分支原样返回配置色，深绿 #183419 与深色卡同色。新增 brightenForDark（HSV 提明度到 0.32）修复。
- **秒数跳动导致整行横向抖动（vc58）**：预览卡改用 tnum（等宽数字）后秒位变化不再挪动整行，下划线与光晕因此钉在字上不动。
- **展开态下被外部切显秒开关，预览数字错乱（vc143，用户反馈）**：预览卡展开后的字号、字距、下划线、光晕全靠「当时那一串字符的宽度」反解——`measurePerUnitWidth()` 量的是当前文本每 1px 字号占多宽，`previewGapCount()` 用的是当前字符总数。在设置里给数字上色时状态栏还关着显秒（`02:30`，5 字符，算出字号 240、字距 0.22），随后手动点状态栏开显秒，文本变成 8 字符但指标还是 5 字符那套（正确值是字号 153），整行被挤出可用宽度，数字挤成一团、下划线和光晕也停在按旧字号算出来的位置。修法：`mCfgObserver.onChange` 检测到字符数变化且处于展开态时，调用新增的 `relayoutExpanded()` 整套重排（恢复 `mFitSafety`/`mSizeShrink`/`mFitGuard` 初值 → 按新文本重算字号字距 → 把选中的 slot 夹回合法范围 → 重新定位下划线与光晕）。同时 `fitExpandedText()` 的单行分支补上 `positionGlow()`（原来只补了下划线，光晕会停在旧位置）。
- **展开态整行偏右约 17px（vc143，顺带发现的老问题）**：`mExpandedSpacingEm` 由解析式反解得出，受字体 hinting、每字符后多加的一份字距、亚像素取整影响总差几像素，实测左右边距 149 : 134。新增 `balanceExpandedWidth()`：按实测字形宽度与可用宽度重新算一次字距（只调字距不动字号），把整行校正到真正居中。

### 适配说明

- 「跟随系统」的位在浅色主题下按背景自动压暗（与状态栏 `adaptColorForBackground` 同一规则：浅底 + 亮色 → 各通道 ×0.42），保证「预览看到的 = 状态栏显示的」。

## v1.1.0（测试线 versionCode 11 ~ 36）— ColorOS 17 掉色根治、原生显秒常开、自证诊断

> **状态：未发布。** 测试线从 vc11 累积到 vc36 的全部改动归在本段；正式发版时本段即为 v1.1.0 的更新内容。

### 修复

- **ColorOS 17 显秒后小时十位颜色被系统"洗"回去（反馈最多的问题）**：根因是系统 `StatClock` / `setTextWithRedOneStyle` 以及部分第三方主题模块会按 `HH:mm(:ss)` 的模式重新生成时钟文本，把原来的 `ForegroundColorSpan` 一并剥掉。修法是在写入的文本末尾补一个**零宽空格 `U+200B`**，破坏模式匹配，让 Span 得以存活。
- **幂等判断不再只看文字**：`TextUtils.equals` 会把「文字没变、但 Span 被剥了」误判成「无需重写」而跳过；改为 `contentEquals` + Span 感知判断，Span 丢了就补。
- **关掉显秒后小时十位的颜色处理**：区分两种情况——分钟跳变引起的正常重绘不再被误判成「掉色」；真掉色则立刻补回。
- **显秒开启后的保色改为自适应节流**：从 2s 起，本轮没掉色就把间隔翻倍（4s / 8s / … 最多 30s）；一旦判定真掉色立即回到 2s。连续两次掉色后进入 **5 分钟冷却并自动停表**，不再长期每秒 setText 空烧；系统省电模式或熄屏时拉长到 ≥10s。守卫状态改为**按视图隔离**（此前的共享静态字段会让多个候选视图互相干扰，导致部分机型节流参数错乱）。
- **「关了显秒再打开，秒数不再跳动」**：状态栏时钟被候选池接管的那条分支没有挂上 ticker，已补 `installTicker`。
- **三星 One UI 单击状态栏无反应**：Samsung 分支此前把自己绘制的时钟当成了触摸目标，改为恢复真实 `TextView` 作为 `sClockView`。
- **长按状态栏时钟无反应**：修正候选视图缓存顺序、改用 `onDraw` 时机刷新、排除误命中下拉面板里的 qsclock。
- **简体中文本地化**：补 `values-zh-rCN`（85 个键，键集与基线一致）。

### 新增

- **ColorOS 17 原生「显示秒」强制常开**：反射 hook 系统 `ClockSecondsController` 的 `isOplusFiveMinutesActive` / `scheduleExpiryLocked` / `onUserOrModeChanged`，让系统自带的「显示秒（5 分钟后自动收回）」不再被收回；同时 hook `OplusClockExImpl#setTextWithRedOneStyle`（含内部类 `$1#run`），把文本重新夺回。**这些私有类找不到时静默跳过，不影响其它厂商机型，也不会因为系统改类名而崩溃。**
- **设置页「激活状态」卡**：与 SystemUI 进程内的模块做 PING/PONG 心跳，通过 `Settings.Secure` 的 `coloros_clock_seconds_active`（格式 `时间戳|versionName|versionCode`）判断模块是否真的跑起来了，不用再靠用户猜「要不要重启」。
- **App 内一键重启 SystemUI**：省掉插线跑 adb 的步骤，重启后自动轮询心跳确认生效。
- **颜色体检（colorCheck）**：一键检查当前时钟视图的 Span 是否健在，掉色时直接给结论。
- **诊断卡白话化 + 时钟探测（测试）卡**：把「为什么没生效」翻译成人话；可列出候选时钟视图、逐个试勾即时生效。这两张卡**只在 debug/probe 版本出现**（`if (BuildConfig.DEBUG)`），发布版不含。
- **设置页交互补全**：卡片按压反馈、刷新提示、一键生效。

### 适配说明

- 私有类 hook 依赖 ColorOS 17 的实际类结构，逐版本可能变化；找不到即降级为「只用 TextView 层方案」，功能不缺失，只是原生开关不再被强制常开。

## v1.0.9（versionCode 10）— 桌面入口、背景板呼吸灯与省电优化

### 新增功能

- **桌面图标（TIME）**：默认在桌面生成 `TIME` 图标，点开即设置页，不必再进 LSPosed 管理器翻。可在设置页「桌面显示图标」一键关闭（用 activity-alias 启停，不改 APK、不重启）。
- **背景板「呼吸灯」渐变**：承载时间的**背景面板**变成深色底 + 一枚柔和的**半弧光晕**（`RadialGradient`），像呼吸灯一样约 6 秒一个周期平滑明暗、且中心极缓慢漂移——全程丝滑、无「停顿太久」的顿挫感。浮窗底板与设置页预览背板同步呈现。**秒数字文字与状态栏始终保持系统原色**，呼吸常开、无开关。

### 优化

- **熄屏暂停刷新**：屏幕熄灭时暂停秒级刷新（状态栏不可见时不再每秒 setText/invalidate），亮屏立即恢复；与既有「省电模式暂停」合并为同一处判断。

### UI 美化（设置页）

- **全卡片按压反馈**：设置页任意卡片任意位置按下（含卡内开关/按钮），卡片朝受力方向 **3D 倾斜 3°** + 轻微下压，**按压点泛起紫色径向高光**（裁在卡片圆角内、不溢出），**松手弹簧回弹**复原。抽出为独立可复用组件 `PressTiltEffect`，由 `Activity.dispatchTouchEvent` 统一驱动（规避 ColorOS 上子视图监听收不到 UP 导致「压下去弹不回」）。
- **按压音效**：按下时播放一声沉闷的「咚」——内置 `res/raw/press_click.wav`，SoundPool 播放，**不受系统「触摸音」开关影响**（本机系统触摸音默认关闭）。
- **长弧刻度色板**：预览卡 ∩ 长弧刻度由色相循环改为**固定色板平滑渐变**——绿→**深绿 `#1B5E20`**、青→**深青 `#00695C`**，新增 **`#715C1F`（深金橄榄）** 与 **`#0F2350`（深海军蓝）**，去掉亮橙色；整条约 30s 缓缓流转、亮度 6s 呼吸、两端渐隐。**深色主题自动换用提亮色板**（否则深色段在深色卡片上完全看不见）。
- **小时颜色色块光晕**：呼吸光晕**最亮处 75% → 100%**，峰值更明显（大小不变）。
- **小时颜色卡三条同心弧**：关闭小时颜色时**不再隐藏**；禁用态色块由「半透明」改为**不透明淡彩**，避免背景弧从半透明色块透出、像盖住色块。
- **无障碍（TalkBack）**：小时颜色 10 个色块补 `contentDescription`（播报色号，如 #F44336）并用 `setSelected` 播报"已选中"；预览时间 / 网络时间 / 同步 / 设置 / 检查更新等 6 处点击点补 `setClickable(true)`，使读屏能识别为可操作项（标准控件文字与开关状态本就自动可读）。

### 内部优化

- 按压倾斜逻辑抽为独立组件 `PressTiltEffect`（可复用、职责清晰）。
- 色块光晕 **shader 缓存**（不再每帧 `new RadialGradient`）；预览时间 `SimpleDateFormat`/`Date` 缓存；触摸坐标数组复用；**预览卡滚出屏幕时跳过弧的高频刷新**；清理 `ArcTickDrawable` 死字段。
- **预览配置改「缓存 + ContentObserver」驱动**：原来每秒 3 次 `Settings.Secure` binder 读取（显秒开关 / 小时颜色开关 / 小时颜色值）改为进入页面时读一次进缓存，之后由 `Settings.Secure` 观察者推送刷新；观察者注册失败（个别 ROM 限制）时自动回退为每秒直读，保证状态栏点击/磁挑切换后仍实时反映。
- 新增 `ArcTickDrawableTest`（6 例，覆盖色板约定、深色提亮色板与取色插值），单测共 12 例全过。

### 其它

- 21 语言文案调整：新增桌面图标 4 个键，删除秒数字呼吸开关 2 个键（呼吸改为背景板、不再有开关），各语言保持一致。

## v1.0.8（versionCode 9）— 自动检测与安全加固

### 新增功能

- **状态栏时间识别名「自动检测」**：设置页「设置」弹窗内新增「自动检测」大按钮，一键识别状态栏时间控件并自动配置，无需用户理解「资源名」是什么。检测结果区分三种提示：①内置规则已识别（立即生效，无需重启）；②已写入自定义识别名（重启 SystemUI 后生效）；③未识别到（建议手动设置或重启重试）。
- **手填校验提醒**：手动填写的识别名若不含 `clock`/`time`/`date` 关键字，保存前二次确认，避免「乱填 → 以为设置好了」却不生效。

### 优化

- **设置页交互重构**：「自动检测」从卡片按钮移入设置弹窗，作为主操作（醒目大按钮）；卡片只保留「设置」入口，并补充说明文案。
- **移除浮窗日期行**：浮窗只显示时间，去掉底部日期行，界面更简洁（时间自适应字号、拖动/拉伸记忆不受影响）。
- **措辞统一**：「时钟」统一改为「时间」（中英文），更贴近用户表述。

### 安全加固（F1）

- **配置广播签名权限**：SystemUI 进程内注册的配置接收器新增 signature 级自定义权限 `io.github.kelebao.colorosclockseconds.permission.CONFIG`，要求发送方持有该权限。此前任意已安装应用可广播代写 `Settings.Secure/Global`（开关显秒、改识别名、改小时颜色、置 `AUTO_TIME`）；加固后只有与本模块同签名的设置页/磁贴可写入。

### 其它

- 21 语言新增自动检测相关文案键（共 66 个键保持一致）。
- README 21 语言同步更新（移除浮窗日期行描述、补充「自动检测」说明、版本徽章升至 1.0.8）。
- debug 构建新增权限自检日志：SystemUI 侧注册配置接收器后打印本模块是否持有签名权限，便于排查「设置不生效」。

## v1.0.7（versionCode 8）— 体验与健壮性增强

### 新增功能

- **下拉磁贴一键开关**：新增 Quick Settings 磁贴「时间显秒」，下拉通知栏即可一键切换显秒，无需打开设置页（磁贴走与设置页相同的 `Settings.Secure` / 广播代写路径）。
- **浮窗位置与尺寸记忆**：浮窗关闭时记住其位置与尺寸，下次长按按记忆恢复；不再每次都回到右上角默认大小。
- **浮窗日期显示**：浮窗底部新增日期行（跟随系统语言）。
- **浮窗双击切换显秒**：在浮窗时间上双击，可像点击状态栏时钟一样切换显秒开关（单击仍用于显示/隐藏按钮）。
- **省电模式自适应**：系统开启省电模式时自动暂停秒级刷新（状态栏秒数冻结），退出省电立即恢复，零额外耗电。
- **时钟识别可配置**：设置页新增「状态栏时钟识别名」，其它厂商机型若未能被内置规则自动识别，可填写其资源名（如 `clock`），留空使用内置规则。
- **模块自保护**：hook 在短时间窗口内异常次数超过阈值时自动停用本模块逻辑（置 `sSelfDisabled`），避免把 SystemUI 反复拖崩、触发 LSPosed 安全模式；恢复只需重启 SystemUI。

### 修复

- 修复快速连点时误弹浮窗（区分多指 `POINTER_UP` 与标准 `UP`，长按仍为 500ms）。

### 其它

- README 21 语言补充上述新功能说明。
- 新增 GitHub Actions CI：lint + 单元测试 + 多语言一致性校验。
- 新增单元测试（手势归一化、秒数补零后缀、小时十位检测）。

## v1.0.6（versionCode 7）

- 浮窗小时颜色改进程内缓存（广播更新，消除每秒 2 次跨进程 IPC）。
- README 21 语言厂商列表补充三星；默认开启显秒（首次安装自动写入）。

## v1.0.5（versionCode 6）

- 更新检查 / 关于模块界面精简；README 多语言同步。

## v1.0.4（versionCode 5）

- 点击状态栏时钟切换显秒（全局 dispatchTouchEvent 命中判定）。
- 小时十位数标红（显秒/关秒常驻）。
- 全厂商适配、21 语言界面。

## v1.0.3（versionCode 4）

- 重写为 legacy Xposed API 范式（仅 hook `TextView.setText` / `onDraw`），解决 ColorOS 15 启用即崩溃。

## v1.0.1 ~ v1.0.2（versionCode 2 ~ 3）

- 初版雏形与崩溃止血。