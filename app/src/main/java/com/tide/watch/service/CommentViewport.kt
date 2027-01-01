package com.tide.watch.service

internal class CommentViewport {
    private val seen = mutableSetOf<Set<String>>()

    fun end(labels: Set<String>): String? {
        if (empty(labels) || labels.any { it.trim() in endings }) return "bottom"
        val content = labels.filterNot { transient.matches(it.trim()) }.toSet()
        return if (seen.add(content)) null else "unchanged"
    }

    companion object {
        private val zero = Regex("""共?0条评论|(?:全部)?评论(?:0|（0）|[(]0[)])""")
        private val prompt =
            Regex(
                """(?:(?:暂无|暂时没有|还没有|目前没有|还没有人|暂时还没有|尚无)(?:任何)?评论(?:哦|呢|呀|啦|噢|哟|过)?[，,。.!！~～…]*""" +
                    """(?:(?:快来|快去|来)?(?:抢首评|抢沙发|发表第一条评论|留下第一条评论|说点什么吧|发布第一条评论))?""" +
                    """|(?:快来|快去)?抢首评|成为第一个评论的人)[吧哦呀！!。~～…]*""",
            )
        private val spaces = Regex("""[\s　]+""")

        fun empty(labels: Set<String>) = labels.any { emptyLabel(it) }

        fun emptyLabel(label: String): Boolean {
            if (label.length > MAX_PROMPT || ("评论" !in label && "首评" !in label)) return false
            val clean = label.replace(spaces, "")
            return zero.matches(clean) || prompt.matches(clean)
        }

        private const val MAX_PROMPT = 48
        val endings =
            setOf(
                "没有更多评论了",
                "没有更多评论",
                "已显示全部评论",
                "已经到底了",
                "没有更多了",
                "到底了",
                "已到底",
                "- THE END -",
            )
        private val transient = Regex("""(?:刚刚|\d+分钟前|\d+秒前|\d{1,2}:\d{2}|\d+|加载中[.…]*)""")
    }
}
