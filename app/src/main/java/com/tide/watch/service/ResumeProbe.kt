package com.tide.watch.service

import com.tide.watch.engine.DetailKind
import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Screen
import com.tide.watch.engine.Snapshot
import com.tide.watch.engine.TrialPolicy

// Store only the last detail's window and type. Never retain accessibility nodes across a pause.
internal class ResumeProbe {
    private var window = -1
    private var kind = DetailKind.UNKNOWN

    fun remember(
        id: Int,
        type: DetailKind,
    ) {
        window = id
        kind = type
    }

    fun knownDetail(id: Int) = id >= 0 && id == window && kind in setOf(DetailKind.IMAGE, DetailKind.VIDEO)

    fun matches(
        id: Int,
        reason: Reason,
        frame: Snapshot?,
        seek: Boolean,
    ): Boolean {
        if (id < 0 || window != id || frame == null || frame.app != PageRecognizer.TARGET) return false
        if (reason != Reason.UNKNOWN && reason != Reason.WAIT) return false
        if (frame.labels.any { it in blockers }) return false
        val screen = PageRecognizer.recognize(frame).screen
        return when (kind) {
            DetailKind.VIDEO ->
                seek && screen in setOf(Screen.UNKNOWN, Screen.VIDEO) &&
                    TrialPolicy.explicitIndex(frame.labels) == null
            DetailKind.IMAGE ->
                !seek && screen in setOf(Screen.UNKNOWN, Screen.IMAGE) &&
                    TrialPolicy.explicitIndex(frame.labels) != null
            else -> false
        }
    }

    fun comments(
        id: Int,
        activity: Int,
        reason: Reason,
        frame: Snapshot?,
        seek: Boolean,
    ): Boolean {
        if (kind != DetailKind.IMAGE || id < 0 || id != window || id != activity || seek || frame == null) return false
        return TrialPolicy.explicitIndex(frame.labels) == null && AlbumComments.recognizable(frame, reason)
    }

    private companion object {
        val blockers =
            setOf(
                "首页", "搜索结果", "综合", "推荐页", "编辑资料", "获赞与收藏", "用户主页", "发送",
                "取消", "确认", "登录", "授权登录", "支付", "立即付款", "确认订单",
            )
    }
}
