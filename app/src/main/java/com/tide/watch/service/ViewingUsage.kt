package com.tide.watch.service

import android.content.SharedPreferences
import com.tide.watch.domain.WatchConfig
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/** Only count measured viewing time. Pauses and time outside the reader do not consume the budget. */
internal class ViewingUsage(private val prefs: SharedPreferences) {
    private var day = prefs.getLong("day", -1L)
    private var hour = prefs.getLong("hour", -1L)
    private var daily = prefs.getLong("daily", 0)
    private var hourly = prefs.getLong("hourly", 0)
    private var last = 0L
    private var saved = 0L

    fun sample(
        total: Long,
        now: ZonedDateTime = ZonedDateTime.now(),
    ) {
        val currentDay = now.toLocalDate().toEpochDay()
        val currentHour = now.withMinute(0).withSecond(0).withNano(0).toEpochSecond()
        if (currentDay != day) {
            daily = 0
            day = currentDay
        }
        if (currentHour != hour) {
            hourly = 0
            hour = currentHour
        }
        val delta = (total - last).coerceAtLeast(0)
        daily += delta
        hourly += delta
        last = total
        if (total - saved >= SAVE_INTERVAL) flush()
    }

    fun limit(config: WatchConfig): String? =
        when {
            !config.limits -> null
            daily >= TimeUnit.HOURS.toMillis(config.dailyHours.toLong()) -> "已达每日观看上限"
            hourly >= TimeUnit.MINUTES.toMillis(config.hourlyMinutes.toLong()) -> "已达每小时观看上限"
            else -> null
        }

    fun flush() {
        prefs.edit().putLong("day", day).putLong("hour", hour).putLong("daily", daily).putLong("hourly", hourly).apply()
        saved = last
    }

    private companion object {
        const val SAVE_INTERVAL = 15000L
    }
}
