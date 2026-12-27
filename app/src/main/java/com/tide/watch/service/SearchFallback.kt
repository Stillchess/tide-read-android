package com.tide.watch.service

import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Screen
import com.tide.watch.engine.Snapshot

// Armed only by a successful BACK from a search result. Never send a second BACK.
internal class SearchFallback(private val source: Int, private val detail: Int) {
    fun matches(
        snapshot: Snapshot?,
        reason: Reason,
        window: Int,
        activity: Int,
    ): Boolean {
        if (source < 0 || detail < 0 || source == detail || window < 0 || window != activity) return false
        if (window == source || window == detail || reason != Reason.UNKNOWN || snapshot == null) return false
        return AlbumComments.safeNote(snapshot) && PageRecognizer.recognize(snapshot).screen == Screen.UNKNOWN
    }
}
