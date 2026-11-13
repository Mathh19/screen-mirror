package io.screenmirror.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetsTest {
    private fun mjpeg(w: Int, h: Int, vararg fps: Int) =
        VideoMode(VideoFormat.MJPEG, 1, 1, w, h, fps.map { 10_000_000 / it }, w * h * 2)
    private fun yuy2(w: Int, h: Int, vararg fps: Int) = mjpeg(w, h, *fps).copy(format = VideoFormat.YUY2, formatIndex = 2)

    private fun summary(modes: List<VideoMode>) = presets(modes).map { "${it.preset} ${it.mode.format} ${it.mode.label}@${it.fps}" }

    @Test fun `typical card gets the three presets of the design`() {
        val modes = listOf(mjpeg(640, 480, 60, 30), mjpeg(1280, 720, 60, 30), mjpeg(1920, 1080, 60, 30), yuy2(640, 480, 60))
        assertEquals(
            listOf("LOW_LATENCY MJPEG 1280×720@60", "BALANCED MJPEG 1920×1080@30", "BEST_QUALITY MJPEG 1920×1080@60"),
            summary(modes),
        )
    }

    @Test fun `30 fps card merges balanced into best quality`() {
        assertEquals(
            listOf("LOW_LATENCY MJPEG 1280×720@30", "BEST_QUALITY MJPEG 1920×1080@30"),
            summary(listOf(mjpeg(1920, 1080, 30), mjpeg(1280, 720, 30))),
        )
    }

    @Test fun `balanced is hidden without any mode at 30 fps or more`() {
        assertEquals(
            listOf("LOW_LATENCY MJPEG 1280×720@25", "BEST_QUALITY MJPEG 1920×1080@25"),
            summary(listOf(mjpeg(1920, 1080, 25), mjpeg(1280, 720, 25))),
        )
    }

    @Test fun `low latency ignores sub-720p modes unless nothing else is that fast`() {
        // 1080p60 is the fastest HD mode, same as best quality: shown once, as Melhor qualidade.
        assertEquals(
            listOf("BALANCED MJPEG 1920×1080@30", "BEST_QUALITY MJPEG 1920×1080@60"),
            summary(listOf(mjpeg(1920, 1080, 60, 30), mjpeg(640, 480, 60))),
        )
        assertEquals("LOW_LATENCY MJPEG 640×480@60", summary(listOf(mjpeg(1920, 1080, 30), mjpeg(640, 480, 60))).first())
    }

    @Test fun `MJPEG wins a tie with YUY2`() {
        assertTrue(presets(listOf(yuy2(1280, 720, 60), mjpeg(1280, 720, 60))).all { it.mode.format == VideoFormat.MJPEG })
    }

    @Test fun `no presets without a supported mode`() {
        assertEquals(emptyList<PresetMode>(), presets(listOf(VideoMode(VideoFormat.UNSUPPORTED, 1, 1, 1920, 1080, listOf(333_333), 0))))
    }
}
