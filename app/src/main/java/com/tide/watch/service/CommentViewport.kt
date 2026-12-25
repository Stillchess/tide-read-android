package com.tide.watch.service

internal class CommentViewport {
    private val seen = mutableSetOf<Set<String>>()

    fun end(labels: Set<String>): String? {
        if (labels.any { it.trim() in endings }) return "bottom"
        val content = labels.filterNot { transient.matches(it.trim()) }.toSet()
        return if (seen.add(content)) null else "unchanged"
    }

    companion object {
        val endings =
            setOf(
                "暂无评论", "暂无评论，快来抢沙发", "共0条评论", "共 0 条评论", "0条评论",
                "没有更多评论了", "没有更多评论", "已显示全部评论", "已经到底了", "没有更多了", "到底了", "已到底", "- THE END -",
            )
        private val transient = Regex("""(?:刚刚|\d+分钟前|\d+秒前|\d{1,2}:\d{2}|\d+|加载中[.…]*)""")
    }
}
