package com.tide.watch.data

import android.content.Context
import androidx.datastore.core.Serializer
import androidx.datastore.dataStore
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import com.tide.watch.domain.WatchConfig
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

internal object ConfigCodec : Serializer<WatchConfig> {
    override val defaultValue = WatchConfig()

    override suspend fun readFrom(input: InputStream): WatchConfig {
        val data = JSONObject(input.readBytes().decodeToString())
        return with(data) {
            WatchConfig(
                track = optString("track", defaultValue.track),
                limits = optBoolean("limits", false),
                dailyHours = optInt("dailyHours", defaultValue.dailyHours).coerceIn(1, 8),
                hourlyMinutes = optInt("hourlyMinutes", defaultValue.hourlyMinutes).coerceIn(10, 60),
                pace = optString("pace", defaultValue.pace),
                videoStayMinSec = optInt("min", defaultValue.videoStayMinSec),
                videoStayMaxSec = optInt("max", defaultValue.videoStayMaxSec),
                autoPlayPause = optBoolean("auto", true),
                allImages = optBoolean("allImages", defaultValue.allImages),
                fullVideo = optBoolean("fullVideo", defaultValue.fullVideo),
                quiet = optBoolean("quiet", true),
                skipLive = optBoolean("skip", true),
                skipAd = optBoolean("skip", true),
                skipShopCard = optBoolean("skip", true),
                dedupe = optBoolean("dedupe", true),
                remoteKill = optBoolean("remote", false),
                undo = optBoolean("undo", true),
                screenshotOnError = optBoolean("screenshot", false),
            )
        }
    }

    override suspend fun writeTo(
        t: WatchConfig,
        output: OutputStream,
    ) {
        val data =
            JSONObject()
                .put("track", t.track)
                .put("limits", t.limits).put("dailyHours", t.dailyHours).put("hourlyMinutes", t.hourlyMinutes)
                .put("pace", t.pace)
                .put("min", t.videoStayMinSec)
                .put("max", t.videoStayMaxSec)
                .put("auto", t.autoPlayPause)
                .put("allImages", t.allImages)
                .put("fullVideo", t.fullVideo)
                .put("quiet", t.quiet)
                .put("skip", t.skipLive)
                .put("dedupe", t.dedupe)
                .put("remote", t.remoteKill)
                .put("undo", t.undo)
                .put("screenshot", t.screenshotOnError)
        output.write(data.toString().encodeToByteArray())
    }
}

internal val Context.configStore by dataStore("watch.json", ConfigCodec)

@Entity
internal data class KeywordEntity(
    @PrimaryKey val word: String,
    val excluded: Boolean,
    val position: Int,
    val status: String = "待轮换",
    val seen: Int = 0,
    val meanSeconds: Double = 0.0,
    val videoRatio: Double = 0.0,
)

@Entity
internal data class SeenNoteEntity(
    @PrimaryKey val noteId: String,
    val firstSeen: Long,
)

@Entity
internal data class AuditLogEntity(
    val time: Long,
    val taskId: Long,
    val action: String,
    val kind: String = "动作",
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
)

@Entity
internal data class AlertEntity(
    @PrimaryKey val id: String,
    val time: Long,
    val title: String,
    val pending: Boolean,
)

@Entity
internal data class TaskEntity(
    @PrimaryKey val id: Long,
    val started: Long,
    val state: String,
    val ended: Long? = null,
    val demo: Boolean = true,
    val watchSeconds: Long = 0,
    val swipes: Int = 0,
)

internal data class ActionSummary(
    val images: Int = 0,
    val videos: Int = 0,
    val pages: Int = 0,
    val recoveries: Int = 0,
)

@Dao
internal interface TideDao {
    @Query("SELECT * FROM TaskEntity WHERE demo=0 AND started >= :since ORDER BY started DESC LIMIT 5000")
    fun actualTasks(since: Long): Flow<List<TaskEntity>>

    @Query("SELECT * FROM TaskEntity WHERE demo=0 AND started >= :since")
    suspend fun recent(since: Long): List<TaskEntity>

    @Query("UPDATE TaskEntity SET ended=:now, state='运行中断' WHERE demo=0 AND ended IS NULL")
    suspend fun closeInterrupted(now: Long)

    @Query("SELECT * FROM KeywordEntity WHERE position>=0 ORDER BY position")
    suspend fun keywords(): List<KeywordEntity>

    @Query("SELECT * FROM KeywordEntity WHERE excluded=0 AND position>=0 ORDER BY position")
    fun observeWords(): Flow<List<KeywordEntity>>

    @Query(
        """UPDATE KeywordEntity SET
           meanSeconds=(meanSeconds*seen+:seconds)/(seen+1),
           videoRatio=(videoRatio*seen+:video)/(seen+1),
           seen=seen+1
           WHERE word=:term AND excluded=0 AND position>=0 AND trim(word)!=''""",
    )
    suspend fun completeWord(
        term: String,
        seconds: Double,
        video: Double,
    )

    @Query("SELECT * FROM KeywordEntity")
    suspend fun allWords(): List<KeywordEntity>

    @Query("DELETE FROM KeywordEntity")
    suspend fun clearWords()

    @Insert
    suspend fun insertWords(rows: List<KeywordEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun remember(note: SeenNoteEntity): Long

    @Query("SELECT EXISTS(SELECT 1 FROM SeenNoteEntity WHERE noteId=:key)")
    suspend fun wasSeen(key: String): Boolean

    @Query(
        """SELECT COUNT(CASE WHEN action='完成图文' THEN 1 END) AS images,
            COUNT(CASE WHEN action='完成视频' THEN 1 END) AS videos,
            COUNT(CASE WHEN action='图文翻页已确认' THEN 1 END) AS pages,
            COUNT(CASE WHEN action LIKE '恢复 ·%' THEN 1 END) AS recoveries
            FROM AuditLogEntity WHERE time >= :since AND taskId IN (SELECT id FROM TaskEntity WHERE demo=0)""",
    )
    fun realActions(since: Long): Flow<ActionSummary>

    @Query("SELECT * FROM AuditLogEntity ORDER BY id DESC LIMIT 500")
    fun logs(): Flow<List<AuditLogEntity>>

    @Query(
        """SELECT * FROM AuditLogEntity
           WHERE kind='互动' OR (kind='动作' AND (
                action LIKE '互动 · % · CONFIRMED · %'
                OR (action LIKE '互动 · % · OUTCOME_UNKNOWN · %' AND action NOT LIKE '%PERSISTED_UNKNOWN')
           )) ORDER BY id DESC LIMIT 500""",
    )
    fun interactionLogs(): Flow<List<AuditLogEntity>>

    @Query("DELETE FROM AuditLogEntity WHERE time < :cutoff")
    suspend fun prune(cutoff: Long)

    @Insert
    suspend fun record(log: AuditLogEntity)

    @Query("SELECT * FROM AlertEntity WHERE id='version-demo'")
    suspend fun alert(): AlertEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveAlert(value: AlertEntity)

    @Query("SELECT * FROM TaskEntity WHERE demo=1 ORDER BY id DESC LIMIT 1")
    suspend fun last(): TaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveTask(task: TaskEntity)

    @Query(
        "UPDATE TaskEntity SET watchSeconds = MAX(watchSeconds, :seconds) " +
            "WHERE id = :id AND demo = 0 AND ended IS NULL",
    )
    suspend fun checkpoint(
        id: Long,
        seconds: Long,
    )

    @Query("SELECT * FROM TaskEntity WHERE demo=0 AND started >= :start AND started < :end")
    suspend fun range(
        start: Long,
        end: Long,
    ): List<TaskEntity>
}

@Database(
    entities = [
        KeywordEntity::class,
        SeenNoteEntity::class,
        AuditLogEntity::class,
        AlertEntity::class,
        TaskEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
internal abstract class TideDatabase : RoomDatabase() {
    abstract fun dao(): TideDao
}

internal data class DailyTotal(val day: LocalDate, val seconds: Long, val swipes: Int)

internal class LocalRepository(val db: TideDatabase) {
    val dao = db.dao()

    suspend fun week(
        today: LocalDate,
        zone: ZoneId,
    ): List<DailyTotal> {
        val first = today.minusDays(WEEK_OFFSET)
        val rows =
            dao.range(
                first.atStartOfDay(zone).toInstant().toEpochMilli(),
                today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
            )
        val groups = rows.groupBy { Instant.ofEpochMilli(it.started).atZone(zone).toLocalDate() }
        return (0L..WEEK_OFFSET).map { offset ->
            val day = first.plusDays(offset)
            val tasks = groups[day].orEmpty()
            DailyTotal(day, tasks.sumOf { it.watchSeconds }, tasks.sumOf { it.swipes })
        }
    }

    suspend fun words(
        words: List<String>,
        excluded: List<String>,
        switching: Boolean = false,
    ) = db.withTransaction {
        val previous = dao.allWords().associateBy { it.word }
        val rows =
            (words + excluded).mapIndexed { i, word ->
                val old = previous[word] ?: KeywordEntity(word, false, i)
                old.copy(position = i, excluded = i >= words.size)
            }
        // Preserve metrics for other tracks, but discard a word explicitly deleted from the active library.
        val active = rows.mapTo(mutableSetOf()) { it.word }
        val archived =
            previous.values.filter {
                it.seen > 0 && it.word !in active && (switching || it.position < 0)
            }.map { it.copy(position = -1) }
        dao.clearWords()
        dao.insertWords(rows + archived)
    }

    suspend fun initialize(
        words: List<String>,
        excluded: List<String>,
        days: Int,
    ) = db.withTransaction {
        val now = System.currentTimeMillis()
        if (dao.alert() == null) {
            this@LocalRepository.words(words, excluded)
            dao.saveAlert(AlertEntity("version-demo", now, "版本更新示例", true))
        }
        dao.prune(now - TimeUnit.DAYS.toMillis(days.toLong()))
    }

    suspend fun transition(
        state: String,
        ended: Boolean,
    ) {
        db.withTransaction {
            val now = System.currentTimeMillis()
            val old = dao.last()
            val task =
                if (old == null || old.ended != null) {
                    TaskEntity(maxOf(now, (old?.id ?: 0L) + 1), now, state)
                } else {
                    old
                }
            dao.saveTask(task.copy(state = state, ended = if (ended) now else null))
            dao.record(AuditLogEntity(now, task.id, state))
        }
    }

    private companion object {
        const val WEEK_OFFSET = 6L
    }
}

internal fun openDatabase(context: Context) =
    Room.databaseBuilder(
        context.applicationContext,
        TideDatabase::class.java,
        "tide.db",
    ).build()
