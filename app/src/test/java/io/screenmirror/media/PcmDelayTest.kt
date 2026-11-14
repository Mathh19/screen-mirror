package io.screenmirror.media

import org.junit.Assert.assertEquals
import org.junit.Test

class PcmDelayTest {
    private val out = ByteArray(8)
    private var next = 0

    /** Feeds a chunk of [n] increasing bytes and returns what came out. */
    private fun PcmDelay.feed(n: Int, delay: Int): List<Int> {
        val chunk = ByteArray(n) { (next++).toByte() }
        return out.copyOf(process(chunk, n, delay, out)).map { it.toInt() }
    }

    @Test fun `no delay passes chunks straight through`() {
        val d = PcmDelay(16)
        assertEquals(listOf(0, 1, 2, 3), d.feed(4, 0))
        assertEquals(listOf(4, 5, 6, 7), d.feed(4, 0))
    }

    @Test fun `delay holds back exactly delay bytes, across the ring wrap`() {
        val d = PcmDelay(12)
        assertEquals(emptyList<Int>(), d.feed(4, 8))
        assertEquals(emptyList<Int>(), d.feed(4, 8))
        assertEquals(listOf(0, 1, 2, 3), d.feed(4, 8))
        repeat(3) { d.feed(4, 8) } // wraps the 12-byte ring several times
        assertEquals(listOf(16, 17, 18, 19), d.feed(4, 8))
    }

    @Test fun `raising the delay pauses output, lowering it drops the oldest bytes`() {
        val d = PcmDelay(16)
        assertEquals(listOf(0, 1, 2, 3), d.feed(4, 0))
        assertEquals(emptyList<Int>(), d.feed(4, 8)) // 4..7 held
        assertEquals(emptyList<Int>(), d.feed(4, 8)) // 4..11 held
        assertEquals(listOf(4, 5, 6, 7), d.feed(4, 8))
        assertEquals(listOf(16, 17, 18, 19), d.feed(4, 0)) // 8..15 were late: dropped, latency back to 0
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a delay past the ring is refused instead of overflowing`() {
        PcmDelay(8).feed(4, 8)
    }

    @Test fun `bytes for a delay are whole 48 kHz stereo frames`() {
        assertEquals(57_600, PcmDelay.bytesFor(300, 48_000, 2))
        assertEquals(1_920, PcmDelay.bytesFor(10, 48_000, 2))
    }
}
