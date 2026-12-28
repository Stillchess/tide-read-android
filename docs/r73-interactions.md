# 潮汐 R7.3 互动诊断与验收

本地分支 feature/r7-interaction，0.5.3-r7.3（41）。本说明针对已进入互动评估的笔记。浏览中途退出、恢复的旧详情、跳过的作品、未启用互动的任务不会产生完整的逐篇评估。

## 从日志判断原因

用 Android Studio Logcat 筛选 `package:com.tide.watch tag:TideInteraction`。按 runId 分任务，按 noteSeq 分篇。stage=START 记录实际启动配置，outcome=NA 表示启动事件。每次评估应有 LIKE、SAVE 各一条 stage=FINAL，观察 reasonCode、matchSource、vision、ledger。日志中不包含正文、昵称、搜索词或图像。

|字段或原因|解释|
|---|---|
|COVER / DETAIL / NONE|封面优先，随后检查进入详情时的可见内容。搜索词本身不计为命中|
|LOCKED / ALL_DISABLED / DISABLED|本次未授权、所有动作关闭、该单项关闭|
|SHORT_DWELL / NO_MATCH / COOLDOWN|停留不足、未命中、跨篇冷却|
|DAILY_CAP / DRAW_MISS|单日预算已用完、自动模式未抽中|
|NO_IDENTITY / IDENTITY_CHANGED / TOOLBAR_CHANGED|缺少作品证据、作品复核未通过、图文底栏与首屏位置不同|
|CANDIDATES_0 / CANDIDATES_2|无候选或候选不唯一。后缀为实际数量|
|ALREADY_ACTIVE / NO_VISUAL_EVIDENCE|已操作，或只有计数而没有可靠视觉证据|
|VISION_UNKNOWN / CONFLICT / FILLED|图标无法确认、文本与视觉矛盾、图标实心|
|CONTROL_CHANGED / KEYBOARD|接管、暂停或控制版本变化，或发现输入法|
|ABORTED_BY_PREV_ACTION|上一个动作触发整篇中止。结合上一条原因排查|
|CLICK_FAIL / OUTCOME_UNKNOWN / CONFIRMED|请求被拒绝、已发出但无法确认、客户端回读确认|
|PREVIEW_ONLY|只读诊断，结合 reasonCode 查看停在哪一步。没有发出互动请求|

## 安全约束

- 本次授权和自动互动均不跨任务保留。自动恢复沿用旧的 automatic 偏好键。visualCheck 单独持久化。默认点赞 15% / 每日 30 次，收藏 5% / 每日 10 次，跨篇冷却 45 秒。逐项确认不抽概率。
- 作品身份使用首屏内容与固定锚点。图文滚动后若正文已不可见，需同窗口、同类型、同控制版本、稳定页头、评论与返回标志、输入提示和原底栏目标。无法复核就跳过。视频无进度条时额外检查右侧两种按钮。
- 状态不明时不发送。操作前严格复核节点位置，回读才容忍小幅尺寸变化。请求被接受后先占未知额度，800 毫秒后若回读成功则转入确认。回读中断保留未知额度及冷却，不重试。单日预算按动作分别计算已确认加未知。跨日保留最后时间和未知动作指纹，当前没有自动解除未知指纹的机制。
- 只读使用相同识别流程，图标读取依赖 Android 14+ 的单窗口截图。节点明确可用与视觉空心分别报告。只读不写 interactions.xml，也不修改点赞和收藏。浏览功能本身仍会翻页、打开评论和返回。
- 本机计数仍按应用共享。无稳定作品 ID 时使用内容指纹，文案变化或重复文案可能导致漏判或误跳过。图标检测为保守的颜色和形状规则，离线合成星标不能替代真实主题和布局验证。

## K60 建议验收顺序

1. 关闭总授权，确认启动快照为 unlocked=false，浏览正常。再开授权、点赞、收藏和只读，保持默认策略。
2. 对照原生按钮观察未操作、已操作、仅数字、遮挡等图文和视频。记录每篇两条终态，核对只读前后未知数与确认数不变。
3. 分别覆盖封面未命中而正文命中、仅评论出现关键词、无话题图文、滚动到回复区、视频进度条隐藏。只读时观察 matchSource 与 reasonCode。
4. 在受控测试页面模拟键盘、人工接管、控件位移、回读延迟和进程重建。核对没有旧动作、重复请求或虚报成功。真实账号互动需要另行授权。

## 离线复查

项目根目录运行 `./gradlew.bat --offline test ktlintCheck detekt assembleDebug`。主要用例在 InteractionFlowTest、InteractionPolicyTest、LikeAssistTest、StarDetectorTest 与 HeartDetectorTest。ControlsTest 在 Robolectric 内注册 Compose 宿主，正式清单不添加测试 Activity。

## R7.3.1 图文评论复核

K60 旧版在同一篇笔记的两次纵向滚动后记录了 album=true、sameActivity=true、back=false。浏览侧确认仍在笔记中，但互动侧正文离屏的分支要求「返回」文字。旧日志无法判断是否同时缺少页头等证据。

新版本在无返回文字且正文离屏时，要求本次明确进入多图详情、有实际滚动记录、原笔记 Activity 仍在、评论区可识别、页头一致、存在输入提示，并且赞藏两个底栏目标唯一且位置与首屏相符。执行前继续严格核对目标、控制版本和输入法。首次检查、操作前重读和操作后检查均使用相同的作品判定逻辑。只读不会发出互动请求。

查看 TideInteraction 的 entryCheck（退出前快照）和 albumScrolled（本轮有已确认的多图滚动记录），即使 NO_MATCH 也可定位复核条件。entryCheck=OK 仅表示该次复核通过。实际执行以最新页面和策略判断为准。HEADER_MISSING、HEADER_CHANGED、CONTENT_CHANGED、NO_COMMENT_MARKER、NO_COMPOSER、NO_ALBUM_CONTINUITY、NO_FIXED_TOOLBAR、AMBIGUOUS_TOOLBAR、TOOLBAR_CHANGED 分别标记缺失或冲突的条件。日志不输出正文和作者名。
