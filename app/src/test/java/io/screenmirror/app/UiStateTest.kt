package io.screenmirror.app

import org.junit.Assert.assertEquals
import org.junit.Test

class UiStateTest {
    @Test fun `reconnecting clears connection notices but keeps recording and lock ones`() {
        val all = Notice.entries.mapIndexed { i, n -> NoticeItem(n, id = i.toLong()) } // explicit id: no SystemClock on the JVM
        val kept = UiState(notices = all).withoutConnectionNotices().notices.map { it.notice }
        assertEquals(listOf(Notice.RECORDING_SAVED, Notice.RECORDING_FAILED, Notice.REPLAY_SAVED, Notice.REPLAY_FAILED, Notice.LOW_STORAGE, Notice.REPLAY_LOW_STORAGE, Notice.TOUCH_LOCKED), kept)
    }
}
