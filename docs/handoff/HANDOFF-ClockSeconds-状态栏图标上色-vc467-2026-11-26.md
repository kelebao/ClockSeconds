# 项目交接单 — ClockSeconds（状态栏图标整排渐变 / vc467 已完成）

> 用法 B（同机换会话），全文绝对路径。生成 2026-11-26。

## 1. 项目名片
- 名称：ClockSeconds — ColorOS 时钟秒数模块（LSPosed / Vector Xposed 模块）
- 目标：给 ColorOS/OPlus 状态栏时钟加秒数，并提供数字上色、整排渐变、高级设置页、桌面时间/天气组件。
- 版本 / commit：vc467 已完成 / `1.3.8-iconperf2` / HEAD `873ed84`(vc467)，工作树已提交（仅本交接单未跟踪）。
- 交接：2026-11-26，同机换 DSH 会话。负责人：用户 HSG。

## 2. 项目根与路径（用法 B 绝对路径）
- 工程根：`D:\MyApp\ClockSeconds`；工作台：`D:\MyApp`（临时脚本、_dist、_verification 在此）
| 绝对路径 | 内容 |
|---|---|
| `...\hook\ClockSecondsModule.java` | 核心 hook，**主战场**；状态图标上色 draw hook 在 :7237~7400 |
| `...\ClockSecondsConfig.java` | Secure 键常量/getter（前缀 `coloros_clock_seconds_`） |
| `...\settings\ModuleSettingsActivity.java` / `AdvancedSettingsActivity.java` | 主设置页（含"运行诊断"、状态图标开关）/ 高级设置页 |
| `...\widget\DesktopClockWidgetProvider.java` / `WeatherClockWidgetProvider.java` / `DesktopClockWidgetService.java` / `WeatherFetcher.java` | 数字组件 / 天气组件 / 秒刷新服务 / 天气抓取 |
| `...\app\src\modern\resources\META-INF\xposed\module.prop` | modern 清单（minApi=102 / targetApi=101，101 为 Vector 兼容） |
| `...\app\build.gradle.kts` | versionCode/versionName + 两 flavor |
| `...\tools\check_i18n.py` | i18n 门禁 |
| `D:\MyApp\ClockSeconds\.secrets\keystore.properties` | 签名配置（**明文密码在此，勿外传**） |
| `D:\MyApp\_dist\` / `D:\MyApp\_verification\` | APK 产物 / 真机截图 |
| `D:\MyApp\ClockSeconds\docs\handoff\` | 交接单 |
- 未随项目走：两台真机（见 3）；签名库 .p12 在工程内且被 .gitignore。可安全删：`app\build\`、`.gradle\`。

## 3. 环境差异表（同机）
| 项 | 值 / 验证方式 |
|---|---|
| JDK | `C:\Users\HSG\.jdks\temurin-25.0.4.1`；`java -version`=25.x |
| Gradle | `C:\gradle-9.8.1\bin\gradle.bat`；`--version`=9.8.1 |
| Python | `C:/Users/HSG/.dsh/dsh-runtimes/dsh-primary-runtime/dependencies/python/python.exe`（3.12.14） |
| adb | `D:/Android/Sdk/platform-tools/adb.exe`（client v41） |
| 真机 | 主测 `65DUBAJFWKWSVGXS`(PHP110/ColorOS16/SDK36)；备机 `ab8b3a49`(PHK110/ColorOS15/SDK35)；`adb devices -l` 两台 device |
| 凭证 | `D:\MyApp\ClockSeconds\.secrets\keystore.properties`（storeFile=.p12 / alias=coloros-clock / 密码在此文件，禁止贴出） |
| root | `adb -s ab8b3a49 shell su -c id`=uid=0 |

## 4. 从零跑起来
1. 代码已在工程根。2. Gradle 首次拉缓存（需联网）。3. 确认 `.secrets\keystore.properties`。
4. 构建（debug 必须生产签名，否则装机 INSTALL_FAILED_UPDATE_INCOMPATIBLE）：
```bat
set JAVA_HOME=C:\Users\HSG\.jdks\temurin-25.0.4.1
set PATH=%JAVA_HOME%\bin;C:\gradle-9.8.1\bin;%PATH%
set RELEASE_KEYSTORE_FILE=D:\MyApp\ClockSeconds\.secrets\coloros-clock-release.p12
set RELEASE_STORE_PASSWORD=<keystore.properties>
set RELEASE_KEY_PASSWORD=<keystore.properties>
set RELEASE_KEY_ALIAS=coloros-clock
cd /d D:\MyApp\ClockSeconds
call gradle.bat clean assembleModernDebug --console=plain
```
成功=`BUILD SUCCESSFUL`，APK=`app\build\outputs\apk\modern\debug\app-modern-debug.apk`。
5. 装机 + 重启 SystemUI（**必须，否则跑旧 DEX**）：
```bat
adb -s ab8b3a49 install -r -t app\build\outputs\apk\modern\debug\app-modern-debug.apk
adb -s ab8b3a49 shell "su -c killall com.android.systemui"
``` 等 8~10s。
6. 冒烟：`adb -s ab8b3a49 logcat -d -t 2000 | grep -E "WRITE-CHECK|SIC-COLLECT"` 有每秒日志即活。

## 5. 验证与门禁
- 完整：`gradle.bat clean assembleRelease testLegacyDebugUnitTest` + `"<python>" tools\check_i18n.py`
- 通过：BUILD SUCCESSFUL；单测 27/27；check_i18n `i18n consistency OK`（当前约 229 keys / 196 referenced / README 11×21）
- 已知 FAIL：无固定失败。check_i18n 若报 ar/ja 英文译值是**存量**（25 键历史遗留），非本次引入，别当 bug。
- 不能绕过：签名校验、versionCode 自增、check_i18n。

## 6. 验收定义
- 最小可用：①两台真机装新包且 `dumpsys package` 显示新 versionCode ②重启 SystemUI 后时钟带秒在走 ③目标 bug（右侧图标上色）肉眼可见 ④crash FATAL=0 ⑤check_i18n OK。
- 假象：构建成功但装旧包（没 killall SystemUI）；诊断 JSON appVersion 是旧值（Secure 缓存未刷，需重启 SystemUI 后从 App UI 点"运行诊断"）。

### 6.1 空跑验证（动代码前做完，接手者填）
| 检查项 | 应为 | 实际 | 一致 |
|---|---|---|---|
| `adb devices -l` | 两台 device | 两台 device | ✓ |
| `gradle assembleModernDebug` | BUILD SUCCESSFUL | BUILD SUCCESSFUL (22s) | ✓ |
| `check_i18n.py` | i18n consistency OK | i18n consistency OK (231/198) | ✓ |
| 已装版本 | vc467（见 A2） | 两机均 vc467 (467) | ✓ |
> 已空跑（2026-11-27 新会话），四项均一致。

## 7. 架构与数据流
- 两 flavor：**legacy**（旧 Xposed API82，入口 `assets/xposed_init`）+ **modern**（libxposed API102，入口 `META-INF/xposed/java_init.list`，appId 后缀 `.modern`）。同 APK 在 LSPosed/Vector 通用（modern targetApi=101 关键，见 11）。
- 模块进程注入 `com.android.systemui`：hook 时钟 TextView 加秒、hook `View.draw` 给右侧图标整排上色。
- 配置全走 `Settings.Secure`（前缀 `coloros_clock_seconds_`），设置页写、模块每秒/广播读。
- 桌面组件走 AppWidget + 前台服务每秒 RemoteViews 推时间位图；天气组件 Open-Meteo 60min 拉一次。
- 入口：`hook/ClockSecondsModule.java` 的 `handleLoadPackage`。

## 8. 当前状态清单
- ✅ 状态图标整排渐变功能（vc401→vc466）：开关 `coloros_clock_seconds_status_icon_gradient` 默认关；遍历右侧可见图标按屏幕 x 采同一渐变逐元素纯色；vc466 性能优化把控制中心 jank 从 ~5% 降到 ~2.4-4%。右侧图标已上色（vc467 修复）。
- ✅ **vc467 修右侧图标不上色（已完成）**：根因已定位——`handleStatusIconDraw` 的 `if (cls == SIC_CLASS_NOTIF)`(:7282) 与 `confirmedSystemRow = cls == SIC_CLASS_SYSTEM_ROW ...`(:7296-7297) 对**可空 Integer `cls`** 直接比 `int` 常量，`cls` 为 null 时拆箱抛 **NPE**，被外层 try 静默吞掉 → 每帧入口日志后即 return，图标永不上色(hits 恒 0)。已用 `D:\MyApp\_u467fix.py` 改 null 安全比较（`cls != null && cls == ...`），**已在备机 ab8b3a49 vc467 装机验证通过：SIC-PASS 有输出、hits 增长、通知栏页整排渐变、无 FATAL；主测机 65DUBAJFWKWSVGXS 亦装 vc467**。
- ✅ 已 commit 交付（含 HEAD 68beade 及更早）：组件跨机型自适应、组件同秒、天气组件(vc435+)、息屏停秒(vc443)、Vector 兼容(vc374)、电池上色保数字等。
- ❌ 已排除：TextClock 方案(vc442，RemoteViews 不渲染 TextClock)；Canvas.saveLayer+shader+SRC_IN 直着色(vc403，图标消失)；按图标名硬编码(vc451 误伤铃铛/网速/HD)。
- ✅ 已验证：vc467 null 修复使图标真正上色（备机通知栏页/主测机锁屏状态栏均见整排渐变）；性能未单独复测（沿用 vc466 优化）。

## 9. 已知坏掉 / 半成品 / 不能碰
- `ClockSecondsModule.java` 夹带**大量 DEBUG 日志**（搜 `SIC-COLLECT/SIC-DRAW-ENTRY/SIC-SKIP-GEOM/SIC-SKIP-LOC/SIC-PASS/SIC-DRAW-EMPTY`，都在 BuildConfig.DEBUG 下）。**提交前必须清干净**。
- 工作树自 HEAD 68beade 起未提交：vc466 性能优化 + vc467 修复 + 调试日志 + null 修复。**没跑通前别 commit**。
- 真机 ab8b3a49 现装 vc467（versionCode=467，lastUpdate 23:03:11）是**修 null 之前**的包，别误测旧包。

## 10. 明确不做 / 范围边界
- 未经用户明确同意 **不得** git tag / GitHub Release / 更新 Xposed-Modules-Repo（铁律）。
- 不改门禁、不跳 check_i18n；不做硬编码机型表（要做先问）。

## 11. 决策与理由
- 整排"按 x 采同一渐变、逐图标纯色"，不选每图标内部各自渐变——用户明确整排从首图标渐变到尾图标，图标会增减需自适应当前元素。
- 按 SystemUI 行容器结构+几何判定，不按图标名硬编码——跨 ROM 会变名，vc451 已误伤铃铛/网速/HD。
- modern `targetApiVersion`=**101** 不写 102——Vector 在 targetApi>=102 会屏蔽 de.robv 兼容层致 ClassNotFound；101 让 Vector 按 modern 加载又不屏蔽，LSPosed 也兼容（vc374 双框架实测）。
- 电池用原像素 MULTIPLY 叠渐变（保数字/闪电明暗），不整体 DST_IN 平涂——平涂会把电量数字一起涂没（vc412/vc422 教训）。

## 12. 踩过的坑与铁律
- **可空 Integer 与 int 常量 `==` 会拆箱 NPE**：`Integer cls=map.get(v); if(cls==3)` 当 cls=null 就 NPE，包在 try 里被静默吞，现象"日志打一半就停、计数器不涨"。→ Integer 比较前先判 null。
- **改模块代码不 `killall com.android.systemui` 就白测**：hook 注入 SystemUI 进程，不重启跑旧 DEX（诊断 appVersion 也显旧）。→ 装机后必 killall + 等 8~10s。
- **诊断只能从 App UI 点"运行诊断"**：shell `am broadcast` 被 CONFIG_PERMISSION 拒、`run-as am broadcast` 需 INTERACT_ACROSS_USERS。→ 别用 adb 广播触发诊断。
- **debug APK 必须生产签名**否则 INSTALL_FAILED_UPDATE_INCOMPATIBLE；降级装旧 versionCode 加 `-d`。
- **uiautomator dump 常报 could not get idle state**：三个动画 scale 设 0 有帮助但仍不稳，坐标定位优先 `screencap`+看图。
- **adb 版本冲突**：`D:/MyApp/_adb/adb.exe`(v32) 与 platform-tools(v41) 抢 5037，统一用 platform-tools v41。
- **Activity 未 exported**：不能 `am start` 直进设置页，必须从首页 UI 点进。
- **大文件脚本改要唯一锚点+断言**：ClockSecondsModule.java 是 CRLF/LF 混杂大文件，替换前断言 `count(old)==1`，写完核对编译。

## 13. 回滚与恢复
- 丢弃未提交：`git -C D:\MyApp\ClockSeconds checkout -- .` 回 HEAD 68beade(vc465)。
- 运行包回滚：重装 `D:\MyApp\_dist\ClockSeconds-vc465-icondrawhook-test-api102.apk`。
- 不可逆：删 Secure 键、卸模块、发版，做前确认。备份：`_dist\` 留历史 APK。

## 14. 安全红线与敏感操作
- 凭证只写位置（`.secrets\keystore.properties`，明文密码在该文件，绝不外贴）。
- 不能删写：`.secrets\`、手机上的 LSPosed/Vector 配置、`/data/adb/`。
- 不许外传：签名库、Secure 里的用户预设数据、含个人信息的截图。

### 14.1 敏感操作 = 必须人工逐次确认
| # | 操作 | 为什么 | 执行前说明 |
|---|---|---|---|
| 1 | 读/用 git 凭证 | 等于账号权限 | 用哪个凭证/远端/命令全文 |
| 2 | git push/tag/Release | 对外可见难撤回 | 远端分支、含哪些 commit |
| 3 | push --force/改历史/删分支 | 不可逆 | 影响范围、有无备份 |
| 4 | 删数据/覆盖配置/卸载组件 | 不可逆 | 删什么、怎么回滚 |
| 5 | 改门禁/跳过校验 | 掩盖问题 | 为什么跳、几次 |
| 6 | 内容发到外部服务 | 数据出域 | 发什么、发给谁、是否敏感 |
> 免确认（用户填）：只读操作（status/log/diff、adb devices/logcat、screencap）与本地 commit（不 push）。其余逐次确认。

## 15. 给接手 AI 的工作约定
- 先读文档再动手，没写清先问；改动前说改哪几个文件，改完给验证命令+实测结果。
- 文档与代码不符以代码为准并报告冲突。**6.1 空跑没通过前不许改代码**。每步给"改了什么/跑了什么/实测结果"。

## 16. 第一步做什么
先做 6.1 空跑；通过后构建+装机验证 vc467 null 修复：
```bat
cd /d D:\MyApp\ClockSeconds
call gradle.bat clean assembleModernDebug --console=plain
adb -s ab8b3a49 install -r -t app\build\outputs\apk\modern\debug\app-modern-debug.apk
adb -s ab8b3a49 shell "su -c killall com.android.systemui"
```
等 8~10s，`adb -s ab8b3a49 screencap` 看信号/电池/网速是否变整排渐变色；`logcat -d | grep SIC-PASS` 应有输出、hits 增长。
期望：图标上色、SIC-PASS 有日志、无 FATAL。通过后：清所有 SIC-* 日志 → 重新构建 → commit(不 push) → 汇报，回第 8 节。

## 17. 术语表
- 主测机/备机：`65DUBAJFWKWSVGXS`(PHP110/ColorOS16) / `ab8b3a49`(PHK110/ColorOS15)。
- legacy/modern：旧 Xposed API82 与 libxposed API102 两 flavor。
- Secure 键：`Settings.Secure` 配置，前缀 `coloros_clock_seconds_`。
- SIC-*：本任务临时调试日志前缀（Status Icon Color）。
- 整排渐变：右侧所有可见图标按屏幕 x 采同一条时间色渐变，每个显示对应位置纯色。

## 19. vc467 控制中心页回归 + jank 复测（2026-11-27）
- 控制中心页回归：备机 ab8b3a49 从右侧下拉，状态栏右侧图标整排渐变生效（静音/网速黄绿→WiFi/5G/电量紫），控制中心 tile 图标（蓝牙/手电筒/定位等）保持原色未被误伤；证据 D:\MyApp\_verification\_v467_control_center.png。
- jank 口径沿用历史脚本 D:\MyApp\_perf466_on.sh / _perf466_off.sh（gfxinfo reset → 右侧下拉 → 读 6 轮），新脚本 _perf467_on.sh / _perf467_off.sh，结果 _perf467_on.txt / _perf467_off.txt。
- 实测（ab8b3a49 / ColorOS15）：
  | 场景 | 6 轮 jank | 均值 | 99th percentile |
  |---|---|---|---|
  | vc467 上色开 | 5.95% ~ 8.33% | 7.05% | 73~97ms |
  | vc467 上色关（基线） | 2.45% ~ 3.91% | 2.92% | 24~57ms |
  | vc466 上色开（历史） | 2.40% ~ 3.98% | 3.34% | 21~77ms |
  | vc466 上色关（历史） | 1.47% ~ 2.63% | 1.89% | 17~25ms |
- 结论：vc467 上色净开销 4.13 个百分点（vc466 为 1.45）。vc466 的「上色开 2.4~4%」是假象——当时 NPE 让图标实际未上色（hits 恒 0），几乎零绘制开销；vc467 修好后功能真跑起来，开销才显现。所以「控制中心 jank 从 ~5% 降到 2.4~4%」这个历史结论需要更正：真实上色开销从未降到那个水平。
- 回答用户问「vc467 是否解决下拉控制中心卡顿」：否。vc467 修的是图标不上色的 NPE，不是卡顿优化；卡顿优化在 vc466。而且上色真生效后 jank 反而比空转期高（7% vs 3%），属于功能正常开销而非回退。
- 副作用与恢复：性能脚本 12 轮 killall SystemUI 触发 LSPosed 安全模式（通知「所有 Xposed 模块不可用，直到下次重启」）。按通知指引重启 ab8b3a49 退出安全模式，未改 LSPosed 配置；重启后模块恢复加载、开关 gradient=1/enabled=1、安全模式通知 0 条、上色肉眼可见；证据 _v467_after_reboot_notif.png。
- 后续可选（未做）：若要把上色净开销从 4 个百分点压回 ~1.5，需重新做绘制层性能优化（如缓存 shader/paint、减少离屏 getPixels、按 x 分段而非逐图标重建矩阵），属于新范围，需用户确认后再动。

## 20. vc468 绘制性能优化尝试 — 失败并完全回滚（2026-11-27）
- 用户要求把上色净开销从 4.13 个百分点压回 ~1.5，先出方案后实施。方案文档 docs/perf-optimization-plan-vc468.md。
- 实施了 P0（缓存渐变 shader/Paint + Canvas.translate）+ P2（drawMethodForTint 按 View 类缓存 Method），versionCode 升 468。
- 结果：图标整排上色失效，只剩时钟/网速（TextView 走 setText hook 不受影响）有色。jank 测出 on≈off 是假象——不是开销清零，是 on 状态根本没画上去。
- 客观定位（临时 SIC-HOOK / SIC-TINT 日志 + 像素采样）：
  - 纯 vc467（无优化）：SIC-HOOK 1435 / SIC-TINT 428（真正上色）。
  - vc468 P0+P2 / P2-only：SIC-HOOK 1317 / SIC-TINT 0（hook 进了，离屏 any=false 全部 return）。
  - 像素采样：vc467 状态栏有 #B0D0xx 黄绿与 #9080E0 紫；优化版只有 #D0D0E0 灰白。
- 根因：P0 的 setLocalMatrix 不能正确平移 ComposeShader（方向 21 MESH_QUADRANT，内部绝对坐标）；P2 按 View 类缓存 Method，跨 hook 点复用导致离屏渲染为空。两者都撤销。
- 最终状态：源码与 build.gradle.kts 完全回退到已提交 vc467（commit 873ed84），工作树干净；_dist 的 vc467 4 个包仍是有效产物。性能优化未交付，需重新设计（缓存方案不可按类跨 hook 点复用；特效方向不能 setLocalMatrix）。
- 副作用记录：多次 killall SystemUI 触发 LSPosed 安全模式，按通知指引重启设备退出，未改 LSPosed 配置。性能脚本后续应只切 Secure 不 killall。
- 回答用户「是否可能旧包本来就有问题只是没发现」：实测否定——旧包 vc467 在当前设备同一设置下 SIC-TINT 428、像素有渐变色，是好的；问题是新加的 P0/P2。

## 21. vc468 Paint 复用优化 — 成功交付（2026-11-27）
- 背景：第 20 节的 P0(shader 缓存)/P2(Method 按类缓存) 失败回滚后，改用安全方案：只复用 Paint 对象（ThreadLocal<Paint> ×3，fill/mask/solid），不改 shader 构建、不改 Method 解析、不改判空逻辑。
- 中途踩坑：曾把判空从全量 getPixels 改成 9 点采样，导致细长图标（信号柱等）漏判、个别图标不上色。已恢复全量 getPixels 判空，两机逐个图标肉眼核对全部上色。教训：稀疏采样判空会漏中空/细长图标，不能用。
- 客观验证（临时 SIC-TINT 日志，验证后已清除）：
  - 备机 ab8b3a49（ColorOS15）：SIC-TINT=354，通知栏 7 个图标（静音/网速/HD/WiFi/5G×2/电量）逐个肉眼核对全部渐变色。
  - 主测机 65DUBAJFWKWSVGXS（ColorOS16）：SIC-TINT=328，通知栏 6 个图标（静音/网速/HD/5G/信号/电量）逐个肉眼核对全部渐变色。
- jank 实测（同口径 gfxinfo reset+下拉×6，on/off 只切 Secure 不 killall）：on 均值 5.88%（4.81–6.60），off 均值 6.39%（5.14–7.48），净开销 -0.51 个百分点。注意：jank 同条件内部波动达 1.8 个百分点，-0.51 在噪声内，只能说「上色开销已降到测不出的水平」，不能精确宣称改善幅度。与 vc467 的 4.13 差值受基线漂移影响，不直接可比。
- 门禁：BUILD SUCCESSFUL（4 flavor + testLegacyDebugUnitTest）；62 单测 0 失败 0 错误；check_i18n OK（231 keys/198 referenced）。
- 出包：_dist/ClockSeconds-vc468-iconperf2-{test-api102,test-legacy,api102,legacy}.apk，versionCode=468，正式签名一致。
- 未做：git push/tag/Release（铁律需用户确认）；努比亚机型无设备未测。
- 最终状态：源码=Paint 复用优化版（无临时日志），本地 commit 待生成；两机装的是带临时 SIC-TINT 的 debug 版，正式包在 _dist 未装机（功能与 debug 一致，仅少诊断日志）。

## 18. 自检
- [x] 自包含 / 平台无关 / 用法B全绝对路径 / 完成有命令结果、待办有验收 / 6节可观察 / 9节写坏掉半成品 / 失败尝试·不做·未验证·术语都有 / 环境表无明文 / 4节能跑5节可核对 / 8-16KB / 单发可读 / 14.1已核对 / 免确认用户填 / 附录B已加
- [ ] 分两批填写（因用户要求"停下交接"一次性生成，未严格分批）
- [ ] 6.1 空跑表由接手者填（尚未空跑）

---

## 附录 A（同机换会话）
### A1. 为什么交接
- 会话已压缩 66 块、原始约 2270K tokens；本轮多次触发压缩、频繁需重讲背景。
- 交接前最后一句用户指令（原话）：「先停下来吧，没做完的停下来，交接下，我给新会话继续工作，@...项目交接单模板.md 按《项目交接单模板》生成交接单」

### A2. 中断点
- 正在做：修 vc467「状态栏右侧图标不上色」。
- 已改到：`...\hook\ClockSecondsModule.java` 的 `handleStatusIconDraw`(:7282、:7296-7297) 空指针修复**已落盘**（`D:\MyApp\_u467fix.py` 应用，断言两锚点唯一命中、输出 "OK both anchors replaced"）；build.gradle.kts versionCode=467。
- 已跑过：clean assembleModernDebug BUILD SUCCESSFUL（带 SIC 日志版）；装机 ab8b3a49 vc467(versionCode=467/lastUpdate 23:03:11)，该包是**修 null 之前**的，实测右侧图标仍白/灰（证据 `D:\MyApp\_verification\_v467now2_crop.png`）。根因确认=Integer null 拆箱 NPE。
- 下一步确切命令：见第 16 节。
- 半成品：有——工作树未提交改动（vc466+vc467+调试日志+null 修复），设备无更新构建。
- 后台：无关键任务；两台真机在线；Secure `coloros_clock_seconds_status_icon_gradient`=1；动画 scale 已于 2026-11-27 恢复 1/1/1（备机原为 0/0/0，主测机原为 1/1/1）。
- 老会话猜测（勿当事实）：vc467 null 修复"应"能让图标上色（未装机）；性能在 vc467 是否仍优化（未复测）。

### A3. 平台步骤（DSH）
- 新会话：cwd=`D:\MyApp\ClockSeconds`，`@` 本文件，说「接着做第 16 节，先做 6.1 空跑验证」。
- 老会话：确认本文件存盘 → 归档。

---

## 附录 B：交接变更记录
| 日期 | 交接人/会话 | 换了什么 | 本次改了什么 | 遗留/待办 | 下一任注意 |
|---|---|---|---|---|---|
| 2026-11-26 | 老会话→新会话(同机) | 同机换 DSH 会话 | 生成交接单；记录 vc467 null 修复已落盘未验证 | 构建+装机验 vc467(右侧图标上色)；清 SIC 日志；commit(不 push) | Integer 与 int 常量 == 会拆箱 NPE，包 try 里被静默吞；改模块后必 killall com.android.systemui |
| 2026-11-27 | 新会话(同机) | 接续 vc467 | 修 null 后构建装机验证通过；清 7 处 SIC-* 日志后重建成功；本地 commit 873ed84(不 push)；两机均装 vc467 | 已出 4 个正式包；manual push 未做（用户铁律需明确确认）；动画 scale 已恢复 1/1/1 | Integer==int NPE 已修勿回退；改模块必 killall SystemUI |
