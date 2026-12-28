package com.tide.watch.service

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.tide.watch.engine.DetailKind
import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Screen

internal enum class LikeStatus(val label: String) {
    UNKNOWN("暂不可点赞"),
    ACCESSIBLE("节点可用 · 只读"),
    MANUAL("去原页点赞"),
    OUTLINE("空心 · 去原页"),
    FILLED("红心 · 已点赞"),
    AVAILABLE("点赞当前作品"),
    LIKED("已点赞"),
    PENDING("正在确认"),
    UNCERTAIN("结果待核实"),
    ;

    val manual get() = this == MANUAL || this == OUTLINE
    val actionable get() = manual || this == AVAILABLE
}

internal data class LikeOffer(
    val window: Int,
    val key: String,
    val status: LikeStatus,
    val action: ActionType = ActionType.LIKE,
)

internal object LikePolicy {
    private const val COUNT = """\d+(?:\.\d+)?[万千wWkK]?\+?"""
    private val button = Regex("""(取消点赞|取消赞|已点赞|已赞|未点赞|未赞|点赞|赞|喜欢)(?:[，, ]*$COUNT)?(?:[，, ]*按钮)?""")
    private val reversed = Regex("""$COUNT\s*(赞|点赞|收藏)""")
    private val save = Regex("""(取消收藏|已收藏|未收藏|收藏)(?:[，, ]*$COUNT)?(?:[，, ]*按钮)?""")
    private val likeId = Regex("like_icon|like_btn|tv_like|iv_like|praise", RegexOption.IGNORE_CASE)
    private val saveId = Regex("collect_icon|collect_btn|tv_collect|iv_collect|star", RegexOption.IGNORE_CASE)

    @Suppress("MagicNumber")
    fun allowed(
        action: ActionType,
        video: Boolean,
        x: Float,
        y: Float,
    ): Boolean {
        if (x < (if (action == ActionType.LIKE) 0.42f else 0.48f) || x >= 1f) return false
        return (y >= 0.84f && y < 0.97f) || (video && x >= 0.78f && y >= 0.45f && y < 0.86f)
    }

    private val blocked =
        Regex(
            "登录后|请登录|手机号登录|立即登录|安全验证|请完成验证|验证码|滑块验证|确认支付|立即支付|收银台|付款码|确认订单|提交订单|" +
                "确认购买|权限请求|请求授权|直播间|小红书号|收藏夹",
        )
    private val navigation =
        setOf(
            "首页", "发现", "搜索结果", "发送", "确认", "取消", "用户主页", "登录", "验证", "支付", "授权", "付款", "广告", "赞助",
        )

    fun safe(labels: Set<String>) = labels.none { it in navigation || blocked.containsMatchIn(it) }

    fun screen(snapshot: com.tide.watch.engine.Snapshot): Screen {
        val raw = PageRecognizer.recognize(snapshot).screen
        return if (raw == Screen.AD && AdRecovery.classify(snapshot, true) == AdEvidence.MENTION) {
            PageRecognizer.recognize(AdRecovery.withoutHint(snapshot)).screen
        } else {
            raw
        }
    }

    fun classify(
        label: String,
        selected: Boolean,
        checkable: Boolean,
    ): LikeStatus {
        return identify(ActionType.LIKE, label, "", selected, checkable)
    }

    fun identify(
        action: ActionType,
        label: String,
        id: String,
        selected: Boolean,
        checkable: Boolean,
    ): LikeStatus {
        val like = action == ActionType.LIKE
        val pattern = if (like) button else save
        val resource = if (like) likeId else saveId
        val text = label.trim()
        val suffix = reversed.matchEntire(text)?.groupValues?.get(1)
        val name = pattern.matchEntire(text)?.groupValues?.get(1)
        if (name == null && (suffix == null || (suffix == "收藏") == like)) {
            if (!resource.containsMatchIn(id.substringAfterLast('/'))) return LikeStatus.UNKNOWN
            return if (selected) LikeStatus.LIKED else LikeStatus.MANUAL
        }
        return when {
            selected || name in setOf("已赞", "已点赞", "取消点赞", "取消赞", "已收藏", "取消收藏") -> LikeStatus.LIKED
            checkable || name in setOf("未赞", "未点赞", "未收藏") -> LikeStatus.AVAILABLE
            else -> LikeStatus.MANUAL
        }
    }
}

internal class LikeAssist(
    private val readOnly: Boolean = false,
    private val action: ActionType = ActionType.LIKE,
    private val verifiedKey: String? = null,
) {
    var candidate: HeartTarget? = null
        private set
    var failure = "NO_TARGET"
        private set
    private var lastReport = ""
    private val attempted = mutableSetOf<String>()
    var offer: LikeOffer? = null
        private set

    var target: HeartTarget? = null
        private set

    fun clear() {
        candidate = null
        target = null
        offer = null
    }

    fun observe(
        frame: Reading,
        kind: DetailKind,
    ) {
        candidate = null
        target = null
        val pair = probe(frame, kind)
        val found = pair?.first
        offer =
            when {
                found == null -> LikeOffer(frame.id, "", LikeStatus.UNKNOWN)
                found.status == LikeStatus.LIKED -> found
                found.key in attempted -> found.copy(status = LikeStatus.UNCERTAIN)
                readOnly && found.status == LikeStatus.AVAILABLE -> found.copy(status = LikeStatus.ACCESSIBLE)
                else -> found
            }
        if (found != null) {
            val area = Rect()
            pair.second.getBoundsInScreen(area)
            candidate = HeartTarget(found, area, Rect(frame.bounds))
            if (offer?.status == LikeStatus.MANUAL) target = candidate
        }
    }

    fun applyVision(
        expected: HeartTarget,
        heart: Heart,
        frame: Reading,
        kind: DetailKind,
    ) {
        if (target !== expected || offer != expected.offer || heart == Heart.UNKNOWN) return
        val current = probe(frame, kind) ?: return clear()
        val area = Rect()
        current.second.getBoundsInScreen(area)
        if (current.first != expected.offer || area != expected.area || frame.bounds != expected.bounds) return clear()
        offer = expected.offer.copy(status = if (heart == Heart.FILLED) LikeStatus.FILLED else LikeStatus.OUTLINE)
    }

    fun dispatch(
        frame: Reading,
        kind: DetailKind,
        expected: HeartTarget,
        visual: Boolean,
        send: (AccessibilityNodeInfo) -> Boolean,
    ): Boolean {
        if (readOnly || candidate !== expected || expected.offer.key.isEmpty()) return false
        if (offer != expected.offer || offer?.action != action) return false
        val iconOnly = visual && expected.offer.status == LikeStatus.MANUAL
        if (expected.offer.status != LikeStatus.AVAILABLE && !iconOnly) return false
        val current = probe(frame, kind) ?: return false
        val rect = Rect()
        current.second.getBoundsInScreen(rect)
        if (current.first != expected.offer || rect != expected.area || frame.bounds != expected.bounds) return false
        if (!attempted.add(current.first.key)) return false
        offer = current.first.copy(status = LikeStatus.PENDING)
        return send(current.second)
    }

    fun confirm(
        frame: Reading,
        kind: DetailKind,
        send: (AccessibilityNodeInfo) -> Boolean,
    ): Boolean {
        val shown = offer ?: return false
        if (readOnly || shown.status != LikeStatus.AVAILABLE) return false
        val fresh = probe(frame, kind)
        if (fresh == null || fresh.first != shown || !attempted.add(shown.key)) {
            clear()
            return false
        }
        offer = shown.copy(status = LikeStatus.PENDING)
        val sent = send(fresh.second)
        if (!sent) offer = shown.copy(status = LikeStatus.UNCERTAIN)
        return sent
    }

    fun verify(
        frame: Reading,
        kind: DetailKind,
    ): Boolean {
        val pending = offer ?: return false
        if (pending.status != LikeStatus.PENDING) return false
        val liked = pending.copy(status = LikeStatus.LIKED)
        val success = probe(frame, kind)?.first == liked
        offer = if (success) liked else pending.copy(status = LikeStatus.UNCERTAIN)
        return success
    }

    private fun unavailable(
        frame: Reading,
        reason: String,
    ): Pair<LikeOffer, AccessibilityNodeInfo>? {
        failure = reason
        report(frame, reason)
        return null
    }

    private fun report(
        frame: Reading,
        reason: String,
    ) {
        val message = "window=${frame.id} status=$reason"
        if (lastReport != message) {
            android.util.Log.i("TideLike", message)
            lastReport = message
        }
    }

    private fun probe(
        frame: Reading,
        kind: DetailKind,
    ): Pair<LikeOffer, AccessibilityNodeInfo>? {
        val snap = frame.frame ?: return unavailable(frame, "NO_FRAME")
        if (frame.id < 0 || snap.app != PageRecognizer.TARGET || frame.reason !in setOf(Reason.UNKNOWN, Reason.WAIT)) {
            return unavailable(frame, "BLOCKED")
        }
        val video = kind == DetailKind.VIDEO
        val screen = LikePolicy.screen(snap)
        val expected = if (video) Screen.VIDEO else Screen.IMAGE
        if (screen !in setOf(Screen.UNKNOWN, expected) || !LikePolicy.safe(snap.labels)) {
            return unavailable(frame, "UNSAFE")
        }
        if (!video && frame.bars.isNotEmpty()) return unavailable(frame, "MEDIA_CHANGED")
        if (video && frame.bars.isEmpty() && !hasVideoRail(frame)) return unavailable(frame, "MEDIA_CHANGED")
        val caption = identity(snap.labels)
        val key =
            verifiedKey ?: caption?.let {
                val digest = java.security.MessageDigest.getInstance("SHA-256").digest(it.toByteArray())
                "$kind/${android.util.Base64.encodeToString(digest, android.util.Base64.NO_WRAP)}"
            }.orEmpty()
        val candidates =
            frame.visibleNodes.mapNotNull { node ->
                if (!node.isClickable || !node.isEnabled || !node.isVisibleToUser) return@mapNotNull null
                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (rect.isEmpty || !frame.bounds.contains(rect) || node.isEditable) return@mapNotNull null
                val x = (rect.exactCenterX() - frame.bounds.left) / frame.bounds.width()
                val y = (rect.exactCenterY() - frame.bounds.top) / frame.bounds.height()
                if (!LikePolicy.allowed(action, video, x, y)) return@mapNotNull null
                val state = stateOf(node)
                if (state == LikeStatus.UNKNOWN) return@mapNotNull null
                val mode = if (key.isEmpty() && state == LikeStatus.AVAILABLE) LikeStatus.MANUAL else state
                LikeOffer(frame.id, key, mode, action) to node
            }
        val target = candidates.singleOrNull() ?: return unavailable(frame, "CANDIDATES_${candidates.size}")
        report(frame, target.first.status.name)
        return target
    }

    @Suppress("MagicNumber")
    fun hasVideoRail(frame: Reading): Boolean {
        val rect = Rect()
        val rail = mutableMapOf<ActionType, Int>()
        for (node in frame.visibleNodes) {
            if (!node.isVisibleToUser || !node.isClickable || !node.isEnabled || node.isEditable) continue
            node.getBoundsInScreen(rect)
            if (rect.isEmpty || !frame.bounds.contains(rect)) continue
            val x = (rect.exactCenterX() - frame.bounds.left) / frame.bounds.width()
            val y = (rect.exactCenterY() - frame.bounds.top) / frame.bounds.height()
            if (x < 0.78f || y < 0.45f || y >= 0.86f) continue
            val type = ActionType.entries.singleOrNull { stateOf(node, it) != LikeStatus.UNKNOWN } ?: continue
            if (rail.put(type, rect.centerY()) != null) return false
        }
        val like = rail[ActionType.LIKE] ?: return false
        val save = rail[ActionType.SAVE] ?: return false
        return kotlin.math.abs(like - save) > frame.bounds.height() * 0.025f
    }

    private fun stateOf(
        node: AccessibilityNodeInfo,
        type: ActionType = action,
    ): LikeStatus {
        val id = node.viewIdResourceName.orEmpty()
        val active = node.isSelected || node.isChecked
        val labels = listOf(node.text, node.contentDescription).map { it?.toString().orEmpty() }
        if (labels.any { it.contains("回复") || it.contains("评论") }) return LikeStatus.UNKNOWN
        if (id.contains("comment", true) || id.contains("reply", true)) return LikeStatus.UNKNOWN
        val other = if (type == ActionType.LIKE) ActionType.SAVE else ActionType.LIKE
        if (labels.any { LikePolicy.identify(other, it, id, active, node.isCheckable) != LikeStatus.UNKNOWN }) {
            return LikeStatus.UNKNOWN
        }
        val activeWords =
            if (type == ActionType.LIKE) {
                listOf("已点赞", "已赞", "取消赞", "取消点赞")
            } else {
                listOf("已收藏", "取消收藏")
            }
        val states = labels.map { LikePolicy.identify(type, it, id, active, node.isCheckable) }
        if (states.any { it != LikeStatus.UNKNOWN } && labels.any { label -> activeWords.any { it in label } }) {
            return LikeStatus.LIKED
        }
        return when {
            LikeStatus.LIKED in states -> LikeStatus.LIKED
            LikeStatus.AVAILABLE in states -> LikeStatus.AVAILABLE
            LikeStatus.MANUAL in states -> LikeStatus.MANUAL
            else -> LikeStatus.UNKNOWN
        }
    }

    companion object {
        private const val MIN_LENGTH = 8

        fun identity(labels: Set<String>): String? =
            labels.filter {
                it.length >= MIN_LENGTH && it.any(Char::isLetter) && !it.startsWith("点赞") && !it.startsWith("收藏")
            }.maxByOrNull { it.length }
    }
}
