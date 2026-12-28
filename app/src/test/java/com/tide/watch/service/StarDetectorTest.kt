package com.tide.watch.service

import org.junit.Assert.assertEquals
import org.junit.Test

class StarDetectorTest {
    private val xs = listOf(40, 49, 73, 55, 60, 40, 20, 25, 7, 31, 40)
    private val ys = listOf(6, 28, 30, 46, 70, 57, 70, 46, 30, 28, 6)

    private fun icon(
        colour: Int,
        solid: Boolean,
    ): Heart {
        val inside =
            BooleanArray(6400) { i ->
                val x = i % 80
                val y = i / 80
                (0..9).count { k ->
                    val a = ys[k]
                    val b = ys[k + 1]
                    (a > y) != (b > y) && x < xs[k] + (xs[k + 1] - xs[k]) * (y - a).toDouble() / (b - a)
                } % 2 == 1
            }
        val pixels =
            IntArray(6400) { i ->
                if (inside[i] && (solid || listOf(-3, 3, 240, -240).any { !inside[i+it] })) {
                    colour or 0xff000000.toInt()
                } else {
                    0
                }
            }
        return StarDetector.detect(pixels, 80, 80)
    }

    // Rounded line joins occupy the outer edges of the old rectangular "gap" test.
    private fun rounded(
        stroke: Double,
        ink: Int,
        background: Int,
    ): IntArray {
        val x = listOf(50, 59, 80, 65, 69, 50, 31, 35, 20, 41, 50)
        val y = listOf(20, 39, 42, 57, 78, 68, 78, 57, 42, 39, 20)
        return IntArray(10000) { i ->
            val painted =
                (0 until 10).any { k ->
                    val dx = (x[k + 1] - x[k]).toDouble()
                    val dy = (y[k + 1] - y[k]).toDouble()
                    val u = i % 100 - x[k]
                    val v = i / 100 - y[k]
                    val t = ((u * dx + v * dy) / (dx * dx + dy * dy)).coerceIn(0.0, 1.0)
                    kotlin.math.hypot(u - t * dx, v - t * dy) <= stroke
                }
            (if (painted) ink else background) or 0xff000000.toInt()
        }
    }

    @Test
    fun roundedDarkAndLightOutlines() {
        for ((ink, bg) in listOf(0x333333 to 0xffffff, 0xffffff to 0x101010)) {
            val pixels = rounded(3.5, ink, bg)
            var reason = ""
            val actual = StarDetector.detect(pixels, 100, 100) { reason = it }
            assertEquals(reason, Heart.OUTLINE, actual)
        }
    }

    @Test
    fun ambiguousClippedOrYellowCentresNeverOfferSave() {
        val pixels = rounded(3.5, 0x333333, 0xffffff)
        val double = IntArray(20000) { pixels[it / 200 * 100 + it % 100] }
        assertEquals(Heart.UNKNOWN, StarDetector.detect(double, 200, 100))
        assertEquals(Heart.UNKNOWN, StarDetector.detect(pixels.copyOf(7500), 100, 75))
        for (y in 42..58) for (x in 42..58) pixels[y * 100 + x] = 0xffffbe20.toInt()
        assertEquals(Heart.UNKNOWN, StarDetector.detect(pixels, 100, 100))
    }

    @Test
    fun shapeAndColourMustAgree() {
        assertEquals(Heart.OUTLINE, icon(0x333333, false))
        assertEquals(Heart.FILLED, icon(0xffbe20, true))
        assertEquals(Heart.UNKNOWN, icon(0x333333, true))
        assertEquals(Heart.UNKNOWN, icon(0xffbe20, false))
        assertEquals(Heart.UNKNOWN, StarDetector.detect(IntArray(80 * 80), 80, 80))
    }
}
