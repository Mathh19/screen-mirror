package io.screenmirror.ui

import io.screenmirror.app.UiState
import io.screenmirror.domain.HevcFallback
import io.screenmirror.domain.RecordQuality
import io.screenmirror.domain.TIMER_MINUTES
import io.screenmirror.domain.VideoFormat
import io.screenmirror.domain.VideoMode
import io.screenmirror.media.AudioMonitor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
        val h264 = recordBitrate(UiState())
        assertEquals("100 GB livres · cerca de 17 h em 1080p", storageText(100_000_000_000, h264))
        assertEquals("2,0 GB livres · menos de 1 h em 1080p", storageText(2_000_000_000, h264))
        assertEquals("0,9 GB livres · menos de 1 h em 1080p", storageText(999_999_999, h264))
        assertEquals("9,9 GB livres · cerca de 1 h em 1080p", storageText(9_999_999_999, h264))
        assertEquals("10 GB livres · cerca de 1 h em 1080p", storageText(10_000_000_000, h264))
        assertEquals("0,0 GB livres · menos de 1 h em 1080p", storageText(-1, h264))
    }

    @Test fun `the estimate follows quality and an H265 that is really in use`() {
        val economy = UiState(quality = RecordQuality.ECONOMY)
        assertEquals("100 GB livres · cerca de 35 h em 1080p", storageText(100_000_000_000, recordBitrate(economy)))
        val hevc = UiState(hevc = true, hevcAvailable = true)
        assertEquals("100 GB livres · cerca de 29 h em 1080p", storageText(100_000_000_000, recordBitrate(hevc)))
        assertEquals(recordBitrate(UiState()), recordBitrate(hevc.copy(hevcFallback = HevcFallback.MODE_UNSUPPORTED)))
    }

    @Test fun `timer chips and why H265 is not in use`() {
        assertEquals(listOf("Desligado", "15 min", "30 min", "1 h", "2 h"), TIMER_MINUTES.map(::timerLabel))
        assertEquals(listOf("Timer desligado", "15 minutos", "30 minutos", "1 hora", "2 horas"), TIMER_MINUTES.map(::timerDescription))
        assertNull(hevcFallbackText(null))
        assertNull(hevcFallbackText(HevcFallback.NO_ENCODER))
        assertTrue(hevcFallbackText(HevcFallback.ENCODER_FAILED)!!.endsWith("usa H.264."))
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

    @Test fun `narration caption - blocked wins, then denied forever while off, else what it does`() {
        val idle = "Sua voz entra só no vídeo gravado e no replay. Ela não sai no alto-falante."
        assertEquals(idle, narrationCaption(UiState()))
        assertEquals("Sem permissão de microfone. Libere em Configurações do Android.", narrationCaption(UiState(micDeniedForever = true)))
        assertEquals(idle, narrationCaption(UiState(micDeniedForever = true, narrationOn = true)))
        assertEquals("Este aparelho não deixa usar o microfone junto com o som da placa.", narrationCaption(UiState(narrationBlocked = true, micDeniedForever = true)))
    }
}
