package com.tide.watch.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.tide.watch.R
import com.tide.watch.ui.components.*
import com.tide.watch.ui.theme.*

internal const val DIRECT_LIMIT = 6

@Composable
internal fun EntryRow(
    label: String,
    input: String,
    edit: (String) -> Unit,
    action: String,
    apply: () -> Unit,
) {
    val focus = LocalFocusManager.current
    val submit = {
        apply()
        focus.clearFocus()
    }
    val field: @Composable (Modifier) -> Unit = { modifier ->
        OutlinedTextField(
            value = input,
            onValueChange = edit,
            singleLine = true,
            label = { Text(label) },
            modifier = modifier,
            shape = RoundedCornerShape(12.dp),
            colors = tideFieldColors(),
        )
    }
    val button: @Composable () -> Unit = {
        FilledTonalButton(
            onClick = submit,
            enabled = input.isNotBlank(),
            modifier = Modifier.widthIn(min = 108.dp).heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(10.dp, 8.dp),
            colors =
                ButtonDefaults.filledTonalButtonColors(
                    containerColor = Teal,
                    contentColor = Color.White,
                    disabledContainerColor = Paper,
                    disabledContentColor = Ink2,
                ),
        ) { Text(action) }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < (285 * LocalDensity.current.fontScale).dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                field(Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                button()
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                field(Modifier.weight(1f))
                Box(Modifier.padding(top = 8.dp).width(108.dp)) { button() }
            }
        }
    }
}

@Composable
internal fun SearchInput(
    label: String,
    query: String,
    edit: (String) -> Unit,
) {
    OutlinedTextField(
        value = query,
        onValueChange = edit,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = tideFieldColors(),
        trailingIcon =
            if (query.isBlank()) {
                null
            } else {
                { TextButton({ edit("") }) { Text("清空") } }
            },
    )
}

@Composable
internal fun SearchChoices(
    kind: String,
    choices: List<String>,
    selected: String,
    dismiss: () -> Unit,
    choose: (String) -> Unit,
    manage: (() -> Unit)?,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(choices, query) { choices.filter { it.contains(query.trim(), ignoreCase = true) } }
    AlertDialog(
        containerColor = Color.White,
        onDismissRequest = dismiss,
        title = { Text("选择$kind") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchInput("搜索$kind", query) { query = it }
                if (results.isEmpty()) Text("没有匹配的$kind", color = Ink2)
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(results, key = { it }) { item ->
                        DropdownMenuItem(
                            text = { Text(item, color = if (item == selected) Teal else Ink) },
                            contentPadding = PaddingValues(horizontal = 4.dp),
                            trailingIcon = {
                                if (item == selected) Icon(painterResource(R.drawable.track_check), "已选", tint = Teal)
                            },
                            onClick = {
                                dismiss()
                                choose(item)
                            },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(dismiss) { Text("取消") } },
        dismissButton = {
            if (manage != null) {
                TextButton({
                    dismiss()
                    manage()
                }) { Text("管理赛道与搜索词", color = Teal) }
            }
        },
    )
}
