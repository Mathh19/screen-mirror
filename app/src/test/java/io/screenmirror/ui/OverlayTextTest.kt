package io.screenmirror.ui

import io.screenmirror.app.Notice
import io.screenmirror.domain.Guides
import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayTextTest {
    @Test fun `space left in hours and minutes`() {
        assertEquals("Espaço para ~4 h 50 min", spaceLeftText(4 * 3600 + 50 * 60 + 59))
        assertEquals("Espaço para ~1 h 0 min", spaceLeftText(3600))
        assertEquals("Espaço para ~59 min", spaceLeftText(3599))
        assertEquals("Espaço para menos de 1 min", spaceLeftText(59))
        assertEquals("Espaço para menos de 1 min", spaceLeftText(-10)) // elapsed past the estimate
    }

    @Test fun `the line under the timer is whichever ends first`() {
        assertEquals("Para sozinha em ~17 min", recordingSubline(17 * 60 + 56, 3_600))
        assertEquals("Para sozinha em ~1 h 05 min", recordingSubline(3_900, 10_000))
        assertEquals("Para sozinha em 42 s", recordingSubline(42, 10_000))
        assertEquals("Espaço para ~10 min", recordingSubline(3_600, 600)) // space runs out first
        assertEquals("Espaço para ~10 min", recordingSubline(null, 600))
        assertEquals("para em ~17 min", tvTimerText(17 * 60))
        assertEquals("gravando, para sozinha em 17 minutos", timerSpoken(17 * 60 + 30))
        assertEquals("gravando, para sozinha em 1 hora e 5 minutos", timerSpoken(3_900))
        assertEquals("gravando, para sozinha em 2 horas", timerSpoken(7_200))
        assertEquals("gravando, para sozinha em 1 segundo", timerSpoken(1))
    }

    @Test fun `elapsed timer`() {
        assertEquals("00:42", elapsedText(42))
        assertEquals("61:05", elapsedText(3665))
    }

    @Test fun `zoom value uses a decimal comma`() {
        assertEquals("2,0×", zoomText(2f))
        assertEquals("1,5×", zoomText(1.53f))
    }

    @Test fun `guide lines split the image in thirds or a 4x4 grid`() {
        assertEquals(listOf(1 / 3f, 2 / 3f), guideLines(Guides.THIRDS))
        assertEquals(listOf(0.25f, 0.5f, 0.75f), guideLines(Guides.GRID))
        assertEquals(emptyList<Float>(), guideLines(Guides.SAFE_AREA))
    }

    @Test fun `I-09 only replay and timer outcomes become a Toast in the floating window`() {
        assertEquals("Replay salvo em Filmes/ScreenMirror", pipToast(Notice.REPLAY_SAVED))
        assertEquals("Não foi possível salvar o replay. Abra o app para ver o motivo.", pipToast(Notice.REPLAY_FAILED))
        assertEquals("Tempo do timer acabou. Gravação salva em Filmes/ScreenMirror", pipToast(Notice.TIMER_SAVED)) // BUG-02
        assertEquals(null, pipToast(Notice.SIGNAL_LOST)) // waits for the app
    }

    @Test fun `sound meter steps`() {
        assertEquals(0, meterBars(-1f))
        assertEquals(0, meterBars(0f))
        assertEquals(1, meterBars(0.05f))
        assertEquals(2, meterBars(0.2f))
        assertEquals(3, meterBars(0.9f))
    }
}
