package com.tide.watch.domain

import com.tide.watch.data.TaskEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

internal data class Measured(
    val seconds: Long = 0,
    val swipes: Int = 0,
    val tasks: Int = 0,
) {
    val average: String
        get() = if (swipes == 0) "—" else String.format(Locale.ROOT, "%.1f s", seconds.toDouble() / swipes)
}

internal fun List<TaskEntity>.measured(): Measured {
    val rows = filterNot { it.demo }
    return Measured(rows.sumOf { it.watchSeconds }, rows.sumOf { it.swipes }, rows.size)
}

internal fun List<TaskEntity>.day(
    date: LocalDate,
    zone: ZoneId = ZoneId.systemDefault(),
) = filter { !it.demo && Instant.ofEpochMilli(it.started).atZone(zone).toLocalDate() == date }

internal fun elapsed(seconds: Long): String {
    val minutes = seconds / SECONDS
    return "%02d:%02d:%02d".format(Locale.ROOT, minutes / SECONDS, minutes % SECONDS, seconds % SECONDS)
}

private const val SECONDS = 60
