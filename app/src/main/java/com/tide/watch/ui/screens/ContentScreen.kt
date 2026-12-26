package com.tide.watch.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.*
import com.tide.watch.ui.components.*
import com.tide.watch.ui.theme.*

@Composable
internal fun EditorHeader(
    title: String,
    back: () -> Unit,
    action: String,
    apply: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(back, modifier = Modifier.width(40.dp), contentPadding = PaddingValues(0.dp)) {
            Text("‹", color = Ink, fontSize = 30.sp)
        }
        Text(title, Modifier.weight(1f), style = Heading, fontSize = 21.sp)
        TextButton(apply) { Text(action) }
    }
}

@Composable
internal fun ToggleRow(
    label: String,
    checked: Boolean,
    set: (Boolean) -> Unit,
) {
    Row(
        Modifier.toggleable(checked, role = Role.Switch, onValueChange = set),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp)
        TideToggle(checked, onChange = null)
    }
}

@Composable
internal fun ContentScreen(
    model: DemoModel,
    back: () -> Unit,
    words: () -> Unit,
) {
    var track by rememberSaveable { mutableStateOf(model.content.track) }
    var skip by rememberSaveable { mutableStateOf(model.content.skip) }
    var unique by rememberSaveable { mutableStateOf(model.content.unique) }
    EditorHeader("赛道与内容", back, "保存") {
        model.content = ContentUiState(track, skip, unique)
        back()
    }
    TideCard {
        TrackPicker(model, track) { track = it }
    }
    TideCard {
        TideRow("关键词", "管理词库", words)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            model.library.words.take(DIRECT_LIMIT).forEach { TideChip(it, false, words) }
            if (model.library.words.size > DIRECT_LIMIT) TideChip("查看全部", true, words)
            if (model.library.words.size <= DIRECT_LIMIT) TideChip("＋ 添加", true, words)
        }
        Text("${model.library.words.size} 个搜索词", color = Ink2, fontSize = 11.sp)
    }
    TideCard {
        ToggleRow("跳过直播 / 广告 / 商品卡", skip) { skip = it }
        ToggleRow("同一篇不重复看（去重）", unique) { unique = it }
    }
}

@Composable
private fun Weights(
    title: String,
    hint: String,
    names: List<String>,
    parts: List<Int>,
) {
    val colors = listOf(Crimson, Teal, Amber, Ink3)
    TideCard {
        TideRow(title, hint)
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            parts.forEachIndexed { i, n ->
                Box(Modifier.weight(n.toFloat()).height(9.dp).background(colors[i], CircleShape))
            }
        }
        Row {
            names.forEachIndexed { i, name ->
                Column(Modifier.weight(1f)) {
                    Text(name, color = Ink2, fontSize = 12.sp)
                    Text("${parts[i]}%", color = colors[i], style = Heading, fontSize = 17.sp)
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ContentPreview() {
    TideTheme { Column { ContentScreen(DemoModel(), {}, {}) } }
}
