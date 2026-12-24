package com.tide.watch.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.*
import com.tide.watch.navigation.Page
import com.tide.watch.ui.components.*
import com.tide.watch.ui.theme.*

internal data class SettingsUiState(val limit: Boolean = true, val quiet: Boolean = true, val remote: Boolean = false)

@Composable
internal fun SettingsScreen(
    model: DemoModel,
    open: (Page) -> Unit = {},
) {
    val settings = model.settings
    TideCard {
        Text("安全", fontWeight = FontWeight.Bold)
        ToggleRow("超限自动停止", settings.limit) { model.settings = settings.copy(limit = it) }
        ToggleRow("夜间静默 23:00–07:00", settings.quiet) { model.settings = settings.copy(quiet = it) }
        ToggleRow("远程熔断", settings.remote) { model.settings = settings.copy(remote = it) }
    }
    TideCard {
        Text("数据", fontWeight = FontWeight.Bold)
        TideRow("日志保留", "30 天") { open(Page.LOG) }
        ToggleRow("异常截图留证（脱敏）", model.errors.screenshot) { model.errors = model.errors.copy(screenshot = it) }
        TideRow("仅本机存储", "已开启")
    }
    TideButton(
        if (model.run == RunUiState.ENDED) "已停止所有任务" else "紧急停止所有任务",
        kind = Kind.DANGER,
        enabled = model.run != RunUiState.ENDED,
    ) {
        com.tide.watch.service.WatchService.stopCheck()
        model.run = RunUiState.ENDED
    }
    TideCard {
        listOf(
            Page.CHECK,
            Page.DEVICE,
            Page.OVERLAY,
            Page.SEARCH,
            Page.ERRORS,
            Page.STATS,
            Page.WORDS,
            Page.RUN,
        ).forEach {
                page ->
            TideRow(page.title, "") { open(page) }
        }
    }
    Text("潮汐 0.3.0 · 仅本机运行 · 内部自用", color = Ink2, fontSize = 12.sp)
}

@Preview(showBackground = true)
@Composable
private fun SettingsPreview() {
    TideTheme { Column { SettingsScreen(DemoModel()) } }
}
