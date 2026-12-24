package com.tide.watch.engine

import com.tide.watch.domain.WatchConfig
import java.time.LocalTime
import kotlin.random.Random

internal enum class Operation { NEXT, TURN, STAY, BACK, RETRY, WAIT, STOP, OPEN_NOTE }

internal data class Decision(val action: Operation, val seconds: Double = 0.0)

internal fun interface ActionExecutor {
    suspend fun execute(decision: Decision): Boolean
}

internal class WatchEngine(
    private val config: WatchConfig,
    random: Random,
    private val executor: ActionExecutor,
    private val audit: (Phase, Screen, Operation) -> Unit,
) {
    private val machine = WatchStateMachine()
    val state = machine.state
    private val strategy = Strategy(config, random)
    private val seen = mutableSetOf<String>()
    private var retries = 0
    private var remaining = 0
    private var viewing: String? = null
    private var returning = false

    fun prepare(ready: Boolean): Boolean {
        if (!machine.move(Phase.PREPARING)) return false
        machine.move(if (ready) Phase.RUNNING else Phase.WAITING_HUMAN)
        return ready
    }

    fun pause() = machine.move(Phase.PAUSED)

    fun stop() = machine.stop()

    suspend fun step(
        frame: Snapshot,
        usage: Usage,
        now: LocalTime,
    ): Decision {
        val screen = PageRecognizer.recognize(frame).screen
        val decision = decide(screen, frame, strategy.gate(now, usage))
        if (decision.action !in passive && state.value == Phase.RUNNING && !executor.execute(decision)) {
            machine.move(Phase.FAULT)
            audit(state.value, screen, Operation.STOP)
            return Decision(Operation.STOP)
        }
        audit(state.value, screen, decision.action)
        return decision
    }

    private fun decide(
        screen: Screen,
        frame: Snapshot,
        gate: Gate,
    ): Decision {
        if (state.value !in enabled) return Decision(Operation.WAIT)
        if (gate == Gate.LIMIT) {
            machine.move(Phase.FAULT)
            return Decision(Operation.STOP)
        }
        if (gate != Gate.OPEN) return hold(Phase.PAUSED)
        if (screen in blocked) return hold(Phase.WAITING_HUMAN)
        if (screen == Screen.NETWORK) return retry()
        if (state.value == Phase.RETRYING) machine.move(Phase.RUNNING)
        retries = 0
        return browse(screen, frame)
    }

    private fun retry(): Decision {
        if (retries >= MAX_RETRIES) return hold(Phase.PAUSED)
        retries++
        machine.move(Phase.RETRYING)
        return Decision(Operation.RETRY, RETRY_SECONDS)
    }

    private fun hold(phase: Phase): Decision {
        machine.move(phase)
        return Decision(Operation.WAIT)
    }

    private fun browse(
        screen: Screen,
        frame: Snapshot,
    ): Decision =
        when (screen) {
            Screen.AD, Screen.SHOP, Screen.LIVE, Screen.FEED -> next()
            Screen.SEARCH, Screen.TOPIC, Screen.AUTHOR -> {
                returning = true
                Decision(Operation.OPEN_NOTE)
            }
            Screen.VIDEO, Screen.IMAGE -> detail(screen, frame)
            else -> hold(Phase.WAITING_HUMAN)
        }

    private fun detail(
        screen: Screen,
        frame: Snapshot,
    ): Decision {
        val id = frame.noteId ?: return hold(Phase.WAITING_HUMAN)
        if (frame.autoplay && config.autoPlayPause) return hold(Phase.PAUSED)
        if (id != viewing) {
            if (config.dedupe && id in seen) return leave()
            viewing = id
            seen.add(id)
            remaining = if (screen == Screen.IMAGE) strategy.pages() - 1 else 0
            val seconds = if (screen == Screen.IMAGE) strategy.imageSeconds() else strategy.videoSeconds()
            return Decision(Operation.STAY, seconds.toDouble())
        }
        if (remaining > 0 && screen == Screen.IMAGE) {
            remaining--
            return Decision(Operation.TURN, strategy.imageSeconds().toDouble())
        }
        return leave()
    }

    private fun leave(): Decision {
        viewing = null
        val back = returning
        returning = false
        return if (back) Decision(Operation.BACK) else next()
    }

    private fun next() = Decision(Operation.NEXT, strategy.interval())

    private companion object {
        const val RETRY_SECONDS = 5.0
        const val MAX_RETRIES = 3
        val enabled = setOf(Phase.RUNNING, Phase.RETRYING)
        val passive = setOf(Operation.STOP, Operation.WAIT, Operation.RETRY)
        val blocked = setOf(Screen.VERIFY, Screen.SYSTEM, Screen.UNKNOWN, Screen.TEEN, Screen.UPDATE, Screen.SPLASH)
    }
}
