package com.tide.watch.service

internal class SearchCycle(
    private val words: List<String>,
    current: String,
    private val every: Int,
) {
    private var index = words.indexOf(current)
    private var completed = 0
    private var misses = 0

    fun next(result: String): String? {
        if (words.size < 2 || index < 0) return null
        when (result) {
            "单篇完成 · 已返回" -> {
                completed++
                misses = 0
            }
            "当前候选笔记均已看过", "未找到可确认的笔记封面" -> misses++
            else -> misses = 0
        }
        if (completed < every && misses < EMPTY_LIMIT) return null
        index = (index + 1) % words.size
        completed = 0
        misses = 0
        return words[index]
    }

    private companion object {
        const val EMPTY_LIMIT = 3
    }
}

internal class Takeover(private val seconds: Int) {
    var active = false
        private set
    private var lastGesture = -SELF_MS
    private var lastClick = -CLICK_MS

    fun nodeClick(at: Long) {
        lastClick = at
    }

    private var held = false
    private var startedAt = -1L

    fun start(at: Long) {
        startedAt = at
    }

    val timed get() = seconds > 0
    private var release: Long? = null

    fun dispatched(at: Long) {
        lastGesture = at
    }

    fun outside(
        at: Long,
        interacting: Boolean = false,
    ): Boolean {
        if (interacting && !active) {
            // A node action can echo once through the overlay. Real TOUCH_INTERACTION_START still wins.
            if (at - lastClick in 0L until INTERACTION_ECHO_MS) {
                lastClick = -CLICK_MS
                return false
            }
            if (held || at < startedAt) return false
            active = true
            if (timed) release = at + seconds * SECOND
            return true
        }
        if (!active && startedAt >= 0 && at < startedAt + STARTUP_MS) return false
        if (!active && at - lastClick in 0L until CLICK_MS) {
            lastClick = -CLICK_MS
            return false
        }
        if (held || !down(at)) return false
        held = false
        if (timed) release = at + seconds * SECOND
        return true
    }

    fun down(at: Long): Boolean {
        if (at < startedAt) return false
        if (!active && at - lastGesture <= SELF_MS) return false
        active = true
        held = true
        release = null
        return true
    }

    fun up(at: Long) {
        held = false
        if (active && seconds > 0) release = at + seconds * SECOND
    }

    fun keyboard(at: Long) {
        active = true
        activity(at)
    }

    fun activity(at: Long) {
        if (active && timed && !held) release = maxOf(release ?: 0L, at + seconds * SECOND)
    }

    fun remaining(now: Long): Long? = release?.let { ((it - now).coerceAtLeast(0) + SECOND - 1) / SECOND }

    fun clear() {
        held = false
        active = false
        release = null
    }

    private companion object {
        const val SELF_MS = 950L
        const val STARTUP_MS = 1500L
        const val CLICK_MS = 150L
        const val INTERACTION_ECHO_MS = 40L
        const val SECOND = 1000L
    }
}
