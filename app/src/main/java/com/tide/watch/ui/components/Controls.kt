package com.tide.watch.ui.components
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.tide.watch.ui.theme.*

internal enum class Kind { PRIMARY, GHOST, DARK, DANGER }

internal enum class Tone(val fg: Color, val bg: Color) {
    OK(Teal, Teal2),
    INFO(Color(0xFF3A6CC8), Color(0xFFE8F3FF)),
    RUN(Teal, Teal2),
    WARN(Amber, Amber2),
    RED(Crimson, Crimson2),
    OFF(Ink3, Color(0xFFECEFEC)),
}

@Composable
internal fun TideCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, Line)) {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 15.dp),
            verticalArrangement = Arrangement.spacedBy(Gap),
            content = content,
        )
    }
}

@Composable
internal fun TideButton(
    label: String,
    modifier: Modifier = Modifier,
    kind: Kind = Kind.PRIMARY,
    small: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val (bg, fg) =
        when (kind) {
            Kind.PRIMARY -> Crimson to Color.White
            Kind.DARK -> Ink to Color.White
            Kind.GHOST -> Color.White to Ink
            Kind.DANGER -> Color.Transparent to Crimson
        }
    Button(
        onClick,
        modifier.fillMaxWidth().heightIn(min = if (small) 40.dp else 50.dp),
        enabled,
        shape = RoundedCornerShape(if (small) 12.dp else 16.dp),
        border =
            when (kind) {
                Kind.DANGER -> BorderStroke(1.5.dp, Crimson)
                Kind.GHOST -> BorderStroke(1.dp, Line)
                else -> null
            },
        colors = ButtonDefaults.buttonColors(containerColor = bg, contentColor = fg),
    ) {
        Text(label, fontSize = if (small) 13.sp else 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun TidePill(
    label: String,
    tone: Tone,
) {
    Row(
        Modifier.background(tone.bg, CircleShape).padding(horizontal = 9.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).background(tone.fg, CircleShape))
        Text(label, Modifier.padding(start = 5.dp), tone.fg, 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun TideToggle(
    checked: Boolean,
    locked: Boolean = false,
    onChange: (Boolean) -> Unit,
) {
    Switch(checked, onChange, enabled = !locked, colors = SwitchDefaults.colors(checkedTrackColor = Teal))
}

@Composable
internal fun TideSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Slider(value, onChange, valueRange = range)
}

@Composable
internal fun TideSegmented(
    labels: List<String>,
    index: Int,
    select: (Int) -> Unit,
) {
    Row(Modifier.background(Line, RoundedCornerShape(14.dp)).padding(4.dp)) {
        labels.forEachIndexed { i, label ->
            Box(
                Modifier.weight(
                    1f,
                ).clip(
                    RoundedCornerShape(10.dp),
                ).background(if (i == index) Color.White else Color.Transparent).clickable {
                    select(i)
                }.padding(10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (i == index) Crimson else Ink2, fontSize = 14.sp)
            }
        }
    }
}

@Composable
internal fun TideChip(
    label: String,
    selected: Boolean,
    choose: () -> Unit,
) {
    Text(
        label,
        Modifier.clip(
            CircleShape,
        ).background(if (selected) Crimson2 else Paper).clickable(onClick = choose).padding(12.dp, 7.dp),
        if (selected) Crimson else Ink2,
        13.sp,
    )
}

@Composable
internal fun TideRow(
    label: String,
    value: String,
    open: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().then(
            if (open == null) Modifier else Modifier.clickable(onClick = open),
        ).heightIn(min = 36.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), Ink, 14.sp, fontWeight = FontWeight.Medium)
        Text(value, color = Ink2, fontSize = 13.sp)
        if (open != null) Text("  ›", color = Ink3, fontSize = 20.sp)
    }
}

@Composable
internal fun TideStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(value, style = Heading, fontSize = if (value.contains(":")) 19.sp else 26.sp, lineHeight = 32.sp)
        Text(label, color = Ink2, fontSize = 11.sp)
    }
}

@Composable
internal fun TideBanner(
    message: String,
    tone: Tone = Tone.WARN,
) {
    Text(
        message,
        Modifier.fillMaxWidth().background(tone.bg, RoundedCornerShape(14.dp)).padding(14.dp),
        tone.fg,
        13.sp,
        lineHeight = 20.sp,
    )
}

@Composable
internal fun TideEmpty(message: String) {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(message, color = Ink2, fontSize = 14.sp)
    }
}
