package com.tide.watch.engine

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class FeedCheckTest {
    private val tabs = setOf("首页", "发现", "推荐")
    private val selected = setOf("推荐")

    @Test
    fun requiresTargetAndSelectedTab() {
        val frame = FeedCheck.fromVisibleLabels(PageRecognizer.TARGET, tabs, selected)
        assertTrue(FeedCheck.accepts(frame))
        assertFalse(FeedCheck.accepts(frame.copy(app = "other")))
        assertFalse(FeedCheck.accepts(FeedCheck.fromVisibleLabels(PageRecognizer.TARGET, tabs, emptySet())))
    }

    @Test
    fun verificationAndAmbiguityOverrideTabs() {
        listOf("请完成验证", "验证码", "登录已失效", "图文详情", "网络异常", "直播中").forEach {
            val frame = FeedCheck.fromVisibleLabels(PageRecognizer.TARGET, tabs + it, selected)
            assertFalse(FeedCheck.accepts(frame))
        }
    }

    @Test
    fun discoveryWithParentTabSelection() {
        val labels = tabs + setOf("精选", "搜索", "消息", "我")
        val parents = setOf("首页", "发现")

        fun accepts(
            visible: Set<String>,
            active: Set<String>,
        ) = FeedCheck.accepts(FeedCheck.fromVisibleLabels(PageRecognizer.TARGET, visible, active))

        assertTrue(accepts(labels, parents))
        assertTrue(accepts(labels - "精选" - "消息", parents))
        assertFalse(accepts(labels - "搜索", parents))
        assertFalse(accepts(labels, parents - "首页"))
        assertFalse(accepts(labels, parents + "精选"))
        assertFalse(accepts(labels - "推荐", parents))
        assertFalse(accepts(labels + "安全验证", parents))
        assertFalse(accepts(labels + "图文详情", parents))
    }

    @Test
    fun adCardNeedsListAndVerifiedNavigation() {
        val frame = FeedCheck.fromVisibleLabels(PageRecognizer.TARGET, tabs + "广告", selected)
        assertTrue(FeedCheck.classify(frame, true) == Screen.FEED)
        assertFalse(FeedCheck.classify(frame, false) == Screen.FEED)
        for (label in listOf("安全验证", "开屏广告", "视频详情", "权限请求")) {
            assertFalse(FeedCheck.classify(frame.copy(labels = frame.labels + label), true) == Screen.FEED)
        }
        assertFalse(FeedCheck.classify(frame.copy(labels = setOf("广告")), true) == Screen.FEED)
    }

    @Test
    fun mixedCardsRequireConfirmedListAndNoBlockers() {
        val labels = tabs + setOf("广告", "直播中", "商品卡")
        val frame = FeedCheck.fromVisibleLabels(PageRecognizer.TARGET, labels, selected)
        assertTrue(FeedCheck.classify(frame, true) == Screen.FEED)
        assertFalse(FeedCheck.classify(frame, false) == Screen.FEED)
        listOf("请完成验证", "开屏广告", "权限请求", "图文详情").forEach { blocker ->
            assertFalse(FeedCheck.classify(frame.copy(labels = frame.labels + blocker), true) == Screen.FEED)
        }
    }

    @Test
    fun k60CollapsedTabsWithAdCard() {
        val parents = setOf("首页", "发现")
        val labels = parents + setOf("搜索", "消息", "我", "广告")
        val frame = FeedCheck.fromVisibleLabels(PageRecognizer.TARGET, labels, parents, true)
        assertTrue(FeedCheck.classify(frame, true) == Screen.FEED)
        val noList = FeedCheck.fromVisibleLabels(PageRecognizer.TARGET, labels, parents)
        assertFalse(FeedCheck.classify(noList, false) == Screen.FEED)
        val other = FeedCheck.fromVisibleLabels(PageRecognizer.TARGET, labels, parents + "精选", true)
        assertFalse(FeedCheck.classify(other, true) == Screen.FEED)
        for (block in listOf("安全验证", "版本更新", "开屏广告", "视频详情", "权限请求")) {
            assertFalse(FeedCheck.classify(frame.copy(labels = frame.labels + block), true) == Screen.FEED)
        }
    }
}
