package com.tide.watch.service

import android.view.MotionEvent
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class TidePanelTest {
    @Test
    fun returnIsAvailableDuringRunPauseAndAfterStop() {
        val panel = TidePanel(RuntimeEnvironment.getApplication())
        panel.layout(0, 0, panel.dp(360), panel.dp(176))
        val actions = mutableListOf<Int>()
        panel.onAction = { actions.add(it) }

        fun touch(
            type: Int,
            x: Int,
        ) {
            val event = MotionEvent.obtain(0L, 1L, type, panel.dp(x).toFloat(), panel.dp(140).toFloat(), 0)
            panel.onTouchEvent(event)
            event.recycle()
        }
        for (state in listOf(PanelState(), PanelState(paused = true), PanelState(done = true))) {
            panel.state = state
            touch(MotionEvent.ACTION_DOWN, 310)
            touch(MotionEvent.ACTION_UP, 310)
        }
        touch(MotionEvent.ACTION_DOWN, 180)
        touch(MotionEvent.ACTION_UP, 180)
        panel.state = PanelState()
        touch(MotionEvent.ACTION_DOWN, 210)
        panel.state = PanelState(done = true)
        touch(MotionEvent.ACTION_UP, 210)
        assertEquals(listOf(3, 3, 3, 3), actions)
    }
}
