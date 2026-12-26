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

internal data class SettingsUiState(val quiet: Boolean = true, val remote: Boolean = false)

@Composable
internal fun SettingsScreen(
    model: DemoModel,
    open: (Page) -> Unit = {},
) {
    val settings = model.settings
    val status by com.tide.watch.service.WatchService.status.collectAsState()
    TideCard {
        Text("安全", fontWeight = FontWeight.Bold)
        TideRow(
            "浏览时长",
            if (model.pace.limits) "每日 ${model.pace.dailyHours} 小时 · 每小时 ${model.pace.hourlyMinutes} 分钟" else "不限时长",
        ) {
            open(Page.PACE)
        }
        ToggleRow("夜间静默 23:00–07:00", settings.quiet) { model.settings = settings.copy(quiet = it) }
        TideRow("权限与设备", "查看") { open(Page.DEVICE) }
    }
    TideCard {
        Text("数据", fontWeight = FontWeight.Bold)
        TideRow("日志保留", "30 天") { open(Page.LOG) }
        TideRow("自动截图", "未启用")
        TideRow("仅本机存储", "已开启")
    }
    TideButton(
        if (status.running) "立即结束任务" else "当前无任务",
        kind = Kind.DANGER,
        enabled = status.running,
    ) {
        com.tide.watch.service.WatchService.stopCheck()
    }
    TideCard {
        listOf(
            Page.CHECK,
            Page.CONTENT,
            Page.PACE,
            Page.SEARCH,
            Page.STATS,
            Page.WORDS,
        ).forEach {
                page ->
            TideRow(page.title, "") { open(page) }
        }
    }
    Text("潮汐 · 个人自用 · 仅本机运行", color = Ink2, fontSize = 12.sp)
}

@Preview(showBackground = true)
@Composable
private fun SettingsPreview() {
    TideTheme { Column { SettingsScreen(DemoModel()) } }
}
