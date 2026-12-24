package com.tide.watch.engine

import com.tide.watch.domain.WatchConfig
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalTime
import kotlin.random.Random

internal class EngineTest {
    private val noon = LocalTime.NOON
    private val config = WatchConfig()
    private val actions = mutableListOf<Operation>()
    private val logs = mutableListOf<Operation>()
    private val engine = WatchEngine(config, Random(2), { actions.add(it.action) }) { _, _, op -> logs.add(op) }

    private fun frame(vararg labels: String) = Snapshot(PageRecognizer.TARGET, labels.toSet(), noteId = "a")

    @Test
    fun tenStepsThenStop() {
        runBlocking {
            assertTrue(engine.prepare(true))
            repeat(10) { engine.step(frame("推荐页"), Usage(swipes = it), noon) }
            engine.stop()
            engine.step(frame("推荐页"), Usage(), noon)
            assertEquals(List(10) { Operation.NEXT }, actions)
            assertEquals(Phase.STOPPED, engine.state.value)
        }
    }

    @Test
    fun verificationOverridesFeedAndNeedsManualResume() {
        runBlocking {
            engine.prepare(true)
            engine.step(frame("推荐页", "请完成验证"), Usage(), noon)
            engine.step(frame("推荐页"), Usage(), noon)
            assertTrue(actions.isEmpty())
            assertEquals(Phase.WAITING_HUMAN, engine.state.value)
            assertFalse(engine.prepare(false))
            assertTrue(engine.prepare(true))
            engine.step(frame("推荐页"), Usage(swipes = 400), noon)
            assertEquals(Phase.FAULT, engine.state.value)
            assertFalse(engine.prepare(true))
            assertTrue(actions.isEmpty())
        }
    }

    @Test
    fun foreignOrAmbiguousFramesNeverDispatch() {
        val sample = frame("推荐页")
        val cases = listOf(frame("陌生界面"), frame("推荐页", "图文详情"), sample.copy(app = "other"))
        runBlocking {
            cases.forEach {
                engine.prepare(true)
                engine.step(it, Usage(), noon)
                assertEquals(Phase.WAITING_HUMAN, engine.state.value)
            }
            assertTrue(actions.isEmpty())
        }
    }

    @Test
    fun networkRetriesAreBounded() {
        runBlocking {
            engine.prepare(true)
            repeat(4) { engine.step(frame("网络异常"), Usage(), noon) }
            assertEquals(List(3) { Operation.RETRY } + Operation.WAIT, logs)
            assertEquals(Phase.PAUSED, engine.state.value)
            assertTrue(actions.isEmpty())
        }
    }

    @Test
    fun searchDetailReturnsAndDuplicateSkips() {
        runBlocking {
            engine.prepare(true)
            listOf("搜索结果", "视频详情", "视频详情", "搜索结果", "视频详情").forEach {
                engine.step(frame(it), Usage(), noon)
            }
            val expected =
                listOf(Operation.OPEN_NOTE, Operation.STAY, Operation.BACK) +
                    listOf(Operation.OPEN_NOTE, Operation.BACK)
            assertEquals(expected, actions)
        }
    }

    @Test
    fun boundariesAndWeights() {
        val strategy = Strategy(config, Random(9))
        assertEquals(Gate.QUIET, strategy.gate(LocalTime.of(23, 0), Usage()))
        assertEquals(Gate.OPEN, strategy.gate(LocalTime.of(7, 0), Usage()))
        assertEquals(Gate.LIMIT, strategy.gate(noon, Usage(hourlySeconds = 2400)))
        assertEquals(Gate.LIMIT, strategy.gate(noon, Usage(dailySeconds = 14400)))
        assertEquals(Gate.REST, strategy.gate(noon, Usage(continuousSeconds = 3000)))
        val samples = List(10000) { strategy.source() }
        assertTrue(samples.count { it == Source.SEARCH } in 4700..5300)
        repeat(500) {
            assertTrue(strategy.videoSeconds() in 5..15)
            assertTrue(strategy.imageSeconds() in 2..6)
            assertTrue(strategy.pages() in 1..4)
        }
    }

    @Test
    fun cooldownAppliesPerKeyword() {
        val rotation = KeywordRotation()
        val words = listOf("甲", "乙")
        assertEquals("甲", rotation.next(words, 0))
        assertEquals("乙", rotation.next(words, 1))
        assertEquals(null, rotation.next(words, 1799999))
        assertEquals("甲", rotation.next(words, 1800000))
    }
}
