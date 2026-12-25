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
    fun preferencesRoundTrip() {
        runBlocking {
            val config = WatchConfig(track = "美食", pace = "温和", videoStayMinSec = 8, quiet = false)
            val bytes = ByteArrayOutputStream()
            ConfigCodec.writeTo(config, bytes)
            assertEquals(config, ConfigCodec.readFrom(bytes.toByteArray().inputStream()))
        }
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
