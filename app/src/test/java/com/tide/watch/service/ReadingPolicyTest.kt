package com.tide.watch.service

import com.tide.watch.engine.DetailKind
import org.junit.Assert.*
import org.junit.Test

class ReadingPolicyTest {
    @Test
    fun commentAnchorAndResponsesOverrideLongBody() {
        val long = setOf("长".repeat(80))
        assertTrue(ReadingPolicy.body(long, null))
        assertTrue(ReadingPolicy.body(long, 0.8f))
        assertFalse(ReadingPolicy.body(long, 0.5f))
        assertFalse(ReadingPolicy.body(long + "回复", 0.9f))
    }

    @Test
    fun conflictingHintsRemainUnknown() {
        assertEquals(DetailKind.UNKNOWN, ReadingPolicy.media(setOf("图文", "视频")))
        assertEquals(DetailKind.VIDEO, ReadingPolicy.media(setOf("01:23")))
        assertEquals(DetailKind.IMAGE, ReadingPolicy.media(setOf("多张图片")))
    }
}
