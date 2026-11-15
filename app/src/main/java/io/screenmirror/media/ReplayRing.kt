package io.screenmirror.media

import java.nio.ByteBuffer

/**
 * RN-13 replay buffer: the last [maxDurationUs] of encoded H.264 + AAC samples, in arrival order, inside [data]
 * (preallocated by the caller; no allocation per sample). Always starts at a video keyframe: space and time are
 * reclaimed by dropping whole GOPs from the start. Thread-safe (video and audio threads push, the worker saves).
 *
 * ponytail: memory only, so the 128 MB ceiling (RN-13) caps the duration; a cache-file ring would lift it if 2 min at
 * 1080p60 or 4K has to fit.
 */
class ReplayRing(private val data: ByteBuffer, private val maxDurationUs: Long, private val maxSamples: Int = 65_536) {
    class Sample(val offset: Int, val size: Int, val ptsUs: Long, val video: Boolean, val key: Boolean)

    /** [data] shares the ring's bytes; read each sample with absolute position/limit. */
    class Snapshot(val data: ByteBuffer, val samples: List<Sample>)

    private val offsets = IntArray(maxSamples)
    private val sizes = IntArray(maxSamples)
    private val pts = LongArray(maxSamples)
    private val flags = ByteArray(maxSamples)
    private var head = 0
    private var count = 0
    /** Next free byte. */
    private var write = 0
    private var lastVideoPtsUs = 0L
    private var frozen = false
    /** After [resume]: the frames dropped while frozen broke the GOP, so nothing goes in until the next keyframe. */
    private var awaitKey = false

    /**
     * Copies src's remaining bytes. Dropped while frozen, before the first keyframe (also the first after [resume]),
     * or larger than the whole ring.
     */
    @Synchronized fun push(src: ByteBuffer, ptsUs: Long, video: Boolean, key: Boolean) {
        val size = src.remaining()
        if (frozen || size <= 0 || size > data.capacity()) return
        val isKey = video && key
        if (awaitKey) { if (!isKey) return; awaitKey = false }
        if (isKey) trimTo(ptsUs - maxDurationUs)
        while (true) {
            if (count == 0 && !isKey) return
            if (count < maxSamples) {
                val at = place(size)
                if (at >= 0) { store(at, src, ptsUs, video, isKey); return }
            }
            dropGop()
        }
    }

    /** From the first keyframe to the newest video sample. */
    @Synchronized fun bufferedUs(): Long = if (count == 0) 0 else lastVideoPtsUs - pts[head]

    /**
     * Freezes the ring (pushes are dropped) until [resume], so the bytes can be muxed without a copy.
     * Audio older than the first keyframe is left out so both tracks start together. Null when empty.
     */
    @Synchronized fun snapshot(): Snapshot? {
        if (count == 0) return null
        frozen = true
        val start = pts[head]
        val samples = ArrayList<Sample>(count)
        for (i in 0 until count) {
            val j = index(i)
            val video = flags[j].toInt() and VIDEO != 0
            if (video || pts[j] >= start) samples += Sample(offsets[j], sizes[j], pts[j], video, flags[j].toInt() and KEY != 0)
        }
        return Snapshot(data.duplicate(), samples)
    }

    // ponytail: the seconds spent muxing never enter the ring (BUG-02, accepted): it keeps its content and goes on from
    // the next keyframe, leaving a gap. A pinned-cursor eviction would let it keep filling during the save if that matters.
    /** Ends a [snapshot]: keeps what is buffered (a 2nd save may overlap the 1st) and accepts pushes again. */
    @Synchronized fun resume() {
        frozen = false
        awaitKey = true
    }

    /** Drops leading GOPs while the next one still starts at or before [startUs]. */
    private fun trimTo(startUs: Long) {
        while (count > 0) {
            val next = (1 until count).firstOrNull { isKey(index(it)) } ?: return
            if (pts[index(next)] > startUs) return
            dropGop()
        }
    }

    /** Byte offset where [size] bytes fit without touching live samples, or -1. */
    private fun place(size: Int): Int {
        if (count == 0) return 0
        val start = offsets[head]
        return if (write > start) { // live bytes = [start, write)
            when {
                write + size <= data.capacity() -> write
                size < start -> 0 // wrap; the tail past `write` stays unused until the head passes it
                else -> -1
            }
        } else { // wrapped: live bytes = [start, end) + [0, write); strict < keeps write != start
            if (write + size < start) write else -1
        }
    }

    private fun store(at: Int, src: ByteBuffer, ptsUs: Long, video: Boolean, key: Boolean) {
        data.position(at)
        data.put(src)
        val j = index(count)
        offsets[j] = at; sizes[j] = data.position() - at; pts[j] = ptsUs
        flags[j] = ((if (video) VIDEO else 0) or (if (key) KEY else 0)).toByte()
        count++
        write = data.position()
        if (video) lastVideoPtsUs = ptsUs
    }

    /** Removes the first GOP: the head keyframe and everything up to the next keyframe. */
    private fun dropGop() {
        do {
            head = (head + 1) % maxSamples
            count--
        } while (count > 0 && !isKey(head))
        if (count == 0) { head = 0; write = 0 }
    }

    private fun isKey(j: Int) = flags[j].toInt() == VIDEO or KEY

    private fun index(i: Int) = (head + i) % maxSamples

    private companion object {
        const val VIDEO = 1
        const val KEY = 2
    }
}
