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
    val target = context.packageManager.getLaunchIntentForPackage(PageRecognizer.TARGET)
    val terms = model.library.words.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val prefs = context.getSharedPreferences("task_preferences", 0)
    var source by rememberSaveable { mutableIntStateOf(if (search) 1 else 0) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var photos by rememberSaveable { mutableIntStateOf(prefs.getInt("photos", if (model.pace.allImages) 2 else 0)) }
    var movies by rememberSaveable { mutableIntStateOf(prefs.getInt("movies", if (model.pace.fullVideo) 2 else 0)) }
    var depth by rememberSaveable { mutableIntStateOf(prefs.getInt("depth", 0)) }
    var mode by rememberSaveable { mutableIntStateOf(prefs.getInt("mode", 0)) }
    var cap by rememberSaveable { mutableIntStateOf(prefs.getInt("cap", 180)) }
    var imageRatio by rememberSaveable { mutableIntStateOf(prefs.getInt("imageRatio", 50)) }
    var videoRatio by rememberSaveable { mutableIntStateOf(prefs.getInt("videoRatio", 80)) }
    var dwell by rememberSaveable { mutableIntStateOf(prefs.getInt("dwell", 35)) }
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
        TideRow("图文", "每张 2–6 秒")
        TideSegmented(listOf("随机", "按比例", "全部"), photos) { photos = it }
        TideRow("视频", "最长 $cap 秒")
        TideSegmented(listOf("按节奏", "按比例", "播完"), movies) { movies = it }
        TideRow("图文评论", "最多上滑")
        TideSegmented(listOf("关闭", "2 次", "4 次", "8 次"), depth) { depth = it }
    }
    TideCard {
        TideRow("视频时长上限", "$cap 秒")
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
            TideRow("每段评论停留", "${dwell / 10f} 秒")
            androidx.compose.material3.Slider(dwell.toFloat(), { dwell = it.toInt() }, valueRange = 10f..100f)
        }
        Text("视频进度不可读时按节奏停留，返回列表后继续。", color = Ink2, fontSize = 12.sp)
    }
    if (error.isNotEmpty()) Text(error, color = Crimson)
    TideButton("开始持续浏览", enabled = ready) {
        prefs.edit().putInt("mode", mode).putInt("cap", cap).putInt("dwell", dwell)
            .putInt("videoRatio", videoRatio).putInt("imageRatio", imageRatio).apply()
        prefs.edit().putInt("photos", photos).putInt("movies", movies).putInt("depth", depth).apply()
        val config =
            model.snapshot().copy(
                searchTerm = term,
                mode = mode,
                videoCap = cap,
                commentMs = dwell * 100L,
                continuous = true,
                allImages = photos != 0,
                fullVideo = movies != 0,
                imagePercent = if (photos == 1) imageRatio else 0,
                videoPercent = if (movies == 1) videoRatio else 0,
                commentDepth = listOf(0, 2, 4, 8)[depth],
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
    Text("达到使用上限、出现验证或页面无法确认时自动停止。", color = Ink2, fontSize = 12.sp)
}
