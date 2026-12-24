package com.tide.watch.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoClockTest {
    @Test
    fun unreadableVideoDoesNotTerminateOrInflateTask() {
        val plan = BrowsePlan(continuous = true)
        assertEquals(9, VideoTiming.target(null, 9, 0, 180))
        assertEquals(64, VideoTiming.target(80, 9, 80, 180))
        assertEquals(180, VideoTiming.target(300, 9, 0, 180))
        assertTrue(plan.accept("已跳过并返回"))
        assertEquals(0, plan.completed)
        assertTrue(plan.needsSwipe)
        plan.scrolled()
        assertTrue(plan.accept("单篇完成 · 已返回"))
        assertEquals(1, plan.completed)
    }
}
