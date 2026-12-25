package com.tide.watch.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tide.watch.engine.PageRecognizer
import com.tide.watch.service.WatchService
import com.tide.watch.ui.components.*
import com.tide.watch.ui.theme.*

@Composable
internal fun CheckScreen(
    model: DemoModel,
    search: Boolean = false,
) {
    val context = LocalContext.current
    val status by WatchService.status.collectAsState()
    val target = remember(context) { context.packageManager.getLaunchIntentForPackage(PageRecognizer.TARGET) }
    val terms =
        remember(model.library.words) {
            model.library.words.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        }
    val prefs = remember(context) { context.getSharedPreferences("task_preferences", 0) }
    var source by rememberSaveable { mutableIntStateOf(if (search) 1 else prefs.getInt("source", 0)) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var photos by rememberSaveable { mutableIntStateOf(prefs.getInt("photos", if (model.pace.allImages) 2 else 0)) }
    var movies by rememberSaveable { mutableIntStateOf(prefs.getInt("movies", if (model.pace.fullVideo) 2 else 0)) }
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
    var automatic by rememberSaveable { mutableStateOf(prefs.getBoolean("automatic", false)) }
    var idle by rememberSaveable { mutableIntStateOf(prefs.getInt("idle", 25)) }
    var error by remember { mutableStateOf("") }
    val term = if (source == 0) "" else terms.getOrNull(index) ?: terms.firstOrNull().orEmpty()
    val ready = status.connected && target != null && (source == 0 || term.isNotBlank())
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = Color(0xFF17232E)) {
        Column(Modifier.padding(20.dp)) {
            Text("潮汐   /   " + model.content.track, color = Color(0xFF9DE5D5), fontSize = 13.sp)
            Text(
                if (status.running) {
                    "任务进行中"
                } else if (ready) {
                    "准备就绪"
                } else {
                    "等待设置"
                },
                modifier = Modifier.padding(vertical = 8.dp),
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
        return
    }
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
            TrackPicker(model, model.content.track) { index = 0 }
            if (terms.size > 1) {
                ToggleRow("自动轮换搜索词", rotate) { rotate = it }
                if (rotate) {
                    TideRow("切换间隔", "每 $every 篇")
                    androidx.compose.material3.Slider(every.toFloat(), { every = it.toInt() }, valueRange = 1f..20f)
                    Text("连续三次找不到新笔记时也会切换。", color = Ink2, fontSize = 12.sp)
                }
            }
            TideRow("本次搜索", term.ifEmpty { "词库为空" })
            if (terms.size > 1) {
                TideButton("换个关键词", kind = Kind.GHOST) { index = (index + 1) % terms.size }
            }
        }
    }
    TideCard {
        Text("浏览模式", fontWeight = FontWeight.Bold)
        TideSegmented(listOf("混合浏览", "只看视频", "只看图文"), mode) { mode = it }
        Text("观看方式", fontWeight = FontWeight.Bold)
        if (mode == 0) {
            TideRow("封面选取偏好", "视频 $share% · 图文 ${100 - share}%")
            androidx.compose.material3.Slider(share.toFloat(), { share = it.toInt() }, valueRange = 0f..100f)
        }
        TideRow("图文", "每张 2–6 秒")
        TideSegmented(listOf("随机", "按比例", "全部"), photos) { photos = it }
        TideRow("视频", "最长 $cap 秒")
        TideSegmented(listOf("按节奏", "按比例", "播完"), movies) { movies = it }
        TideRow("评论阅读", if (depth == 0) "关闭" else "图文最多 $depth 屏 · 视频最多 ${minOf(depth, 3)} 屏")
        Text("长正文单独阅读，不占评论屏数。评论一屏能看完就不再上滑。", color = Ink2, fontSize = 12.sp)
        androidx.compose.material3.Slider(depth.toFloat(), { depth = it.toInt() }, valueRange = 0f..8f, steps = 7)
    }
    TideCard {
        TideRow("单条视频等待上限", "$cap 秒")
        androidx.compose.material3.Slider(cap.toFloat(), { cap = it.toInt() }, valueRange = 15f..600f)
        if (movies == 1) {
            TideRow("视频观看比例", "$videoRatio%")
            androidx.compose.material3.Slider(videoRatio.toFloat(), { videoRatio = it.toInt() }, valueRange = 20f..100f)
        }
        if (photos == 1) {
            TideRow("图文浏览比例", "$imageRatio%")
            androidx.compose.material3.Slider(imageRatio.toFloat(), { imageRatio = it.toInt() }, valueRange = 25f..100f)
        }
        if (depth > 0) {
            TideRow("每屏评论停留", "${dwell / 10f} 秒")
            androidx.compose.material3.Slider(dwell.toFloat(), { dwell = it.toInt() }, valueRange = 10f..100f)
        }
        Text("未确认播完时不计入完整观看。评论入口不明确时跳过。", color = Ink2, fontSize = 12.sp)
    }
    TideCard {
        Text("人工接管", fontWeight = FontWeight.Bold)
        ToggleRow("停止触摸后自动继续", automatic) { automatic = it }
        if (automatic) {
            TideRow("等待时间", "$idle 秒")
            androidx.compose.material3.Slider(idle.toFloat(), { idle = it.toInt() }, valueRange = 10f..120f)
        }
        Text("手动暂停后，点继续恢复。部分设备无法识别所有触摸。", color = Ink2, fontSize = 12.sp)
    }
    if (error.isNotEmpty()) Text(error, color = Crimson)
    TideButton("开始持续浏览", enabled = ready) {
        prefs.edit().putInt("source", source)
            .putInt("share", share).putInt("mode", mode).putInt("cap", cap).putInt("dwell", dwell)
            .putInt("videoRatio", videoRatio).putInt("imageRatio", imageRatio)
            .putInt("photos", photos).putInt("movies", movies).putInt("segments", depth)
            .putBoolean("rotate", rotate).putInt("every", every)
            .putBoolean("automatic", automatic).putInt("idle", idle).apply()
        val config =
            model.snapshot().copy(
                searchTerm = term,
                rotationTerms = if (rotate && source == 1) terms else emptyList(),
                rotateEvery = every,
                resumeSeconds = if (automatic) idle else 0,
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
            WatchService.begin(config)
        }.onFailure { error = "无法打开小红书，请检查启动权限" }
    }
    Text("任务不限时长。遇到验证或无法确认的页面时暂停操作。", color = Ink2, fontSize = 12.sp)
}
