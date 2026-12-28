package com.tide.watch.ui

import androidx.room.Room
import com.tide.watch.data.ConfigCodec
import com.tide.watch.data.LocalRepository
import com.tide.watch.data.TaskEntity
import com.tide.watch.data.TideDatabase
import com.tide.watch.domain.WatchConfig
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class StorageTest {
    private suspend fun useDatabase(
        db: TideDatabase,
        block: suspend (TideDatabase) -> Unit,
    ) {
        try {
            block(db)
        } finally {
            db.close()
        }
    }

    @Test
    fun interactionQueryIncludesLegacyRequestsBeyondLatestGeneralLogs() =
        runBlocking {
            val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), TideDatabase::class.java).build()
            useDatabase(db) {
                val dao = it.dao()
                val old = com.tide.watch.data.AuditLogEntity(1, 1, "互动 · 点赞 · OUTCOME_UNKNOWN · CONTROL_CHANGED")
                dao.record(old)
                dao.record(old.copy(action = "互动 · 点赞 · OUTCOME_UNKNOWN · PERSISTED_UNKNOWN"))
                dao.record(old.copy(action = "互动 · 收藏 · CONFIRMED · ACTIVE"))
                dao.record(old.copy(action = "已点赞 · 图文\n小家", kind = "互动"))
                repeat(500) { dao.record(old.copy(action = "只读 · 点赞 · PREVIEW_ONLY · MANUAL")) }
                val rows = dao.interactionLogs().first()
                assertEquals(3, rows.size)
                assertEquals(old.action, rows.last().action)
                assertEquals("互动", rows.first().kind)
            }
        }

    @Test
    fun checkpointNeverReopensOrRollsBackATask() =
        runBlocking {
            val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), TideDatabase::class.java).build()
            useDatabase(db) {
                val dao = it.dao()
                dao.saveTask(TaskEntity(1L, 1L, "浏览中", demo = false, swipes = 3))
                dao.checkpoint(1L, 30L)
                dao.checkpoint(1L, 15L)
                val active = dao.recent(0L).single()
                assertEquals(30L, active.watchSeconds)
                assertEquals(3, active.swipes)
                dao.closeInterrupted(42L)
                dao.checkpoint(1L, 45L)
                assertEquals(active.copy(ended = 42L, state = "运行中断"), dao.recent(0L).single())
            }
        }

    @Test
    fun preferencesRoundTrip() {
        runBlocking {
            val config =
                WatchConfig(
                    track = "美食",
                    pace = "温和",
                    limits = true,
                    dailyHours = 2,
                    hourlyMinutes = 35,
                    videoStayMinSec = 8,
                    quiet = false,
                )
            val bytes = ByteArrayOutputStream()
            ConfigCodec.writeTo(config, bytes)
            assertEquals(config, ConfigCodec.readFrom(bytes.toByteArray().inputStream()))
        }
    }

    @Test
    fun keywordStatsFollowCompletedNotes() =
        runBlocking {
            val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), TideDatabase::class.java).build()
            useDatabase(db) {
                val repo = LocalRepository(it)
                repo.words(listOf("美食", "收纳"), listOf("广告"))
                repo.dao.completeWord("美食", 8.0, 1.0)
                repo.dao.completeWord("美食", 12.0, 0.0)
                repo.dao.completeWord("广告", 9.0, 1.0)
                repo.words(listOf("数码"), listOf("广告"), switching = true)
                assertEquals("数码", repo.dao.observeWords().first().single().word)
                repo.words(listOf("收纳", "美食"), listOf("广告"), switching = true)
                val data = repo.dao.observeWords().first()
                assertEquals(0, data.first().seen)
                assertEquals(2, data.last().seen)
                assertEquals(10.0, data.last().meanSeconds, 0.001)
                assertEquals(0.5, data.last().videoRatio, 0.001)
                assertEquals(0, repo.dao.keywords().last().seen)
            }
        }

    @Test
    fun viewingLimitsResetAndPersist() {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("limits-test", 0)
        val now = java.time.ZonedDateTime.parse("2026-01-02T12:00:00Z")
        val config = WatchConfig(limits = true, dailyHours = 1, hourlyMinutes = 10)
        val usage = com.tide.watch.service.ViewingUsage(prefs)
        usage.sample(600000L, now)
        assertEquals(null, usage.limit(WatchConfig()))
        assertEquals("已达每小时观看上限", usage.limit(config))
        usage.flush()
        val restored = com.tide.watch.service.ViewingUsage(prefs)
        restored.sample(0L, now)
        assertEquals("已达每小时观看上限", restored.limit(config))
        restored.sample(0L, now.plusHours(1))
        assertEquals(null, restored.limit(config))
        restored.sample(3000000L, now.plusHours(1))
        assertEquals("已达每日观看上限", restored.limit(config))
        restored.sample(3000000L, now.plusDays(1))
        assertEquals(null, restored.limit(config))
    }

    @Test
    fun independentViewingOptions() {
        runBlocking {
            assertEquals(WatchConfig(), ConfigCodec.readFrom("{}".byteInputStream()))
            for (images in listOf(true, false)) {
                val config = WatchConfig(allImages = images, fullVideo = !images)
                val bytes = ByteArrayOutputStream()
                ConfigCodec.writeTo(config, bytes)
                assertEquals(config, ConfigCodec.readFrom(bytes.toByteArray().inputStream()))
            }
        }
    }

    @Test
    fun emptyLibraryAndTaskSurviveReopen() {
        val context = RuntimeEnvironment.getApplication()

        fun open() = Room.databaseBuilder(context, TideDatabase::class.java, "storage-test").build()
        runBlocking {
            useDatabase(open()) {
                val repo = LocalRepository(it)
                repo.initialize(listOf("测试词"), emptyList(), 30)
                repo.words(emptyList(), emptyList())
                repo.transition("已暂停", false)
            }
            useDatabase(open()) {
                val repo = LocalRepository(it)
                repo.initialize(listOf("测试词"), emptyList(), 30)
                assertEquals(0, repo.dao.keywords().size)
                assertEquals("已暂停", repo.dao.logs().first().single().action)
                val now = System.currentTimeMillis()
                repo.dao.saveTask(TaskEntity(1, now, "已结束", now, false, 120, 3))
                repo.dao.record(com.tide.watch.data.AuditLogEntity(now, 1, "完成图文"))
                repo.dao.record(com.tide.watch.data.AuditLogEntity(now, 1, "恢复 · 重新识别"))
                repo.dao.record(com.tide.watch.data.AuditLogEntity(now - 1, 1, "完成视频"))
                val summary = repo.dao.realActions(now).first()
                assertEquals(com.tide.watch.data.ActionSummary(1, 0, 0, 1), summary)
                assertEquals(1, repo.dao.actualTasks(now).first().size)
                assertEquals(0, repo.dao.actualTasks(now + 1).first().size)
                val week = repo.week(LocalDate.now(ZoneOffset.UTC), ZoneOffset.UTC)
                assertEquals(7, week.size)
                assertEquals(120L, week.last().seconds)
                assertEquals(3, week.last().swipes)
            }
        }
    }
}
