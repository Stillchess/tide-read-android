package com.tide.watch.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.tide.watch.TideApp
import com.tide.watch.data.SeenNoteEntity
import com.tide.watch.engine.DetailKind
import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.PhonePolicy
import com.tide.watch.engine.Playback
import com.tide.watch.engine.PlaybackTracker
import com.tide.watch.engine.PlayerTime
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Screen
import com.tide.watch.engine.Strategy
import com.tide.watch.engine.TrialPolicy
import kotlinx.coroutines.delay
import java.security.MessageDigest

private data class Card(
    val key: String?,
    val node: AccessibilityNodeInfo?,
    val area: Rect,
    val media: DetailKind,
    val duration: Int?,
)

private data class Detail(
    val kind: DetailKind,
    val pager: AccessibilityNodeInfo?,
    val index: Pair<Int, Int>?,
    val playback: Playback?,
    val fraction: Float?,
    val swipeArea: Rect?,
    val windowId: Int,
    val viewport: Rect,
    val explicitAlbum: Boolean,
    val videoKey: Int? = null,
)

internal class NoteTrial(
    private val service: WatchService,
    private val reader: FeedReader,
    private val strategy: Strategy,
    private val excluded: List<String>,
    private val dedupe: Boolean,
    private val ready: suspend () -> Boolean,
    private val progress: (String) -> Unit,
    private val record: suspend (String) -> Unit,
) {
    private val dao = (service.application as TideApp).storage.repository.dao

    var completedType = ""
        private set
    private var requestedTab = ""
    private var canRecover = false
    private var sourceWindow = -1

    fun alignSearch(frame: Reading): Boolean {
        val term = reader.searchTerm
        if (term.isBlank() || frame.reason != Reason.READY) return false
        val root = frame.windowRoot ?: return false
        val tabs =
            when (strategy.mode) {
                1 -> setOf("视频")
                2 -> setOf("图文")
                else -> setOf("综合", "全部")
            }
        val bar =
            children(root).filter { node ->
                val rect = Rect()
                node.getBoundsInScreen(rect)
                rect.centerY() < frame.bounds.top + frame.bounds.height() / 4 &&
                    (node.text?.toString() in tabs || node.contentDescription?.toString() in tabs)
            }
        val target = bar.singleOrNull() ?: return false
        val parent = target.parent
        val tab =
            when {
                target.isClickable -> target
                parent != null && parent.isClickable && parent.childCount == 1 -> parent
                else -> return false
            }
        if (target.isSelected || tab.isSelected) {
            requestedTab = ""
            return false
        }
        val request = "$term/${frame.id}/${strategy.mode}"
        if (requestedTab == request) return false
        val clicked = service.clickNode(tab)
        if (clicked) requestedTab = request
        android.util.Log.i("TideTrial", "alignMode=${strategy.mode} clicked=$clicked window=${frame.id}")
        return clicked
    }

    suspend fun run(window: Int): String {
        incomplete = null
        android.util.Log.i("TideTrial", "allImages=${strategy.allImages} fullVideo=${strategy.fullVideo}")
        canRecover = false
        sourceWindow = window
        reader.rememberSource(window)
        emptyReason = "未找到可确认的笔记封面"
        val card = choose(window) ?: return emptyReason
        if (!service.serviceMayResume(strategy) || !ready()) return "任务已暂停"
        val current =
            cards(window).firstOrNull {
                it.key == card.key && it.area == card.area
            } ?: return "列表已变化"
        val opened =
            if (current.node != null) {
                service.clickNode(current.node)
            } else {
                service.tapCover(current.area, window)
            }
        android.util.Log.i("TideTrial", "coverGesture=${current.node == null} opened=$opened")
        if (!opened) return "封面未能打开"
        canRecover = true
        reader.beforeOpeningNote()
        progress("正在识别笔记")
        val detail = waitForDetail() ?: return "详情未确认"
        return watchAndReturn(detail, window, card.key, current.duration)
    }

    fun isDetail(frame: Reading): Boolean =
        frame.reason in setOf(Reason.UNKNOWN, Reason.WAIT) && inspect()?.windowId == frame.id

    suspend fun resumeDetail(window: Int): String {
        canRecover = false
        incomplete = null
        if (!service.serviceMayResume(strategy) || !ready()) return "恢复等待"
        val detail = inspect() ?: return "页面待确认"
        if (detail.windowId != window) return "窗口变化"
        return watchAndReturn(detail, sourceWindow.takeIf { it >= 0 } ?: window, null)
    }

    private suspend fun watchAndReturn(
        detail: Detail,
        window: Int,
        key: String?,
        coverDuration: Int? = null,
    ): String {
        val message = if (detail.kind == DetailKind.VIDEO) "视频" else "图文"
        completedType = "完成$message"
        record("确认$message")
        skipped = false
        val success =
            try {
                when {
                    strategy.mode == 1 && detail.kind != DetailKind.VIDEO -> skip("仅视频 · 跳过图文")
                    strategy.mode == 2 && detail.kind != DetailKind.IMAGE -> skip("仅图文 · 跳过视频")
                    detail.kind == DetailKind.VIDEO -> watchVideo(detail, coverDuration)
                    else -> watchImages(detail)
                }
            } finally {
                service.stopStay()
            }
        if (!success) return incomplete ?: "页面变化或任务暂停"
        if (!skipped && strategy.commentDepth > 0 && detail.kind == DetailKind.VIDEO) {
            if (!readVideoComments(detail.windowId)) return "请确认视频评论页"
        }
        val readBody = !skipped && detail.kind == DetailKind.IMAGE
        val knownNote = readBody && detail.windowId >= 0 && detail.windowId == service.noteActivityWindow
        val commentsChanged = readBody && !readComments(detail.windowId)
        if (!ready() || !service.serviceMayResume(strategy) || !ready()) return "等待重新识别"
        if (readBody) {
            android.util.Log.i(
                "TideTrial",
                "commentsChanged=$commentsChanged knownNote=$knownNote id=${detail.windowId}",
            )
            if (!confirmAfterComments(detail, knownNote)) return "评论区已变化"
        }
        if (!ready()) return "等待恢复"
        val current = reader.read(false)
        if (current.id != detail.windowId || current.reason !in setOf(Reason.UNKNOWN, Reason.WAIT)) {
            return "已停留，窗口发生变化"
        }
        if (!sameDetail(current, detail) && !(readBody && commentWindow(current, knownNote))) return "已停留，页面已变化"
        canRecover = false
        if (!service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)) return "返回未成功"
        android.util.Log.i("TideTrial", "backSent=true detail=${detail.windowId} source=$window")
        reader.awaitSearchReturn(window)
        repeat(POLLS) {
            delay(TICK)
            if (!ready()) return "已停止"
            val list = reader.read(false)
            if (com.tide.watch.engine.CheckPolicy.terminal(list.reason)) return list.reason.message
            if (list.reason == Reason.READY) {
                if (!skipped) key?.let { dao.remember(SeenNoteEntity(it, System.currentTimeMillis())) }
                return if (skipped) "已跳过并返回" else "单篇完成 · 已返回"
            }
        }
        return "已停留，返回待确认"
    }

    suspend fun recoverKnownPage(): Boolean {
        if (!canRecover || !service.serviceMayResume(strategy) || !ready()) return false
        val frame = reader.read(false)
        val snapshot = frame.frame ?: return false
        if (!PageSafety.canReturn(snapshot, frame.reason)) {
            if (!PageSafety.adDetail(snapshot, frame.reason)) return false
            delay(TICK)
            if (!ready()) return false
            val check = reader.read(false)
            if (check.id != frame.id || !PageSafety.adDetail(check.frame ?: return false, check.reason)) return false
        }
        canRecover = false
        if (!service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)) return false
        reader.awaitSearchReturn(sourceWindow)
        record("恢复 · 离开误入页面")
        delay(SECOND)
        return true
    }

    private suspend fun readVideoComments(window: Int): Boolean {
        if (!service.serviceMayResume(strategy) || !ready()) return false
        val current = reader.read(false)
        if (current.id != window || inspect()?.kind != DetailKind.VIDEO) return false
        val root = current.windowRoot ?: return false
        val button =
            children(root).singleOrNull { node ->
                val rect = Rect()
                node.getBoundsInScreen(rect)
                node.isClickable && node.isEnabled && rect.centerX() > current.bounds.centerX() &&
                    listOfNotNull(node.text, node.contentDescription).any { PageSafety.commentButton(it.toString()) }
            } ?: return true
        if (current.frame?.labels?.let(PageSafety::commentSheet) == true) return true
        if (!service.clickNode(button)) return true
        delay(SECOND)
        if (!ready()) return false
        val sheet = reader.read(false)
        val labels = sheet.frame?.labels ?: return false
        if (!PageSafety.commentSheet(labels) || !videoSheet(sheet)) return false
        if (!readComments(sheet.id, true) || !ready()) return false
        val after = reader.read(false)
        if (after.id != sheet.id || !videoSheet(after)) return false
        if (!service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)) return false
        delay(SECOND)
        if (!ready()) return false
        val returned = reader.read(false)
        return returned.id == window && !videoSheet(returned) && inspect()?.kind == DetailKind.VIDEO
    }

    private fun videoSheet(frame: Reading): Boolean {
        val snapshot = frame.frame ?: return false
        return frame.reason in setOf(Reason.UNKNOWN, Reason.WAIT) &&
            PageRecognizer.recognize(snapshot).screen in setOf(Screen.UNKNOWN, Screen.VIDEO) &&
            PageSafety.commentSheet(snapshot.labels)
    }

    private fun commentWindow(
        frame: Reading,
        knownNote: Boolean,
    ): Boolean {
        val snapshot = frame.frame ?: return false
        val sameActivity = knownNote && frame.id == service.noteActivityWindow
        val confirmed = PageSafety.scrolledNote(snapshot, frame.reason, sameActivity)
        android.util.Log.i("TideTrial", "commentReturn=$confirmed sameActivity=$sameActivity reason=${frame.reason}")
        return confirmed
    }

    private suspend fun confirmAfterComments(
        detail: Detail,
        knownNote: Boolean,
    ): Boolean {
        var matches = 0
        repeat(3) {
            delay(TICK)
            if (!ready()) return false
            val frame = reader.read(false)
            if (frame.id != detail.windowId || frame.reason !in setOf(Reason.UNKNOWN, Reason.WAIT)) return false
            if (sameDetail(frame, detail)) return true
            matches = if (commentWindow(frame, knownNote)) matches + 1 else 0
            if (matches >= 2) return true
        }
        return false
    }

    private fun sameDetail(
        frame: Reading,
        detail: Detail,
    ): Boolean {
        val snapshot = frame.frame ?: return false
        val screen = PageRecognizer.recognize(snapshot).screen
        if (screen !in setOf(Screen.UNKNOWN, Screen.IMAGE, Screen.VIDEO)) return false
        val observed = inspect()
        if (observed != null) return observed.windowId == detail.windowId && observed.kind == detail.kind
        if (detail.kind != DetailKind.IMAGE) return false
        val labels = snapshot.labels
        if (labels.any { it in setOf("首页", "搜索结果", "综合", "发现", "推荐页") }) return false
        return commentPage(frame) ||
            (labels.any { it.startsWith("说点什么") } && labels.any { it == "回复" || it == "展开回复" })
    }

    private fun commentPage(frame: Reading): Boolean {
        val snapshot = frame.frame ?: return false
        if (frame.reason !in setOf(Reason.WAIT, Reason.UNKNOWN)) return false
        if (PageRecognizer.recognize(snapshot).screen !in setOf(Screen.UNKNOWN, Screen.IMAGE)) return false
        return (
            snapshot.labels.any { it == "返回" || it == "返回上一页" } ||
                TrialPolicy.explicitIndex(snapshot.labels) != null
        ) &&
            snapshot.labels.any { it.contains("条评论") || it == "回复" || it.contains("说点什么") }
    }

    private fun visibleLines(frame: Reading): List<VisibleLine> {
        val root = frame.windowRoot ?: return emptyList()
        val height = frame.bounds.height().coerceAtLeast(1)
        return children(root).flatMap { node ->
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (!Rect.intersects(rect, frame.bounds)) return@flatMap emptyList()
            val top = (rect.top - frame.bounds.top) * PERCENT / height
            val bottom = (rect.bottom - frame.bounds.top) * PERCENT / height
            listOfNotNull(node.text, node.contentDescription).mapNotNull {
                val label = it.toString().trim()
                if (label.isEmpty()) null else VisibleLine(label, top, bottom)
            }
        }.distinct()
    }

    private suspend fun readComments(
        window: Int,
        video: Boolean = false,
    ): Boolean {
        val limit = if (video) minOf(strategy.commentDepth, VIDEO_SCROLLS) else strategy.commentDepth
        val flow = ReadingFlow(limit, video)
        var moved = false
        while (true) {
            if (!service.serviceMayResume(strategy) || !ready()) return false
            val frame = reader.read(false)
            if (frame.id != window) return false
            if (video && !videoSheet(frame)) return false
            if (!video && !commentPage(frame) && !commentWindow(frame, window == service.noteActivityWindow)) {
                return !moved
            }
            val step = flow.next(visibleLines(frame))
            android.util.Log.i("TideTrial", "reading=$step window=$window")
            val message =
                when (step.section) {
                    Section.END -> return true
                    Section.BODY -> "阅读正文 · 第${step.number}屏"
                    Section.POSITION -> "定位评论区"
                    Section.COMMENTS -> "阅读评论 · 第${step.number}屏"
                }
            progress(message)
            service.beginStay()
            try {
                delay(if (step.section == Section.COMMENTS) strategy.commentMs else BODY_MS)
            } finally {
                service.stopStay()
            }
            if (!ready()) return false
            record(message)
            if (!step.scroll && step.section == Section.COMMENTS) return true
            if (!step.scroll) continue
            if (!ready() || !service.serviceMayResume(strategy)) return false
            val latest = reader.read(false)
            if (latest.id != window || (if (video) !videoSheet(latest) else !commentPage(latest))) return false
            if (!service.scrollComments(latest.bounds)) return false
            moved = true
            delay(TICK)
        }
    }

    private var skipped = false

    private suspend fun skip(reason: String): Boolean {
        skipped = true
        record(reason)
        return true
    }

    private var incomplete: String? = null

    private fun unfinished(reason: String): Boolean {
        incomplete = reason
        return false
    }

    private suspend fun watchVideo(
        detail: Detail,
        coverDuration: Int?,
    ): Boolean {
        val seconds = strategy.videoSeconds()
        val tracker = PlaybackTracker(strategy.videoCap)
        val identity = VideoIdentity(detail.videoKey)
        var fraction = detail.fraction
        var time = detail.playback
        var ticks = 0
        var logged = false
        var knownTotal: Int? = null
        val cover = coverDuration
        val goalPercent = strategy.videoPercent
        android.util.Log.i("TideTrial", "videoCover=$cover full=${strategy.fullVideo} goal=$goalPercent")
        val complete = strategy.fullVideo && strategy.videoPercent == 0
        while (true) {
            if (time != null && !logged) {
                record("视频总长 ${time.total} 秒")
                logged = true
            }
            knownTotal = time?.total ?: knownTotal
            val display = VideoReadout.display(time, fraction, knownTotal, cover, strategy.fullVideo, seconds)
            progress("视频 $display")

            if (strategy.fullVideo && strategy.videoPercent > 0) {
                val goal = strategy.videoPercent
                val elapsed = time?.elapsed
                val reached =
                    if (elapsed != null) {
                        elapsed >= PhonePolicy.target(time.total, goal)
                    } else {
                        (fraction ?: 0f) * PERCENT >= goal
                    }
                if (reached && ticks > 0) {
                    record("视频达到 $goal%")
                    return true
                }
            }
            if (strategy.fullVideo) {
                val result = tracker.result(time, ticks, fraction)
                if (result == "已播放到结尾") {
                    record(result)
                    return true
                }
                if (result != null && result.startsWith("视频时长变化")) return unfinished(result)
                if (ticks >= strategy.videoCap) {
                    android.util.Log.i("TideTrial", "videoCap=$ticks total=$knownTotal complete=$complete")
                    if (complete) return unfinished("视频达到上限，未确认播完")
                    return skip("视频达到时长上限，未确认播完")
                }
            } else if (ticks >= seconds) {
                record("视频按时停留 $seconds 秒")
                return true
            }
            if (!ready() || !service.serviceMayResume(strategy)) return false
            service.beginStay()
            delay(SECOND)
            ticks++
            if (!ready()) return false
            val next = inspect()
            if (next == null && complete) {
                val frame = reader.read(false)
                if (frame.id != detail.windowId || frame.reason != Reason.UNKNOWN) return false
                time = null
                fraction = null
                continue
            }
            if (next == null) return false
            if (next.kind != DetailKind.VIDEO || next.windowId != detail.windowId) return false
            if (identity.changed(next.videoKey)) {
                android.util.Log.i("TideTrial", "videoChanged=true returnToList=true ticks=$ticks total=$knownTotal")
                progress("连播切换 · 返回列表读取下一条")
                return skip("播放器切换作品 · 上条未确认播完")
            }
            time = next.playback
            fraction = next.fraction
        }
    }

    private suspend fun watchImages(detail: Detail): Boolean {
        val limit = if (strategy.allImages) Int.MAX_VALUE else strategy.pages()
        var current = detail
        var viewed = 0
        while (viewed < limit) {
            var index = current.index
            repeat(strategy.imageSeconds()) {
                if (!ready() || !service.serviceMayResume(strategy)) return false
                val fresh = inspect() ?: return false
                if (fresh.kind != DetailKind.IMAGE || fresh.windowId != current.windowId) return false
                if (index != null && fresh.index != null && fresh.index != index) return false
                index = index ?: fresh.index
                if (fresh.index != null) current = fresh
                progress(index?.let { "图文 ${it.first}/${it.second} 张" } ?: "图文 · 页数未知")
                service.beginStay()
                delay(SECOND)
            }
            viewed++
            val position = index
            if (position == null) {
                if (strategy.allImages) return skip("页数未知，未确认末页")
                record("页数未知，仅停留当前页")
                return true
            }
            record("图文 ${position.first}/${position.second} 张")
            val goal =
                if (strategy.allImages && strategy.imagePercent > 0) {
                    PhonePolicy.target(position.second, strategy.imagePercent)
                } else {
                    position.second
                }
            if (position.first >= goal || viewed >= limit) return true
            if (!ready() || !service.serviceMayResume(strategy)) return false
            val pageNow = inspect() ?: return false
            if (pageNow.kind != DetailKind.IMAGE || pageNow.index != position) return false
            if (pageNow.windowId != current.windowId) return unfinished("图文窗口已变化")
            val area = pageNow.swipeArea ?: fallbackArea(current, pageNow)
            if (area == null) {
                if (strategy.allImages) return skip("图片区域未知，未到末页")
                record("未定位图片区域，保留本页并返回")
                return true
            }
            current = turnWithResume(pageNow.copy(swipeArea = area), position)
                ?: return unfinished("翻页未确认 ${position.first}/${position.second}")
            record("图文翻页已确认")
        }
        return true
    }

    private fun fallbackArea(
        first: Detail,
        latest: Detail,
    ): Rect? {
        android.util.Log.i(
            "TideTrial",
            "albumCheck=${first.explicitAlbum}/${latest.explicitAlbum} bounds=${first.viewport}/${latest.viewport}",
        )
        if (!first.explicitAlbum || !latest.explicitAlbum || first.windowId != latest.windowId) return null
        val bounds = Rect(latest.viewport)
        if (!bounds.intersect(first.viewport)) return null
        val y = AlbumSwipe.row(first.index, latest.index, bounds.width(), bounds.height()) ?: return null
        val center = bounds.top + y
        android.util.Log.i("TideTrial", "albumSource=viewport index=${latest.index} y=$center")
        return Rect(bounds.left, center - 1, bounds.right, center + 1)
    }

    private suspend fun waitForDetail(): Detail? {
        repeat(POLLS) {
            delay(TICK)
            if (!ready()) return null
            val detail = inspect()
            if (detail != null) return detail
        }
        return null
    }

    private suspend fun turnWithResume(
        detail: Detail,
        index: Pair<Int, Int>,
    ): Detail? {
        if (!service.serviceMayResume(strategy) || !ready()) return null
        val next = turn(detail, index)
        if (next != null || !ready()) return next
        val check = inspect()
        if (check != null && check.windowId == detail.windowId && advanced(check, index)) return check
        return null
    }

    private suspend fun turn(
        detail: Detail,
        index: Pair<Int, Int>,
    ): Detail? {
        val area = detail.swipeArea ?: return null
        val result = service.turn(area)
        if (result == Reason.PAUSED || result == Reason.CANCELLED) return null
        if (result != Reason.READY) {
            if (!ready()) return null
            val retry = inspect() ?: return null
            if (retry.windowId != detail.windowId) return null
            if (advanced(retry, index)) return retry
            if (retry.index != index || result == Reason.TIMEOUT) return null
            if (!ready()) return null
            val fresh = retry.pager ?: return null
            if (!fresh.isScrollable || !fresh.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) return null
        }
        repeat(PAGE_POLLS) {
            delay(PAGE_DELAY)
            if (!ready()) return null
            val next = inspect()
            if (next != null && next.windowId != detail.windowId) return null
            if (next != null && advanced(next, index)) return next
        }
        return null
    }

    private fun advanced(
        detail: Detail,
        index: Pair<Int, Int>,
    ) = detail.kind == DetailKind.IMAGE && detail.index == Pair(index.first + 1, index.second)

    private fun inspect(): Detail? {
        val frame = reader.read(false)
        val snapshot = frame.frame ?: return null
        val root = frame.windowRoot ?: return null
        val nodes = children(root)
        val screen = PageRecognizer.recognize(snapshot).screen
        TrialDiagnostics.report(nodes, snapshot.labels, screen.name)
        if (PageSafety.canReturn(snapshot, frame.reason)) return null
        val allowed = screen in setOf(Screen.UNKNOWN, Screen.IMAGE, Screen.VIDEO, Screen.FEED)
        if (!allowed || frame.reason !in setOf(Reason.READY, Reason.UNKNOWN, Reason.WAIT)) return null
        val back = snapshot.labels.any { it == "返回" || it == "返回上一页" }
        if (screen == Screen.FEED && !back) return null
        val explicit = TrialPolicy.explicitIndex(snapshot.labels)
        val index = explicit ?: TrialPolicy.imageIndex(snapshot.labels)
        val pager =
            nodes.firstOrNull { horizontal(it, frame.bounds) }
                ?: if (index != null && back) photo(nodes, frame.bounds) else null
        val seek = nodes.any { it.className.toString().endsWith("SeekBar") }
        val standalone = snapshot.labels.any { TrialPolicy.imageIndex(setOf(it)) == index && it.matches(PAGE_LABEL) }
        val anchored = back && !seek && index != null && standalone
        val kind = TrialPolicy.kind(snapshot.labels, pager != null || anchored, seek)
        android.util.Log.i("TideTrial", "kind=$kind explicit=${explicit != null} region=${pager != null} back=$back")
        if (kind == DetailKind.UNKNOWN || (!back && pager == null && !seek && explicit == null)) return null
        val visible = nodes.filter { it.isVisibleToUser }
        val playback = if (kind == DetailKind.VIDEO) readTime(visible) else null
        val range = visible.singleOrNull { it.className.toString().endsWith("SeekBar") }?.rangeInfo
        val fraction =
            range?.let {
                if (it.max > it.min && it.current in it.min..it.max) (it.current - it.min) / (it.max - it.min) else null
            }
        android.util.Log.i("TideTrial", "index=$index clock=$playback fraction=$fraction")
        val area =
            pager?.let { Rect().apply { it.getBoundsInScreen(this) } }
                ?: if (kind == DetailKind.IMAGE && index != null && back && !seek) {
                    albumArea(nodes, frame.bounds, index)
                } else {
                    null
                }
        val explicitAlbum =
            explicit != null && !seek && screen in setOf(Screen.UNKNOWN, Screen.IMAGE) &&
                frame.reason != Reason.READY && "推荐页" !in snapshot.labels
        val key = if (kind == DetailKind.VIDEO) VideoIdentity.key(snapshot.labels) else null
        return Detail(kind, pager, index, playback, fraction, area, frame.id, Rect(frame.bounds), explicitAlbum, key)
    }

    private fun albumArea(
        nodes: List<AccessibilityNodeInfo>,
        bounds: Rect,
        index: Pair<Int, Int>,
    ): Rect? {
        if (index.first >= index.second || bounds.isEmpty || bounds.width() >= bounds.height()) return null
        val regions =
            nodes.mapNotNull { node ->
                val labels = listOfNotNull(node.contentDescription, node.text).map { it.toString() }.toSet()
                if (TrialPolicy.imageIndex(labels) != index) return@mapNotNull null
                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (!rect.intersect(bounds)) return@mapNotNull null
                rect
            }
        val anchor = regions.maxByOrNull { it.width().toLong() * it.height() } ?: return null
        val top = bounds.top + bounds.height() / HEADER_DIVISOR
        val bottom = bounds.centerY()
        val band = Rect(bounds.left, top, bounds.right, bottom)
        if (anchor.centerY() > bounds.centerY() && anchor.height() < bounds.height() / 2) return null
        if (anchor.width() > bounds.width() / 2 && anchor.height() > bounds.height() / HEADER_DIVISOR) {
            band.intersect(anchor)
        }
        android.util.Log.i("TideTrial", "albumAnchor=$anchor swipeBand=$band")
        return band
    }

    private fun readTime(nodes: List<AccessibilityNodeInfo>): Playback? {
        val labels = nodes.flatMap { listOfNotNull(it.text, it.contentDescription).map { value -> value.toString() } }
        val bar = nodes.singleOrNull { it.className.toString().endsWith("SeekBar") }
        val parent = bar?.parent
        val controls =
            if (parent == null) {
                emptyList()
            } else {
                (0 until parent.childCount).mapNotNull { i ->
                    val child = parent.getChild(i) ?: return@mapNotNull null
                    if (child.isVisibleToUser && !child.isEditable && !child.isPassword) {
                        (child.text ?: child.contentDescription)?.toString()
                    } else {
                        null
                    }
                }
            }
        val state =
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                bar?.stateDescription
            } else {
                null
            }
        val hints = listOfNotNull(state?.toString(), bar?.contentDescription?.toString(), bar?.text?.toString())
        val direct = VideoIdentity.clock(hints)
        if (direct != null) return direct
        val clocks = labels.filter { it.matches(Regex("""/?\d{1,2}:\d{2}""")) }.distinct()
        val nearby = if (controls.none { ":" in it } && clocks.size == 2) clocks else controls
        return PlayerTime.read(labels + hints, nearby)
    }

    private fun photo(
        nodes: List<AccessibilityNodeInfo>,
        bounds: Rect,
    ): AccessibilityNodeInfo? =
        nodes.filter { node ->
            val area = Rect()
            node.getBoundsInScreen(area)
            val type = node.className.toString().substringAfterLast('.')
            val media = type == "ImageView" || type == "RecyclerView"
            media && bounds.contains(area) && area.width() > bounds.width() / 2 &&
                area.height() > bounds.height() / 4 && area.centerY() < bounds.centerY()
        }.maxByOrNull {
            val area = Rect()
            it.getBoundsInScreen(area)
            area.width().toLong() * area.height()
        }

    private fun horizontal(
        node: AccessibilityNodeInfo,
        bounds: Rect,
    ): Boolean {
        val area = Rect()
        node.getBoundsInScreen(area)
        val type = node.className.toString()
        val sideways =
            node.actionList.any {
                it.id == AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_RIGHT.id ||
                    it.id == AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_LEFT.id
            }
        val carousel =
            type.contains("ViewPager") || type.contains("Horizontal") || sideways ||
                (type.contains("RecyclerView") && node.collectionInfo?.rowCount == 1)
        return node.isScrollable && carousel && bounds.contains(area) &&
            area.width() > bounds.width() / 2 && area.height() > bounds.height() / 4
    }

    private var emptyReason = "未找到可确认的笔记封面"

    private suspend fun choose(window: Int): Card? {
        repeat(3) {
            if (!ready()) return null
            val prefer = strategy.preferredMedia()
            val options =
                cards(window).filter {
                    strategy.mode == 0 || it.media == DetailKind.UNKNOWN || it.media == prefer
                }.sortedWith(
                    compareByDescending<Card> { it.media == prefer }
                        .thenByDescending { prefer == DetailKind.VIDEO && it.duration != null },
                )
            android.util.Log.i("TideTrial", "candidates=${options.size}")
            for (card in options) {
                if (card.key == null || !dedupe || !dao.wasSeen(card.key)) return card
            }
            if (options.isNotEmpty()) {
                emptyReason = "当前候选笔记均已看过"
                return null
            }
            delay(TICK)
        }
        return null
    }

    private fun minCoverRow(
        nodes: List<AccessibilityNodeInfo>,
        bounds: Rect,
    ): Int {
        if (reader.searchTerm.isBlank()) return bounds.top
        var minimum = bounds.top + (bounds.height() * HEADER_PART).toInt()
        for (node in nodes) {
            val labels = listOfNotNull(node.text, node.contentDescription).map { it.toString() }
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (rect.top > bounds.centerY()) continue
            val offset =
                when {
                    labels.any(PhonePolicy::aiCard) -> AI_MARGIN
                    labels.any { it in setOf("综合", "最新", "最热", "筛选") } -> FILTER_MARGIN
                    else -> continue
                }
            minimum = maxOf(minimum, rect.bottom + (bounds.height() * offset).toInt())
        }
        return minimum
    }

    private fun cards(window: Int): List<Card> {
        val frame = reader.read(false)
        if (frame.reason != Reason.READY || frame.id != window) return emptyList()
        val root = frame.windowRoot ?: return emptyList()
        val visible = children(root)
        val minimum = minCoverRow(visible, frame.bounds)
        val lists =
            visible.filter {
                val area = Rect()
                it.getBoundsInScreen(area)
                it.isScrollable &&
                    area.width().toLong() * area.height() > frame.bounds.width().toLong() * frame.bounds.height() / 2
            }
        val list =
            lists.maxByOrNull { candidate ->
                (0 until candidate.childCount).count { pos ->
                    val area = Rect()
                    candidate.getChild(pos)?.getBoundsInScreen(area)
                    TrialPolicy.coverShape(area.width(), area.height(), frame.bounds.width(), frame.bounds.height())
                }
            } ?: return emptyList()
        android.util.Log.i("TideTrial", "listChildren=${list.childCount}")
        return (0 until list.childCount).mapNotNull { list.getChild(it)?.let { node -> card(node, frame.bounds) } }
            .filter { it.area.centerY() > minimum }
    }

    private fun card(
        node: AccessibilityNodeInfo,
        bounds: Rect,
    ): Card? {
        val nodes = children(node)
        val labels = nodes.flatMap { listOfNotNull(it.text, it.contentDescription) }.map { it.toString() }.toSet()
        val area = Rect()
        node.getBoundsInScreen(area)
        if (reader.searchTerm.isNotBlank() && labels.any { PhonePolicy.aiCard(it) }) return null
        val large = TrialPolicy.coverShape(area.width(), area.height(), bounds.width(), bounds.height())
        val media = ReadingPolicy.media(labels)
        val duration = VideoReadout.cover(labels)
        val target = nodes.firstOrNull { isCover(it, bounds) }
        val description =
            sequenceOf(node.contentDescription, target?.contentDescription)
                .filterNotNull().map { it.toString().trim() }.firstOrNull { it.length >= MIN_TITLE }
        val result = TrialPolicy.rejection(large, target != null, description != null, labels, excluded)
        android.util.Log.i(
            "TideTrial",
            "card=$result nodes=${nodes.size} width=${area.width()} height=${area.height()} " +
                "clickable=${target != null} described=${description != null}",
        )
        if (!large) return null
        if (target == null) {
            val eligible =
                nodes.size == 1 && node.isEnabled && !node.isCheckable &&
                    node.className.toString().endsWith("FrameLayout") && bounds.contains(area)
            val ok =
                eligible && description != null &&
                    TrialPolicy.mergedCover(
                        area.width(),
                        area.height(),
                        bounds.width(),
                        bounds.height(),
                        area.top - bounds.top,
                    ) &&
                    TrialPolicy.candidate(labels, excluded.filter { it.isNotBlank() })
            android.util.Log.i("TideTrial", "mergedEligible=$ok")
            if (!ok) return null
        }
        if (description == null) {
            if (target == null) return null
            val cover =
                nodes.any {
                    val image = Rect()
                    it.getBoundsInScreen(image)
                    it.className.toString().endsWith("ImageView") &&
                        image.width() >= area.width() / 2 && image.height() >= area.height() / 2
                }
            if (!cover || !TrialPolicy.candidate(labels, excluded.filter { it.isNotBlank() })) return null
            return Card(null, target, area, media, duration)
        }
        if (target != null && result != "READY") return null
        val digest = MessageDigest.getInstance("SHA-256").digest(description.toByteArray())
        return Card(digest.joinToString("") { "%02x".format(it) }, target, area, media, duration)
    }

    private fun isCover(
        node: AccessibilityNodeInfo,
        bounds: Rect,
    ): Boolean {
        val area = Rect()
        node.getBoundsInScreen(area)
        val type = node.className.toString().substringAfterLast('.')
        val validType = type in setOf("FrameLayout", "ViewGroup", "ImageView", "RelativeLayout", "LinearLayout", "View")
        return validType && node.isClickable && node.isEnabled && !node.isCheckable &&
            TrialPolicy.coverShape(area.width(), area.height(), bounds.width(), bounds.height())
    }

    private fun children(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val result = mutableListOf<AccessibilityNodeInfo>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && result.size < MAX_NODES) {
            val node = queue.removeFirst()
            if (node.isVisibleToUser && !node.isPassword && !node.isEditable) result.add(node)
            repeat(node.childCount) { node.getChild(it)?.let(queue::add) }
        }
        return result
    }

    private companion object {
        const val PERCENT = 100
        const val HEADER_DIVISOR = 8
        val PAGE_LABEL = Regex("""\d{1,2}\s*[/／]\s*\d{1,2}""")
        const val HEADER_PART = 0.14f
        const val AI_MARGIN = 0.03f
        const val FILTER_MARGIN = 0.015f
        const val VIDEO_SCROLLS = 3
        const val BODY_MS = 2200L
        const val PAGE_POLLS = 7
        const val PAGE_DELAY = 300L
        const val MAX_NODES = 600
        const val MIN_TITLE = 6
        const val TICK = 400L
        const val SECOND = 1000L
        const val POLLS = 15
    }
}
