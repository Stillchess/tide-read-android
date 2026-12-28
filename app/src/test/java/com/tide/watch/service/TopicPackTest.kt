package com.tide.watch.service

import com.tide.watch.domain.InteractionRules
import com.tide.watch.domain.TopicPack
import com.tide.watch.domain.TrackDirectory
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [35], application = android.app.Application::class)
class TopicPackTest {
    private val sample = "5012\t玄关设计\t入户柜 鞋柜布局"
    private val folder = org.robolectric.RuntimeEnvironment.getApplication().noBackupFilesDir

    @Test
    fun updatesReplaceOnlyAfterValidation() {
        val pack = TopicPack(folder)
        pack.replace(sample.byteInputStream())
        assertTrue(runCatching { pack.replace("wrong".byteInputStream()) }.isFailure)
        val data = TopicPack(folder).load()
        assertEquals("玄关设计", TrackDirectory(data).search("入户柜").first().name)
        val rules = InteractionRules(supplement = data.single(), excluded = listOf("硬广"))
        assertEquals(MatchSource.COVER, Relevance("玄关设计", rules).match(setOf("入户柜"), emptySet()))
        assertEquals(MatchSource.EXCLUDED, Relevance("玄关设计", rules).match(setOf("入户柜硬广"), emptySet()))
        assertEquals(MatchSource.NONE, Relevance("烘焙", rules).match(setOf("入户柜"), emptySet()))
        pack.replace("6232\t冷萃咖啡\t冰滴咖啡".byteInputStream())
        assertEquals("冷萃咖啡", pack.load().single().name)
        pack.clear()
        assertTrue(pack.load().isEmpty())
    }

    @Test
    fun installedPackSurvivesNewBundledName() {
        val legacy = "8930\t马拉松\t城市路跑"
        assertTrue(runCatching { TopicPack.parse(legacy.byteInputStream()) }.isFailure)
        java.io.File(folder, "tide-topics.tsv").writeText(legacy)
        val pack = TopicPack(folder)
        val rows = TrackDirectory(pack.load()).search("马拉松").filter { it.name == "马拉松" }
        assertEquals(listOf("城市路跑"), rows.single().related)
        pack.clear()
        assertTrue(TrackDirectory().search("马拉松").first().related.contains("半马"))
    }

    @Test
    fun homePackImports() {
        val path = "docs/packs/home.tsv"
        val file = java.io.File(path).takeIf { it.exists() } ?: java.io.File("../$path")
        assertEquals(12, file.inputStream().use { TopicPack.parse(it) }.size)
    }

    @Test
    fun invalidPackagesAreRejected() {
        val oversized = sample.padEnd(TopicPack.LIMIT + 1)
        val rows = (1..513).joinToString("\n") { "5012\t测试赛道$it\t玄关柜" }
        for (text in listOf(
            "",
            oversized,
            sample.replace("玄关设计", "住宅装饰和装修"),
            rows,
            "$sample\n$sample",
            sample.replace("5012", "9999"),
            sample.replace("玄关设计", "美食"),
            sample.replace("鞋柜布局", "入户柜"),
        )) {
            assertTrue(runCatching { TopicPack.parse(text.byteInputStream()) }.isFailure)
        }
        assertTrue(runCatching { TopicPack.parse(byteArrayOf(-1, -2).inputStream()) }.isFailure)
    }
}
