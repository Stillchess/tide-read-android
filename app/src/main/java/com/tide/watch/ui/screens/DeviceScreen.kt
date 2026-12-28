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
    val context = androidx.compose.ui.platform.LocalContext.current
    val status by com.tide.watch.service.WatchService.status.collectAsState()
    val power = context.getSystemService(android.os.PowerManager::class.java)
    val battery = context.getSystemService(android.os.BatteryManager::class.java)
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycle) {
        val observer =
            androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) revision++
            }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val capacity = remember(revision) { battery.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) }
    val ignored = remember(revision) { power.isIgnoringBatteryOptimizations(context.packageName) }
    val nickname = lastAccount()
    TideCard {
        Text("小红书昵称", color = Ink2, fontSize = 12.sp)
        Text(nickname.ifEmpty { "未识别" }, style = Heading, fontSize = 21.sp)
        Text("开启潮汐无障碍服务后，打开小红书「我」并停留几秒。切换账号后再次打开此页即可更新。仅保存在本机。", color = Ink2, fontSize = 12.sp)
        if (nickname.isNotEmpty()) {
            TextButton(onClick = {
                val profile = com.tide.watch.service.OwnProfile
                profile.preferences(context).edit().remove(profile.KEY).apply()
            }) { Text("清除昵称") }
        }
    }
    TideCard {
        Text(device.name, style = Heading)
        Text("Android ${device.version}", color = Ink2)
        TideRow("当前电量", if (capacity in 0..100) "$capacity%" else "未读取")
        TideRow("当前赛道", model.content.track)
        TideRow("任务状态", status.message)
    }
    TideCard {
        TideRow("无障碍服务", if (status.connected) "已连接" else "去开启") {
            context.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        TideRow("悬浮窗", "由无障碍服务提供")
        TideRow("电池优化", if (ignored) "已豁免" else "系统管理") {
            val settings = android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
            runCatching { context.startActivity(android.content.Intent(settings)) }
        }
        TideRow("点赞与收藏", "任务设置中独立开启")
        TideRow("评论发布", "未启用")
    }
    TideBanner("小米设备可在系统设置的应用管理中检查自启动和省电策略。切换系统设置前请先暂停任务。")
}

@Preview(showBackground = true)
@Composable
private fun DevicePreview() {
    TideTheme { Column { DeviceScreen(DemoModel()) } }
}
