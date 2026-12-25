package com.tide.watch.service

import com.tide.watch.engine.Playback
import com.tide.watch.engine.PlayerTime

internal object VideoReadout {
    private val badge = Regex("""(?:视频(?:时长)?[，,：: ]*)?((?:\d{1,2}:)?\d{1,2}:[0-5]\d)""")
    private const val PERCENT = 100
    private val embedded = Regex("""(?:视频时长|总时长|时长)[，,：: ]*((?:\d{1,2}:)?\d{1,2}:[0-5]\d)(?![\d:])""")

    fun cover(labels: Set<String>): Int? {
        val badges =
            labels.flatMap {
                val text = it.trim().replace('：', ':')
                val exact = badge.matchEntire(text)
                if (exact != null) {
                    listOf(exact.groupValues[1])
                } else {
                    embedded.findAll(text).map { m -> m.groupValues[1] }.toList()
                }
            }
        return PlayerTime.read(labels + badges.map { "总时长 $it" })?.total
    }

    fun display(
        time: Playback?,
        fraction: Float?,
        known: Int?,
        cover: Int?,
        measured: Boolean,
        seconds: Int,
    ): String {
        if (time?.elapsed != null) return time.display()
        val total = time?.total ?: known ?: cover
        val duration = total?.let { Playback(null, it).display() }
        val progress = fraction?.let { "${(it * PERCENT).toInt()}%" }
        val source = if (known == null && time == null && cover != null) "封面" else ""
        if (duration != null) return source + duration + (progress?.let { " · $it" } ?: "")
        if (progress != null) return "进度 $progress"
        return if (measured) "总时长未知" else "停留目标 $seconds 秒"
    }
}
