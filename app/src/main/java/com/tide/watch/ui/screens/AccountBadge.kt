package com.tide.watch.ui.screens

import android.content.SharedPreferences
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import com.tide.watch.R
import com.tide.watch.service.OwnProfile
import com.tide.watch.ui.theme.*

@Composable
internal fun lastAccount(): String {
    val context = LocalContext.current
    val prefs = remember(context) { OwnProfile.preferences(context) }
    var account by remember(prefs) { mutableStateOf(prefs.getString(OwnProfile.KEY, null).orEmpty()) }
    DisposableEffect(prefs) {
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { store, key ->
                if (key == OwnProfile.KEY) account = store.getString(key, null).orEmpty()
            }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        account = prefs.getString(OwnProfile.KEY, null).orEmpty()
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return account
}

@Composable
internal fun AccountBadge(open: () -> Unit) {
    val id = lastAccount()
    Box(
        Modifier.size(40.dp).background(Ink, CircleShape).clickable(onClick = open)
            .semantics { contentDescription = "账号与设备" },
        contentAlignment = Alignment.Center,
    ) {
        if (id.isEmpty()) {
            Icon(painterResource(R.drawable.me), null, tint = Color.White)
        } else {
            Text(id.takeLast(2).uppercase(), color = Color.White, style = Heading, fontSize = 16.sp)
        }
    }
}
