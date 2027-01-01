package com.tide.watch.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tide.watch.domain.InteractionRules
import com.tide.watch.domain.TopicPack
import com.tide.watch.domain.TrackSlice
import com.tide.watch.engine.PageRecognizer
import com.tide.watch.service.WatchService
import com.tide.watch.ui.components.*
import com.tide.watch.ui.lumo.components.Accordion
import com.tide.watch.ui.lumo.components.rememberAccordionState
import com.tide.watch.ui.theme.*

@Composable
internal fun CheckScreen(
    model: DemoModel,
    search: Boolean = false,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.tide.watch.domain.TrackKnowledge.prepare()
        }
    }
    val status by WatchService.status.collectAsState()
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var target by remember(context) {
        mutableStateOf(context.packageManager.getLaunchIntentForPackage(PageRecognizer.TARGET))
    }
    DisposableEffect(lifecycle) {
        val observer =
            androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                    target = context.packageManager.getLaunchIntentForPackage(PageRecognizer.TARGET)
                }
            }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val terms =
        remember(model.library.words) {
            model.library.words.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        }
    val ledger =
        remember(context) {
            com.tide.watch.service.InteractionLedger(context.getSharedPreferences("interactions", 0))
        }
    val prefs = remember(context) { context.getSharedPreferences("task_preferences", 0) }
    var source by rememberSaveable { mutableIntStateOf(if (search) 1 else prefs.getInt("source", 0)) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var photos by rememberSaveable {
        mutableIntStateOf(prefs.getInt("photos", if (model.pace.allImages) 2 else 0).coerceIn(0, 2))
    }
    var movies by rememberSaveable {
        mutableIntStateOf(prefs.getInt("movies", if (model.pace.fullVideo) 2 else 0).coerceIn(0, 2))
    }
    val oldDepth = listOf(0, 2, 4, 8).getOrElse(prefs.getInt("depth", 0)) { 0 }
    var depth by rememberSaveable { mutableIntStateOf(prefs.getInt("segments", oldDepth)) }
    var share by rememberSaveable { mutableIntStateOf(prefs.getInt("share", 60)) }
    var mode by rememberSaveable { mutableIntStateOf(prefs.getInt("mode", 0)) }
    var cap by rememberSaveable { mutableIntStateOf(prefs.getInt("cap", 180)) }
    var imageRatio by rememberSaveable { mutableIntStateOf(prefs.getInt("imageRatio", 50)) }
    var videoRatio by rememberSaveable { mutableIntStateOf(prefs.getInt("videoRatio", 80)) }
    var dwell by rememberSaveable { mutableIntStateOf(prefs.getInt("dwell", 35)) }
    var rotate by rememberSaveable { mutableStateOf(prefs.getBoolean("rotate", false)) }
    var every by rememberSaveable { mutableIntStateOf(prefs.getInt("every", 5)) }
    var vision by rememberSaveable { mutableStateOf(prefs.getBoolean("heartVision", false)) }
    var like by rememberSaveable { mutableStateOf(prefs.getBoolean("likeEnabled", false)) }
    var collect by rememberSaveable { mutableStateOf(prefs.getBoolean("collectEnabled", false)) }
    val track = model.content.track
    val packRevision by TopicPack.revision.collectAsState()
    var supplement by remember(track, packRevision) { mutableStateOf<TrackSlice?>(null) }
    var packReady by remember(track, packRevision) { mutableStateOf(false) }
    LaunchedEffect(track, packRevision) {
        supplement =
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { TopicPack(context.noBackupFilesDir).load().firstOrNull { it.name == track } }.getOrNull()
            }
        packReady = true
    }
    val legacy = prefs.contains("cooldown") && !prefs.contains("direct")
    val low = prefs.getInt("cooldown", 20).coerceIn(10, 300)
    var rules by remember(track) {
        mutableStateOf(
            InteractionRules(
                visualCheck = prefs.getBoolean("visualCheck", false),
                fiveSeconds = prefs.getBoolean("fiveSeconds", true),
                requireMatch = prefs.getBoolean("requireMatch", true),
                cooldown = low,
                cooldownMax = prefs.getInt("cooldownMax", if (legacy) low else 35).coerceIn(low, 300),
                direct = prefs.getBoolean("direct", !legacy),
                combo = prefs.getBoolean("combo", true),
                likePercent = prefs.getInt("likePercent", 15),
                favoritePercent = prefs.getInt("favoritePercent", 5),
                likeLimit = prefs.getInt("likeLimit", 30),
                favoriteLimit = prefs.getInt("favoriteLimit", 10),
            ),
        )
    }
    var autoResume by rememberSaveable { mutableStateOf(prefs.getBoolean("automatic", false)) }
    var idle by rememberSaveable { mutableIntStateOf(prefs.getInt("idle", 10)) }
    var error by remember { mutableStateOf("") }
    val term = if (source == 0) "" else terms.getOrNull(index) ?: terms.firstOrNull().orEmpty()
    val ready = packReady && status.connected && target != null && (source == 0 || term.isNotBlank())
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Gutter, vertical = Gap),
            verticalArrangement = Arrangement.spacedBy(Gap),
        ) {
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = Color(0xFF17232E)) {
                Column(Modifier.padding(16.dp)) {
                    Text("潮汐   /   " + model.content.track, color = Color(0xFF9DE5D5), fontSize = 13.sp)
                    Text(
                        if (status.running) {
                            "任务进行中"
                        } else if (ready) {
                            "准备就绪"
                        } else {
                            "等待设置"
                        },
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    val hint =
                        when {
                            target == null -> "未找到小红书，请检查安装状态"
                            !status.connected -> "开启无障碍服务后即可开始"
                            status.running -> status.message
                            !ready -> "请先在词库中添加关键词"
                            else -> "持续浏览 · 可在悬浮窗暂停或结束"
                        }
                    Text(hint, color = Color(0xFFD3DDE4), fontSize = 13.sp)
                }
            }
            if (status.running) {
                TideButton("结束任务", kind = Kind.DANGER, onClick = WatchService::stopCheck)
            } else {
                if (status.message.contains("已上滑")) {
                    Text(status.message, color = Ink2, fontSize = 13.sp)
                }
                if (!status.connected) {
                    TideButton("开启无障碍服务") { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                }
                TideCard {
                    Text("内容来源", fontWeight = FontWeight.Bold)
                    TideSegmented(listOf("首页推荐", "关键词搜索"), source) { source = it }
                    if (source == 1) {
                        TrackPicker(model, model.content.track, dropdown = true) { index = 0 }
                        if (terms.size > 1) {
                            ToggleRow("自动轮换搜索词", rotate) { rotate = it }
                            if (rotate) {
                                TideRow("切换间隔", "每 $every 篇")
                                StrategySlider(
                                    every.toFloat(),
                                    { every = it.toInt() },
                                    valueRange = 1f..20f,
                                )
                                Text("连续三次找不到新笔记时也会切换。", color = Ink2, fontSize = 12.sp)
                            }
                        }
                        KeywordPicker(terms, term) { index = it }
                    }
                }
                TideCard {
                    Text("浏览模式", fontWeight = FontWeight.Bold)
                    TideSegmented(listOf("混合浏览", "只看视频", "只看图文"), mode) { mode = it }
                    Text("观看方式", fontWeight = FontWeight.Bold)
                    StrategySummary("图文", "每张 2–6 秒 · " + listOf("随机", "$imageRatio%", "全部")[photos])
                    StrategySummary("视频", "最长 $cap 秒 · " + listOf("按节奏", "$videoRatio%", "播完")[movies])
                    StrategySummary("评论阅读", if (depth == 0) "关闭" else "图文最多 $depth 屏 · 视频最多 ${minOf(depth, 3)} 屏")
                }
                ExpandableCard("高级配置", if (mode == 0) "封面比例 · 视频 $share%" else "观看方式与评论") {
                    if (mode == 0) {
                        TideRow("封面选取偏好", "视频 $share% · 图文 ${100 - share}%")
                        StrategySlider(
                            share.toFloat(),
                            { share = it.toInt() },
                            valueRange = 0f..100f,
                        )
                    }
                    TideRow("图文浏览方式", "每张 2–6 秒")
                    TideSegmented(listOf("随机", "按比例", "全部"), photos) { photos = it }
                    TideRow("视频观看方式", "最长 $cap 秒")
                    TideSegmented(listOf("按节奏", "按比例", "播完"), movies) { movies = it }
                    TideRow("评论阅读", if (depth == 0) "关闭" else "最多 $depth 屏")
                    Text("长正文单独阅读，不占评论屏数。评论一屏能看完就不再上滑。", color = Ink2, fontSize = 12.sp)
                    StrategySlider(
                        depth.toFloat(),
                        { depth = it.toInt() },
                        valueRange = 0f..8f,
                        steps = 7,
                    )
                    TideRow("单条视频等待上限", "$cap 秒")
                    StrategySlider(cap.toFloat(), { cap = it.toInt() }, valueRange = 15f..600f)
                    if (movies == 1) {
                        TideRow("视频观看比例", "$videoRatio%")
                        StrategySlider(
                            videoRatio.toFloat(),
                            { videoRatio = it.toInt() },
                            valueRange = 20f..100f,
                        )
                    }
                    if (photos == 1) {
                        TideRow("图文浏览比例", "$imageRatio%")
                        StrategySlider(
                            imageRatio.toFloat(),
                            { imageRatio = it.toInt() },
                            valueRange = 25f..100f,
                        )
                    }
                    if (depth > 0) {
                        TideRow("每屏评论停留", "${dwell / 10f} 秒")
                        StrategySlider(
                            dwell.toFloat(),
                            { dwell = it.toInt() },
                            valueRange = 10f..100f,
                        )
                    }
                    Text("未确认播完时不计入完整观看。评论入口不明确时跳过。", color = Ink2, fontSize = 12.sp)
                }
                val summary =
                    when {
                        !rules.unlocked || (!like && !collect) -> "已关闭"
                        vision -> "只读测试"
                        rules.automatic -> "自动 · 阅读完成后"
                        else -> "逐项确认"
                    }
                ExpandableCard("互动设置", summary) {
                    val today = ledger.today()
                    TideRow("今日已确认", "点赞 ${today.likes} · 收藏 ${today.saves}")
                    if (today.unknownLikes + today.unknownSaves > 0) {
                        TideRow("结果未知 · 已占额度", "点赞 ${today.unknownLikes} · 收藏 ${today.unknownSaves}")
                    }
                    ToggleRow("允许本次任务互动", rules.unlocked) {
                        rules = rules.copy(unlocked = it, automatic = false)
                    }
                    if (rules.unlocked) {
                        ToggleRow("点赞", like) { like = it }
                        ToggleRow("收藏", collect) { collect = it }
                        ToggleRow("只读测试 · 不点击", vision) {
                            vision = it
                            rules = rules.copy(automatic = false)
                        }
                        if (vision) {
                            Text("只读模式记录按钮状态，不执行点赞或收藏。", color = Ink2, fontSize = 12.sp)
                        }
                        supplement?.let {
                            Text("本地补充包 · ${it.name} · ${it.related.size} 个关联词", color = Ink2, fontSize = 12.sp)
                        }
                        InteractionOptions(rules, vision) { rules = it }
                        if ((like || collect) && android.os.Build.VERSION.SDK_INT >= 34) {
                            if (!vision) {
                                ToggleRow("用图标复核点赞和收藏", rules.visualCheck) {
                                    rules = rules.copy(visualCheck = it)
                                }
                            }
                            Text(
                                "只读测试或图标复核会按需截取小红书窗口，本机分析爱心和星标，不保存或上传。",
                                color = Ink2,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
                ExpandableCard("人工接管", if (autoResume) "等待 $idle 秒自动恢复" else "关闭自动恢复") {
                    ToggleRow("停止触摸后自动继续", autoResume) { autoResume = it }
                    if (autoResume) {
                        TideRow("等待时间", "$idle 秒")
                        StrategySlider(idle.toFloat(), { idle = it.toInt() }, valueRange = 10f..120f)
                    }
                    Text("手动暂停后，点继续恢复。部分设备无法识别所有触摸。", color = Ink2, fontSize = 12.sp)
                }
            }
        }
        if (!status.running) {
            Column(
                Modifier.padding(horizontal = Gutter, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (error.isNotEmpty()) Text(error, color = Crimson)
                TideButton("开始持续浏览", enabled = ready) {
                    prefs.edit().putInt("source", source)
                        .putBoolean("likeEnabled", like).putBoolean("collectEnabled", collect)
                        .putBoolean("visualCheck", rules.visualCheck)
                        .putBoolean("heartVision", vision).putBoolean("fiveSeconds", rules.fiveSeconds)
                        .putBoolean("requireMatch", rules.requireMatch).putInt("cooldown", rules.cooldown)
                        .putBoolean("direct", rules.direct).putBoolean("combo", rules.combo)
                        .putInt("cooldownMax", rules.cooldownMax)
                        .putInt("likePercent", rules.likePercent).putInt("favoritePercent", rules.favoritePercent)
                        .putInt("likeLimit", rules.likeLimit).putInt("favoriteLimit", rules.favoriteLimit)
                        .putInt("share", share).putInt("mode", mode).putInt("cap", cap).putInt("dwell", dwell)
                        .putInt("videoRatio", videoRatio).putInt("imageRatio", imageRatio)
                        .putInt("photos", photos).putInt("movies", movies).putInt("segments", depth)
                        .putBoolean("rotate", rotate).putInt("every", every)
                        .putBoolean("automatic", autoResume).putInt("idle", idle).apply()
                    val config =
                        model.snapshot().copy(
                            interactions =
                                rules.copy(
                                    terms = terms,
                                    excluded = model.library.excluded,
                                    supplement = supplement,
                                ),
                            likeEnabled = rules.unlocked && like,
                            favoriteEnabled = rules.unlocked && collect,
                            heartVision = rules.unlocked && vision,
                            searchTerm = term,
                            rotationTerms = if (rotate && source == 1) terms else emptyList(),
                            rotateEvery = every,
                            resumeSeconds = if (autoResume) idle else 0,
                            mode = mode,
                            videoShare = share,
                            videoCap = cap,
                            commentMs = dwell * 100L,
                            continuous = true,
                            allImages = photos != 0,
                            fullVideo = movies != 0,
                            imagePercent = if (photos == 1) imageRatio else 0,
                            videoPercent = if (movies == 1) videoRatio else 0,
                            commentDepth = depth,
                        )
                    runCatching {
                        val intent =
                            if (source == 0) {
                                requireNotNull(target)
                            } else {
                                val uri =
                                    Uri.parse(
                                        "xhsdiscover://search/result",
                                    ).buildUpon().appendQueryParameter("keyword", term).build()
                                Intent(Intent.ACTION_VIEW, uri).setPackage(PageRecognizer.TARGET)
                            }
                        context.startActivity(intent)
                        rules = rules.copy(unlocked = false, automatic = false)
                        WatchService.begin(config)
                    }.onFailure { error = "无法打开小红书，请检查启动权限" }
                }
                Text("遇到验证或无法确认的页面时暂停操作", color = Ink2, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun StrategySummary(
    label: String,
    value: String,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 13.sp, color = Ink)
        Text(value, fontSize = 12.sp, color = Ink2)
    }
}

@Composable
private fun ExpandableCard(
    title: String,
    summary: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val state = rememberAccordionState(expanded, onExpandedChange = { expanded = it })
    val angle by animateFloatAsState(if (expanded) 180f else 0f, label = "展开指示")
    Surface(shape = RoundedCornerShape(18.dp), color = Color.White, border = BorderStroke(1.dp, Line)) {
        Accordion(
            state = state,
            headerContent = {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(16.dp, 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        summary,
                        Modifier.weight(1f),
                        color = Ink2,
                        fontSize = 12.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                    )
                    Canvas(Modifier.size(20.dp).rotate(angle)) {
                        val point = Offset(center.x, size.height * 0.64f)
                        for (x in listOf(0.24f, 0.76f)) {
                            drawLine(
                                if (expanded) Teal else Ink2,
                                Offset(size.width * x, size.height * 0.38f),
                                point,
                                2.dp.toPx(),
                                StrokeCap.Round,
                            )
                        }
                    }
                }
            },
            bodyContent = {
                Column(
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(Gap),
                    content = content,
                )
            },
        )
    }
}

@Composable
private fun InteractionOptions(
    rules: InteractionRules,
    preview: Boolean,
    update: (InteractionRules) -> Unit,
) {
    ToggleRow("看满 5 秒", rules.fiveSeconds) { update(rules.copy(fiveSeconds = it)) }
    ToggleRow("只与赛道相关的作品互动", rules.requireMatch) { update(rules.copy(requireMatch = it)) }
    if (rules.requireMatch) {
        Text("根据当前赛道和关键词自动联想，匹配封面和正文。排除词优先。", color = Ink2, fontSize = 12.sp)
    }
    if (!preview) ToggleRow("本次自动互动", rules.automatic) { update(rules.copy(automatic = it)) }
    if (rules.automatic || preview) {
        TideSegmented(listOf("达标直点", "概率抽样"), if (rules.direct) 0 else 1) { update(rules.copy(direct = it == 0)) }
        if (!preview) {
            Text("阅读结束后可能直接点赞或收藏，不再逐篇询问。平台可能限制账号。", color = Crimson, fontSize = 12.sp)
        }
        if (!rules.direct) {
            InteractionValue("点赞概率", rules.likePercent, 0f..100f, "%") { update(rules.copy(likePercent = it)) }
            InteractionValue("收藏概率", rules.favoritePercent, 0f..100f, "%") { update(rules.copy(favoritePercent = it)) }
        }
    } else {
        Text("阅读后在悬浮窗逐项确认，5 秒未操作则跳过。", color = Ink2, fontSize = 12.sp)
    }
    ToggleRow("同篇先赞后藏", rules.combo) { update(rules.copy(combo = it)) }
    InteractionValue("跨篇最短冷却", rules.cooldown, 10f..300f, " 秒") {
        update(rules.copy(cooldown = it, cooldownMax = maxOf(it, rules.cooldownMax)))
    }
    InteractionValue("跨篇最长冷却", rules.cooldownMax, 10f..300f, " 秒") {
        update(rules.copy(cooldownMax = it, cooldown = minOf(it, rules.cooldown)))
    }
    Text("仅按平均冷却估算，每小时最多约 ${rules.hourlySlots()} 篇。实际还受阅读时长、匹配和额度限制。", fontSize = 12.sp, color = Ink2)
    InteractionValue("每日点赞上限", rules.likeLimit, 0f..100f, " 次") { update(rules.copy(likeLimit = it)) }
    InteractionValue("每日收藏上限", rules.favoriteLimit, 0f..100f, " 次") { update(rules.copy(favoriteLimit = it)) }
}

@Composable
private fun InteractionValue(
    name: String,
    value: Int,
    range: ClosedFloatingPointRange<Float>,
    suffix: String,
    update: (Int) -> Unit,
) {
    TideRow(name, "$value$suffix")
    StrategySlider(value.toFloat(), { update(it.toInt()) }, valueRange = range)
}
