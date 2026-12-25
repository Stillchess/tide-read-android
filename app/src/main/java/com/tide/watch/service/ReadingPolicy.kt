package com.tide.watch.service

import com.tide.watch.engine.DetailKind

internal object ReadingPolicy {
    private const val LONG_TEXT = 65
    private const val HEADER = 0.66f
    private val duration = Regex("""\d{1,2}:[0-5]\d""")

    fun body(
        labels: Set<String>,
        anchor: Float?,
    ): Boolean {
        if (labels.any { it == "回复" || it == "首评" || it.contains("作者赞过") || it.contains("条回复") }) return false
        if (anchor != null) return anchor > HEADER
        return labels.any { it.length >= LONG_TEXT || it.contains("编辑于") || it.contains("#话题") }
    }

    fun media(labels: Set<String>): DetailKind {
        val video = labels.any { it == "视频" || it.startsWith("视频笔记") || duration.matches(it) }
        val image = labels.any { it == "图文" || it.startsWith("图文笔记") || it.contains("多张图片") }
        return when {
            video == image -> DetailKind.UNKNOWN
            video -> DetailKind.VIDEO
            else -> DetailKind.IMAGE
        }
    }
}
