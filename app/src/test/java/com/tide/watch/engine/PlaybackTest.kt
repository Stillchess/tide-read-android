package com.tide.watch.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackTest {
    @Test
    fun playerFormats() {
        assertEquals(Playback(9, 62), PlayerTime.read(listOf("播放进度：00:09／01:02")))
        assertEquals(Playback(30, 3601), PlayerTime.read(emptyList(), listOf("00:30", "01:00:01")))
        assertEquals(Playback(null, 65), PlayerTime.read(listOf("总时长 01:05")))
    }

    @Test
    fun rejectAmbiguousOrInvalid() {
        assertNull(PlayerTime.read(listOf("17:30", "00:20", "50%")))
        assertNull(PlayerTime.read(listOf("00:01/01:00", "总时长 02:00")))
        assertNull(PlayerTime.read(listOf("00:20/00:10")))
        assertNull(PlayerTime.read(listOf("00:20/00:60")))
    }

    @Test
    fun requiresObservedEnd() {
        val tracker = PlaybackTracker(5)
        assertNull(tracker.result(Playback(0, 6), 0))
        assertNull(tracker.result(Playback(5, 6), 5))
        assertEquals("已播放到结尾", tracker.result(Playback(6, 6), 6))
    }

    @Test
    fun missingAndFrozen() {
        assertEquals("进度不可读，未确认播完", PlaybackTracker(5).result(null, 5))
        val tracker = PlaybackTracker(5)
        assertNull(tracker.result(Playback(2, 8), 0))
        assertEquals("进度未更新，未确认播完", tracker.result(Playback(2, 8), 10))
    }

    @Test
    fun rangeWithoutClock() {
        val tracker = PlaybackTracker(5)
        assertNull(tracker.result(null, 0, 0.1f))
        assertNull(tracker.result(null, 6, 0.97f))
        assertEquals("已播放到结尾", tracker.result(null, 7, 0.01f))
        val frozen = PlaybackTracker(5)
        assertNull(frozen.result(null, 0, 1f))
        assertEquals("进度未更新，未确认播完", frozen.result(null, 12, 1f))
    }
}
