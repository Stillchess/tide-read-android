package com.tide.watch.service

internal object SwipeStart {
    private const val MIN_FRACTION = 0.5f

    fun choose(
        end: Float,
        start: Float,
        blockedLeft: Int,
        blockedRight: Int,
    ): Float? {
        if (start < blockedLeft || start > blockedRight) return start
        val adjusted = blockedLeft - 1f
        return adjusted.takeIf { it - end >= (start - end) * MIN_FRACTION }
    }
}
