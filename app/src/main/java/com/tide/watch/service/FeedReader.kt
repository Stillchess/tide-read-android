package com.tide.watch.service

import android.app.KeyguardManager
import android.graphics.Rect
import android.os.PowerManager
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.tide.watch.engine.CheckPolicy
import com.tide.watch.engine.FeedCheck
import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Screen
import com.tide.watch.engine.SearchReturnProbe
import com.tide.watch.engine.Snapshot

internal data class Reading(
    val reason: Reason,
    val frame: Snapshot? = null,
    val bounds: Rect = Rect(),
    val id: Int = -1,
    val visibleNodes: List<AccessibilityNodeInfo> = emptyList(),
    val keyboard: Boolean = false,
    val editor: EditorState = EditorState.NONE,
    val commentWidget: Boolean = false,
) {
    val bars by lazy(LazyThreadSafetyMode.NONE) {
        visibleNodes.filter { it.className?.toString()?.endsWith("SeekBar") == true }
    }
}

internal class FeedReader(private val service: WatchService) {
    private var pendingReturn: SearchReturnProbe? = null
    private var continuedWindow = -1
    private var source = -1

    fun rememberSource(id: Int) {
        source = if (searchTerm.isBlank()) -1 else id
    }

    var searchTerm = ""
        set(value) {
            field = value
            source = -1
            pendingReturn = null
            continuedWindow = -1
        }

    fun afterSearchScroll(windowId: Int) {
        if (searchTerm.isNotBlank()) continuedWindow = windowId
    }

    fun awaitSearchReturn(window: Int) {
        if (searchTerm.isNotBlank()) pendingReturn = SearchReturnProbe(window)
    }

    fun beforeOpeningNote() {
        pendingReturn = null
        continuedWindow = -1
    }

    var scans = 0L
        private set
    var scanMs = 0L
        private set

    fun read(starting: Boolean): Reading {
        val begin = android.os.SystemClock.elapsedRealtime()
        scans++
        try {
            return readNodes { snapshot(starting) }
        } finally {
            scanMs += android.os.SystemClock.elapsedRealtime() - begin
        }
    }

    private fun snapshot(starting: Boolean): Reading {
        val windows = service.windows
        val top = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }.maxByOrNull { it.layer }
        val locked =
            service.getSystemService(KeyguardManager::class.java).isKeyguardLocked ||
                !service.getSystemService(PowerManager::class.java).isInteractive
        val keyboard = windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
        val blocking =
            windows.any {
                it.layer > (top?.layer ?: -1) && it.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY &&
                    it.type != AccessibilityWindowInfo.TYPE_INPUT_METHOD && (it.isFocused || it.isActive)
            }
        val type = top?.type ?: -1
        if (locked || blocking || top == null) {
            Log.i("TideCheck", "windowCount=${windows.size} topType=$type locked=$locked blocking=$blocking")
        }
        val reading =
            when {
                locked -> Reading(Reason.LOCKED)
                blocking -> Reading(Reason.SYSTEM)
                top == null -> Reading(Reason.NO_ROOT)
                else -> inspect(top, starting, keyboard)
            }
        if (reading.frame == null) pendingReturn?.observe(-1, false)
        return reading
    }

    private fun inspect(
        window: AccessibilityWindowInfo,
        starting: Boolean,
        keyboard: Boolean,
    ): Reading {
        val root = window.root ?: return Reading(Reason.NO_ROOT)
        val app = root.packageName?.toString()
        val target = app == PageRecognizer.TARGET
        if (!target) {
            Log.i("TideCheck", "targetWindowFound=false windowType=${window.type}")
            return Reading(CheckPolicy.missingTarget(starting))
        }
        val bounds = Rect()
        window.getBoundsInScreen(bounds)
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        val labels = mutableSetOf<String>()
        val visible = mutableListOf<AccessibilityNodeInfo>()
        val selected = mutableSetOf<String>()
        queue.add(root)
        var count = 0
        var input = keyboard
        val commentInput = service.commentInput(window.id)
        var commentWidget = false
        val checkWidgets = keyboard || commentInput
        var editor = EditorState.NONE
        var hasList = false
        val area = Rect()

        fun collect(
            value: CharSequence?,
            chosen: Boolean,
        ) {
            val label = value?.toString()?.trim() ?: return
            labels.add(label)
            if (chosen) selected.add(label)
        }
        while (queue.isNotEmpty() && count < FeedCheck.MAX_NODES) {
            val node = queue.removeFirst()
            count++
            if (node.isVisibleToUser) {
                if (checkWidgets && !commentWidget) {
                    commentWidget = node.className?.toString()?.startsWith("com.xingin.comment.input.") == true
                }
                if (node.isScrollable && node.className?.toString()?.endsWith("RecyclerView") == true) {
                    node.getBoundsInScreen(area)
                    if (area.height() > bounds.height() / 2 && area.width() > bounds.width() / 2) hasList = true
                }
                if (node.isPassword || node.isEditable && (node.isFocused || commentInput)) {
                    input = true
                    editor =
                        if (node.isPassword || editor != EditorState.NONE) {
                            EditorState.PROTECTED
                        } else {
                            val empty = node.isShowingHintText || node.text.isNullOrEmpty()
                            val fallback = if (node.isShowingHintText) node.text else node.contentDescription
                            val hint = node.hintText ?: fallback
                            KeyboardRecovery.editor(empty, hint)
                        }
                } else {
                    if (!node.isEditable) visible.add(node)
                    val chosen = node.isSelected
                    collect(node.text, chosen)
                    collect(node.contentDescription, chosen)
                }
            }
            repeat(node.childCount) { node.getChild(it)?.let(queue::add) }
        }
        val original = FeedCheck.fromVisibleLabels(PageRecognizer.TARGET, labels, selected, hasList)
        val raw = PageRecognizer.recognize(original).screen
        val known = window.id >= 0 && window.id == service.noteActivityWindow
        val evidence =
            if (raw == Screen.AD && known) {
                val fields =
                    visible.flatMap { node ->
                        listOfNotNull(node.text, node.contentDescription).map {
                            node.viewIdResourceName.orEmpty() to it.toString().trim()
                        }
                    }
                AdRecovery.classify(original, true, AdRecovery.commentMention(original, fields))
            } else if (raw == Screen.AD) {
                AdEvidence.BLOCKED
            } else {
                AdEvidence.NONE
            }
        if (raw == Screen.AD) Log.i("TideCheck", "adEvidence=$evidence knownNote=$known window=${window.id}")
        val snapshot = if (evidence == AdEvidence.MENTION) AdRecovery.withoutHint(original) else original
        val screen = FeedCheck.classify(snapshot, hasList)
        if (Log.isLoggable("TideCheck", Log.DEBUG)) {
            Log.d("TideCheck", "nodeCount=$count raw=$raw screen=$screen list=$hasList")
        }
        val result = CheckPolicy.reason(screen, screen == Screen.FEED && "推荐页" in snapshot.labels)
        val manualReturn = window.id == source && source >= 0 && continuedWindow != source
        if (manualReturn && pendingReturn == null && hasList && !input && queue.isEmpty() &&
            FeedCheck.returnedSearch(snapshot, hasList, searchTerm)
        ) {
            continuedWindow = source
            Log.i("TideCheck", "manualReturnConfirmed=$source")
        }
        val eligible =
            pendingReturn != null && !input && !bounds.isEmpty && queue.isEmpty() &&
                !CheckPolicy.terminal(result) && FeedCheck.returnedSearch(snapshot, hasList, searchTerm)
        if (pendingReturn?.observe(window.id, eligible) == true) {
            continuedWindow = window.id
            pendingReturn = null
            Log.i("TideCheck", "returnConfirmed=true")
        }
        val sameList = hasList && continuedWindow == window.id && continuedWindow >= 0
        val resumed = FeedCheck.continuedSearch(snapshot, searchTerm, sameList)
        val reason =
            when {
                CheckPolicy.terminal(result) -> result
                queue.isNotEmpty() -> Reason.TOO_LARGE
                input -> Reason.INPUT
                bounds.isEmpty -> Reason.NO_ROOT
                searchTerm.isBlank() -> result
                FeedCheck.searchList(snapshot, hasList, searchTerm) -> Reason.READY
                resumed -> Reason.READY
                result == Reason.READY -> Reason.WAIT
                else -> result
            }
        if (searchTerm.isNotBlank() && (pendingReturn != null || Log.isLoggable("TideCheck", Log.DEBUG))) {
            val query = searchTerm in labels
            val tabs = "综合" in labels
            Log.i(
                "TideCheck",
                "query=$query tabs=$tabs sameList=$sameList resumed=$resumed decision=$reason" +
                    " window=${window.id} eligible=$eligible",
            )
        }
        return Reading(reason, snapshot, bounds, window.id, visible, keyboard, editor, commentWidget)
    }
}
