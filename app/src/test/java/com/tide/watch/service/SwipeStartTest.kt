package com.tide.watch.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeStartTest {
    @Test
    fun rightBallMovesTouchStartOutsideOverlay() {
        val start = requireNotNull(SwipeStart.choose(216f, 842f, 740, 950))
        assertTrue(start in 540f..739f)
    }

    @Test
    fun leftBallKeepsStartAndFullPanelBlocksSwipe() {
        assertEquals(842f, SwipeStart.choose(216f, 842f, 0, 200))
        assertNull(SwipeStart.choose(216f, 842f, 10, 1070))
    }
}
