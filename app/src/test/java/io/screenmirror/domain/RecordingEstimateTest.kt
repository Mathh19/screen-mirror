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

    @Test fun `quality scales the bitrate up to 40 Mbps`() {
        assertEquals(6_220_800, effectiveBitrate(1920, 1080, 60, RecordQuality.ECONOMY, VideoCodec.H264))
        assertEquals(12_441_600, effectiveBitrate(1920, 1080, 60, RecordQuality.STANDARD, VideoCodec.H264))
        assertEquals(18_662_400, effectiveBitrate(1920, 1080, 60, RecordQuality.HIGH, VideoCodec.H264))
        assertEquals(40_000_000, effectiveBitrate(3840, 2160, 60, RecordQuality.HIGH, VideoCodec.H264))
        assertEquals(7_464_960, effectiveBitrate(1920, 1080, 60, RecordQuality.STANDARD, VideoCodec.HEVC))
        assertEquals(1_000_000, effectiveBitrate(640, 480, 30, RecordQuality.ECONOMY, VideoCodec.H264))
    }

    @Test fun `lower bitrate offers longer replays`() {
        assertEquals(listOf(30), replayDurations(effectiveBitrate(3840, 2160, 60, RecordQuality.STANDARD, VideoCodec.HEVC)))
        assertEquals(listOf(30, 60, 120), replayDurations(effectiveBitrate(1920, 1080, 60, RecordQuality.ECONOMY, VideoCodec.H264)))
    }

    @Test fun `codec choice uses only a hardware HEVC encoder that fits`() {
        val sw = HevcEncoder("c2.android.hevc.encoder", hardware = false, fits = true)
        val hw = HevcEncoder("c2.qti.hevc.encoder", hardware = true, fits = true)
        assertEquals(CodecChoice(VideoCodec.H264), chooseCodec(false, listOf(hw)))
        assertEquals(CodecChoice(VideoCodec.HEVC, hw.name), chooseCodec(true, listOf(sw, hw)))
        // software never: it can't keep up with 1080p live
        assertEquals(CodecChoice(VideoCodec.H264, fallback = HevcFallback.MODE_UNSUPPORTED), chooseCodec(true, listOf(sw, hw.copy(fits = false))))
        assertEquals(CodecChoice(VideoCodec.H264, fallback = HevcFallback.NO_ENCODER), chooseCodec(true, listOf(sw)))
        assertEquals(CodecChoice(VideoCodec.H264, fallback = HevcFallback.NO_ENCODER), chooseCodec(true, emptyList()))
    }

    @Test fun `a HEVC encoder that failed in this mode falls back to H264`() {
        val hw = HevcEncoder("c2.qti.hevc.encoder", hardware = true, fits = true)
        assertEquals(CodecChoice(VideoCodec.H264, fallback = HevcFallback.ENCODER_FAILED), chooseCodec(true, listOf(hw), failed = true))
        assertEquals(CodecChoice(VideoCodec.H264), chooseCodec(false, listOf(hw), failed = true))
    }

    @Test fun `timer counts down from the recording start`() {
        assertNull(timerLeftMs(1_000, 5_000, 0))
        assertEquals(15 * 60_000L, timerLeftMs(1_000, 1_000, 15))
        assertEquals(60_000L, timerLeftMs(1_000, 1_000 + 14 * 60_000L, 15))
        assertEquals(0L, timerLeftMs(1_000, 1_000 + 15 * 60_000L, 15))
        assertEquals(0L, timerLeftMs(1_000, 1_000 + 3 * 3_600_000L, 120)) // overdue stays due
    }
}
