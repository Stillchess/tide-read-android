package com.tide.watch.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommentViewportTest {
    @Test
    fun shortThreadsAndChangingClocks() {
        assertEquals("bottom", CommentViewport().end(setOf("暂无评论")))
        val page = CommentViewport()
        assertNull(page.end(setOf("第一条", "刚刚")))
        assertNull(page.end(setOf("第二条", "刚刚")))
        assertEquals("unchanged", page.end(setOf("第二条", "1分钟前")))
        assertEquals("bottom", page.end(setOf("第三条", "没有更多评论了")))
        assertNull(CommentViewport().end(setOf("第二条")))
    }
}
