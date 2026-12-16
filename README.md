# 小布输入法通透材质 · XiaobuIME-Material

为第三方应用启用小布输入法的原生通透材质。基于 LSPosed，设置界面使用 COUI-Kit。非官方项目，与 OPPO、一加及小布输入法官方无隶属关系。

## 效果展示

<p align="center">
  <img src="docs/images/settings.jpg" width="320" alt="模块设置界面，已启用通透材质和智能圆角适配">
</p>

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

## 安装与启用

1. 确认设备和输入法主题支持原生通透材质，并将小布输入法设为默认输入法。建议先在系统应用中检查效果。
2. 从 [Releases](https://github.com/TendernessGreed/XiaobuIME-Material/releases/latest) 下载签名 APK，或按下文自行构建并签名。需要支持 libxposed API 102 的 LSPosed 环境。
3. 在 LSPosed 启用本模块，作用域仅勾选小布输入法 `com.oplus.keyboard`。
4. 首次启用或更换包名时，先提交未上屏文字，在系统应用管理中强行停止一次小布输入法，再点击测试框调出键盘。旧进程可能仍运行旧版模块，导致状态显示“未连接”。
5. 确认状态为“模块运行中”，在第三方应用中测试。纯色背景下效果可能较弱。模块无需单独授予 ROOT 权限，设置页无需常驻。

## 圆角与材质

关闭总开关可恢复输入法的原生判断。智能圆角默认开启，以下规则仅在总开关开启时适用。

| 场景           | 智能圆角开启   | 智能圆角关闭 |
| ------------ | -------- | ------ |
| 搜索、模块内输入测试   | 原生圆角     | 直角     |
| 普通多行编辑       | 最多 12 dp | 直角     |
| 聊天、评论、未知输入场景 | 直角       | 直角     |
| 系统应用、悬浮键盘    | 原生圆角策略   | 原生圆角策略 |

根据编辑器动作、多行标志及提示文字推断场景，可能误判。切换设置后可收起并重新调出键盘。未识别到圆角接口时保留原生形状。未能判断应用来源时保留原生材质判断。

## 常见问题

- **重启按钮灰色**　只有接入模块的键盘进程才能响应重启请求。首次加载可按安装步骤 4 操作。重启可能丢失尚未提交的文字。
- **隐藏桌面图标后如何打开**　在 LSPosed 的模块设置中进入。隐藏前请关闭 LSPosed 的“强制显示桌面图标”。
- **支持哪些输入法版本**　按 DEX 特征查找接口，不限制版本号。已用 1.9.25.17-mkt 样本检查匹配，其他版本需实测。反馈时请注明设备、系统、LSPosed 和输入法版本，截图请遮挡私人内容。

## 隐私

模块在小布输入法进程内运行。场景判断使用应用包名、编辑器类型、动作和提示文字。设置页通过签名权限保护的定向广播查询状态、同步配置及请求重启。模块自身未申请联网权限，不采集输入内容、剪贴板或聊天记录。设置偏好保存在设备本地。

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

项目自有源码采用 [GPL-3.0-only](LICENSE)。获授权随项目分发的原图标及各第三方组件保留各自权利，见 [NOTICE](NOTICE)。感谢 [LSPosed](https://github.com/LSPosed/LSPosed)、[libxposed](https://github.com/libxposed/api)、[COUI-Kit](https://github.com/ItosEO/COUI-Kit) 。

[更新记录](CHANGELOG.md)
