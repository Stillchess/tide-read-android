package com.tide.watch.service

import com.tide.watch.engine.PhonePolicy

internal object VideoTiming {
    fun target(
        duration: Int?,
        fallback: Int,
        percent: Int,
        cap: Int,
    ): Int {
        val seconds =
            when {
                duration == null -> fallback
                percent == 0 -> duration
                else -> PhonePolicy.target(duration, percent)
            }
        return seconds.coerceIn(1, cap)
    }
}
