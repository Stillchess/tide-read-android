package com.tide.watch.service

import com.tide.watch.engine.Playback

// Hold opaque cover keys only for this task. No text, account data or stable identifiers in logs.
internal class VideoProbe {
    private val ids = mutableMapOf<String, Int>()
    private var ordinal = 0
    private var last: String? = null

    fun start(
        search: Boolean,
        key: String?,
        cover: Int?,
        resumed: Boolean,
    ): String {
        last = null
        ordinal++
        val item = key?.let { ids.getOrPut(it) { ordinal } } ?: 0
        val origin = if (search) "search" else "feed"
        return "start=$ordinal item=$item origin=$origin cover=$cover resumed=$resumed"
    }

    fun sample(
        playback: Playback?,
        fraction: Float?,
        bars: Int,
        keyPresent: Boolean,
        hints: Boolean,
        state: String,
    ): String? {
        val shape =
            "total=${playback?.total} clock=${playback?.elapsed != null} range=${fraction != null} " +
                "bars=$bars key=$keyPresent hints=$hints state=$state"
        if (shape == last) return null
        last = shape
        val percent = fraction?.let { (it * PERCENT).toInt() }
        return "sample=$ordinal $shape position=${playback?.elapsed} percent=$percent"
    }

    fun end(reason: String) = "end=$ordinal reason=$reason"

    private companion object {
        const val PERCENT = 100
    }
}
