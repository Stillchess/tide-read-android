package com.tide.watch.service

internal class RedirectProbe {
    private var candidate = -1

    fun confirm(
        window: Int,
        eligible: Boolean,
    ): Boolean {
        val previous = candidate
        candidate = if (eligible) window else -1
        return candidate >= 0 && candidate == previous
    }
}
