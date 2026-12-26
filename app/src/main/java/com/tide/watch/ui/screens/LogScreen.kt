package com.tide.watch.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.*
import com.tide.watch.data.AuditLogEntity
import com.tide.watch.ui.components.*
import com.tide.watch.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal data class LogUiState(val filter: Int = 0, val status: String = "")

@Composable
internal fun LogScreen(model: DemoModel = DemoModel()) {
    val records by model.logs.collectAsState(initial = emptyList())
    val clock = remember { DateTimeFormatter.ofPattern("MM-dd HH:mm:ss").withZone(ZoneId.systemDefault()) }
    var state by remember { mutableStateOf(LogUiState()) }
    val filters = remember { listOf("全部", "滑动", "图文", "异常", "恢复") }
    val rows =
        remember(records, state.filter) {
            if (state.filter == 0) records else records.filter { it.kind == filters[state.filter] }
        }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    Column(Modifier.padding(horizontal = Gutter), verticalArrangement = Arrangement.spacedBy(Gap)) {
        Text("本机记录", fontSize = 12.sp, color = Ink2)
        TideSegmented(filters, state.filter) {
            state = LogUiState(it)
            scope.launch { list.scrollToItem(0) }
        }
        ExportLogs(rows, clock) { state = state.copy(status = it) }
        Text(state.status.ifBlank { "日志保留 30 天 · 仅本机存储" }, color = Ink2, fontSize = 12.sp)
    }
    Surface(
        modifier = Modifier.padding(horizontal = Gutter, vertical = Gap),
        color = Color.White,
        shape = RoundedCornerShape(18.dp),
    ) {
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            if (rows.isEmpty()) item { TideEmpty("暂无记录") }
            items(rows, key = { it.id }) { row ->
                val time = remember(row.time, clock) { clock.format(Instant.ofEpochMilli(row.time)) }
                Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(time, style = CodeStyle, color = Ink2)
                        TidePill(
                            row.kind,
                            when (row.kind) {
                                "图文" -> Tone.INFO
                                "异常" -> Tone.RED
                                "恢复" -> Tone.OK
                                else -> Tone.OFF
                            },
                        )
                    }
                    Text(row.detail(), color = Ink, fontSize = 13.sp)
                }
                HorizontalDivider(color = Line)
            }
        }
    }
}

private fun AuditLogEntity.detail() = if (RunUiState.entries.any { it.label == action }) "演示任务 · $action" else action

@Composable
private fun ExportLogs(
    rows: List<AuditLogEntity>,
    clock: DateTimeFormatter,
    report: (String) -> Unit,
) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    val export =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            if (uri != null) {
                scope.launch {
                    val ok =
                        withContext(Dispatchers.IO) {
                            runCatching {
                                checkNotNull(resolver.openOutputStream(uri)).bufferedWriter().use { out ->
                                    out.write("\uFEFF时间,类型,详情\r\n")
                                    rows.forEach { row ->
                                        val time = clock.format(Instant.ofEpochMilli(row.time))
                                        out.write("$time,${row.kind},${row.detail()}\r\n")
                                    }
                                }
                            }.isSuccess
                        }
                    report(if (ok) "已导出本机日志" else "导出失败，请重新选择位置")
                }
            }
        }
    TideButton("导出 CSV", kind = Kind.GHOST, small = true, enabled = rows.isNotEmpty()) { export.launch("TIDE-log.csv") }
}

@Preview(showBackground = true)
@Composable
private fun LogPreview() {
    TideTheme { Column { LogScreen() } }
}
