package com.tide.watch.service

import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Snapshot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrolledNoteTest {
    @Test
    fun hiddenPagerAndNavigationGuards() {
        val note = Snapshot(PageRecognizer.TARGET, setOf("回复", "昨天"))
        assertTrue(PageSafety.scrolledNote(note, Reason.UNKNOWN, true))
        assertFalse(PageSafety.scrolledNote(note, Reason.UNKNOWN, false))
        for (reason in listOf(Reason.INPUT, Reason.VERIFY, Reason.SYSTEM, Reason.READY)) {
            assertFalse(PageSafety.scrolledNote(note, reason, true))
        }
        for (label in listOf("搜索", "取消", "推荐页", "安全验证", "用户主页")) {
            assertFalse(PageSafety.scrolledNote(note.copy(labels = note.labels + label), Reason.UNKNOWN, true))
        }
    }
}
