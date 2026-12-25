package com.tide.watch.service

internal data class VisibleLine(val text: String, val top: Int, val bottom: Int)

internal enum class Section { BODY, POSITION, COMMENTS, END }

internal data class ReadingStep(val section: Section, val number: Int, val scroll: Boolean)

internal class ReadingFlow(private val cap: Int, private val video: Boolean) {
    private var body = 0
    private var comments = 0
    private var total: Int? = null
    private var bodyDone = false
    private var positioned = false
    private val viewport = CommentViewport()
    private val bodyViews = mutableSetOf<Set<VisibleLine>>()
    private val stop = ReadingStep(Section.END, 0, false)

    fun next(lines: List<VisibleLine>): ReadingStep {
        val labels = lines.map { it.text }.toSet()
        val header = lines.firstOrNull { count.matches(it.text) }
        val anchor = header?.top
        val replies = lines.filter { it.text == "回复" && it.top >= (anchor ?: 0) }.distinctBy { it.top }
        val footer = labels.any { it in CommentViewport.endings }
        val empty = labels.any { it.startsWith("暂无评论") || it == "抢首评" }
        if (header != null) total = count.matchEntire(header.text)?.groupValues?.get(1)?.toIntOrNull()
        val prose = lines.filter { it.text.length >= LONG_TEXT && (anchor == null || it.top < anchor) }
        val bodyVisible =
            !video && !bodyDone && comments == 0 && prose.isNotEmpty() &&
                (anchor != null || (replies.isEmpty() && (empty || !footer)))
        if (bodyVisible && !bodyViews.add(prose.toSet())) return stop
        if (bodyVisible && body < MAX_BODY) {
            val more = anchor == null && !footer && !empty
            bodyDone = !more || body + 1 >= MAX_BODY
            return ReadingStep(Section.BODY, ++body, !bodyDone)
        }
        if (comments >= cap || empty || total == 0 || lines.isEmpty()) return stop
        if (!video && comments == 0 && replies.isEmpty() && !footer && (anchor == null || anchor > LOW_HEADER)) {
            if (positioned) return stop
            positioned = true
            return ReadingStep(Section.POSITION, 0, true)
        }
        val end = viewport.end(labels)
        if (end == "unchanged") return stop
        val last = footer || fits(lines, anchor, replies) || comments + 1 >= cap
        return ReadingStep(Section.COMMENTS, ++comments, !last)
    }

    private fun fits(
        lines: List<VisibleLine>,
        anchor: Int?,
        replies: List<VisibleLine>,
    ): Boolean {
        val expected = total ?: return false
        val below = lines.filter { it.top > (anchor ?: 0) && it.text.isNotBlank() && "说点什么" !in it.text }
        if (below.any { it.bottom >= CONTENT_BOTTOM && it.text.length >= LONG_TEXT }) return false
        if (replies.isNotEmpty()) return replies.count { it.bottom <= CONTENT_BOTTOM } >= expected
        if (anchor == null || anchor >= HEADER_TOP) return false
        val rows = below.filter { it.text.contains("分钟前") || it.text.contains("小时前") || it.text == "刚刚" }
        if (rows.any { it.bottom >= CONTENT_BOTTOM }) return false
        if (rows.distinctBy { it.top }.size >= expected) return true
        return expected == 1 && below.any { it.bottom < CONTENT_BOTTOM }
    }

    private companion object {
        val count = Regex("""(?:共\s*)?(\d+)\s*条评论""")
        const val LONG_TEXT = 65
        const val CONTENT_BOTTOM = 92
        const val HEADER_TOP = 45
        const val LOW_HEADER = 72
        const val MAX_BODY = 12
    }
}
