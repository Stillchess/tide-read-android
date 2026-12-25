package com.tide.watch.engine

internal object FeedCheck {
    const val MAX_SWIPES = 10
    const val MAX_NODES = 600

    fun accepts(frame: Snapshot): Boolean {
        val screen = PageRecognizer.recognize(frame).screen
        return screen == Screen.FEED && frame.labels.contains("推荐页")
    }

    fun classify(
        frame: Snapshot,
        hasList: Boolean,
    ): Screen {
        val original = PageRecognizer.recognize(frame).screen
        if (!hasList || "推荐页" !in frame.labels || original !in cardTypes) return original
        val labels = frame.labels.map { cardHints.replace(it, "") }.toSet()
        return PageRecognizer.recognize(frame.copy(labels = labels)).screen
    }

    fun searchList(
        frame: Snapshot,
        hasList: Boolean,
        term: String,
    ): Boolean {
        if (!hasList || !PhonePolicy.isSearch(frame.labels, term)) return false
        val screen = PageRecognizer.recognize(frame).screen
        if (screen == Screen.UNKNOWN || screen == Screen.SEARCH) return true
        if (screen !in cardTypes) return false
        val clean = frame.copy(labels = frame.labels.map { cardHints.replace(it, "") }.toSet())
        return PageRecognizer.recognize(clean).screen in setOf(Screen.SEARCH, Screen.UNKNOWN)
    }

    fun returnedSearch(
        frame: Snapshot,
        hasList: Boolean,
        term: String,
    ): Boolean {
        val labels = frame.labels
        if (!hasList || term !in labels || "搜索" !in labels) return false
        return continuedSearch(frame, term, true)
    }

    fun continuedSearch(
        frame: Snapshot,
        term: String,
        sameList: Boolean,
    ): Boolean {
        if (!sameList || term.isBlank() || frame.app != PageRecognizer.TARGET) return false
        val labels = frame.labels
        val tabs = "综合" in labels && ("视频" in labels || "用户" in labels || "图文" in labels)
        val query = labels.any { it == term || it == "搜索框，$term" || it == "搜索：$term" }
        if (!query && !tabs && "搜索结果" !in labels) return false
        if ("推荐页" in labels || TrialPolicy.explicitIndex(labels) != null) return false
        if (labels.any { "条评论" in it || it == "说点什么" || it == "视频详情" || it == "图文详情" }) return false
        val clean = frame.copy(labels = labels.map { cardHints.replace(it, "") }.toSet())
        return PageRecognizer.recognize(clean).screen in setOf(Screen.UNKNOWN, Screen.SEARCH)
    }

    private val cardTypes = setOf(Screen.AD, Screen.SHOP, Screen.LIVE)
    private val cardHints = Regex("广告|赞助|商品卡|立即购买|直播中|进入直播间")

    fun explain(
        labels: Set<String>,
        selected: Set<String>,
    ): FeedEvidence =
        FeedEvidence(
            "首页" in labels, "发现" in labels, "推荐" in labels,
            "搜索" in labels, "消息" in labels, "我" in labels,
            "首页" in selected, "发现" in selected, "推荐" in selected, "精选" in selected,
        )

    fun fromVisibleLabels(
        app: String,
        labels: Set<String>,
        selected: Set<String>,
        hasList: Boolean = false,
    ): Snapshot {
        val hit = explain(labels, selected)
        val collapsed =
            hasList && hit.homeSelected && hit.discoverSelected && !hit.hasRecommend &&
                hit.hasHome && hit.hasDiscover && hit.hasSearch && hit.hasMessage && hit.hasMe &&
                selected.all { it == "首页" || it == "发现" }
        val result = if (hit.direct || hit.discovery || collapsed) labels + "推荐页" else labels - "推荐页"
        return Snapshot(app, result)
    }
}

internal data class FeedEvidence(
    val hasHome: Boolean,
    val hasDiscover: Boolean,
    val hasRecommend: Boolean,
    val hasSearch: Boolean,
    val hasMessage: Boolean,
    val hasMe: Boolean,
    val homeSelected: Boolean,
    val discoverSelected: Boolean,
    val recommendSelected: Boolean,
    val featuredSelected: Boolean,
) {
    val direct get() = recommendSelected && hasHome && hasDiscover
    val discovery get() =
        homeSelected && discoverSelected && hasRecommend && hasSearch &&
            (hasMessage || hasMe) && !featuredSelected
}
