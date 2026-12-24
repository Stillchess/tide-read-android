package com.tide.watch.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlbumSwipeTest {
    @Test
    fun repeatedFirstOfEightUsesConsoleRow() {
        assertEquals(912, AlbumSwipe.row(1 to 8, 1 to 8, 1080, 2400))
    }

    @Test
    fun neverSwipeOnUncertainOrFinalPage() {
        assertNull(AlbumSwipe.row(null, 1 to 8, 1080, 2400))
        assertNull(AlbumSwipe.row(1 to 8, 2 to 8, 1080, 2400))
        assertNull(AlbumSwipe.row(1 to 8, 1 to 9, 1080, 2400))
        assertNull(AlbumSwipe.row(8 to 8, 8 to 8, 1080, 2400))
        assertNull(AlbumSwipe.row(1 to 1, 1 to 1, 1080, 2400))
    }
}
