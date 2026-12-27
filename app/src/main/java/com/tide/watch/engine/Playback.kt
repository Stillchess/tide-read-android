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
    private const val CLOCK = """(?:\d{1,2}:)?\d{1,2}:[0-5]\d"""
    private const val UNITS = """(?:\d{1,2}(?:小时|时))?(?:\d{1,3}分(?:钟)?)?\d{1,3}秒"""
    private const val TIME = "($CLOCK|$UNITS)"
    private const val PREFIX = "(?:视频进度|播放进度|当前播放|已播放|当前时间|播放)"
    private val pair = Regex("""$PREFIX?[:, ]*$TIME\s*(?:/|of|,? *(?:共|总时长):?)\s*$TIME(?: *进度条)?""")
    private val duration = Regex("""(?:视频时长|总时长|时长|共)[: ]*$TIME""")
    private val current = Regex("""$PREFIX[: ]*$TIME""")
    private val single = Regex(TIME)
    private val unitFields = Regex("""(?:(\d{1,2})(?:小时|时))?(?:(\d{1,3})分(?:钟)?)?(\d{1,3})秒""")
    private val badge = Regex("""(?:视频(?:时长)?[, :]*|▶ *)?$TIME""")
    private val embedded = Regex("""(?:视频时长|总时长|时长)[,: ]*$TIME(?![\d:])""")
    private val spaces = Regex("""\s+""")
    private val unitSpace = Regex("""(?<=\d) (?=[小时分钟秒])|(?<=[时分钟]) (?=\d)""")

    private fun normalize(raw: String): String {
        val text = raw.trim().replace('：', ':').replace('／', '/').replace('，', ',')
        return if (text.any { it.isWhitespace() }) text.replace(spaces, " ").replace(unitSpace, "") else text
    }

    private fun seconds(raw: String): Int? {
        if (':' !in raw) {
            val fields = unitFields.matchEntire(raw)?.groupValues ?: return null
            val hours = fields[1].toIntOrNull() ?: 0
            val minutes = fields[2].toIntOrNull() ?: 0
            val seconds = fields[3].toInt()
            if (fields[1].isNotEmpty() && minutes >= 60) return null
            if ((fields[1].isNotEmpty() || fields[2].isNotEmpty()) && seconds >= 60) return null
            return (hours * 60 + minutes) * 60 + seconds
        }
        val parts = raw.split(':').map { it.toInt() }
        if (parts.size == 3 && parts[1] >= 60) return null
        return parts.fold(0) { sum, part -> sum * 60 + part }
    }

    fun cover(labels: Set<String>): Int? {
        val found = mutableSetOf<Int>()
        for (label in labels) {
            if (label.none { it == ':' || it == '：' || it == '秒' }) continue
            val text = normalize(label)
            badge.matchEntire(text)?.let { found.add(seconds(it.groupValues[1]) ?: return null) }
            for (match in embedded.findAll(text)) found.add(seconds(match.groupValues[1]) ?: return null)
        }
        return found.singleOrNull()?.takeIf { it > 0 }
    }

    fun read(
        labels: Collection<String>,
        controls: List<String> = emptyList(),
    ): Playback? {
        val totals = mutableSetOf<Int>()
        val positions = mutableSetOf<Int>()
        for (label in labels) {
            if (label.none { it == ':' || it == '：' || it == '秒' }) continue
            val value = normalize(label)
            if ("时长" in value) {
                for (hint in embedded.findAll(value)) totals.add(seconds(hint.groupValues[1]) ?: return null)
            }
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
