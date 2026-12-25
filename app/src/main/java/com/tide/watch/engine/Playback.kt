package com.tide.watch.engine

internal data class Playback(val elapsed: Int?, val total: Int) {
    fun display(): String = (elapsed?.let { clock(it) + "/" } ?: "总长 ") + clock(total)

    private fun clock(value: Int): String {
        val minutes = value / 60
        val seconds = (value % 60).toString().padStart(2, '0')
        return if (minutes < 60) {
            "${minutes.toString().padStart(2, '0')}:$seconds"
        } else {
            "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}:$seconds"
        }
    }
}

internal object PlayerTime {
    private const val TIME = """((?:\d{1,2}:)?\d{1,2}:[0-5]\d)"""
    private val pair = Regex("""(?:视频进度|播放进度|当前播放|已播放|当前时间)?[ :]*$TIME\s*(?:/|of|[, ]*共|[, ]+总时长:?)\s*$TIME""")
    private val duration = Regex("""(?:视频时长|总时长|时长|共)[: ]*$TIME""")
    private val current = Regex("""(?:已播放|当前时间|播放进度)[: ]*$TIME""")
    private val single = Regex(TIME)

    private fun seconds(raw: String): Int? {
        val parts = raw.split(':').map { it.toInt() }
        if (parts.size == 3 && parts[1] >= 60) return null
        return parts.fold(0) { sum, part -> sum * 60 + part }
    }

    fun read(
        labels: Collection<String>,
        controls: List<String> = emptyList(),
    ): Playback? {
        val totals = mutableSetOf<Int>()
        val positions = mutableSetOf<Int>()
        for (label in labels) {
            val value = label.trim().replace('：', ':').replace('／', '/').replace('，', ',')
            PhonePolicy.duration(value)?.let { totals.add(it) }
            pair.matchEntire(value)?.let {
                positions.add(seconds(it.groupValues[1]) ?: return null)
                totals.add(seconds(it.groupValues[2]) ?: return null)
            }
            duration.matchEntire(value)?.let { totals.add(seconds(it.groupValues[1]) ?: return null) }
            current.matchEntire(value)?.let { positions.add(seconds(it.groupValues[1]) ?: return null) }
        }
        val clocks =
            controls.map {
                it.trim().trimStart(
                    '/',
                    '／',
                ).trim().replace('：', ':')
            }.filter { single.matches(it) }
        if (clocks.size == 2) {
            positions.add(seconds(clocks.first()) ?: return null)
            totals.add(seconds(clocks.last()) ?: return null)
        }
        val total = totals.singleOrNull() ?: return null
        val position = positions.singleOrNull()
        if (total <= 0 || positions.size > 1 || (position ?: 0) > total) return null
        return Playback(position, total)
    }
}

internal class PlaybackTracker(private val fallback: Int) {
    private var last: Int? = null
    private var duration: Int? = null
    private var changed = 0

    private var ratio: Float? = null
    private var advanced = false

    private fun trackRange(
        value: Float?,
        ticks: Int,
    ): String? {
        val previous = ratio
        if (value != null && value != previous) {
            if (previous != null) {
                if (value > previous) advanced = true
                if (advanced && (value == 1f || (previous >= END && value <= START))) return "已播放到结尾"
                if (value < previous) return "进度回退，未确认播完"
            }
            ratio = value
            changed = ticks
        }
        return if (ticks - changed >= STALL) "进度未更新，未确认播完" else null
    }

    fun result(
        time: Playback?,
        ticks: Int,
        fraction: Float? = null,
    ): String? {
        if (time != null && duration != null && duration != time.total) return "视频时长变化，未确认播完"
        if (time != null) duration = time.total
        val now = time?.elapsed
        if (last == null && now == null && (fraction != null || ratio != null)) return trackRange(fraction, ticks)
        val previous = last
        if (now != null && previous != null && now < previous) {
            if (advanced && previous >= time.total * END && now <= time.total * START) return "已播放到结尾"
            return "进度回退，未确认播完"
        }
        if (now != null && now != previous) {
            if (previous != null && now > previous) advanced = true
            if (previous != null && now == time.total) return "已播放到结尾"
            last = now
            changed = ticks
        }
        return when {
            last == null && ticks >= fallback -> "进度不可读，未确认播完"
            last != null && ticks - changed >= STALL -> "进度未更新，未确认播完"
            else -> null
        }
    }

    private companion object {
        const val END = 0.95f
        const val START = 0.1f
        const val STALL = 10
    }
}
