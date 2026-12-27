package com.tide.watch.service

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingTimerTest {
    @Test
    fun rapidPauseResumeInterruptsOnlyTheOldStay() =
        runBlocking {
            val timer = ReadingTimer()
            val old = async(start = CoroutineStart.UNDISPATCHED) { timer.awaitStay(60000L) }
            timer.revision++
            timer.revision++
            assertFalse(withTimeout(2000L) { old.await() })
            assertTrue(timer.awaitStay(20L))
        }
}
