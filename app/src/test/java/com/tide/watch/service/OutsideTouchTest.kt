package com.tide.watch.service

import org.junit.Assert.*
import org.junit.Test

class OutsideTouchTest {
    @Test
    fun interactionEchoDoesNotPauseAndNextTouchStartsCountdown() {
        val state = Takeover(10)
        state.nodeClick(2000)
        assertFalse(state.outside(2001, interacting = true))
        assertFalse(state.active)
        assertTrue(state.outside(2002, interacting = true))
        assertTrue(state.active)
        assertEquals(10L, state.remaining(2002))
        assertEquals(0L, state.remaining(12002))
        state.clear()
        state.nodeClick(15000)
        assertTrue(state.down(15001))
        assertNull(state.remaining(30000))
        state.up(31000)
        assertEquals(0L, state.remaining(41000))
    }

    @Test
    fun interactionNeverSuppressesUnrelatedOutsideOrForcesManualResume() {
        val state = Takeover(0)
        state.nodeClick(2000)
        assertTrue(state.outside(2040, interacting = true))
        assertTrue(state.active)
        assertNull(state.remaining(20000))
    }

    @Test
    fun startupAndTenSecondIdle() {
        val state = Takeover(10)
        state.start(5000)
        assertFalse(state.outside(6100))
        assertTrue(state.outside(8000))
        assertTrue(state.outside(12000))
        assertEquals(4L, state.remaining(18000))
        assertEquals(0L, state.remaining(22000))
        state.clear()
        assertNull(state.remaining(23000))
        val manual = Takeover(0)
        assertTrue(manual.outside(8000))
        assertNull(manual.remaining(60000))
    }

    @Test
    fun clickOnlyFiltersOneImmediateOutsideEvent() {
        val state = Takeover(10)
        state.nodeClick(2000)
        assertFalse(state.outside(2069))
        assertTrue(state.outside(2110))
        state.clear()
        state.nodeClick(3000)
        assertTrue(state.down(3010))
        state.clear()
        state.nodeClick(4000)
        assertTrue(state.outside(4150))
    }

    @Test
    fun outsideRestartsIdleWhileConfirmedDownBlocksResume() {
        val state = Takeover(10)
        state.dispatched(2000)
        assertFalse(state.outside(2050))
        assertTrue(state.outside(3500))
        assertTrue(state.outside(10000))
        assertEquals(10L, state.remaining(10000))
        state.down(11000)
        assertFalse(state.outside(11100))
        assertNull(state.remaining(30000))
        state.up(31000)
        assertEquals(0L, state.remaining(41000))
        state.clear()
        assertFalse(state.active)
    }
}
