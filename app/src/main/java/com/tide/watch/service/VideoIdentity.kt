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
        fun clock(hints: List<String>): Playback? = PlayerTime.read(hints)

        fun key(labels: Set<String>): Int? =
            labels.filter { label ->
                label.length >= MIN_LENGTH && ("#" in label || label.startsWith("视频笔记") || label.startsWith("作者")) &&
                    "进度" !in label && "时长" !in label
            }.maxByOrNull { it.length }?.hashCode()

        private const val STARTUP_TICKS = 3
        private const val MIN_LENGTH = 6
    }
}
