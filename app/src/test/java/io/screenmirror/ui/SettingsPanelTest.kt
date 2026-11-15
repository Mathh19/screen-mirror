package io.screenmirror.ui

import io.screenmirror.domain.VideoFormat
import io.screenmirror.domain.VideoMode
import io.screenmirror.media.AudioMonitor
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsPanelTest {
    private fun mode(format: VideoFormat, w: Int, h: Int, vararg fps: Int) =
        VideoMode(format, format.ordinal + 1, 1, w, h, fps.map { 10_000_000 / it }, w * h * 2)

    @Test fun `resolution chips - largest first, MJPEG before tagged YUY2, unsupported only when nothing else shows that size`() {
        val modes = listOf(
            mode(VideoFormat.YUY2, 1280, 720, 10),
            mode(VideoFormat.MJPEG, 1280, 720, 60),
            mode(VideoFormat.YUY2, 640, 480, 30),
            mode(VideoFormat.UNSUPPORTED, 1280, 720, 30),
            mode(VideoFormat.UNSUPPORTED, 3840, 2160, 30),
            mode(VideoFormat.MJPEG, 1920, 1080, 30),
        )
        assertEquals(
            listOf("1920×1080" to null, "1280×720" to null, "1280×720" to "sem compressão", "640×480" to null, "3840×2160" to "não suportado"),
            resolutionOptions(modes).map { (m, suffix) -> m.label to suffix },
        )
    }

    @Test fun `free space and hours at 1080p`() {
        assertEquals("100 GB livres · cerca de 17 h em 1080p", storageText(100_000_000_000))
        assertEquals("2,0 GB livres · menos de 1 h em 1080p", storageText(2_000_000_000))
        assertEquals("0,9 GB livres · menos de 1 h em 1080p", storageText(999_999_999))
        assertEquals("9,9 GB livres · cerca de 1 h em 1080p", storageText(9_999_999_999))
        assertEquals("10 GB livres · cerca de 1 h em 1080p", storageText(10_000_000_000))
        assertEquals("0,0 GB livres · menos de 1 h em 1080p", storageText(-1))
    }

    @Test fun `sound states of section 7_4`() {
        assertEquals("Desligado. O vídeo continua normal." to null, soundStatus(false, AudioMonitor.Result.STARTED, 0.5f, "X"))
        assertEquals(Tokens.TextSecondary, soundStatus(true, null, 0f, null).second)
        assertEquals("Conectando ao som da placa…", soundStatus(true, AudioMonitor.Result.STARTED, -1f, "X").first)
        assertEquals("Recebendo áudio de Placa" to Tokens.Mint, soundStatus(true, AudioMonitor.Result.STARTED, 0.3f, "Placa"))
        assertEquals(Tokens.Yellow, soundStatus(true, AudioMonitor.Result.STARTED, 0f, "Placa").second)
        assertEquals(Tokens.Yellow, soundStatus(true, AudioMonitor.Result.NO_PERMISSION, 0f, null).second)
        assertEquals("Esta placa não envia som", soundStatus(true, AudioMonitor.Result.NO_DEVICE, 0f, null).first)
        assertEquals(Tokens.Red, soundStatus(true, AudioMonitor.Result.FAILED, 0f, null).second)
        assertEquals("Silenciado. A gravação continua com som." to null, soundStatus(true, AudioMonitor.Result.STARTED, 0.3f, "Placa", muted = true))
        assertEquals("Esta placa não envia som", soundStatus(true, AudioMonitor.Result.NO_DEVICE, 0f, null, muted = true).first)
    }
}
