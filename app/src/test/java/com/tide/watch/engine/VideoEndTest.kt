package com.tide.watch.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoEndTest {
    @Test
    fun clockLoopsOnlyAfterProgressNearEnd() {
        val tracker = PlaybackTracker(120)
        assertNull(tracker.result(Playback(18, 20), 1))
        assertNull(tracker.result(Playback(19, 20), 2))
        assertEquals("已播放到结尾", tracker.result(Playback(0, 20), 3))
        val rewind = PlaybackTracker(120)
        assertNull(rewind.result(Playback(8, 20), 1))
        assertEquals("进度回退，未确认播完", rewind.result(Playback(0, 20), 2))
    }
}
