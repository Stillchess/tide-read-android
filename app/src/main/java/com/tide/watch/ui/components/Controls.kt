package com.tide.watch.ui.components
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.tide.watch.ui.lumo.components.ButtonVariant
import com.tide.watch.ui.theme.*
import com.tide.watch.ui.lumo.components.Button as LumoButton
import com.tide.watch.ui.lumo.components.card.Card as LumoCard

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
    LumoCard(modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, Line)) {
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
    val variant =
        when (kind) {
            Kind.PRIMARY -> ButtonVariant.Primary
            Kind.DARK -> ButtonVariant.Secondary
            Kind.GHOST -> ButtonVariant.SecondaryOutlined
            Kind.DANGER -> ButtonVariant.DestructiveOutlined
        }
    LumoButton(
        modifier = modifier.fillMaxWidth().heightIn(min = if (small) 44.dp else 50.dp),
        text = label,
        variant = variant,
        enabled = enabled,
        onClick = onClick,
    )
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
    onChange: ((Boolean) -> Unit)?,
) {
    Switch(
        checked,
        onChange,
        enabled = !locked,
        colors =
            SwitchDefaults.colors(
                checkedTrackColor = Teal, checkedThumbColor = Color.White, checkedBorderColor = Teal,
                uncheckedTrackColor = Color(0xFFE6EBEE), uncheckedThumbColor = Ink2, uncheckedBorderColor = Ink2,
                disabledCheckedTrackColor = Color(0xFF93B9B3), disabledCheckedThumbColor = Color.White,
                disabledUncheckedTrackColor = Paper, disabledUncheckedBorderColor = Ink3,
                disabledUncheckedThumbColor = Ink3,
            ),
    )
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
    BoxWithConstraints(Modifier.fillMaxWidth().background(Line, RoundedCornerShape(14.dp)).padding(4.dp)) {
        val width = ((labels.maxOfOrNull { it.length } ?: 0) * 14 * LocalDensity.current.fontScale + 16).dp
        val scroll = width * labels.size > maxWidth
        val position = rememberScrollState()
        Row(
            Modifier.selectableGroup().then(
                if (scroll) Modifier.horizontalScroll(position) else Modifier.fillMaxWidth(),
            ),
        ) {
            labels.forEachIndexed { i, label ->
                val active = i == index
                val request = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
                LaunchedEffect(active, scroll) {
                    if (active && scroll) {
                        withFrameNanos { }
                        request.bringIntoView()
                    }
                }
                Box(
                    (if (scroll) Modifier else Modifier.weight(1f))
                        .bringIntoViewRequester(request)
                        .heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (active) Color.White else Color.Transparent)
                        .selectable(active, role = Role.Tab) { select(i) }.padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = if (active) Crimson else Ink2, fontSize = 14.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun tideFieldColors() =
    OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Teal, focusedLabelColor = Teal, cursorColor = Teal,
        unfocusedBorderColor = Color(0xFF74838D), unfocusedLabelColor = Ink2,
        focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
        errorBorderColor = Crimson, errorLabelColor = Crimson, errorSupportingTextColor = Crimson,
    )

@Composable
internal fun TideChip(
    label: String,
    selected: Boolean,
    choose: () -> Unit,
) {
    Text(
        label,
        Modifier.heightIn(min = 40.dp).clip(
            CircleShape,
        ).background(if (selected) Crimson2 else Paper).clickable(onClick = choose).padding(12.dp, 10.dp),
        if (selected) Crimson else Ink2,
        13.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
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
        ).heightIn(min = if (open == null) 36.dp else 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), Ink, 14.sp, fontWeight = FontWeight.Medium)
        Text(
            value,
            Modifier.widthIn(max = 176.dp),
            color = Ink2,
            fontSize = 13.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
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
