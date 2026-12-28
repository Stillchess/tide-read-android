package com.tide.watch.service

import android.graphics.Rect
import com.tide.watch.engine.DetailKind
import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Screen

internal enum class MatchSource { COVER, DETAIL, EXCLUDED, NONE }

internal data class HeaderAnchor(val label: String, val area: Rect, val resource: String)

internal data class NoteIdentity(
    val window: Int,
    val kind: DetailKind,
    val content: Set<String>,
    val header: Set<HeaderAnchor>,
    val noteId: String?,
    val toolbar: Map<ActionType, Rect> = emptyMap(),
    val title: String? = null,
    val paragraphs: Set<String> = emptySet(),
) {
    val key by lazy {
        val fields =
            if (noteId != null) {
                listOf(
                    kind.name,
                    noteId,
                )
            } else {
                listOf(kind.name) + header.map { it.label }.distinct().sorted() + content.sorted()
            }
        val raw = fields.joinToString("") { "${it.length}:$it" }
        java.security.MessageDigest.getInstance(
            "SHA-256",
        ).digest(raw.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    fun matches(
        frame: Reading,
        expected: DetailKind,
    ) = rejection(frame, expected, false) == null

    fun rejection(
        frame: Reading,
        expected: DetailKind,
        verifiedAlbum: Boolean,
    ): String? {
        if (window != frame.id) return "WINDOW_CHANGED"
        if (expected != kind || !valid(frame, expected)) {
            val snap = frame.frame
            val screen = snap?.let(LikePolicy::screen)
            android.util.Log.i("TideIdentity", "reject=SCREEN_CHANGED screen=$screen reason=${frame.reason}")
            return "SCREEN_CHANGED"
        }
        val limit =
            if (verifiedAlbum && kind == DetailKind.IMAGE) {
                header.maxOfOrNull { it.area.bottom }
            } else {
                null
            }
        val originalLabels = header.map { it.label }.toSet()
        val now = extract(frame, kind, limit, originalLabels)
        if (noteId != null && noteId != now.noteId) return "NOTE_ID_CHANGED"
        val verified = verifiedAlbum && kind == DetailKind.IMAGE
        val drift = verified && header != now.header
        if (header.isNotEmpty() && now.header.isNotEmpty()) {
            val labelsMatch = originalLabels == now.header.map { it.label }.toSet()
            val same = if (verified) aligned(now, frame.bounds) else labelsMatch
            if (!same) return reject(now, "HEADER_CHANGED")
        }
        if (verified && header.isNotEmpty() && now.header.isEmpty()) return reject(now, "HEADER_MISSING")
        if (now.title != null && now.title != title && (title != null || now.title !in content)) {
            return reject(now, "CONTENT_CHANGED")
        }
        if (now.content.isNotEmpty()) {
            val extra = now.content - content
            if (extra.isEmpty() && !drift) return null
            if (!verified || header.isEmpty() || !aligned(now, frame.bounds)) return reject(now, "CONTENT_CHANGED")
            if (extra.isNotEmpty() && !continuedBody(now, extra)) return reject(now, "CONTENT_CHANGED")
            return fixedToolbar(frame)
        }
        if (noteId != null) return null
        if (kind != DetailKind.IMAGE || toolbar.isEmpty()) return "NO_CONTENT_ANCHOR"
        if (header.isEmpty() || (!verified && now.header != header)) return reject(now, "HEADER_MISSING")
        val labels = frame.frame?.labels.orEmpty()
        if (labels.none { comments.matches(it) }) return "NO_COMMENT_MARKER"
        if (labels.none { "说点什么" in it }) return "NO_COMPOSER"
        if (labels.any { it == "返回" || it == "返回上一页" }) return if (drift) fixedToolbar(frame) else null
        // Some NoteDetailActivity versions expose no accessibility label for the Back icon.
        if (!verifiedAlbum || !AlbumComments.recognizable(requireNotNull(frame.frame), frame.reason)) {
            return "NO_ALBUM_CONTINUITY"
        }
        return fixedToolbar(frame)
    }

    private fun reject(
        now: NoteIdentity,
        code: String,
    ): String {
        val sameLabels = header.map { it.label }.toSet() == now.header.map { it.label }.toSet()
        android.util.Log.i(
            "TideIdentity",
            "reject=$code headers=${header.size}/${now.header.size} sameLabels=$sameLabels " +
                "titleVisible=${now.title != null} shared=${content.intersect(now.content).size} " +
                "new=${(now.content - content).size} paragraphs=${now.paragraphs.size}",
        )
        return code
    }

    private fun aligned(
        now: NoteIdentity,
        bounds: Rect,
    ): Boolean {
        if (header.size != now.header.size) return false
        val tolerance = maxOf(1, minOf(bounds.width(), bounds.height()) / POSITION_SCALE)
        val remaining = now.header.toMutableSet()
        return header.all { before ->
            val match =
                remaining.singleOrNull { after ->
                    before.label == after.label && before.resource == after.resource &&
                        kotlin.math.abs(before.area.left - after.area.left) <= tolerance &&
                        kotlin.math.abs(before.area.top - after.area.top) <= tolerance &&
                        kotlin.math.abs(before.area.right - after.area.right) <= tolerance &&
                        kotlin.math.abs(before.area.bottom - after.area.bottom) <= tolerance
                }
            match != null && remaining.remove(match)
        }
    }

    private fun continuedBody(
        now: NoteIdentity,
        extra: Set<String>,
    ): Boolean {
        if (!now.paragraphs.containsAll(extra)) return false
        if (noteId != null || (title != null && title == now.title)) return true
        return extra.all { text ->
            paragraphs.any { previous ->
                val prefix = previous.trimEnd('…', '.', ' ')
                prefix.length >= MIN_PREFIX && text.startsWith(prefix)
            }
        }
    }

    private fun fixedToolbar(frame: Reading): String? {
        if (frame.bars.isNotEmpty() || toolbar.size != ActionType.entries.size) return "NO_FIXED_TOOLBAR"
        for (action in ActionType.entries) {
            val helper = LikeAssist(readOnly = true, action = action, verifiedKey = key)
            helper.observe(frame, kind)
            val button = helper.candidate ?: return "AMBIGUOUS_TOOLBAR"
            val original = button.copy(area = requireNotNull(toolbar[action]))
            if (!original.sameButton(button)) return "TOOLBAR_CHANGED"
        }
        return null
    }

    companion object {
        private const val MIN_PREFIX = 12
        private const val POSITION_SCALE = 160
        private val paragraphId = Regex("note_desc|note_content|note_body|note_caption", RegexOption.IGNORE_CASE)
        private val bodyId =
            Regex("note_title|note_desc|note_content|note_body|topic_name|note_caption", RegexOption.IGNORE_CASE)
        private val ignore =
            Regex("comment|reply|search|suggest|recommend|avatar|author|nickname", RegexOption.IGNORE_CASE)
        private val controls = Regex("^(返回|返回上一页|关注|已关注|分享|更多|图文详情|视频详情|展开|收起|说点什么.*|第?\\d+张.*)$")
        private val comments = Regex("^(回复|展开回复|共?\\s*\\d+\\s*条评论|全部评论|暂无评论|.*条回复).*")

        fun capture(
            frame: Reading,
            kind: DetailKind,
        ): NoteIdentity? {
            if (!valid(frame, kind)) return null
            val entry = extract(frame, kind)
            if (entry.content.isEmpty() && entry.noteId == null) return null
            if (kind != DetailKind.IMAGE) return entry
            val positions =
                ActionType.entries.mapNotNull { action ->
                    val helper = LikeAssist(readOnly = true, action = action, verifiedKey = entry.key)
                    helper.observe(frame, kind)
                    helper.candidate?.let { action to it.area }
                }.toMap()
            return entry.copy(toolbar = positions)
        }

        private fun valid(
            frame: Reading,
            kind: DetailKind,
        ): Boolean {
            val snap = frame.frame ?: return false
            val screen = if (kind == DetailKind.IMAGE) Screen.IMAGE else Screen.VIDEO
            return frame.id >= 0 && kind != DetailKind.UNKNOWN && snap.app == PageRecognizer.TARGET &&
                frame.reason in setOf(Reason.UNKNOWN, Reason.WAIT) && LikePolicy.safe(snap.labels) &&
                LikePolicy.screen(snap) in setOf(screen, Screen.UNKNOWN)
        }

        @Suppress("MagicNumber")
        private fun extract(
            frame: Reading,
            kind: DetailKind,
            headerLimit: Int? = null,
            originalLabels: Set<String> = emptySet(),
        ): NoteIdentity {
            var title: String? = null
            val header = mutableSetOf<HeaderAnchor>()
            val scrolled = frame.frame?.labels.orEmpty().any { comments.matches(it) }
            val content = mutableSetOf<String>()
            val paragraphs = mutableSetOf<String>()
            val bounds = frame.bounds
            val rect = Rect()
            val nodes =
                frame.visibleNodes.map { node ->
                    node.getBoundsInScreen(rect)
                    node to Rect(rect)
                }.sortedBy { it.second.top }
            val commentStart =
                nodes.firstOrNull { (n, _) ->
                    n.text?.toString()?.contains("条评论") == true ||
                        n.contentDescription?.toString()?.contains("条评论") == true
                }?.second?.top ?: 0
            var inComments = false
            for ((node, area) in nodes) {
                rect.set(area)
                if (rect.isEmpty || !bounds.contains(rect) || !node.isVisibleToUser || node.isEditable) continue
                val y = (rect.exactCenterY() - bounds.top) / bounds.height()
                val id = node.viewIdResourceName.orEmpty().substringAfterLast('/')
                val texts = listOfNotNull(node.text, node.contentDescription).map { it.toString().trim() }
                if (texts.any { comments.matches(it) } || "comment_item" in id) inComments = true
                if (id.contains("comment", true) || id.contains("reply", true)) continue
                for (text in texts) {
                    val readable =
                        (!node.isClickable || "#" in text) && "搜索" !in text &&
                            (!scrolled || rect.bottom < commentStart)
                    if (text.length < 2 || controls.matches(text) || text.none(Char::isLetter)) continue
                    if (y < 0.16f && rect.width() < bounds.width() * 0.65f && !bodyId.containsMatchIn(id)) {
                        val headerItem = !inComments && "搜索" !in text && "评论" !in text
                        if (headerItem && !comments.matches(text) && !id.contains("comment", true)) {
                            // Ignore scrolling rows below the entry header, never a conflicting author node.
                            val author = id.contains("author", true) || id.contains("nickname", true)
                            val inside = headerLimit == null || area.top < headerLimit
                            if (inside || author || text in originalLabels) {
                                header.add(HeaderAnchor(text, area, id))
                            }
                        }
                    } else if (!ignore.containsMatchIn(id) && y < 0.84f && rect.height() < bounds.height() * 0.8f &&
                        (bodyId.containsMatchIn(id) || (!inComments && y >= 0.16f && readable))
                    ) {
                        if (id.contains("note_title", true) && title == null) title = text
                        if (!inComments && paragraphId.containsMatchIn(id) && !id.contains("title", true)) {
                            paragraphs.add(text)
                        }
                        content.add(text)
                    }
                }
            }
            val noteId = frame.frame?.noteId?.takeIf { it.isNotBlank() }
            return NoteIdentity(
                frame.id,
                kind,
                content,
                header,
                noteId,
                title = title,
                paragraphs = paragraphs,
            )
        }
    }
}
