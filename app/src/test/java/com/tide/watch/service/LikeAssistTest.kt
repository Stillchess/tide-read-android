package com.tide.watch.service

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.tide.watch.engine.DetailKind
import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Snapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class LikeAssistTest {
    private val helper = LikeAssist()
    private val image = DetailKind.IMAGE

    @Suppress("DEPRECATION")
    private fun sample(
        label: String = "未点赞",
        title: String = "作品标题示例 #家居",
    ): Reading {
        val button =
            AccessibilityNodeInfo.obtain().apply {
                contentDescription = label
                isEnabled = true
                isVisibleToUser = true
                isClickable = true
                setBoundsInScreen(Rect(400, 900, 500, 980))
            }
        val snapshot = Snapshot(PageRecognizer.TARGET, setOf(title, label))
        return Reading(Reason.UNKNOWN, snapshot, Rect(0, 0, 600, 1000), 33, listOf(button))
    }

    @Test
    fun confirmationIsSingleUseAndVerified() {
        var clicks = 0
        helper.observe(sample(), image)
        assertEquals(LikeStatus.AVAILABLE, helper.offer?.status)
        assertTrue(helper.confirm(sample(), image) { ++clicks == 1 })
        assertFalse(helper.confirm(sample(), image) { ++clicks == 1 })
        assertTrue(helper.verify(sample("已点赞"), image))
        assertEquals(LikeStatus.LIKED, helper.offer?.status)
        helper.clear()
        helper.observe(sample(), image)
        assertFalse(helper.confirm(sample(), image) { ++clicks == 1 })
        assertEquals(1, clicks)
    }

    @Test
    fun changedOrUnsafeFramesCannotConsumeAConfirmation() {
        val original = sample()
        val other =
            listOf(
                sample("已点赞"),
                sample("点赞"),
                sample(title = "不同的作品 #家居"),
                sample().copy(id = 34),
                sample().copy(reason = Reason.INPUT),
                sample().copy(reason = Reason.VERIFY),
                sample().copy(visibleNodes = original.visibleNodes + sample().visibleNodes),
                sample().copy(frame = Snapshot(PageRecognizer.TARGET, setOf("确认支付", "作品标题示例 #家居"))),
            )
        for (item in other) {
            helper.observe(original, image)
            assertFalse(helper.confirm(item, image) { error("unexpected click") })
        }
    }

    @Test
    fun videoNeedsAPlayerAndAnUnambiguousState() {
        val frame = sample()
        val video = DetailKind.VIDEO
        helper.observe(frame, video)
        assertEquals(LikeStatus.UNKNOWN, helper.offer?.status)
        val seek = AccessibilityNodeInfo().apply { className = "android.widget.SeekBar" }
        val player = frame.copy(visibleNodes = frame.visibleNodes + seek)
        helper.observe(player, video)
        assertEquals(LikeStatus.AVAILABLE, helper.offer?.status)
        assertFalse(helper.confirm(player, video) { false })
        assertEquals(LikeStatus.UNCERTAIN, helper.offer?.status)
    }

    @Test
    fun k60CountOnlyButtonNeverSendsALike() {
        val frame = sample("点赞 5656")
        helper.observe(frame, image)
        assertEquals(LikeStatus.MANUAL, helper.offer?.status)
        assertFalse(helper.confirm(frame, image) { error("unsafe click") })
        helper.observe(sample("已点赞 5657"), image)
        assertEquals(LikeStatus.LIKED, helper.offer?.status)
        helper.observe(sample("未点赞", "无标签"), image)
        assertEquals(LikeStatus.MANUAL, helper.offer?.status)
    }

    @Test
    fun visualResultIsReadOnlyAndScopedToOneStay() {
        val frame = sample("点赞 5656")
        helper.observe(frame, image)
        val old = requireNotNull(helper.target)
        helper.observe(frame, image)
        helper.applyVision(old, Heart.FILLED, frame, image)
        assertEquals(LikeStatus.MANUAL, helper.offer?.status)
        helper.applyVision(requireNotNull(helper.target), Heart.OUTLINE, frame, image)
        assertEquals(LikeStatus.OUTLINE, helper.offer?.status)
        assertFalse(helper.confirm(frame, image) { error("vision cannot click") })
        helper.observe(frame, image)
        helper.applyVision(requireNotNull(helper.target), Heart.FILLED, frame, image)
        assertEquals(LikeStatus.FILLED, helper.offer?.status)
        helper.observe(frame, image)
        helper.applyVision(requireNotNull(helper.target), Heart.OUTLINE, frame.copy(id = 76), image)
        assertEquals(null, helper.offer)
    }

    @Test
    fun readOnlyModeNeverDispatchesEvenForExplicitlyUncheckedNodes() {
        val observer = LikeAssist(readOnly = true)
        observer.observe(sample(), image)
        assertEquals(LikeStatus.ACCESSIBLE, observer.offer?.status)
        assertFalse(observer.confirm(sample(), image) { error("read only") })
    }

    @Test
    fun saveHasItsOwnStateAndDoesNotToggleAnExistingFavorite() {
        val save = LikeAssist(action = ActionType.SAVE)
        save.observe(sample("已收藏"), image)
        assertEquals(LikeStatus.LIKED, save.offer?.status)
        assertFalse(save.confirm(sample("已收藏"), image) { error("cancel") })
        save.observe(sample("未收藏"), image)
        assertEquals(ActionType.SAVE, save.offer?.action)
        assertTrue(save.confirm(sample("未收藏"), image) { true })
        assertTrue(save.verify(sample("取消收藏"), image))
        save.observe(sample("未收藏"), image)
        assertFalse(save.confirm(sample("未收藏"), image) { error("duplicate") })
    }

    @Test
    fun interactionCountersPersistAndResetByDate() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val prefs = app.getSharedPreferences("exit-test", 0)
        prefs.edit().clear().apply()
        InteractionLedger(prefs).also {
            it.reserve(ActionType.LIKE, "test-like")
            it.resolve(ActionType.LIKE, "test-like")
        }
        InteractionLedger(prefs).also {
            it.reserve(ActionType.SAVE, "test-save")
            it.resolve(ActionType.SAVE, "test-save")
        }
        val today = InteractionLedger(prefs).today()
        assertEquals(1, today.likes)
        assertEquals(1, today.saves)
        prefs.edit().putString("day", "2000-01-01").apply()
        val tomorrow = InteractionLedger(prefs).today()
        assertEquals(0, tomorrow.likes)
        assertEquals(0, tomorrow.saves)
        assertEquals(today.last, tomorrow.last)
    }

    @Test
    fun noRetriesOnUnconfirmedOutcome() {
        helper.observe(sample(), image)
        assertTrue(helper.confirm(sample(), image) { true })
        assertFalse(helper.verify(sample(), image))
        assertEquals(LikeStatus.UNCERTAIN, helper.offer?.status)
        helper.observe(sample(), image)
        assertFalse(helper.confirm(sample(), image) { error("unexpected retry") })
    }
}
