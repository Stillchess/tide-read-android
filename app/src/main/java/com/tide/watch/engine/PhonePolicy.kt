package com.tide.watch.engine

internal object PhonePolicy {
    private val count = Regex("""共\s*(\d+)\s*条评论""")
    private val length = Regex("""(?:视频时长|总时长|时长)[:： ]*(?:(\d{1,3})分)?(\d{1,3})秒""")
    private const val FEW = 4
    private const val SHORT = 10
    private const val MINUTE = 60
    private const val SCALE = 100

    private val ai = Regex("""问点点|点点AI|AI参考|参考\s*\d+\s*篇笔记生成|继续追问|AI总结|AI回答""", RegexOption.IGNORE_CASE)

    fun aiCard(label: String): Boolean = ai.containsMatchIn(label)

    fun duration(label: String): Int? {
        val result = length.find(label) ?: return null
        val minutes = result.groupValues[1].toIntOrNull() ?: 0
        val seconds = result.groupValues[2].toInt()
        if (minutes > 0 && seconds >= MINUTE) return null
        return (minutes * MINUTE + seconds).takeIf { it > 0 }
    }

    fun isSearch(
        labels: Set<String>,
        term: String,
    ): Boolean =
        term.isNotBlank() && term in labels && "推荐页" !in labels &&
            ("搜索结果" in labels || ("综合" in labels && ("视频" in labels || "用户" in labels))) &&
            labels.none { "共" in it && "条评论" in it }

    fun target(
        total: Int,
        percent: Int,
    ): Int = (total * percent + SCALE - 1) / SCALE

    fun comments(
        labels: Set<String>,
        cap: Int,
    ): Int {
        if (labels.any { it in setOf("到底了", "抢首评", "没有更多评论", "没有更多了", "没有更多评论了", "暂无评论", "已到底") }) return 0
        val n = labels.firstNotNullOfOrNull { count.find(it)?.groupValues?.get(1)?.toIntOrNull() }
        return when {
            n == null -> cap
            n == 0 -> 0
            n <= FEW -> minOf(cap, 1)
            n <= SHORT -> minOf(cap, 2)
            else -> cap
        }
    }
}
