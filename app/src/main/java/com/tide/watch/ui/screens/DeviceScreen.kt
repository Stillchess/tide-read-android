package com.tide.watch.ui.screens

import android.os.Build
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

internal data class DeviceUiState(val name: String = Build.MODEL, val version: String = Build.VERSION.RELEASE)

@Composable
internal fun DeviceScreen(model: DemoModel) {
    val device = DeviceUiState()
    TideCard {
        Text(device.name, style = Heading)
        Text("Android ${device.version}", color = Ink2)
        TideRow("已连接", "2 小时 14 分")
        TideRow("电量 / 温度", "78% · 37℃")
        TidePill("ADB 在线 · 演示", Tone.OK)
    }
    TideCard {
        TideRow("@潮汐笔记", "健康")
        TideRow("垂直赛道", model.content.track)
        TideRow("今日", "2h14m / 4h")
        TideRow("登录态", "6 天前")
    }
    TideCard {
        TideRow("@潮汐好物", "未启用")
        TideButton("去启用", kind = Kind.GHOST, enabled = false) {}
    }
    TideBanner("当前仅支持单账号试点 · 账号和连接数据为示例")
}

@Preview(showBackground = true)
@Composable
private fun DevicePreview() {
    TideTheme { Column { DeviceScreen(DemoModel()) } }
}
