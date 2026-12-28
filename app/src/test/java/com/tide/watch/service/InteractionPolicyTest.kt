package com.tide.watch.service

import com.tide.watch.domain.InteractionRules
import com.tide.watch.domain.WatchConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InteractionPolicyTest {
    private val rules = InteractionRules(unlocked = true, automatic = true, terms = listOf("家具"))
    private val config = WatchConfig(interactions = rules, likeEnabled = true, favoriteEnabled = true)
    private val policy = InteractionPolicy(config)
    private val day = DailyActions("2026-12-27")

    @Test
    fun trackAloneSelectsRelatedContent() {
        for ((track, word) in mapOf("家居" to "新家", "美食" to "家常菜", "母婴" to "辅食", "美妆" to "粉底", "数码" to "显卡")) {
            val active = InteractionPolicy(WatchConfig(track = track))
            assertEquals(MatchSource.DETAIL, active.match(emptySet(), setOf(word)))
            assertEquals(MatchSource.NONE, active.match(setOf("星空观测"), emptySet()))
        }
    }

    @Test
    fun customTrackUsesExistingKeywordsWithoutChainingOrChangingThem() {
        val input = listOf("手冲咖啡入门", "观鸟技巧", "ＰｙＴｈｏｎ")
        val active = InteractionPolicy(config.copy(track = "周末日记", interactions = rules.copy(terms = input)))
        for (label in listOf("拿铁", "观鸟记录", "python", "周末日记")) {
            assertEquals(MatchSource.COVER, active.match(setOf(label), emptySet()))
        }
        assertEquals(MatchSource.NONE, active.match(setOf("新家"), emptySet()))
        assertEquals(3, input.size)
        assertEquals(MatchSource.NONE, policy.match(setOf("焦距"), emptySet()))
    }

    @Test
    fun gatesFailClosedInOrder() {
        assertEquals("LOCKED", InteractionPolicy(WatchConfig()).blocked(0L, false, day, 0L))
        assertEquals("ALL_DISABLED", InteractionPolicy(WatchConfig(interactions = rules)).blocked(0L, false, day, 0L))
        assertEquals("SHORT_DWELL", policy.blocked(4999L, false, day, 0L))
        assertEquals("NO_MATCH", policy.blocked(5000L, false, day, 0L))
        assertEquals(MatchSource.NONE, policy.match(setOf("旅行"), emptySet()))
        assertEquals(MatchSource.COVER, policy.match(setOf("实木家具"), emptySet()))
        assertNull(policy.blocked(5000L, true, day, 0L))
    }

    @Test
    fun oneGlobalCooldownSurvivesMidnightAndClockRollback() {
        val after = day.confirmed(ActionType.SAVE, 90000L).on("2026-12-28")
        assertEquals(0, after.saves)
        assertEquals("COOLDOWN", policy.blocked(5000L, true, after, 134999L))
        assertEquals("COOLDOWN", policy.blocked(5000L, true, after, 200L))
        assertNull(policy.blocked(5000L, true, after, 135000L))
        val fast = InteractionPolicy(config.copy(interactions = rules.copy(cooldown = 1)))
        assertEquals("COOLDOWN", fast.blocked(5000L, true, after, 99999L))
        assertNull(fast.blocked(5000L, true, after, 100000L))
    }

    @Test
    fun actionsDrawSeparatelyAndRespectTheirOwnCaps() {
        assertNull(policy.rejection(ActionType.LIKE, day) { 14 })
        assertEquals("DRAW_MISS", policy.rejection(ActionType.LIKE, day) { 15 })
        assertNull(policy.rejection(ActionType.SAVE, day) { 4 })
        assertEquals("DRAW_MISS", policy.rejection(ActionType.SAVE, day) { 5 })
        assertEquals("DAILY_CAP", policy.rejection(ActionType.LIKE, day.copy(likes = 30)) { error("cap") })
        assertEquals("DAILY_CAP", policy.rejection(ActionType.SAVE, day.copy(saves = 10)) { error("cap") })
        val manual = InteractionPolicy(config.copy(interactions = rules.copy(automatic = false)))
        assertNull(manual.rejection(ActionType.LIKE, day) { error("manual") })
        val saveOnly = InteractionPolicy(config.copy(likeEnabled = false))
        assertEquals("DISABLED", saveOnly.rejection(ActionType.LIKE, day) { error("disabled") })
        assertNull(saveOnly.rejection(ActionType.SAVE, day) { 0 })
    }

    @Test
    fun toolbarBoundariesAndComments() {
        assertTrue(LikePolicy.allowed(ActionType.LIKE, false, 0.42f, 0.84f))
        assertFalse(LikePolicy.allowed(ActionType.SAVE, false, 0.47f, 0.90f))
        assertFalse(LikePolicy.allowed(ActionType.LIKE, false, 0.92f, 0.55f))
        assertTrue(LikePolicy.allowed(ActionType.SAVE, true, 0.78f, 0.45f))
        assertFalse(LikePolicy.allowed(ActionType.LIKE, true, 0.8f, 0.97f))
        assertFalse(LikePolicy.allowed(ActionType.LIKE, true, 0.8f, 0.44f))
        assertTrue(LikePolicy.safe(setOf("回复", "点赞 88")))
        assertEquals(LikeStatus.LIKED, LikePolicy.classify("取消赞", false, false))
        assertEquals(LikeStatus.MANUAL, LikePolicy.classify("1.5万赞", false, false))
        assertEquals(LikeStatus.LIKED, LikePolicy.identify(ActionType.SAVE, "已收藏", "", false, false))
        assertEquals(LikeStatus.MANUAL, LikePolicy.identify(ActionType.SAVE, "收藏 123", "", false, false))
        assertEquals(LikeStatus.UNKNOWN, LikePolicy.identify(ActionType.SAVE, "点赞", "", false, true))
    }
}
