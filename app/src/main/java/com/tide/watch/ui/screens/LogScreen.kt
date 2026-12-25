package com.tide.watch.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.*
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
    val filters = listOf("全部", "滑动", "图文", "异常", "恢复")
    val rows =
        records.filter { state.filter == 0 || filters[state.filter] == it.kind }.map {
            listOf(
                clock.format(Instant.ofEpochMilli(it.time)),
                it.kind,
                if (it.action in
                    RunUiState.entries.map {
                            entry ->
                        entry.label
                    }
                ) {
                    "演示任务 · " + it.action
                } else {
                    it.action
                },
            )
        }
    Text("本机记录", fontSize = 13.sp, color = Ink2)
    TideSegmented(filters, state.filter) { state = LogUiState(it) }
    ExportLogs(rows) { state = state.copy(status = it) }
    Text(state.status.ifBlank { "日志保留 30 天 · 仅本机存储" }, color = Ink2, fontSize = 12.sp)
    if (rows.isEmpty()) TideEmpty("暂无记录")
    rows.forEach { (time, kind, detail) ->
        TideCard {
            TideRow(time, kind)
            Text(detail, color = Ink, fontSize = 13.sp)
        }
    }
}

@Composable
private fun ExportLogs(
    rows: List<List<String>>,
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
                                    rows.forEach { out.write(it.joinToString(",") + "\r\n") }
                                }
                            }.isSuccess
                        }
                    report(if (ok) "已导出本机日志" else "导出失败，请重新选择位置")
                }
            }
        }
    TideButton("导出 CSV", kind = Kind.GHOST, enabled = rows.isNotEmpty()) { export.launch("TIDE-log.csv") }
}

@Preview(showBackground = true)
@Composable
private fun LogPreview() {
    TideTheme { Column { LogScreen() } }
}
