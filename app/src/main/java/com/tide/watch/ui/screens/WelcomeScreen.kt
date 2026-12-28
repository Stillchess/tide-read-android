package com.tide.watch.ui.screens
import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.*
import com.tide.watch.R
import com.tide.watch.ui.components.*
import com.tide.watch.ui.theme.*

internal data class WelcomeUiState(val model: String = Build.MODEL, val version: String = Build.VERSION.RELEASE)

@Composable
internal fun WelcomeScreen(
    state: WelcomeUiState = WelcomeUiState(),
    enter: () -> Unit,
) {
    Spacer(Modifier.height(20.dp))
    Image(painterResource(R.drawable.tide), null, Modifier.size(60.dp))
    Text("潮汐", style = Heading, fontSize = 36.sp)
    Text("小红书观看自动化 · 仅本机运行", color = Ink2, fontSize = 14.sp)
    Spacer(Modifier.height(12.dp))
    TideCard {
        Text("开始前请确认", fontWeight = FontWeight.Bold)
        listOf("使用自有账号，不用于他人账号", "互动默认关闭，开启自动互动后可按设置点赞或收藏，遇验证请本人处理", "默认不限时长，可随时暂停或结束任务", "数据只存本机，异常截图默认关闭").forEach {
            Row {
                Text("✓  ", color = Teal, fontWeight = FontWeight.Bold)
                Text(it, color = Ink2, fontSize = 14.sp)
            }
        }
    }
    TideCard {
        Text("这台手机", fontWeight = FontWeight.Bold)
        TideRow("设备型号", state.model)
        TideRow("系统版本", "Android " + state.version)
    }
    TideButton("进入控制台", onClick = enter)
    Text("潮汐 · 个人自用 · 仅本机运行", color = Ink2, fontSize = 12.sp)
}

@Preview(showBackground = true)
@Composable
private fun WelcomePreview() {
    TideTheme { Column(Modifier.padding(Gutter)) { WelcomeScreen(WelcomeUiState("Pixel 4", "15")) {} } }
}
