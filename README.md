<p align="center">
  <img src="docs/images/tide.png" width="80" alt="TIDE">
</p>
<h1 align="center">潮汐 · TIDE</h1>
<p align="center"><b>在 Android 上按自己的节奏浏览小红书图文和视频</b></p>
<p align="center"><strong>简体中文</strong> · <a href="README.en.md">English</a></p>
<p align="center">
  <a href="https://github.com/Stillchess/tide-read-android/actions/workflows/android.yml"><img src="https://github.com/Stillchess/tide-read-android/actions/workflows/android.yml/badge.svg?branch=feature%2Fr7-interaction" alt="Android CI · feature/r7-interaction"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache%202.0-137965" alt="Apache License 2.0"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-137965" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/Kotlin-2.2.10-7651CC" alt="Kotlin 2.2.10">
  <img src="https://img.shields.io/badge/Jetpack-Compose-315E99" alt="Jetpack Compose">
  <img src="https://img.shields.io/badge/TIDE-R7.5.2-D7263D" alt="R7.5.2">
</p>

[快速开始](#快速开始) · [界面图集](docs/ui-gallery.md) · [赛道索引](docs/tracks-r752.md) · [从源码构建](#从源码构建) · [参与贡献](#参与贡献)

潮汐是个人开发的 Android 原生阅读自动化工具。你可以从首页推荐开始，也可以围绕一个主题轮换搜索词。潮汐通过 Android 无障碍服务识别屏幕上的列表、笔记与评论区，按设置翻图、等待视频或返回列表。任务运行时，你可以用悬浮窗暂停、接管或急停。

[![潮汐设计稿，依次为今日概览、任务设置、赛道与内容、本机日志](docs/images/tide-ui.webp)](docs/ui-gallery.md)

<sub>上图为 0.5.0 的界面设计稿，使用模拟器示例数据。[查看 74 张设计稿](docs/ui-gallery.md) · 当前文档对应 R7.5.2，互动设置和行业库等新功能以本版应用为准。</sub>

> [!IMPORTANT]
> 潮汐与小红书无隶属关系。请只在自己的设备和账号上使用，并先确认平台规则允许。自动化行为可能导致账号受限。**点赞、收藏默认关闭**，首次体验建议保持关闭。遇到登录或验证，请暂停任务并自行处理。

## 快速开始

1. [构建并安装调试包](#从源码构建)。打开小红书，确认已登录且能正常浏览。返回潮汐，阅读启动须知，点「进入控制台」。
2. 从「首页 → 开始任务」或底部「策略」进入任务设置。点「开启无障碍服务」，在系统设置中找到「潮汐 · 推荐页检查」。仅在理解[权限与数据](#权限与数据)后启用。
3. 首次选择「首页推荐 → 只看图文」。展开「高级配置」，将图文设为「全部」，评论阅读设为 0 屏。保持「允许本次任务互动」关闭，点「开始持续浏览」。
4. 观察一次从列表进入图文、翻页、返回列表的过程。点悬浮窗「暂停」确认任务停下，再点「继续」。**「收起」只隐藏面板，要停止任务请点「急停」。** 也可回到潮汐，在「设置」中结束当前任务。
5. 打开「日志 → 图文」查看记录。若未识别到预期页面，先看「异常」和「恢复」，再决定是否继续。

## 阅读与控制

| 你想做什么 | 在哪里设置 | 行为与边界 |
|---|---|---|
| 围绕主题浏览 | 策略 → 关键词搜索 | 每个赛道单独保留搜索词。有多个词时可按篇数轮换。 |
| 混合浏览 | 策略 → 高级配置 | 可调封面选取偏好。实际比例受列表内容和识别结果影响。 |
| 阅读图文和评论 | 高级配置 → 图文浏览方式、评论阅读 | 图文可选随机、按比例或全部。长正文单独计，评论屏数是上限，内容不足时提前结束。 |
| 观看视频 | 高级配置 → 视频观看方式 | 可选按节奏、按比例或播完。单条有等待上限，无法确认播完时不记为完整观看。 |
| 临时操作手机 | 策略 → 人工接管 | 可启用停止触摸后自动继续。手动暂停需点「继续」。部分设备会漏报触摸，操作前主动暂停更稳妥。 |
| 复盘任务 | 首页、日志 | 查看本机统计，按图文、滑动、互动、异常和恢复筛选，可导出 CSV。 |

### 用「手冲咖啡」试一次

在「策略 → 关键词搜索 → 从行业与赛道库选择」输入 **滤杯**，点「手冲咖啡」。首次选择时默认用赛道名搜索，你可以再添加「新手手冲」等搜索词。

- **搜索词**决定在小红书里输入什么。**关联词**用于判断内容相关性，不会自动加入搜索轮换。
- 开启相关性检查时，封面或详情正文出现「滤杯」「浅烘」等词可以命中。仅从搜索页进入不能证明相关。排除词优先，关联词只展开一层。
- 本地目录覆盖 20 门类、97 大类、473 中类和 1,382 小类。775 个内容赛道共有 2,474 个去重关联词。每个中类都有对应赛道，小类尚未逐个编写独立词条。
- 两份内置词库在 R7.5.2 调试 APK 中合计约 38.7 KiB。内置原文上限 768 KiB，可另导入一份最多 128 KiB、512 个赛道的 UTF-8 TSV。导入成功后替换旧包。

[全部赛道](docs/tracks-r752.md) · [数据来源和格式](docs/r75-knowledge.md) · [家居补充包样例](docs/packs/home.tsv)

### 如何判断是否发生了互动

「互动设置」里分别控制点赞和收藏。开启本次任务授权后，可以只读测试、逐项确认或显式开启本次自动互动。**只读测试不会点赞或收藏，浏览过程仍会翻页和返回。** 逐项确认时，5 秒未操作会跳过。自动模式可能在阅读结束后直接操作真实账号。

遇到状态不明、目标冲突或已操作时会跳过。点击后若无法确认结果，「日志 → 互动」显示「待核实」，占用当日额度并进入冷却，不会自动重试。请到原笔记核对，不要把待核实计作成功。阅读评论不会发布评论。

## 权限与数据

| 能力 | 用途与数据去向 |
|---|---|
| 无障碍服务 | 读取目标窗口节点、识别页面、执行点击和滑动、显示控制面板。可在系统无障碍设置中随时撤销。 |
| 窗口截图 | Android 14 及以上在只读测试或启用图标复核时，可按需截取小红书窗口，在内存中分析爱心和星标。该路径不保存或上传截图。 |
| 本地存储 | 设置、词库、任务、互动计数和日志保存在本机。打开小红书「我」时可能识别并缓存昵称。审计日志按 30 天清理，列表最多显示最近 500 条。 |
| 文件访问 | 用户选择补充包或 CSV 保存位置。导出的文件由用户管理，不随应用日志清理。分享前请移除昵称、笔记标题、搜索词、设备标识等信息。 |

[应用清单](app/src/main/AndroidManifest.xml)未声明网络权限，自动备份关闭。小红书客户端仍需联网，实际搜索与互动会由该客户端发送到平台。

## 从源码构建

使用 JDK 17、Android SDK Platform 35、Platform Tools 和仓库自带的 Gradle 8.13。最低支持 Android 8.0（API 26）。首次构建需要联网下载依赖。Windows 建议使用不含中文的短路径，如 `E:\TIDE`。可用 Android Studio 打开仓库根目录，让 IDE 配置 SDK。

~~~bash
git clone --branch feature/r7-interaction https://github.com/Stillchess/tide-read-android.git
cd tide-read-android
~~~

**Windows · PowerShell**

~~~powershell
.\gradlew.bat ktlintCheck detekt test assembleDebug
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
~~~

**macOS / Linux**

~~~bash
bash gradlew ktlintCheck detekt test assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
~~~

安装命令需要一台已授权的设备或模拟器。覆盖安装要求包名与签名兼容，个人构建的签名可能不同。请勿为解决签名冲突直接卸载有数据的版本。设备测试任务为 `connectedDebugAndroidTest`。[持续集成](.github/workflows/android.yml)运行 ktlint、detekt、Debug 单测和调试包构建，无法替代真机验证。

## 代码导航

- [ui/screens/](app/src/main/java/com/tide/watch/ui/screens) — 界面、任务配置和日志筛选
- [domain/](app/src/main/java/com/tide/watch/domain) — 任务参数、行业目录与补充包校验
- [engine/](app/src/main/java/com/tide/watch/engine) — 页面识别、观看策略和状态转换
- [service/](app/src/main/java/com/tide/watch/service) — 无障碍事件、阅读流程、接管恢复和互动回读
- [data/](app/src/main/java/com/tide/watch/data) — Room 数据表和配置存储

## 常见问题

- **开始按钮不可用**　检查是否已安装小红书、服务是否连接，以及关键词模式下是否有可用搜索词。更新应用后若服务断开，可在系统设置中重新连接。
- **显示页面变化或等待恢复**　先暂停，处理弹窗、收起键盘，回到推荐或对应搜索列表后再继续。若反复出现，请急停并保留脱敏日志。
- **视频时长未知**　部分封面或播放器未向无障碍服务提供时长。可换用按节奏观看，或设置单条等待上限。计时不等于实际视频长度。

## 参与贡献

欢迎提交可复现的问题、词库纠错、界面适配和文档翻译。

1. 先[查找已有问题](https://github.com/Stillchess/tide-read-android/issues)。新问题请附版本、机型、系统和小红书版本、内容来源、复现步骤、预期与实际行为。仅提交脱敏的最小日志或截图。
2. 从 `feature/r7-interaction` 创建独立分支，一个变更解决一个问题。修改识别逻辑请补正反例，修改词库请附行业代码、命中例和易混淆的反例。
3. 运行上述构建检查，向开发分支提交 [Pull Request](https://github.com/Stillchess/tide-read-android/pulls)，说明验证范围与未测场景。界面变更请附前后截图。维护者确认后再合并到 `main`。

## 授权与致谢

潮汐的原创代码和文档采用 [Apache License 2.0](LICENSE)，允许商用、修改和分发。再分发时请附上许可证，标明修改过的文件，并按协议保留适用的版权和[署名声明](NOTICE)。第三方组件和数据遵循各自的条款。

此前依据 [MIT 许可证](https://github.com/Stillchess/tide-read-android/blob/27706ef/LICENSE) 获得的授权仍然有效。

界面使用 [Lumo UI](https://www.lumoui.com/) 的部分组件，相关条款见 [LUMO-LICENSE.txt](LUMO-LICENSE.txt)。行业目录依据[国家统计局发布的行业分类表](https://www.stats.gov.cn/sj/tjbz/gmjjhyfl/202501/P020250116506795831658.pdf)整理，内容赛道与关联词由项目维护，非官方分类。
