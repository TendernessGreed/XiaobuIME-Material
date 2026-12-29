<p align="center"><img src="docs/images/icon.png" width="96" alt="小布输入法通透材质图标"></p>

# 小布输入法通透材质

为全部应用启用小布输入法的原生通透材质。你可以让键盘顶部随输入场景改变圆角，也可以调整底色、不透明度和模糊半径，直接在设置页呼出键盘查看效果。

> [!IMPORTANT]
> **启用模块后，必须强行停止一次小布输入法才能生效。** 请先保存未提交的文字，再强行停止小布输入法，随后重新调出键盘。
>
> **打开「启用全局通透材质」后无需修改夜间模式或主题。** 固定亮色、固定暗色和跟随系统均可使用，非默认主题或皮肤也不再影响通透材质生效。模块不会改写你的夜间模式或主题偏好。

[下载 V2.0 签名 APK](https://github.com/TendernessGreed/XiaobuIME-Material/releases/download/v2.0/XiaobuIME-Material-v2.0-arm64-v8a.apk) · [所有版本与校验文件](https://github.com/TendernessGreed/XiaobuIME-Material/releases) · [更新记录](CHANGELOG.md) · [反馈问题](https://github.com/TendernessGreed/XiaobuIME-Material/issues)

这是非官方 LSPosed 模块，与 OPPO、一加及小布输入法官方无隶属关系。

## 安装与更新

- 需要 Android 14 及以上、arm64-v8a 设备，以及支持 libxposed API 102 的 LSPosed 环境。
- 设备、ColorOS 系统和键盘主题须支持原生通透材质。建议先在系统应用中查看效果。
- 模块包名为 `com.xiaobuIME.material`。模块本身无需单独授予 ROOT 权限。

1. 安装软件APK，将小布输入法设为默认输入法。
2. 在 LSPosed 中启用模块，**作用域仅勾选小布输入法**（`com.oplus.keyboard`）。
3. 保存未提交的文字。**启用模块后，必须强行停止一次小布输入法。** 更新后也需要重启输入法，已连接时可用首页的「重启小布输入法」。
4. 打开模块，点击「点此呼出输入法」。确认首页显示「模块运行中」且「启用全局通透材质」已打开。

## 首页

<p align="center">
  <img src="docs/images/home.png" width="35%" alt="首页的连接状态、输入测试及模块设置">
  <img src="docs/images/about.png" width="35%" alt="重启小布输入法、版本及仓库入口">
</p>

| 功能 | 使用说明 |
| --- | --- |
| 运行状态 | 查看模块连接情况、LSPosed 启用状态和小布输入法版本。「模块运行中」表示已接入输入法，是否启用材质看下方说明。 |
| 启用全局通透材质 | 默认开启。为全部应用尝试启用原生通透材质，同时解除小布输入法设置中夜间模式、主题/皮肤、Oplus SDK 版本与内部材质状态限制。关闭后恢复小布输入法原有的材质判断，不再应用自定义样式和圆角。 |
| 智能圆角适配 | 默认开启。按编辑器提供的场景信息选择圆角，详见下方实机对比。 |
| 显示桌面图标 | 隐藏前请关闭 LSPosed 设置中的「强制显示桌面图标」。隐藏后仍可从 LSPosed 的模块设置进入。 |
| 输入测试 | 点击测试框呼出键盘，点击空白处取消焦点。两个标签页都提供测试框。 |
| 重启小布输入法 | 仅请求已连接的小布输入法进程重启。未提交的文字可能丢失，下次输入时系统会重新加载键盘。 |
| 关于 | 查看模块版本，点击仓库地址打开 GitHub。 |

## 样式

<p align="center">
  <img src="docs/images/style.png" width="32%" alt="旧版样式页的底色和两条滑杆">
  <img src="docs/images/color.png" width="32%" alt="在键盘上方调整红绿蓝通道">
  <img src="docs/images/background.png" width="32%" alt="背景测试区域及更换图片和重置入口">
</p>

「自定义样式」默认开启。启用后，全部应用的通透材质都使用这套参数。关闭后恢复原生样式，已选参数保留。材质总开关和智能圆角规则不变。

| 设置 | 调节效果 |
| --- | --- |
| 材质底色 | 左侧双色圆点恢复跟随主题。可选六种预设色，也可点彩色「＋」调节 RGB，确认后应用。 |
| 不透明度 | 0%～100%。数值越低，背景越透。 |
| 模糊半径 | 0～300 px。数值越高，背景越模糊。若看不出区别，先降低不透明度。 |
| 重置 | 两条滑杆可独立恢复键盘原生值。 |

### 直接用键盘试色

在「样式」中点击输入测试框，让键盘覆盖下方的渐变背景。保持键盘打开，点选底色或点击、拖动滑杆即可对比效果。下图在同一背景下仅改变了底色，左侧跟随主题，右侧使用粉色。

<p align="center">
  <img src="docs/images/theme.png" width="35%" alt="跟随主题，51% 不透明度，148 px 模糊">
  <img src="docs/images/pink.png" width="35%" alt="粉色底色，51% 不透明度，148 px 模糊">
</p>

点击「背景测试，点击可更换图片」下方的图片，使用系统图片选择器更换测试图。图片会拉伸铺满固定大小的测试框。点击右侧「重置」恢复默认渐变。测试图只在模块设置页显示，不会替换其他应用或键盘的壁纸。

## 智能圆角实机对比


关闭总开关可恢复输入法的原生判断。智能圆角默认开启，以下规则仅在总开关开启时适用。

| 场景           | 智能圆角开启   | 智能圆角关闭 |
| ------------ | -------- | ------ |
| 搜索、模块内输入测试   | 原生圆角     | 直角     |
| 普通多行编辑       | 最多 12 dp | 直角     |
| 聊天、评论、未知输入场景 | 直角       | 直角     |
| 系统应用、悬浮键盘    | 原生圆角策略   | 原生圆角策略 |

根据编辑器动作、多行标志及提示文字推断场景，可能误判。切换设置后可收起并重新调出键盘。未识别到圆角接口时保留原生形状。未能判断应用来源时保留原生材质判断。

以下截图均已开启「智能圆角适配」。上下两排的同一列来自同一款应用，点击图片可查看原图。

### 搜索输入 · 保留圆角

搜索时，键盘顶部保留原生圆角。可以对比下排同一位置的边缘。

<p align="center">
  <img src="docs/images/search-1.jpg" width="32%" alt="搜索输入示例一，键盘顶部为圆角">
  <img src="docs/images/search-2.jpg" width="32%" alt="搜索输入示例二，键盘顶部为圆角">
  <img src="docs/images/search-3.jpg" width="32%" alt="搜索输入示例三，键盘顶部为圆角">
</p>

### 聊天与评论 · 使用直角

当输入栏紧贴键盘时，键盘顶部改用直角，减少左右两侧露出的色块。

<p align="center">
  <img src="docs/images/chat-1.jpg" width="32%" alt="聊天输入示例，键盘与输入栏平直衔接">
  <img src="docs/images/chat-2.jpg" width="32%" alt="评论输入示例一，键盘与表情栏平直衔接">
  <img src="docs/images/chat-3.jpg" width="32%" alt="评论输入示例二，键盘与表情栏平直衔接">
</p>

## 常见问题

- **未连接**　确认作用域已勾选小布输入法。连接超时后，点击首页「打开小布输入法应用信息」，保存未提交的文字，手动强行停止，再返回首页调出键盘。
- **开启全局通透材质后仍没有效果**　确认开关已打开，并在更新后重启小布输入法。该开关已尝试解除夜间模式、主题/皮肤及宿主内部限制，但不能为设备补足缺失的原生渲染能力。仍无效果时，请按下方步骤记录日志并导出反馈。
- **隐藏桌面图标后如何打开**　在 LSPosed 的模块设置中进入。隐藏前请关闭 LSPosed 的“强制显示桌面图标”。
- **支持哪些输入法版本**　按 DEX 特征查找接口，不限制版本号。已用 1.10.24.17-mkt 版本检查匹配，其他版本需实测。反馈时请注明设备、系统、LSPosed 和输入法版本，截图请遮挡私人内容。

## 调试与反馈

在首页「调试」中开启「记录日志」，复现问题后，**在记录结束前**点击「导出日志」，保存或分享 .log 文件。记录会在 30 分钟后自动关闭，最多保留 2 MB。无论是否正在记录，都可以点击「清空日志」删除本地记录，已另存的文件不受影响。

日志仅保存在本地，不记录输入内容。导出文件包含设备型号、系统版本、输入法签名摘要、模块配置与运行信息，分享前请检查内容。

## 隐私

模块在小布输入法进程内运行。场景判断使用应用包名、编辑器类型、动作和提示文字。设置页通过签名权限保护的定向广播查询状态、同步配置及请求重启。模块自身未申请联网权限，不采集输入内容、剪贴板或聊天记录。设置偏好保存在设备本地。选择测试图片时只读取所选文件，将缩放后的副本保存在应用私有目录。重置时删除副本，相册原图不受影响。

## 构建

使用 JDK 21、Python 3.11、Android SDK Platform 37.1 和 Build Tools 36.0.0。设置 `JAVA_HOME` 和 `ANDROID_HOME`，在工程根目录运行以下命令。另需 Rust stable、Cargo、Android NDK r28c 和桌面 C 链接器。Windows 可使用 MSVC Build Tools。NDK 默认路径为 `ANDROID_HOME/ndk/28.2.13676358`，独立安装时设置 `ANDROID_NDK_HOME` 指向 NDK 根目录。首次构建需要联网下载 Gradle 及依赖。

```sh
rustup target add aarch64-linux-android
python build.py
python -m pip install -r test/requirements.txt
python test/verify.py
python test/compat.py
```

默认构建仅输出 COUI 版 arm64-v8a 未签名包，位于 `build/outputs/apk/release/`。可用 Android Studio 签名。也可将自己的 `material.p12` 与 `store.pass` 放在仓库外的同一目录，设置 `XIAOBU_KEY_DIR` 指向该目录后执行 `python build.py --sign`。正式签名包输出到 `build/`。不同签名的安装包无法直接覆盖。

`python build.py` 还会编译本机 JNI 测试库并运行 Rust、JVM 测试。仅运行 Gradle 时，先执行 `python native/build.py host` 再运行 `python test/compat.py`。常规测试不需要原版输入法 APK。可选的本地样本检查可在两个测试脚本命令末尾追加 1.9.25.17-mkt 样本路径，勿提交样本。

## 许可与致谢

项目自有源码采用 [GPL-3.0-only](LICENSE)。应用图标及各第三方组件的许可说明见 [NOTICE](NOTICE)。

特别感谢 [@3tarl1ght](https://github.com/3tarl1ght) 在 [PR #1](https://github.com/TendernessGreed/XiaobuIME-Material/pull/1) 中完成 Rust 核心重构、安装包瘦身、横屏适配及相关测试。

感谢 [LSPosed](https://github.com/LSPosed)、[libxposed](https://github.com/libxposed/api) 和 [COUI-Kit](https://github.com/ItosEO/COUI-Kit) 的开发者与贡献者。
