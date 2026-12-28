package com.tide.watch.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tide.watch.R
import com.tide.watch.ui.components.*
import com.tide.watch.ui.theme.*

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun TrackPicker(
    model: DemoModel,
    selected: String,
    dropdown: Boolean = false,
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
            val words = (saved?.lines() ?: listOf(name)).filter { it.isNotBlank() && it !in model.library.excluded }
            model.updateWords(model.library.copy(words = words), switching = true)
        }
        select(name)
    }

    fun addTrack(name: String) {
        tracks = (tracks + name).distinct()
        preferences.edit().putStringSet("tracks", tracks.toSet()).apply()
        choose(name)
    }

    if (dropdown) {
        var manage by rememberSaveable { mutableStateOf(false) }
        ChoiceMenu("当前赛道", "赛道", selected, tracks, ::choose) { manage = !manage }
        CatalogButton(selected, ::addTrack)
        if (!manage) return
        TextButton(onClick = { manage = false }) { Text("收起赛道管理") }
    } else if (tracks.size > DIRECT_LIMIT) {
        ChoiceMenu("当前赛道", "赛道", selected, tracks, ::choose)
    } else {
        Text("当前赛道", color = Ink)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            tracks.forEach { item -> TideChip(item, selected == item) { choose(item) } }
        }
    }
    if (!dropdown) CatalogButton(selected, ::addTrack)
    EntryRow("新增赛道", draft, { draft = it }, "添加并切换") {
        addTrack(draft.trim())
        draft = ""
    }
    EntryRow("搜索词，逗号分隔", keyword, { keyword = it }, "加入当前赛道") {
        val words =
            keyword.split(
                '，',
                ',',
            ).map { it.trim() }.filter { it.isNotBlank() && it !in model.library.excluded }
        model.library = model.library.copy(words = (model.library.words + words).distinct())
        keyword = ""
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoiceMenu(
    label: String,
    kind: String,
    selected: String,
    tracks: List<String>,
    choose: (String) -> Unit,
    manage: (() -> Unit)? = null,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val search = tracks.size > DIRECT_LIMIT
    if (expanded && search) {
        SearchChoices(
            kind,
            tracks,
            selected,
            { expanded = false },
            choose,
            manage,
        )
    }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = selected,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
            shape = RoundedCornerShape(14.dp),
            colors = tideFieldColors(),
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
        )
        if (!search) {
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                shape = RoundedCornerShape(14.dp),
                containerColor = androidx.compose.ui.graphics.Color.White,
            ) {
                tracks.forEach { track ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                track,
                                color = if (track == selected) Crimson else Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingIcon = {
                            if (track == selected) Icon(painterResource(R.drawable.track_check), "已选", tint = Crimson)
                        },
                        onClick = {
                            expanded = false
                            choose(track)
                        },
                    )
                }
                if (manage != null) {
                    HorizontalDivider(color = Line)
                    DropdownMenuItem(
                        text = { Text("管理赛道与搜索词", color = Teal) },
                        onClick = {
                            expanded = false
                            manage()
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun KeywordPicker(
    terms: List<String>,
    term: String,
    select: (Int) -> Unit,
) {
    if (terms.size > 1) {
        ChoiceMenu("本次搜索", "关键词", term, terms, { select(terms.indexOf(it)) })
        if (terms.size <= DIRECT_LIMIT) {
            TextButton(onClick = { select((terms.indexOf(term) + 1) % terms.size) }) { Text("换个关键词") }
        }
    } else {
        TideRow("本次搜索", term.ifEmpty { "词库为空" })
    }
}
