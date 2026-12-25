package com.tide.watch.service

import com.tide.watch.engine.Reason
import org.junit.Assert.assertEquals
import org.junit.Test

class RecoveryTest {
    @Test
    fun missingPageAfterSecondOfTwelveRetainsTask() {
        val session = BrowsePlan(continuous = true)
        session.accept("单篇完成 · 已返回")
        assertEquals(Recovery.WAIT, Recovery.decide(Reason.UNKNOWN, false))
        assertEquals(Recovery.DETAIL, Recovery.decide(Reason.UNKNOWN, true))
        assertEquals(Recovery.LIST, Recovery.decide(Reason.READY, true))
        session.scrolled()
        assertEquals(1, session.completed)
    }

    @Test
    fun staleDetailNeverOverridesProtection() {
        for (reason in listOf(Reason.LOCKED, Reason.VERIFY)) {
            assertEquals(Recovery.STOP, Recovery.decide(reason, true))
        }
        for (reason in listOf(Reason.SYSTEM, Reason.FOREIGN, Reason.INPUT, Reason.NO_ROOT)) {
            assertEquals(Recovery.WAIT, Recovery.decide(reason, true))
        }
    }
}
