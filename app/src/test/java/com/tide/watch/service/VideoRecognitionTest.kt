package com.tide.watch.service

import com.tide.watch.engine.Playback
import com.tide.watch.engine.PlayerTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoRecognitionTest {
    @Test
    fun coverFormats() {
        for (label in listOf("02:13", "2分13秒", "2 分 13 秒", "视频时长 2分钟13秒", "视频，02：13", "▶ 02:13")) {
            assertEquals(label, 133, VideoReadout.cover(setOf(label)))
        }
        assertEquals(3805, VideoReadout.cover(setOf("1小时3分25秒")))
        assertEquals(3805, VideoReadout.cover(setOf("1:03:25")))
    }

    @Test
    fun rejectsUnrelatedAmbiguousAndMalformedValues() {
        val invalid = listOf("发布于 12:20", "评论于 00:30", "2分60秒", "1:65:00", "00:00", "12秒前", "时长1分20秒，时长01:30")
        for (label in invalid) {
            assertNull(label, VideoReadout.cover(setOf(label)))
        }
        assertNull(PlayerTime.read(listOf("00:35", "02:13")))
        assertNull(PlayerTime.read(listOf("视频进度 2分30秒/1分10秒")))
        assertNull(PlayerTime.read(listOf("已播放 35秒，共2分13秒", "视频时长 2分30秒")))
        assertNull(PlayerTime.read(listOf("昨天 00:35/02:13")))
    }

    @Test
    fun clocksFromExplicitLabelsAndPlayerControls() {
        val expected = Playback(35, 133)
        val examples = listOf("已播放35秒，共2分13秒", "00:35／02:13", "播放进度 00:35 / 02:13", "已播放 35 秒，总时长 02:13")
        for (label in examples) {
            assertEquals(label, expected, PlayerTime.read(listOf(label)))
        }
        assertEquals(expected, PlayerTime.read(listOf("已播放35秒", "视频时长：2分13秒")))
        assertEquals(expected, PlayerTime.read(emptyList(), listOf("00:35", "/02:13")))
        assertEquals(Playback(null, 133), PlayerTime.read(listOf("总时长：02:13")))
    }

    @Test
    fun sameWindowAloneCannotRestoreAnotherVideo() {
        val cache = VideoCoverCache()
        val caption = VideoCoverCache.caption(setOf("视频笔记，山里散步的第一个清晨"))
        assertNull(VideoCoverCache.caption(setOf("作者名字很长而且没有视频标题")))
        cache.remember(23, caption, 133)
        assertEquals(133, cache.restore(23, caption))
        assertNull(cache.restore(23, "另一个视频"))
        assertNull(cache.restore(23, caption))
        cache.remember(23, caption, 133)
        assertNull(cache.restore(24, caption))
        cache.remember(23, null, 133)
        assertNull(cache.restore(23, null))
        cache.remember(23, caption, 133)
        cache.clear()
        assertNull(cache.restore(23, caption))
    }
}
