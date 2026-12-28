package com.tide.watch.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tide.watch.domain.CatalogEntry
import com.tide.watch.domain.TopicPack
import com.tide.watch.domain.TrackDirectory
import com.tide.watch.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun CatalogButton(
    selected: String,
    choose: (String) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text("从行业与赛道库选择", color = Teal) }
    if (!open) return
    var query by rememberSaveable { mutableStateOf("") }
    val list = rememberLazyListState()
    val context = LocalContext.current
    val revision by TopicPack.revision.collectAsState()
    var directory by remember(revision) { mutableStateOf<TrackDirectory?>(null) }
    var count by remember(revision) { mutableIntStateOf(0) }
    var invalid by remember(revision) { mutableStateOf(false) }
    LaunchedEffect(revision) {
        val pack = withContext(Dispatchers.IO) { runCatching { TopicPack(context.noBackupFilesDir).load() } }
        invalid = pack.isFailure
        val extra = pack.getOrDefault(emptyList())
        count = extra.size
        directory = TrackDirectory(extra)
    }
    var results by remember(query, revision) { mutableStateOf<List<CatalogEntry>?>(null) }
    LaunchedEffect(query, directory) {
        val index = directory ?: return@LaunchedEffect
        val input = query
        results = withContext(Dispatchers.Default) { index.search(input) }
        list.scrollToItem(0)
    }
    AlertDialog(
        containerColor = Color.White,
        onDismissRequest = { open = false },
        title = { Text("行业与赛道库") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchInput("搜行业、赛道、关键词或代码", query) { query = it }
                val rows = results
                when {
                    rows == null -> Text("正在读取本地词库", color = Ink2)
                    rows.isEmpty() -> Text("未找到相关赛道，可返回后自定义。", color = Ink2)
                    else -> {
                        val caption = if (query.isBlank()) "常用赛道与行业门类" else "找到 ${rows.size} 项"
                        Text("$caption · 点选切换，关联词不加入搜索", fontSize = 12.sp, color = Ink2)
                        LazyColumn(state = list, modifier = Modifier.heightIn(max = 360.dp)) {
                            items(rows, key = { "${it.code}/${it.name}/${it.related.isEmpty()}" }) { row ->
                                val branch = row.related.isEmpty() && row.code.length == 1
                                Column(
                                    Modifier.fillMaxWidth().clickable {
                                        if (branch) {
                                            query = row.name
                                        } else {
                                            open = false
                                            choose(row.name)
                                        }
                                    }.padding(vertical = 10.dp),
                                ) {
                                    val active = selected == row.name
                                    Text(row.name, color = if (active) Teal else Ink, fontWeight = FontWeight.Medium)
                                    val hint =
                                        when {
                                            branch -> "浏览下属行业 ›"
                                            row.related.isEmpty() -> "行业 ${row.code} · ${row.path}"
                                            else ->
                                                "${row.path.substringAfterLast(" / ")} · " +
                                                    row.related.take(4).joinToString("、")
                                        }
                                    Text(hint, color = Ink2, fontSize = 12.sp)
                                }
                                HorizontalDivider(color = Line)
                            }
                        }
                    }
                }
            }
        },
        dismissButton = { PackManager(count, invalid) },
        confirmButton = { TextButton(onClick = { open = false }) { Text("关闭") } },
    )
}
