package io.screenmirror.media

import io.screenmirror.media.AudioMonitor.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class AudioSourcePolicyTest {
    private val failSystem: () -> String = { error("AudioRecord: src1: state=0") }
    private val failFallback: () -> String = { error("no streaming interface") }

    private fun choose(granted: Boolean, system: (() -> String)?, fallback: (() -> String)?) =
        AudioMonitor.chooseSource(granted, system, fallback)

    @Test fun `system input is used when it opens`() {
        val c = choose(true, { "system" }, { "fallback" })
        assertEquals("system", c.source)
        assertEquals(Result.STARTED, c.result)
        assertNull(c.error)
    }

    @Test fun `system failure falls back to direct USB and keeps the reason`() {
        val c = choose(true, failSystem, { "fallback" })
        assertEquals("fallback", c.source)
        assertEquals(Result.STARTED, c.result)
        assertEquals("AudioRecord: src1: state=0", c.error)
    }

    @Test fun `no system input uses the fallback`() {
        val c = choose(true, null, { "fallback" })
        assertEquals("fallback", c.source)
        assertEquals(Result.STARTED, c.result)
    }

    @Test fun `everything failing with permission is FAILED with both reasons`() {
        val c = choose(true, failSystem, failFallback)
        assertNull(c.source)
        assertEquals(Result.FAILED, c.result)
        assertEquals("AudioRecord: src1: state=0 · USB direto: no streaming interface", c.error)
    }

    @Test fun `no permission and failing fallback is NO_PERMISSION with the reason`() {
        val c = choose(false, null, failFallback)
        assertEquals(Result.NO_PERMISSION, c.result)
        assertEquals("USB direto: no streaming interface", c.error)
    }

    @Test fun `no permission and no fallback is NO_PERMISSION`() {
        val c = choose(false, null, null)
        assertEquals(Result.NO_PERMISSION, c.result)
        assertNull(c.error)
    }

    @Test fun `permission without any source is NO_DEVICE`() {
        val c = choose(true, null, null)
        assertNull(c.source)
        assertEquals(Result.NO_DEVICE, c.result)
        assertNull(c.error)
    }

    @Test fun `without permission the system input is never opened`() {
        var called = false
        val c = choose(false, { called = true; "system" }, { "fallback" })
        assertFalse(called)
        assertEquals("fallback", c.source)
        assertEquals(Result.STARTED, c.result)
    }
}
