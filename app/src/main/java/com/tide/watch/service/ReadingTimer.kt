package com.tide.watch.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

internal class ReadingTimer {
    private val revisions = MutableStateFlow(0L)
    var revision: Long
        get() = revisions.value
        set(value) {
            revisions.value = value
        }

    suspend fun awaitStay(duration: Long): Boolean {
        val start = revision
        val interrupted = withTimeoutOrNull(duration) { revisions.first { it != start } }
        return interrupted == null && revision == start
    }
}
