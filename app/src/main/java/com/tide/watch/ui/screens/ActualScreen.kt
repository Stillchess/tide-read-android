package com.tide.watch.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.*
import com.tide.watch.data.TaskEntity
import com.tide.watch.domain.*
import com.tide.watch.navigation.Page
import com.tide.watch.service.WatchService
import com.tide.watch.ui.components.*
import com.tide.watch.ui.theme.*
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
internal fun ActualScreen(
    model: DemoModel,
    weekly: Boolean,
    open: (Page) -> Unit,
) {
    val dao = model.local?.repository?.dao
    val flow = remember(dao) { dao?.actualTasks() }
    val rows = flow?.collectAsState(initial = emptyList())?.value.orEmpty()
    var today by remember { mutableStateOf(LocalDate.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30000L)
            today = LocalDate.now()
        }
    }
    val daily = rows.day(today)
    if (weekly) {
        val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
        val groups = days.map { rows.day(it) }
        Metrics(groups.flatten())
        Chart("每日浏览时长", groups.map { it.measured().seconds }, days.map { it.dayOfMonth.toString() })
    } else {
        Text("今日概览", style = Heading)
        Text("$today · 本机记录", color = Ink2, fontSize = 12.sp)
        Summary(model, daily, open)
        val actions =
            remember(dao, today) {
                dao?.realActions(today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
            }?.collectAsState(initial = emptyList())?.value.orEmpty()
        TideCard {
            TideRow("完成阅读", "图文 ${actions.count { it == "完成图文" }} · 视频 ${actions.count { it == "完成视频" }}")
            TideRow("确认翻页", "${actions.count { it == "图文翻页已确认" }} 次")
            TideRow("重新识别", "${actions.count { it.startsWith("恢复 ·") }} 次")
        }
        Metrics(daily)
        Shortcuts(open, model)
        val hours = daily.groupBy { Instant.ofEpochMilli(it.started).atZone(ZoneId.systemDefault()).hour }
        TideCard(Modifier.clickable { open(Page.STATS) }) {
            TideRow("今日节奏", "近 7 日 ›")
            Bars((0..23).map { hours[it].orEmpty().measured().seconds })
        }
    }
    TideBanner("按任务开始时间归档。滑动次数仅统计列表上滑，完成数从本版开始记录。仅统计本机任务。", Tone.OK)
    if (weekly) {
        rows.filter { it inWindow today }.take(20).forEach { row ->
            TideCard {
                TideRow(
                    Instant.ofEpochMilli(row.started).atZone(ZoneId.systemDefault()).toLocalDate().toString(),
                    row.state,
                )
                TideRow(elapsed(row.watchSeconds), "${row.swipes} 次")
            }
        }
    }
}

private infix fun TaskEntity.inWindow(today: LocalDate): Boolean {
    val date = Instant.ofEpochMilli(started).atZone(ZoneId.systemDefault()).toLocalDate()
    return date in today.minusDays(LOOKBACK)..today
}

private const val LOOKBACK = 6L

@Composable
private fun Summary(
    model: DemoModel,
    rows: List<TaskEntity>,
    open: (Page) -> Unit,
) {
    val status by WatchService.status.collectAsState()
    val limit = model.snapshot().dailyWatchLimitMin * 60L
    val used = rows.measured().seconds
    TideCard {
        TideRow("浏览状态", if (status.running) status.message else rows.firstOrNull()?.state ?: "今日未运行")
        Text(elapsed(used), style = Heading, fontSize = 40.sp)
        Text("今日浏览时长 · 剩余 ${elapsed((limit - used).coerceAtLeast(0))}", fontSize = 12.sp, color = Ink2)
        LinearProgressIndicator(
            progress = { (used.toFloat() / limit).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
        )
        if (status.running) {
            TideButton("结束任务", onClick = WatchService::stopCheck)
        } else {
            TideButton("开始任务") { open(Page.CHECK) }
        }
    }
}

@Composable
private fun Metrics(rows: List<TaskEntity>) {
    val measured = rows.measured()
    Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
        TideCard(Modifier.weight(1f)) { TideStat("滑动次数", measured.swipes.toString()) }
        TideCard(Modifier.weight(1f)) { TideStat("平均每次滑动耗时", measured.average) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
        TideCard(Modifier.weight(1f)) { TideStat("任务次数", measured.tasks.toString()) }
        TideCard(Modifier.weight(1f)) { TideStat("浏览时长", elapsed(measured.seconds)) }
    }
}

@Composable
private fun Chart(
    title: String,
    values: List<Long>,
    labels: List<String>,
) {
    TideCard {
        TideRow(title, "近 7 日")
        Bars(values)
        Row { labels.forEach { Text(it, Modifier.weight(1f), color = Ink2, fontSize = 12.sp) } }
    }
}

@Composable
private fun Bars(values: List<Long>) {
    val peak = values.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
        values.forEach {
            val tint = if (it == 0L) Line else Crimson
            Box(Modifier.weight(1f).height((3 + 60f * it / peak).dp).background(tint, RoundedCornerShape(3.dp)))
        }
    }
}

@Preview
@Composable
private fun ActualPreview() {
    TideTheme { Column { ActualScreen(DemoModel(), false) {} } }
}
