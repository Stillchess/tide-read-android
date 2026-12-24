package com.tide.watch.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class Phase {
    IDLE,
    PREPARING,
    RUNNING,
    PAUSED,
    RETRYING,
    WAITING_HUMAN,
    STOPPING,
    STOPPED,
    FAULT,
}

internal class WatchStateMachine {
    private val current = MutableStateFlow(Phase.IDLE)
    val state = current.asStateFlow()
    private val active = setOf(Phase.STOPPING, Phase.FAULT, Phase.PAUSED, Phase.WAITING_HUMAN)
    private val transitions =
        mapOf(
            Phase.IDLE to setOf(Phase.PREPARING),
            Phase.PREPARING to active + Phase.RUNNING,
            Phase.RUNNING to active + Phase.RETRYING,
            Phase.RETRYING to active + Phase.RUNNING,
            Phase.PAUSED to setOf(Phase.PREPARING, Phase.STOPPING, Phase.FAULT),
            Phase.WAITING_HUMAN to setOf(Phase.PREPARING, Phase.STOPPING, Phase.FAULT),
            Phase.FAULT to setOf(Phase.STOPPING),
            Phase.STOPPING to setOf(Phase.STOPPED),
            Phase.STOPPED to setOf(Phase.PREPARING),
        )

    @Synchronized
    fun move(next: Phase): Boolean {
        if (next !in transitions.getValue(current.value)) return false
        current.value = next
        return true
    }

    @Synchronized
    fun stop() = move(Phase.STOPPING) && move(Phase.STOPPED)
}
