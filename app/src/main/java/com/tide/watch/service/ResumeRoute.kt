package com.tide.watch.service

import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Screen
import com.tide.watch.engine.Snapshot

internal enum class ResumeRoute {
    NONE,
    NOTICE,
    AUTHOR,
    HOME,
    ;

    companion object {
        fun choose(
            frame: Snapshot,
            reason: Reason,
            search: Boolean,
        ): ResumeRoute {
            if (frame.app != PageRecognizer.TARGET || reason !in setOf(Reason.WAIT, Reason.UNKNOWN)) return NONE
            val labels = frame.labels
            val screen = PageRecognizer.recognize(frame).screen
            if (screen in setOf(Screen.VERIFY, Screen.SYSTEM)) return NONE
            val notice = labels.any { it.contains("个性化更新通知") || it.contains("关注作者的更新通知") }
            if (notice && labels.none { it in setOf("推荐页", "综合", "搜索结果", "首页") }) return NOTICE
            if (search && "推荐页" in labels && "首页" in labels && "发现" in labels) return HOME
            if (labels.any { it in setOf("搜索结果", "推荐页", "编辑资料", "发送", "确认", "取消") }) return NONE
            if (screen == Screen.AUTHOR && PageSafety.canReturn(frame, reason)) return AUTHOR
            if (screen != Screen.UNKNOWN) return NONE
            val profile = labels.any { "小红书号" in it || "获赞与收藏" in it || "获赞和收藏" in it }
            val stats = labels.any { "粉丝" in it } && labels.any { "关注" in it || "私信" in it }
            if (profile && stats && labels.none { "说点什么" in it || "条评论" in it }) return AUTHOR
            return NONE
        }
    }
}
