package io.screenmirror.media

import org.junit.Assert.assertEquals
import org.junit.Test

class PcmMixerTest {
    private fun pcm(vararg samples: Int) = ByteArray(samples.size * 2).also { b ->
        samples.forEachIndexed { i, v -> b[2 * i] = v.toByte(); b[2 * i + 1] = (v shr 8).toByte() }
    }

    private fun samples(b: ByteArray, len: Int = b.size) = (0 until len / 2).map { (b[2 * it].toInt() and 0xFF) or (b[2 * it + 1].toInt() shl 8) }

    /** Mixes stereo [card] (null = silence) of [frames] frames and returns the samples. */
    private fun PcmMixer.mixOut(card: ByteArray?, frames: Int, cardGain: Float = 1f, micGain: Float = 1f): List<Int> {
        val out = ByteArray(frames * 4)
        mix(card, out.size, cardGain, micGain, out)
        return samples(out)
    }

    @Test fun `mono mic goes to both channels, added to the card`() {
        val m = PcmMixer(capacity = 8, prime = 2)
        m.pushMic(pcm(100, -200), 4)
        assertEquals(listOf(1_100, 2_100, -200, 800), m.mixOut(pcm(1_000, 2_000, 0, 1_000), 2))
    }

    @Test fun `sums clamp to 16 bits instead of wrapping`() {
        val m = PcmMixer(capacity = 4, prime = 1)
        m.pushMic(pcm(30_000, -30_000), 4)
        assertEquals(listOf(32_767, 32_767, -32_768, -32_768), m.mixOut(pcm(10_000, 20_000, -10_000, -20_000), 2))
    }

    @Test fun `volumes at 0 and 100 percent`() {
        val m = PcmMixer(capacity = 4, prime = 1)
        m.pushMic(pcm(500), 2)
        assertEquals(listOf(500, 500), m.mixOut(pcm(1_000, -1_000), 1, cardGain = 0f)) // only the mic
        m.pushMic(pcm(500), 2)
        assertEquals(listOf(1_000, -1_000), m.mixOut(pcm(1_000, -1_000), 1, micGain = 0f)) // only the card, mic still consumed
        assertEquals(listOf(1_000, -1_000), m.mixOut(pcm(1_000, -1_000), 1))
    }

    @Test fun `no or late mic is silence and never holds the card back`() {
        val m = PcmMixer(capacity = 8, prime = 3)
        assertEquals(listOf(7, 8), m.mixOut(pcm(7, 8), 1)) // nothing yet
        m.pushMic(pcm(1, 2), 4)
        assertEquals(listOf(7, 8, 7, 8), m.mixOut(pcm(7, 8, 7, 8), 2)) // below prime: still waits
        m.pushMic(pcm(3), 2)
        // Primed: 3 mic samples for 4 frames, the 4th is silence and the mixer waits for prime again.
        assertEquals(listOf(1, 1, 2, 2, 3, 3, 0, 0), m.mixOut(null, 4))
        m.pushMic(pcm(4, 5), 4)
        assertEquals(listOf(0, 0), m.mixOut(null, 1)) // 2 < prime after running dry
    }

    @Test fun `a mic running ahead drops its oldest samples`() {
        val m = PcmMixer(capacity = 3, prime = 1)
        m.pushMic(pcm(1, 2, 3, 4, 5), 10)
        assertEquals(listOf(3, 3, 4, 4, 5, 5), m.mixOut(null, 3))
    }

    @Test fun `mixes in place and copies a trailing partial frame`() {
        val m = PcmMixer(capacity = 4, prime = 1)
        m.pushMic(pcm(10), 2)
        val buf = pcm(1, 2, 0x0305)
        m.mix(buf, 5, 1f, 1f, buf)
        assertEquals(listOf(11, 12), samples(buf, 4))
        assertEquals(5.toByte(), buf[4])
    }
}
