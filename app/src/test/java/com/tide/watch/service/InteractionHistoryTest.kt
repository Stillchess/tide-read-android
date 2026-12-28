package com.tide.watch.service

import com.tide.watch.engine.DetailKind
import com.tide.watch.ui.screens.csvLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InteractionHistoryTest {
    private val id = NoteIdentity(1, DetailKind.IMAGE, setOf("正文"), emptySet(), null, title = "春天的家, \"书房\"")
    private val note = CompletedNote(1, DetailKind.IMAGE, id, 8000, MatchSource.COVER, 1)

    @Test
    fun twoActionsKeepSameWorkAndCsvQuotes() {
        val ok = Decision(Outcome.CONFIRMED, "ACTIVE")
        val like = InteractionHistory.event(note, "封面", ActionType.LIKE, ok, false, 42)
        val save = InteractionHistory.event(note, "封面", ActionType.SAVE, ok, false, 42)
        assertEquals("互动", like.kind)
        assertTrue(like.action.startsWith("已点赞 · 图文 · #"))
        assertTrue(save.action.startsWith("已收藏 · 图文 · #"))
        assertEquals(like.action.substringAfter("#"), save.action.substringAfter("#"))
        assertTrue(like.csvLine("12:00").contains("春天的家, \"\"书房\"\""))
        assertEquals(42L, like.taskId)
    }

    @Test
    fun onlyNewUnknownRequestsAreListed() {
        val video = note.copy(kind = DetailKind.VIDEO, identity = id.copy(title = null))
        val unknown = Decision(Outcome.OUTCOME_UNKNOWN, "CONTROL_CHANGED")
        val row = InteractionHistory.event(video, "窗边\n日落", ActionType.SAVE, unknown, false, 1)
        assertEquals("互动", row.kind)
        assertTrue(row.action.startsWith("收藏待核实 · 视频"))
        assertTrue(row.action.endsWith("窗边 日落"))
        for (result in listOf(
            unknown.copy(reason = "PERSISTED_UNKNOWN"),
            Decision(Outcome.CLICK_FAIL, "REQUEST_REJECTED"),
            Decision(Outcome.POLICY_SKIP, "NO_MATCH"),
            Decision(Outcome.RECOGNIZE_FAIL, "NO_IDENTITY"),
        )) {
            val diagnostic = InteractionHistory.event(note, "封面", ActionType.LIKE, result, false, 1)
            assertEquals("动作", diagnostic.kind)
            assertFalse(diagnostic.action.contains("春天"))
        }
        assertEquals("动作", InteractionHistory.event(note, "封面", ActionType.LIKE, unknown, true, 1).kind)
    }

    @Test
    fun coverFallbackIsBounded() {
        assertEquals("家居旅行", InteractionHistory.cover("视频", setOf("关注", "家居旅行", "30")))
        assertEquals("家".repeat(64) + "…", InteractionHistory.cover("家".repeat(100), emptySet()))
    }
}
