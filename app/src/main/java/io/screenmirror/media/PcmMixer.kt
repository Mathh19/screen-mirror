package io.screenmirror.media

import kotlin.math.roundToInt

/**
 * RN-19: the mic's mono PCM16 (queued by the mic thread) mixed into the card's stereo PCM16 (on the audio thread), for the
 * encoder only. A late mic is silence, so it never holds the card back; one that runs ahead drops its oldest samples.
 * After running dry it waits for [prime] samples again, so a mic chunk arriving just after a card chunk doesn't click.
 * ponytail: lag bounded by [capacity] (mic clock vs card clock), not resampled; resample if long recordings drift audibly.
 */
class PcmMixer(capacity: Int, private val prime: Int) {
    init { require(prime in 1..capacity) }

    private val ring = ShortArray(capacity)
    private var head = 0 // oldest sample
    private var size = 0
    private var primed = false

    /** Little-endian mono PCM16; past [capacity] the oldest samples go. */
    @Synchronized fun pushMic(pcm: ByteArray, len: Int) {
        var i = 0
        while (i + 1 < len) {
            if (size == ring.size) { head = (head + 1) % ring.size; size-- }
            ring[(head + size) % ring.size] = sample(pcm, i).toShort()
            size++
            i += 2
        }
    }

    /**
     * out[0, len) = card × [cardGain] + mic × [micGain] on both channels, clamped to 16 bits. [card] null = silence (only
     * the mic, when the card sends no audio). [out] may be [card]. A trailing partial frame is copied as it is.
     */
    @Synchronized fun mix(card: ByteArray?, len: Int, cardGain: Float, micGain: Float, out: ByteArray) {
        if (!primed && size >= prime) primed = true
        var i = 0
        while (i + 3 < len) {
            var mic = 0
            if (primed) {
                if (size > 0) { mic = ring[head].toInt(); head = (head + 1) % ring.size; size-- } else primed = false
            }
            val left = if (card != null) sample(card, i) else 0
            val right = if (card != null) sample(card, i + 2) else 0
            put(out, i, left * cardGain + mic * micGain)
            put(out, i + 2, right * cardGain + mic * micGain)
            i += 4
        }
        while (i < len) { out[i] = if (card != null) card[i] else 0; i++ }
    }

    @Synchronized fun clear() { head = 0; size = 0; primed = false }

    private fun sample(buf: ByteArray, i: Int) = (buf[i].toInt() and 0xFF) or (buf[i + 1].toInt() shl 8)

    private fun put(out: ByteArray, i: Int, value: Float) {
        val v = value.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
        out[i] = v.toByte()
        out[i + 1] = (v shr 8).toByte()
    }
}
