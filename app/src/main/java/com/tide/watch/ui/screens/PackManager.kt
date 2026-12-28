package com.tide.watch.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.tide.watch.domain.TopicPack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun PackManager(
    count: Int,
    invalid: Boolean,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pack = remember(context) { TopicPack(context.noBackupFilesDir) }
    var show by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                busy = true
                scope.launch {
                    val result =
                        withContext(Dispatchers.IO) {
                            runCatching {
                                require(uri.scheme == "content") { "请选择文档提供的文件" }
                                checkNotNull(context.contentResolver.openInputStream(uri)).use { pack.replace(it) }
                            }
                        }
                    message =
                        result.fold({ "已导入 ${it.size} 个赛道" }, {
                            if (it is IllegalArgumentException) it.message ?: "请检查文件格式" else "导入失败，请使用 UTF-8 文本"
                        })
                    busy = false
                }
            }
        }
    TextButton(onClick = {
        show = true
        message = ""
    }) { Text(if (invalid) "补充包异常" else "补充包 · $count") }
    if (!show) return
    AlertDialog(
        onDismissRequest = { if (!busy) show = false },
        title = { Text("本地补充包") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("支持 UTF-8 TSV 文件，最多 128 KiB、512 个赛道。每行依次填写行业代码、赛道名、关联词，列用制表符分隔，词用空格分隔。")
                Text("导入会替换旧补充包。仅选择同名赛道时使用关联词，请只导入可信文件。当前任务不受影响。")
                if (message.isNotBlank()) Text(message)
                if (count > 0 || invalid) {
                    TextButton(enabled = !busy, onClick = {
                        busy = true
                        scope.launch {
                            val removed = withContext(Dispatchers.IO) { runCatching { pack.clear() }.isSuccess }
                            message = if (removed) "补充包已移除，保留已保存的赛道和搜索词" else "移除失败，请重试"
                            busy = false
                        }
                    }) { Text("移除补充包") }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { picker.launch(arrayOf("*/*")) },
                enabled = !busy,
            ) { Text("选择文件并导入") }
        },
        dismissButton = { TextButton(onClick = { show = false }, enabled = !busy) { Text("关闭") } },
    )
}
