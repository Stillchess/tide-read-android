package com.tide.watch.ui.components

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.tide.watch.ui.theme.Crimson
import com.tide.watch.ui.theme.Line

@Composable
private fun RoundThumb() {
    Box(
        Modifier.size(
            20.dp,
        ).shadow(3.dp, CircleShape).background(Color.White, CircleShape).border(2.dp, Crimson, CircleShape),
    )
}

@Composable
private fun MeterTrack(
    start: Float,
    end: Float,
    range: ClosedFloatingPointRange<Float>,
) {
    Canvas(Modifier.fillMaxWidth().height(4.dp)) {
        fun point(value: Float) =
            Offset(size.width * ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f), center.y)
        drawLine(Line, Offset(0f, center.y), Offset(size.width, center.y), size.height, StrokeCap.Round)
        drawLine(Crimson, point(start), point(end), size.height, StrokeCap.Round)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StrategySlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
) {
    Slider(value, onValueChange, valueRange = valueRange, steps = steps, thumb = {
        RoundThumb()
    }, track = { MeterTrack(valueRange.start, value, valueRange) })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StrategyRange(
    value: ClosedFloatingPointRange<Float>,
    onValueChange: (ClosedFloatingPointRange<Float>) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
) {
    RangeSlider(value, onValueChange, valueRange = valueRange, steps = steps, startThumb = {
        RoundThumb()
    }, endThumb = { RoundThumb() }, track = { MeterTrack(value.start, value.endInclusive, valueRange) })
}
