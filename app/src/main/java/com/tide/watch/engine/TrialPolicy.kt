package com.tide.watch.engine

internal enum class DetailKind { VIDEO, IMAGE, UNKNOWN }

internal object TrialPolicy {
    private val page = Regex("""(?<![\d/／])(\d{1,2})\s*[/／]\s*(\d{1,2})(?![\d/／])""")
    private val chinese = Regex("""第?\s*(\d{1,2})\s*[张页图][，,。 ]*共\s*(\d{1,2})\s*[张页图]""")
    private val english = Regex("""(?<!\d)(\d{1,2})\s+of\s+(\d{1,2})(?!\d)""", RegexOption.IGNORE_CASE)
    private val video = setOf("视频进度", "视频详情", "暂停播放", "播放视频", "视频播放器")
    private val excluded = setOf("广告", "赞助", "商品卡", "直播中", "进入直播间", "立即购买")

    fun candidate(
        labels: Set<String>,
        words: List<String>,
    ): Boolean = labels.isNotEmpty() && labels.none { label -> (excluded + words).any { it in label } }

    fun mergedCover(
        width: Int,
        height: Int,
        screenWidth: Int,
        screenHeight: Int,
        top: Int,
    ): Boolean =
        coverShape(width, height, screenWidth, screenHeight) && height >= width &&
            top >= screenHeight / HEADER_RATIO && top + height / 3 < screenHeight * BODY_RATIO / 100

    private const val HEADER_RATIO = 12
    private const val BODY_RATIO = 65

    fun coverShape(
        width: Int,
        height: Int,
        screenWidth: Int,
        screenHeight: Int,
    ): Boolean = width >= screenWidth / 3 && width <= screenWidth * 2 / 3 && height >= screenHeight / 8

    fun rejection(
        large: Boolean,
        clickable: Boolean,
        described: Boolean,
        labels: Set<String>,
        words: List<String>,
    ): String =
        when {
            !large -> "CLIPPED"
            !clickable -> "NO_TARGET"
            !described -> "NO_DESCRIPTION"
            !candidate(labels, emptyList()) -> "EXCLUDED_TYPE"
            !candidate(labels, words.filter { it.isNotBlank() }) -> "EXCLUDED_WORD"
            else -> "READY"
        }

    private val formats = listOf(page, chinese, english)

    fun imageIndex(labels: Set<String>): Pair<Int, Int>? {
        var found: Pair<Int, Int>? = null
        for (label in labels) {
            if (label.none { it.isDigit() }) continue
            for (pattern in formats) {
                for (match in pattern.findAll(label)) {
                    val i = match.groupValues[1].toInt()
                    val total = match.groupValues[2].toInt()
                    if (i !in 1..total) continue
                    if (found != null && found != (i to total)) return null
                    found = i to total
                }
            }
        }
        return found
    }

    fun explicitIndex(labels: Set<String>): Pair<Int, Int>? =
        imageIndex(labels.filter { chinese.containsMatchIn(it) }.toSet())

    fun kind(
        labels: Set<String>,
        hasPager: Boolean,
        hasSeek: Boolean,
        explicit: Pair<Int, Int>? = explicitIndex(labels),
        index: Pair<Int, Int>? = explicit ?: imageIndex(labels),
    ): DetailKind {
        val image = explicit != null || (hasPager && (index != null || "图文详情" in labels))
        val movie = hasSeek || labels.any { it in video || it == "播放" || it == "暂停" }
        return when {
            image == movie -> DetailKind.UNKNOWN
            image -> DetailKind.IMAGE
            else -> DetailKind.VIDEO
        }
    }
}
