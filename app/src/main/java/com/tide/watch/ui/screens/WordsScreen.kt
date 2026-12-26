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
    val dao = model.local?.repository?.dao
    val entries = remember(dao) { dao?.observeWords() }?.collectAsState(initial = emptyList())?.value.orEmpty()
    val stats = remember(entries) { entries.associateBy { it.word } }
    val active by com.tide.watch.service.WatchService.activeWord.collectAsState()
    EditorHeader("关键词库", back, "＋ 添加") { editing = Editing(false) }
    val words = model.library.words
    var filter by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val matches =
        if (words.size > DIRECT_LIMIT) {
            SearchInput("搜索关键词", filter) { filter = it }
            words.filter { it.contains(filter.trim(), ignoreCase = true) }
        } else {
            words
        }
    if (matches.isEmpty()) TideEmpty(if (words.isEmpty()) "暂无关键词" else "没有匹配的关键词")
    matches.forEach { item ->
        WordCard(item, stats[item], active == item) { editing = Editing(false, item) }
    }
    TideCard {
        Text("排除词", fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            model.library.excluded.forEach { item -> TideChip(item, false) { editing = Editing(true, item) } }
            TideChip("＋ 添加", true) { editing = Editing(true) }
        }
    }
    Text("按搜索词统计完成并返回列表的作品，仅保存在本机", fontSize = 12.sp, color = Ink2)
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
        containerColor = Color.White,
        title = { Text(if (target.exclude) "排除词" else "关键词") },
        text = {
            OutlinedTextField(
                input,
                { input = it },
                singleLine = true,
                label = { Text(if (target.exclude) "排除词内容" else "关键词内容") },
                colors = tideFieldColors(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                isError = duplicate,
                supportingText =
                    if (duplicate) {
                        { Text("该词已在词库或排除词中") }
                    } else {
                        null
                    },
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
    metrics: com.tide.watch.data.KeywordEntity?,
    active: Boolean,
    edit: () -> Unit,
) {
    TideCard(Modifier.clickable(onClick = edit)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(item, Modifier.weight(1f), fontWeight = FontWeight.Bold)
            when {
                active -> TidePill("使用中", Tone.OK)
                metrics != null && metrics.seen in 1..3 -> TidePill("低频", Tone.WARN)
                else -> TidePill("待轮换", Tone.OFF)
            }
        }
        if (metrics == null || metrics.seen == 0) {
            Text("暂无数据", fontSize = 12.sp, color = Ink2)
        } else {
            val stay = String.format(java.util.Locale.ROOT, "%.1f", metrics.meanSeconds)
            val seen = metrics.seen
            val video = kotlin.math.round(metrics.videoRatio * 100).toInt().coerceIn(0, 100)
            Text("平均停留 ${stay}s   已看 $seen 篇   视频占比 $video%", fontSize = 12.sp, color = Ink2)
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
