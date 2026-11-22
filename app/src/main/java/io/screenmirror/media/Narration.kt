package io.screenmirror.media

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock

/**
 * RN-19 / I-13: the device's microphone, mixed into what the encoder gets (recording and replay), never into the
 * AudioTrack. The controller runs it only while an encoder session exists with the narration on.
 * With the card's audio running, its thread calls [mix]; without it, the mic thread feeds [sink] itself (mic only).
 */
class Narration(private val context: Context) {
    /** TV boxes often have no microphone: the section is hidden (§14.4). */
    val available = context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)

    @Volatile var cardGain = 1f
        set(value) { field = value.coerceIn(0f, 1f) }
    @Volatile var micGain = 1f
        set(value) { field = value.coerceIn(0f, 1f) }

    /** Encoder input used only while the card sends no audio. */
    @Volatile var sink: ((ByteArray, Int) -> Unit)? = null

    /** Peak level 0..1 of the mic, ~4×/s while running. */
    @Volatile var onLevel: ((Float) -> Unit)? = null

    /** Called on the mic thread when capture dies (read error, or the system silenced it, e.g. a phone call). */
    @Volatile var onStopped: ((String?) -> Unit)? = null

    /** Why the last start() failed or the loop died; null when healthy. */
    @Volatile var lastError: String? = null
        private set

    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val mixer = PcmMixer(MAX_LAG_SAMPLES, PRIME_SAMPLES)
    private var record: AudioRecord? = null
    private var thread: Thread? = null
    @Volatile private var running = false
    /** Audio thread only. Grows (rarely) if the card hands a bigger chunk. */
    private var cardOut = ByteArray(STEREO_CHUNK_BYTES)
    @Volatile private var lastCardMixMs = 0L

    val isRunning get() = running

    /** True when capturing; else [lastError] says why. Opens the built-in mic, not the card (it may be an input too). */
    @SuppressLint("MissingPermission") // checked right below
    fun start(): Boolean {
        if (running) return true
        stop()
        lastError = null
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return fail("sem permissão")
        val min = AudioRecord.getMinBufferSize(AudioMonitor.SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) return fail("mic buffer size unsupported ($min)")
        val r = try {
            AudioRecord.Builder().setAudioSource(MediaRecorder.AudioSource.MIC)
                .setAudioFormat(
                    AudioFormat.Builder().setSampleRate(AudioMonitor.SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build(),
                )
                .setBufferSizeInBytes(maxOf(min, MONO_CHUNK_BYTES) * 2).build()
        } catch (e: Exception) { return fail("mic: ${e.message}") }
        if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); return fail("mic state=${r.state}") }
        builtInMic()?.let(r::setPreferredDevice)
        val started = runCatching { r.startRecording() }.isSuccess && r.recordingState == AudioRecord.RECORDSTATE_RECORDING
        if (!started || r.silenced()) { r.release(); return fail(if (started) "mic silenced" else "mic did not start") }
        mixer.clear()
        lastCardMixMs = SystemClock.elapsedRealtime() // give a running card one chunk to start pulling before the mic feeds alone
        record = r
        running = true
        thread = Thread({ loop(r) }, "narration").apply { start() }
        return true
    }

    fun stop() {
        running = false
        thread?.join()
        thread = null
        record?.run { runCatching { stop() }; release() }
        record = null
    }

    /** Audio thread: the card's PCM with the mic mixed in, or [card] itself (100%) when the mic isn't capturing. */
    fun mix(card: ByteArray, len: Int): ByteArray {
        if (!running) return card
        lastCardMixMs = SystemClock.elapsedRealtime()
        if (cardOut.size < len) cardOut = ByteArray(len)
        mixer.mix(card, len, cardGain, micGain, cardOut)
        return cardOut
    }

    private fun fail(reason: String): Boolean {
        lastError = reason
        return false
    }

    private fun builtInMic(): AudioDeviceInfo? =
        audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }

    private fun loop(r: AudioRecord) {
        val buf = ByteArray(MONO_CHUNK_BYTES)
        val out = ByteArray(STEREO_CHUNK_BYTES)
        var peak = 0
        var windowStart = SystemClock.elapsedRealtime()
        while (running) {
            val n = r.read(buf, 0, buf.size)
            if (n < 0) { die("mic read error $n"); return }
            if (n == 0) continue
            mixer.pushMic(buf, n)
            peak = maxOf(peak, AudioMonitor.peak16(buf, n))
            val now = SystemClock.elapsedRealtime()
            if (now - lastCardMixMs > CARD_IDLE_MS) { // the card isn't pulling: feed the encoder with the mic alone
                val stereoBytes = n / 2 * 4
                mixer.mix(null, stereoBytes, 0f, micGain, out)
                sink?.invoke(out, stereoBytes)
            }
            if (now - windowStart >= LEVEL_WINDOW_MS) {
                if (r.silenced()) { die("mic silenced"); return } // the system took the mic (e.g. a call): zeros from here on
                onLevel?.invoke(peak / 32768f)
                peak = 0
                windowStart = now
            }
        }
    }

    private fun die(reason: String) {
        if (!running) return // stop() raced the read
        lastError = reason
        running = false
        onStopped?.invoke(reason)
    }

    private companion object {
        /** 20 ms of 48 kHz mono 16-bit, and the same as stereo. */
        const val MONO_CHUNK_BYTES = AudioMonitor.SAMPLE_RATE / 50 * 2
        const val STEREO_CHUNK_BYTES = MONO_CHUNK_BYTES * AudioMonitor.CHANNELS
        /** 40 ms prime absorbs the card/mic chunk phase; 100 ms ceiling = the recorder's own A/V bound (MAX_AUDIO_DRIFT_US). */
        const val PRIME_SAMPLES = AudioMonitor.SAMPLE_RATE / 25
        const val MAX_LAG_SAMPLES = AudioMonitor.SAMPLE_RATE / 10
        const val CARD_IDLE_MS = 100L
        const val LEVEL_WINDOW_MS = 250L
    }
}

/** API 29+: the system muted this capture (another app or a call took the input); it then reads zeros. */
internal fun AudioRecord.silenced() = activeRecordingConfiguration?.isClientSilenced == true
