package com.tide.watch.service

import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Snapshot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumCommentsTest {
    private val context = AlbumComments()
    private val note = Snapshot(PageRecognizer.TARGET, setOf("回复"))

    private fun matches() = context.matches(note, Reason.UNKNOWN, 1873, -1)

    @Test
    fun missingActivityAfterAlbumScroll() {
        assertFalse(matches())
        context.afterScroll(1853, 1873)
        for (label in listOf("回复", "展开回复", "回复 @用户", "暂无评论", "说点什么", "评论12", "共 6 条评论")) {
            assertTrue(label, context.matches(note.copy(labels = setOf(label)), Reason.UNKNOWN, 1873, -1))
        }
        assertTrue(matches())
        context.clear()
        assertFalse(matches())
    }

    @Test
    fun rejectsUnrelatedWindowsAndInvalidatesContext() {
        for (source in listOf(-1, 1873)) {
            context.afterScroll(source, 1873)
            assertFalse(matches())
        }
        context.afterScroll(1853, 1873)
        assertFalse(context.matches(note, Reason.UNKNOWN, 1853, -1))
        assertFalse(matches())
        context.afterScroll(1853, 1873)
        assertFalse(context.matches(note, Reason.UNKNOWN, 1873, 1872))
        assertFalse(matches())
    }

    @Test
    fun noReturnWithoutCommentEvidenceOrWhenBlocked() {
        context.afterScroll(1853, 1873)
        assertFalse(context.matches(note.copy(labels = setOf("昨天")), Reason.UNKNOWN, 1873, -1))
        for (reason in listOf(Reason.PAUSED, Reason.SYSTEM, Reason.READY, Reason.INPUT, Reason.WAIT)) {
            assertFalse(context.matches(note, reason, 1873, -1))
        }
        for (label in listOf("安全验证", "授权", "登录", "支付", "用户主页", "立即购买", "搜索", "首页", "取消", "广告")) {
            assertFalse(label, context.matches(note.copy(labels = note.labels + label), Reason.UNKNOWN, 1873, -1))
        }
        assertFalse(context.matches(note.copy(app = "other"), Reason.UNKNOWN, 1873, -1))
    }
}
