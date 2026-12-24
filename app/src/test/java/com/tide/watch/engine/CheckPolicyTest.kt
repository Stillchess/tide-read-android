package com.tide.watch.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class CheckPolicyTest {
    @Test
    fun parentTabEvidence() {
        val labels = setOf("首页", "发现", "推荐", "消息")
        val selected = setOf("首页", "发现")
        val miss = FeedCheck.explain(labels, selected)
        assertFalse(miss.hasSearch)
        assertFalse(miss.discovery)
        assertTrue(FeedCheck.explain(labels + "搜索", selected).discovery)
        assertFalse(miss.recommendSelected)
    }

    @Test
    fun awaitBranches() {
        listOf(Screen.AD, Screen.LIVE, Screen.SHOP, Screen.UNKNOWN).forEach {
            assertFalse(CheckPolicy.terminal(CheckPolicy.reason(it, false)))
        }
        assertTrue(CheckPolicy.terminal(CheckPolicy.reason(Screen.VERIFY, false)))
        assertTrue(CheckPolicy.terminal(CheckPolicy.reason(Screen.SYSTEM, false)))
        assertEquals(Reason.READY, CheckPolicy.reason(Screen.FEED, true))
    }

    @Test
    fun reasonsAreDistinct() {
        assertEquals("夜间静默", CheckPolicy.gate(Gate.QUIET).message)
        assertEquals("已到休息时间", CheckPolicy.gate(Gate.REST).message)
        assertEquals("已达到运行上限", CheckPolicy.gate(Gate.LIMIT).message)
        assertEquals(Reason.entries.size, Reason.entries.map { it.message }.distinct().size)
    }

    @Test
    fun scrollNeedsMatchingAppEventAndTime() {
        assertTrue(CheckPolicy.scroll(true, true, 20, 18))
        assertFalse(CheckPolicy.scroll(false, true, 20, 18))
        assertFalse(CheckPolicy.scroll(true, false, 20, 18))
        assertFalse(CheckPolicy.scroll(true, true, 17, 18))
        assertFalse(CheckPolicy.scroll(true, true, 20, 0))
    }

    @Test
    fun launchTransitionWaitsButLeavingAfterTargetStops() {
        assertFalse(CheckPolicy.terminal(CheckPolicy.missingTarget(true)))
        assertTrue(CheckPolicy.terminal(CheckPolicy.missingTarget(false)))
        assertTrue(CheckPolicy.terminal(Reason.LOCKED))
        assertTrue(CheckPolicy.terminal(Reason.SYSTEM))
        assertTrue(CheckPolicy.terminal(Reason.VERIFY))
    }
}
