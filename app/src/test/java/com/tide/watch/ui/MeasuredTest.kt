package com.tide.watch.ui

import com.tide.watch.data.TaskEntity
import com.tide.watch.domain.day
import com.tide.watch.domain.elapsed
import com.tide.watch.domain.measured
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneId

internal class MeasuredTest {
    @Test
    fun dayBoundaryAndDemoExclusion() {
        val zone = ZoneId.of("Asia/Shanghai")
        val day = LocalDate.of(2026, 12, 22)
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val real = TaskEntity(1, start, "完成", start + 12000, false, 12, 4)
        val rows = listOf(real, real.copy(id = 2, demo = true), real.copy(id = 3, started = start - 1))
        val result = rows.day(day, zone).measured()
        assertEquals(4, result.swipes)
        assertEquals("00:00:12", elapsed(result.seconds))
        assertEquals("3.0 s", result.average)
        assertEquals("—", rows.day(day.plusDays(1), zone).measured().average)
    }
}
