# 潮汐 TIDE · Android

当前预览覆盖 M0 和 M1 的 15 个手机页面预览。点击首页状态卡可进入深色运行页。通过首页快捷入口可编辑赛道和节奏，从赛道页进入词库可增删改关键词与排除词。配置由 DataStore 保存，Room 保存词库、演示任务、告警处理状态与操作日志。启动时清理超过 30 天的日志，最多展示最近 500 条。打开应用，点「进入控制台」可体验暂停、继续、结束和重新演示。「我的」提供设置与演示入口。悬浮窗只在应用内预览，权限状态为示例。日志页可将筛选结果导出 CSV。除设备型号和系统版本外，首页数据是静态示例，演示操作会记录到本机，观看数据仍为示例。

上传的 HTML 标注为 v0.2。手机范围遵循开发说明 v0.3，首屏须知按说明拟写，首页第三个入口改为账号与设备。尚未接入实际观看、搜索、后台服务或悬浮窗。仅内部自用，平台规则风险由使用方承担，不保证流量结果。

## 构建与验证

在 Android Studio 中打开本目录。使用 JDK 17、Android SDK 35 和项目自带的 Gradle 8.13。最低 Android 8.0。

```powershell
.\gradlew.bat ktlintCheck detekt testDebugUnitTest assembleDebug
.\gradlew.bat connectedDebugAndroidTest
```

第二条需要已连接的 Android 设备或模拟器。调试包位于 app/build/outputs/apk/debug/app-debug.apk。自动化用例覆盖时间换算、路由与底栏、锁定开关和暂停恢复。

## 目录

- gradle/libs.versions.toml 管理插件和主要依赖
- app/src/main/java/com/tide/watch 下的 MainActivity 与 TideApp 负责入口与 Hilt 初始化
- navigation/Navigation.kt 注册 15 个手机页面
- ui/theme、ui/components 和 ui/screens 存放主题、共用控件和页面
- app/src/test 与 app/src/androidTest 分别存放 JVM 和设备测试
- .github/workflows/android.yml 执行构建与质量检查

后续按 M1 补齐其他页面，M2 实现领域模型与本机存储，M3 开发浏览状态机和执行器，M4 接入系统服务，M5 完成统计、导出与发布验证。
M3 第一阶段包含离线页面识别、任务状态机、策略和执行接口。测试使用合成页面，尚未接入手机系统手势。运行 .\gradlew.bat testDebugUnitTest 可复测。
从「我的」进入「运行前检查」。安装小红书且系统无障碍服务连接后才能启动推荐页检查。4 秒后开始，最多 10 次，识别不明确会停止。尚未在真实小红书验证。
