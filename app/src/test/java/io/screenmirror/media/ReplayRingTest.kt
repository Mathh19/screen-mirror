package io.screenmirror.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer

class ReplayRingTest {
    private fun bytes(size: Int, fill: Int) = ByteBuffer.wrap(ByteArray(size) { fill.toByte() })

    /** 10 fps video, keyframe every [gop] frames, [size] bytes each; pts in seconds × 1e6. */
    private fun ReplayRing.video(frames: IntRange, gop: Int = 10, size: Int = 10) {
        for (f in frames) push(bytes(size, f), f * 100_000L, video = true, key = f % gop == 0)
    }

    @Test fun `starts at a keyframe and drops audio before it`() {
        val ring = ReplayRing(ByteBuffer.allocate(1_000), 60_000_000)
        ring.push(bytes(4, 1), 0, video = false, key = false) // before any video
        ring.push(bytes(10, 2), 0, video = true, key = false) // no keyframe yet
        assertNull(ring.snapshot())
        ring.push(bytes(10, 3), 100_000, video = true, key = true)
        ring.push(bytes(4, 4), 150_000, video = false, key = false)
        val s = ring.snapshot()!!
        assertEquals(listOf(true, false), s.samples.map { it.video })
        assertTrue(s.samples.first().key)
        assertEquals(3, s.data.get(s.samples.first().offset).toInt())
    }

    @Test fun `duration trims whole GOPs and keeps at least the duration`() {
        val ring = ReplayRing(ByteBuffer.allocate(10_000), 2_000_000) // 2 s
        ring.video(0..49) // 5 s, GOP = 1 s
        val s = ring.snapshot()!!
        assertEquals(2_000_000L, s.samples.first().ptsUs) // first kept keyframe: 4.9 - 2 s ≥ 2.0 s
        assertTrue(s.samples.first().key)
        assertEquals(2_900_000L, ring.bufferedUs())
    }

    @Test fun `byte ceiling drops oldest GOPs and wraps without corrupting samples`() {
        val ring = ReplayRing(ByteBuffer.allocate(250), 60_000_000) // room for 25 frames of 10 bytes
        ring.video(0..59)
        val s = ring.snapshot()!!
        assertTrue(s.samples.first().key)
        assertTrue(s.samples.sumOf { it.size } <= 250)
        assertEquals(5_900_000L, s.samples.last().ptsUs) // newest frame kept
        for (sample in s.samples) { // every sample still holds its own bytes
            val frame = (sample.ptsUs / 100_000).toInt()
            for (b in 0 until sample.size) assertEquals(frame.toByte(), s.data.get(sample.offset + b))
        }
    }

    @Test fun `audio stays aligned to the first keyframe after trimming`() {
        val ring = ReplayRing(ByteBuffer.allocate(10_000), 1_000_000)
        for (f in 0..29) {
            ring.push(bytes(10, f), f * 100_000L, video = true, key = f % 10 == 0)
            ring.push(bytes(4, f), f * 100_000L - 50_000, video = false, key = false) // audio 50 ms behind
        }
        val s = ring.snapshot()!!
        val start = s.samples.first().ptsUs
        assertTrue(s.samples.first().key)
        assertTrue(s.samples.filter { !it.video }.all { it.ptsUs >= start })
    }

    @Test fun `snapshot freezes until resume, which keeps the content and waits for a keyframe`() {
        val ring = ReplayRing(ByteBuffer.allocate(1_000), 60_000_000)
        ring.video(0..4)
        val count = ring.snapshot()!!.samples.size
        ring.video(5..9)
        assertEquals(count, ring.snapshot()!!.samples.size)
        ring.resume()
        assertEquals(400_000L, ring.bufferedUs()) // BUG-02: a save no longer empties it
        ring.video(11..12) // P-frames after the gap: their references were dropped while frozen
        ring.push(bytes(4, 0), 1_150_000, video = false, key = false)
        assertEquals(count, ring.snapshot()!!.samples.size)
        ring.resume()
        ring.video(20..21) // keyframe
        assertEquals(count + 2, ring.snapshot()!!.samples.size)
    }

    @Test fun `sample cap drops GOPs too`() {
        val ring = ReplayRing(ByteBuffer.allocate(10_000), 60_000_000, maxSamples = 15)
        ring.video(0..29)
        val s = ring.snapshot()!!
        assertTrue(s.samples.size <= 15)
        assertEquals(2_000_000L, s.samples.first().ptsUs)
    }
}
