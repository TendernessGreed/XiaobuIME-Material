# 小布输入法通透材质 · AI 开发指南

本指南适用于 [XiaobuIME-Material](https://github.com/TendernessGreed/XiaobuIME-Material)。从工作目录副本阅读时，请先进入含有 `build.gradle` 和 `build.py` 的仓库根目录。版本信息以当前检出的代码为准。

## 1. 开始工作

1. 阅读 [README](README.md)、[贡献指南](CONTRIBUTING.md) 和 [更新记录](CHANGELOG.md)。运行 `git status -sb` 和 `git diff`，确认分支与已有修改，不覆盖他人工作。
2. 明确任务属于界面预览、源码修改、编译、实机调试还是发布。用户只要求预览或分析时，不安装、不发布，也不提前改动正式实现。
3. 先定位相关代码及测试。文档与实现不一致时，核实实际行为并说明差异。不要把假设写成已验证的结论。

## 2. 项目概述与技术栈

本项目是非官方 LSPosed 模块。设置应用管理配置和诊断，Hook 在小布输入法进程内执行，利用 ColorOS 原生材质渲染键盘。设置页面无需常驻。

| 项目 | 当前配置 |
| --- | --- |
| 版本基线 | V2.0，versionCode 为 2612210 |
| 模块包名 | `com.xiaobuIME.material`，注意大小写 |
| 宿主与静态作用域 | 仅 `com.oplus.keyboard` |
| Android | minSdk 34、targetSdk 35、compileSdk 37.1，仅 arm64-v8a |
| 构建 | Gradle Wrapper 9.4.1、Android Gradle Plugin 9.2.1、Java 源码级别 17 |
| 界面 | Kotlin 2.4.20、Jetpack Compose、COUI-Kit 17.0.1 |
| Hook | Java、libxposed API 102.0.0（compileOnly）、Rust DEX 定位器与材质策略 |

## 3. 目录与关键模块

这是单模块工程，源码直接位于 `src/main/`。Java 和 Kotlin 包路径均为 `com/xiaobuIME/material/`。

| 路径或文件 | 职责 |
| --- | --- |
| `build.gradle`、`build.py` | Android 配置、版本、构建、独立 JVM 测试、可选签名与成品校验 |
| `src/main/AndroidManifest.xml`、`src/main/res/` | 权限、入口、桌面别名、日志分享范围、文案、图标和亮暗资源 |
| `src/main/resources/META-INF/xposed/` | `java_init.list` 指定入口，`module.prop` 声明框架配置，`scope.list` 限定宿主 |
| Java · `GlassModule.java` | 安装 Hook，处理输入会话、应用准入、材质参数、圆角、状态查询与宿主重启 |
| `native/` | Rust DEX 定位器、材质准入、圆角、颜色计算和 JNI 桥接 |
| Java · `MaterialFinder.java`、`MaterialConditions.java` | 前者读取 APK 并调用 Rust 定位器，后者读取宿主的 SDK、材质、主题与夜间模式状态 |
| Java · `Policy.java`、`CornerSettings.java` | 纯策略、默认值、设置键名、配置同步及宿主日志接收 |
| Java · `Diagnostics.java`、`LogStore.java`、`LspImport.java` | 诊断采集、本地日志管理及导入处理辅助代码。当前界面没有 LSPosed 日志导入入口 |
| Kotlin · `StatusActivity.kt`、`DiagnosticReport.kt` | 首页、样式页、状态轮询、输入测试、设置交互、诊断报告及导出 |
| `test/`、`.github/workflows/build.yml` | JVM 测试、APK 检查、兼容性样本和 CI |
| `docs/images/`、`NOTICE`、`licenses/` | README 截图、素材和第三方许可声明 |

## 4. 环境与构建

按 CI 配置使用 JDK 21、Python 3.11、Android SDK Platform 37.1 和 Build Tools 36.0.0。设置 `JAVA_HOME` 与 `ANDROID_HOME` 指向各自根目录。另需 Android NDK r28c、Rust stable、Cargo 和桌面 C 链接器。首次构建需联网。实机操作另需 Platform Tools、已授权的 ADB 连接及支持相应 API 的 LSPosed 环境。

以下命令从仓库根目录执行。使用项目 Wrapper，无需全局 Gradle。可先激活独立 Python 虚拟环境。

```sh
rustup target add aarch64-linux-android
python -m pip install -r test/requirements.txt
python build.py
python test/verify.py
python test/compat.py
```

- `python build.py` 调用 `assembleRelease` 并执行 `PolicyTest` 和 `LogTest`。未签名包位于 `build/outputs/apk/release/XiaobuIME-Material-release-unsigned.apk`，不能直接安装。
- 仅编译时可运行 Windows 的 `.\gradlew.bat assembleRelease` 或 Linux 的 `./gradlew assembleRelease`，该命令不包含上述独立测试。
- 需要签名时，将自己的 `material.p12` 和 `store.pass` 存在仓库外，设置 `XIAOBU_KEY_DIR` 指向该目录，再运行 `python build.py --sign`。脚本验证签名、对齐、架构、作用域和入口，输出至 `build/`。正式密钥由维护者保管。

## 5. 测试与实机运行

### 自动化测试

- 改动准入、默认值或圆角时补充 `test/PolicyTest.java`。日志逻辑对应 `test/LogTest.java`。
- `test/verify.py` 检查已构建的未签名包，包括清单、版本、作用域、资源和 DEX。修改文案或版本时同步更新对应断言，保留检查意图。
- `test/compat.py` 使用 `FinderTest.java` 和临时 DEX 检查定位器的匹配、拒绝与歧义处理。常规测试无需第三方 APK。
- 可选宿主核验使用本地 `1.9.25.17-mkt` 样本。将以下路径替换为实际路径，样本专用断言不能直接代表其他版本。

```sh
python test/verify.py "/path/to/keyboard.apk"
python test/compat.py "/path/to/keyboard.apk"
```

### 实机回归

仅在用户授权的测试设备上执行。先确认目标设备与签名。签名不一致时不要擅自卸载已有应用。以下为 V2.0 示例，多台设备时用 `adb -s <设备序列号>` 指定设备。

```sh
adb devices
adb install -r build/XiaobuIME-Material-v2.0-arm64-v8a.apk
adb shell am start -n com.xiaobuIME.material/.StatusActivity
```

1. 将小布输入法设为默认输入法，在 LSPosed 启用模块，仅勾选小布输入法。首次启用后保存未提交文字，再在系统应用信息页强行停止一次小布输入法并重新调出。升级后也需重启宿主。
2. 检查首页连接状态、两页输入框、滑动切页、键盘展开时的滑杆与重置、亮暗模式及桌面图标切换。
（3）对照第三方与系统应用，测试搜索、多行编辑、聊天及未知场景。分别验证全局通透材质开关、智能圆角和自定义样式的全局覆盖。记录系统、宿主版本、开关组合与实际画面。
4. 复现异常时开启「调试 → 记录日志」，在自动关闭前导出 `.log`。验证关闭记录后无法导出、仍可清空。分享前检查隐私。

「模块运行中」只说明宿主已接入。分别核查原始判断、干预结果、材质接口调用和实际渲染。完整机型、系统与输入法版本兼容矩阵：待补充。

## 6. 开发规则与行为边界

- 沿用 Java Hook、Kotlin Compose 和 COUI 界面分工。使用 UTF-8，新增注释默认中文，解释兼容性原因和失败回退。PowerShell 搜索优先使用 `Get-ChildItem` 和 `Select-String`。
- 「启用全局通透材质」默认开启，关闭时保留宿主原生行为。开启后在已识别接口上同时解除夜间模式与主题/皮肤限制，不再区分系统、第三方应用或普通模式的包名排除名单；在材质调用链中将低于 40 的 Oplus SDK 数值按 40 继续，并将指定内部材质状态对象视为开启。若按日志特征找到宿主静态 Collection，且其包含 `com.heytap.quicksearchbox`、`com.android.contacts` 中任一基准包名，会在准入前及 `onStartInput`、`onStartInputView` 中将当前包名加入宿主内存名单；关闭时移除模块追加的项，不可用或写入失败时只记录诊断并保留准入覆盖。原始诊断读取仍显示宿主原值。不修改夜间偏好、主题设置或系统全局设置，也不保证补足设备缺失的渲染能力。
- 宿主 `1.9.25.17-mkt` 的准入判断为固定包名分支而非集合，实测其方法内静态字段中没有包名名单，因此该版本不执行名单写入，只依靠准入返回值覆盖；其他版本若提供集合则会自动接入。排查名单问题时先看诊断报告的“宿主原生模糊应用名单”一行，区分“未提供候选字段”“候选不是集合”“固定判断”与“读取/写入失败”。
自定义样式开启后固定全局生效。「启用全局通透材质」控制材质总开关。智能圆角和自定义样式默认开启。新增设置时核对 UI、持久化、冷启动同步、运行时同步、宿主读取和测试。
- 不按宿主版本号硬性放行。遇到混淆变化、反射失败或特征冲突时，保留原生路径并记录必要诊断。未知状态与明确失败分开处理。避免在按键热路径扫描 DEX 或执行阻塞 I/O。
- 保留签名权限、定向通信及发送方校验。日志仅存本地，默认关闭，最长 30 分钟、最多 2 MB。不记录输入内容、剪贴板或聊天记录，不自动上传日志。

## 7. 协作与发布

- 改动聚焦当前任务，提交前检查 `git diff --check` 和 `git status --short`。PR 写明变更范围、测试结果、未验证项与兼容风险。仓库强制分支保护及审批规则：待补充。
- 未获明确授权，不推送、打标签、创建 Release 或改动设备设置。CI 仅构建未签名包。禁止提交密钥、密码、第三方 APK、个人日志、反编译产物及未获授权的素材。
- 发布时同步检查 `build.gradle`、`build.py`、`test/verify.py`、README 下载链接和 CHANGELOG。核对签名证书与上一版一致，按签名成品生成 SHA-256。不要把未签名包的哈希用于正式发布。
- 自有源码采用 GPL-3.0-only。图标与依赖许可见 [NOTICE](NOTICE)。交付时列出实际执行的验证，明确区分编译通过、接口匹配和实机确认。
