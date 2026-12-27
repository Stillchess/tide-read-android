package com.tide.watch.service

// A single in-memory entry. Window or author alone never proves that the same item resumed.
internal class VideoCoverCache {
    private var window = -1
    private var token: String? = null
    private var seconds: Int? = null

    fun clear() {
        window = -1
        token = null
        seconds = null
    }

    fun remember(
        id: Int,
        caption: String?,
        duration: Int?,
    ) {
        clear()
        if (id < 0 || caption == null || duration == null || duration <= 0) return
        window = id
        token = caption
        seconds = duration
    }

    fun restore(
        id: Int,
        caption: String?,
    ): Int? {
        if (id != window || token == null || token != caption) clear()
        return seconds
    }

    companion object {
        fun caption(labels: Set<String>): String? =
            labels.filter {
                it.startsWith("视频笔记") && it.length >= MIN_CAPTION && "进度" !in it && "时长" !in it
            }.singleOrNull()

        private const val MIN_CAPTION = 12
    }
}
