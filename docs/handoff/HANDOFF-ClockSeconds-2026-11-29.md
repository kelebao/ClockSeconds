# 项目交接单 — ClockSeconds（已迁移至新根 D:\AI-Agant\ClockSeconds）

依据《项目交接单模板 v2》生成，用法 A（换根/换机/换平台通用）。自包含：正文路径全部相对 `<项目根>`，仅第 2 节一处绝对路径；纯 Markdown、零依赖、零插件。位于 `docs/handoff/HANDOFF-ClockSeconds-2026-11-29.md`，随项目文件夹整份拷走。

## 0. 怎么用
交给 AI（上传/粘贴/引用均可），开场指令：
> 请先完整读完这份《项目交接单》再开始工作。以文档内容为准；不要假设我已安装任何插件、技能或工具；凡是文档没写清楚的环境或路径，先问我再动手。读完先复述「第 2 节」和「第 16 节」，并列出你认为缺失或矛盾的地方，等我指令。

## 1. 项目名片
- 项目名称：ClockSeconds —— ColorOS 状态栏时钟显秒 + 状态栏图标渐变上色的 Xposed 模块（另有天气/时钟桌面组件）。
- 给谁用：ColorOS 15/16（一加/OPPO）真机用户，经 LSPosed 加载。
- 当前阶段/版本/commit：vc478（1.3.17-batteryvc472），main HEAD `1734127`，工作区干净。
- 交接日期/文件名：2026-11-29 / HANDOFF-ClockSeconds-2026-11-29.md
- 交接原因：同机项目根迁移（用户指示）：D:\MyApp\ClockSeconds → **D:\AI-Agant\ClockSeconds**；工具链/签名/远端不变。
- 负责人：用户 kelebao（github.com/kelebao/ClockSeconds）。

## 2. 项目根与路径约定
- `<项目根>` 实际路径：**D:\AI-Agant\ClockSeconds**（全文唯一绝对路径）。

| 相对路径 | 是什么 |
|---|---|
| app/src/main/java/.../hook/ClockSecondsModule.java | 9,570 行核心 hook：拼秒、图标收集/上色/渐变、SIC-* 诊断埋点 |
| app/src/main/java/.../settings/ModuleSettingsActivity.java | 8,670 行设置页 +「运行诊断/下载诊断结果」（AdvancedSettingsActivity 3,111 行） |
| ClockSecondsConfig.java / GradientShaderFactory.java | Secure 键常量与颜色适配 1,369 行 / 渐变着色器 |
| widget/DesktopClockWidgetProvider.java、WeatherClockWidgetProvider.java | 桌面组件 RemoteViews（单帧>1MB 会被 Launcher 丢弃=空白组件头号嫌疑） |
| app/src/legacy/ 、app/src/modern/ | 双 flavor：老 Xposed API 82 / libxposed API 102（modern 包名加 .modern） |
| app/src/main/res/values*/ | 22 语言 strings.xml（240 键）+ values-night |
| app/src/test/ | 9 文件 296 用例 |
| tools/ | check_i18n.py（i18n 门禁）等 36 个脚本 |
| docs/ | 出包规范-debug-release.md（自包含铁律）、状态栏图标上色-问题定位手册、防负优化、天气组件空白-检测手册/用户测试步骤、README_*.md×20、handoff\ |
| .secrets/ | 签名密钥 p12 + keystore.properties（storeFile 为**相对路径**，换根无需改；密码明文在内，勿外传） |
| deliverables/ 553MB、反馈日志/（空）、docs\lspd_cfg.db、docs\*.log | 本地存档/调试遗留，gitignored，勿入库勿外传 |
| .github/workflows/ | ci.yml（push 触发）、release.yml（tag v* 触发） |

- 未随迁（留在旧根）：D:\MyApp\_dist\（289MB 历史 APK 归档）、旧根整目录（迁移前快照）、历史反馈日志包。
- 可随时删：app\build\、build\、.gradle\、.kotlin\、tools\__pycache__\（迁移时已清空重建过）。

## 3. 环境差异表（同机换根，迁移当日实测）

| 项 | 实测值 | 验证方式 |
|---|---|---|
| OS | Windows 11 x64 | — |
| JDK | 21（JBR 21.0.11；CI 用 temurin 21；AGP 需 17+） | java -version |
| Gradle | 9.8.1（wrapper 固定 distributionUrl） | gradlew --version |
| Android | AGP 8.9.2；SDK D:\Android\Sdk（local.properties 写死，换机必改）；compileSdk 35 / minSdk 29；build-tools 35.0.0；adb 在 platform-tools | aapt2、adb version |
| Python | **PATH 的 python/python3 是 Store 空壳，不能用**；用 C:\Users\HSG\.dsh\dsh-runtimes\dsh-primary-runtime\dependencies\python\python.exe | 跑 check_i18n.py |
| 网络 | GitHub 直连时通时断；备用代理 127.0.0.1:7890 | curl -x |
| 凭证 | 签名=.secrets\；GitHub token=Windows 凭据管理器（不写明文） | — |
| 真机 | PHK110（ColorOS 15，主测机）常连；PHP110（ColorOS 16）不常连 | adb devices |

## 4. 从零跑起来（Git Bash，先 cd /d/AI-Agant/ClockSeconds）
1. 取代码：整份拷贝（自带 .secrets/deliverables）或 `git clone https://github.com/kelebao/ClockSeconds.git`（clone 版无 .secrets，签名需向用户索取）。
2. local.properties 写 `sdk.dir=D:\\Android\\Sdk`（按实际改）。
3. 注入签名环境变量（每次构建必做）：
```bash
export RELEASE_KEYSTORE_FILE='D:\AI-Agant\ClockSeconds\.secrets\coloros-clock-release.p12'
export RELEASE_STORE_PASSWORD=$(sed -n 's/^storePassword=//p' .secrets/keystore.properties)
export RELEASE_KEY_ALIAS=$(sed -n 's/^keyAlias=//p' .secrets/keystore.properties)
export RELEASE_KEY_PASSWORD=$(sed -n 's/^keyPassword=//p' .secrets/keystore.properties)
```
4. 构建：`MSYS2_ARG_CONV_EXCL='*' cmd.exe /c "gradlew.bat :app:assembleDebug :app:assembleRelease --console=plain"` → `BUILD SUCCESSFUL` + 4 个 APK（app\build\outputs\apk\{modern,legacy}\{debug,release}\）。实测：清缓存后 31s / 171 tasks。
5. 单测：命令尾加 ` test` → 296 tests / 0 failures（实测）。
6. 冒烟（30 秒）：
```bash
"C:/Users/HSG/.dsh/dsh-runtimes/dsh-primary-runtime/dependencies/python/python.exe" tools/check_i18n.py
```
→ `i18n consistency OK`（240 键 × 22 语言）。

## 5. 验证与门禁
- 完整验证 = 4.3 + 4.4 + 4.5 + 4.6 一次跑完。
- 出包核验（规范见 docs/出包规范-debug-release.md，自包含）：aapt2 badging——debug versionName 必带 `-test.clockprobe`、release 不带，同 vc478；apksigner——四包签名 SHA-256 必须= `2850e82a5c4e001eb19e1d4d340bfaca049ebea1abc4f1940c02c8065137b82e`。debug≈1.1MB / release≈0.7MB：R8 裁掉诊断属正常（vc425 曾误把 release 当"测试包"交付，勿重蹈）。
- 已知 FAIL：无，门禁全绿。
- 不能绕过：①check_i18n.py；②四包同版本同签名；③诊断只进 debug（ENABLE_DIAGNOSTICS）；④签名密钥不换（换了=老用户永远无法覆盖安装）。

## 6. 验收定义
最小可用（全满足才算接上）：①新根 git 干净、HEAD=1734127、tracked=213；②冒烟 OK；③四 APK+296/0；④签名一致；⑤versionName 口径对。
不算跑通的假象：没注入 RELEASE_* 就跑 assembleRelease（必失败）；用了 Store 空壳 python（"Python was not found"）；构建成功但没跑单测。

### 6.1 空跑验证（迁移当日生成者已实测；换新环境必须重跑）
| 检查项 | 文档说 | 实际（2026-11-29 新根） | 一致？ |
|---|---|---|---|
| 冒烟 | consistency OK / 0 | OK，240 键，EXIT=0 | 是 |
| 四 APK+全测 | SUCCESSFUL；296/0 | SUCCESSFUL 31s；296/0/0/0 | 是 |
| 签名 | 2850e82a…7b82e | 一致（apksigner 实测） | 是 |
| versionName | debug 带 -test.clockprobe，release 不带 | modern-debug=…-api102-test.clockprobe；legacy-release=1.3.17-batteryvc472 | 是 |
| 环境 | JDK21/Gradle9.8.1/AGP8.9.2 | 一致 | 是 |
全部「是」→ 迁移已通过空跑验证。

## 7. 架构与数据流
LSPosed（legacy 或 modern 入口）→ 注入 SystemUI → ClockSecondsModule 接管状态栏时钟与图标行（按行容器几何收集，不按图标名白名单；电池位图做像素级处理）。配置存 Settings.Secure（键在 ClockSecondsConfig），设置页两个 Activity 读写；广播 RUN_DIAGNOSTIC 触发诊断回填设置页，可导出到真机 Download/ClockSeconds/*.txt；桌面组件每帧渲染位图经 RemoteViews 提交。无网络依赖；无数据库。读代码从 ClockSecondsModule 的 SIC-* 入口开始；读口径先读 docs/ 出包规范与防负优化两篇。

## 8. 当前状态
- ✅ vc478 交付 → 1734127 已推送 GitHub → 296/0、四包同签、i18n OK、PHK110 实机加载 478。
- ✅ G18–G22 电池修复链（下拉变红/双栏/开关刷新）→ 200204c/42727ff/8964626/26c4ea2 → 用户确认«已经可以了»。
- ✅ 天气组件空白检测并入既有「运行诊断」→ 1f7c75b → 用户只手机即可（docs/天气组件空白-用户测试步骤.md）。
- ✅ 迁移完成 → robocopy 全量 7643 文件两侧一致、HEAD 一致 → 新根清缓存从零构建全绿（6.1）。
- ⏳ 等用户回传空白组件诊断 txt，按 VERDICT=W1/W2/W3/W4 定位（模型见 docs/天气组件空白-检测手册.md）。
- ⏳ tag / GitHub Release / Xposed-Modules-Repo 更新：逐次等用户确认（铁律）。
- ⚠️ PHP110 双机回归未跑（设备未连）；改上色规则必须跨 ColorOS15/16 回归。
- ❌ 已排除：锁屏显秒（vc279 已删，勿复做）；G17 临时方案（用户放弃）。

## 9. 已知坏掉 / 半成品 / 不能碰
- docs\lspd_cfg.db、docs\*.log：调试遗留，勿读勿改勿入库。
- 旧交接单三份（根目录 2026-10-26、docs\handoff\ 2026-11-12 / 2026-11-26）：含旧根绝对路径与过时口径，仅历史，一切以本文件为准。
- deliverables\ 探针 APK 全是旧版本，勿安装勿当基线；反馈日志\ 已空。
- 无不可编译文件。

## 10. 明确不做
锁屏显秒不复做；不发版不 tag 未经确认；不动旧根 D:\MyApp\ClockSeconds（回滚参照）；不往 release 塞诊断；不做多插件协同工作流（交付物保持整文件夹零安装）。

## 11. 决策与理由
双 flavor 并存（老框架与 API102 设备都有）；诊断只进 debug（真机排障需要、正式包必须瘦+无抓 bug 面板）；debug 也用正式签名（否则覆盖不了已装正式包）；versionCode 连续递增（dumpsys 一眼核对）；配置走 Settings.Secure（hook 进程在 SystemUI，跨进程最稳）；判定禁截图（动画/主题会骗人，用户铁律）。

## 12. 踩坑与铁律（触发→后果→规避）
1. 截图判定 → 误诊 → 只认内部证据：SIC-*/SIC-WIDGET-* 日志、像素统计、drawHits、View 树。
2. 沙箱 PATH 的 git 是 schannel-only、push 挂死 → 用 `/c/Program Files/Git/cmd/git.exe` + `-c http.sslBackend=openssl`，token 经 git-credential-wincred.exe 内联进 URL。
3. 不注入 RELEASE_* → assembleRelease 直接失败 → 每次按 4.3 注入。
4. 装包报 INSTALL_FAILED_UPDATE_INCOMPATIBLE → debug 也必须用同一正式签名。
5. PATH python 是 Store 空壳 → 用第 3 节 DSH 自带 python 全路径。
6. ColorOS 左拉=通知栏、右拉=控制中心 → 验状态栏上色必须拉通知栏页。
7. 加文案只改一语言 → check_i18n 红 → 22 文件全同步（240 键）。
8. 万行大文件（Module 9,570 行）批量改 → 先备份，改完必须构建+单测才算完（曾发生 17,809→12,980 行截断事故）。
9. uiautomator dump 在设置页报 idle 失败 → E2E 点击路径用人工+日志佐证。

## 13. 回滚与恢复
代码：`git reset --hard 1734127` 或 revert；删 app\build 重建。项目级：旧根 D:\MyApp\ClockSeconds 是迁移前同 HEAD 完整快照，可整份拷回；另有 D:\AI-Agant\MyApp-migrate-2026-11-28.zip（2026-11-28，早于最近 3 commit）。不可逆（先确认）：删 .secrets（=已装用户永远无法升级）、删旧根、force push、发版。备份：.secrets 无 git 备份，建议用户私有另存。

## 14. 安全红线与敏感操作
凭证只写位置：签名=.secrets\，GitHub token=Windows 凭据管理器。设备侧绝不能写删：/data/system、/data/system_de、/data/misc/gatekeeper、/data/misc/vold（曾发生锁屏数据库事故）；锁屏测试只观察、用户手操。不许外发：.secrets 内容、gho_ token、反馈日志隐私。不许入库（.gitignore 已覆盖）：.secrets\、deliverables\、local.properties、*.apk、docs\*.log。

### 14.1 敏感操作 = 必须逐次人工确认
问法固定：「我准备执行 `<确切命令>`，作用是 `<一句话>`，是否同意？」拒绝或沉默即停，不绕过。
①读取/使用 git 凭证；②git push / 发 tag / 发 Release / 更新 Xposed-Modules-Repo；③force push/改历史/删分支；④删数据/删旧根/覆盖配置；⑤改门禁/跳过校验；⑥把内容发到外部服务。
预先一次性授权（用户既定实践，可随时撤回）：只读 git 操作；本地 commit；本地构建/测试/门禁；不删源的复制。

## 15. 给接手 AI 的约定
先读文档再动手，没写清先问；不装插件/全局工具，不动无关文件；改动前说改哪几个文件，改完给「改了什么→跑了什么→实测结果」三件套；文档与代码冲突以代码为准并报告；空跑（6.1）没过不改代码；判定只用内部证据。

## 16. 第一步做什么
```bash
cd /d/AI-Agant/ClockSeconds && git status --porcelain && git log -1 --oneline
"C:/Users/HSG/.dsh/dsh-runtimes/dsh-primary-runtime/dependencies/python/python.exe" tools/check_i18n.py
```
期望：status 空；`1734127 docs(widget): fix contradictory test steps`；`i18n consistency OK`。汇报后按用户当次任务继续；涉及 push/发版先看 14.1。

## 17. 术语表
vc478=versionCode；-test.clockprobe=debug 包后缀；modern/legacy=libxposed API102 / 老 Xposed API82 两种 flavor；SIC-*（GATE/PIX/ROW/TOG/REPAINT…）=状态栏上色内部日志标签（logcat 过滤 ColorOSClockSeconds）；SIC-WIDGET-*=组件渲染日志；W0–W4=空白组件五层模型（未注册→未回调→渲染异常→帧超1MB→Launcher 问题）；VERDICT=W1/W2/W3/W4=诊断 JSON weatherWidgetCheck 的判定；四包=modern/legacy×debug/release；RUN_DIAGNOSTIC=设置页诊断广播 action；_dist=旧根历史 APK 归档。

## 18. 自检
- [x] 自包含、无外部引用、附件在项目内
- [x] 无平台专属语法/插件依赖
- [x] 用法 A：绝对路径仅第 2 节一处
- [x] 已完成项带 commit+实测数字；待办带验收标准
- [x] 第 6 节可观察结果（6.1 用迁移实测填写）
- [x] 第 9/10/11/17 节已写；第 3 节可照做、凭证无明文
- [x] 第 4 节当日实测跑通；第 5 节标准可核对
- [x] 体积 8–16KB（生成时核对）
- [x] 14.1 按本项目补行；免确认范围=用户既定实践未扩大
- [x] 附录 B 已追加；附录 A 不适用（用法 A）
- [ ] 分两批填写每批等确认：本次为无人值守迁移，用户一次性指示；合并为对最终交付的 review
6.1 表生成者已按迁移实测填写；换新环境接手者必须重跑。

## 附录 B：交接变更记录
| 日期 | 交接人/会话 | 换了什么 | 本次改了什么 | 遗留/待办 | 下一任注意 |
|---|---|---|---|---|---|
| 2026-11-29 | DSH lead（vc478 交付后） | 同机换根 D:\MyApp\ClockSeconds → D:\AI-Agant\ClockSeconds（robocopy 全量含 .git/.secrets/deliverables；旧根保留） | 项目迁移；新根清缓存从零构建+门禁全绿（6.1）；本交接单（本地 commit，未 push） | 用户侧空白组件诊断回传；tag/Release 逐次确认；本单 push 待确认 | python 用 DSH 自带；push 用系统 Git+openssl+wincred；判定只认内部证据 |
