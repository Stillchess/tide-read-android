package com.tide.watch.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchReturnTest {
    @Test
    fun collapsedSearchWithAdAfterBack() {
        val frame = Snapshot(PageRecognizer.TARGET, setOf("家居", "搜索", "广告"))
        assertTrue(FeedCheck.returnedSearch(frame, true, "家居"))
        assertFalse(FeedCheck.returnedSearch(frame, false, "家居"))
        assertFalse(FeedCheck.returnedSearch(frame, true, "宠物"))
        for (marker in listOf("安全验证", "第2张，共5张", "用户主页", "推荐页", "视频详情")) {
            assertFalse(FeedCheck.returnedSearch(frame.copy(labels = frame.labels + marker), true, "家居"))
        }
    }
}
