package com.tide.watch.service

import com.tide.watch.engine.PhonePolicy
import org.junit.Assert.*
import org.junit.Test

class CruisePolicyTest {
    @Test
    fun manualAndAutomaticTakeover() {
        val manual = Takeover(0)
        assertTrue(manual.down(2000))
        manual.up(3000)
        assertNull(manual.remaining(90000))
        val auto = Takeover(25)
        auto.dispatched(1000)
        assertFalse(auto.down(1800))
        assertTrue(auto.down(2200))
        auto.up(3000)
        assertEquals(1L, auto.remaining(27000))
        auto.down(27500)
        assertNull(auto.remaining(28000))
        auto.up(29000)
        assertEquals(0L, auto.remaining(54000))
        auto.clear()
        assertNull(auto.remaining(55000))
    }

    @Test
    fun rotateAfterCompletedOrExhaustedResults() {
        val cycle = SearchCycle(listOf("甲", "乙"), "甲", 2)
        assertNull(cycle.next("单篇完成 · 已返回"))
        assertNull(cycle.next("已跳过并返回"))
        assertEquals("乙", cycle.next("单篇完成 · 已返回"))
        repeat(2) { assertNull(cycle.next("当前候选笔记均已看过")) }
        assertEquals("甲", cycle.next("未找到可确认的笔记封面"))
        assertTrue(PhonePolicy.aiCard("参考 12 篇笔记生成"))
        assertFalse(PhonePolicy.aiCard("厨房收纳"))
    }
}
