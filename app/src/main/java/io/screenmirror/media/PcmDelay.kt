package io.screenmirror.media

/**
 * I-12: FIFO that holds PCM back by a delay that may change on the fly, for playback only (never the recording).
 * Fixed ring of [capacity] bytes, allocated once: it never holds more than the largest delay plus one chunk.
 * Raising the delay plays nothing until enough is buffered (a short silence); lowering it drops the oldest bytes,
 * so the latency really shrinks instead of piling up in the AudioTrack. Single thread only (the audio loop).
 */
class PcmDelay(private val capacity: Int) {
    private val ring = ByteArray(capacity)
    private var head = 0
    private var size = 0

    /**
     * Pushes [n] bytes of [input] and copies into [out] (≥ [n] bytes) what is now due, keeping [delayBytes] buffered.
     * Returns how many bytes to play. [delayBytes] and [n] must be whole frames; their sum must fit in [capacity].
     */
    fun process(input: ByteArray, n: Int, delayBytes: Int, out: ByteArray): Int {
        require(n + delayBytes <= capacity) { "delay $delayBytes + chunk $n > $capacity" }
        if (size > delayBytes) drop(size - delayBytes) // delay lowered: discard what would now be late
        push(input, n)
        val due = size - delayBytes
        if (due <= 0) return 0
        pop(out, due)
        return due
    }

    private fun drop(count: Int) {
        head = (head + count) % capacity
        size -= count
    }

    private fun push(src: ByteArray, n: Int) {
        val tail = (head + size) % capacity
        val first = minOf(n, capacity - tail)
        System.arraycopy(src, 0, ring, tail, first)
        System.arraycopy(src, first, ring, 0, n - first)
        size += n
    }

    private fun pop(dst: ByteArray, n: Int) {
        val first = minOf(n, capacity - head)
        System.arraycopy(ring, head, dst, 0, first)
        System.arraycopy(ring, 0, dst, first, n - first)
        drop(n)
    }

    companion object {
        /** Bytes for [ms] of PCM16 at [rate] Hz with [channels]; always whole frames. */
        fun bytesFor(ms: Int, rate: Int, channels: Int) = rate / 1000 * ms * channels * 2
    }
}
