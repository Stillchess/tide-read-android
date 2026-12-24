package com.tide.watch.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContinuousPlanTest {
    @Test
    fun continuesPastTrialLimitsAndStopsOnFailure() {
        val plan = BrowsePlan(continuous = true)
        repeat(15) {
            assertTrue(plan.accept("单篇完成 · 已返回"))
            assertTrue(plan.needsSwipe)
            plan.scrolled()
        }
        assertEquals(15, plan.completed)
        assertFalse(plan.done)
        assertFalse(plan.accept("请本人完成验证"))
    }
}
