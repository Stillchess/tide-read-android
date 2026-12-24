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

private data class Editing(val exclude: Boolean, val original: String = "")

@Composable
internal fun WordsScreen(
    model: DemoModel,
    back: () -> Unit,
) {
    var editing by remember { mutableStateOf<Editing?>(null) }
    EditorHeader("关键词库", back, "＋ 添加") { editing = Editing(false) }
    model.library.words.forEach { item ->
        WordCard(item) { editing = Editing(false, item) }
    }
    TideCard {
        Text("排除词", fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            model.library.excluded.forEach { item -> TideChip(item, false) { editing = Editing(true, item) } }
            TideChip("＋ 添加", true) { editing = Editing(true) }
        }
    }
    Text("同一关键词 30 分钟内不重复搜索", fontSize = 12.sp, color = Ink2)
    editing?.let { target -> WordDialog(model, target) { editing = null } }
}

@Composable
private fun WordDialog(
    model: DemoModel,
    target: Editing,
    close: () -> Unit,
) {
    val data = model.library
    val list = if (target.exclude) data.excluded else data.words
    var input by remember { mutableStateOf(target.original) }
    val word = input.trim()
    val duplicate = word != target.original && (word in data.words || word in data.excluded)

    fun update(items: List<String>) {
        model.library = if (target.exclude) data.copy(excluded = items) else data.copy(words = items)
        close()
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(if (target.exclude) "排除词" else "关键词") },
        text = {
            OutlinedTextField(
                input,
                { input = it },
                singleLine = true,
                isError = duplicate,
                supportingText = { if (duplicate) Text("该词已在词库或排除词中") },
            )
        },
        confirmButton = {
            TextButton(enabled = word.isNotEmpty() && !duplicate, onClick = {
                update(
                    if (target.original.isEmpty()) {
                        list + word
                    } else {
                        list.map { if (it == target.original) word else it }
                    },
                )
            }) { Text("保存") }
        },
        dismissButton = {
            Row {
                if (target.original.isNotEmpty()) TextButton({ update(list - target.original) }) { Text("删除") }
                TextButton(close) { Text("取消") }
            }
        },
    )
}

@Composable
private fun WordCard(
    item: String,
    edit: () -> Unit,
) {
    val metrics =
        mapOf(
            "家居收纳" to Triple("11.2s", 14, 64),
            "收纳技巧" to Triple("9.8s", 22, 58),
            "衣柜整理" to Triple("8.4s", 17, 41),
            "小户型收纳" to Triple("10.1s", 9, 70),
            "玄关柜" to Triple("6.2s", 4, 33),
        )[item]
    TideCard(Modifier.clickable(onClick = edit)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(item, Modifier.weight(1f), fontWeight = FontWeight.Bold)
            when (item) {
                "家居收纳" -> TidePill("使用中", Tone.OK)
                "玄关柜" -> TidePill("低频", Tone.WARN)
                else -> TidePill("待轮换", Tone.OFF)
            }
        }
        if (metrics == null) {
            Text("暂无数据", fontSize = 12.sp, color = Ink2)
        } else {
            val (stay, seen, video) = metrics
            Text("平均停留 $stay   已看 $seen 篇   视频占比 $video%", fontSize = 12.sp, color = Ink2)
            Box(Modifier.fillMaxWidth().height(5.dp).background(Line, CircleShape)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(video / 100f).background(Teal, CircleShape))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun WordsPreview() {
    TideTheme { Column { WordsScreen(DemoModel()) {} } }
}
