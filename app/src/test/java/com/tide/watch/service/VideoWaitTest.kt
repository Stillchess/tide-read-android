package com.tide.watch.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoWaitTest {
    @Test
    fun limitUsesItemTimeInsteadOfPollCount() {
        val wait = VideoWait(52000L, 180)
        assertFalse(wait.expired(231999L))
        assertTrue(wait.expired(232000L))
        assertEquals(180, wait.seconds(232500L))
        assertEquals(0, VideoWait(232500L, 180).seconds(232500L))
    }

    @Test
    fun skipRequiresReturnAndDoesNotCountAsCompletion() {
        val plan = BrowsePlan(continuous = true)
        assertFalse(plan.accept("已停留，返回待确认"))
        assertFalse(plan.needsSwipe)
        assertTrue(plan.accept("已跳过并返回"))
        assertTrue(plan.needsSwipe)
        assertEquals(0, plan.completed)
        plan.scrolled()
        assertTrue(plan.accept("单篇完成 · 已返回"))
        assertEquals(1, plan.completed)
    }
}
