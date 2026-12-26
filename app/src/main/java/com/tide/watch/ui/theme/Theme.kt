package com.tide.watch.ui.theme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*

internal val Ink = Color(0xFF17232E)
internal val Ink2 = Color(0xFF4B5B67)
internal val Ink3 = Color(0xFF8B99A2)
internal val Paper = Color(0xFFF4F5F2)
internal val Line = Color(0xFFE3E7E3)
internal val Crimson = Color(0xFFD7263D)
internal val Crimson2 = Color(0xFFFBEAEC)
internal val Teal = Color(0xFF1E7A6B)
internal val Teal2 = Color(0xFFE2F1ED)
internal val Amber = Color(0xFFB4690E)
internal val Amber2 = Color(0xFFFAF0DE)
internal val Night = listOf(Color(0xFF1E3040), Color(0xFF14202B), Color(0xFF0F1820))
internal val Gutter = 20.dp
internal val Gap = 11.dp
internal val Heading = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 24.sp)
internal val CodeStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp)

@Composable
internal fun TideTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme =
            lightColorScheme(
                primary = Crimson,
                background = Paper,
                surface = Color.White,
                onSurface = Ink,
                onBackground = Ink,
                outline = Line,
            ),
        content = { com.tide.watch.ui.lumo.TideLumo(isDarkTheme = false, content = content) },
    )
}
