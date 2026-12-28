package com.tide.watch.service

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.tide.watch.domain.InteractionRules
import com.tide.watch.domain.WatchConfig
import com.tide.watch.engine.DetailKind
import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Snapshot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class InteractionFlowTest {
    private val prefs =
        RuntimeEnvironment.getApplication().getSharedPreferences("flow", 0).also {
            it.edit().clear().apply()
        }
    private val ledger = InteractionLedger(prefs)
    private val rules = InteractionRules(unlocked = true, automatic = true, terms = listOf("家居"))
    private val config =
        WatchConfig(interactions = rules, likeEnabled = true, favoriteEnabled = true, searchTerm = "宠物")
    private val kind = DetailKind.IMAGE
    private val decisions = mutableListOf<Decision>()
    private val clicks = mutableListOf<String>()
    private var guard: String? = null
    private var page = frame()
    private val note = CompletedNote(3, kind, NoteIdentity.capture(page, kind), 6000, MatchSource.DETAIL, 1)
    private val ports =
        InteractionPorts(
            PageReader { page },
            VisionScanner { Heart.UNKNOWN },
            NodeClicker { node ->
                clicks.add(node.text.toString())
                node.text = node.text.toString().replace("未", "已")
                true
            },
            { guard },
            { true },
            {},
            random =
                object : Random() {
                    override fun nextBits(bitCount: Int) = 0
                },
            pause = {},
            settle = {},
        )

    private fun node(
        label: String,
        x: Int,
        y: Int,
    ) = AccessibilityNodeInfo().apply {
        isVisibleToUser = true
        isEnabled = true
        isClickable = y >= 840
        text = label
        setBoundsInScreen(Rect(x, y, x + 90, y + 50))
    }

    private fun frame(
        title: String = "家居收纳心得",
        like: String = "未点赞",
        save: String = "未收藏",
    ): Reading {
        val nodes = listOf(node("作者甲", 100, 50), node(title, 110, 300), node(like, 500, 900), node(save, 700, 900))
        val labels = nodes.map { it.text.toString() }.toSet() + setOf("返回", "说点什么")
        return Reading(Reason.UNKNOWN, Snapshot(PageRecognizer.TARGET, labels), Rect(0, 0, 1000, 1000), 3, nodes)
    }

    private fun flow(
        options: WatchConfig = config,
        io: InteractionPorts = ports,
    ) = InteractionFlow(options, ledger, io) { _, decision, _ -> decisions.add(decision) }

    private fun evaluate(
        engine: InteractionFlow = flow(),
        item: CompletedNote = note,
    ) {
        decisions.clear()
        runBlocking { engine.evaluate(item) }
        assertEquals(2, decisions.size)
    }

    @Test
    fun automaticRelevanceUsesContentAndExclusions() {
        val active = rules.copy(excluded = listOf("踩坑"))
        val policy = InteractionPolicy(config.copy(interactions = active, searchTerm = "家居"))

        fun source(
            a: String,
            b: String,
        ) = policy.match(setOf(a), setOf(b))
        assertEquals(MatchSource.COVER, source("家居", "新家"))
        assertEquals(MatchSource.DETAIL, source("入住", "家居"))
        assertEquals(MatchSource.DETAIL, source("", "我的新家"))
        assertEquals(MatchSource.NONE, source("灵感", "正文"))
        assertEquals(MatchSource.EXCLUDED, source("家居", "广告"))
        assertEquals(MatchSource.EXCLUDED, source("踩坑", "新家"))
        evaluate(item = note.copy(source = MatchSource.EXCLUDED))
        assertTrue(clicks.isEmpty())
    }

    @Test
    fun directModeSkipsDrawButNotBudget() {
        val active = rules.copy(direct = true, likePercent = 0, combo = false)
        val options = config.copy(interactions = active)
        val policy = InteractionPolicy(options)
        assertEquals(
            "DAILY_CAP",
            policy.rejection(ActionType.LIKE, DailyActions("", unknownLikes = 30)) { error("draw") },
        )
        evaluate(flow(options))
        assertEquals(1, clicks.size)
        assertEquals("COMBO_DISABLED", decisions.last().reason)
    }

    @Test
    fun sampledIntervalPersistsAndStopsAtBoundary() {
        val active = rules.copy(cooldown = 20, cooldownMax = 35)
        val options = config.copy(interactions = active)
        val policy = InteractionPolicy(options)
        val random = Random(37)
        assertEquals((20..35).toSet(), List(1000) { policy.interval(random) }.toSet())
        assertEquals(130, active.hourlySlots())
        evaluate(flow(options))
        val daily = InteractionLedger(prefs).today()
        assertTrue(daily.interval in 20..35)
        val until = daily.last + daily.interval * 1000L
        assertEquals("COOLDOWN", policy.blocked(5000, true, daily, until - 1))
        assertEquals(null, policy.blocked(5000, true, daily, until))
    }

    @Test
    fun takeoverBetweenActionsStopsSave() {
        val io =
            ports.copy(pause = {
                assertTrue(it in 1200L..2200L)
                guard = "CONTROL_CHANGED"
            })
        evaluate(flow(io = io))
        assertEquals(1, clicks.size)
        assertEquals("CONTROL_CHANGED", decisions.last().reason)
    }

    @Test
    fun entryOnlyMatchesVisibleContent() {
        val identity = requireNotNull(note.identity)
        assertEquals(MatchSource.DETAIL, flow().policy.match(emptySet(), identity.content))
        assertEquals(MatchSource.COVER, flow().policy.match(setOf("家居"), identity.content))
        assertEquals(
            MatchSource.NONE,
            flow().policy.match(emptySet(), requireNotNull(NoteIdentity.capture(frame("宠物"), kind)).content),
        )
        assertFalse(identity.matches(frame("家居另一个作品"), kind))
        assertFalse(identity.matches(page.copy(id = 5), kind))
        assertFalse(identity.matches(page, DetailKind.VIDEO))
        evaluate(item = note.copy(identity = null))
        assertEquals(listOf("NO_IDENTITY", "ABORTED_BY_PREV_ACTION"), decisions.map { it.reason })
    }

    @Test
    fun scrolledCommentsKeepFixedAnchorsWithoutHashtag() {
        page = frame("回复")
        evaluate()
        assertEquals(2, clicks.size)
        assertFalse(requireNotNull(note.identity).matches(page.copy(visibleNodes = page.visibleNodes.drop(1)), kind))
        assertTrue(LikePolicy.safe(setOf("回复", "展开回复", "共3条回复", "购买后验证了订单，未收到广告赞助")))
        for (label in listOf("登录", "安全验证", "确认支付", "选择收藏夹")) {
            assertFalse(LikePolicy.safe(setOf(label)))
        }
    }

    @Test
    fun ambiguousOrActiveNeverClicks() {
        for (sample in listOf(
            frame(like = "已点赞", save = "已收藏"),
            frame(like = "点赞 9", save = "收藏 8"),
            page.copy(visibleNodes = page.visibleNodes + page.visibleNodes),
        )) {
            page = sample
            evaluate()
            assertTrue(clicks.isEmpty())
        }
        assertTrue(prefs.all.isEmpty())
    }

    @Test
    fun visualConflictAndUnknownNeverClick() {
        val options = config.copy(interactions = rules.copy(visualCheck = true))
        for (icon in listOf(Heart.FILLED, Heart.UNKNOWN)) {
            evaluate(flow(options, ports.copy(scanner = VisionScanner { icon })))
            assertTrue(clicks.isEmpty())
            assertTrue(decisions.all { it.outcome == Outcome.RECOGNIZE_FAIL })
        }
    }

    @Test
    fun readOnlyAndLockedNeverWrite() {
        evaluate(flow(config.copy(heartVision = true), ports.copy(scanner = VisionScanner { Heart.OUTLINE })))
        assertTrue(decisions.all { it.outcome == Outcome.PREVIEW_ONLY })
        evaluate(flow(config.copy(interactions = rules.copy(unlocked = false))))
        assertTrue(decisions.all { it.reason == "LOCKED" })
        assertTrue(clicks.isEmpty())
        assertTrue(prefs.all.isEmpty())
    }

    @Test
    fun takeoverAndImeInvalidatePendingApproval() {
        for (block in listOf("CONTROL_CHANGED", "KEYBOARD")) {
            guard = null
            val options = config.copy(interactions = rules.copy(automatic = false))
            evaluate(
                flow(
                    options,
                    ports.copy(ask = {
                        guard = block
                        true
                    }),
                ),
            )
            assertEquals(listOf(block, "ABORTED_BY_PREV_ACTION"), decisions.map { it.reason })
            assertTrue(clicks.isEmpty())
        }
    }

    @Test
    fun onlyOneOrBothAndDisabledReasons() {
        for ((like, save) in listOf(true to false, false to true, true to true)) {
            clicks.clear()
            page = frame()
            prefs.edit().clear().apply()
            evaluate(flow(config.copy(likeEnabled = like, favoriteEnabled = save)))
            val expected = listOfNotNull(if (like) "未点赞" else null, if (save) "未收藏" else null)
            assertEquals(expected, clicks)
            assertEquals(expected.size, decisions.count { it.outcome == Outcome.CONFIRMED })
        }
    }

    @Test
    fun numericSaveRequiresFreshStar() {
        page = frame(save = "收藏 99")
        val options = config.copy(likeEnabled = false, interactions = rules.copy(visualCheck = true))
        val scanner = VisionScanner { if (clicks.isEmpty()) Heart.OUTLINE else Heart.FILLED }
        evaluate(flow(options, ports.copy(scanner = scanner)))
        assertEquals(listOf("收藏 99"), clicks)
        assertEquals(1, ledger.today().saves)
    }

    @Test
    fun rejectedLikeDoesNotSuppressSave() {
        val send =
            NodeClicker { node ->
                if ("赞" in node.text.toString()) false else ports.clicker.send(node)
            }
        evaluate(flow(io = ports.copy(clicker = send)))
        assertEquals(listOf(Outcome.CLICK_FAIL, Outcome.CONFIRMED), decisions.map { it.outcome })
        assertEquals(0, ledger.today().unknownLikes)
        assertEquals(1, ledger.today().saves)
    }

    @Test
    fun unknownIsChargedOnceAndSurvivesNewFlow() {
        var requests = 0
        val io =
            ports.copy(
                clicker =
                    NodeClicker {
                        requests++
                        true
                    },
            )
        val options = config.copy(favoriteEnabled = false)
        evaluate(flow(options, io))
        assertEquals(Outcome.OUTCOME_UNKNOWN, decisions.first().outcome)
        assertTrue(prefs.contains("unknown:LIKE/${note.identity!!.key}"))
        assertEquals("ABORTED_BY_PREV_ACTION", decisions.last().reason)
        val day = InteractionLedger(prefs).today()
        assertEquals(0, day.likes)
        assertEquals(1, day.unknownLikes)
        assertTrue(day.last > 0)
        evaluate(flow(options, io))
        assertEquals("PERSISTED_UNKNOWN", decisions.first().reason)
        val later = java.time.Clock.offset(io.clock, java.time.Duration.ofMinutes(1))
        evaluate(flow(options, io.copy(clock = later)))
        assertEquals("PERSISTED_UNKNOWN", decisions.first().reason)
        assertEquals(1, requests)
        val capped = InteractionPolicy(config.copy(interactions = rules.copy(likeLimit = 1, favoriteLimit = 1)))
        assertEquals("DAILY_CAP", capped.rejection(ActionType.LIKE, day) { error("no draw") })
        assertEquals("DAILY_CAP", capped.rejection(ActionType.SAVE, day.copy(unknownSaves = 1)) { error("no draw") })
    }

    @Test
    fun cancellationWhileSettlingStillLeavesTwoTerminals() {
        val io = ports.copy(settle = { throw kotlinx.coroutines.CancellationException("stop") })
        try {
            evaluate(flow(io = io))
            error("cancellation lost")
        } catch (_: kotlinx.coroutines.CancellationException) {
            assertEquals(listOf("CANCELLED_AFTER_SEND", "ABORTED_BY_PREV_ACTION"), decisions.map { it.reason })
            assertEquals(1, ledger.today().unknownLikes)
            assertEquals(1, clicks.size)
        }
    }

    @Test
    fun widthGrowthAfterDigitRolloverIsReadOnlyTolerance() {
        page = frame(like = "点赞 99")
        val options = config.copy(favoriteEnabled = false, interactions = rules.copy(visualCheck = true))
        val io =
            ports.copy(
                scanner = VisionScanner { if (clicks.isEmpty()) Heart.OUTLINE else Heart.FILLED },
                clicker =
                    NodeClicker {
                        clicks.add("sent")
                        it.text = "点赞 100"
                        it.setBoundsInScreen(Rect(500, 900, 602, 950))
                        true
                    },
            )
        evaluate(flow(options, io))
        assertEquals(Outcome.CONFIRMED, decisions.first().outcome)
        assertEquals(0, ledger.today().unknownLikes)
        assertEquals(1, ledger.today().likes)
    }

    @Test
    fun missDoesNotConsumeKeyAndStalePositionCannotClick() {
        val draws = ArrayDeque(listOf(99, 0))
        val random =
            object : Random() {
                override fun nextBits(bitCount: Int) = error("use nextInt")

                override fun nextInt(until: Int) = draws.removeFirst()
            }
        val engine = flow(config.copy(favoriteEnabled = false), ports.copy(random = random))
        evaluate(engine)
        assertEquals("DRAW_MISS", decisions.first().reason)
        evaluate(engine)
        assertEquals(1, clicks.size)
        prefs.edit().clear().apply()
        page = frame()
        val change =
            ports.copy(ask = {
                page.visibleNodes[2].setBoundsInScreen(Rect(500, 900, 602, 950))
                true
            })
        evaluate(flow(config.copy(favoriteEnabled = false, interactions = rules.copy(automatic = false)), change))
        assertEquals("TARGET_CHANGED", decisions.first().reason)
        assertEquals(1, clicks.size)
    }

    @Test
    fun videoNeedsSeekOrStableRightRail() {
        val video = DetailKind.VIDEO
        val helper = LikeAssist(verifiedKey = "verified")
        helper.observe(page, video)
        assertEquals("MEDIA_CHANGED", helper.failure)
        page.visibleNodes[2].setBoundsInScreen(Rect(850, 480, 940, 540))
        page.visibleNodes[3].setBoundsInScreen(Rect(850, 640, 940, 700))
        helper.observe(page, video)
        assertEquals(LikeStatus.AVAILABLE, helper.offer?.status)
        helper.observe(page.copy(visibleNodes = page.visibleNodes.dropLast(1)), video)
        assertEquals(LikeStatus.UNKNOWN, helper.offer?.status)
    }

    @Test
    fun noSearchOrCommentMatchAndNoBorrowedToolbar() {
        val pet = frame("宠物")
        val extra = node("家居", 220, 480).apply { viewIdResourceName = "app:id/search_keyword" }
        val pageWithComment =
            pet.copy(
                visibleNodes = pet.visibleNodes + extra + node("全部评论", 50, 550) + node("家居", 50, 650),
            )
        val id = requireNotNull(NoteIdentity.capture(pageWithComment, kind))
        assertEquals(MatchSource.NONE, flow().policy.match(emptySet(), id.content))
        page = frame("回复")
        page.visibleNodes[2].setBoundsInScreen(Rect(770, 850, 850, 880))
        evaluate(flow(config.copy(favoriteEnabled = false)))
        assertEquals("TOOLBAR_CHANGED", decisions.first().reason)
        assertTrue(clicks.isEmpty())
    }

    @Test
    fun unknownStarBlocksSaveAndSelectedNodesRemainUntouched() {
        page = frame(like = "已点赞", save = "收藏 15")
        evaluate(flow(config.copy(interactions = rules.copy(visualCheck = true))))
        assertEquals(listOf("ALREADY_ACTIVE", "VISION_UNKNOWN"), decisions.map { it.reason })
        assertTrue(clicks.isEmpty())
        assertTrue(prefs.all.isEmpty())
    }

    @Test
    fun onlyInlineMentionsCanPassOnAnchoredComments() {
        val text = "我购买后检查订单，验证了这条广告文案"
        val snapshot = Snapshot(PageRecognizer.TARGET, setOf("返回", "回复", "说点什么", text))
        assertEquals(com.tide.watch.engine.Screen.UNKNOWN, LikePolicy.screen(snapshot))
        assertEquals(com.tide.watch.engine.Screen.AD, LikePolicy.screen(snapshot.copy(labels = snapshot.labels + "赞助")))
    }

    @Test
    fun inconsistentTextAndIconCannotUndoFavorite() {
        page = frame(save = "未收藏")
        page.visibleNodes.last().contentDescription = "已收藏，点击查看收藏夹分组"
        val options = config.copy(likeEnabled = false, interactions = rules.copy(visualCheck = true))
        evaluate(flow(options, ports.copy(scanner = VisionScanner { Heart.OUTLINE })))
        assertEquals("ALREADY_ACTIVE", decisions.last().reason)
        assertTrue(clicks.isEmpty())
    }

    @Test
    fun revisionChangeDuringScreenshotStopsBothActions() {
        var revision = 1L
        val io =
            ports.copy(
                guard = { if (it == revision) null else "CONTROL_CHANGED" },
                scanner =
                    VisionScanner {
                        revision++
                        Heart.OUTLINE
                    },
            )
        evaluate(flow(config.copy(interactions = rules.copy(visualCheck = true)), io))
        assertEquals(listOf("CONTROL_CHANGED", "ABORTED_BY_PREV_ACTION"), decisions.map { it.reason })
        assertTrue(clicks.isEmpty())
        assertTrue(prefs.all.isEmpty())
    }

    @Test
    fun scannerFailureGetsTerminalWithoutSending() {
        val broken = ports.copy(scanner = VisionScanner { error("offline") })
        evaluate(flow(config.copy(interactions = rules.copy(visualCheck = true)), broken))
        assertEquals(listOf("INTERRUPTED", "ABORTED_BY_PREV_ACTION"), decisions.map { it.reason })
        assertTrue(clicks.isEmpty())
        assertTrue(prefs.all.isEmpty())
    }

    private fun k60Comments(): Reading {
        val comments = frame("回复", like = "点赞 99", save = "收藏 12")
        val snapshot = requireNotNull(comments.frame)
        return comments.copy(frame = snapshot.copy(labels = snapshot.labels - "返回"))
    }

    @Test
    fun k60MissingBackLabelStillChecksBothIconsOnVerifiedAlbum() {
        page = k60Comments()
        val scanned = mutableListOf<ActionType>()
        val io =
            ports.copy(
                noteActivity = { 3 },
                scanner =
                    VisionScanner {
                        scanned.add(it.offer.action)
                        Heart.OUTLINE
                    },
            )
        evaluate(flow(config.copy(heartVision = true), io), note.copy(albumScrolled = true))
        assertEquals(ActionType.entries.toList(), scanned)
        assertTrue(decisions.all { it.outcome == Outcome.PREVIEW_ONLY })
        assertTrue(clicks.isEmpty())
        assertTrue(prefs.all.isEmpty())
    }

    @Test
    fun missingBackCannotUseWindowAloneOrBorrowACommentHeart() {
        page = k60Comments()
        val item = note.copy(albumScrolled = true)
        val io = ports.copy(noteActivity = { 3 })
        evaluate(flow(io = io))
        assertEquals("NO_ALBUM_CONTINUITY", decisions.first().reason)
        evaluate(flow(), item)
        assertEquals("NO_ALBUM_CONTINUITY", decisions.first().reason)
        page.visibleNodes.first().text = "作者乙"
        evaluate(flow(io = io), item)
        assertEquals("HEADER_CHANGED", decisions.first().reason)
        page = k60Comments()
        page = page.copy(visibleNodes = page.visibleNodes + node("点赞 9", 840, 860))
        evaluate(flow(io = io), item)
        assertEquals("AMBIGUOUS_TOOLBAR", decisions.first().reason)
        page = k60Comments()
        page.visibleNodes.last().setBoundsInScreen(Rect(810, 900, 900, 950))
        evaluate(flow(io = io), item)
        assertEquals("TOOLBAR_CHANGED", decisions.first().reason)
        assertTrue(clicks.isEmpty())
        assertTrue(prefs.all.isEmpty())
    }

    @Test
    fun losingActivityDuringScanCancelsThePendingAction() {
        page = k60Comments()
        var activity = 3
        val io =
            ports.copy(
                noteActivity = { activity },
                scanner =
                    VisionScanner {
                        activity = -1
                        Heart.OUTLINE
                    },
            )
        val options = config.copy(interactions = rules.copy(visualCheck = true))
        evaluate(flow(options, io), note.copy(albumScrolled = true))
        assertEquals(listOf("NO_ALBUM_CONTINUITY", "ABORTED_BY_PREV_ACTION"), decisions.map { it.reason })
        assertTrue(clicks.isEmpty())
        assertTrue(prefs.all.isEmpty())
    }

    @Test
    fun commentNameBelowFixedHeaderDoesNotReplaceAuthor() {
        val comments = k60Comments()
        page = comments.copy(visibleNodes = comments.visibleNodes + node("读者昵称", 120, 110))
        val item = note.copy(albumScrolled = true)
        val options = config.copy(heartVision = true)
        val io = ports.copy(noteActivity = { 3 }, scanner = VisionScanner { Heart.OUTLINE })
        evaluate(flow(options, io), item)
        assertEquals(listOf("MANUAL", "MANUAL"), decisions.map { it.reason })
        assertTrue(prefs.all.isEmpty())
        assertTrue(clicks.isEmpty())
        page.visibleNodes.first().text = "另一作者"
        evaluate(flow(options, io), item)
        assertEquals("HEADER_CHANGED", decisions.first().reason)
    }

    private fun longNote(
        title: String,
        body: String,
    ): Reading {
        val entry = frame(title)
        entry.visibleNodes[1].viewIdResourceName = "app:id/note_title"
        val paragraph = node(body, 120, 490).apply { viewIdResourceName = "app:id/note_body" }
        return entry.copy(visibleNodes = entry.visibleNodes + paragraph)
    }

    @Test
    fun scrollingBodyNeedsVerifiedAlbumAndFixedToolbar() {
        val original = longNote("同一个标题", "最开始的内容")
        val item = note.copy(identity = NoteIdentity.capture(original, kind), albumScrolled = true)
        val next = longNote("同一个标题", "下一屏新正文")
        assertEquals(null, item.rejection(next, 3))
        assertEquals("CONTENT_CHANGED", item.rejection(next, -1))
        assertEquals("CONTENT_CHANGED", item.rejection(longNote("标题已换", "下一屏新正文"), 3))
        next.visibleNodes[3].setBoundsInScreen(Rect(815, 900, 905, 950))
        assertEquals("TOOLBAR_CHANGED", item.rejection(next, 3))
    }

    @Test
    fun expandedDescriptionNeedsLongMatchingPrefix() {
        fun description(text: String) = frame(text).also { it.visibleNodes[1].viewIdResourceName = "app:id/note_desc" }
        val start = "这是正文开头足够长的一段内容"
        val entry = NoteIdentity.capture(description("$start…"), kind)
        val item = note.copy(identity = entry, albumScrolled = true)
        assertEquals(null, item.rejection(description("${start}展开后面的部分"), 3))
        assertEquals("CONTENT_CHANGED", item.rejection(description("另一篇完全不同的正文"), 3))
    }

    @Test
    fun smallHeaderShiftNeedsSameAuthorAndStableButtons() {
        val item = note.copy(albumScrolled = true)
        val after = k60Comments()
        val author = after.visibleNodes.first()
        author.setBoundsInScreen(Rect(102, 53, 192, 103))
        assertEquals(null, item.rejection(after, 3))
        author.text = "作者乙"
        assertEquals("HEADER_CHANGED", item.rejection(after, 3))
        assertEquals("HEADER_MISSING", item.rejection(after.copy(visibleNodes = after.visibleNodes.drop(1)), 3))
    }

    @Test
    fun movedAuthorAndConflictingTitleStillFail() {
        page = k60Comments()
        val item = note.copy(albumScrolled = true)
        page.visibleNodes.first().setBoundsInScreen(Rect(100, 103, 190, 153))
        assertEquals("HEADER_CHANGED", item.rejection(page, 3))
        val comments = k60Comments()
        val title = node("不同笔记", 100, 200).apply { viewIdResourceName = "app:id/note_title" }
        page = comments.copy(visibleNodes = comments.visibleNodes + title)
        assertEquals("CONTENT_CHANGED", item.rejection(page, 3))
    }
}
