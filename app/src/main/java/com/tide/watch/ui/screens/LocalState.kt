package com.tide.watch.ui.screens

import android.content.Context
import androidx.room.withTransaction
import com.tide.watch.data.LocalRepository
import com.tide.watch.data.configStore
import com.tide.watch.data.openDatabase
import com.tide.watch.domain.WatchConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal class LocalState(context: Context) {
    val store = context.applicationContext.configStore
    val repository = LocalRepository(openDatabase(context))
    private val writes = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    init {
        scope.launch {
            for (write in writes) write()
        }
    }

    fun finishActual(
        task: com.tide.watch.data.TaskEntity,
        reason: String,
    ) {
        writes.trySend {
            runCatching {
                repository.db.withTransaction {
                    repository.dao.saveTask(task)
                    repository.dao.record(
                        com.tide.watch.data.AuditLogEntity(System.currentTimeMillis(), task.id, reason, "动作"),
                    )
                }
            }.onFailure { android.util.Log.e("TIDE", "任务结束记录写入失败") }
        }
    }

    fun enqueue(
        model: DemoModel,
        write: suspend () -> Unit,
    ) {
        writes.trySend {
            runCatching { write() }.onFailure { model.storageError = true }
        }
    }

    suspend fun restore(model: DemoModel) {
        val config = store.data.first()
        val library = model.library
        repository.initialize(library.words, library.excluded, config.logRetentionDays)
        val dao = repository.dao
        dao.closeInterrupted(System.currentTimeMillis())
        val words = dao.keywords()
        model.library =
            WordsUiState(
                words.filterNot {
                    it.excluded
                }.map { it.word },
                words.filter { it.excluded }.map { it.word },
            )
        model.content = ContentUiState(config.track, config.skipLive, config.dedupe)
        model.pace =
            PaceUiState(
                config.pace,
                config.videoStayMinSec.toFloat(),
                config.videoStayMaxSec.toFloat(),
                config.autoPlayPause,
                config.allImages,
                config.fullVideo,
                config.limits,
                config.dailyHours,
                config.hourlyMinutes,
            )
        model.settings = SettingsUiState(config.quiet, config.remoteKill)
        model.errors = ErrorsUiState(config.undo, config.screenshotOnError)
        model.pending = dao.alert()?.pending ?: true
        val last = dao.last()?.state
        model.run = RunUiState.entries.firstOrNull { it.label == last } ?: RunUiState.RUNNING
    }
}

internal fun DemoModel.snapshot() =
    WatchConfig(
        track = content.track,
        pace = pace.mode,
        limits = pace.limits,
        dailyHours = pace.dailyHours,
        hourlyMinutes = pace.hourlyMinutes,
        allImages = pace.allImages,
        fullVideo = pace.fullVideo,
        videoStayMinSec = pace.low.toInt(),
        videoStayMaxSec = pace.high.toInt(),
        skipLive = content.skip, skipAd = content.skip, skipShopCard = content.skip, dedupe = content.unique,
        autoPlayPause = pace.auto, quiet = settings.quiet, remoteKill = settings.remote,
        undo = errors.undo, screenshotOnError = errors.screenshot,
    )
