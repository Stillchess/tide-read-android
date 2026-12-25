package com.tide.watch.engine

import com.tide.watch.domain.WatchConfig
import java.time.LocalTime
import java.util.concurrent.TimeUnit
import kotlin.random.Random

internal data class Usage(
    val dailySeconds: Long = 0,
    val hourlySeconds: Long = 0,
    val swipes: Int = 0,
    val continuousSeconds: Long = 0,
)

internal enum class Gate { OPEN, LIMIT, REST, QUIET }

internal enum class Source { SEARCH, TOPIC, AUTHOR, FEED }

internal class Strategy(private val config: WatchConfig, private val random: Random) {
    private val start = LocalTime.parse(config.quietStart)
    private val end = LocalTime.parse(config.quietEnd)

    fun gate(
        now: LocalTime,
        usage: Usage,
    ): Gate {
        val quiet = if (start > end) now >= start || now < end else now >= start && now < end
        return when {
            usage.swipes >= config.dailySwipeLimit -> Gate.LIMIT
            usage.dailySeconds >= seconds(config.dailyWatchLimitMin) -> Gate.LIMIT
            usage.hourlySeconds >= seconds(config.hourlyLimitMin) -> Gate.LIMIT
            config.quiet && quiet -> Gate.QUIET
            usage.continuousSeconds >= seconds(config.restEveryMin) -> Gate.REST
            else -> Gate.OPEN
        }
    }

    val videoCap = config.videoCap
    val commentMs = config.commentMs
    val mode = config.mode
    val videoShare = config.videoShare
    val videoPercent = config.videoPercent
    val imagePercent = config.imagePercent
    val commentDepth = config.commentDepth
    val fullVideo = config.fullVideo
    val allImages = config.allImages

    fun preferredMedia(): DetailKind =
        when (mode) {
            1 -> DetailKind.VIDEO
            2 -> DetailKind.IMAGE
            else -> if (random.nextInt(100) < videoShare) DetailKind.VIDEO else DetailKind.IMAGE
        }

    fun videoSeconds(): Int {
        val min = maxOf(config.videoStayMinSec, config.videoMinWatchSec)
        return random.nextInt(min, config.videoStayMaxSec + 1)
    }

    fun imageSeconds() = random.nextInt(config.imagePageStayMinSec, config.imagePageStayMaxSec + 1)

    fun pages() = random.nextInt(1, config.imageMaxPages + 1)

    fun interval() = random.nextDouble(config.swipeIntervalMinSec, config.swipeIntervalMaxSec)

    fun source() = Source.entries[pick(config.sourceWeights)]

    fun content() = if (pick(config.contentTypeWeights) == 0) Screen.VIDEO else Screen.IMAGE

    private fun pick(weights: List<Int>): Int {
        require(weights.all { it >= 0 } && weights.sum() > 0)
        var ticket = random.nextInt(weights.sum())
        return weights.indices.first { i ->
            ticket -= weights[i]
            ticket < 0
        }
    }

    private fun seconds(minutes: Int) = TimeUnit.MINUTES.toSeconds(minutes.toLong())
}

internal class KeywordRotation {
    private val last = mutableMapOf<String, Long>()

    fun next(
        words: List<String>,
        now: Long,
    ): String? {
        val word =
            words.distinct().firstOrNull {
                val time = last[it]
                it.isNotBlank() && (time == null || now - time >= COOLDOWN)
            }
        if (word != null) last[word] = now
        return word
    }

    private companion object {
        const val COOLDOWN = 1_800_000L
    }
}
