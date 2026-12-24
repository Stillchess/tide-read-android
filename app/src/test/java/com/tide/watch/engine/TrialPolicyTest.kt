package com.tide.watch.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

internal class TrialPolicyTest {
    @Test
    fun ambiguityDoesNotStartPlaybackOrTurn() {
        val labels = setOf("1/4")
        assertEquals(DetailKind.UNKNOWN, TrialPolicy.kind(labels, true, true))
        assertEquals(DetailKind.IMAGE, TrialPolicy.kind(labels, true, false))
        assertEquals(DetailKind.VIDEO, TrialPolicy.kind(labels, false, true))
        assertEquals(DetailKind.UNKNOWN, TrialPolicy.kind(setOf("8/3"), true, false))
    }

    @Test
    fun filterCardsBeforeOpening() {
        assertFalse(TrialPolicy.candidate(setOf("直播中"), emptyList()))
        assertFalse(TrialPolicy.candidate(setOf("收纳测评"), listOf("测评")))
        assertEquals(2 to 6, TrialPolicy.imageIndex(setOf("2 / 6")))
    }

    @Test
    fun twoColumnCoverRejectsSmallButtonsAndFullWidthContainers() {
        assertEquals(true, TrialPolicy.coverShape(521, 862, 1080, 2400))
        assertFalse(TrialPolicy.coverShape(1080, 862, 1080, 2400))
        assertFalse(TrialPolicy.coverShape(521, 110, 1080, 2400))
        assertFalse(TrialPolicy.coverShape(90, 90, 1080, 2400))
    }

    @Test
    fun cardFilterDistinguishesMissingTargetFromExcludedWords() {
        val labels = setOf("家居收纳实用方法")
        assertEquals("READY", TrialPolicy.rejection(true, true, true, labels, listOf("")))
        assertEquals("NO_TARGET", TrialPolicy.rejection(true, false, true, labels, emptyList()))
        assertEquals("EXCLUDED_WORD", TrialPolicy.rejection(true, true, true, labels, listOf("收纳")))
        assertEquals("EXCLUDED_TYPE", TrialPolicy.rejection(true, true, true, labels + "广告", emptyList()))
    }

    @Test
    fun embeddedPageFormats() {
        for (label in listOf("相册 2／6 张", "第 2 张，共 6 张", "图片 2 of 6", "2 / 6")) {
            assertEquals(2 to 6, TrialPolicy.imageIndex(setOf(label)))
        }
        assertEquals(null, TrialPolicy.imageIndex(setOf("0/5", "6/4", "2026/12/23")))
        assertEquals(null, TrialPolicy.imageIndex(setOf("1/3", "2/3")))
        assertEquals(DetailKind.VIDEO, TrialPolicy.kind(setOf("暂停播放"), false, false))
        assertEquals(DetailKind.UNKNOWN, TrialPolicy.kind(setOf("1/4", "播放"), true, false))
    }

    @Test
    fun k60MergedCoverAvoidsClippedRowsAndControls() {
        assertEquals(true, TrialPolicy.mergedCover(521, 862, 1080, 2400, 324))
        assertEquals(true, TrialPolicy.mergedCover(521, 917, 1080, 2400, 1199))
        assertFalse(TrialPolicy.mergedCover(521, 111, 1080, 2400, 2129))
        assertFalse(TrialPolicy.mergedCover(521, 862, 1080, 2400, 0))
        assertFalse(TrialPolicy.mergedCover(521, 600, 1080, 2400, 1600))
    }

    @Test
    fun k60CountDescriptionWorksWithoutScrollablePager() {
        val labels = setOf("第 1 张，共 6 张", "12/24")
        assertEquals(1 to 6, TrialPolicy.explicitIndex(labels))
        assertEquals(DetailKind.IMAGE, TrialPolicy.kind(labels, false, false))
        assertEquals(DetailKind.UNKNOWN, TrialPolicy.kind(setOf("12/24"), false, false))
        assertEquals(DetailKind.UNKNOWN, TrialPolicy.kind(setOf("第 7 张，共 6 张"), false, false))
        assertEquals(DetailKind.UNKNOWN, TrialPolicy.kind(labels, false, true))
    }
}
