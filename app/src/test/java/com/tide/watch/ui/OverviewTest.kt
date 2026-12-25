package com.tide.watch.ui
import com.tide.watch.navigation.Page
import com.tide.watch.ui.screens.duration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

internal class OverviewTest {
    @Test
    fun watchDuration() {
        assertEquals("2h14m", duration(134))
        assertEquals("5h30m", duration(330))
        assertEquals("0h0m", duration(0))
    }

    @Test
    fun phoneRoutes() {
        assertEquals(15, Page.entries.size)
        assertEquals(listOf("首页", "策略", "日志", "设置"), Page.entries.map { it.tab }.filter { it.isNotEmpty() })
    }
}
