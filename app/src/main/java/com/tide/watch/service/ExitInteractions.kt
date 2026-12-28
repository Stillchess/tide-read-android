package com.tide.watch.service

import android.util.Log
import android.view.accessibility.AccessibilityWindowInfo
import com.tide.watch.data.AuditLogEntity
import com.tide.watch.domain.WatchConfig
import com.tide.watch.engine.Strategy
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.random.Random

internal class ExitInteractions(
    private val service: WatchService,
    reader: FeedReader,
    private val config: WatchConfig,
    private val write: suspend (AuditLogEntity) -> Unit,
    private val runId: String,
) {
    private val strategy = Strategy(config, Random.Default)
    private val ledger = InteractionLedger(service.getSharedPreferences("interactions", 0))
    private val scanner = HeartVision(service)
    private var sequence = 0
    private lateinit var current: CompletedNote
    private val messages = mutableListOf<AuditLogEntity>()
    private var cover = ""
    private var taskId = 0L
    private val flow =
        InteractionFlow(
            config,
            ledger,
            InteractionPorts(
                PageReader { reader.read(false) },
                VisionScanner { scanner.read(it, fresh = true) },
                NodeClicker(service::clickNode),
                ::guard,
                service::requestInteraction,
                service::interactionConfirmed,
                noteActivity = { service.noteActivityWindow },
            ),
            ::terminal,
        )
    val readOnly get() = config.heartVision
    val policy get() = flow.policy
    val sentOnNote get() = flow.sentOnNote

    private fun guard(revision: Long): String? =
        when {
            !service.interactionReady(revision) -> "CONTROL_CHANGED"
            !service.serviceMayResume(strategy) -> "PAUSED"
            service.windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD } -> "KEYBOARD"
            else -> null
        }

    private fun terminal(
        action: ActionType,
        result: Decision,
        vision: String,
    ) {
        val outcome = if (config.heartVision) Outcome.PREVIEW_ONLY else result.outcome
        val reason = result.reason
        val entry = current.identity
        Log.i(
            TAG,
            "runId=$runId noteSeq=$sequence kind=${current.kind} stage=FINAL action=$action " +
                "outcome=$outcome reasonCode=$reason matchSource=${current.source} dwellMs=${current.dwellMs} " +
                "headerCount=${entry?.header?.size ?: 0} bodyCount=${entry?.content?.size ?: 0} " +
                "entryCheck=${current.initialCheck} albumScrolled=${current.albumScrolled} " +
                "vision=$vision ledger=${ledger.today().summary()}",
        )
        val event = InteractionHistory.event(current, cover, action, result, config.heartVision, taskId)
        messages += event
    }

    suspend fun run(
        note: CompletedNote,
        summary: String,
    ) {
        sequence++
        current = note
        cover = summary
        taskId = service.interactionTaskId
        messages.clear()
        service.exitBusy = true
        try {
            flow.evaluate(note)
        } finally {
            service.exitBusy = false
            // A stop during readback still has a real, unresolved request to record.
            withContext(NonCancellable) {
                messages.forEach { write(it) }
            }
        }
    }

    companion object {
        private const val TAG = "TideInteraction"

        fun start(config: WatchConfig): String {
            val id = UUID.randomUUID().toString()
            with(config.interactions) {
                Log.i(
                    TAG,
                    "runId=$id noteSeq=0 kind=NONE stage=START action=NONE outcome=NA reasonCode=CONFIG " +
                        "matchSource=NONE dwellMs=0 vision=$visualCheck ledger=NA unlocked=$unlocked " +
                        "automatic=$automatic visualCheck=$visualCheck readOnly=${config.heartVision} " +
                        "like=${config.likeEnabled} save=${config.favoriteEnabled} requireMatch=$requireMatch " +
                        "direct=$direct combo=$combo matchMode=LOCAL " +
                        "fiveSeconds=$fiveSeconds cooldown=$cooldown-$cooldownMax " +
                        "rates=$likePercent,$favoritePercent " +
                        "terms=${terms.size} caps=$likeLimit,$favoriteLimit autoResume=${config.resumeSeconds > 0}",
                )
            }
            return id
        }
    }
}
