package com.tide.watch.service

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager

internal class FloatingControls(
    service: AccessibilityService,
    pause: () -> Unit,
    stop: () -> Unit,
    outside: (Long) -> Unit,
    home: () -> Unit,
    like: () -> Unit = {},
) {
    private val manager = service.getSystemService(WindowManager::class.java)
    private val view = TidePanel(service)
    private val params =
        WindowManager.LayoutParams(
            0,
            0,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT,
        ).apply {
            title = "潮汐运行控制"
            gravity = Gravity.TOP or Gravity.START
        }
    private val remove = Runnable { close() }
    private val metrics get() = view.resources.displayMetrics
    private val side get() = view.dp(56)
    private var y = metrics.heightPixels / 2
    private var right = true

    init {
        view.outside = outside
        view.onAction = { index ->
            when (index) {
                0 -> pause()
                1 -> resize(!view.ball)
                2 -> stop()
                3 -> home()
                4 -> like()
            }
        }
        view.drag = { x, pos, release ->
            y = (pos - side / 2).coerceIn(0, (metrics.heightPixels - side * 3).coerceAtLeast(0))
            right = x > metrics.widthPixels / 2
            params.y = y
            val edge = (metrics.widthPixels - side).coerceAtLeast(0)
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
                (metrics.widthPixels - side).coerceAtLeast(0)
            } else {
                0
            }
        params.y = if (ball) y else view.dp(26)
        if (view.parent != null) manager.updateViewLayout(view, params)
        view.invalidate()
    }

    val collapsed get() = view.ball
    val touching get() = view.touching && view.isAttachedToWindow

    fun collapse() {
        if (!view.ball) resize(true)
    }

    fun expand() {
        if (view.ball) resize(false)
    }

    fun safeStart(
        left: Float,
        right: Float,
        row: Float,
    ): Float? {
        if (!view.isAttachedToWindow) return right
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        val margin = view.dp(12)
        if (row < location[1] - margin || row > location[1] + view.height + margin) return right
        return SwipeStart.choose(left, right, location[0] - margin, location[0] + view.width + margin)
    }

    fun show(): Boolean {
        view.removeCallbacks(remove)
        return runCatching {
            resize(true)
            if (view.parent == null) manager.addView(view, params)
        }.isSuccess
    }

    fun update(value: PanelState) {
        if (view.state == value) return
        val redraw = !view.ball || view.state.paused != value.paused
        view.state = value
        if (redraw) view.invalidate()
    }

    fun finish(manual: Boolean) {
        if (manual) {
            close()
            return
        }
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
