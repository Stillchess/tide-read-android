package com.tide.watch.service

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingFlowTest {
    private val header = VisibleLine("共 2 条评论", 15, 20)
    private val first = VisibleLine("回复", 33, 35)
    private val second = VisibleLine("回复", 68, 70)
    private val prose = VisibleLine("长文".repeat(80), 10, 90)
    private val one = ReadingStep(Section.COMMENTS, 1, false)

    @Test
    fun oneScreenDoesNotSwipeEvenWithFourConfigured() {
        for (video in listOf(true, false)) {
            assertEquals(one, ReadingFlow(4, video).next(listOf(header, first, second)))
            assertEquals(one, ReadingFlow(4, video).next(listOf(first, VisibleLine("没有更多评论了", 80, 85))))
        }
    }

    @Test
    fun proseNeverConsumesFirstCommentScreen() {
        val flow = ReadingFlow(4, false)
        assertEquals(ReadingStep(Section.BODY, 1, true), flow.next(listOf(prose)))
        val mixed = listOf(prose.copy(top = 1, bottom = 13), header, first, second)
        assertEquals(ReadingStep(Section.BODY, 2, false), flow.next(mixed))
        assertEquals(one, flow.next(mixed))
    }

    @Test
    fun clippedReplyAndLongCommentDoNotBecomeBody() {
        val flow = ReadingFlow(2, false)
        val clipped = listOf(header, prose.copy(top = 21), first, second.copy(bottom = 99))
        assertEquals(ReadingStep(Section.COMMENTS, 1, true), flow.next(clipped))
        assertEquals(ReadingStep(Section.COMMENTS, 2, false), flow.next(listOf(prose, second)))
    }

    @Test
    fun noCommentsOrDisabledStillReadsBody() {
        val empty = listOf(prose, VisibleLine("暂无评论", 91, 94))
        for (cap in listOf(0, 4)) {
            val flow = ReadingFlow(cap, false)
            assertEquals(ReadingStep(Section.BODY, 1, false), flow.next(empty))
            assertEquals(Section.END, flow.next(empty).section)
        }
    }

    @Test
    fun findingTheHeaderDoesNotSpendBudget() {
        val flow = ReadingFlow(1, false)
        assertEquals(Section.POSITION, flow.next(listOf(header.copy(top = 85, bottom = 88))).section)
        assertEquals(one, flow.next(listOf(header, first)))
    }

    @Test
    fun missingReplyLabelsAndClippedLongText() {
        val visible = listOf(header, VisibleLine("刚刚", 40, 42), VisibleLine("5分钟前", 66, 69))
        assertEquals(one, ReadingFlow(4, false).next(visible))
        val overflow = visible + prose.copy(top = 75, bottom = 108)
        assertEquals(ReadingStep(Section.COMMENTS, 1, true), ReadingFlow(4, false).next(overflow))
    }

    @Test
    fun noMovementStopsWithoutSecondDwell() {
        val flow = ReadingFlow(4, false)
        assertEquals(Section.COMMENTS, flow.next(listOf(header, first)).section)
        assertEquals(Section.END, flow.next(listOf(header, first)).section)
    }
}
