package com.tide.watch.service

import com.tide.watch.engine.Playback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoProbeTest {
    @Test
    fun sampleIdsAreTaskLocalAndDoNotLogKeys() {
        val p = VideoProbe()
        assertEquals("start=1 item=1 origin=search cover=133 resumed=false", p.start(true, "secret", 133, false))
        assertTrue(p.start(true, "secret", null, true).contains("item=1 "))
        assertTrue(p.start(false, "other", null, false).contains("item=3 origin=feed"))
        assertTrue(p.start(false, null, null, true).contains("item=0 "))
    }

    @Test
    fun avoidsLoggingEveryTickAndCapturesLateProgress() {
        val p = VideoProbe()
        p.start(false, "a", null, false)

        fun sample(time: Playback?) = p.sample(time, null, 0, false, false, "unknown")
        assertTrue(sample(null)!!.contains("clock=false"))
        assertTrue(sample(Playback(1, 22))!!.contains("total=22 clock=true"))
        assertNull(sample(Playback(2, 22)))
        assertEquals("end=1 reason=target", p.end("target"))
    }
}
