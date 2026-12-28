package com.tide.watch.service

import com.tide.watch.domain.InteractionRules
import com.tide.watch.domain.TrackKnowledge
import com.tide.watch.domain.TrackKnowledge.normalize

// Build the vocabulary once for this task. It never changes the user's search rotation.
internal class Relevance(track: String, rules: InteractionRules) {
    private val denied = (ads + rules.excluded).map(::normalize).filter(String::isNotBlank)
    private val terms =
        buildSet {
            val seeds = (rules.terms + track).map(::normalize).filter { it.isNotBlank() && !blocked(it) }
            addAll(seeds)
            val selected = normalize(track)
            val extra = rules.supplement?.takeIf { normalize(it.name) == selected && !blocked(selected) }
            if (extra != null) addAll(extra.keys.filterNot(::blocked))
            seeds.map { it.replace(suffix, "") }.filter { it.length >= 2 && !blocked(it) }.forEach { add(it) }
            for (seed in seeds) {
                if (extra != null && seed == normalize(extra.name)) continue
                val root = seed.replace(suffix, "")
                val slice = TrackKnowledge.resolve(seed) ?: TrackKnowledge.resolve(root)
                if (slice != null) addAll(slice.keys.filterNot(::blocked))
            }
        }

    private fun blocked(text: String) = denied.any { it in text }

    fun match(
        cover: Set<String>,
        detail: Set<String>,
    ): MatchSource {
        val cards = cover.map(::normalize)
        val body = detail.map(::normalize)
        return when {
            cards.any(::blocked) || body.any(::blocked) -> MatchSource.EXCLUDED
            cards.any { text -> terms.any { it in text } } -> MatchSource.COVER
            body.any { text -> terms.any { it in text } } -> MatchSource.DETAIL
            else -> MatchSource.NONE
        }
    }

    private companion object {
        val suffix = Regex("(?:入门教程|新手入门|教程|技巧|攻略|指南|心得|分享)$")
        val ads = listOf("广告", "赞助", "推广", "带货", "商业合作", "立即购买", "商品链接")
    }
}

internal val MatchSource.label: String get() =
    when (this) {
        MatchSource.COVER -> "封面相关"
        MatchSource.DETAIL -> "详情相关"
        MatchSource.EXCLUDED -> "已排除"
        MatchSource.NONE -> "未命中"
    }
