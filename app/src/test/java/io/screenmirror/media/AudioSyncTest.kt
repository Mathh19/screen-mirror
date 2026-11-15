package io.screenmirror.media

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioSyncTest {
    @Test fun `within the tolerance keeps the byte clock`() {
        assertEquals(AudioSync.KEEP, audioSync(ptsUs = 1_000_000, nowUs = 1_000_000))
        assertEquals(AudioSync.KEEP, audioSync(ptsUs = 1_000_000, nowUs = 1_000_000 + MAX_AUDIO_DRIFT_US))
        assertEquals(AudioSync.KEEP, audioSync(ptsUs = 1_000_000 + MAX_AUDIO_DRIFT_US, nowUs = 1_000_000))
    }

    @Test fun `sound back after a gap reanchors`() {
        // 5 s without PCM: the byte clock stayed where the sound stopped.
        assertEquals(AudioSync.REANCHOR, audioSync(ptsUs = 1_000_000, nowUs = 6_000_000))
        assertEquals(AudioSync.REANCHOR, audioSync(ptsUs = 1_000_000, nowUs = 1_000_001 + MAX_AUDIO_DRIFT_US))
    }

    @Test fun `byte clock ahead of now drops instead of going back`() {
        assertEquals(AudioSync.DROP, audioSync(ptsUs = 1_000_001 + MAX_AUDIO_DRIFT_US, nowUs = 1_000_000))
    }
}
