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
import com.tide.watch.ui.components.*
import com.tide.watch.ui.theme.*

internal data class ErrorsUiState(val undo: Boolean = true, val screenshot: Boolean = false)

@Composable
internal fun ErrorsScreen(model: DemoModel) {
    val cases =
        listOf(
            Triple("开屏广告", "等待 3 秒后点「跳过」", "自动关闭"),
            Triple("青少年模式提示", "点「我知道了」", "自动关闭"),
            Triple("版本更新弹窗", "点「暂不更新」，记录版本", "自动关闭"),
            Triple("直播 / 广告 / 商品卡", "识别后立即上滑", "自动跳过"),
            Triple("验证码 / 登录失效", "暂停任务，通知人来处理", "暂停等待"),
            Triple("断网 / 加载超时", "等 5 秒重试，3 次失败后暂停", "重试 3 次"),
            Triple("App 被切到后台", "重新拉起，回到推荐页", "自动恢复"),
            Triple("页面卡住不动", "等 8 秒无变化则上滑", "自动恢复"),
        )
    TideCard {
        cases.forEachIndexed { i, (name, detail, policy) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(detail, color = Ink2, fontSize = 12.sp)
                }
                TidePill(policy, if (i in 4..5) Tone.WARN else Tone.OK)
            }
            if (i < cases.lastIndex) HorizontalDivider(color = Line)
        }
    }
    TideCard {
        ToggleRow("误触「不感兴趣 / 举报」时立即撤销", model.errors.undo) { model.errors = model.errors.copy(undo = it) }
        ToggleRow("异常时截图留证（已脱敏）", model.errors.screenshot) { model.errors = model.errors.copy(screenshot = it) }
    }
    TideBanner("本次任务已自动处理 7 次异常 · 0 次需要人工", Tone.OK)
}

@Preview(showBackground = true)
@Composable
private fun ErrorsPreview() {
    TideTheme { Column { ErrorsScreen(DemoModel()) } }
}
