package com.tide.watch.engine

internal class SearchReturnProbe(private val source: Int) {
    private var candidate = -1

    fun observe(
        window: Int,
        eligible: Boolean,
    ): Boolean {
        val previous = candidate
        candidate = if (eligible) window else -1
        return candidate >= 0 && (candidate == source || candidate == previous)
    }
}
