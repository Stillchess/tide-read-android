package com.tide.watch.engine

import com.tide.watch.domain.WatchConfig
import java.time.LocalTime
import kotlin.random.Random

internal enum class Gate { OPEN, QUIET }

internal enum class Source { SEARCH, TOPIC, AUTHOR, FEED }

internal class Strategy(private val config: WatchConfig, private val random: Random) {
    private val start = LocalTime.parse(config.quietStart)
    private val end = LocalTime.parse(config.quietEnd)

    fun gate(now: LocalTime): Gate {
        val quiet = if (start > end) now >= start || now < end else now >= start && now < end
        return if (config.quiet && quiet) Gate.QUIET else Gate.OPEN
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
