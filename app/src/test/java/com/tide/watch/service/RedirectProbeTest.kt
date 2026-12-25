package com.tide.watch.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RedirectProbeTest {
    @Test
    fun interruptedReturnDoesNotReuseOldEvidence() {
        val probe = RedirectProbe()
        assertFalse(probe.confirm(1059, true))
        assertFalse(probe.confirm(1059, false))
        assertFalse(probe.confirm(1059, true))
        assertFalse(probe.confirm(1060, true))
        assertTrue(probe.confirm(1060, true))
        assertFalse(probe.confirm(-1, true))
        assertFalse(probe.confirm(-1, true))
    }
}
