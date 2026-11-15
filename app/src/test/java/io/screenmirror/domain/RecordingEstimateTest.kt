package io.screenmirror.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingEstimateTest {
    @Test fun `health thresholds at 93 and 80 percent`() {
        assertEquals(SignalHealth.GOOD, signalHealth(60, 60))
        assertEquals(SignalHealth.GOOD, signalHealth(56, 60)) // 93.3 %
        assertEquals(SignalHealth.UNSTABLE, signalHealth(55, 60)) // 91.7 %
        assertEquals(SignalHealth.UNSTABLE, signalHealth(48, 60)) // exactly 80 %
        assertEquals(SignalHealth.POOR, signalHealth(47, 60))
        assertEquals(SignalHealth.GOOD, signalHealth(31, 30)) // measured above target
    }

    @Test fun `no health before the first measurement`() {
        assertNull(signalHealth(0, 60))
        assertNull(signalHealth(30, 0))
    }

    @Test fun `bitrate is clamped`() {
        assertEquals(2_000_000, videoBitrate(640, 480, 30))
        assertEquals(12_441_600, videoBitrate(1920, 1080, 60))
        assertEquals(40_000_000, videoBitrate(3840, 2160, 60))
    }

    @Test fun `replay durations that fit in 128 MB`() {
        assertEquals(listOf(30, 60, 120), replayDurations(videoBitrate(1920, 1080, 30)))
        assertEquals(listOf(30, 60), replayDurations(videoBitrate(1920, 1080, 60)))
        assertEquals(listOf(30), replayDurations(videoBitrate(3840, 2160, 30)))
        assertEquals(emptyList<Int>(), replayDurations(videoBitrate(3840, 2160, 60)))
        assertTrue(replayBytes(videoBitrate(1920, 1080, 60), 60) <= REPLAY_MAX_BYTES)
    }

    @Test fun `replay seconds fall back to the longest that fits`() {
        assertEquals(60, replaySecondsFor(listOf(30, 60), 120))
        assertEquals(30, replaySecondsFor(listOf(30, 60), 30))
        assertNull(replaySecondsFor(emptyList(), 30))
    }

    @Test fun `seconds left from free space and bitrate`() {
        assertEquals(1_000L, recordingSecondsLeft(1_000_000_000, 8_000_000))
        assertEquals(0L, recordingSecondsLeft(-1, 8_000_000))
        assertEquals(0L, recordingSecondsLeft(1_000, 0))
    }
}
