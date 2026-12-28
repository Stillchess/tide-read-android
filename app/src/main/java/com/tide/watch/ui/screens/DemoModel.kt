package com.tide.watch.ui.screens

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tide.watch.data.AlertEntity
import com.tide.watch.data.AuditLogEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

private const val LOG_CACHE_MS = 15000L

internal data class ContentUiState(val track: String = "家居", val skip: Boolean = true, val unique: Boolean = true)

internal data class WordsUiState(
    val words: List<String> = listOf("家居收纳", "收纳技巧", "衣柜整理", "小户型收纳", "玄关柜", "厨房收纳"),
    val excluded: List<String> = listOf("避雷", "踩坑", "广告", "测评"),
)

internal data class PaceUiState(
    val mode: String = "标准",
    val low: Float = 3f,
    val high: Float = 15f,
    val auto: Boolean = true,
    val allImages: Boolean = true,
    val fullVideo: Boolean = true,
    val limits: Boolean = false,
    val dailyHours: Int = 4,
    val hourlyMinutes: Int = 40,
)

internal enum class RunUiState(val label: String) { RUNNING("运行中"), PAUSED("已暂停"), ENDED("已结束") }

internal class DemoModel : ViewModel() {
    var local: LocalState? = null
    var loaded by mutableStateOf(false)

    suspend fun attach(target: LocalState) {
        if (loaded) return
        runCatching {
            target.restore(this)
            interactionLogs = target.repository.dao.interactionLogs()
            logs =
                target.repository.dao.logs().stateIn(
                    viewModelScope,
                    SharingStarted.WhileSubscribed(stopTimeoutMillis = LOG_CACHE_MS, replayExpirationMillis = 0),
                    emptyList(),
                )
            local = target
            loaded = true
        }.onFailure { storageError = true }
    }

    var storageError by mutableStateOf(false)
    var interactionLogs: Flow<List<AuditLogEntity>> = flowOf(emptyList())
    var logs: Flow<List<AuditLogEntity>> = flowOf(emptyList())

    private fun save() {
        val target = local ?: return
        val value = snapshot()
        target.enqueue(this) { target.store.updateData { value } }
    }

    private var currentcontent by mutableStateOf(ContentUiState())
    var content: ContentUiState
        get() = currentcontent
        set(value) {
            if (value == currentcontent) return
            currentcontent = value
            save()
        }

    private var currentpace by mutableStateOf(PaceUiState())
    var pace: PaceUiState
        get() = currentpace
        set(value) {
            if (value == currentpace) return
            currentpace = value
            save()
        }

    private var currentsettings by mutableStateOf(SettingsUiState())
    var settings: SettingsUiState
        get() = currentsettings
        set(value) {
            if (value == currentsettings) return
            currentsettings = value
            save()
        }

    private var currenterrors by mutableStateOf(ErrorsUiState())
    var errors: ErrorsUiState
        get() = currenterrors
        set(value) {
            if (value == currenterrors) return
            currenterrors = value
            save()
        }

    private var currentlibrary by mutableStateOf(WordsUiState())
    var library: WordsUiState
        get() = currentlibrary
        set(value) {
            updateWords(value, false)
        }

    fun updateWords(
        value: WordsUiState,
        switching: Boolean,
    ) {
        if (value == currentlibrary) return
        currentlibrary = value
        local?.let {
                target ->
            target.enqueue(this) { target.repository.words(value.words, value.excluded, switching) }
        }
    }

    private var currentrun by mutableStateOf(RunUiState.RUNNING)
    var run: RunUiState
        get() = currentrun
        set(value) {
            if (value == currentrun) return
            currentrun = value
            local?.let {
                    target ->
                target.enqueue(this) { target.repository.transition(value.label, value == RunUiState.ENDED) }
            }
        }

    private var currentpending by mutableStateOf(true)
    var pending: Boolean
        get() = currentpending
        set(value) {
            if (value == currentpending) return
            currentpending = value
            local?.let {
                    target ->
                target.enqueue(this) {
                    target.repository.dao.saveAlert(
                        AlertEntity("version-demo", System.currentTimeMillis(), "版本更新示例", value),
                    )
                }
            }
        }

    fun toggle() {
        run = if (run == RunUiState.RUNNING) RunUiState.PAUSED else RunUiState.RUNNING
    }
}
