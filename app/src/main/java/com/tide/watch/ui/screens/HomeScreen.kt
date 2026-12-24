package com.tide.watch.ui.screens
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.*
import com.tide.watch.navigation.Page
import com.tide.watch.ui.components.*
import com.tide.watch.ui.theme.*

internal data class HomeUiState(val watched: Int = 134, val limit: Int = 240, val swipes: Int = 312)

@Composable
internal fun HomeScreen(
    open: (Page) -> Unit,
    model: DemoModel = DemoModel(),
    state: HomeUiState = HomeUiState(),
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("下午好，阿达", style = Heading)
            Text("12月22日 周二 · 小红书 8.61", color = Ink2, fontSize = 12.sp)
        }
        Box(
            Modifier.size(40.dp).background(Crimson2, CircleShape).clickable {
                open(Page.SETTINGS)
            },
            contentAlignment = Alignment.Center,
        ) {
            Text("达", color = Crimson)
        }
    }
    SessionCard(state, model) { open(Page.RUN) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TideCard(Modifier.weight(1f)) { TideStat("滑动次数", state.swipes.toString()) }
        TideCard(Modifier.weight(1f)) { TideStat("平均停留", "9.4 s") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TideCard(Modifier.weight(1f)) { TideStat("异常恢复", "2") }
        TideCard(Modifier.weight(1f)) { TideStat("今日剩余额度", duration(state.limit - state.watched)) }
    }
    Shortcuts(open, model)
    Rhythm { open(Page.STATS) }
}

@Composable
internal fun Shortcuts(
    open: (Page) -> Unit,
    model: DemoModel,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val items =
            listOf(
                Triple("赛道与关键词", "${model.content.track} · ${model.library.words.size} 个词", Page.CONTENT),
                Triple("节奏与上限", "${model.pace.mode}档", Page.PACE),
                Triple("账号与设备", "这台手机", Page.DEVICE),
            )
        items.forEach { (label, value, page) ->
            Surface(
                onClick = { open(page) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Line),
            ) {
                Column(Modifier.padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 18.sp)
                    Text(value, fontSize = 10.sp, color = Ink2, lineHeight = 16.sp)
                }
            }
        }
    }
}

@Composable
private fun Rhythm(open: () -> Unit) {
    TideCard(Modifier.clickable(onClick = open)) {
        Row {
            Text("今日节奏", Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("每小时观看分钟", color = Ink2, fontSize = 12.sp)
        }
        val bars = listOf(4, 4, 4, 4, 4, 4, 4, 12, 38, 66, 84, 72, 54, 60, 96, 86, 70, 62, 48, 34, 8, 4, 4, 4)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
            bars.forEachIndexed { i, percent ->
                val tint = if (i in 14..15) Crimson else Color(0xFFDDE3DF)
                Box(Modifier.weight(1f).height((percent * 0.46f).dp).background(tint, RoundedCornerShape(2.dp)))
            }
        }
    }
}

private const val MINUTES_PER_HOUR = 60

internal fun duration(minutes: Int) = "${minutes / MINUTES_PER_HOUR}h${minutes % MINUTES_PER_HOUR}m"

@Composable
private fun SessionCard(
    state: HomeUiState,
    model: DemoModel,
    details: () -> Unit,
) {
    val paused = model.run == RunUiState.PAUSED
    val ended = model.run == RunUiState.ENDED
    TideCard(Modifier.clickable(onClick = details)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TidePill(model.run.label, if (ended || paused) Tone.OFF else Tone.RUN)
            Text("  @潮汐笔记 · ${model.content.track}", Modifier.weight(1f), Ink2, 12.sp)
            Text("演示数据  ›", color = Amber, fontSize = 11.sp)
        }
        val unit = SpanStyle(color = Ink3, fontSize = 22.sp, fontWeight = FontWeight.Normal)
        Text(
            buildAnnotatedString {
                append((state.watched / MINUTES_PER_HOUR).toString())
                withStyle(unit) { append("h") }
                append((state.watched % MINUTES_PER_HOUR).toString())
                withStyle(unit) { append("m") }
            },
            style = Heading,
            fontSize = 46.sp,
        )
        Text("今日观看 · 上限 4 小时", color = Ink2, fontSize = 12.sp)
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Line)) {
            val ratio = state.watched.toFloat() / state.limit
            Box(Modifier.fillMaxWidth(ratio).fillMaxHeight().background(Crimson, CircleShape))
        }
        if (ended) {
            TideButton("重新演示", small = true) {
                model.toggle()
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                TideButton(if (paused) "继续" else "暂停", Modifier.weight(1f), Kind.GHOST, true) { model.toggle() }
                TideButton("结束本次", Modifier.weight(1f), Kind.DARK, true) { model.run = RunUiState.ENDED }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomePreview() {
    TideTheme { Column(Modifier.padding(Gutter)) { HomeScreen({}) } }
}
