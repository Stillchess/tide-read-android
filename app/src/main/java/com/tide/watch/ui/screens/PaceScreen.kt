package com.tide.watch.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.*
import com.tide.watch.ui.components.*
import com.tide.watch.ui.theme.*

@Composable
internal fun PaceScreen(
    model: DemoModel,
    back: () -> Unit,
) {
    val presets = listOf("温和", "标准", "活跃")
    var mode by rememberSaveable { mutableStateOf(model.pace.mode) }
    var low by rememberSaveable { mutableFloatStateOf(model.pace.low) }
    var high by rememberSaveable { mutableFloatStateOf(model.pace.high) }
    var auto by rememberSaveable { mutableStateOf(model.pace.auto) }
    var images by rememberSaveable { mutableStateOf(model.pace.allImages) }
    var video by rememberSaveable { mutableStateOf(model.pace.fullVideo) }
    var limits by rememberSaveable { mutableStateOf(model.pace.limits) }
    var daily by rememberSaveable { mutableIntStateOf(model.pace.dailyHours) }
    var hourly by rememberSaveable { mutableIntStateOf(model.pace.hourlyMinutes) }
    EditorHeader("浏览节奏", back, "保存") {
        model.pace = PaceUiState(mode, low, high, auto, images, video, limits, daily, hourly)
        back()
    }
    TideSegmented(presets, presets.indexOf(mode)) {
        mode = presets[it]
        low = listOf(8f, 3f, 3f)[it]
        high = listOf(20f, 15f, 10f)[it]
    }
    TideCard {
        Text("观看节奏", fontWeight = FontWeight.Bold)
        TideRow(if (video) "视频备用停留" else "视频单次停留", "${low.toInt()} – ${high.toInt()} 秒")
        StrategyRange(
            value = low..high,
            onValueChange = {
                low = it.start
                high = it.endInclusive.coerceAtLeast(5f)
            },
            valueRange = 3f..30f,
            steps = 26,
        )
        TideRow("视频最短观看", "5 秒")
        TideRow("滑动间隔", "1.5 – 4 秒")
        TideRow("图文翻页", if (images) "翻到末页 · 每张 2 – 6 秒" else "1 – 4 张 · 每张 2 – 6 秒")
        ToggleRow("图文翻到最后一张", images) { images = it }
        ToggleRow("视频播放到结尾", video) { video = it }
        Text("任务页可覆盖这里的默认策略。单条视频的等待时间可在任务页设置。", style = MaterialTheme.typography.bodySmall)
        TideRow("无法确认播放进度", "不计入完成")
    }
    TideCard {
        ToggleRow("启用观看上限", limits) { limits = it }
        if (limits) {
            TideRow("单日观看", "$daily 小时")
            StrategySlider(daily.toFloat(), { daily = kotlin.math.round(it).toInt() }, valueRange = 1f..8f, steps = 6)
            TideRow("每小时最多", "$hourly 分钟")
            StrategySlider(
                hourly.toFloat(),
                { hourly = kotlin.math.round(it).toInt() },
                valueRange = 10f..60f,
                steps = 49,
            )
            Text("按本地自然日和整点小时累计观看时间，达到任一上限自动停止。保存后下次任务生效。", color = Ink2, fontSize = 12.sp)
        } else {
            TideRow("任务时长", "不限时长")
        }
        TideRow("夜间静默", if (model.settings.quiet) "23:00 – 07:00" else "未开启")
    }
}

@Preview(showBackground = true)
@Composable
private fun PacePreview() {
    TideTheme { Column { PaceScreen(DemoModel()) {} } }
}
