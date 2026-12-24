package com.tide.watch.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.tide.watch.service.TidePanel
import com.tide.watch.service.WatchService
import com.tide.watch.ui.theme.Night

@Composable
internal fun OverlayScreen(back: () -> Unit = {}) {
    val state by WatchService.panel.collectAsState()
    var ball by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(Night)).systemBarsPadding().padding(10.dp)) {
        Column(Modifier.padding(16.dp)) {
            androidx.compose.material3.TextButton(back) { Text("‹  返回潮汐", color = Color.White) }
            Text("悬浮窗预览", color = Color.White)
            Text("实际悬浮窗显示在小红书界面上。此处仅预览收起和展开。", color = Color.LightGray)
        }
        val layout =
            if (ball) {
                Modifier.align(Alignment.CenterEnd).padding(end = 56.dp).size(56.dp)
            } else {
                Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp).fillMaxWidth().height(176.dp)
            }
        AndroidView(factory = { TidePanel(it) }, modifier = layout) { view ->
            view.state = state.copy(done = false)
            view.ball = ball
            view.onAction = { if (it == 1) ball = !ball }
            view.invalidate()
        }
    }
}

@Preview
@Composable
private fun OverlayPreview() {
    OverlayScreen()
}
