# AGENTS.md

本文件是 ClockSeconds 项目给 AI 编码代理的项目级工作规则。它是项目内规则文件，不替代 README、CHANGELOG 或发布文档；项目规则以本文件为准，版本事实以 `app/build.gradle.kts` 为准。

## 1. 项目定位

ClockSeconds 是面向 ColorOS 15 / 16 的 Xposed / LSPosed SystemUI 模块。主要能力是状态栏时间显秒、六个数字逐位上色、整串渐变、通知栏时钟、长按毛玻璃浮窗、网络时间、自定义任务和桌面组件。

核心链路优先使用 AOSP 公开 API；OPPO / 一加 / 真我的私有类只作为可选增强，找不到时必须跳过，不得导致模块崩溃。

当前已发布版本：vc811 / 1.8.17。

## 2. 必读材料

接手项目前先读这些文件：

- `工程速查.md`：任务分流入口，先读它
- `README.md`：项目能力和用户侧说明
- `CHANGELOG.md`：版本演进
- `docs/specs/当前版本说明.md`：当前版本边界
- `docs/specs/项目铁律与判定约定.md`：项目判定规则
- `docs/specs/发布规范.md`：发布规则
- `docs/specs/出包规范-debug-release.md`：出包命名和交付规则

## 2.1 按任务读取规范

先读 `工程速查.md`，再按任务类型读取对应规范：

- 改状态栏图标、渐变、横屏 QS 标签：读 `docs/specs/防负优化-状态栏图标上色.md` 和 `docs/specs/状态栏图标兼容原则.md`
- 改桌面组件：读 `docs/specs/组件省电规范.md`
- 构建或出包：读 `docs/specs/出包规范-debug-release.md`
- 发版：读 `docs/specs/发布规范.md` 和 `docs/specs/当前版本说明.md`
- 判断“是否修好”：读 `docs/specs/项目铁律与判定约定.md`

未按任务读取对应规范时，不开始修改、构建或发布动作。

## 2.2 规范维护

每次任务完成前检查：

1. 本任务是否新增或改变了构建命令、发版规则、判定标准、目录规则、禁止事项。
2. 若有，先更新对应 `docs/specs` 规范文件。
3. 再更新 `工程速查.md` 的任务路由表。
4. 若影响全局入口，更新本文件。
5. 运行 `tools/check_specs.py`，失败则不得结束任务。
6. 在最终回复中说明本次是否更新了规范。

新建规范触发条件：

1. 同一类问题或规则第二次出现，且已有规范无法准确容纳。
2. 新规则会被多个任务复用，不是一次性修复细节。
3. 新规则会改变构建、发版、判定、目录、诊断或禁止事项，且没有对应规范文件。
4. 新规则需要长期回归验证，不能只靠一次性聊天记录保存。

不要新建规范的情况：一次性 bug 细节、临时诊断过程、个人习惯、只影响当前任务的临时命令、已有规范可以补充的内容。

新建规范前必须暂停并提示用户手动确认。AI 不得自行新建规范文件；只有用户明确确认后，才允许创建文件，并同步更新 `工程速查.md` 的任务路由表和本文件。

## 2.3 收尾与清理规则

默认不做逐任务清理记录。

所有临时文件、过程文件、无用备份统一放入 .tmp/ 或 .tmp-*/，由目录本身作为待清理清单。

清理执行只在以下情况触发：

1. 用户明确说“清理”“收尾”“删除这些文件”。
2. 定时任务只运行 repo_cleanup.sh --audit 或 --preview 生成清单；删除仍需用户确认。
3. 用户点名删除某个具体文件。

删除前必须列出完整清单，未经用户确认不得执行。

只有以下情况才需要在回复中说明文件变化：

- 本轮产生了正式成果文件。
- 本轮新增文件不在约定目录。
- 本轮执行了删除、移动、发布、tag、push 等动作。
- 发现疑似垃圾文件散落在指定目录之外。

## 2.4 项目目录组织规则

新项目统一按项目名称建立固定根目录，不按日期移动源码主体。

日期只用于过程产物、调试产物、备份和交付归档：

```text
.tmp/<YYYYMMDD>/              临时文件
.tmp/<YYYYMMDD>/debug/        调试日志和诊断产物
.tmp/<YYYYMMDD>/shots/        过程截图
.tmp/<YYYYMMDD>/backup/       临时备份
deliverables/<YYYYMMDD>/      正式交付物
dist/vc<versionCode>/         发布产物
```

源码、构建脚本、规范文档保持在固定路径，不因日期变化而移动。

## 2.5 临时验证文件规则

所有项目的临时验证文件统一放到 .tmp/<YYYYMMDD>/ 下。

临时验证文件包括但不限于：

- 截图
- 录屏
- 浏览器 trace / HAR / 性能 trace
- 测试日志
- 临时验证脚本
- 临时报告

日期使用实际执行日期，格式为 YYYYMMDD。

验证开始前必须先创建对应目录，并显式设置输出路径，禁止依赖工具默认输出目录。

源码、长期维护的测试代码、测试夹具、正式素材和交付构建仍留在项目中的固定位置，不因日期变化而移动。

判断文件能否清理时，不能只看 output、qa、test 等目录名，必须按文件角色判断：

- 一次性验证产物：可清理
- 源码、长期测试代码、测试夹具、正式素材、交付构建：不可清理
- git 已跟踪或被构建/测试配置引用的文件：不可按垃圾清理

## 3. 构建与工具链

工具链使用最新稳定版，不沿用旧模板版本号。当前本机基线：

- JDK Temurin 25.0.4.1
- Gradle 9.8.1
- Android Gradle Plugin 9.4.1
- Kotlin 2.4.21
- Compose BOM 2026.09.00
- compileSdk 35，buildToolsVersion 35.0.0，minSdk 29，targetSdk 35

构建命令：

```bash
./gradlew clean assembleRelease
```

四个构建变体都使用生产签名。构建前必须提供以下环境变量，不要写死密钥：

```bash
PYTHON_BIN=/path/to/python3
ANDROID_HOME=/path/to/android-sdk
RELEASE_KEYSTORE_FILE=/path/to/release.jks
RELEASE_STORE_PASSWORD=...
RELEASE_KEY_ALIAS=...
RELEASE_KEY_PASSWORD=...
```

变体规则：

- `legacy`：旧框架入口，包名 `io.github.kelebao.colorosclockseconds`
- `modern`：libxposed API 102，包名后缀 `.modern`，版本名后缀 `-api102`
- `release`：`ENABLE_DIAGNOSTICS=false`，禁止诊断日志和诊断入口
- `debug`：`ENABLE_DIAGNOSTICS=true`，版本名后缀 `-test.clockprobe`

## 4. 发版门禁

发版前必须运行四包门禁和 dist 校验：

```bash
PYTHON_BIN=/path/to/python3 \
ANDROID_HOME=/path/to/android-sdk \
RELEASE_KEYSTORE_FILE=/path/to/release.jks \
RELEASE_STORE_PASSWORD=... \
RELEASE_KEY_ALIAS=... \
RELEASE_KEY_PASSWORD=... \
tools/verify_four_packages.sh 811 1.8.17

python tools/verify_dist.py 811 1.8.17
```

dist 中必须恰好包含四个版本化 APK 和 `SHA256SUMS`：

```text
ClockSeconds-vc811-1.8.17-api102-test.clockprobe.apk
ClockSeconds-vc811-1.8.17-api102.apk
ClockSeconds-vc811-1.8.17-test.clockprobe.apk
ClockSeconds-vc811-1.8.17.apk
SHA256SUMS
```

主仓库 tag 格式：`v<versionName>`，例如 `v1.8.17`。  
模块仓库 Xposed-Modules-Repo tag 格式：`<versionCode>-<versionName>`，例如 `811-1.8.17`。

## 5. 发布纪律

以下动作必须先取得用户明确确认：

- 打 git tag
- 发 GitHub Release
- 更新 Xposed-Modules-Repo 模块仓库 Release
- git push
- force push、改 tag、改历史、删远端 Release

GitHub Release 只上传正式 APK 和 `SHA256SUMS`，不要上传更新文档、诊断文档、交接文档或过程截图。

禁止提交诊断产物、临时脚本、日志、截图、APK、签名材料。

## 6. 目录规则

目录约定：

```text
.tmp/                  临时文件总目录，忽略、可定期清理
.tmp/diagnose/         诊断日志、抓树、dump、中间 JSON
.tmp/shots/            过程截图、对比图、问题复现图
.tmp/release/          出包临时文件、临时 payload
.tmp-vc*/              某个版本的临时工作区
docs/specs/            当前有效规范
docs/i18n/             多语言 README
docs/screenshots/      只放 README/文档长期引用的正式截图
docs/diagnose/         本地诊断资料，不提交
docs/handoff/          AI 交接文档，只本地保留，不提交
deliverables/          交付用报告/证据，本地保留，不提交
dist/vc*/              当前发布产物和 SHA256SUMS，本地忽略
.secrets/              签名凭据，绝不提交
PROJECT-CARDS.md       DSH 项目卡本地状态，不提交
.oil-ui/               本地 UI 对比产物，不提交
```

临时文件统一放 `.tmp/` 或 `.tmp-*/`，不要散落在项目根目录。

过程截图不要放 `docs/screenshots/`；那里只放正式文档截图。过程截图放 `.tmp/shots/`。

## 7. 清理规则

项目收尾时可删除：

- `.tmp*/`
- `docs/diagnose/`
- `docs/handoff/`
- 旧 `dist/vc*/`，只保留当前版本
- `build/`、`app/build/`、`.gradle/`
- `__pycache__/`、`*.pyc`
- 一次性诊断脚本和过程截图

未经用户明确要求，不删除：

- `.git/`
- `.secrets/`
- `PROJECT-CARDS.md`
- `deliverables/`
- 当前 `dist/vc811/`
- 源码和构建骨架

不要使用无差别的 `git clean -fdX` 做定时清理，它会误删 `.secrets/`、`dist/`、`local.properties` 等本地重要文件。

## 8. 诊断规则

诊断代码必须留在 debug 侧，release 包不能出现诊断 marker。

运行诊断和读取诊断结果必须走代码、广播、内部命令或 logcat，不要让用户到屏幕上找按钮。

灵动岛、横屏控制中心、状态栏图标渐变等问题需要真机触发时，由用户手动操作；AI 只观察日志和状态。

禁止以“造测试环境”为理由写或删以下目录：

```text
/data/system
/data/system_de
/data/misc/gatekeeper
/data/misc/vold
```

## 9. 禁止事项

- 不做锁屏时间显秒适配；该功能已在 vc279 删除
- 不改锁屏相关逻辑
- 不在 release 包引入诊断入口或诊断日志
- 不提交 `build/`、`dist/`、`.tmp*/`、`.secrets/`、日志、截图、APK
- 不把 AI 交接文档提交到 GitHub
- 不上传更新文档到 Release 下载区
- 不擅自打 tag、发 Release、push、改历史
- 不写死签名密码
- 不用“参见某模板”的方式写交付文档，交付文档必须自包含

## 10. 输出与交付

回答使用中文，并保持专业结论 + 通俗总结。

需要用户在本机执行的命令时，直接给一条完整可复制的命令，不要拆成多步，不要要求用户猜路径。

交付 APK 文件名必须带 versionCode 与 versionName，禁止使用 `app-modern-debug.apk` 这类无版本号的通用名。

正式产物命名：

```text
ClockSeconds-vc<versionCode>-<versionName>-api102.apk
ClockSeconds-vc<versionCode>-<versionName>.apk
```

测试诊断产物命名：

```text
ClockSeconds-vc<versionCode>-<versionName>-api102-test.clockprobe.apk
ClockSeconds-vc<versionCode>-<versionName>-test.clockprobe.apk
```
