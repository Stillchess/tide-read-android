package com.tide.watch.engine

import com.tide.watch.service.BrowsePlan
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class BrowsePlanTest {
    @Test
    fun onlyConfirmedReturnsCount() {
        val plan = BrowsePlan()
        assertTrue(plan.accept("当前候选笔记均已看过"))
        assertEquals(0, plan.completed)
        plan.scrolled()
        assertFalse(plan.accept("已停留，返回待确认"))
        assertEquals(0, plan.completed)
    }

    @Test
    fun separateEachVisitByASwipe() {
        val plan = BrowsePlan()
        repeat(3) {
            assertTrue(plan.accept("单篇完成 · 已返回"))
            assertFalse(plan.accept("单篇完成 · 已返回"))
            if (!plan.done) {
                assertTrue(plan.needsSwipe)
                plan.scrolled()
            }
        }
        assertTrue(plan.done)
        assertFalse(plan.needsSwipe)
    }
}
