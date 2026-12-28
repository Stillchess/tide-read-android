package com.tide.watch.service

import org.junit.Assert.assertEquals
import org.junit.Test

class HeartDetectorTest {
    private val red = 0xFFEA3F4A.toInt()
    private val ink = 0xFF333333.toInt()
    private val white = -1

    private fun sample(
        foreground: Int,
        background: Int,
        outline: Boolean,
        scale: Int,
    ): Heart {
        val spans = listOf(6, 8, 9, 10, 10, 10, 10, 10, 10, 9, 9, 8, 7, 6, 5, 4, 3, 2, 1)
        val width = 63 * scale
        val height = 49 * scale
        val pixels = IntArray(width * height) { background }

        fun inside(
            x: Int,
            y: Int,
        ): Boolean = y in spans.indices && x <= spans[y] && (y > 1 || x >= 3 - y * 2)
        for (i in pixels.indices) {
            val x = kotlin.math.abs(i % width / scale - 17)
            val y = i / width / scale - 15
            if (inside(x, y)) {
                val edge = !inside(x + 2, y) || !inside(x, y - 2) || !inside(x, y + 2)
                if (!outline || edge) pixels[i] = foreground
            }
            if (i % width / scale in 35..38 && y in 4..14) pixels[i] = ink
        }
        return HeartDetector.detect(pixels, width, height)
    }

    @Test
    fun k60PaletteAndScaledShapes() {
        for (scale in 1..4) {
            assertEquals(Heart.FILLED, sample(red, white, false, scale))
            assertEquals(Heart.FILLED, sample(red, ink, false, scale))
            assertEquals(Heart.OUTLINE, sample(ink, white, true, scale))
            assertEquals(Heart.OUTLINE, sample(white, ink, true, scale))
        }
    }

    @Test
    fun rejectNonHeartAndAmbiguousFills() {
        assertEquals(Heart.UNKNOWN, sample(ink, white, false, 3))
        assertEquals(Heart.UNKNOWN, sample(red, white, true, 3))
        assertEquals(Heart.UNKNOWN, HeartDetector.detect(intArrayOf(), 200, 120))
        val circle =
            IntArray(10000) {
                val x = it % 100 - 50
                val y = it / 100 - 50
                if (x * x + y * y <= 900) red else white
            }
        assertEquals(Heart.UNKNOWN, HeartDetector.detect(circle, 100, 100))
    }
}
