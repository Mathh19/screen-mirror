package io.screenmirror.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ReplayTextTest {
    @Test fun `replay button time`() {
        assertEquals("0:00", replayClock(0))
        assertEquals("0:42", replayClock(42))
        assertEquals("2:00", replayClock(120))
    }

    @Test fun `replay button state for TalkBack`() {
        assertEquals("salvando", replayStateText(42, saving = true))
        assertEquals("vazio", replayStateText(0, saving = false))
        assertEquals("último segundo", replayStateText(1, saving = false))
        assertEquals("últimos 42 segundos", replayStateText(42, saving = false))
        assertEquals("último minuto", replayStateText(60, saving = false))
        assertEquals("últimos 90 segundos", replayStateText(90, saving = false))
        assertEquals("últimos 2 minutos", replayStateText(120, saving = false))
    }

    @Test fun `replay duration chips`() {
        assertEquals(listOf("30 s", "1 min", "2 min"), listOf(30, 60, 120).map(::replayDurationLabel))
        assertEquals(listOf("30 segundos", "1 minuto", "2 minutos"), listOf(30, 60, 120).map(::replayDurationDescription))
    }
}
