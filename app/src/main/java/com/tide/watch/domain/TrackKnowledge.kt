package com.tide.watch.domain

import java.text.Normalizer

internal data class TrackSlice(
    val code: String,
    val name: String,
    val related: List<String>,
) {
    val keys = (listOf(name) + related).map(TrackKnowledge::normalize).distinct()
}

internal data class CatalogEntry(
    val code: String,
    val name: String,
    val path: String,
    val related: List<String> = emptyList(),
) {
    val title = TrackKnowledge.normalize(name)
    val keywords = related.map(TrackKnowledge::normalize)
    val category = TrackKnowledge.normalize(path)

    fun rank(query: String) =
        when {
            title == query || code.lowercase() == query -> 0
            title.startsWith(query) -> 1
            query in title -> 2
            query in keywords -> 3
            keywords.any { query in it } -> 4
            code.lowercase().startsWith(query) || query in category -> 5
            else -> -1
        }
}

internal object TrackKnowledge {
    private val spaces = Regex("\\s+")

    fun normalize(text: String) = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase().replace(spaces, "")

    internal fun rows(name: String): List<List<String>> {
        val data = TrackKnowledge::class.java.getResourceAsStream("/tide/$name.tsv") ?: return emptyList()
        return data.bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() }.map { it.split('\t') }.toList()
        }
    }

    val topics by lazy {
        rows("topics").map { (code, name, words) -> TrackSlice(code, name, words.split(' ')) }
    }

    private val primary by lazy { topics.associateBy { normalize(it.name) } }
    private val aliases by lazy {
        topics.flatMap { topic -> topic.keys.map { it to topic } }.groupBy({ it.first }, { it.second })
    }

    internal val industryNames by lazy {
        val input = TrackKnowledge::class.java.getResourceAsStream("/tide/industries.tsv")
        input?.bufferedReader()?.useLines { lines ->
            lines.map { normalize(it.substringAfterLast('\t')) }.toHashSet()
        }.orEmpty()
    }

    fun prepare() {
        primary.size
        aliases.size
    }

    // An explicit topic wins over a parent mentioning it. Never expand inferred terms a second time.
    fun resolve(seed: String): TrackSlice? {
        val key = normalize(seed)
        primary[key]?.let { return it }
        if (key in industryNames) return null
        aliases[key]?.let { return it.singleOrNull() }
        // Only match recognized topic names inside free text. Industry names are not free-text seeds.
        if (key.length < 2) return null
        val hits = primary.filterKeys { it in key }
        val longest = hits.keys.maxOfOrNull(String::length) ?: return null
        return hits.filterKeys { it.length == longest }.values.singleOrNull()
    }
}

// Keep display paths and search metadata scoped to the open picker, not the application.
internal class TrackDirectory(private val extra: List<TrackSlice> = emptyList()) {
    private val pinned = setOf("家居", "美妆", "母婴", "数码", "美食")
    val industries by lazy {
        val paths = mutableMapOf<String, String>()
        TrackKnowledge.rows("industries").map { (code, parent, name) ->
            val path = paths[parent].orEmpty()
            paths[code] = if (path.isBlank()) name else "$path / $name"
            CatalogEntry(code, name, path)
        }
    }

    private val catalog by lazy {
        val index = industries.associateBy { it.code }
        val overrides = extra.map { TrackKnowledge.normalize(it.name) }.toSet()
        val bundled = TrackKnowledge.topics.filterNot { TrackKnowledge.normalize(it.name) in overrides }
        (extra + bundled).map { topic ->
            val group = index[topic.code]
            CatalogEntry(topic.code, topic.name, group?.path.orEmpty(), topic.related)
        } + industries
    }

    fun search(input: String): List<CatalogEntry> {
        val key = TrackKnowledge.normalize(input)
        if (key.isEmpty()) {
            val groups = industries.filter { it.code.length == 1 }
            val popular = catalog.filter { it.related.isNotEmpty() }
            val (favorites, rest) = popular.partition { it.name in pinned }
            return favorites + groups + rest
        }
        val branch = industries.firstOrNull { it.code.length == 1 && (it.title == key || it.code.lowercase() == key) }
        if (branch != null) {
            val children = industries.filter { it.path == branch.name || it.path.startsWith(branch.name + " / ") }
            val codes = children.map { it.code }.toSet()
            return catalog.filter { it.related.isNotEmpty() && it.code in codes } + children
        }
        return catalog.mapNotNull { item ->
            val score = item.rank(key)
            if (score < 0) null else score to item
        }.sortedBy { it.first }.map { it.second }
    }
}
