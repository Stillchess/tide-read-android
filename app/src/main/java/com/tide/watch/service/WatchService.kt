package com.tide.watch.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.tide.watch.TideApp
import com.tide.watch.data.AuditLogEntity
import com.tide.watch.data.TaskEntity
import com.tide.watch.domain.WatchConfig
import com.tide.watch.domain.measured
import com.tide.watch.engine.CheckPolicy
import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Strategy
import com.tide.watch.engine.Usage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.random.Random

internal data class CheckStatus(
    val connected: Boolean = false,
    val running: Boolean = false,
    val message: String = "服务尚未连接",
)

internal class WatchService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private val dao by lazy { (application as TideApp).storage.repository.dao }
    private val controls by lazy { FloatingControls(this, ::togglePause, ::stopActive) }
    private var beforeToday = 0L
    private var limitSeconds = 0L
    private var ticker: Job? = null

    private fun render(
        message: String,
        done: Boolean = false,
    ) {
        val seconds = actual(message).watchSeconds
        val state = PanelState(message, seconds, beforeToday + seconds, limitSeconds, paused, done)
        panelFlow.value = state
        controls.update(state)
    }

    private var paused = false
    private val reader by lazy { FeedReader(this) }
    private var scrollStart = 0L
    private var scrollCount = 0
    private var acceptedWindow = -1

    private fun trace(fields: String) {
        Log.i("TideCheck", "task=$session attempt=${count + 1} $fields")
    }

    private fun stopActive() {
        finish("手动停止")
    }

    private fun showProgress(message: String) {
        statusFlow.value = CheckStatus(true, true, message)
        render(message)
    }

    private fun togglePause() {
        if (!statusFlow.value.running) return
        paused = !paused
        if (paused && activeSince != 0L) {
            measuredMs += SystemClock.elapsedRealtime() - activeSince
            activeSince = 0L
        }
        showProgress(if (paused) "已暂停" else "继续浏览")
    }

    private var session = 0L
    private var count = 0
    private var measuredMs = 0L
    private var activeSince = 0L

    private fun actual(
        reason: String,
        ended: Long? = null,
    ): TaskEntity {
        val delta = if (activeSince == 0L) 0L else SystemClock.elapsedRealtime() - activeSince
        return TaskEntity(
            id = session,
            started = session,
            state = reason,
            ended = ended,
            demo = false,
            watchSeconds = TimeUnit.MILLISECONDS.toSeconds(measuredMs + delta),
            swipes = count,
        )
    }

    private suspend fun usage(): Usage {
        val midnight = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val lastHour = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(1)
        val previous = dao.recent(minOf(midnight, lastHour)).filter { it.id != session }
        val today = previous.filter { it.started >= midnight }.measured()
        val hourly = previous.filter { it.started >= lastHour }.measured()
        val current = actual("运行中")
        return Usage(
            today.seconds + current.watchSeconds,
            hourly.seconds + current.watchSeconds,
            today.swipes + count,
            current.watchSeconds,
        )
    }

    override fun onServiceConnected() {
        instance = this
        statusFlow.value = CheckStatus(true, false, "服务已连接")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !statusFlow.value.running || paused) return
        val target = event.packageName?.toString() == PageRecognizer.TARGET
        val scrolled = event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED
        if (event.windowId == acceptedWindow && CheckPolicy.scroll(target, scrolled, event.eventTime, scrollStart)) {
            scrollCount++
            Log.i("TideCheck", "task=$session gestureAt=$scrollStart scrollCount=$scrollCount time=${event.eventTime}")
        }
    }

    override fun onInterrupt() {
        finish("系统中断")
    }

    override fun onUnbind(intent: Intent?): Boolean {
        finish("服务断开")
        controls.close()
        instance = null
        statusFlow.value = CheckStatus()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) {
            finish("服务断开")
            instance = null
            statusFlow.value = CheckStatus()
        }
        controls.close()
        scope.cancel()
        super.onDestroy()
    }

    private fun start(config: WatchConfig) {
        if (job?.isActive == true) return
        reader.searchTerm = config.searchTerm
        paused = false
        scrollStart = 0L
        count = 0
        beforeToday = 0L
        activeSince = 0L
        measuredMs = 0L
        limitSeconds = TimeUnit.MINUTES.toSeconds(config.dailyWatchLimitMin.toLong())
        render("等待内容列表")
        val shown = controls.show()
        Log.i("TideCheck", "overlayAttached=$shown")
        if (!shown) {
            statusFlow.value = CheckStatus(true, false, "悬浮窗启动失败，请重新连接服务")
            android.widget.Toast.makeText(this, "悬浮窗启动失败", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        session = System.currentTimeMillis()
        count = 0
        measuredMs = 0L
        activeSince = 0L
        statusFlow.value = CheckStatus(true, true, "等待内容列表")
        job =
            scope.launch {
                runCatching { performCheck(config) }.onFailure {
                    if (statusFlow.value.running) finish("执行异常")
                }
            }
    }

    private suspend fun performCheck(config: WatchConfig) {
        beforeToday = usage().dailySeconds
        ticker =
            scope.launch {
                while (statusFlow.value.running) {
                    render(statusFlow.value.message)
                    delay(MILLIS.toLong())
                }
            }
        val strategy = Strategy(config, Random.Default)
        dao.saveTask(actual("等待内容列表"))
        browseNotes(config, strategy)
    }

    private suspend fun browseNotes(
        config: WatchConfig,
        strategy: Strategy,
    ) {
        val excluded = dao.keywords().filter { it.excluded }.map { it.word }
        val trial = NoteTrial(this, reader, strategy, excluded, config.dedupe, ::trialReady, ::showProgress, ::record)
        val plan = BrowsePlan(continuous = true)
        record(if (config.searchTerm.isEmpty()) "开始连续浏览" else "开始搜索浏览")
        while (statusFlow.value.running) {
            if (!trialReady()) return
            val first = awaitFeed(count == 0 && plan.completed == 0)
            if (first.reason == Reason.PAUSED) continue
            if (first.reason != Reason.READY) {
                finish(first.reason.message)
                return
            }
            val gate = CheckPolicy.gate(strategy.gate(LocalTime.now(), usage()))
            if (gate != Reason.READY) {
                finish(gate.message)
                return
            }
            if (paused) continue
            if (plan.needsSwipe) {
                val result = execute(first)
                if (result == Reason.PAUSED) continue
                if (result != Reason.READY) {
                    finish(result.message)
                    return
                }
                count++
                reader.afterSearchScroll(first.id)
                plan.scrolled()
                dao.saveTask(actual("连续浏览"))
                delay((strategy.interval() * MILLIS).toLong())
                record("列表上滑 $count 次 · 滚动事件 $scrollCount 次")
                scrollStart = 0L
                stopStay()
            } else {
                showProgress("浏览第 ${plan.completed + 1} 篇")
                val result = trial.run(first.id)
                if (!plan.accept(result)) {
                    record(result)
                    finish(result)
                    return
                }
                if (result == "单篇完成 · 已返回") record("已浏览 ${plan.completed} 篇")
                dao.saveTask(actual("已浏览 ${plan.completed} 篇"))
            }
        }
    }

    private suspend fun trialReady(): Boolean {
        while (paused) delay(POLL_MS)
        return statusFlow.value.running
    }

    internal fun beginStay() {
        if (activeSince == 0L && !paused) activeSince = SystemClock.elapsedRealtime()
    }

    internal fun stopStay() {
        if (activeSince != 0L) measuredMs += SystemClock.elapsedRealtime() - activeSince
        activeSince = 0L
    }

    internal suspend fun withinLimits(strategy: Strategy): Boolean {
        val gate = strategy.gate(LocalTime.now(), usage())
        return CheckPolicy.gate(gate) == Reason.READY
    }

    private suspend fun record(message: String) {
        dao.record(AuditLogEntity(System.currentTimeMillis(), session, message, "动作"))
    }

    private fun finish(reason: String) {
        if (!statusFlow.value.running) return
        Log.i("TideTrial", "finish=$reason swipes=$count")
        val result = "$reason · 已上滑 $count 次"
        statusFlow.value = CheckStatus(true, false, result)
        ticker?.cancel()
        render(result, true)
        controls.result()
        job?.cancel()
        val storage = (application as TideApp).storage
        storage.finishActual(actual(reason, System.currentTimeMillis()), result)
    }

    private suspend fun awaitFeed(starting: Boolean): Reading {
        val deadline = SystemClock.elapsedRealtime() + WAIT_MS
        var awaitingLaunch = starting
        var last = Reading(Reason.NO_ROOT)
        do {
            if (paused) {
                while (paused) delay(POLL_MS)
                return Reading(Reason.PAUSED)
            }
            last = reader.read(awaitingLaunch)
            if (last.frame != null || last.reason == Reason.INPUT || last.reason == Reason.TOO_LARGE) {
                awaitingLaunch = false
            }
            val reason = last.reason
            trace("firstAccepted=${reason == Reason.READY} reason=$reason")
            if (reason == Reason.READY || CheckPolicy.terminal(reason)) return last
            showProgress(reason.message)
            delay(POLL_MS)
        } while (SystemClock.elapsedRealtime() < deadline)
        trace("pageTimeout=true reason=${last.reason}")
        return last
    }

    private suspend fun execute(first: Reading): Reason {
        if (paused || !statusFlow.value.running) return Reason.PAUSED
        val second = reader.read(false)
        val valid = second.reason == Reason.READY && second.id == first.id
        trace("secondAccepted=$valid reason=${second.reason}")
        if (!valid) return if (CheckPolicy.terminal(second.reason)) second.reason else Reason.CHANGED
        val bounds = second.bounds
        val path =
            Path().apply {
                moveTo(bounds.exactCenterX(), bounds.top + bounds.height() * START_Y)
                lineTo(bounds.exactCenterX(), bounds.top + bounds.height() * END_Y)
            }
        val gesture =
            GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, SWIPE_MS)).build()
        if (activeSince == 0L) activeSince = SystemClock.elapsedRealtime()
        acceptedWindow = second.id
        scrollCount = 0
        scrollStart = SystemClock.uptimeMillis()
        val outcome = withTimeoutOrNull(TIMEOUT) { dispatch(gesture) } ?: Reason.TIMEOUT
        trace(
            "gestureAt=$scrollStart completed=${outcome == Reason.READY} " +
                "cancelled=${outcome == Reason.CANCELLED} timeout=${outcome == Reason.TIMEOUT}",
        )
        return outcome
    }

    internal suspend fun tapCover(
        area: Rect,
        window: Int,
    ): Boolean {
        if (paused || !statusFlow.value.running) return false
        val frame = reader.read(false)
        if (frame.id != window || frame.reason != Reason.READY || !frame.bounds.contains(area)) return false
        val path = Path().apply { moveTo(area.exactCenterX(), area.top + area.height() / 3f) }
        val tap =
            GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, TAP_MS)).build()
        return withTimeoutOrNull(TIMEOUT) { dispatch(tap) } == Reason.READY
    }

    internal suspend fun scrollComments(bounds: Rect): Boolean {
        if (paused || !statusFlow.value.running) return false
        val path =
            Path().apply {
                moveTo(bounds.exactCenterX(), bounds.top + bounds.height() * COMMENT_FROM)
                lineTo(bounds.exactCenterX(), bounds.top + bounds.height() * COMMENT_TO)
            }
        val stroke = GestureDescription.StrokeDescription(path, 0, COMMENT_MS)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return withTimeoutOrNull(TIMEOUT) { dispatch(gesture) } == Reason.READY
    }

    internal suspend fun turn(area: Rect): Reason {
        if (paused || !statusFlow.value.running || area.isEmpty) return Reason.PAUSED
        val path =
            Path().apply {
                moveTo(area.left + area.width() * PAGE_START, area.exactCenterY())
                lineTo(area.left + area.width() * PAGE_END, area.exactCenterY())
            }
        val gesture =
            GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, PAGE_MS)).build()
        val result = withTimeoutOrNull(TIMEOUT) { dispatch(gesture) } ?: Reason.TIMEOUT
        Log.i("TideTrial", "turnResult=$result")
        return result
    }

    private suspend fun dispatch(gesture: GestureDescription): Reason =
        suspendCancellableCoroutine { continuation ->
            val callback =
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription) {
                        if (continuation.isActive) continuation.resume(Reason.READY)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription) {
                        if (continuation.isActive) continuation.resume(Reason.CANCELLED)
                    }
                }
            val sent = dispatchGesture(gesture, callback, null)
            trace("gestureAt=$scrollStart dispatchAccepted=$sent")
            if (!sent && continuation.isActive) continuation.resume(Reason.REJECTED)
        }

    companion object {
        private const val TAP_MS = 85L
        private const val COMMENT_FROM = 0.76f
        private const val COMMENT_TO = 0.36f
        private const val COMMENT_MS = 480L
        private const val PAGE_START = 0.78f
        private const val PAGE_END = 0.2f
        private const val PAGE_MS = 300L
        private const val WAIT_MS = 12000L
        private const val POLL_MS = 500L
        private const val SWIPE_MS = 450L
        private const val TIMEOUT = 2000L
        private const val MILLIS = 1000
        private const val START_Y = 0.72f
        private const val END_Y = 0.26f
        private var instance: WatchService? = null
        private val statusFlow = MutableStateFlow(CheckStatus())
        val status = statusFlow.asStateFlow()
        private val panelFlow = MutableStateFlow(PanelState())
        val panel = panelFlow.asStateFlow()

        fun begin(config: WatchConfig) {
            instance?.start(config)
        }

        fun stopCheck() {
            instance?.finish("手动停止")
        }
    }
}
