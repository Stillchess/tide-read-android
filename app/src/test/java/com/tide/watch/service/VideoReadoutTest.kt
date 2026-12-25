package com.tide.watch.service

import com.tide.watch.engine.Playback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoReadoutTest {
    @Test
    fun durationSourcesRemainDistinct() {
        assertEquals(72, VideoReadout.cover(setOf("视频", "01:12")))
        assertEquals(72, VideoReadout.cover(setOf("视频时长1分12秒")))
        assertEquals(22, VideoReadout.cover(setOf("视频笔记，时长：00:22，打开播放")))
        assertNull(VideoReadout.cover(setOf("视频时长00:22，时长01:12")))
        assertNull(VideoReadout.cover(setOf("01:12", "02:12")))
        assertNull(VideoReadout.cover(setOf("发布于 12:20")))
        assertEquals("封面总长 01:12", VideoReadout.display(null, null, null, 72, true, 7))
        assertEquals("总时长未知", VideoReadout.display(null, null, null, null, true, 7))
        assertEquals("00:03/01:10", VideoReadout.display(Playback(3, 70), null, 70, 72, true, 7))
    }
}
