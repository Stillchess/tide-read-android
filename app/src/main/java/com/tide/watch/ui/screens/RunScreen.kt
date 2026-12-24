package com.tide.watch.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.*
import com.tide.watch.ui.components.*
import com.tide.watch.ui.theme.*

@Composable
internal fun RunScreen(
    model: DemoModel,
    back: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(Night)).systemBarsPadding()
            .verticalScroll(rememberScrollState()).padding(Gutter),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(back, contentPadding = PaddingValues(0.dp), modifier = Modifier.width(42.dp)) {
                Text("‹", color = Color.White, fontSize = 32.sp)
            }
            TidePill(model.run.label, if (model.run == RunUiState.RUNNING) Tone.RUN else Tone.OFF)
            Spacer(Modifier.weight(1f))
            Text("演示 · 任务 #A-1222", style = CodeStyle, color = Line)
        }
        Text("已运行", color = Line, fontSize = 13.sp)
        Text("01:42:18", style = Heading, fontSize = 48.sp, color = Color.White)
        Box(Modifier.size(170.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(6.dp)) {
                val ring = Stroke(9.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(Color.White.copy(alpha = 0.12f), style = ring)
                drawArc(Crimson, -90f, 360f * 0.42f, false, style = ring)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("42%", style = Heading, color = Color.White, fontSize = 36.sp)
                Text("今日额度已用", color = Line, fontSize = 12.sp)
            }
        }
        val word = model.library.words.firstOrNull()
        val action =
            when {
                model.run != RunUiState.RUNNING -> model.run.label
                word == null -> "当前 · 推荐页"
                else -> "当前 · 搜索「$word」· 视频 停留 12.4s"
            }
        Text(
            action,
            Modifier.fillMaxWidth().background(
                Color.White.copy(alpha = 0.09f),
                RoundedCornerShape(16.dp),
            ).padding(14.dp),
            Color.White,
            14.sp,
        )
        Actions()
        TideButton(
            if (model.run == RunUiState.RUNNING) {
                "暂停"
            } else if (model.run == RunUiState.ENDED) {
                "重新演示"
            } else {
                "继续"
            },
            kind = Kind.GHOST,
            onClick = model::toggle,
        )
        TideButton("熔断并停止", enabled = model.run != RunUiState.ENDED) {
            model.run = RunUiState.ENDED
            back()
        }
    }
}

@Composable
private fun Actions() {
    val rows =
        listOf(
            "14:32:07" to "滑动 0.62 屏 · 停留 8.6 秒",
            "14:31:58" to "恢复 关闭弹窗「青少年模式提示」",
            "14:31:40" to "图文 · 翻至第 3 张 · 每张 4.2 秒",
            "14:31:12" to "打开小红书 · 版本 8.61",
        )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        rows.forEach { (time, event) ->
            Row(Modifier.fillMaxWidth()) {
                Text(time, style = CodeStyle, color = Ink3)
                Text(event, Modifier.padding(start = 12.dp), Line, 13.sp)
            }
        }
    }
}

@Preview
@Composable
private fun RunPreview() {
    TideTheme { RunScreen(DemoModel()) {} }
}
