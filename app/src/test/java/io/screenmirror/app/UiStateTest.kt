package io.screenmirror.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class UiStateTest {
    @Test fun `reconnecting clears connection notices but keeps recording and lock ones`() {
        val all = Notice.entries.mapIndexed { i, n -> NoticeItem(n, id = i.toLong()) } // explicit id: no SystemClock on the JVM
        val kept = UiState(notices = all).withoutConnectionNotices().notices.map { it.notice }
        assertEquals(listOf(Notice.RECORDING_SAVED, Notice.TIMER_SAVED, Notice.RECORDING_FAILED, Notice.REPLAY_SAVED, Notice.REPLAY_FAILED, Notice.LOW_STORAGE, Notice.REPLAY_LOW_STORAGE, Notice.TOUCH_LOCKED,
            Notice.VIDEO_DELETED, Notice.DELETE_FAILED, Notice.RENAME_FAILED, Notice.NO_PLAYER, Notice.MIC_DENIED, Notice.MIC_STOPPED), kept)
    }

    @Test fun `timer seconds left round up and only while recording`() {
        val rec = UiState(recording = true, recordingSince = 10_000, timerMinutes = 15)
        assertEquals(900L, rec.timerSecondsLeft(10_000))
        assertEquals(1L, rec.timerSecondsLeft(10_000 + 899_001))
        assertEquals(0L, rec.timerSecondsLeft(10_000 + 900_000))
        assertNull(rec.copy(timerMinutes = 0).timerSecondsLeft(10_000))
        assertNull(rec.copy(recording = false).timerSecondsLeft(10_000))
    }

    @Test fun `SEC-16 suspending then connecting again leaves the narration off`() {
        val live = UiState(connection = Connection.STREAMING, narrationOn = true, micActive = true, micLevel = 0.5f)
        val back = live.disconnected().copy(connection = Connection.CONNECTING) // suspend(), then connect() (RN-19)
        assertFalse(back.narrationOn)
        assertFalse(back.micActive)
        assertEquals(0f, back.micLevel)
    }
}
