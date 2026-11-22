package io.screenmirror.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RenameTest {
    @Test fun `valid names are trimmed and keep mp4`() {
        assertNull(renameError("  Final do campeonato ", listOf("Outro")))
        assertEquals("Final do campeonato.mp4", videoFileName("  Final do campeonato "))
        assertNull(renameError("a".repeat(VIDEO_NAME_MAX), emptyList()))
    }

    @Test fun `rename errors in spec order`() {
        assertEquals(RenameError.EMPTY, renameError("   ", emptyList()))
        "/\\:*?\"<>|".forEach { assertEquals(RenameError.INVALID, renameError("a${it}b", emptyList())) }
        assertEquals(RenameError.INVALID, renameError(".oculto", emptyList()))
        assertEquals(RenameError.INVALID, renameError("a\u0000b", emptyList()))
        assertEquals(RenameError.TOO_LONG, renameError("a".repeat(VIDEO_NAME_MAX + 1), emptyList()))
        assertEquals(RenameError.EXISTS, renameError("final", listOf("FINAL")))
        assertEquals(RenameError.INVALID, renameError("a/".repeat(VIDEO_NAME_MAX), listOf("a/")))
    }

    @Test fun `title drops the extension and replays are told by the prefix`() {
        val v = SavedVideo(1, "Replay_20261122_143200.MP4", 0, 0, 0)
        assertEquals("Replay_20261122_143200", v.title)
        assertTrue(v.replay)
        assertFalse(v.copy(name = "ScreenMirror_20261122.mp4").replay)
        assertEquals("sem extensão", v.copy(name = "sem extensão").title)
    }
}
