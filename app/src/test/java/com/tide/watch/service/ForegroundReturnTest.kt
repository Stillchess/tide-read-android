package com.tide.watch.service

import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Snapshot
import org.junit.Assert.assertEquals
import org.junit.Test

class ForegroundReturnTest {
    private val target = Snapshot(PageRecognizer.TARGET, setOf("图片页码"))
    private val probe = ForegroundReturn(0L)

    @Test
    fun k60StillShowingTideAfterQuarterSecond() {
        assertEquals(ReturnStep.WAIT, probe.observe(250, -1, Reason.FOREIGN, null))
        assertEquals(ReturnStep.WAIT, probe.observe(450, -1, Reason.NO_ROOT, null))
        assertEquals(ReturnStep.WAIT, probe.observe(650, 21, Reason.UNKNOWN, target))
        assertEquals(ReturnStep.RESCAN, probe.observe(850, 21, Reason.UNKNOWN, target))
    }

    @Test
    fun neverTrustDifferentWindowsOrTransientOverlays() {
        assertEquals(ReturnStep.WAIT, probe.observe(200, 11, Reason.READY, target))
        assertEquals(ReturnStep.WAIT, probe.observe(400, 12, Reason.READY, target))
        assertEquals(ReturnStep.WAIT, probe.observe(600, 12, Reason.SYSTEM, null))
        assertEquals(ReturnStep.WAIT, probe.observe(800, 12, Reason.READY, target))
        assertEquals(ReturnStep.RESCAN, probe.observe(1000, 12, Reason.READY, target))
    }

    @Test
    fun unavailableOrBlockedTargetRemainsPaused() {
        assertEquals(ReturnStep.TIMEOUT, probe.observe(6000, -1, Reason.FOREIGN, null))
        for (reason in listOf(Reason.INPUT, Reason.VERIFY, Reason.LOCKED)) {
            assertEquals(ReturnStep.BLOCKED, probe.observe(200, 17, reason, target))
        }
        for (label in listOf("登录", "立即付款", "确认订单", "安全验证")) {
            val prompt = target.copy(labels = setOf(label))
            assertEquals(ReturnStep.BLOCKED, probe.observe(200, 17, Reason.UNKNOWN, prompt))
        }
    }
}
