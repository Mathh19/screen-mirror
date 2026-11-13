package io.screenmirror.media

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioLevelTest {
    private fun pcm(vararg samples: Int) = ByteArray(samples.size * 2).also { b ->
        samples.forEachIndexed { i, v -> b[2 * i] = v.toByte(); b[2 * i + 1] = (v shr 8).toByte() }
    }

    @Test fun `peak is the largest absolute little-endian sample`() {
        assertEquals(0, AudioMonitor.peak16(pcm(0, 0), 4))
        assertEquals(1000, AudioMonitor.peak16(pcm(10, -1000, 999), 6))
        assertEquals(32768, AudioMonitor.peak16(pcm(-32768, 32767), 4))
    }

    @Test fun `only full samples inside len are read`() {
        assertEquals(5, AudioMonitor.peak16(pcm(5, 30000), 3))
    }
}
