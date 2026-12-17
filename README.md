<p align="center"><img src="docs/images/icon.png" width="96" alt="小布输入法通透材质图标"></p>

# 小布输入法通透材质

在第三方应用中使用小布输入法的原生通透材质。你可以让键盘顶部随输入场景改变圆角，也可以调整底色、不透明度和模糊半径，直接在设置页呼出键盘查看效果。

[下载 V1.5 签名 APK](https://github.com/TendernessGreed/XiaobuIME-Material/releases/download/v1.5/XiaobuIME-Material-v1.5-arm64-v8a.apk) · [所有版本与校验文件](https://github.com/TendernessGreed/XiaobuIME-Material/releases) · [更新记录](CHANGELOG.md) · [反馈问题](https://github.com/TendernessGreed/XiaobuIME-Material/issues)

这是非官方 LSPosed 模块，与 OPPO、一加及小布输入法官方无隶属关系。

## 安装与更新

- 需要 Android 14 及以上、arm64-v8a 设备，以及支持 libxposed API 102 的 LSPosed 环境。
- 设备、ColorOS 系统和键盘主题须支持原生通透材质。建议先在系统应用中查看效果。已在小布输入法 `1.9.25.17-mkt` 上测试，其他版本能否使用取决于接口匹配情况。
- 模块包名为 `com.xiaobuIME.material`。模块本身无需单独授予 ROOT 权限。

1. 将小布输入法设为默认输入法，安装签名 APK。从 V1.4 正式版升级可直接覆盖安装。
2. 在 LSPosed 中启用模块，**作用域仅勾选小布输入法**（`com.oplus.keyboard`）。即使开启「全局生效」，也不用勾选其他应用。
3. 先提交正在输入的文字。首次启用后，在系统应用管理中强行停止一次小布输入法。更新后也需重启输入法，已连接时可用首页的「重启小布输入法」。
4. 打开模块，点击「点此呼出输入法」。确认首页显示「模块运行中」且「启用通透材质」已打开。

## 首页

<p align="center">
  <img src="docs/images/home.png" width="35%" alt="首页的连接状态、输入测试及模块设置">
  <img src="docs/images/about.png" width="35%" alt="重启小布输入法、版本及仓库入口">
</p>

| 功能 | 使用说明 |
| --- | --- |
| 运行状态 | 查看模块连接情况、LSPosed 启用状态和小布输入法版本。「模块运行中」表示已接入输入法，是否启用材质看下方说明。 |
| 启用通透材质 | 默认开启。关闭后恢复小布输入法原有的材质判断，不再应用自定义样式和圆角。 |
| 智能圆角适配（Beta） | 默认开启。按编辑器提供的场景信息选择圆角，详见下方实机对比。 |
| 显示桌面图标 | 隐藏前请关闭 LSPosed 设置中的「强制显示桌面图标」。隐藏后仍可从 LSPosed 的模块设置进入。 |
| 输入测试 | 点击测试框呼出键盘，点击空白处取消焦点。两个标签页都提供测试框。 |
| 重启小布输入法 | 仅请求已连接的小布输入法进程重启。未提交的文字可能丢失，下次输入时系统会重新加载键盘。 |
| 关于 | 查看模块版本，点击仓库地址打开 GitHub。 |

设置界面采用 COUI-Kit，支持深浅色模式、悬浮底栏、滚动时渐变模糊的状态栏和预测性返回。设置页无需常驻，从最近任务中划掉它不会关闭已加载的模块。

## 样式

<p align="center">
  <img src="docs/images/style.png" width="32%" alt="自定义样式、全局生效、底色和两条滑杆">
  <img src="docs/images/color.png" width="32%" alt="在键盘上方调整红绿蓝通道">
  <img src="docs/images/background.png" width="32%" alt="背景测试区域及更换图片和重置入口">
</p>

打开「自定义样式」后即可调整参数。关闭时使用原生样式，已选参数保留。**自定义样式和全局生效默认均关闭**，截图展示的是打开后的界面。

| 设置 | 调节效果 |
| --- | --- |
| 全局生效 | 关闭时只修改第三方应用内的样式。开启后，系统应用中已启用的通透材质也使用这套样式。不会改变系统应用的材质启用条件和圆角规则。 |
| 材质底色 | 左侧双色圆点恢复跟随主题。可选六种预设色，也可点彩色「＋」调节 RGB，确认后应用。 |
| 不透明度 | 0%～100%。数值越低，背景越透。 |
| 模糊半径 | 0～300 px。数值越高，背景越模糊。若看不出区别，先降低不透明度。 |
| 重置 | 两条滑杆可独立恢复键盘原生值。测试设备上为 80% 和 150 px，实际以输入法回报为准。 |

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

以下截图均已开启「智能圆角适配（Beta）」。上下两排的同一列来自同一款应用，点击图片可查看原图。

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

- **重启按钮灰色**　只有接入模块的键盘进程才能响应重启请求。首次加载可按安装步骤 4 操作。重启可能丢失尚未提交的文字。
- **隐藏桌面图标后如何打开**　在 LSPosed 的模块设置中进入。隐藏前请关闭 LSPosed 的“强制显示桌面图标”。
- **支持哪些输入法版本**　按 DEX 特征查找接口，不限制版本号。已用 1.9.25.17-mkt 样本检查匹配，其他版本需实测。反馈时请注明设备、系统、LSPosed 和输入法版本，截图请遮挡私人内容。

## 隐私

模块在小布输入法进程内运行。场景判断使用应用包名、编辑器类型、动作和提示文字。设置页通过签名权限保护的定向广播查询状态、同步配置及请求重启。模块自身未申请联网权限，不采集输入内容、剪贴板或聊天记录。设置偏好保存在设备本地。选择测试图片时只读取所选文件，将缩放后的副本保存在应用私有目录。重置时删除副本，相册原图不受影响。

## 构建

使用 JDK 21、Python 3.11、Android SDK Platform 37.1 和 Build Tools 36.0.0。设置 `JAVA_HOME` 和 `ANDROID_HOME`，在工程根目录运行以下命令。首次构建需要联网下载 Gradle 及依赖。

```sh
python build.py
python -m pip install -r test/requirements.txt
python test/verify.py
python test/compat.py
```

默认构建仅输出 COUI 版 arm64-v8a 未签名包，位于 `build/outputs/apk/release/`。可用 Android Studio 签名。也可将自己的 `material.p12` 与 `store.pass` 放在仓库外的同一目录，设置 `XIAOBU_KEY_DIR` 指向该目录后执行 `python build.py --sign`。正式签名包输出到 `build/`。不同签名的安装包无法直接覆盖。

常规测试不需要原版输入法 APK。可选的本地样本检查可在两个测试脚本命令末尾追加 1.9.25.17-mkt 样本路径，勿提交样本。

## 许可与致谢

项目自有源码采用 [GPL-3.0-only](LICENSE)。应用图标及各第三方组件的许可说明见 [NOTICE](NOTICE)。

特别感谢 [@3tarl1ght](https://github.com/3tarl1ght) 对项目的支持。

感谢 [LSPosed](https://github.com/LSPosed)、[libxposed](https://github.com/libxposed/api) 和 [COUI-Kit](https://github.com/ItosEO/COUI-Kit) 的开发者与贡献者。
