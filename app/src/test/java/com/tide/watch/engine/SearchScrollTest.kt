package com.tide.watch.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchScrollTest {
    private val frame = Snapshot(PageRecognizer.TARGET, setOf("搜索", "综合", "图文", "广告"))

    @Test
    fun collapsedHeaderRequiresConfirmedScroll() {
        assertTrue(FeedCheck.continuedSearch(frame, "收纳", true))
        assertFalse(FeedCheck.continuedSearch(frame, "收纳", false))
        assertFalse(FeedCheck.continuedSearch(frame, "", true))
        assertTrue(FeedCheck.continuedSearch(frame.copy(labels = setOf("收纳", "广告")), "收纳", true))
    }

    @Test
    fun collapsedSearchAfterBackNeedsStableReplacementWindow() {
        val probe = SearchReturnProbe(1)
        val list = frame.copy(labels = setOf("搜索", "收纳", "广告"))

        fun observe(
            id: Int,
            snapshot: Snapshot,
        ) = probe.observe(id, FeedCheck.returnedSearch(snapshot, true, "收纳"))
        assertFalse(observe(2, list))
        assertFalse(observe(2, list.copy(labels = list.labels + "安全验证")))
        assertFalse(observe(2, list))
        assertFalse(observe(3, list))
        assertTrue(observe(3, list))
        assertTrue(observe(1, list))
    }

    @Test
    fun rejectChangedPage() {
        for (marker in listOf("安全验证", "推荐页", "第1张，共5张", "用户主页", "视频详情", "网络异常")) {
            assertFalse(FeedCheck.continuedSearch(frame.copy(labels = frame.labels + marker), "收纳", true))
        }
    }
}
