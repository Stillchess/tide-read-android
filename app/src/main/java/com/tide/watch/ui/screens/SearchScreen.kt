package com.tide.watch.ui.screens

import androidx.compose.runtime.Composable

@Composable
internal fun SearchScreen(model: DemoModel) {
    CheckScreen(model, search = true)
}
