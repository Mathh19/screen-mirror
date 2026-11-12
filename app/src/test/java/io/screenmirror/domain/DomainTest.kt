package io.screenmirror.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DomainTest {
    private fun mjpeg(w: Int, h: Int, vararg fps: Int) =
        VideoMode(VideoFormat.MJPEG, 1, 1, w, h, fps.map { 10_000_000 / it }, w * h * 2)

    private val p1080 = mjpeg(1920, 1080, 30, 60)
    private val p720 = mjpeg(1280, 720, 30, 60)
    private val yuy2 = VideoMode(VideoFormat.UNSUPPORTED, 2, 1, 3840, 2160, listOf(333_333), 0)

    @Test fun `fps options are rounded distinct and descending`() {
        assertEquals(listOf(60, 30), mjpeg(1, 1, 30, 60, 30).fpsOptions)
        assertEquals(30, fpsOf(333_333))
    }

    @Test fun `RN-03 keeps saved mode when still offered`() {
        assertEquals(p720 to 30, pickMode(listOf(p1080, p720), Settings(1280, 720, 30)))
    }

    @Test fun `RN-03 falls back to largest MJPEG at highest fps ignoring unsupported formats`() {
        assertEquals(p1080 to 60, pickMode(listOf(yuy2, p720, p1080), Settings(800, 600, 30)))
        assertEquals(p1080 to 60, pickMode(listOf(p1080), Settings(1920, 1080, 25)))
    }

    @Test fun `RN-03 returns null without any supported mode`() {
        assertNull(pickMode(listOf(yuy2), Settings()))
    }

    @Test fun `packet bytes apply high bandwidth multiplier`() {
        assertEquals(1024, packetBytes(0x0400))
        assertEquals(3072, packetBytes(0x1400))
    }

    @Test fun `alt setting is the smallest that fits, else the largest`() {
        val alts = listOf(AltSetting(1, 512), AltSetting(2, 1024), AltSetting(3, 3072))
        assertEquals(2, pickAltSetting(alts, 900)?.alt)
        assertEquals(3, pickAltSetting(alts, 10_000)?.alt)
        assertNull(pickAltSetting(emptyList(), 1))
    }

    @Test fun `scale modes place 16x9 source on 4x3 screen`() {
        assertEquals(Bounds(0f, 75f, 800f, 525f), scaleBounds(ScaleMode.FIT, 1600, 900, 800, 600))
        scaleBounds(ScaleMode.FILL, 1600, 900, 800, 600).let {
            assertEquals(-133.33f, it.left, 0.01f); assertEquals(933.33f, it.right, 0.01f)
            assertEquals(0f, it.top, 0.01f); assertEquals(600f, it.bottom, 0.01f)
        }
        assertEquals(Bounds(0f, 0f, 800f, 600f), scaleBounds(ScaleMode.STRETCH, 1600, 900, 800, 600))
        assertEquals(Bounds(-400f, -150f, 1200f, 750f), scaleBounds(ScaleMode.ORIGINAL, 1600, 900, 800, 600))
    }
}
