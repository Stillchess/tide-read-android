package com.tide.watch.service

import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Snapshot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrolledNoteTest {
    @Test
    fun mixedTaskReturnsFromCommentsWithAdLabelsOnlyInKnownNote() {
        val note = Snapshot(PageRecognizer.TARGET, setOf("广告", "回复", "说点什么", "返回"))
        assertTrue(PageSafety.scrolledNote(note, Reason.WAIT, true))
        assertFalse(PageSafety.scrolledNote(note, Reason.WAIT, false))
        assertFalse(PageSafety.scrolledNote(note, Reason.INPUT, true))
        assertFalse(PageSafety.scrolledNote(note.copy(labels = setOf("广告", "返回")), Reason.WAIT, true))
        for (label in listOf("安全验证", "立即购买", "用户主页", "搜索结果", "发送")) {
            assertFalse(PageSafety.scrolledNote(note.copy(labels = note.labels + label), Reason.WAIT, true))
        }
    }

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
