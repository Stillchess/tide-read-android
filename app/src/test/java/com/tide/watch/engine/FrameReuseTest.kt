package com.tide.watch.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class FrameReuseTest {
    @Test
    fun reusesClassificationOnlyWithinOneSnapshot() {
        val frame = Snapshot(PageRecognizer.TARGET, setOf("视频详情"))
        assertSame(PageRecognizer.recognize(frame), PageRecognizer.recognize(frame))
        val blocked = frame.copy(labels = frame.labels + "安全验证")
        assertEquals(Screen.VERIFY, PageRecognizer.recognize(blocked).screen)
        assertEquals(Screen.SYSTEM, PageRecognizer.recognize(frame.copy(app = "other")).screen)
        assertEquals(Screen.VIDEO, PageRecognizer.recognize(frame).screen)
    }

    @Test
    fun duplicatePageNumbersAgreeButConflictsRemainAmbiguous() {
        val labels = setOf("第3张，共8张", "3/8", "3 of 8", "文字", "0/8")
        assertEquals(3 to 8, TrialPolicy.imageIndex(labels))
        assertNull(TrialPolicy.imageIndex(labels + "4/8"))
        assertEquals(DetailKind.IMAGE, TrialPolicy.kind(labels, false, false))
        assertEquals(DetailKind.UNKNOWN, TrialPolicy.kind(labels, false, true))
    }
}
