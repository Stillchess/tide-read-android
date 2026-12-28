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

    @Test
    fun shapeAndColourMustAgree() {
        assertEquals(Heart.OUTLINE, icon(0x333333, false))
        assertEquals(Heart.FILLED, icon(0xffbe20, true))
        assertEquals(Heart.UNKNOWN, icon(0x333333, true))
        assertEquals(Heart.UNKNOWN, icon(0xffbe20, false))
        assertEquals(Heart.UNKNOWN, StarDetector.detect(IntArray(80 * 80), 80, 80))
    }
}
