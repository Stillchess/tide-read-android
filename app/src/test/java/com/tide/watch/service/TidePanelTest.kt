package com.tide.watch.service

import android.view.MotionEvent
import android.view.inspector.WindowInspector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class TidePanelTest {
    @Test
    fun manualStopRemovesCollapsedAndExpandedOverlayImmediately() {
        val service = Robolectric.buildService(WatchService::class.java).get()
        val controls = FloatingControls(service, {}, {}, {}, {})

        fun panels() = WindowInspector.getGlobalWindowViews().count { it is TidePanel }

        try {
            for (expanded in listOf(false, true)) {
                assertTrue(controls.show())
                if (expanded) controls.expand()
                controls.update(PanelState(paused = true))
                assertEquals(1, panels())
                controls.finish(manual = true)
                assertEquals(0, panels())
            }
            assertTrue(controls.show())
            controls.finish(manual = false)
            assertEquals(1, panels())
        } finally {
            controls.close()
        }
    }

    @Test
    fun likeRequiresTheSameAvailableWorkOnPressAndRelease() {
        val panel = TidePanel(RuntimeEnvironment.getApplication())
        panel.layout(0, 0, panel.dp(360), panel.dp(176))
        val actions = mutableListOf<Int>()
        panel.onAction = { actions.add(it) }
        val offer = LikeOffer(10, "first", LikeStatus.AVAILABLE)

        fun tap(
            before: PanelState,
            after: PanelState,
        ) {
            panel.state = before
            val x = panel.dp(290).toFloat()
            val y = panel.dp(30).toFloat()
            val down = MotionEvent.obtain(0L, 1L, MotionEvent.ACTION_DOWN, x, y, 0)
            panel.onTouchEvent(down)
            down.recycle()
            panel.state = after
            val up = MotionEvent.obtain(0L, 2L, MotionEvent.ACTION_UP, x, y, 0)
            panel.onTouchEvent(up)
            up.recycle()
        }
        val active = PanelState(like = offer)
        tap(active, PanelState(like = offer.copy(key = "other")))
        tap(active, active.copy(paused = true))
        tap(active, active.copy(done = true))
        tap(PanelState(), PanelState())
        for (status in LikeStatus.entries.filterNot { it.actionable }) {
            val disabled = PanelState(like = offer.copy(status = status))
            tap(disabled, disabled)
        }
        assertEquals(emptyList<Int>(), actions)
        tap(active, active)
        val manual = PanelState(like = offer.copy(status = LikeStatus.MANUAL))
        tap(active, manual)
        tap(manual, manual)
        assertEquals(listOf(4, 4), actions)
    }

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
