package io.screenmirror.ui

import io.screenmirror.domain.CardAudio
import io.screenmirror.domain.CardInfo
import io.screenmirror.domain.VideoFormat
import io.screenmirror.domain.VideoMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AboutCardPanelTest {
    private fun mode(format: VideoFormat, w: Int, h: Int, vararg fps: Int, name: String = format.name) =
        VideoMode(format, 1, 1, w, h, fps.map { 10_000_000 / it }, 0, name)

    private val card = CardInfo("USB Video", 0x534d, 0x2109, 0x0100, null)
    private val stereo = CardAudio(48_000, 2, 16, supported = true)

    @Test fun `video lines list supported first, largest first, naming every format`() {
        val lines = videoLines(listOf(
            mode(VideoFormat.YUY2, 1920, 1080, 5),
            mode(VideoFormat.UNSUPPORTED, 3840, 2160, 30, name = "NV12"),
            mode(VideoFormat.MJPEG, 1920, 1080, 60, 30),
            mode(VideoFormat.UNSUPPORTED, 1920, 1080, name = "H264"), // frame-based: no intervals parsed
        ))
        assertEquals(listOf(
            VideoLine("1920×1080 · 60, 30 fps", null, "MJPEG"),
            VideoLine("1920×1080 · 5 fps", "sem compressão", "YUY2"),
            VideoLine("3840×2160 · 30 fps", "não suportado", "NV12"),
            VideoLine("1920×1080", "não suportado", "H264"),
        ), lines)
    }

    @Test fun `ids and audio read like the spec`() {
        assertEquals("VID:PID 534d:2109 · UVC 1.00", cardIds(card))
        assertEquals("VID:PID 0001:0002", cardIds(CardInfo("", 1, 2, 0, null))) // no VC header
        assertEquals("48 kHz · estéreo", audioText(stereo))
        assertEquals("44,1 kHz · mono", audioText(CardAudio(44_100, 1, 16, supported = false)))
        assertEquals(stereo, cardAudio(null, playing = true)) // system input (e.g. UAC2) is still 48 kHz stereo
        assertNull(cardAudio(null, playing = false))
        val announced = CardAudio(44_100, 1, 16, supported = false)
        assertEquals(announced.copy(supported = true), cardAudio(announced, playing = true)) // BUG-02: playing = supported
        assertEquals(announced, cardAudio(announced, playing = false))
    }

    @Test fun `report has app, device, card and lists, nothing else`() {
        val report = cardReport(card, listOf(mode(VideoFormat.MJPEG, 1280, 720, 30)), stereo, "Screen Mirror 0.3.0", "Acme X1 · Android 14 (API 34)")
        assertEquals(
            """
            Screen Mirror 0.3.0
            Aparelho: Acme X1 · Android 14 (API 34)
            Placa: USB Video
            VID:PID 534d:2109 · UVC 1.00
            Vídeo:
              1280×720 · 30 fps · MJPEG
            Som: 48 kHz · estéreo · UAC · 16 bit
            """.trimIndent(),
            report,
        )
        val empty = cardReport(CardInfo("", 1, 2, 0, null), emptyList(), null, "a", "b")
        assertTrue(empty.contains("Placa: Placa de captura"))
        assertTrue(empty.contains("A placa não informou nenhum modo."))
        assertTrue(empty.endsWith("Som: Esta placa não envia som"))
    }

    @Test fun `a card announcing thousands of modes yields a bounded report (rule 4)`() {
        val modes = (1..5_000).map { mode(VideoFormat.MJPEG, it, it, 60, 30) }
        val report = cardReport(card, modes, stereo, "a", "b")
        assertTrue(report.length <= 4_000)
        assertTrue(report.contains("e mais ${5_000 - 48}"))
        assertFalse(videoLines(modes).isEmpty())
    }
}
