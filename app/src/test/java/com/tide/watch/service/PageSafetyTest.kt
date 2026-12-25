package com.tide.watch.service

import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Snapshot
import org.junit.Assert.*
import org.junit.Test

class PageSafetyTest {
    @Test
    fun profileRecoveryRequiresEvidenceAndNoBlocker() {
        val profile = Snapshot(PageRecognizer.TARGET, setOf("小红书号：示例", "粉丝"))
        assertTrue(PageSafety.canReturn(profile, Reason.UNKNOWN))
        assertFalse(PageSafety.canReturn(profile, Reason.FOREIGN))
        for (marker in listOf("滑动验证", "登录解锁", "综合", "第1张，共3张", "首页")) {
            assertFalse(PageSafety.canReturn(profile.copy(labels = profile.labels + marker), Reason.UNKNOWN))
        }
    }

    @Test
    fun onlyExplicitCommentsAndAnswers() {
        assertTrue(PageSafety.commentButton("评论 128"))
        assertFalse(PageSafety.commentButton("发布评论"))
        assertFalse(PageSafety.commentButton("回复"))
        assertTrue(PageSafety.commentSheet(setOf("共 8 条评论")))
        val answer = Snapshot(PageRecognizer.TARGET, setOf("问点点", "继续追问"))
        assertTrue(PageSafety.canReturn(answer, Reason.UNKNOWN))
        assertFalse(PageSafety.canReturn(answer.copy(labels = setOf("问点点")), Reason.UNKNOWN))
    }
}
