package com.tide.watch.engine

import org.junit.Assert.*
import org.junit.Test

class PhonePolicyTest {
    @Test
    fun searchNeedsTheRequestedTerm() {
        val labels = setOf("综合", "视频", "衣柜")
        assertTrue(PhonePolicy.isSearch(labels, "衣柜"))
        assertFalse(PhonePolicy.isSearch(labels, "收纳"))
        assertFalse(PhonePolicy.isSearch(labels + "推荐页", "衣柜"))
    }

    @Test
    fun mediaBoundaries() {
        assertEquals(105, PhonePolicy.duration("视频时长 1分45秒"))
        assertNull(PhonePolicy.duration("发布时间 12:30"))
        assertEquals(3, PhonePolicy.target(5, 50))
        assertEquals(2 to 9, TrialPolicy.explicitIndex(setOf("第2页，共9页")))
    }

    @Test
    fun shortCommentsStopEarly() {
        assertEquals(1, PhonePolicy.comments(setOf("共 3 条评论"), 8))
        assertEquals(0, PhonePolicy.comments(setOf("没有更多了"), 8))
    }
}
