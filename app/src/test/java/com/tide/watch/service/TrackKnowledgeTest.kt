package com.tide.watch.service

import com.tide.watch.domain.InteractionRules
import com.tide.watch.domain.TrackKnowledge
import org.junit.Assert.*
import org.junit.Test

class TrackKnowledgeTest {
    private val directory = com.tide.watch.domain.TrackDirectory()

    @Test
    fun officialHierarchyAndTopicReferences() {
        val rows = directory.industries
        assertEquals(mapOf(1 to 20, 2 to 97, 3 to 473, 4 to 1382), rows.groupingBy { it.code.length }.eachCount())
        val ids = rows.map { it.code }.toSet()
        assertEquals(rows.size, ids.size)
        assertTrue(rows.none { it.name.isBlank() || (it.code.length > 1 && it.path.isBlank()) })
        val topics = TrackKnowledge.topics
        assertTrue(topics.size >= 149)
        assertEquals(topics.size, topics.map { it.name }.distinct().size)
        assertTrue(topics.all { it.code in ids && it.related.isNotEmpty() })
    }

    @Test
    fun searchByAliasCodeAndParent() {
        assertEquals("手冲咖啡", directory.search("滤杯").first().name)
        assertTrue(directory.search("６２３２").any { it.name == "咖啡馆服务" })
        assertTrue(directory.search("住宿和餐饮业").any { it.code == "6232" })
        assertTrue(directory.search("不存在的赛道abc").isEmpty())
    }

    @Test
    fun noExpansionAcrossSiblingsOrExcludedText() {
        val rules = InteractionRules(excluded = listOf("赞助商", "硬广"))
        val local = Relevance("手冲咖啡", rules)
        assertEquals(MatchSource.COVER, local.match(setOf("滤杯选择"), emptySet()))
        assertEquals(MatchSource.NONE, local.match(setOf("意式咖啡机"), emptySet()))
        assertEquals(MatchSource.EXCLUDED, local.match(setOf("滤杯"), setOf("硬广")))
        assertEquals(MatchSource.NONE, Relevance("养猫", rules).match(setOf("狗粮"), emptySet()))
        assertEquals(MatchSource.NONE, local.match(setOf("拿铁"), emptySet()))
        assertNull(TrackKnowledge.resolve("拿铁"))
        assertNull(TrackKnowledge.resolve("宠物医院服务"))
    }
}
