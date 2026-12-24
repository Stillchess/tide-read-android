package com.tide.watch.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.*
import com.tide.watch.ui.components.*
import com.tide.watch.ui.theme.*

internal data class StatsUiState(val bars: List<Float> = listOf(0.48f, 0.68f, 0.56f, 0.85f, 0.74f, 0.92f, 0.62f))

@Composable
internal fun StatsScreen() {
    val state = StatsUiState()
    Text("近 7 日", color = Ink2)
    Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
        TideCard(Modifier.weight(1f)) { TideStat("总观看时长", "18.4 h") }
        TideCard(Modifier.weight(1f)) { TideStat("滑动次数", "2,614") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
        TideCard(Modifier.weight(1f)) { TideStat("平均停留", "9.2 s") }
        TideCard(Modifier.weight(1f)) { TideStat("异常自动恢复", "31") }
    }
    TideCard {
        TideRow("每日观看时长", "小时")
        Row(verticalAlignment = Alignment.Bottom) {
            state.bars.forEachIndexed { i, f ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val tint = if (i == state.bars.lastIndex) Crimson else Line
                    Box(Modifier.width(22.dp).height((120 * f).dp).background(tint, RoundedCornerShape(5.dp)))
                    Text((16 + i).toString(), fontSize = 12.sp, color = Ink2)
                }
            }
        }
    }
    TideCard {
        TideRow("内容类型分布", "7 日")
        LinearProgressIndicator(progress = {
            0.61f
        }, modifier = Modifier.fillMaxWidth().height(10.dp), color = Crimson, trackColor = Teal)
        TideRow("视频 61%", "图文 39%")
    }
    TideBanner("效果说明\n只统计行为数据，不承诺流量结果。")
}

@Preview(showBackground = true)
@Composable
private fun StatsPreview() {
    TideTheme { Column { StatsScreen() } }
}
