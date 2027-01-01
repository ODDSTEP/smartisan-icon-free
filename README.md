# 锤子图标 · 免费开源版（2.0.0）

按 iconhub 的页面结构与操作逻辑 1:1 复写的**独立实现**：完全不依赖对方 APK、账号体系与服务器，打开即用、无登录、无激活码、无付费门槛、无第三方统计。

## 页面结构

| 层级 | 内容 |
| --- | --- |
| 底部 3 个 Tab | **应用** / **排行榜** / **我的** |
| 「应用」内双子标签 | **手机应用**（已安装应用与适配状态）/ **在线图标库**（5198 枚图标流式网格） |
| 搜索与筛选 | 中文名、拼音全拼/首字母、包名、关键词；分类与适配状态筛选 |
| 子页面 | 应用图标（多变体/快捷方式/本地关联）、图标详情、从图库选图标、未适配详情、适配申请、我的投稿、上传图标、我的图标包、关于页 |
| 排行榜 | 未适配排行 / 贡献榜、总榜 / 本月、本地支持适配 |
| 我的 | 共创、缓存、外观、更新，以及自定义关于入口 |

关于页的标题与入口均为「**为什么我要做这个免费开源软件**」，正文取自 [`ODDSTEP/Smartisan-original-launcher`](https://github.com/ODDSTEP/Smartisan-original-launcher) 的声明，20 张证据截图打包在 `assets/evidence/` 中离线展示（头像、个人 QQ 号/邮箱、群成员昵称已打码；管理员徽章、聊天正文、退回/上架状态与禁言提示原样保留）。

## 数据

- 图标来源：`https://raw.githubusercontent.com/ODDSTEP/smartisan-icons/main/drawable/<sourceId>.png`，走 GitHub Raw 与 jsDelivr 双通道，带内存 LRU + 本地磁盘缓存，断网时已缓存图标仍可用。
- **离线全量目录**：`assets/catalog_seed/` 内置精简后的 `catalog.json` + `variants.json`（5198 枚图标、4720 个应用条目、拼音与分类索引），首次启动秒读，之后可在「我的 → 检查更新」拉取最新版。
- 全部状态保存在本机 `SharedPreferences` 与私有文件目录，不上传任何数据。

## 我的图标包（本地生成）

`pack/` 模块是纯 Java 实现，在**手机本机**直接写出并 v2 签名一个标准图标包 APK：

- `res/xml/appfilter.xml`（二进制 AXML）+ `assets/appfilter.xml`（纯文本回退），格式为 `ComponentInfo{包名/Activity}` → `drawable`，与锤子桌面 `IconPackManager.java` 的 `putMapping` 解析规则一致；声明 `org.adw.launcher.THEMES`、`com.novalauncher.THEME`、`ch.deletescape.lawnchair.ICONPACK` 等图标包 Intent，可被锤子桌面、Nova、Lawnchair 等发现。
- 精确 Activity 绑定优先，包名兜底绑定其次；包含本机相册导入与本地关联的自定义图标。
- 生成后可一键安装（覆盖更新）或通过系统文件选择器导出 APK，版本号递增、签名固定，因此可反复升级。
- `minSdkVersion 24`，`apksigner verify` 默认即通过 v2 验签。

> `assets/pack_template/signing.p12` 是随源码公开的、仅用于本地图标包自签名的固定密钥库（口令写在源码里），只为保证同一台设备反复生成时可覆盖升级；它不承担任何身份认证或安全用途，请勿用于其他场景。 **严禁用于任何正式对外分发签名**：固定口令+公开密钥意味着任何人可产出同签名安装包；如需发布正式签名版本，必须改用独立保管、强口令的专用密钥（参见 Smartisan-original-launcher 仓库 2027-01 签名轮换教训）。

## 构建与测试

需要 JDK 17+、Android SDK 34：

```bash
./gradlew assembleRelease          # 产物 app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest        # Robolectric 冒烟测试
```

测试覆盖：内置目录精确解析 5198 枚图标与拼音搜索、主界面与 3 个 Tab、全部子页面构建/返回/深色主题切换、300 与 400 图标规模的 APK 生成压力、以及页面上真实点击「生成图标包」的端到端流程。生成的 APK 另用官方 `apksigner`、`aapt`、`aapt2` 交叉验证签名与全部 `drawable` 引用。

## 授权边界

图标版权归原作者与 Smartisan 所有，详见 [`ODDSTEP/smartisan-icons` 的 NOTICE.md](https://github.com/ODDSTEP/smartisan-icons/blob/main/NOTICE.md)。本应用与所生成图标包仅供非商业个人桌面美化与技术研究使用，不含上游应用的任何代码或资源（界面布局与交互逻辑为独立重写）。
