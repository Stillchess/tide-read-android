package com.tide.watch.service

import com.tide.watch.engine.Playback
import com.tide.watch.engine.PlayerTime

internal class VideoIdentity(private var current: Int?) {
    private var pending: Int? = null

    // The initial accessibility tree may contain only the author before the caption loads.
    fun changedAfterLoad(
        key: Int?,
        ticks: Int,
    ): Boolean {
        if (ticks > STARTUP_TICKS) return changed(key)
        if (key != null) current = key
        pending = null
        return false
    }

    fun changed(key: Int?): Boolean {
        if (current == null) current = key
        if (key == null || key == current) {
            pending = null
            return false
        }
        if (pending != key) {
            pending = key
            return false
        }
        current = key
        pending = null
        return true
    }

    companion object {
        private val pair = Regex("""((?:\d{1,2}:)?\d{1,2}:\d{2})\s*(?:/|共|总时长)\s*((?:\d{1,2}:)?\d{1,2}:\d{2})""")
        private val units = Regex("""(?:(\d+)分)?(\d+)秒""")

        fun clock(hints: List<String>): Playback? {
            for (hint in hints) {
                val value = hint.replace('：', ':').replace('／', '/')
                val match = pair.find(value)
                if (match != null) return PlayerTime.read(listOf(match.value.replace("总时长", "/")))
                val parts = units.findAll(value).map { it.groupValues }.toList()
                if (parts.size == 2 && ("共" in value || "总" in value || "/" in value)) {
                    val times = parts.map { (it[1].toIntOrNull() ?: 0) * 60 + (it[2].toIntOrNull() ?: return null) }
                    if (times.last() > 0 && times.first() in 0..times.last()) {
                        return Playback(times.first(), times.last())
                    }
                }
            }
            return null
        }

        fun key(labels: Set<String>): Int? =
            labels.filter { label ->
                label.length >= MIN_LENGTH && ("#" in label || label.startsWith("视频笔记") || label.startsWith("作者")) &&
                    "进度" !in label && "时长" !in label
            }.maxByOrNull { it.length }?.hashCode()

        private const val STARTUP_TICKS = 3
        private const val MIN_LENGTH = 6
    }
}
