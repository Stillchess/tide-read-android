package com.tide.watch.service

import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Screen
import com.tide.watch.engine.Snapshot

internal enum class EditorState { NONE, EMPTY_OTHER, EMPTY_COMMENT, PROTECTED }

internal enum class KeyboardStep { WAIT, HIDE, CLOSE_EDITOR, RESCAN, MANUAL }

internal class KeyboardRecovery {
    private var source = -1
    private var comment = -1
    private var window = -1
    private var sent: KeyboardStep? = null
    private var since = 0L

    fun activity(
        id: Int,
        isComment: Boolean,
        previousNote: Int,
    ) {
        if (isComment && id >= 0 && id == comment) return
        source = if (isComment && id >= 0 && previousNote >= 0) previousNote else -1
        comment = if (source >= 0) id else -1
    }

    fun origin(id: Int) = if (id >= 0 && id == comment) source else -1

    // A short-lived Activity event may be replaced by an editor focus event on MIUI.
    fun identify(
        id: Int,
        previousNote: Int,
        snapshot: Snapshot?,
        editor: EditorState,
        commentWidget: Boolean,
    ): Boolean {
        if (id < 0 || previousNote < 0 || id == previousNote || origin(id) >= 0) return false
        val labels = snapshot?.labels ?: return false
        val toolbar = "发送" in labels && labels.any { it in mention } && labels.any { it in emoji }
        val commentLabel = editor == EditorState.EMPTY_COMMENT || labels.any { it in commentLabels }
        if (!commentWidget && !(toolbar && commentLabel)) return false
        if (!allowed(snapshot, editor, true, dedicated = true)) return false
        activity(id, true, previousNote)
        return true
    }

    fun reset() {
        window = -1
        sent = null
    }

    // Called only once the shared takeover timer has expired.
    fun observe(
        now: Long,
        id: Int,
        ime: Boolean,
        safe: Boolean,
        reason: Reason,
        returned: Boolean = false,
    ): KeyboardStep {
        if (!ime && returned && id >= 0 && origin(id) < 0 &&
            reason in setOf(Reason.UNKNOWN, Reason.WAIT, Reason.READY)
        ) {
            return KeyboardStep.RESCAN
        }
        if (sent != null && now - since < SETTLE_MS) return KeyboardStep.WAIT
        if (window >= 0 && id != window) return KeyboardStep.MANUAL
        if (!safe || id < 0 || reason != Reason.INPUT) return KeyboardStep.MANUAL
        val step =
            when {
                ime && sent == null -> KeyboardStep.HIDE
                !ime && origin(id) >= 0 && sent != KeyboardStep.CLOSE_EDITOR -> KeyboardStep.CLOSE_EDITOR
                else -> return KeyboardStep.MANUAL
            }
        window = id
        sent = step
        since = now
        return step
    }

    companion object {
        private const val SETTLE_MS = 2000L
        private val commentLabels = setOf("写评论", "发表评论", "输入评论", "说点什么", "发一条评论")
        private val mention = setOf("@", "@用户", "提及", "提醒谁看", "提及用户")
        private val emoji = setOf("表情", "表情包", "添加表情", "选择表情")
        private val hint = Regex("""(?:说点什么|写评论|发表评论|输入评论|说点什么吧|发一条评论)[.。…～~]*""")
        private val navigation = setOf("首页", "发现", "综合", "推荐页", "用户主页", "确认")
        private val blocked = Regex("登录|验证|密码|支付|付款|订单|私信|搜索|发布笔记|草稿|授权|小红书号|购买|商品卡")

        fun editor(
            empty: Boolean,
            placeholder: CharSequence?,
        ) = if (empty && hint.matches(placeholder?.toString()?.trim().orEmpty())) {
            EditorState.EMPTY_COMMENT
        } else if (empty && !blocked.containsMatchIn(placeholder?.toString().orEmpty())) {
            EditorState.EMPTY_OTHER
        } else {
            EditorState.PROTECTED
        }

        fun allowed(
            snapshot: Snapshot?,
            editor: EditorState,
            knownDetail: Boolean,
            dedicated: Boolean = false,
        ): Boolean {
            if (!knownDetail) return false
            val blank = dedicated && editor == EditorState.EMPTY_OTHER
            if (!blank && editor != EditorState.EMPTY_COMMENT) return false
            if (snapshot?.app != PageRecognizer.TARGET) return false
            val screen = PageRecognizer.recognize(snapshot).screen
            if (screen !in setOf(Screen.IMAGE, Screen.VIDEO, Screen.UNKNOWN)) return false
            val labels = snapshot.labels
            return labels.none { blocked.containsMatchIn(it) || it in navigation } &&
                (dedicated || "发送" in labels || PageSafety.commentSheet(labels) || "回复" in labels)
        }
    }
}
