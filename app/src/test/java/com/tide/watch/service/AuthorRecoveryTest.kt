package com.tide.watch.service

import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Snapshot
import org.junit.Assert.assertEquals
import org.junit.Test

class AuthorRecoveryTest {
    @Test
    fun profileWithCombinedCountersAndHiddenNote() {
        val frame = Snapshot(PageRecognizer.TARGET, setOf("12 关注", "粉丝 100", "123 获赞与收藏", "笔记", "1/12"))
        assertEquals(ResumeRoute.AUTHOR, ResumeRoute.choose(frame, Reason.UNKNOWN, true))
        for (marker in listOf("编辑资料", "说点什么", "搜索结果", "安全验证")) {
            val blocked = frame.copy(labels = frame.labels + marker)
            assertEquals(ResumeRoute.NONE, ResumeRoute.choose(blocked, Reason.UNKNOWN, true))
        }
    }
}
