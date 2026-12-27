package com.tide.watch.service

import com.tide.watch.engine.Playback
import com.tide.watch.engine.PlayerTime

internal object VideoReadout {
    private const val PERCENT = 100

    fun cover(labels: Set<String>): Int? = PlayerTime.cover(labels)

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
