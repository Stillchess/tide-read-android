package com.tide.watch.service

import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo

internal object TrialDiagnostics {
    private val number = Regex("""(?<!\d)\d{1,2}\s*[/／]\s*\d{1,2}(?!\d)""")
    private val chinese = Regex("""第?\s*\d{1,2}\s*张[，, ]*共\s*\d{1,2}\s*张""")
    private val english = Regex("""\d{1,2}\s+of\s+\d{1,2}""", RegexOption.IGNORE_CASE)

    fun report(
        nodes: List<AccessibilityNodeInfo>,
        labels: Set<String>,
        screen: String,
    ) {
        val types = nodes.mapNotNull { it.className?.toString()?.substringAfterLast('.') }.distinct()
        val scroll = nodes.filter { it.isScrollable }.map { it.className.toString() }
        val descriptions = nodes.mapNotNull { it.contentDescription?.toString() }
        val format =
            when {
                labels.any(number::containsMatchIn) -> "fraction"
                labels.any(chinese::containsMatchIn) -> "count"
                labels.any(english::containsMatchIn) -> "of"
                else -> "none"
            }
        val pager = scroll.any { it.contains("ViewPager") }
        val recycler = scroll.any { it.contains("RecyclerView") }
        val horizontal = scroll.any { it.contains("Horizontal") }
        val seek = types.any { it.endsWith("SeekBar") }
        val progress = types.any { it.endsWith("ProgressBar") }
        Log.i("TideTrial", "detailScreen=$screen pager=$pager recycler=$recycler horizontal=$horizontal seek=$seek")
        Log.i("TideTrial", "classes=$types progress=$progress pageFormat=$format pageMatched=${format != "none"}")
        val image = descriptions.any { "图文" in it }
        val video = descriptions.any { "视频" in it }
        val play = descriptions.any { "播放" in it }
        val pause = descriptions.any { "暂停" in it }
        Log.i("TideTrial", "imageHint=$image videoHint=$video playHint=$play pauseHint=$pause")
    }
}
