package com.tide.watch.service

import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Screen
import com.tide.watch.engine.Snapshot
import com.tide.watch.engine.TrialPolicy

internal enum class AdEvidence { NONE, BLOCKED, MENTION, PROMOTION, UNCERTAIN }

internal object AdRecovery {
    private val sensitive = Regex("支付|付款|收银台|提交订单|登录|验证码|安全验证|权限请求|授权|密码|确认购买|确认订单")
    private val otherPage = setOf("首页", "发现", "搜索结果", "综合", "推荐页", "用户主页", "取消", "确认", "发送")
    private val promotion = Regex("""^(?:广告|赞助)(?:\s|[·，,:：]|$)|^(?:商业赞助|品牌赞助|推广链接|立即购买|立即下载|了解详情|立即打开)$""")
    private val hint = Regex("广告|赞助")

    private const val MAX_PROMOTION_LABEL = 28

    fun classify(
        snapshot: Snapshot,
        knownNote: Boolean,
    ): AdEvidence {
        if (PageRecognizer.recognize(snapshot).screen != Screen.AD) return AdEvidence.NONE
        val labels = snapshot.labels
        if (!knownNote || labels.any { it in otherPage || sensitive.containsMatchIn(it) }) return AdEvidence.BLOCKED
        val back = labels.any { it == "返回" || it == "返回上一页" }
        val anchor =
            TrialPolicy.explicitIndex(labels) != null || PageSafety.commentSheet(labels) ||
                labels.any { it.contains("说点什么") || it == "图文详情" || it == "视频详情" || PageSafety.commentButton(it) }
        if (!back && !anchor) return AdEvidence.BLOCKED
        if (labels.any { label -> label.length <= MAX_PROMOTION_LABEL && promotion.containsMatchIn(label) }) {
            return AdEvidence.PROMOTION
        }
        val plain = withoutHint(snapshot)
        val screen = PageRecognizer.recognize(plain).screen
        val comments = labels.any { "说点什么" in it } && labels.any { it == "回复" || "条回复" in it }
        val detail =
            screen == Screen.IMAGE || screen == Screen.VIDEO ||
                TrialPolicy.explicitIndex(plain.labels) != null || comments
        return if (back && detail && screen in setOf(Screen.IMAGE, Screen.VIDEO, Screen.UNKNOWN)) {
            AdEvidence.MENTION
        } else {
            AdEvidence.UNCERTAIN
        }
    }

    fun withoutHint(snapshot: Snapshot) = snapshot.copy(labels = snapshot.labels.map { hint.replace(it, "") }.toSet())

    fun canSkip(
        snapshot: Snapshot,
        reason: Reason,
        source: Int,
        window: Int,
        noteWindow: Int,
    ): Boolean {
        if (reason != Reason.WAIT || source < 0 || window < 0 || window == source || window != noteWindow) return false
        return classify(snapshot, true) in setOf(AdEvidence.PROMOTION, AdEvidence.UNCERTAIN)
    }
}

// A failed cover is only suppressed in this task, never persisted as a completed note.
internal class FailedCovers {
    private val keys = linkedSetOf<String>()

    fun remember(key: String) {
        keys.remove(key)
        keys.add(key)
        if (keys.size > MAX_KEYS) keys.remove(keys.first())
    }

    operator fun contains(key: String) = key in keys

    private companion object {
        const val MAX_KEYS = 32
    }
}
