package com.tide.watch.ui.screens

import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.tide.watch.ui.components.*

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun TrackPicker(
    model: DemoModel,
    selected: String,
    select: (String) -> Unit,
) {
    val preferences = LocalContext.current.getSharedPreferences("track_words", 0)
    val defaults = listOf("家居", "美妆", "母婴", "数码", "美食")
    var draft by rememberSaveable { mutableStateOf("") }
    var keyword by rememberSaveable { mutableStateOf("") }
    var tracks by remember {
        mutableStateOf((defaults + preferences.getStringSet("tracks", emptySet()).orEmpty() + selected).distinct())
    }

    fun choose(name: String) {
        val old = model.content.track
        if (old != name) {
            preferences.edit().putString("words:$old", model.library.words.joinToString("\n")).apply()
            val saved = preferences.getString("words:$name", null)
            model.content = model.content.copy(track = name)
            model.library = model.library.copy(words = saved?.lines()?.filter { it.isNotBlank() } ?: listOf(name))
        }
        select(name)
    }
    TideRow("当前赛道", "已选 · $selected")
    androidx.compose.foundation.layout.FlowRow {
        tracks.forEach { item -> TideChip(item, selected == item) { choose(item) } }
    }
    OutlinedTextField(
        value = draft,
        onValueChange = { draft = it },
        singleLine = true,
        label = { Text("新增赛道") },
    )
    TideButton("添加并切换", kind = Kind.GHOST, enabled = draft.isNotBlank()) {
        val name = draft.trim()
        tracks = (tracks + name).distinct()
        preferences.edit().putStringSet("tracks", tracks.toSet()).apply()
        choose(name)
        draft = ""
    }
    OutlinedTextField(
        value = keyword,
        onValueChange = { keyword = it },
        singleLine = true,
        label = { Text("搜索词，用逗号分隔") },
    )
    TideButton("加入当前赛道", kind = Kind.GHOST, enabled = keyword.isNotBlank()) {
        val words =
            keyword.split(
                '，',
                ',',
            ).map { it.trim() }.filter { it.isNotBlank() && it !in model.library.excluded }
        model.library = model.library.copy(words = (model.library.words + words).distinct())
        keyword = ""
    }
}
