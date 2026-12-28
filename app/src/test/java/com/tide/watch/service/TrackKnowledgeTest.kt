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
        assertTrue(topics.size >= 775)
        assertEquals(topics.size, topics.map { it.name }.distinct().size)
        assertTrue(topics.all { it.code in ids && it.related.isNotEmpty() })
    }

    @Test
    fun everyMiddleIndustryHasAnEditorialTopic() {
        val codes = directory.industries.map { it.code }.filter { it.length == 3 }.toSet()
        val slices = TrackKnowledge.topics
        assertEquals(codes, slices.map { it.code.take(3) }.filter { it.length == 3 }.toSet())
        assertEquals(slices.size, slices.map { TrackKnowledge.normalize(it.name) }.distinct().size)
        for (slice in slices) {
            assertEquals(slice.related.size + 1, slice.keys.size)
            assertTrue(slice.keys.all { it.length >= 2 })
            assertSame(slice, TrackKnowledge.resolve(slice.name))
        }
    }

    @Test
    fun crossIndustrySearchAndPrecision() {
        assertTrue(directory.search("C").any { it.name == "烘焙设备" })
        assertTrue(directory.search("制造业").any { it.name == "半导体设备" })
        assertTrue(directory.search("８９３").any { it.name == "马拉松" })
        assertTrue(directory.search("健身休闲活动").any { it.name == "越野跑" })
        assertTrue(directory.search("国际组织").any { it.name == "国际合作" })
        assertNull(TrackKnowledge.resolve("水力发电"))
        val rules = InteractionRules()
        assertEquals(MatchSource.DETAIL, Relevance("油皮底妆", rules).match(emptySet(), setOf("控油底妆")))
        assertEquals(MatchSource.NONE, Relevance("油皮底妆", rules).match(setOf("干皮粉底"), emptySet()))
        assertEquals(MatchSource.NONE, Relevance("面包制作", rules).match(setOf("商用烤箱"), emptySet()))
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
