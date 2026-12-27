package com.tide.watch.service

import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Snapshot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchFallbackTest {
    private val pending = SearchFallback(1879, 1896)
    private val old = Snapshot(PageRecognizer.TARGET, setOf("昨天"))

    @Test
    fun oldNoteActivityWithoutPagerAfterSearchClosed() {
        assertTrue(pending.matches(old, Reason.UNKNOWN, 1873, 1873))
        for (window in listOf(1879, 1896, -1)) {
            assertFalse(pending.matches(old, Reason.UNKNOWN, window, window))
        }
        assertFalse(pending.matches(old, Reason.UNKNOWN, 1873, -1))
        assertFalse(pending.matches(old, Reason.UNKNOWN, 1873, 1896))
    }

    @Test
    fun blocksUnsafeOrUnrelatedScreens() {
        for (label in listOf("登录", "授权", "支付", "验证码", "用户主页", "搜索结果", "发送", "广告", "取消")) {
            assertFalse(label, pending.matches(old.copy(labels = setOf(label)), Reason.UNKNOWN, 1873, 1873))
        }
        for (reason in listOf(Reason.SYSTEM, Reason.INPUT, Reason.PAUSED, Reason.READY, Reason.VERIFY)) {
            assertFalse(pending.matches(old, reason, 1873, 1873))
        }
        assertFalse(pending.matches(old.copy(app = "other"), Reason.UNKNOWN, 1873, 1873))
    }
}
