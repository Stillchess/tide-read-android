package com.tide.watch.service

import android.content.SharedPreferences
import com.tide.watch.domain.WatchConfig
import java.time.Clock
import java.time.LocalDate

internal enum class ActionType(val title: String) { LIKE("点赞"), SAVE("收藏") }

internal data class DailyActions(
    val date: String,
    val likes: Int = 0,
    val saves: Int = 0,
    val last: Long = 0,
    val unknownLikes: Int = 0,
    val unknownSaves: Int = 0,
    val interval: Int = 0,
) {
    fun summary() = "likes=$likes,saves=$saves,unknownLikes=$unknownLikes,unknownSaves=$unknownSaves,last=$last"

    fun on(day: String) = if (day == date) this else DailyActions(day, last = last, interval = interval)

    fun confirmed(
        action: ActionType,
        now: Long,
    ) = if (action == ActionType.LIKE) copy(likes = likes + 1, last = now) else copy(saves = saves + 1, last = now)
}

internal class InteractionLedger(
    private val prefs: SharedPreferences,
    private val clock: Clock = Clock.systemDefaultZone(),
) {
    fun today(): DailyActions =
        DailyActions(
            prefs.getString("day", "").orEmpty(),
            prefs.getInt("todayLikes", 0),
            prefs.getInt("todayCollects", 0),
            prefs.getLong("lastInteractionAt", 0L),
            prefs.getInt("unknownLikes", 0),
            prefs.getInt("unknownSaves", 0),
            prefs.getInt("interval", 0),
        ).on(LocalDate.now(clock).toString())

    fun reserveOrUsed(key: String) = prefs.contains("used:$key")

    fun pending(key: String) = prefs.contains("unknown:$key")

    // Reserve immediately on dispatch. Cancellation during the settle delay leaves the budget charged.
    fun reserve(
        action: ActionType,
        key: String,
        interval: Int = 0,
    ) {
        val name = "unknown:$key"
        if (prefs.contains(name) || prefs.contains("used:$key")) return
        val day = today()
        val next =
            if (action == ActionType.LIKE) {
                day.copy(unknownLikes = day.unknownLikes + 1)
            } else {
                day.copy(unknownSaves = day.unknownSaves + 1)
            }
        write(next.copy(last = clock.millis(), interval = interval), prefs.edit().putString("unknown:$key", day.date))
    }

    fun resolve(
        action: ActionType,
        key: String,
    ) {
        val day = today()
        val name = "unknown:$key"
        if (!prefs.contains(name)) return
        val used = "used:$key"
        val date = prefs.getString(name, null) ?: return
        val next =
            when {
                date != day.date -> day
                action == ActionType.LIKE -> day.copy(unknownLikes = (day.unknownLikes - 1).coerceAtLeast(0))
                else -> day.copy(unknownSaves = (day.unknownSaves - 1).coerceAtLeast(0))
            }
        val now = clock.millis()
        write(
            if (date == day.date) next.confirmed(action, now) else next.copy(last = now),
            prefs.edit().remove(name).putString(used, date),
        )
    }

    private fun write(
        next: DailyActions,
        editor: SharedPreferences.Editor = prefs.edit(),
    ) {
        editor.putString("day", next.date)
            .putInt("todayLikes", next.likes).putInt("todayCollects", next.saves)
            .putInt("unknownLikes", next.unknownLikes).putInt("unknownSaves", next.unknownSaves)
            .putInt("interval", next.interval).putLong("lastInteractionAt", next.last).apply()
    }
}

@Suppress("MagicNumber")
internal class InteractionPolicy(private val config: WatchConfig) {
    private val rules = config.interactions
    private val relevance = Relevance(config.track, rules)

    fun interval(random: kotlin.random.Random): Int {
        val low = rules.cooldown.coerceIn(10, 300)
        val high = rules.cooldownMax.coerceIn(low, 300)
        return if (low == high) low else random.nextInt(low, high + 1)
    }

    fun match(
        cover: Set<String>,
        detail: Set<String>,
    ) = relevance.match(cover, detail)

    fun blocked(
        dwell: Long,
        matched: Boolean,
        daily: DailyActions,
        now: Long,
    ): String? =
        when {
            !rules.unlocked -> "LOCKED"
            !config.likeEnabled && !config.favoriteEnabled -> "ALL_DISABLED"
            rules.fiveSeconds && dwell < 5000L -> "SHORT_DWELL"
            rules.requireMatch && !matched -> "NO_MATCH"
            daily.last > 0 && now - daily.last < (
                daily.interval.takeIf {
                    it > 0
                } ?: rules.cooldown
            ).coerceAtLeast(10) * 1000L -> "COOLDOWN"
            else -> null
        }

    fun rejection(
        action: ActionType,
        daily: DailyActions,
        draw: () -> Int,
    ): String? {
        val like = action == ActionType.LIKE
        val enabled = if (like) config.likeEnabled else config.favoriteEnabled
        val quota =
            if (like) {
                daily.likes + daily.unknownLikes < rules.likeLimit
            } else {
                daily.saves + daily.unknownSaves < rules.favoriteLimit
            }
        val probability = if (like) rules.likePercent else rules.favoritePercent
        return when {
            !rules.unlocked -> "LOCKED"
            !enabled -> "DISABLED"
            !quota -> "DAILY_CAP"
            rules.automatic && !rules.direct && draw() >= probability.coerceIn(0, 100) -> "DRAW_MISS"
            else -> null
        }
    }
}
