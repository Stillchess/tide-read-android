package com.tide.watch.service

import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Screen
import com.tide.watch.engine.Snapshot

internal class AlbumComments {
    private var window = -1

    fun clear() {
        window = -1
    }

    fun afterScroll(
        source: Int,
        detail: Int,
    ) {
        window = if (source >= 0 && detail >= 0 && source != detail) detail else -1
    }

    fun matches(
        snapshot: Snapshot,
        reason: Reason,
        current: Int,
        activity: Int,
    ): Boolean {
        if (window < 0) return false
        if (current != window || (activity >= 0 && activity != window) || snapshot.app != PageRecognizer.TARGET) {
            clear()
            return false
        }
        return recognizable(snapshot, reason)
    }

    companion object {
        fun recognizable(
            snapshot: Snapshot,
            reason: Reason,
        ): Boolean {
            if (!safeNote(snapshot)) return false
            val screen = PageRecognizer.recognize(snapshot).screen
            if (reason == Reason.WAIT && screen == Screen.IMAGE) return CommentViewport.empty(snapshot.labels)
            if (reason != Reason.UNKNOWN || screen != Screen.UNKNOWN) return false
            val labels = snapshot.labels
            return PageSafety.scrolledNote(snapshot, reason, true) ||
                labels.any {
                    it == "展开回复" || it.startsWith("回复 ") || it.startsWith("回复@") ||
                        it.contains("没有更多评论") ||
                        (it != "评论" && PageSafety.commentButton(it))
                }
        }

        fun safeNote(snapshot: Snapshot): Boolean =
            snapshot.app == PageRecognizer.TARGET &&
                snapshot.labels.isNotEmpty() &&
                snapshot.labels.none { it in navigation || sensitive.containsMatchIn(it) }

        private val navigation =
            setOf(
                "首页", "发现", "搜索结果", "综合", "推荐页", "搜索", "继续追问", "发送", "取消", "确认",
                "用户主页", "获赞与收藏", "发私信", "视频详情", "商品卡", "立即购买", "进入直播间",
            )
        private val sensitive = Regex("小红书号|支付|付款|收银台|提交订单|登录|验证码|安全验证|权限请求|授权|密码|确认购买|确认订单")
    }
}
