# 锤子图标 · 免费开源版

一个**完全独立、无需登录、无需激活码**的 Smartisan 风格图标应用。

- 直接按包名从我们自己的图标库 [`ODDSTEP/smartisan-icons`](https://github.com/ODDSTEP/smartisan-icons) 下载 PNG，并做内存 + 磁盘缓存，断网时仍可使用已缓存图标；找不到时回退到应用原图标。
- 支持搜索应用名称／包名、预览图标、复制图标直链、创建使用自定义图标的桌面快捷方式。
- 关于页的标题与入口均为「**为什么我要做这个免费开源软件**」，正文及 20 张证据截图取自 [`ODDSTEP/Smartisan-original-launcher`](https://github.com/ODDSTEP/Smartisan-original-launcher)，并打包在 `assets/evidence/` 中离线展示。
- 不包含任何登录、账号、激活码、支付或第三方统计逻辑。

## 构建

要求 JDK 17+ 与 Android SDK 34：

```bash
./gradlew assembleRelease
```

产物：`app/build/outputs/apk/release/app-release.apk`（使用 debug 签名，可直接侧载安装）。

## 图标来源与授权

图标来源、版权与授权边界详见 [`ODDSTEP/smartisan-icons` 的 NOTICE.md](https://github.com/ODDSTEP/smartisan-icons/blob/main/NOTICE.md)：图标版权归原作者与 Smartisan 所有，仅供非商业个人桌面美化与技术研究使用。
