package com.tide.watch.service

import com.tide.watch.engine.Reason
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class ReadInterrupted(val causeCode: String) : Exception(causeCode)

// Only wrap accessibility tree access. Never retry storage errors or consume coroutine cancellation.
internal inline fun <T> readNodes(block: () -> T): T =
    try {
        block()
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: IllegalStateException) {
        throw ReadInterrupted("staleNode")
    } catch (_: IndexOutOfBoundsException) {
        throw ReadInterrupted("treeChanged")
    }

internal class BrowseGuard {
    private var failures = 0
    private var emptyLists = 0
    private var previousList: Pair<Int, Int>? = null
    private var revision = -1L

    fun sync(control: Long) {
        if (revision != control) {
            revision = control
            reset()
        }
    }

    fun reset() {
        failures = 0
        emptyLists = 0
        previousList = null
    }

    // A successful gesture callback alone does not mean that the list advanced.
    fun listStuck(
        window: Int,
        fingerprint: Int,
    ): Boolean {
        val current = window to fingerprint
        emptyLists = if (current == previousList) emptyLists + 1 else 1
        previousList = current
        return emptyLists >= MAX_EMPTY
    }

    fun retryDelay(): Long? {
        failures++
        return if (failures <= RETRIES) failures * BACKOFF else null
    }

    private companion object {
        const val RETRIES = 2
        const val BACKOFF = 600L
        const val MAX_EMPTY = 4
    }
}

internal class ReadingWatchdog(
    private val timeoutMs: Long,
    private val now: () -> Long,
) {
    private var last = 0L

    fun pulse() {
        last = now()
    }

    suspend fun <T> monitor(
        interrupted: () -> Boolean,
        read: suspend () -> T,
    ): T =
        coroutineScope {
            pulse()
            val timer =
                launch {
                    while (true) {
                        val remaining = timeoutMs - (now() - last)
                        if (remaining <= 0) {
                            if (!interrupted()) throw ReadInterrupted("watchdog")
                            pulse()
                        } else {
                            delay(remaining)
                        }
                    }
                }
            try {
                read()
            } finally {
                timer.cancel()
            }
        }
}

internal class AlbumTurnProbe(result: Reason, private val expected: Pair<Int, Int>) {
    private var stable = result == Reason.READY && expected.first in 1 until expected.second
    private var observations = 0

    fun observe(index: Pair<Int, Int>?) {
        stable = stable && index == expected
        observations++
    }

    val unchanged get() = stable && observations >= 2
}
