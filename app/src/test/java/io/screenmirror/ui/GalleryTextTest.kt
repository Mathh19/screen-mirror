package io.screenmirror.ui

import io.screenmirror.domain.RenameError
import io.screenmirror.domain.SavedVideo
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class GalleryTextTest {
    private val zone = ZoneId.of("America/Sao_Paulo")
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int) = LocalDateTime.of(y, mo, d, h, mi).atZone(zone).toInstant().toEpochMilli()
    private val now = at(2026, 11, 22, 18, 0)

    @Test fun `day labels`() {
        assertEquals("Hoje", dayText(at(2026, 11, 22, 0, 5), now, zone))
        assertEquals("Ontem", dayText(at(2026, 11, 21, 23, 59), now, zone))
        assertEquals("3 nov", dayText(at(2026, 11, 3, 10, 0), now, zone))
        assertEquals("22 nov 2025", dayText(at(2025, 11, 22, 10, 0), now, zone))
    }

    @Test fun `sizes in SI`() {
        assertEquals("1,2 GB", sizeText(1_299_999_999))
        assertEquals("1,0 GB", sizeText(1_000_000_000))
        assertEquals("999 MB", sizeText(999_999_999))
        assertEquals("1 MB", sizeText(10))
    }

    @Test fun `durations shown and spoken`() {
        assertEquals("0:42", durationText(42_900))
        assertEquals("12:04", durationText(724_000))
        assertEquals("1:05:00", durationText(3_900_000))
        assertEquals("12 minutos e 4 segundos", durationSpoken(724_000))
        assertEquals("1 hora e 5 minutos", durationSpoken(3_900_000))
        assertEquals("1 hora, 1 minuto e 1 segundo", durationSpoken(3_661_000))
        assertEquals("42 segundos", durationSpoken(42_000))
    }

    @Test fun `card caption, header and thumbnail description`() {
        val replay = SavedVideo(1, "Replay_20261122_143200.mp4", at(2026, 11, 22, 14, 32), 724_000, 1_200_000_000)
        assertEquals("Hoje · 14:32 · 1,2 GB", videoCaption(replay, now, zone))
        assertEquals(
            "Assistir Replay_20261122_143200. Replay, 12 minutos e 4 segundos, hoje às 14:32, 1,2 GB",
            playDescription(replay, now, zone),
        )
        val unscanned = replay.copy(name = "Final.mp4", durationMs = 0, addedMs = at(2026, 11, 21, 9, 5))
        assertEquals("Assistir Final. Ontem às 09:05, 1,2 GB", playDescription(unscanned, now, zone))
        assertEquals("1 vídeo · 1,2 GB", librarySummary(listOf(replay)))
        assertEquals("2 vídeos · 2,4 GB", librarySummary(listOf(replay, unscanned)))
    }

    @Test fun `rename messages`() {
        assertEquals("Digite um nome.", renameErrorText(RenameError.EMPTY))
        assertEquals("Não use / \\ : * ? \" < > | nem ponto no início.", renameErrorText(RenameError.INVALID))
    }
}
