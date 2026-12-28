package com.tide.watch.service

import android.view.accessibility.AccessibilityNodeInfo
import com.tide.watch.domain.WatchConfig
import com.tide.watch.engine.DetailKind
import com.tide.watch.engine.Reason
import kotlinx.coroutines.delay
import java.time.Clock
import kotlin.random.Random

internal fun interface PageReader {
    fun read(): Reading
}

internal fun interface VisionScanner {
    suspend fun scan(target: HeartTarget): Heart
}

internal fun interface NodeClicker {
    fun send(node: AccessibilityNodeInfo): Boolean
}

internal data class InteractionPorts(
    val reader: PageReader,
    val scanner: VisionScanner,
    val clicker: NodeClicker,
    val guard: (Long) -> String?,
    val ask: suspend (LikeOffer) -> Boolean,
    val confirmed: (ActionType) -> Unit,
    val clock: Clock = Clock.systemDefaultZone(),
    val random: Random = Random.Default,
    val pause: suspend (Long) -> Unit = { delay(it) },
    val settle: suspend () -> Unit = { delay(800L) },
    val noteActivity: () -> Int = { -1 },
)

internal enum class Outcome { POLICY_SKIP, RECOGNIZE_FAIL, CLICK_FAIL, OUTCOME_UNKNOWN, CONFIRMED, PREVIEW_ONLY }

internal data class Decision(val outcome: Outcome, val reason: String, val abort: Boolean = false)

internal data class CompletedNote(
    val window: Int,
    val kind: DetailKind,
    val identity: NoteIdentity?,
    val dwellMs: Long,
    val source: MatchSource,
    val revision: Long,
    val albumScrolled: Boolean = false,
    val initialCheck: String = "NOT_RUN",
) {
    fun rejection(
        frame: Reading,
        activity: Int,
    ): String? {
        val entry = identity ?: return "NO_IDENTITY"
        return entry.rejection(frame, kind, albumScrolled && activity == window)
    }
}

internal class InteractionFlow(
    private val config: WatchConfig,
    private val ledger: InteractionLedger,
    private val ports: InteractionPorts,
    private val terminal: (ActionType, Decision, String) -> Unit,
) {
    val policy = InteractionPolicy(config)
    private val rules = config.interactions
    private val attempted = mutableSetOf<String>()
    private var vision = "OFF"
    private var interval = 0
    private var pending = false
    private var ownsPending = false
    var sentOnNote = false
        private set

    suspend fun evaluate(note: CompletedNote) {
        interval = 0
        sentOnNote = false
        ownsPending = false
        val remaining = ActionType.entries.toMutableSet()
        try {
            val blocked =
                policy.blocked(
                    note.dwellMs,
                    note.source != MatchSource.NONE,
                    ledger.today(),
                    ports.clock.millis(),
                )
            for (action in ActionType.entries) {
                vision = "NOT_RUN"
                val result =
                    try {
                        val persisted = note.identity?.let { ledger.pending("$action/${it.key}") } == true
                        if (persisted) {
                            unknown("PERSISTED_UNKNOWN")
                        } else if (note.source == MatchSource.EXCLUDED) {
                            skip("EXCLUDED")
                        } else if (sentOnNote && !rules.combo) {
                            skip("COMBO_DISABLED")
                        } else if (blocked != null) {
                            skip(blocked)
                        } else {
                            evaluateOne(note, action)
                        }
                    } catch (cancel: kotlinx.coroutines.CancellationException) {
                        remaining.remove(action)
                        terminal(
                            action,
                            if (ownsPending) unknown("CANCELLED_AFTER_SEND") else skip("CANCELLED"),
                            vision,
                        )
                        throw cancel
                    } catch (fault: RuntimeException) {
                        if (ownsPending) unknown("INTERRUPTED") else fail("INTERRUPTED", true)
                    }
                remaining.remove(action)
                terminal(action, result, vision)
                if (result.abort) break
            }
        } finally {
            remaining.forEach { terminal(it, skip("ABORTED_BY_PREV_ACTION"), "NOT_RUN") }
        }
    }

    private suspend fun evaluateOne(
        note: CompletedNote,
        action: ActionType,
    ): Decision {
        pending = false
        try {
            ports.guard(note.revision)?.let { return fail(it, true) }
            val identity = note.identity ?: return fail("NO_IDENTITY", true)
            val reject = policy.rejection(action, ledger.today()) { ports.random.nextInt(100) }
            if (reject != null) return skip(reject)
            val key = "$action/${identity.key}"
            if (key in attempted || ledger.reserveOrUsed(key)) return skip("ALREADY_ATTEMPTED")
            if (sentOnNote) {
                ports.pause(ports.random.nextLong(1200L, 2201L))
                ports.guard(note.revision)?.let { return fail(it, true) }
            }
            return process(note, key, action)
        } catch (interrupted: ReadInterrupted) {
            return if (pending) unknown(interrupted.causeCode) else fail(interrupted.causeCode, true)
        }
    }

    private fun current(note: CompletedNote): Reading {
        ports.guard(note.revision)?.let { throw ReadInterrupted(it) }
        val frame = ports.reader.read()
        val labels = frame.frame?.labels ?: throw ReadInterrupted("NO_FRAME")
        if (frame.reason !in setOf(Reason.UNKNOWN, Reason.WAIT)) throw ReadInterrupted(frame.reason.name)
        if (frame.id != note.window || !LikePolicy.safe(labels)) throw ReadInterrupted("UNSAFE_PAGE")
        if (note.kind == DetailKind.VIDEO && PageSafety.commentSheet(labels)) throw ReadInterrupted("COMMENTS_OPEN")
        readNodes { note.rejection(frame, ports.noteActivity()) }?.let { throw ReadInterrupted(it) }
        return frame
    }

    private fun inspect(
        note: CompletedNote,
        action: ActionType,
    ): LikeAssist {
        val frame = current(note)
        val helper = LikeAssist(config.heartVision, action, note.identity?.key)
        readNodes { helper.observe(frame, note.kind) }
        return helper
    }

    private suspend fun process(
        note: CompletedNote,
        key: String,
        action: ActionType,
    ): Decision {
        val helper = inspect(note, action)
        val abort = helper.failure in setOf("MEDIA_CHANGED", "UNSAFE", "BLOCKED")
        val target = helper.candidate ?: return fail(helper.failure, abort)
        val offer = target.offer
        if (note.kind == DetailKind.IMAGE && note.identity?.toolbar?.get(action) != target.area) {
            return fail("TOOLBAR_CHANGED")
        }
        if (offer.status == LikeStatus.LIKED) return skip("ALREADY_ACTIVE")
        val visual = rules.visualCheck || config.heartVision
        if (visual) {
            val icon = ports.scanner.scan(target)
            vision = icon.name
            if (icon == Heart.UNKNOWN) return fail("VISION_UNKNOWN")
            if (icon == Heart.FILLED) return fail(if (offer.status == LikeStatus.AVAILABLE) "CONFLICT" else "FILLED")
        } else if (offer.status != LikeStatus.AVAILABLE) {
            return fail("NO_VISUAL_EVIDENCE")
        }
        if (config.heartVision) {
            if (inspect(note, action).candidate != target) return fail("TARGET_CHANGED")
            return Decision(Outcome.PREVIEW_ONLY, offer.status.name)
        }
        if (!rules.automatic) {
            if (!ports.ask(offer.copy(status = LikeStatus.AVAILABLE))) return skip("NOT_CONFIRMED")
            if (visual) {
                val check = inspect(note, action).candidate
                if (check != target) return fail("TARGET_CHANGED")
                vision = ports.scanner.scan(target).name
                if (vision != Heart.OUTLINE.name) return fail("VISION_CHANGED")
            }
        }
        val fresh = current(note)
        val sent =
            readNodes {
                helper.dispatch(fresh, note.kind, target, visual) { node ->
                    ports.guard(note.revision)?.let { throw ReadInterrupted(it) }
                    attempted.add(key)
                    var accepted = true
                    try {
                        accepted = ports.clicker.send(node)
                        accepted
                    } finally {
                        if (accepted && !ownsPending) {
                            pending = true
                            sentOnNote = true
                            if (interval == 0) interval = policy.interval(ports.random)
                            ledger.reserve(action, key, interval)
                            ownsPending = true
                        }
                    }
                }
            }
        if (!sent) {
            if (key !in attempted) return fail("TARGET_CHANGED")
            pending = false
            return Decision(Outcome.CLICK_FAIL, "REQUEST_REJECTED")
        }
        ports.settle()
        if (!verify(note, target, visual)) return unknown()
        pending = false
        ownsPending = false
        ledger.resolve(action, key)
        ports.confirmed(action)
        return Decision(Outcome.CONFIRMED, "ACTIVE")
    }

    private suspend fun verify(
        note: CompletedNote,
        before: HeartTarget,
        visual: Boolean,
    ): Boolean {
        val action = before.offer.action
        val after = inspect(note, action).candidate ?: return false
        if (!before.sameButton(after)) return false
        if (!visual) return after.offer.status == LikeStatus.LIKED
        val icon = ports.scanner.scan(after)
        vision += "_TO_$icon"
        if (icon != Heart.FILLED || after.offer.status == LikeStatus.AVAILABLE) return false
        val latest = inspect(note, action).candidate ?: return false
        return latest.offer.status != LikeStatus.AVAILABLE && before.sameButton(latest) && after.sameButton(latest)
    }

    private fun skip(reason: String) = Decision(Outcome.POLICY_SKIP, reason)

    private fun fail(
        reason: String,
        abort: Boolean = false,
    ) = Decision(Outcome.RECOGNIZE_FAIL, reason, abort)

    private fun unknown(reason: String = "UNVERIFIED") = Decision(Outcome.OUTCOME_UNKNOWN, reason, true)
}
