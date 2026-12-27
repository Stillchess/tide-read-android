package com.tide.watch.service

import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Screen
import com.tide.watch.engine.Snapshot

internal enum class ReturnStep { WAIT, RESCAN, BLOCKED, TIMEOUT }

internal class ForegroundReturn(private val started: Long) {
    private var previous = -1

    // A launch request can succeed before the destination window exists.
    fun observe(
        now: Long,
        window: Int,
        reason: Reason,
        frame: Snapshot?,
    ): ReturnStep {
        if (reason in blocked) return ReturnStep.BLOCKED
        if (now - started >= TIMEOUT_MS) return ReturnStep.TIMEOUT
        if (frame?.app != PageRecognizer.TARGET || window < 0 || reason !in allowed) {
            previous = -1
            return ReturnStep.WAIT
        }
        if (PageRecognizer.recognize(frame).screen in unsafe || frame.labels.any { it in prompts }) {
            return ReturnStep.BLOCKED
        }
        if (window == previous) return ReturnStep.RESCAN
        previous = window
        return ReturnStep.WAIT
    }

    private companion object {
        const val TIMEOUT_MS = 6000L
        val allowed = setOf(Reason.READY, Reason.WAIT, Reason.UNKNOWN)
        val blocked = setOf(Reason.LOCKED, Reason.VERIFY, Reason.INPUT, Reason.PAUSED)
        val unsafe = setOf(Screen.VERIFY, Screen.SYSTEM, Screen.SHOP, Screen.TEEN, Screen.UPDATE)
        val prompts = setOf("支付", "立即付款", "登录", "密码登录", "授权登录", "确认订单")
    }
}
