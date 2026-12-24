package com.tide.watch.service

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager

internal class FloatingControls(
    service: AccessibilityService,
    pause: () -> Unit,
    stop: () -> Unit,
) {
    private val manager = service.getSystemService(WindowManager::class.java)
    private val view = TidePanel(service)
    private val params =
        WindowManager.LayoutParams(
            0,
            0,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            title = "潮汐运行控制"
            gravity = Gravity.TOP or Gravity.START
        }
    private val remove = Runnable { close() }
    private val metrics get() = view.resources.displayMetrics
    private val side get() = view.dp(56)
    private var y = metrics.heightPixels / 3
    private var right = true

    init {
        view.onAction = { index ->
            when (index) {
                0 -> pause()
                1 -> resize(!view.ball)
                2 -> stop()
            }
        }
        view.drag = { x, pos, release ->
            y = (pos - side / 2).coerceIn(0, (metrics.heightPixels - side * 3).coerceAtLeast(0))
            right = x > metrics.widthPixels / 2
            params.y = y
            val edge = (metrics.widthPixels - side - view.dp(56)).coerceAtLeast(0)
            params.x =
                if (release) {
                    if (right) edge else 0
                } else {
                    (x - side / 2).coerceIn(0, edge)
                }
            if (view.isAttachedToWindow) manager.updateViewLayout(view, params)
        }
    }

    private fun resize(ball: Boolean) {
        view.ball = ball
        params.width = if (ball) side else metrics.widthPixels - view.dp(20)
        params.height = if (ball) side else view.dp(176)
        params.gravity = Gravity.START or if (ball) Gravity.TOP else Gravity.BOTTOM
        params.x =
            if (!ball) {
                view.dp(10)
            } else if (right) {
                metrics.widthPixels - side - view.dp(56)
            } else {
                0
            }
        params.y = if (ball) y else view.dp(26)
        if (view.parent != null) manager.updateViewLayout(view, params)
        view.invalidate()
    }

    fun show(): Boolean {
        view.removeCallbacks(remove)
        return runCatching {
            resize(false)
            if (view.parent == null) manager.addView(view, params)
        }.isSuccess
    }

    fun update(value: PanelState) {
        view.state = value
        view.invalidate()
    }

    fun result() {
        resize(false)
        view.postDelayed(remove, RESULT_MS)
    }

    fun close() {
        view.removeCallbacks(remove)
        if (view.parent != null) runCatching { manager.removeViewImmediate(view) }
    }

    private companion object {
        const val RESULT_MS = 6000L
    }
}
