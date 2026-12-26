package com.tide.watch.ui.screens
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.*
import com.tide.watch.R
import com.tide.watch.ui.components.TideButton
import com.tide.watch.ui.theme.*

@Composable
internal fun StartupScreen(
    failed: Boolean,
    retry: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().background(
            Paper,
        ).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(Gutter),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (failed) {
            Box(Modifier.size(64.dp).background(Amber2, CircleShape), contentAlignment = Alignment.Center) {
                Text("!", style = Heading, color = Amber, fontSize = 32.sp)
            }
            Text("加载失败", style = Heading, color = Amber)
            Text("本机存储读写出错，请检查手机剩余空间后重试", color = Ink2, fontSize = 14.sp)
            TideButton("重新加载", Modifier.width(200.dp), onClick = retry)
            Text("如持续出错，请重启应用", color = Ink2, fontSize = 12.sp)
        } else {
            Image(painterResource(R.drawable.tide), null, Modifier.size(64.dp).clip(CircleShape))
            Text("潮汐", style = Heading, fontSize = 30.sp)
            CircularProgressIndicator(Modifier.size(24.dp), color = Crimson, strokeWidth = 2.dp)
            Text("正在读取本机数据…", color = Ink, fontSize = 14.sp)
            Text("首次加载可能需要几秒钟", color = Ink2, fontSize = 12.sp)
        }
    }
}
