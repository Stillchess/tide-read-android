package com.tide.watch.service

import com.tide.watch.engine.Reason
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowseGuardTest {
    @Test
    fun unconfirmedTurnRequiresSuccessfulGestureAndStablePageEvidence() {
        for (reason in listOf(Reason.CANCELLED, Reason.REJECTED, Reason.TIMEOUT, Reason.PAUSED, Reason.READY)) {
            val probe = AlbumTurnProbe(reason, 2 to 7)
            probe.observe(2 to 7)
            assertFalse(probe.unchanged)
            probe.observe(2 to 7)
            assertEquals(reason == Reason.READY, probe.unchanged)
            probe.observe(null)
            probe.observe(2 to 7)
            assertFalse(probe.unchanged)
        }
        val moved = AlbumTurnProbe(Reason.READY, 2 to 7)
        moved.observe(2 to 7)
        moved.observe(3 to 7)
        assertFalse(moved.unchanged)
        val plan = BrowsePlan(continuous = true)
        assertFalse(plan.accept("翻页未确认"))
        assertTrue(plan.accept("已跳过并返回"))
        assertEquals(0, plan.completed)
    }

    @Test
    fun retriesAreBoundedAndRequireRealRecoveryOrManualResumeToReset() {
        val guard = BrowseGuard()
        guard.sync(7)
        assertEquals(600L, guard.retryDelay())
        guard.sync(7)
        assertEquals(1200L, guard.retryDelay())
        assertNull(guard.retryDelay())
        guard.sync(8)
        assertEquals(600L, guard.retryDelay())
        guard.reset()
        assertEquals(600L, guard.retryDelay())
    }

    @Test
    fun onlyRepeatedIdenticalEmptyListsTripTheGuard() {
        val guard = BrowseGuard()
        repeat(3) { assertFalse(guard.listStuck(1879, 1)) }
        assertFalse(guard.listStuck(1880, 1))
        repeat(3) { assertFalse(guard.listStuck(1880, 2)) }
        assertTrue(guard.listStuck(1880, 2))
        guard.reset()
        assertFalse(guard.listStuck(1880, 2))
    }

    @Test
    fun onlyStaleTreeFailuresBecomeRetryable() {
        val cancel = CancellationException()
        assertSame(cancel, runCatching { readNodes { throw cancel } }.exceptionOrNull())
        val security = SecurityException()
        assertSame(security, runCatching { readNodes { throw security } }.exceptionOrNull())
        for (error in listOf(IllegalStateException(), IndexOutOfBoundsException())) {
            assertTrue(runCatching { readNodes { throw error } }.exceptionOrNull() is ReadInterrupted)
        }
    }

    @Test
    fun stalledReadIsCancelledWithoutLeavingAnActionRunning() =
        runBlocking {
            val timer = ReadingWatchdog(10L) { System.nanoTime() / 1000000L }
            var closed = false
            val failure =
                runCatching {
                    timer.monitor({ false }) {
                        try {
                            delay(1000L)
                        } finally {
                            closed = true
                        }
                    }
                }.exceptionOrNull()
            assertTrue(closed)
            assertEquals("watchdog", (failure as ReadInterrupted).causeCode)
        }

    @Test
    fun manualControlAndOngoingReadingDoNotTriggerTimeout() =
        runBlocking {
            var now = 0L
            val timer = ReadingWatchdog(10L) { now }
            val value =
                timer.monitor({ true }) {
                    now = 20L
                    delay(25L)
                    42
                }
            assertEquals(42, value)
            timer.monitor({ false }) {
                repeat(4) {
                    now += 9L
                    timer.pulse()
                    delay(12L)
                }
            }
        }
}
