# 开发者文档 · 护眼时光

本文件面向**要修改、构建或深入了解实现**的人。

普通用户请回到 [README](README.md) —— 那里只讲怎么用。

---

## 技术栈与版本

| 项目 | 版本 |
|---|---|
| Kotlin | 2.4.20 |
| Android Gradle Plugin | 9.4.1 |
| Gradle | 9.7.1 |
| JDK | 17 |
| compileSdk / targetSdk / minSdk | 37.2 / 35 / 33 |
| Compose / Kotlin 运行时 | Foundation 1.13.0 / Kotlin 标准库 2.5.0（依赖解析结果；编译器仍为 2.4.20） |
| Miuix | 0.9.5-rc06 玻璃原型（导航转场 `miuix-navigation3-ui` 仍为 0.9.3） |

37.2 是候选版产物的编译要求。`miuix-blur-android` 仍要求 Android 13（API 33），本原型未改变最低支持版本或 `targetSdk`。

---

## 项目结构

```text
app/src/main/java/com/java/myapplication/
├── MainActivity.kt              单 Activity 入口（通知「开始休息」跳入、主题跟随）
├── EyeCareApplication.kt        进程入口（动态注册屏幕状态广播 + 首次同步屏幕状态）
├── data/                        设置 / 统计 / 计时状态 / 科普文案 / 应用信息 / 免责声明 / 引导状态
│   ├── SettingsStore.kt         设置项读写（含主题三档、悬浮底栏、底栏模糊）
│   ├── TimerStore.kt            计时状态机持久化（含 synchronous 同步落盘选项）
│   ├── OnboardingStore.kt       引导完成标记 + 引导期间暂停门闩
│   ├── ScreenTimeStore.kt       系统亮屏时长读取（统计口径来源）
│   └── ThemeMode.kt / ThemeBridge.kt   主题模式与系统栏联动
├── timer/                       状态机、闹钟调度、广播接收器
│   ├── EyeTimer.kt              核心状态机（风险最高的文件）
│   ├── SetupPause.kt            引导期间冻结/恢复的纯函数
│   ├── AlarmScheduler.kt        用眼 / 休息 / 超时闹钟
│   └── TimerTrace.kt            诊断日志（供「设置 → 诊断日志」导出）
├── notify/                      通知、提示音、振动、全屏休息悬浮窗服务
└── ui/
    ├── EyeCareApp.kt            主框架：三页 Pager + 悬浮底栏 + 引导接管
    ├── OnboardingScreen.kt      五步全屏引导（首次启动与设置入口共用）
    ├── OnboardingDialog.kt      免责声明只读弹窗
    ├── DiagnosticsPanel.kt      六项权限查询（引导与日志页共用数据层）
    ├── DiagnosticLogsPage.kt    诊断日志独立页面（设置入口）
    ├── design/                  Miuix 设计令牌、页面外壳、玻璃卡
    ├── pages/                   计时 / 记录 / 设置 / 休息 / 关于 / 参考与致谢
    └── theme/                   主题与动效词汇表
```

---

## 构建

需要 Android SDK 与 JDK 17：

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-arm64
export PATH="$JAVA_HOME/bin:$PATH"

./gradlew testDebugUnitTest --offline   # 单元测试（12 个文件，纯逻辑，无需真机）
./gradlew assembleDebug   --offline     # 打包 Debug APK
./gradlew assembleRelease --offline     # 打包 Release APK（已签名）

# 产物：
#   app/build/outputs/apk/debug/app-debug.apk
#   app/build/outputs/apk/release/app-release.apk
```

加 `--offline` 是因为依赖已在本地 Gradle 缓存里。缓存缺包时去掉它跑一次即可，不必改版本号。

**`gradle.properties` 里的两行配置不能删**：

- 关掉了 AAPT2 守护进程；
- `android.enableResourceOptimizations=false`

后者是为了避开 AGP 9 的资源优化——在 proot 环境下它会打出**缺少 `AndroidManifest` 的空 APK**（能编译、装不上，且不报错，极难排查）。

### 单元测试覆盖什么

当前共 **104 项**，分 12 个文件，全部是纯逻辑（不依赖真机、不 mock 系统服务）：

| 文件 | 覆盖内容 |
|---|---|
| `AppSettingsTimeTest` | 时间设置解析与格式化 |
| `DaySplitStatTest` | 跨天统计切分 |
| `DndWindowTest` | 免打扰时段判断 |
| `GenerationDedupTest` | 计时段序号去重（防统计翻倍） |
| `HourlyScreenSplitTest` | 分时数据切分 |
| `OverdueStatTest` | 超时统计口径 |
| `ReturnToAppTest` | 休息后返回原应用的目标记录 |
| `ScreenEdgeDispatchTest` | 亮/息屏事件分派 |
| `ScreenTruthTest` | 系统亮屏事实校验 |
| `SetupPauseTest` | **引导期间暂停与恢复**（首次未完成、旧用户重看、进程重建、原提醒关闭、已有休息） |
| `TickerCostTest` | 每秒 tick 的读写成本 |
| `WorkStatDedupTest` | 用眼统计去重 |

### 引导期间暂停计时（v2.10.0 新增）

这是一个跨文件的机制，改动时要知道它的约束：

- `OnboardingStore` 里存 `setup_pending` 门闩与 `paused_at` / `paused_screen_on`；
- `EyeTimer.guardSetupPause()` 是**中央守卫**，被 Application 启动、亮/息屏广播、闹钟投递、回前台自愈、`elapsedMs()` 等入口共用；
- 冻结只改 `workAccumMs` / `screenOnAt`，**不碰 `reminderEnabled`**——不能借用总开关，否则用户原本关闭的提醒会被打开；
- 解除门闩前必须先把冻结状态**同步落盘**（`TimerStore.save(..., synchronous = true)`），否则跨两个 prefs 文件会出现「补算引导时间」的窗口；
- 每秒 UI tick 只读 `isSetupPending()`，不执行守卫副作用，避免每秒撤销闹钟 / 停止前台服务。

---

## aarch64 主机的 AAPT2

在 aarch64（arm64）上构建时，AAPT2 需要额外处理，否则会在 `processDebugResources` 处失败，报错是：

```
AAPT2 aapt2-9.0.0-14304508-linux Daemon #0: Daemon startup failed
```

这个报错完全不指向真正原因，排查时容易误判成 Gradle 或资源问题。实际情况是：**AGP 9 的 aapt2 没有发布 `linux-aarch64` 分类器**——Maven 上只有无分类器、`-linux`、`-osx`、`-windows`，`-linux-aarch64` 是 404。所以 aarch64 主机上根本没有官方可用的 aapt2。

> 历史注记：`app/build.gradle.kts` 里曾有一条 `useTarget("...:aapt2:$version:linux-aarch64")` 的解析规则。由于该分类器不存在，它从未生效，只是让构建看起来"已经处理过"。现已删除。

有两条可用路径，按优先级：

**1. 内置 aarch64 aapt2（仓库维护者本机）**

`setup_android_env.sh` 会优先使用 `tools/aapt2/aapt2-arm64-v8a`，校验 SHA-256 后替换 SDK 与 Gradle 缓存里的 aapt2。

⚠️ **`tools/` 被 `.gitignore` 排除，从源码压缩包解出来的副本里没有这个文件。** 早期版本在这里直接 `fail` 中断整个环境搭建；现在会打印警告并降级到路径 2。

**2. qemu 兜底（任何人）**

用 qemu-user 跑 AGP 自带的 x86-64 aapt2，通过 AGP 官方的 `android.aapt2FromMavenOverride` 注入——**不改仓库、不改 Gradle 缓存**。

```bash
./setup_android_env.sh            # 自动检测并配置（aarch64 且无内置二进制时走这条路）
# 或手动配置：
#   ~/.gradle/gradle.properties
#   android.aapt2FromMavenOverride=$HOME/android-tools/bin/aapt2
```

需要 `qemu-user-static` 与 `libc6-amd64-cross`（脚本会自动装）。

两个容易踩的点：

- AGP 会校验该路径**以 `aapt2` 结尾**且可执行。所以包装脚本必须叫 `bin/aapt2`，叫 `aapt2-qemu` 会被拒绝（`Custom AAPT2 location does not point to an AAPT2 executable`）。
- 本机 `binfmt_misc` 若挂不上（proot 环境下常见，没有 `CAP_SYS_ADMIN`），就无法让内核直接执行 x86-64 二进制，因此必须显式用 `qemu-x86_64-static -L /usr/x86_64-linux-gnu` 包一层。

---

## 版本历史

| 版本 | versionCode | APK MD5 |
|---|---:|---|
| **v2.10.2** | 41 | `1a478a82570b61804b410597c9ce4b7b`（31,863,260 字节，release 已签名） |
| v2.10.1 | 40 | `477cfe7926054d55bce627e92d1898c0`（30,913,260 字节，release 已签名） |
| v2.10.0 | 39 | `90f506bd8f8cbb7b235db64a54cbb99f`（30,880,496 字节，release 已签名） |
| v2.9.0 | 37 | `d919bb01a86047c18c89e11fe8cbf397`（8,197,359 字节） |
| v2.7.1 | 36 | `6f561e3e7c2c379e77a815fd11fd2bbd` |
| v2.7.0 | 35 | `497dc33da4b378ba7f40b2aca3853d22` |
| v2.6.11 | 34 | `1a019c962f046fc9c01ac24abb54db95` |
| v2.4.3 | 33 | `8c9b1226b32e47826e4958e96d2e5596` |
| v2.4.2 | 32 | `9b70603091d9272f1e1df716a0b9ad17` |
| v2.4.1 | 31 | —（横轴乱码临时修复版，未单独归档） |
| v2.4.0 | 30 | `c937b2ec574a61d486440f15e1166780` |
| v2.3.15 | 29 | `4ab377a275c93b705e6fb634dc563bd7` |
| v2.3.14 | 28 | `01ab98d6879b622a89eba03059976713` |
| v2.3.13 | 27 | `fbd5f22bbfc9d99557414df718c56206` |
| v2.3.12 | 26 | `1e5c6ba3e48290c67d6842c78247bbe8` |
| v2.3.11 | 25 | `53a83e5e82eb3f87c0739f19a6540f9b` |
| v2.3.10 | 24 | `cb8c1f0bb17f1d8e9750a05f5fcdf4dd` |
| v2.3.9 | 23 | `2b3eb122cf6a2d0a9ee8f54f6eef16fe` |
| v2.3.8 | 22 | `df9117b4bf73902745abdb11369b2b34` |
| v2.3.7 | 21 | `161f056758210493244de8902048656c` |
| v2.3.6 | 20 | `1a6ba6cc728714c9541fcebbf61d1a6e` |
| v2.3.5 | 19 | `45eec9b41a21d6f9ef668d84ee142071` |
| v2.3.4 | 18 | `694b8639b6b9a171babd90a9f09efc20` |
| v2.3.3 | 17 | `1558f76f0e054f9339166b574e0abd53` |
| v2.3.2 | 16 | `6e5b65c7546b16db5421594ebed7dd5e` |
| v2.3.1 | 15 | `658b931601b5ccf9bb5a413c34f4a77a` |

> v2.4.1（versionCode 31）为报告页横轴乱码的过渡修复版，未单独归档 tag。

### 更新日志

| 版本 | 说明 |
|---|---|
| **v2.10.2** | Miuix 0.9.5-rc06 玻璃原型：四档底栏、二级页覆盖底栏、独立关于页与手动检查更新；护眼知识卡片改为整卡切换，并精简无引用代码与调试工具依赖 |
| v2.10.1 | README 补充开发初衷：以作者自身的 20-20-20 使用困扰为起点，说明项目定位 |
| v2.10.0 | 整套界面重做：引入 Miuix 组件库（Apache-2.0），主题、脚手架、列表行、对话框、底部导航全部换用；设置页改「首页入口 → 分类二级页」；新增主题三档 / 悬浮底栏 / 底栏模糊开关；应用与通知图标换成白底蓝色「眼睛＋时钟」；minSdk 24→33；**首次引导与可靠性自检合并为五步全屏页**（含引导期间暂停计时），诊断日志拆为设置独立入口 |
| v2.9.0 | 新增「休息结束后回到原应用」（含四次路径证伪与一次状态机返工）；主按钮降权、轮播圆点窗口化、卡片描边对比度 0.18→0.30、未授权空态重做；v2.7.2–v2.8.9 的改动全部累积在本版 |
| v2.7.1 | 统计改用**系统亮屏时长**，不再自己记账（原先越用越虚高，息屏时间会被算进用眼）；修复息屏后亮屏不重置计时（含跨天）、次日首次亮屏误弹超时；分钟设置改滚轮（停稳高亮中间格，确定才写入），每日目标改双栏；报告页图表拆分为亮屏/休息两张、休息改按时长统计、日视图改数字展示；长数字不再折行 |
| v2.7.0 | 统计改用系统亮屏时长（同 v2.7.1，本版未单独发布安装包） |
| v2.6.11 | 修复用眼时长记不实（忽多忽少）；修复切换页面掉帧卡顿，尤其刚打开应用后第一次切换；页面与卡片切换更跟手、落位更干脆 |
| v2.4.3 | 修复息屏后再亮屏误弹超时提醒：息屏 ≥1 分钟即结算并清零用眼计时，亮屏从 0 安静起算；超时提醒只在亮屏持续未休息时才弹 |
| v2.4.2 | 修复 Android 15/16 上到点自动全屏失效（改悬浮窗 + 前台服务）；修复报告页 30 天档横轴乱码；开关加二次确认；后台全屏休息页补上圆环进度条 |
| v2.4.1 | 报告页 30 天档横轴乱码的过渡修复版（versionCode 31，未单独归档 tag） |
| v2.4.0 | 新增超时二次提醒（超时继续计入统计，每 N 分钟重复提醒）；科普页改主页卡片轮播；补过渡动效 |
| v2.3.15 | 设置页即时生效 + 卡片流（取消「修改设置」弹窗）；底部导航与顶栏 emoji 换矢量图标；休息结束提示音音源改下拉选择 |
| v2.3.14 | 仓库地址随 GitHub 用户名迁移更新（`HuaHai-141225` → `HuaHai-114514`） |
| v2.3.13 | 新增免责声明、应用内标注仓库地址、首次启动引导（免责 + 可靠性设置两步） |
| v2.3.12 | 休息结束提示音改为可选音源（系统通知铃声 / 5 个内置音效），默认跟随系统 |
| v2.3.11 | 提示音改为内置单脉冲音，根治「响两声」；播放器换 `MediaPlayer`；设置页加「试听」 |
| v2.3.10 | 发声权收回应用（通知永久静默）；振动改用「通知」用途（此前被系统忽略） |
| v2.3.9 | 曾改由通知渠道发声，部分 ROM 无效，v2.3.10 已废弃 |
| v2.3.8 | 提示音换系统通知铃声 + 短振动，移除时长选项 |
| v2.3.7 | 提示音限时播放，防闹钟铃声过长 |
| v2.3.6 | 修复通知正文写死分钟数、Android 14+ 全屏提醒失效；新增可靠性自检页与提示音 |

<details>
<summary>v2.10.0 引导改造细节</summary>

- **五步全屏页**（`ui/OnboardingScreen.kt`）：欢迎 → 免责声明 → 提醒权限（通知 / 精确闹钟 / 全屏通知 / 悬浮窗）→ 后台运行（电池优化 / 自启动）→ 完成。版式、固定底部操作区与 Pager 默认弹簧参考 HyperIsland（MIT）。
- **首次与设置共用同一实现**：首次启动自动进入，设置里「提醒设置引导」可随时重进；从设置重进时可点右上角关闭。
- **不硬卡权限**：四项提醒权限未就绪时给出说明，允许「仍要继续」；自启动无公开查询接口，永远标为「需手动确认」，既不当作通过也不当作拒绝。
- **从系统设置返回自动刷新**：监听 `ON_RESUME` 重新查询，不依赖用户手动点「重新检测」。
- **禁止手势翻页**：只能点底部按钮，避免滑过免责声明确认。
- **返回键 = 上一步**，第一步再按才退出（首次退出即关闭应用，且保持暂停）。
- **诊断日志**（`ui/DiagnosticLogsPage.kt`）：从自检面板迁出为设置独立入口，保留分享与二次确认清空。

</details>

<details>
<summary>v2.3.13 详情</summary>

- **免责声明**（`data/Disclaimer.kt`）：首次启动强制展示，外部点击 / 返回键无法绕过；设置页「关于」可随时回看。
- **仓库标注**（`data/AppInfo.kt`）：集中管理地址与版本号；设置页「关于」展示版本号、可点击仓库短地址、「打开仓库」「免责声明」按钮。
- **首次引导**（当时为 `ui/OnboardingDialog.kt`，v2.10.0 已被五步全屏页取代）：两步式。第 2 步复用自检面板的检查项（通知权限 / 精确闹钟 / 全屏通知 / 悬浮窗 / 电池优化 / 自启动），可「稍后设置」跳过；完成标记存于独立的 `eye_care_onboarding`。
- 为复用，`DiagnosticsPanel.kt` 的 `DiagItem` / `DiagRow` / `collectDiagnostics` 改为 `internal`。

</details>

> 更早版本只保留上表这一行摘要，不再展开。

---

## 通知文案与 emoji

通知横幅的标题与按钮**不使用 emoji**（v2.10.0 移除）。原因：通知图标已用自绘的单色矢量，标题里再挂彩色 emoji 会与图标观感冲突，且不同 ROM 的 emoji 字体渲染不一致。

科普文案（`data/EyeTips.kt`）里的 emoji 属于内容本身（每条知识配一个图标），不在此列；界面功能标记一律用矢量图标。

---

## 仓库历史

本仓库是 **2026-10-25 重建**的，源码由作者本机的完整快照重新提交，**不包含旧的提交历史**。

- **原仓库**：`HuaHai-114514/eyecare` —— 因作者设备重置后丢失 2FA 与密码，已无法访问，**不再维护**
- **现仓库**：`onlyKeoo/Eyecare` —— 当前唯一维护中的仓库

两者代码同源。原仓库的历史记录（commit、issue、star）无法迁移；
如需追溯旧版本的改动细节，请看 git 提交历史——每次改动都有独立 commit，
说明里写了改了什么、为什么改。
