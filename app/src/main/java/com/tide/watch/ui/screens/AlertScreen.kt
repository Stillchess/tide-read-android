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

internal data class AlertUiState(val title: String, val message: String, val action: String, val page: Page)

@Composable
internal fun AlertScreen(
    model: DemoModel,
    open: (Page) -> Unit = {},
) {
    val items =
        listOf(
            AlertUiState("小红书版本更新 8.61 → 8.62", "检测到新版本，页面选择器可能失效。已暂停新建任务，现有任务继续运行。", "查看适配建议", Page.CHECK),
            AlertUiState("停留时长分布偏移", "今日平均停留 9.4 秒，较近 7 日均值高 42%。建议检查节奏配置是否被改动。", "查看详情", Page.PACE),
            AlertUiState("登录态即将过期", "上次登录 6 天前，可能需要重新验证。任务已暂停等待处理。", "查看账号", Page.DEVICE),
            AlertUiState("设备离线已恢复", "14:05 断连 3 分钟，ADB 已自动重连，任务未中断。", "", Page.DEVICE),
        )
    TidePill(if (model.pending) "1 条待处理" else "全部已处理", if (model.pending) Tone.WARN else Tone.OK)
    items.forEachIndexed { i, item ->
        TideCard {
            val resolved = i == items.lastIndex || (i == 0 && !model.pending)
            Row(verticalAlignment = Alignment.CenterVertically) {
                when {
                    resolved -> TidePill(if (i == 0) "已忽略" else "已恢复", Tone.OK)
                    i == 0 -> TidePill("高", Tone.RED)
                    else -> TidePill("中", Tone.WARN)
                }
                Text(item.title, Modifier.padding(start = 8.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Text(item.message, color = Ink2, fontSize = 13.sp, lineHeight = 20.sp)
            if (!resolved) {
                Row {
                    TextButton({ open(item.page) }) { Text(item.action) }
                    if (i == 0) TextButton({ model.pending = false }) { Text("忽略", color = Ink2) }
                }
            }
        }
    }
    Text("演示告警 · 不对外发送", color = Ink2, fontSize = 12.sp)
}

@Preview(showBackground = true)
@Composable
private fun AlertPreview() {
    TideTheme { Column { AlertScreen(DemoModel()) } }
}
