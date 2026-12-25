package com.tide.watch.service

import com.tide.watch.engine.Reason

internal enum class Recovery {
    STOP,
    LIST,
    DETAIL,
    WAIT,
    ;

    companion object {
        fun decide(
            reason: Reason,
            detail: Boolean,
        ): Recovery =
            when {
                reason == Reason.VERIFY || reason == Reason.LOCKED -> STOP
                reason == Reason.READY -> LIST
                detail && reason in setOf(Reason.WAIT, Reason.UNKNOWN) -> DETAIL
                else -> WAIT
            }
    }
}
