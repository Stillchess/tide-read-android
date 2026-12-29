<p align="center">
  <img src="docs/images/tide.png" width="80" alt="TIDE">
</p>
<h1 align="center">潮汐 · TIDE</h1>
<p align="center"><b>Read Xiaohongshu photo posts and videos at your own pace on Android</b></p>
<p align="center"><a href="README.md">简体中文</a> · <strong>English</strong></p>
<p align="center">
  <a href="https://github.com/Stillchess/tide-read-android/actions/workflows/android.yml"><img src="https://github.com/Stillchess/tide-read-android/actions/workflows/android.yml/badge.svg?branch=feature%2Fr7-interaction" alt="Android CI · feature/r7-interaction"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache%202.0-137965" alt="Apache License 2.0"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-137965" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/Kotlin-2.2.10-7651CC" alt="Kotlin 2.2.10">
  <img src="https://img.shields.io/badge/Jetpack-Compose-315E99" alt="Jetpack Compose">
  <img src="https://img.shields.io/badge/TIDE-R7.5.2-D7263D" alt="R7.5.2">
</p>

[Quick start](#quick-start) · [UI gallery](docs/ui-gallery.md) · [Topic index](docs/tracks-r752.md) · [Build from source](#build-from-source) · [Contributing](#contributing)

TIDE is an independent Android app that automates reading on Xiaohongshu (REDnote). Start with the home feed or rotate through search queries on a topic. An Android accessibility service reads the visible interface, turns pages in photo posts, waits for videos and navigates back to the list. A floating panel lets you pause, take over or stop a session.

[![TIDE interface designs showing the dashboard, task settings, topic editor and local log](docs/images/tide-ui.webp)](docs/ui-gallery.md)

<sub>These are 0.5.0 designs rendered with sample data. [Browse all 74 screens](docs/ui-gallery.md). This guide covers R7.5.2, including interaction settings and the industry catalog added since those designs.</sub>

> [!IMPORTANT]
> TIDE is independent of Xiaohongshu. Use only your own device and account, and check the platform rules before running a session. Automation can result in account restrictions. **Likes and saves are off by default.** Leave them off for your first session. Pause and handle sign-in or verification yourself.

## Quick start

The app interface is in Chinese. The labels below match the controls on your phone.

1. [Build and install the debug APK](#build-from-source). Check that you can browse Xiaohongshu while signed in. Open TIDE, read the introduction and tap **进入控制台** (Enter dashboard).
2. Tap **开始任务** (Start task) on the dashboard or **策略** (Strategy) in the bottom bar. Tap **开启无障碍服务** and locate **潮汐 · 推荐页检查** in Android accessibility settings. Review [Permissions and data](#permissions-and-data) before enabling it.
3. Choose **首页推荐** (Home feed) and **只看图文** (Photos only). Under **高级配置** (Advanced), select **全部** (All photos) and set comment reading to zero screens. Leave **允许本次任务互动** (Allow interactions) off and tap **开始持续浏览** (Start browsing).
4. Watch TIDE open a post, turn pages and return to the list. Try **暂停** (Pause) and **继续** (Resume). **收起** collapses the panel while the task continues. Use **急停** (Stop) to end it, or return to TIDE and end the task in **设置** (Settings).
5. Open **日志 → 图文** (Logs → Photo posts). If navigation did not go as expected, check **异常** (Errors) and **恢复** (Recovery) before resuming.

## Reading controls

| Goal | Where to look | What to expect |
|---|---|---|
| Browse a topic | Strategy → Keyword search | Each topic keeps its own queries. Rotate multiple queries after a chosen number of posts. |
| Mix photos and videos | Strategy → Advanced | Set a preference for cover selection. Actual ratios depend on the feed and what TIDE recognizes. |
| Read photos and comments | Advanced → Photo mode and comments | Choose random, percentage or all photos. Long captions are handled separately. The comment screen count is a maximum. |
| Watch videos | Advanced → Video mode | Choose timed, percentage or full playback. Each video has a wait limit. Unverified playback does not count as complete. |
| Take over | Strategy → Manual takeover | Optional idle recovery applies to touch takeover. An explicit pause requires Resume. Some devices miss touch events, so pause first when in doubt. |
| Review a session | Home and Logs | Review local statistics, filter by event type and export a CSV. |

### Try pour-over coffee

Go to **策略 → 关键词搜索 → 从行业与赛道库选择** (Strategy → Keyword search → Industry and topic catalog). Search for **滤杯** (dripper) and select **手冲咖啡** (pour-over coffee). The first query defaults to the topic name. Add another query such as **新手手冲** (pour-over for beginners) if you like.

- **Queries** go into Xiaohongshu search. **Related terms** help assess the post and never enter the rotation automatically.
- With relevance checks enabled, words like 滤杯 or 浅烘 (light roast) on a cover or in the post can qualify it. A search query alone cannot. Exclusions take priority. Expansion stops after one level.
- The directory covers 20 sections, 97 divisions, 473 groups and 1,382 classes. The 775 editorial topics include 2,474 distinct related terms. All groups have topics, but some individual classes still lack their own entries.
- In the R7.5.2 debug APK the two catalog files occupy about 38.7 KiB compressed. The build caps uncompressed data at 768 KiB. Import one optional UTF-8 TSV pack of up to 128 KiB and 512 topics. A successful import replaces the previous pack.

[Topic index in Chinese](docs/tracks-r752.md) · [Sources and format in Chinese](docs/r75-knowledge.md) · [Sample home design pack](docs/packs/home.tsv)

### Did an interaction happen?

Under **互动设置** (Interaction settings), likes and saves have separate switches. After authorizing a session, choose read-only testing, confirmation for each action or explicit automatic mode. **只读测试 · 不点击** never likes or saves. Reading gestures still run. In confirmation mode, prompts expire after five seconds. Automatic mode can act on your account after reading a post.

TIDE skips ambiguous targets and actions already taken. If it cannot verify the result after a click, **日志 → 互动** (Logs → Interactions) marks it **待核实** (Unverified). It uses daily capacity and starts the cooldown without an automatic retry. Check the original post before treating it as a success. Reading comments does not post a comment.

## Permissions and data

| Capability | Purpose and handling |
|---|---|
| Accessibility | Reads target window nodes, identifies screens, performs taps and swipes, and displays floating controls. Revoke access in Android accessibility settings. |
| Window capture | On Android 14+, read-only testing or optional icon verification can capture the Xiaohongshu window on demand. Heart and star analysis runs in memory. That path neither saves nor uploads screenshots. |
| Local storage | Settings, topics, tasks, counters and logs stay on the device. Opening your own profile can cache your nickname. Audit logs have a 30-day retention period. Lists show up to 500 recent entries. |
| File access | Choose the pack to import or where to export a CSV. Exports outlive log cleanup. Redact nicknames, post titles, search terms and device identifiers before sharing. |

The [app manifest](app/src/main/AndroidManifest.xml) declares no internet permission and disables automatic backup. Xiaohongshu still uses its own network connection and sends searches and interactions to the platform.

## Build from source

Install JDK 17, Android SDK Platform 35 and Platform Tools. Use the included Gradle 8.13 wrapper. The minimum OS is Android 8.0 (API 26). The first build downloads dependencies. On Windows, use a short ASCII path such as `E:\TIDE`. Android Studio can configure the SDK when you open the repository root.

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

The install step requires an authorized device or emulator. Upgrades require a compatible package and signing key. A locally built APK may have a different signature. Uninstalling the old app can erase its data. Run `connectedDebugAndroidTest` for device tests. [CI](.github/workflows/android.yml) runs ktlint, detekt, debug unit tests and the debug build. Verify device behavior separately.

## Code map

- [ui/screens/](app/src/main/java/com/tide/watch/ui/screens) — Compose screens, session settings and log filters
- [domain/](app/src/main/java/com/tide/watch/domain) — Task options, topic lookup and pack validation
- [engine/](app/src/main/java/com/tide/watch/engine) — Page recognition, playback policies and state transitions
- [service/](app/src/main/java/com/tide/watch/service) — Accessibility events, reading, recovery and interaction verification
- [data/](app/src/main/java/com/tide/watch/data) — Room entities and preference storage

## Troubleshooting

- **Start is disabled.** Check that Xiaohongshu is installed and the service is connected. Keyword search needs an available query. Reconnect the service in Android settings if an upgrade interrupted it.
- **TIDE reports a page change.** Pause, dismiss any prompts or keyboard, and return to the home feed or the relevant search results. If it happens repeatedly, stop and collect redacted logs.
- **Video duration is unknown.** Some covers and players expose no duration to accessibility services. Try timed viewing or set a per-video wait limit. Elapsed time is not the video length.

## Contributing

Reproducible bug reports, vocabulary corrections, layout fixes and translations are welcome.

1. [Check existing issues](https://github.com/Stillchess/tide-read-android/issues). Include the TIDE version, device, OS, Xiaohongshu version, feed source, reproduction steps, and expected and actual behavior. Share only minimal redacted logs or screenshots.
2. Branch from `feature/r7-interaction` and focus on one change. Include positive and negative recognition tests. For topic changes, provide the industry code, a matching example and a near miss.
3. Run the checks above and open a [pull request](https://github.com/Stillchess/tide-read-android/pulls) against the development branch. State what you tested and what remains unverified. Include before and after images for UI changes. The maintainer coordinates merges into `main`.

## Licensing and credits

Original TIDE code and documentation are licensed under the [Apache License 2.0](LICENSE). Commercial use, modification and redistribution are permitted. When redistributing, include the license, mark modified files and retain applicable copyright and [attribution notices](NOTICE) as required by the license. Third-party components and data retain their own terms.

Permissions previously granted under the [MIT License](https://github.com/Stillchess/tide-read-android/blob/27706ef/LICENSE) remain valid.

TIDE uses selected [Lumo UI](https://www.lumoui.com/) components. See [LUMO-LICENSE.txt](LUMO-LICENSE.txt) for their terms. The directory draws on the [industry classification published by China's National Bureau of Statistics](https://www.stats.gov.cn/sj/tjbz/gmjjhyfl/202501/P020250116506795831658.pdf). Topic mappings and related terms are project contributions, not official classifications.
