package com.tide.watch.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.*
import com.tide.watch.data.ActionSummary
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
    var today by remember { mutableStateOf(LocalDate.now()) }
    val flow =
        remember(dao, today, weekly) {
            val firstDay = if (weekly) today.minusDays(LOOKBACK) else today
            dao?.actualTasks(firstDay.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
        }
    val rows = flow?.collectAsState(initial = emptyList())?.value.orEmpty()
    LaunchedEffect(Unit) {
        while (true) {
            delay(30000L)
            today = LocalDate.now()
        }
    }
    val daily = remember(rows, today) { rows.day(today) }
    if (weekly) {
        val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
        val groups = days.map { rows.day(it) }
        Metrics(groups.flatten())
        Chart("每日浏览时长", groups.map { it.measured().seconds }, days.map { it.dayOfMonth.toString() })
    } else {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("今日概览", style = Heading)
                Text("$today · 本机记录", color = Ink2, fontSize = 12.sp)
            }
            AccountBadge { open(Page.DEVICE) }
        }
        Summary(daily, model, open)
        val actions =
            remember(dao, today) {
                dao?.realActions(today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
            }?.collectAsState(initial = ActionSummary())?.value ?: ActionSummary()
        Surface(shape = RoundedCornerShape(18.dp), color = Teal2, border = BorderStroke(1.dp, Color(0xFFC6E2DA))) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                ActionLine("完成阅读", "图文 ${actions.images} · 视频 ${actions.videos}")
                ActionLine("确认翻页", "${actions.pages} 次")
                ActionLine("重新识别", "${actions.recoveries} 次")
            }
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
private fun ActionLine(
    label: String,
    value: String,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Color(0xFF135A4E), fontSize = 13.sp)
        Text(value, color = Teal, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
private fun Summary(
    rows: List<TaskEntity>,
    model: DemoModel,
    open: (Page) -> Unit,
) {
    val status by WatchService.status.collectAsState()
    val panel by WatchService.panel.collectAsState()
    val used = if (status.running) panel.used else rows.measured().seconds
    val phase =
        when {
            status.running && panel.paused -> "已暂停"
            status.running -> "运行中"
            rows.isEmpty() -> "今日未运行"
            else -> "已结束"
        }
    TideCard {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TidePill(
                phase,
                when {
                    !status.running -> Tone.OFF
                    panel.paused -> Tone.WARN
                    else -> Tone.RUN
                },
            )
            Text(
                if (status.running) status.message else "潮汐 · ${model.content.track}",
                Modifier.weight(1f),
                color = Ink2,
                fontSize = 12.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
            )
        }
        Text(elapsed(used), style = Heading, fontSize = 44.sp)
        val limit =
            if (status.running) {
                panel.dailyHours
            } else if (model.pace.limits) {
                model.pace.dailyHours
            } else {
                0
            }
        val hint = if (limit > 0) "每日上限 $limit 小时" else "不限时长"
        if (panel.likes + panel.saves > 0) {
            Text("本次已确认 · 点赞 ${panel.likes} · 收藏 ${panel.saves}", fontSize = 12.sp, color = Ink2)
        }
        Text("今日浏览时长 · $hint", fontSize = 12.sp, color = Ink2)
        if (limit > 0) {
            LinearProgressIndicator(progress = {
                (used / (limit * 3600f)).coerceIn(0f, 1f)
            }, modifier = Modifier.fillMaxWidth(), color = Crimson, trackColor = Line)
        }
        if (status.running) {
            Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                TideButton(
                    if (panel.paused) "继续" else "暂停",
                    Modifier.weight(1f),
                    kind = Kind.GHOST,
                    onClick = WatchService::pauseOrContinue,
                )
                TideButton("结束本次", Modifier.weight(1f), kind = Kind.DARK, onClick = WatchService::stopCheck)
            }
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
        TideCard(Modifier.weight(1f)) { TideStat("平均滑动耗时", measured.average) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
        TideCard(Modifier.weight(1f)) { TideStat("浏览时长", elapsed(measured.seconds)) }
        TideCard(Modifier.weight(1f)) { TideStat("任务次数", measured.tasks.toString()) }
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
