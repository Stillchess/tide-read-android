package com.tide.watch.service

import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Snapshot
import org.junit.Assert.assertEquals
import org.junit.Test

class ResumeRouteTest {
    @Test
    fun updateNoticePrecedesAuthorAndCannotOverrideVerification() {
        val labels = setOf("开始关注作者的个性化更新通知", "粉丝", "关注", "获赞与收藏")
        val frame = Snapshot(PageRecognizer.TARGET, labels)
        assertEquals(ResumeRoute.NOTICE, ResumeRoute.choose(frame, Reason.UNKNOWN, true))
        assertEquals(ResumeRoute.NONE, ResumeRoute.choose(frame, Reason.VERIFY, true))
        assertEquals(ResumeRoute.NONE, ResumeRoute.choose(frame, Reason.INPUT, false))
        val feed = frame.copy(labels = setOf("个性化更新通知", "推荐页", "首页", "发现"))
        assertEquals(ResumeRoute.NONE, ResumeRoute.choose(feed, Reason.READY, false))
    }

    @Test
    fun authorThenHomeRequiresTwoDifferentActions() {
        val author = Snapshot(PageRecognizer.TARGET, setOf("获赞与收藏", "关注", "粉丝"))
        val home = Snapshot(PageRecognizer.TARGET, setOf("首页", "发现", "推荐页"))
        assertEquals(ResumeRoute.AUTHOR, ResumeRoute.choose(author, Reason.UNKNOWN, true))
        assertEquals(ResumeRoute.HOME, ResumeRoute.choose(home, Reason.WAIT, true))
        assertEquals(ResumeRoute.NONE, ResumeRoute.choose(home, Reason.READY, false))
        for (reason in listOf(Reason.INPUT, Reason.VERIFY, Reason.FOREIGN, Reason.LOCKED)) {
            assertEquals(ResumeRoute.NONE, ResumeRoute.choose(author, reason, true))
            assertEquals(ResumeRoute.NONE, ResumeRoute.choose(home, reason, true))
        }
    }
}
