package com.tide.watch.service

import com.tide.watch.data.AuditLogEntity
import com.tide.watch.engine.DetailKind

internal object InteractionHistory {
    private const val MAX_TITLE = 64
    private const val SHORT_ID = 8
    private val spaces = Regex("[\\s\\p{Cc}]+")
    private val controls = Regex("^(?:图文|视频|笔记|关注|已关注|分享|更多|评论|点赞|收藏|返回|图片|展开|说点什么.*)$")

    fun cover(
        description: String?,
        labels: Set<String>,
    ): String {
        val primary = clean(description.orEmpty())
        return primary.ifEmpty {
            labels.asSequence().map(::clean).maxByOrNull { it.length }.orEmpty()
        }
    }

    private fun clean(raw: String): String {
        val text = raw.replace(spaces, " ").trim()
        if (controls.matches(text) || text.none(Char::isLetter)) return ""
        if (text.codePointCount(0, text.length) <= MAX_TITLE) return text
        return text.substring(0, text.offsetByCodePoints(0, MAX_TITLE)) + "…"
    }

    fun event(
        note: CompletedNote,
        cover: String,
        action: ActionType,
        result: Decision,
        preview: Boolean,
        taskId: Long,
    ): AuditLogEntity {
        val time = System.currentTimeMillis()
        val outcome = if (preview) Outcome.PREVIEW_ONLY else result.outcome
        val status =
            when {
                outcome == Outcome.CONFIRMED -> "已${action.title}"
                outcome == Outcome.OUTCOME_UNKNOWN && result.reason != "PERSISTED_UNKNOWN" -> "${action.title}待核实"
                else -> null
            }
        if (status == null) {
            val mode = if (preview) "只读" else "互动"
            val message = "$mode · ${action.title} · $outcome · ${note.source.label} · ${result.reason}"
            return AuditLogEntity(time, taskId, message)
        }
        val type = if (note.kind == DetailKind.VIDEO) "视频" else "图文"
        val title =
            clean(note.identity?.title.orEmpty()).ifEmpty {
                clean(cover).ifEmpty { "未识别到标题" }
            }
        val id = note.identity?.key?.take(SHORT_ID)?.let { " · #$it" }.orEmpty()
        return AuditLogEntity(time, taskId, "$status · $type$id · ${note.source.label}\n$title", "互动")
    }
}
