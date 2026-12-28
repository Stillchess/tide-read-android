package com.tide.watch.domain

import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

// One optional user-selected plain text file. Never open archives or resolve remote references.
internal class TopicPack(folder: File) {
    private val file = File(folder, "tide-topics.tsv")
    private val staging = File(folder, "tide-topics.tmp")

    fun load(): List<TrackSlice> =
        synchronized(lock) {
            try {
                // A previously installed pack can predate a newly bundled topic.
                file.inputStream().use { parseBytes(limited(it), installed = true) }
            } catch (_: java.io.FileNotFoundException) {
                emptyList()
            }
        }

    fun replace(input: InputStream): List<TrackSlice> {
        val bytes = limited(input)
        val topics = parseBytes(bytes)
        synchronized(lock) {
            try {
                staging.outputStream().use {
                    it.write(bytes)
                    it.fd.sync()
                }
                Files.move(
                    staging.toPath(),
                    file.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
                changes.value++
            } finally {
                Files.deleteIfExists(staging.toPath())
            }
        }
        return topics
    }

    fun clear() =
        synchronized(lock) {
            Files.deleteIfExists(staging.toPath())
            Files.deleteIfExists(file.toPath())
            changes.value++
        }

    companion object {
        const val LIMIT = 128 * 1024
        private const val MAX_ROWS = 512
        private const val MAX_TERMS = 16
        private const val MAX_LENGTH = 32
        private val lock = Any()
        private val changes = kotlinx.coroutines.flow.MutableStateFlow(0)
        val revision: kotlinx.coroutines.flow.StateFlow<Int> = changes
        private val codes by lazy { TrackKnowledge.rows("industries").map { it.first() }.toSet() }
        private val valid = Regex("[\\p{L}\\p{N}][\\p{L}\\p{N}+#·.-]{1,31}")

        private fun limited(input: InputStream): ByteArray {
            val data = ByteArray(LIMIT + 1)
            var offset = 0
            while (offset <= LIMIT) {
                val read = input.read(data, offset, data.size - offset)
                if (read < 0) break
                require(read > 0)
                offset += read
            }
            require(offset <= LIMIT) { "补充包不能超过 128 KiB" }
            return data.copyOf(offset)
        }

        fun parse(input: InputStream) = parseBytes(limited(input))

        private fun parseBytes(
            bytes: ByteArray,
            installed: Boolean = false,
        ): List<TrackSlice> {
            val names = mutableSetOf<String>()
            if (!installed) TrackKnowledge.topics.mapTo(names) { TrackKnowledge.normalize(it.name) }
            val result = mutableListOf<TrackSlice>()
            val text = bytes.decodeToString(throwOnInvalidSequence = true).removePrefix("\uFEFF")
            for ((index, line) in text.lineSequence().withIndex()) {
                if (line.isBlank()) continue
                require(result.size < MAX_ROWS) { "最多导入 512 个赛道" }
                val columns = line.split('\t', limit = 4)
                require(columns.size == 3) { "第 ${index + 1} 行需要三列" }
                val (code, name, terms) = columns
                val related = terms.split(' ', limit = MAX_TERMS + 1)
                require(
                    code in codes && valid.matches(name) && name.length <= MAX_LENGTH &&
                        TrackKnowledge.normalize(name) !in TrackKnowledge.industryNames &&
                        names.add(TrackKnowledge.normalize(name)),
                ) { "第 ${index + 1} 行代码或赛道名无效，或赛道重名" }
                require(
                    related.size in 1..MAX_TERMS && related.all { valid.matches(it) } &&
                        related.map(TrackKnowledge::normalize).distinct().size == related.size,
                ) {
                    "第 ${index + 1} 行关联词无效或重复"
                }
                result.add(TrackSlice(code, name, related))
            }
            require(result.isNotEmpty()) { "补充包为空" }
            return result
        }
    }
}
