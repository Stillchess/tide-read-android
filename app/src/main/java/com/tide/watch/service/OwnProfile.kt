package com.tide.watch.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.tide.watch.engine.PageRecognizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal object OwnProfile {
    const val KEY = "last_profile"

    fun preferences(context: Context) = context.getSharedPreferences("local_account", Context.MODE_PRIVATE)

    private val idPattern =
        Regex("""小红书号[\s:：,，]*([a-zA-Z0-9_-]{2,32})(?![a-zA-Z0-9_*-])""")
    private val standalone = Regex("""[a-zA-Z0-9_-]{2,32}""")
    private val editor = Regex("""(?:^|[\s,，])编辑(?:个人)?(?:资料|信息|简介)(?:按钮|$|[\s,，])""")
    private val invisible = Regex("""[\p{Cf}\u00a0]""")

    fun isEditor(text: String) = editor.containsMatchIn(text)

    fun hasNumber(text: String) = idPattern.containsMatchIn(text)

    fun identify(labels: List<String>): String? {
        val ownTab = labels.any { it == "我" || it.startsWith("我，") || it == "我,已选中" }
        val hasTabs = labels.any { it == "首页" || it == "消息" }
        val personal = labels.any { it == "创作中心" || it == "我的订单" || it == "我的草稿" }
        val edit = labels.any { it.startsWith("编辑") && it.length <= 10 }
        if (labels.none(::isEditor) && !(edit && ((ownTab && hasTabs) || personal))) return null
        if (labels.none { "获赞与收藏" in it || "获赞和收藏" in it || "粉丝" in it }) return null
        return labels.mapIndexedNotNull { index, text ->
            val match = idPattern.find(text.replace(invisible, " "))?.groupValues?.get(1)
            if (match != null) {
                match
            } else if (text.trimEnd('：', ':', ' ') == "小红书号") {
                labels.getOrNull(index + 1)?.takeIf { standalone.matches(it) }
            } else {
                null
            }
        }.distinct().singleOrNull()
    }
}

internal class ProfileObserver(private val service: AccessibilityService, private val scope: CoroutineScope) {
    private val debug by lazy {
        service.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
    }
    private var pending: Job? = null
    private var lastProbe = 0L

    fun observe(event: AccessibilityEvent) {
        if (event.packageName?.toString() != PageRecognizer.TARGET) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) {
            return
        }
        schedule()
    }

    fun schedule() {
        if (pending?.isActive == true) return
        pending =
            scope.launch(Dispatchers.IO) {
                delay(maxOf(SETTLE, lastProbe + COOLDOWN - SystemClock.elapsedRealtime()))
                lastProbe = SystemClock.elapsedRealtime()
                val id =
                    runCatching { read() }.onFailure {
                        if (debug) Log.d("TideProfile", it.javaClass.simpleName)
                    }.getOrNull() ?: return@launch
                val prefs = OwnProfile.preferences(service)
                if (prefs.getString(OwnProfile.KEY, null) != id) prefs.edit().putString(OwnProfile.KEY, id).apply()
            }
    }

    private fun read(): String? {
        val window =
            service.windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                .maxByOrNull { it.layer }
        val root = window?.root ?: service.rootInActiveWindow ?: return null
        if (root.packageName?.toString() != PageRecognizer.TARGET) return null
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        val labels = mutableListOf<String>()
        queue.add(root)
        var count = 0
        while (queue.isNotEmpty() && count < MAX_NODES) {
            val node = queue.removeFirst()
            count++
            if (node.isVisibleToUser && !node.isEditable && !node.isPassword) {
                val parts = listOfNotNull(node.text, node.contentDescription).map { it.toString().trim() }
                parts.filter { it.isNotBlank() }.forEach { labels.add(it) }
            }
            repeat(minOf(node.childCount, MAX_NODES - queue.size)) {
                node.getChild(it)?.let(queue::add)
            }
        }
        val id = OwnProfile.identify(labels)
        if (debug) {
            val edit = labels.any(OwnProfile::isEditor)
            val number = labels.count(OwnProfile::hasNumber)
            val split = labels.any { it.trimEnd('：', ':', ' ') == "小红书号" }
            val profile = labels.any { it.startsWith("编辑") }
            val me = labels.any { it.startsWith("我") }
            val tabs = labels.any { it.startsWith("首页") || it.startsWith("消息") }
            Log.d("TideProfile", "profile=$profile split=$split me=$me tabs=$tabs")
            val stats = labels.any { "粉丝" in it || "获赞" in it }
            Log.d("TideProfile", "nodes=$count edit=$edit number=$number stats=$stats match=${id != null}")
        }
        return id
    }

    private companion object {
        const val MAX_NODES = 140
        const val SETTLE = 350L
        const val COOLDOWN = 2500L
    }
}
