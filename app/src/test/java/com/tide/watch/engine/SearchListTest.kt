package com.tide.watch.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchListTest {
    private val results = Snapshot(PageRecognizer.TARGET, setOf("宠物", "综合", "视频", "广告"))

    @Test
    fun adCardDoesNotBlockSearchResults() {
        assertTrue(FeedCheck.searchList(results, true, "宠物"))
        assertFalse(FeedCheck.searchList(results, false, "宠物"))
        assertFalse(FeedCheck.searchList(results, true, "家居"))
        assertFalse(TrialPolicy.candidate(setOf("广告"), emptyList()))
    }

    @Test
    fun cardCannotHideBlockersOrDetail() {
        for (label in listOf("安全验证", "网络异常", "图文详情", "用户主页")) {
            assertFalse(FeedCheck.searchList(results.copy(labels = results.labels + label), true, "宠物"))
        }
    }
}
