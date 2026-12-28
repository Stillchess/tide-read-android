package com.tide.watch.service

import kotlin.math.abs

internal data class RectShape(val left: Int, val top: Int, val width: Int, val height: Int)

@Suppress("MagicNumber")
internal object StarDetector {
    fun detect(
        pixels: IntArray,
        width: Int,
        height: Int,
        diagnostic: ((String) -> Unit)? = null,
    ) = HeartDetector.detect(pixels, width, height, star = true, diagnostic = diagnostic)

    // A single upright star must have a central tip, two wide shoulders and two separated feet.
    fun shape(
        points: IntArray,
        count: Int,
        stride: Int,
        box: RectShape,
        colour: Int,
        reject: (String) -> Unit,
    ): Heart {
        fun unknown(code: String): Heart {
            reject(code)
            return Heart.UNKNOWN
        }
        val (left, top, w, h) = box
        val lo = IntArray(h) { w }
        val hi = IntArray(h)
        var centre = 0
        var notch = -1
        var leftFoot = -1
        var rightFoot = -1
        for (index in 0 until count) {
            val x = points[index] % stride - left
            val y = points[index] / stride - top
            if (x < w / 3) leftFoot = maxOf(leftFoot, y)
            if (x >= w * 2 / 3) rightFoot = maxOf(rightFoot, y)
            lo[y] = minOf(lo[y], x)
            hi[y] = maxOf(hi[y], x)
            if (abs(x - w / 2) <= w / 10) {
                if (y in h * 4 / 10..h * 6 / 10) centre++
                if (abs(x - w / 2) <= maxOf(1, w / 32)) notch = maxOf(notch, y)
            }
        }

        fun span(row: Int) = (hi[row] - lo[row] + 1).toDouble() / w
        val shoulder = (h / 4..h / 2).maxOf(::span)
        val feet = (h * 9 / 10 until h).maxOf(::span)
        if (abs(lo[0] + hi[0] - w) > w / 4 || span(h / 6) > 0.45 || shoulder < 0.9) return unknown("TIP_OR_SHOULDER")
        // Check the actual V between the feet, not a fixed rectangle that clips rounded strokes.
        val depth = minOf(leftFoot, rightFoot) - notch
        if (depth !in maxOf(1, h / 16)..h / 3 || abs(leftFoot - rightFoot) > maxOf(1, h / 12)) return unknown("NOTCH")
        if (feet !in 0.46..0.91 || span(h * 2 / 3) !in 0.35..0.78) return unknown("FEET_OR_WAIST")
        val fill = count.toDouble() / (w * h)
        return when {
            colour == 1 && fill in 0.30..0.62 && centre > w * h / 40 -> Heart.FILLED
            colour != 1 && fill in 0.06..0.36 && centre == 0 -> Heart.OUTLINE
            else -> unknown("FILL_OR_COLOUR")
        }
    }
}
