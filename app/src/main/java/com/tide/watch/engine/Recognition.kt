package com.tide.watch.engine

internal enum class Screen {
    FEED,
    SEARCH,
    TOPIC,
    AUTHOR,
    VIDEO,
    IMAGE,
    LIVE,
    AD,
    SHOP,
    SPLASH,
    TEEN,
    UPDATE,
    VERIFY,
    SYSTEM,
    NETWORK,
    UNKNOWN,
}

internal data class Snapshot(
    val app: String,
    val labels: Set<String>,
    val ids: Set<String> = emptySet(),
    val noteId: String? = null,
    val autoplay: Boolean = false,
) {
    // Classification belongs to this snapshot only. copy() starts a new classification.
    val recognition: Recognition by lazy { PageRecognizer.classify(this) }
}

internal data class Recognition(val screen: Screen, val confidence: Double)

internal object PageRecognizer {
    const val TARGET = "com.xingin.xhs"
    private const val TEXT_SCORE = 0.85
    private val blockers =
        linkedMapOf(
            Screen.VERIFY to
                setOf(
                    "验证码", "安全验证", "请完成验证", "登录已失效", "登录后继续", "滑块验证",
                    "滑动验证", "拼图验证", "手机号登录", "一键登录", "登录解锁",
                ),
            Screen.SYSTEM to setOf("允许访问", "权限请求"),
            Screen.NETWORK to setOf("网络异常", "加载超时", "网络连接失败"),
            Screen.TEEN to setOf("青少年模式提示"),
            Screen.UPDATE to setOf("发现新版本", "版本更新"),
            Screen.SPLASH to setOf("开屏广告"),
            Screen.AD to setOf("广告", "赞助"),
            Screen.SHOP to setOf("商品卡", "立即购买"),
            Screen.LIVE to setOf("直播中", "进入直播间"),
        )
    private val pages =
        linkedMapOf(
            Screen.VIDEO to setOf("视频详情", "视频进度"),
            Screen.IMAGE to setOf("图文详情", "图片页码"),
            Screen.SEARCH to setOf("搜索结果"),
            Screen.TOPIC to setOf("话题页", "话题详情"),
            Screen.AUTHOR to setOf("用户主页"),
            Screen.FEED to setOf("推荐页"),
        )

    fun recognize(frame: Snapshot): Recognition = frame.recognition

    internal fun classify(frame: Snapshot): Recognition {
        if (frame.app != TARGET) return Recognition(Screen.SYSTEM, 1.0)
        val labels = frame.labels.map { it.trim() }
        val block =
            blockers.entries.firstOrNull { (_, hints) ->
                labels.any { label -> hints.any { hint -> label.contains(hint) } }
            }
        if (block != null) return Recognition(block.key, TEXT_SCORE)
        val ids = frame.ids.map { it.substringAfterLast('/') }
        val matches =
            pages.filter { (screen, hints) ->
                labels.any { it in hints } || screen.name.lowercase() + "_page" in ids
            }
        val page = matches.keys.singleOrNull() ?: return Recognition(Screen.UNKNOWN, 0.0)
        return Recognition(page, TEXT_SCORE)
    }
}
