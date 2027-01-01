package com.tide.watch.service

import com.tide.watch.engine.DetailKind
import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Snapshot
import org.junit.Assert.*
import org.junit.Test

class ReadingRecoveryTest {
    private val empty = EditorState.EMPTY_COMMENT
    private val editor = Snapshot(PageRecognizer.TARGET, setOf("发送", "返回"))
    private val gate = KeyboardRecovery()

    @Test
    fun emptyMarkersEndBothFlowsAndAllowKnownAlbumReturn() {
        val probe = ResumeProbe()
        probe.remember(5, DetailKind.IMAGE)
        for (text in listOf(
            "暂时没有评论",
            "暂无评论，快来抢沙发",
            "还没有人评论哦",
            "抢首评",
            "共 0 条评论",
            "评论（0）",
            "暂无评论，快来发表第一条评论吧！",
            "还没有评论，快来抢首评",
        )) {
            val labels = setOf(text)
            assertTrue(text, PageSafety.commentSheet(labels))
            assertTrue(text, probe.comments(5, 5, Reason.UNKNOWN, editor.copy(labels = labels), false))
            assertFalse(probe.comments(5, 6, Reason.UNKNOWN, editor.copy(labels = labels), false))
            for (video in listOf(false, true)) {
                val step = ReadingFlow(4, video).next(listOf(VisibleLine(text, 50, 55)))
                assertEquals(text, ReadingStep(Section.END, 0, false), step)
            }
        }
    }

    @Test
    fun zeroButtonIsNotAnOpenSheetAndProseIsNotAnEmptyMarker() {
        assertTrue(CommentViewport.emptyLabel("评论 0"))
        assertFalse(PageSafety.commentSheet(setOf("评论 0")))
        for (value in listOf("共 10 条评论", "这篇暂无评论是否正常", "暂无评论是一句话", "评论", "加载中…")) {
            assertFalse(value, CommentViewport.emptyLabel(value))
        }
        val prose = VisibleLine("长文".repeat(80), 2, 76)
        val lines = listOf(prose, VisibleLine("还没有评论", 78, 81))
        val flow = ReadingFlow(4, false)
        assertEquals(ReadingStep(Section.BODY, 1, false), flow.next(lines))
        assertEquals(Section.END, flow.next(lines).section)
    }

    @Test
    fun imageEmptyAfterScrollingRequiresVerifiedContext() {
        val frame = editor.copy(labels = setOf("图文详情", "暂时还没有评论"))
        assertTrue(CommentViewport.empty(frame.labels))
        assertTrue(PageSafety.scrolledNote(frame, Reason.WAIT, true))
        assertFalse(PageSafety.scrolledNote(frame, Reason.WAIT, false))
        assertFalse(PageSafety.scrolledNote(frame, Reason.INPUT, true))
        assertFalse(PageSafety.scrolledNote(frame.copy(labels = frame.labels + "发送"), Reason.WAIT, true))
        val album = AlbumComments()
        album.afterScroll(1, 2)
        assertTrue(album.matches(frame, Reason.WAIT, 2, -1))
        assertFalse(album.matches(frame, Reason.WAIT, 3, -1))
    }

    @Test
    fun protectsDraftSearchAndUnsafeWindows() {
        assertEquals(empty, KeyboardRecovery.editor(true, "说点什么..."))
        assertEquals(EditorState.PROTECTED, KeyboardRecovery.editor(false, "说点什么..."))
        assertEquals(EditorState.PROTECTED, KeyboardRecovery.editor(true, "搜索"))
        assertEquals(EditorState.EMPTY_OTHER, KeyboardRecovery.editor(true, null))
        assertTrue(KeyboardRecovery.allowed(editor, empty, true))
        assertFalse(KeyboardRecovery.allowed(editor, empty, false))
        assertFalse(KeyboardRecovery.allowed(editor, EditorState.PROTECTED, true))
        assertFalse(KeyboardRecovery.allowed(editor.copy(app = "other"), empty, true))
        for (label in listOf("支付", "安全验证", "登录", "商品卡", "搜索", "用户主页", "私信", "密码")) {
            assertFalse(label, KeyboardRecovery.allowed(editor.copy(labels = editor.labels + label), empty, true))
        }
    }

    private fun observe(
        ms: Long,
        id: Int = 7,
        safe: Boolean = true,
    ) = gate.observe(ms, id, true, safe, Reason.INPUT)

    @Test
    fun sharedTimerWaitsFromLastInputOrRelease() {
        val timer = Takeover(10)
        timer.keyboard(100)
        assertEquals(1L, timer.remaining(10099))
        timer.activity(10099)
        assertEquals(10L, timer.remaining(10100))
        assertTrue(timer.down(10200))
        timer.activity(10300)
        assertNull(timer.remaining(25000))
        timer.up(26000)
        assertEquals(1L, timer.remaining(35999))
        assertEquals(0L, timer.remaining(36000))
        assertEquals(KeyboardStep.HIDE, observe(36000))
        timer.clear()
        timer.activity(37000)
        assertNull(timer.remaining(50000))
        val disabled = Takeover(0)
        disabled.keyboard(100)
        assertNull(disabled.remaining(50000))
    }

    @Test
    fun separateCommentPageCanReturnDirectlyOrInTwoSteps() {
        for (twoSteps in listOf(true, false)) {
            gate.reset()
            gate.activity(4145, true, 4144)
            gate.activity(4145, true, -1)
            assertEquals(4144, gate.origin(4145))
            assertEquals(KeyboardStep.HIDE, observe(10000, 4145))
            if (twoSteps) {
                fun blank(at: Long) = gate.observe(at, 4145, false, true, Reason.INPUT)
                assertEquals(KeyboardStep.WAIT, blank(11000))
                assertEquals(KeyboardStep.CLOSE_EDITOR, blank(12000))
                assertEquals(KeyboardStep.MANUAL, blank(15000))
            }
            gate.activity(4144, false, -1)
            assertEquals(-1, gate.origin(4145))
            assertEquals(KeyboardStep.RESCAN, gate.observe(16000, 4144, false, false, Reason.WAIT, true))
        }
    }

    @Test
    fun customHintRequiresConfirmedCommentPage() {
        val custom = KeyboardRecovery.editor(true, "留下你的想法")
        assertFalse(KeyboardRecovery.allowed(editor, custom, true))
        assertTrue(KeyboardRecovery.allowed(editor, custom, true, true))
        for (hint in listOf("搜索", "输入密码", "验证码", "私信")) {
            assertFalse(KeyboardRecovery.allowed(editor, KeyboardRecovery.editor(true, hint), true, true))
        }
        gate.activity(9, true, 8)
        assertEquals(KeyboardStep.HIDE, observe(10000, 9))
        assertEquals(KeyboardStep.MANUAL, gate.observe(12000, 9, false, false, Reason.INPUT))
    }

    @Test
    fun blankWithoutHintNeedsVerifiedActivity() {
        val blank = KeyboardRecovery.editor(true, null)
        assertFalse(KeyboardRecovery.allowed(editor, blank, true))
        assertTrue(KeyboardRecovery.allowed(editor, blank, true, true))
        assertTrue(KeyboardRecovery.allowed(editor.copy(labels = emptySet()), blank, true, true))
        assertFalse(KeyboardRecovery.allowed(editor, blank, false, true))
        assertFalse(KeyboardRecovery.allowed(editor, KeyboardRecovery.editor(false, null), true, true))
        gate.activity(9, true, -1)
        assertEquals(-1, gate.origin(9))
    }

    @Test
    fun missingActivityRequiresIndependentCommentEvidence() {
        val blank = EditorState.EMPTY_OTHER
        val common = editor.copy(labels = setOf("@", "表情", "发送"))
        assertFalse(gate.identify(4172, 4171, common, blank, false))
        val toolbar = common.copy(labels = common.labels + "写评论")
        assertFalse(gate.identify(4172, 4171, editor, blank, false))
        assertFalse(gate.identify(4172, -1, toolbar, blank, true))
        assertFalse(gate.identify(4171, 4171, toolbar, blank, true))
        assertFalse(gate.identify(4172, 4171, toolbar, EditorState.PROTECTED, true))
        assertFalse(gate.identify(4172, 4171, toolbar.copy(app = "other"), blank, true))
        assertFalse(gate.identify(4172, 4171, toolbar.copy(labels = toolbar.labels + "私信"), blank, true))
        assertTrue(gate.identify(4172, 4171, toolbar, blank, false))
        assertEquals(4171, gate.origin(4172))
        assertEquals(KeyboardStep.HIDE, observe(10000, 4172))
        assertEquals(KeyboardStep.RESCAN, gate.observe(11000, 4171, false, false, Reason.WAIT, true))
    }

    @Test
    fun commentWidgetWithHiddenSendAndCustomHint() {
        val page = editor.copy(labels = emptySet())
        assertTrue(gate.identify(4168, 4167, page, EditorState.EMPTY_OTHER, true))
        assertEquals(4167, gate.origin(4168))
        assertFalse(KeyboardRecovery.allowed(page, EditorState.PROTECTED, true, true))
        gate.activity(4200, false, -1)
        assertEquals(-1, gate.origin(4168))
    }

    @Test
    fun noRetryOrStaleBack() {
        assertEquals(KeyboardStep.HIDE, observe(10000))
        assertEquals(KeyboardStep.WAIT, observe(11000))
        assertEquals(KeyboardStep.MANUAL, observe(12000))
        assertEquals(KeyboardStep.MANUAL, observe(13000, id = 8))
        assertEquals(KeyboardStep.MANUAL, gate.observe(14000, 7, false, false, Reason.INPUT))
        assertEquals(KeyboardStep.MANUAL, gate.observe(15000, 7, false, false, Reason.WAIT))
        assertEquals(KeyboardStep.RESCAN, gate.observe(15000, 7, false, false, Reason.WAIT, true))
        gate.reset()
        assertEquals(KeyboardStep.MANUAL, observe(16000, safe = false))
        assertEquals(KeyboardStep.MANUAL, gate.observe(17000, 7, true, true, Reason.VERIFY))
    }
}
