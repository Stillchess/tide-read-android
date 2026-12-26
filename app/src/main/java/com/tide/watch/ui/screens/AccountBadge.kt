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
        if (prefs.contains(OwnProfile.LEGACY_ID)) prefs.edit().remove(OwnProfile.LEGACY_ID).apply()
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
    val name = lastAccount()
    Row(
        Modifier.widthIn(max = 146.dp).heightIn(min = 48.dp).clickable(onClick = open)
            .semantics { contentDescription = "账号与设备" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (name.isNotEmpty()) {
            Text(
                name,
                Modifier.weight(1f, fill = false),
                color = Ink,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
        Box(
            Modifier.size(38.dp).background(Ink, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (name.isEmpty()) {
                Icon(painterResource(R.drawable.me), null, tint = Color.White)
            } else {
                val initial =
                    remember(name) {
                        val iterator = java.text.BreakIterator.getCharacterInstance()
                        iterator.setText(name)
                        name.substring(0, iterator.next())
                    }
                Text(initial, color = Color.White, style = Heading, fontSize = 16.sp)
            }
        }
    }
}
