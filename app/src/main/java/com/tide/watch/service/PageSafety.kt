package com.tide.watch.service

import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.PhonePolicy
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Screen
import com.tide.watch.engine.Snapshot
import com.tide.watch.engine.TrialPolicy

internal object PageSafety {
    fun scrolledNote(
        snapshot: Snapshot,
        reason: Reason,
        sameActivity: Boolean,
    ): Boolean {
        if (reason != Reason.UNKNOWN || snapshot.app != PageRecognizer.TARGET) return false
        if (PageRecognizer.recognize(snapshot).screen != Screen.UNKNOWN) return false
        val labels = snapshot.labels
        val blocked = setOf("首页", "发现", "搜索结果", "综合", "推荐页", "搜索", "继续追问", "发送", "取消", "确认")
        if (labels.isEmpty() || labels.any { it in blocked }) return false
        val replies = labels.any { it == "回复" || it.contains("条回复") }
        return (sameActivity && (replies || commentSheet(labels) || labels.any { "说点什么" in it })) ||
            (replies && (commentSheet(labels) || labels.any { "说点什么" in it }))
    }

    private val comments = Regex("""(?:共\s*)?\d+\s*条评论|暂无评论|全部评论|抢首评""")
    private val button = Regex("""评论(?:[，, ]*\d+(?:\.\d+)?万?)?(?:按钮)?""")

    fun commentButton(text: String) = button.matches(text.trim())

    fun commentSheet(labels: Set<String>) = labels.any { comments.matches(it.trim()) }

    fun adDetail(
        snapshot: Snapshot,
        reason: Reason,
    ): Boolean {
        if (reason != Reason.WAIT || PageRecognizer.recognize(snapshot).screen != Screen.AD) return false
        val labels = snapshot.labels
        return labels.any { it == "返回" || it == "返回上一页" } &&
            labels.none { it in setOf("首页", "发现", "搜索", "综合", "搜索结果", "推荐页") } &&
            TrialPolicy.explicitIndex(labels) != null
    }

    fun canReturn(
        snapshot: Snapshot,
        reason: Reason,
    ): Boolean {
        if (reason !in setOf(Reason.UNKNOWN, Reason.WAIT)) return false
        val screen = PageRecognizer.recognize(snapshot).screen
        if (screen !in setOf(Screen.AUTHOR, Screen.UNKNOWN)) return false
        val labels = snapshot.labels
        if (labels.any { it in setOf("首页", "综合", "搜索结果", "说点什么", "发现") }) return false
        if (TrialPolicy.explicitIndex(labels) != null || commentSheet(labels)) return false
        val profile =
            labels.any { it == "获赞与收藏" || it.startsWith("小红书号") } &&
                labels.any { it in setOf("关注", "发私信", "私信", "粉丝") }
        val answer = labels.any { it == "继续追问" } && labels.any { it != "继续追问" && PhonePolicy.aiCard(it) }
        return profile || answer || screen == Screen.AUTHOR
    }
}
