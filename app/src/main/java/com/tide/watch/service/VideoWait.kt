package com.tide.watch.service

// Count active time for this item, including time spent reading the accessibility tree.
internal class VideoWait(private val startMs: Long, private val limitSeconds: Int) {
    fun seconds(activeMs: Long): Int = ((activeMs - startMs).coerceAtLeast(0L) / SECOND).toInt()

    fun expired(activeMs: Long): Boolean = seconds(activeMs) >= limitSeconds

    private companion object {
        const val SECOND = 1000L
    }
}
