package com.tide.watch.service

import com.tide.watch.engine.Playback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoIdentityTest {
    @Test
    fun delayedInitialCaptionDoesNotEndPlaybackAtThreeSeconds() {
        val identity = VideoIdentity(1)
        assertFalse(identity.changedAfterLoad(1, 1))
        assertFalse(identity.changedAfterLoad(2, 2))
        assertFalse(identity.changedAfterLoad(2, 3))
        assertFalse(identity.changedAfterLoad(2, 4))
        assertFalse(identity.changedAfterLoad(3, 5))
        assertTrue(identity.changedAfterLoad(3, 6))
    }

    @Test
    fun changingVideoInSameWindow() {
        val state = VideoIdentity(1)
        assertFalse(state.changed(2))
        assertFalse(state.changed(null))
        assertFalse(state.changed(2))
        assertTrue(state.changed(2))
        assertFalse(state.changed(2))
        assertEquals(Playback(8, 72), VideoIdentity.clock(listOf("已播放8秒，共1分12秒")))
        assertEquals(Playback(8, 72), VideoIdentity.clock(listOf("播放 00:08／01:12 进度条")))
    }
}
