package com.tide.watch.service

import com.tide.watch.engine.DetailKind
import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Snapshot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResumeProbeTest {
    private val probe = ResumeProbe()
    private val movie = Snapshot(PageRecognizer.TARGET, setOf("返回", "搜索"))
    private val image = movie.copy(labels = setOf("第3张，共8张"))

    @Test
    fun detailFeedActivityWithoutNoteActivityEvent() {
        assertFalse(probe.matches(2112, Reason.UNKNOWN, movie, true))
        probe.remember(2112, DetailKind.VIDEO)
        assertTrue(probe.matches(2112, Reason.UNKNOWN, movie, true))
        assertFalse(probe.matches(2113, Reason.UNKNOWN, movie, true))
        assertFalse(probe.matches(2112, Reason.UNKNOWN, movie, false))
        assertFalse(probe.matches(2112, Reason.UNKNOWN, image, true))
    }

    @Test
    fun sameWindowAuthorOnlyMatchesAfterReturningToAlbum() {
        probe.remember(1966, DetailKind.IMAGE)
        val profile = image.copy(labels = image.labels + "用户主页")
        assertFalse(probe.matches(1966, Reason.UNKNOWN, profile, false))
        assertTrue(probe.matches(1966, Reason.UNKNOWN, image, false))
        assertFalse(probe.matches(1966, Reason.UNKNOWN, image, true))
        probe.remember(-1, DetailKind.UNKNOWN)
        assertFalse(probe.matches(1966, Reason.UNKNOWN, image, false))
    }

    @Test
    fun noShortcutOnUnsafeFrames() {
        probe.remember(2112, DetailKind.VIDEO)
        for (reason in listOf(Reason.INPUT, Reason.READY, Reason.VERIFY, Reason.SYSTEM, Reason.LOCKED)) {
            assertFalse(probe.matches(2112, reason, movie, true))
        }
        for (label in listOf("登录", "安全验证", "确认订单", "商品卡", "首页", "取消", "广告")) {
            assertFalse(probe.matches(2112, Reason.UNKNOWN, movie.copy(labels = movie.labels + label), true))
        }
        assertFalse(probe.matches(2112, Reason.UNKNOWN, movie.copy(app = "other"), true))
    }
}
