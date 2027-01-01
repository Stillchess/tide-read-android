package com.tide.watch.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.Activity
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import com.tide.watch.TideApp
import com.tide.watch.data.AuditLogEntity
import com.tide.watch.data.TaskEntity
import com.tide.watch.domain.WatchConfig
import com.tide.watch.domain.measured
import com.tide.watch.engine.CheckPolicy
import com.tide.watch.engine.DetailKind
import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Screen
import com.tide.watch.engine.Strategy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.lang.ref.WeakReference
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
    private val profileObserver = ProfileObserver(this, scope)
    private var job: Job? = null
    private val dao by lazy { (application as TideApp).storage.repository.dao }
    private val controls by lazy {
        FloatingControls(this, ::requestToggle, ::stopActive, ::outsideTouch, ::returnHome, ::confirmLike)
    }
    private var likes: LikeAssist? = null
    private var vision: HeartVision? = null
    private var visionCheck: Job? = null

    private fun inspectHeart(
        assist: LikeAssist,
        kind: DetailKind,
    ) {
        val scanner = vision ?: return
        val target = assist.target ?: return
        visionCheck =
            scope.launch {
                val heart = scanner.read(target)
                if (heart == Heart.UNKNOWN || target !== assist.target || likes !== assist) return@launch
                if (paused || rescan || controls.touching || !statusFlow.value.running) return@launch
                try {
                    readNodes { assist.applyVision(target, heart, reader.read(false), kind) }
                } catch (_: ReadInterrupted) {
                    assist.clear()
                }
                updateLike()
            }
    }

    private var likeCount = 0

    private fun updateLike() {
        val state = panelFlow.value.copy(like = prompt ?: likes?.offer, likes = likeCount, saves = saveCount)
        panelFlow.value = state
        controls.update(state)
    }

    private fun clearLike() {
        visionCheck?.cancel()
        vision?.reset()
        pending?.complete(false)
        pending = null
        prompt = null
        likes?.clear()
        updateLike()
    }

    internal suspend fun mediaStay(
        duration: Long,
        kind: DetailKind,
        frame: Reading?,
    ): Boolean {
        val assist = likes ?: return readingTimer.awaitStay(duration)
        val revision = controlRevision
        try {
            if (frame != null) {
                try {
                    readNodes { assist.observe(frame, kind) }
                } catch (_: ReadInterrupted) {
                    assist.clear()
                }
            }
            updateLike()
            inspectHeart(assist, kind)
            if (!readingTimer.awaitStay(duration)) return false
            return revision == controlRevision && trialReady()
        } finally {
            if (likes === assist) visionCheck?.cancel()
            assist.clear()
            if (likes === assist) updateLike()
        }
    }

    private var pending: CompletableDeferred<Boolean>? = null
    private var prompt: LikeOffer? = null
    private var saveCount = 0
    internal val interactionTaskId get() = session
    internal var exitBusy = false
    internal var exitInteractions: ExitInteractions? = null
        private set

    internal fun interactionReady(revision: Long): Boolean =
        statusFlow.value.running && !paused && !rescan && !controls.touching && revision == controlRevision

    internal fun interactionConfirmed(action: ActionType) {
        if (action == ActionType.LIKE) likeCount++ else saveCount++
        updateLike()
    }

    internal suspend fun requestInteraction(offer: LikeOffer): Boolean {
        val answer = CompletableDeferred<Boolean>()
        pending = answer
        prompt = offer
        val collapsed = controls.collapsed
        controls.expand()
        showProgress("阅读完成 · 可确认${offer.action.title}")
        return try {
            withTimeoutOrNull(CONFIRM_MS) { answer.await() } == true
        } finally {
            if (pending === answer) {
                prompt = null
                pending = null
                if (collapsed && !paused && !controls.touching) controls.collapse()
                updateLike()
            }
        }
    }

    private fun confirmLike() {
        if (paused || rescan || !statusFlow.value.running) return
        if (prompt != null) {
            pending?.complete(true)
            return
        }
        if (likes?.offer?.status?.manual == true) {
            togglePause()
            controls.collapse()
            showProgress("已暂停 · 手动操作后点继续")
            trace("like=manualHandoff")
        }
    }

    private var dailyHours = 0
    private var beforeToday = 0L
    private var ticker: Job? = null
    private var usage: ViewingUsage? = null

    private fun render(
        message: String,
        done: Boolean = false,
    ) {
        val seconds = actual(message).watchSeconds
        val state =
            PanelState(
                message, seconds, beforeToday + seconds, paused, done, dailyHours,
                prompt ?: likes?.offer, likeCount, saveCount,
            )
        wordFlow.value = if (done) "" else reader.searchTerm
        panelFlow.value = state
        controls.update(state)
    }

    private var takeover = Takeover(0)
    private var rescan = false
    private var paused = false
    private val keyboardRecovery = KeyboardRecovery()
    private var keyboardPause = false

    internal fun keyboardVisible() = readNodes { windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD } }

    internal fun backFromPage(): Boolean =
        statusFlow.value.running && !paused && !rescan && !controls.touching &&
            !keyboardVisible() && performGlobalAction(GLOBAL_ACTION_BACK)

    private fun resetKeyboard() {
        keyboardPause = false
        keyboardRecovery.reset()
    }

    private fun startKeyboardPause() {
        if (!paused) togglePause()
        if (!takeover.active) takeover.keyboard(SystemClock.uptimeMillis())
        keyboardPause = true
        showProgress("键盘已弹出 · 等待确认")
    }

    internal fun commentInput(id: Int) = activeDetail.knownDetail(keyboardRecovery.origin(id))

    private fun safeEditor(frame: Reading): Boolean {
        val origin = keyboardRecovery.origin(frame.id)
        val known = activeDetail.knownDetail(if (origin >= 0) origin else frame.id)
        return KeyboardRecovery.allowed(frame.frame, frame.editor, known, origin >= 0)
    }

    private fun handleKeyboard(frame: Reading) {
        if (frame.keyboard && frame.reason == Reason.INPUT && activeDetail.knownDetail(noteActivityWindow)) {
            val found =
                keyboardRecovery.identify(
                    frame.id,
                    noteActivityWindow,
                    frame.frame,
                    frame.editor,
                    frame.commentWidget,
                )
            if (found) trace("commentSource=controls id=${frame.id} note=$noteActivityWindow")
        }
        val returned = activeDetail.knownDetail(frame.id) && keyboardRecovery.origin(frame.id) < 0
        val step =
            keyboardRecovery.observe(
                SystemClock.uptimeMillis(),
                frame.id,
                frame.keyboard,
                safeEditor(frame),
                frame.reason,
                returned,
            )
        trace(
            "keyboard=$step editor=${frame.editor} ime=${frame.keyboard} origin=${keyboardRecovery.origin(frame.id)}" +
                " id=${frame.id} reason=${frame.reason} widget=${frame.commentWidget} returned=$returned",
        )
        when (step) {
            KeyboardStep.WAIT -> showProgress("等待评论框收起")
            KeyboardStep.RESCAN -> togglePause()
            KeyboardStep.MANUAL -> protectInput()
            KeyboardStep.HIDE, KeyboardStep.CLOSE_EDITOR -> {
                if (controls.touching || !paused || !keyboardPause) return
                val latest = reader.read(false)
                if (latest.keyboard != frame.keyboard || keyboardVisible() != frame.keyboard) return
                if (latest.id != frame.id || latest.reason != Reason.INPUT || !safeEditor(latest) ||
                    (step == KeyboardStep.CLOSE_EDITOR && keyboardRecovery.origin(latest.id) < 0)
                ) {
                    protectInput()
                    return
                }
                if (performGlobalAction(GLOBAL_ACTION_BACK)) {
                    showProgress("正在复核笔记页面")
                } else {
                    protectInput()
                }
            }
        }
    }

    private fun protectInput() {
        resetKeyboard()
        takeover.clear()
        showProgress("已暂停 · 请确认输入内容后点继续")
    }

    private fun outsideTouch(at: Long) {
        if (!statusFlow.value.running) return
        if (keyboardPause) {
            takeover.activity(at)
            return
        }
        if (paused && !takeover.active) return
        val accepted = takeover.outside(at, interacting = exitBusy)
        if (exitBusy) trace("interactionOutside=$accepted active=${takeover.active}")
        trace("outsideAccepted=$accepted timed=${takeover.timed}")
        if (accepted) enterTakeover()
    }

    private fun enterTakeover() {
        if (!paused) {
            controlRevision++
            stopStay()
            paused = true
            rescan = true
            controls.expand()
            showProgress(if (takeover.timed) "人工接管 · 等待自动恢复" else "人工接管中 · 点继续恢复")
            Log.i("TideTrial", "takeover=true")
            val task = session
            scope.launch {
                runCatching { dao.record(AuditLogEntity(System.currentTimeMillis(), task, "人工接管", "动作")) }
            }
        }
    }

    private val reader by lazy { FeedReader(this) }
    private var scrollStart = 0L
    private var scrollCount = 0
    private var acceptedWindow = -1

    private fun trace(fields: String) {
        Log.i("TideCheck", "task=$session attempt=${count + 1} $fields")
    }

    private val resumeSignal = Channel<Unit>(Channel.CONFLATED)
    private var requestedAt = 0L
    private var confirmedAt = 0L
    private var initialScans = 0L
    private var initialScanMs = 0L

    internal fun resumed(kind: String) {
        if (requestedAt == 0L || paused || rescan) return
        val now = SystemClock.elapsedRealtime()
        Log.i(
            "TidePerf",
            "resume=$kind totalMs=${now - requestedAt} afterConfirmMs=${now - confirmedAt} " +
                "scans=${reader.scans - initialScans} scanMs=${reader.scanMs - initialScanMs}",
        )
        requestedAt = 0L
    }

    private var homeRequest: Job? = null
    private var returnRequest: Job? = null

    private fun requestToggle() {
        if (!statusFlow.value.running || returnRequest?.isActive == true || homeRequest?.isActive == true) return
        resetKeyboard()
        val activity = homeActivity?.get()
        if (!paused || activity == null) {
            togglePause()
            return
        }
        takeover.clear()
        val revision = ++controlRevision
        val task = session
        val launch = activity.packageManager.getLaunchIntentForPackage(PageRecognizer.TARGET)
        if (launch == null || activity.isFinishing || activity.isDestroyed) {
            showProgress("无法打开小红书 · 请检查应用后重试")
            return
        }
        requestedAt = SystemClock.elapsedRealtime()
        showProgress("正在返回小红书")
        try {
            activity.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (error: android.content.ActivityNotFoundException) {
            returnFailed(error.javaClass.simpleName)
            return
        } catch (error: SecurityException) {
            returnFailed(error.javaClass.simpleName)
            return
        }
        trace("returnTarget=requested")
        returnRequest = scope.launch { awaitTarget(task, revision) }
    }

    private suspend fun awaitTarget(
        task: Long,
        revision: Long,
    ) {
        val probe = ForegroundReturn(SystemClock.elapsedRealtime())
        while (statusFlow.value.running && paused && task == session && revision == controlRevision) {
            delay(RETURN_POLL)
            if (task != session || revision != controlRevision || !paused || !statusFlow.value.running) return
            val current =
                try {
                    reader.read(false)
                } catch (_: ReadInterrupted) {
                    Reading(Reason.NO_ROOT)
                }
            val step = probe.observe(SystemClock.elapsedRealtime(), current.id, current.reason, current.frame)
            when (step) {
                ReturnStep.WAIT -> Unit
                ReturnStep.RESCAN -> {
                    if (controls.touching) {
                        returnFailed("touch")
                        return
                    }
                    trace("returnTarget=confirmed window=${current.id}")
                    togglePause(requestedAt)
                    return
                }
                ReturnStep.BLOCKED -> {
                    trace("returnTarget=blocked reason=${current.reason}")
                    showProgress("已暂停 · 请确认小红书页面后继续")
                    return
                }
                ReturnStep.TIMEOUT -> {
                    returnFailed("timeout")
                    return
                }
            }
        }
    }

    private fun returnFailed(cause: String) {
        trace("returnTarget=failed cause=$cause")
        showProgress("仍在暂停 · 请打开小红书后点继续")
    }

    private fun returnHome() {
        returnRequest?.cancel()
        if (homeRequest?.isActive == true) return
        val running = statusFlow.value.running
        trace("returnHome running=$running paused=$paused")
        if (running) {
            takeover.clear()
            resetKeyboard()
            if (!paused) togglePause()
            waitForUser("已暂停 · 返回应用")
        }
        val intent =
            Intent(this, com.tide.watch.MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
        homeRequest =
            scope.launch {
                delay(TIMEOUT)
                trace("returnHomeTimeout=true")
                homeFallback()
            }
        runCatching { startActivity(intent) }.onFailure {
            homeRequest?.cancel()
            trace("returnHomeFailed=${it.javaClass.simpleName}")
            homeFallback()
        }
    }

    private fun homeFallback() {
        android.widget.Toast.makeText(this, "请从桌面打开潮汐", android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun confirmHome() {
        if (homeRequest?.isActive != true) return
        homeRequest?.cancel()
        trace("returnHomeConfirmed=true")
        if (statusFlow.value.running) controls.collapse() else controls.close()
    }

    private fun stopActive() {
        finish("手动停止", manual = true)
    }

    private fun showProgress(message: String) {
        statusFlow.value = CheckStatus(true, true, message)
        render(message)
    }

    internal val readingTimer = ReadingTimer()
    internal var controlRevision: Long
        get() = readingTimer.revision
        private set(value) {
            clearLike()
            readingTimer.revision = value
        }

    private fun togglePause(started: Long = 0L) {
        if (!statusFlow.value.running) return
        resetKeyboard()
        controlRevision++
        takeover.clear()
        rescan = true
        paused = !paused
        if (!paused) {
            confirmedAt = SystemClock.elapsedRealtime()
            requestedAt = started.takeIf { it > 0L } ?: confirmedAt
            initialScans = reader.scans
            initialScanMs = reader.scanMs
        }
        trace("paused=$paused rescan=$rescan")
        if (paused && activeSince != 0L) {
            measuredMs += SystemClock.elapsedRealtime() - activeSince
            activeSince = 0L
        }
        showProgress(if (paused) "已暂停" else "继续浏览")
        if (!paused) resumeSignal.trySend(Unit)
    }

    private var session = 0L
    private var count = 0
    private var measuredMs = 0L
    private var activeSince = 0L

    internal fun watchedMs() = measuredMs + if (activeSince == 0L) 0L else SystemClock.elapsedRealtime() - activeSince

    private fun actual(
        reason: String,
        ended: Long? = null,
    ): TaskEntity {
        return TaskEntity(
            id = session,
            started = session,
            state = reason,
            ended = ended,
            demo = false,
            watchSeconds = TimeUnit.MILLISECONDS.toSeconds(watchedMs()),
            swipes = count,
        )
    }

    private suspend fun previousWatchSeconds(): Long {
        val midnight = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return dao.recent(midnight).filter { it.id != session }.measured().seconds
    }

    override fun onServiceConnected() {
        instance = this
        profileObserver.schedule()
        statusFlow.value = CheckStatus(true, false, "服务已连接")
    }

    private var commerceWindow = -1
    private var commerce = ResumeRoute.NONE
    internal var noteActivityWindow = -1
        private set

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val name = event.className?.toString().orEmpty()
            if ("Activity" in name) {
                commerce =
                    if (event.packageName?.toString() == PageRecognizer.TARGET) {
                        ResumeRoute.activity(name)
                    } else {
                        ResumeRoute.NONE
                    }
                commerceWindow = if (commerce == ResumeRoute.NONE) -1 else event.windowId
                if (commerceWindow >= 0) trace("commerce=$commerce window=$commerceWindow")
            }
            if (name.endsWith("Activity") || name.endsWith("ActivityV2")) {
                val note = name == "com.xingin.matrix.notedetail.NoteDetailActivity"
                val targetApp = event.packageName?.toString() == PageRecognizer.TARGET
                val comment = targetApp && name == "com.xingin.comment.input.ui.NoteCommentActivity"
                val previous = noteActivityWindow.takeIf { activeDetail.knownDetail(it) } ?: -1
                keyboardRecovery.activity(event.windowId, comment, previous)
                if (comment) trace("commentSource=activity id=${event.windowId} note=$previous")
                noteActivityWindow = if (note && targetApp) event.windowId else -1
                trace("noteActivityWindow=$noteActivityWindow")
            }
        }
        if (event == null) return
        if (!statusFlow.value.running || paused) profileObserver.observe(event)
        if (!statusFlow.value.running) return
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) {
            if (event.packageName?.toString() == PageRecognizer.TARGET && takeover.active) {
                takeover.activity(event.eventTime)
            }
            return
        }
        if (event.eventType == AccessibilityEvent.TYPE_TOUCH_INTERACTION_END) {
            takeover.up(event.eventTime)
        }
        if (event.eventType == AccessibilityEvent.TYPE_TOUCH_INTERACTION_START &&
            (!paused || takeover.active) && !controls.touching && takeover.down(event.eventTime)
        ) {
            enterTakeover()
        }
        if (paused) return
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

    internal var activeDetail = ResumeProbe()
        private set
    private var previousDetail: ResumeProbe? = null

    private fun start(config: WatchConfig) {
        if (job?.isActive == true) return
        homeRequest?.cancel()
        vision = if (config.likeEnabled && config.heartVision) HeartVision(this) else null
        likes = if (vision != null) LikeAssist(readOnly = true) else null
        saveCount = 0
        exitBusy = false
        val runId = ExitInteractions.start(config)
        exitInteractions =
            if (config.interactions.unlocked && (config.likeEnabled || config.favoriteEnabled)) {
                ExitInteractions(this, reader, config, dao::record, runId)
            } else {
                null
            }
        likeCount = 0
        previousDetail = activeDetail
        activeDetail = ResumeProbe()
        rescan = false
        requestedAt = 0L
        resetKeyboard()
        keyboardRecovery.activity(-1, false, -1)
        takeover = Takeover(config.resumeSeconds)
        takeover.start(SystemClock.uptimeMillis())
        reader.searchTerm = config.searchTerm
        paused = false
        scrollStart = 0L
        count = 0
        dailyHours = if (config.limits) config.dailyHours else 0
        beforeToday = 0L
        activeSince = 0L
        measuredMs = 0L
        render("等待内容列表")
        val shown = controls.show()
        Log.i("TideCheck", "overlayAttached=$shown")
        if (!shown) {
            statusFlow.value = CheckStatus(true, false, "悬浮窗启动失败，请重新连接服务")
            wordFlow.value = ""
            android.widget.Toast.makeText(this, "悬浮窗启动失败", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        session = System.currentTimeMillis()
        trace(
            "version=${packageManager.getPackageInfo(
                packageName,
                0,
            ).versionName} search=${config.searchTerm.isNotBlank()}",
        )
        count = 0
        measuredMs = 0L
        activeSince = 0L
        statusFlow.value = CheckStatus(true, true, "等待内容列表")
        job =
            scope.launch {
                runCatching { performCheck(config) }.onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    if (statusFlow.value.running) {
                        Log.e("TideTrial", "task=$session failure=${it.javaClass.simpleName}", it)
                        finish("执行异常")
                    }
                }
            }
    }

    private suspend fun performCheck(config: WatchConfig) {
        beforeToday = previousWatchSeconds()
        val meter = ViewingUsage(getSharedPreferences("viewing_usage", MODE_PRIVATE))
        usage = meter
        meter.sample(0L)
        meter.limit(config)?.let {
            finish(it)
            return
        }
        ticker =
            scope.launch {
                while (statusFlow.value.running) {
                    meter.sample(watchedMs())
                    meter.limit(config)?.let {
                        finish(it)
                        return@launch
                    }
                    try {
                        checkResume()
                    } catch (failure: ReadInterrupted) {
                        resetKeyboard()
                        trace("resumeRead=${failure.causeCode}")
                        takeover.clear()
                        showProgress("页面读取中断 · 点继续重试")
                    }
                    if (!statusFlow.value.running) return@launch
                    render(statusFlow.value.message)
                    delay(MILLIS.toLong())
                }
            }
        val strategy = Strategy(config, Random.Default)
        dao.saveTask(actual("等待内容列表"))
        val task = session
        val checkpoint =
            scope.launch {
                var saved = 0L
                while (statusFlow.value.running && session == task) {
                    delay(CHECKPOINT_MS)
                    if (!statusFlow.value.running || session != task) break
                    val seconds = TimeUnit.MILLISECONDS.toSeconds(watchedMs())
                    if (seconds > saved) {
                        try {
                            dao.checkpoint(task, seconds)
                            saved = seconds
                        } catch (failure: android.database.sqlite.SQLiteException) {
                            trace("checkpointFailure=${failure.javaClass.simpleName}")
                        }
                    }
                }
            }
        try {
            browseNotes(config, strategy)
        } finally {
            checkpoint.cancel()
        }
    }

    private fun checkResume() {
        if (controls.touching) return
        if (!paused && !rescan && keyboardVisible()) {
            val current = reader.read(false)
            if (current.keyboard && current.reason == Reason.INPUT) {
                startKeyboardPause()
            }
        }
        if (!paused || !takeover.active) return
        val remaining = takeover.remaining(SystemClock.uptimeMillis())
        if (remaining == null) {
            if (!takeover.timed && keyboardPause) protectInput()
            return
        }
        if (remaining > 0) {
            showProgress("人工接管 · ${remaining}秒")
            return
        }
        val frame = reader.read(false)
        if (frame.reason == Reason.VERIFY || frame.reason == Reason.LOCKED) {
            finish(frame.reason.message)
            return
        }
        if (keyboardPause || (
                frame.reason == Reason.INPUT &&
                    (frame.keyboard || keyboardRecovery.origin(frame.id) >= 0)
            )
        ) {
            if (!keyboardPause) startKeyboardPause()
            handleKeyboard(frame)
            return
        }
        val screen = frame.frame?.let { PageRecognizer.recognize(it).screen }
        val album = frame.frame?.labels?.let { com.tide.watch.engine.TrialPolicy.explicitIndex(it) }
        if (frame.reason == Reason.READY || resumeRoute(frame) != ResumeRoute.NONE ||
            (frame.reason == Reason.UNKNOWN && screen == Screen.UNKNOWN && album != null) ||
            (frame.reason == Reason.WAIT && screen in setOf(Screen.IMAGE, Screen.VIDEO))
        ) {
            togglePause()
        } else {
            trace("resumeRecheck=${frame.reason}")
            if (frame.reason == Reason.UNKNOWN || frame.reason == Reason.WAIT) {
                togglePause()
            } else {
                if (frame.reason == Reason.NO_ROOT || frame.reason == Reason.SYSTEM) {
                    showProgress("等待小红书页面恢复")
                    return
                }
                takeover.clear()
                showProgress("请确认页面后点继续")
            }
        }
    }

    private fun resumeRoute(frame: Reading): ResumeRoute {
        val snapshot = frame.frame ?: return ResumeRoute.NONE
        val known = if (frame.id >= 0 && frame.id == commerceWindow) commerce else ResumeRoute.NONE
        return ResumeRoute.choose(snapshot, frame.reason, reader.searchTerm.isNotBlank(), known)
    }

    private suspend fun redirect(
        frame: Reading,
        trial: NoteTrial,
    ): Boolean {
        val revision = controlRevision
        val route = resumeRoute(frame)
        if (route == ResumeRoute.NONE || frame.id < 0) return false
        delay(POLL_MS)
        if (!trialReady()) return false
        val latest = reader.read(false)
        if (latest.id != frame.id || resumeRoute(latest) != route || revision != controlRevision) return false
        val sent =
            when (route) {
                ResumeRoute.GOODS, ResumeRoute.AUDIENCE -> {
                    if (controls.touching || paused || rescan || !statusFlow.value.running) return false
                    if (windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }) return false
                    performGlobalAction(GLOBAL_ACTION_BACK)
                }
                ResumeRoute.NOTICE -> backFromPage()
                ResumeRoute.AUTHOR -> backFromPage()
                ResumeRoute.HOME -> openSearch(reader.searchTerm)
                ResumeRoute.NONE -> false
            }
        trace("resumeRoute=$route sent=$sent")
        if (sent) {
            val message =
                when (route) {
                    ResumeRoute.NOTICE -> "关闭更新提示 · 重新识别"
                    ResumeRoute.GOODS -> "退出商品详情 · 核实返回页面"
                    ResumeRoute.AUDIENCE -> "退出直播间 · 恢复浏览"
                    ResumeRoute.AUTHOR -> "从作者主页返回"
                    else -> "恢复原关键词搜索"
                }
            showProgress(message)
            awaitRedirect(frame, route, revision, trial)
        }
        return sent
    }

    private suspend fun awaitRedirect(
        original: Reading,
        route: ResumeRoute,
        revision: Long,
        trial: NoteTrial,
    ) {
        val probe = RedirectProbe()
        val deadline = SystemClock.elapsedRealtime() + REDIRECT_POLLS * POLL_MS
        var polls = 0
        while (SystemClock.elapsedRealtime() < deadline) {
            delay(if (polls++ < FAST_POLLS) RETURN_POLL else POLL_MS)
            if (paused || rescan || controls.touching) return
            if (revision != controlRevision || !statusFlow.value.running) return
            val next = reader.read(false)
            if (CheckPolicy.terminal(next.reason) || next.reason == Reason.INPUT) return
            val destination = resumeRoute(next)
            val liveBehindGoods = route == ResumeRoute.GOODS && destination == ResumeRoute.AUDIENCE
            val authorVisible = route == ResumeRoute.NOTICE && destination == ResumeRoute.AUTHOR
            val prior = route == ResumeRoute.AUTHOR && destination == ResumeRoute.NONE && trial.matchesPrior(next)
            val moved = next.id != original.id || next.reason == Reason.READY || authorVisible || prior
            val changed = destination != route && moved
            val ready =
                next.reason == Reason.READY || destination == ResumeRoute.HOME || liveBehindGoods ||
                    (route == ResumeRoute.AUTHOR && next.id == noteActivityWindow)
            if (probe.confirm(next.id, changed && (ready || authorVisible || prior))) {
                trace("redirectConfirmed=$route window=${next.id}")
                return
            }
        }
        trace("redirectTimeout=$route")
    }

    private fun openSearch(term: String): Boolean {
        val uri =
            android.net.Uri.parse("xhsdiscover://search/result").buildUpon()
                .appendQueryParameter("keyword", term).build()
        return runCatching {
            startActivity(
                Intent(Intent.ACTION_VIEW, uri).setPackage(PageRecognizer.TARGET)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            reader.searchTerm = term
        }.isSuccess
    }

    private suspend fun browseNotes(
        config: WatchConfig,
        strategy: Strategy,
    ) {
        val excluded = dao.keywords().filter { it.excluded }.map { it.word }
        Log.i("TideVideo", "run=$session")
        val guard = BrowseGuard()
        val watchdog = ReadingWatchdog(READ_TIMEOUT + strategy.commentMs, SystemClock::elapsedRealtime)
        val report: (String) -> Unit = { message ->
            watchdog.pulse()
            if (!paused && !rescan) showProgress(message)
        }
        val trial = NoteTrial(this, reader, strategy, excluded, config.dedupe, ::trialReady, report, ::record)
        val plan = BrowsePlan(continuous = true)
        val cycle = SearchCycle(config.rotationTerms, config.searchTerm, config.rotateEvery)
        var retriedSearch = false
        val redirects = mutableSetOf<ResumeRoute>()
        record(if (config.searchTerm.isEmpty()) "开始连续浏览" else "开始搜索浏览")
        while (statusFlow.value.running) {
            while (paused) resumeSignal.receive()
            if (controls.touching) {
                delay(RETURN_POLL)
                continue
            }
            guard.sync(controlRevision)
            val revision = controlRevision
            try {
                val recovering = rescan
                rescan = false
                val starting = count == 0 && plan.completed == 0
                val first = if (recovering) resumeReading(trial) else awaitFeed(starting, strategy)
                if (recovering) {
                    plan.scrolled()
                    record("恢复 · 重新识别当前页")
                }
                if (first.reason == Reason.PAUSED || paused || rescan) continue
                val route = if (recovering || first.id == commerceWindow) resumeRoute(first) else ResumeRoute.NONE
                if (route != ResumeRoute.NONE) {
                    val allowed = serviceMayResume(strategy)
                    if (paused || rescan) continue
                    if (allowed && redirects.add(route) && redirect(first, trial)) {
                        rescan = true
                        continue
                    }
                    if (paused || rescan) continue
                    redirects.clear()
                    waitForUser("未能恢复原页面 · 点继续重试")
                    continue
                }
                redirects.clear()
                val page = Recovery.decide(first.reason, recovering && trial.isDetail(first))
                when (page) {
                    Recovery.STOP -> {
                        finish(first.reason.message)
                        return
                    }
                    Recovery.WAIT -> {
                        if (recovering && !retriedSearch && trial.reopenSearch(first, ::openSearch)) {
                            retriedSearch = true
                            plan.scrolled()
                            showProgress("恢复搜索列表")
                            delay(MILLIS.toLong())
                            continue
                        }
                        if (recovering && trial.recoverKnownPage(resuming = true)) {
                            rescan = true
                            continue
                        }
                        if (paused || rescan) continue
                        if (first.reason == Reason.NO_ROOT) {
                            if (retryRead(guard, "noRoot", revision)) rescan = true
                            continue
                        }
                        val screen = first.frame?.let { PageRecognizer.recognize(it).screen }
                        trace("unresolved=$screen/${first.reason} id=${first.id} note=$noteActivityWindow")
                        waitForUser(recoveryHint(first))
                        continue
                    }
                    else -> Unit
                }
                if (page == Recovery.LIST) {
                    previousDetail = null
                    trial.listReady()
                    if (recovering) resumed("LIST")
                }
                val resumeNote = page == Recovery.DETAIL
                val gate = CheckPolicy.gate(strategy.gate(LocalTime.now()))
                if (gate == Reason.QUIET) {
                    rescan = true
                    stopStay()
                    showProgress("夜间静默中")
                    delay(QUIET_POLL)
                    continue
                }
                if (gate != Reason.READY) {
                    finish(gate.message)
                    return
                }
                if (paused || rescan) continue
                if (!resumeNote && trialReady() && trial.alignSearch(first)) {
                    record("切换搜索分类")
                    delay(MILLIS.toLong())
                    continue
                }
                if (plan.needsSwipe) {
                    val result = execute(first)
                    if (paused || rescan) continue
                    if (result == Reason.CANCELLED) {
                        waitForUser("手势中断 · 点继续")
                        continue
                    }
                    if (result == Reason.PAUSED) continue
                    if (result != Reason.READY) {
                        if (result == Reason.CHANGED || result == Reason.REJECTED) {
                            if (retryRead(guard, result.name, revision)) rescan = true
                            continue
                        }
                        if (result == Reason.VERIFY || result == Reason.LOCKED) {
                            finish(result.message)
                            return
                        }
                        waitForUser("列表变化 · 点继续")
                        continue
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
                    val termAtStart = reader.searchTerm
                    val initialMs = measuredMs
                    val result =
                        watchdog.monitor({ paused || rescan || controls.touching }) {
                            if (resumeNote) trial.resumeDetail(first) else trial.run(first)
                        }
                    trace("result=$result paused=$paused rescan=$rescan completed=${plan.completed}")
                    if (paused || rescan) continue
                    if (!plan.accept(result)) {
                        record(result)
                        if (!retryRead(guard, "note", revision)) continue
                        if (trial.recoverKnownPage()) {
                            rescan = true
                            continue
                        }
                        val current = reader.read(false)
                        if (current.reason == Reason.VERIFY || current.reason == Reason.LOCKED) {
                            finish(current.reason.message)
                            return
                        }
                        val reason = CheckPolicy.gate(strategy.gate(LocalTime.now()))
                        if (paused || rescan) continue
                        if (reason == Reason.QUIET) {
                            rescan = true
                            stopStay()
                            showProgress("夜间静默中")
                            delay(QUIET_POLL)
                            continue
                        }
                        if (reason != Reason.READY) {
                            finish(reason.message)
                            return
                        }
                        if (current.reason == Reason.READY) {
                            trial.deferCurrent()
                            plan.scrolled()
                            record("恢复 · 已回到列表")
                            delay(POLL_MS)
                            continue
                        }
                        if (!retriedSearch && result == "已停留，返回待确认" &&
                            trial.reopenSearch(current, ::openSearch)
                        ) {
                            retriedSearch = true
                            plan.scrolled()
                            record("返回到旧详情 · 重新打开原关键词")
                            showProgress("恢复搜索列表")
                            delay(MILLIS.toLong())
                            continue
                        }
                        if (paused || rescan) continue
                        val prompt = if (result == "已停留，返回待确认") "请回搜索或推荐列表后点继续" else "页面变化 · 点继续"
                        val recovery = resumeRoute(current)
                        trace("interruptedRoute=$recovery window=${current.id} reason=${current.reason}")
                        if (recovery != ResumeRoute.NONE && !paused && !rescan) {
                            if (recovery == ResumeRoute.GOODS || recovery == ResumeRoute.AUDIENCE) trial.deferCurrent()
                            rescan = true
                            continue
                        }
                        waitForUser(recoveryHint(current, prompt))
                        continue
                    }
                    if (result == "单篇完成 · 已返回" || result == "已跳过并返回") {
                        retriedSearch = false
                        guard.reset()
                    } else if (guard.listStuck(first.id, first.frame?.labels.hashCode())) {
                        trace("listStuck=true")
                        waitForUser("列表多次未变化 · 请检查后继续")
                        continue
                    }
                    if (result == "单篇完成 · 已返回") {
                        if (termAtStart.isNotBlank()) {
                            dao.completeWord(
                                termAtStart,
                                (measuredMs - initialMs).coerceAtLeast(0L) / MILLIS.toDouble(),
                                if (trial.completedType == "完成视频") 1.0 else 0.0,
                            )
                        }
                        record("已浏览 ${plan.completed} 篇")
                        record(trial.completedType)
                    }
                    val next = cycle.next(result)
                    if (next != null && serviceMayResume(strategy) && trialReady() &&
                        reader.read(false).reason == Reason.READY
                    ) {
                        if (!openSearch(next)) {
                            finish("切换搜索词失败")
                            return
                        }
                        plan.scrolled()
                        record("已请求切换搜索词")
                        showProgress("切换搜索词")
                        delay(MILLIS.toLong())
                    }
                    dao.saveTask(actual("已浏览 ${plan.completed} 篇"))
                }
            } catch (failure: ReadInterrupted) {
                stopStay()
                scrollStart = 0L
                if (!retryRead(guard, failure.causeCode, revision)) continue
                trial.deferCurrent()
                rescan = true
            }
        }
    }

    private suspend fun retryRead(
        guard: BrowseGuard,
        cause: String,
        revision: Long,
    ): Boolean {
        stopStay()
        if (revision != controlRevision || !trialReady()) return false
        val wait = guard.retryDelay()
        trace("recoveryCause=$cause retryMs=$wait")
        if (wait == null) {
            record("连续恢复失败 · 已暂停")
            if (revision == controlRevision && trialReady()) waitForUser("连续恢复失败 · 请检查页面后继续")
            return false
        }
        showProgress("重新确认当前页面")
        delay(wait)
        return revision == controlRevision && trialReady()
    }

    internal fun serviceMayResume(strategy: Strategy): Boolean =
        CheckPolicy.gate(strategy.gate(LocalTime.now())) == Reason.READY

    private fun recoveryHint(
        frame: Reading,
        fallback: String = "请回列表再点继续",
    ): String {
        val screen = frame.frame?.let { PageRecognizer.recognize(it).screen }
        return when {
            frame.reason == Reason.INPUT -> "请收起键盘后点继续"
            screen == Screen.AD -> "含推广标记 · 请返回原列表后继续"
            reader.searchTerm.isNotBlank() && frame.reason == Reason.UNKNOWN -> "请回原关键词搜索结果后继续"
            else -> fallback
        }
    }

    private suspend fun resumeReading(trial: NoteTrial): Reading {
        val stable = RedirectProbe()
        var current = reader.read(false)
        repeat(REDIRECT_POLLS) {
            if (current.reason !in setOf(Reason.UNKNOWN, Reason.WAIT, Reason.NO_ROOT)) return current
            if (paused || rescan || controls.touching || resumeRoute(current) != ResumeRoute.NONE) return current
            val prior = trial.matchesPrior(current)
            if (stable.confirm(current.id, prior)) {
                trace("fastResume=true window=${current.id}")
                return current
            }
            if (current.id == noteActivityWindow && current.id >= 0 && it >= 2) return current
            delay(if (prior) RETURN_POLL else POLL_MS)
            if (paused || rescan) return current
            current = reader.read(false)
        }
        return current
    }

    private suspend fun trialReady(): Boolean {
        while (controls.touching && !paused && !rescan) delay(POLL_MS)
        return statusFlow.value.running && !paused && !rescan
    }

    internal fun beginStay() {
        if (activeSince == 0L && !paused) activeSince = SystemClock.elapsedRealtime()
    }

    internal fun stopStay() {
        if (activeSince != 0L) measuredMs += SystemClock.elapsedRealtime() - activeSince
        activeSince = 0L
    }

    private suspend fun record(message: String) {
        val kind =
            when {
                message.startsWith("恢复") -> "恢复"
                message.contains("未确认") || message.contains("已变化") -> "异常"
                message.startsWith("图文") || message.startsWith("正文") -> "图文"
                message.contains("上滑") -> "滑动"
                else -> "动作"
            }
        dao.record(AuditLogEntity(System.currentTimeMillis(), session, message, kind))
    }

    private fun finish(
        reason: String,
        manual: Boolean = false,
    ) {
        if (!statusFlow.value.running) return
        Log.i("TideTrial", "finish=$reason swipes=$count")
        val result = "$reason · 已上滑 $count 次"
        statusFlow.value = CheckStatus(true, false, result)
        homeRequest?.cancel()
        returnRequest?.cancel()
        ticker?.cancel()
        usage?.apply {
            sample(watchedMs())
            flush()
        }
        usage = null
        clearLike()
        exitInteractions = null
        likes = null
        vision = null
        render(result, true)
        controls.finish(manual)
        job?.cancel()
        val storage = (application as TideApp).storage
        storage.finishActual(actual(reason, System.currentTimeMillis()), result)
    }

    private suspend fun leavePreviousDetail(
        frame: Reading,
        strategy: Strategy,
    ): Boolean {
        val prior = previousDetail ?: return false

        fun matches(page: Reading): Boolean {
            val snapshot = page.frame ?: return false
            val seek = readNodes { page.bars.isNotEmpty() }
            return prior.matches(page.id, page.reason, snapshot, seek) ||
                prior.comments(page.id, noteActivityWindow, page.reason, snapshot, seek)
        }

        if (!matches(frame)) return false
        val revision = controlRevision
        delay(RETURN_POLL)
        if (!serviceMayResume(strategy) || !trialReady() || revision != controlRevision) return false
        val latest = reader.read(false)
        if (latest.id != frame.id || !matches(latest) || controls.touching) return false
        previousDetail = null
        val term = reader.searchTerm
        val sent = if (term.isBlank()) backFromPage() else openSearch(term)
        trace("previousDetail=${frame.id} sent=$sent search=${term.isNotBlank()}")
        if (sent) showProgress("已切换任务 · 正在返回列表")
        return sent
    }

    private suspend fun awaitFeed(
        starting: Boolean,
        strategy: Strategy,
    ): Reading {
        val deadline = SystemClock.elapsedRealtime() + WAIT_MS
        var awaitingLaunch = starting
        var last = Reading(Reason.NO_ROOT)
        do {
            if (paused || rescan) {
                while (paused) resumeSignal.receive()
                return Reading(Reason.PAUSED)
            }
            last = reader.read(awaitingLaunch)
            if (last.frame != null || last.reason == Reason.INPUT || last.reason == Reason.TOO_LARGE) {
                awaitingLaunch = false
            }
            val reason = last.reason
            trace("firstAccepted=${reason == Reason.READY} reason=$reason")
            if (reason == Reason.READY || CheckPolicy.terminal(reason)) return last
            if (!starting || !leavePreviousDetail(last, strategy)) showProgress(reason.message)
            delay(POLL_MS)
        } while (SystemClock.elapsedRealtime() < deadline)
        trace("pageTimeout=true reason=${last.reason}")
        return last
    }

    private suspend fun execute(first: Reading): Reason {
        if (paused || rescan || controls.touching || !statusFlow.value.running) return Reason.PAUSED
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

    internal fun waitForUser(message: String) {
        if (!statusFlow.value.running) return
        trace("waitForUser=$message")
        if (paused && (takeover.active || keyboardPause)) return
        if (!paused && keyboardVisible() && reader.read(false).reason == Reason.INPUT) {
            startKeyboardPause()
            return
        }
        takeover.clear()
        if (!paused) togglePause()
        rescan = true
        controls.expand()
        showProgress(message)
    }

    internal suspend fun turn(area: Rect): Reason {
        if (paused || !statusFlow.value.running || area.isEmpty) return Reason.PAUSED
        val end = area.left + area.width() * PAGE_END
        val preferred = area.left + area.width() * PAGE_START
        val start = controls.safeStart(end, preferred, area.exactCenterY()) ?: return Reason.PAUSED
        if (controls.touching) return Reason.PAUSED
        Log.i("TideTrial", "pageStart=$start adjusted=${start != preferred}")
        val path =
            Path().apply {
                moveTo(start, area.exactCenterY())
                lineTo(area.left + area.width() * PAGE_END, area.exactCenterY())
            }
        val gesture =
            GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, PAGE_MS)).build()
        val result = withTimeoutOrNull(TIMEOUT) { dispatch(gesture) } ?: Reason.TIMEOUT
        Log.i("TideTrial", "turnResult=$result")
        return result
    }

    internal fun clickNode(node: android.view.accessibility.AccessibilityNodeInfo): Boolean {
        if (paused || rescan || controls.touching || !statusFlow.value.running) return false
        if (keyboardVisible()) return false
        val at = SystemClock.uptimeMillis()
        val clicked = readNodes { node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK) }
        if (clicked) takeover.nodeClick(at)
        return clicked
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
            if (paused || rescan || controls.touching || !statusFlow.value.running || keyboardVisible()) {
                continuation.resume(Reason.PAUSED)
                return@suspendCancellableCoroutine
            }
            takeover.dispatched(SystemClock.uptimeMillis())
            val sent = dispatchGesture(gesture, callback, null)
            trace("gestureAt=$scrollStart dispatchAccepted=$sent")
            if (!sent && continuation.isActive) continuation.resume(Reason.REJECTED)
        }

    companion object {
        private const val CONFIRM_MS = 5000L
        private const val READ_TIMEOUT = 30000L
        private const val CHECKPOINT_MS = 15000L
        private const val FAST_POLLS = 4
        private const val RETURN_POLL = 200L
        private const val REDIRECT_POLLS = 8
        private const val QUIET_POLL = 30000L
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
        private val wordFlow = MutableStateFlow("")
        val activeWord = wordFlow.asStateFlow()

        private var homeActivity: WeakReference<Activity>? = null

        fun pauseOrContinue() {
            instance?.requestToggle()
        }

        fun homeVisible(activity: Activity) {
            homeActivity = WeakReference(activity)
            instance?.confirmHome()
        }

        fun homeHidden(activity: Activity) {
            if (homeActivity?.get() === activity) homeActivity = null
        }

        fun begin(config: WatchConfig) {
            instance?.start(config)
        }

        fun stopCheck() {
            instance?.stopActive()
        }
    }
}
