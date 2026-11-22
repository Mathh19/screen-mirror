package io.screenmirror.media

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.SystemClock
import io.screenmirror.domain.PcmSource

/**
 * Plays the capture card's audio on the device (RF-05).
 * Source order (ADR-002/ADR-006): the Android USB audio input when the system exposes it (needs RECORD_AUDIO);
 * otherwise [usbFallback], which reads UAC1 straight from the card — many phones never expose capture cards.
 */
class AudioMonitor(private val context: Context) {
    enum class Result { STARTED, NO_PERMISSION, NO_DEVICE, FAILED }

    /** Receives every PCM chunk (48 kHz, stereo, 16-bit) while set — used by the recorder. */
    @Volatile var sink: ((ByteArray, Int) -> Unit)? = null

    /** Peak level 0..1 of the incoming audio, ~4×/s while running (diagnostics + UI meter). */
    @Volatile var onLevel: ((Float) -> Unit)? = null

    /** Called on the audio thread with [lastError] when the loop dies on a read error (not on stop()). */
    @Volatile var onStopped: ((String?) -> Unit)? = null

    /** Opens the card's audio directly over USB; throws with a reportable reason. Set while a card is connected. */
    @Volatile var usbFallback: (() -> PcmSource)? = null

    @Volatile var volume = 1f
        set(value) { field = value.coerceIn(0f, 1f); track?.setVolume(playbackVolume) }

    /** I-14 / RN-15: silences the speaker only; [sink] (recording, replay) keeps getting the PCM. */
    @Volatile var muted = false
        set(value) { field = value; track?.setVolume(playbackVolume) }

    private val playbackVolume get() = if (muted) 0f else volume

    /** I-12: playback delay in ms (0..[MAX_DELAY_MS]), applied live; the recorder [sink] always gets undelayed PCM. */
    @Volatile var delayMs = 0
        set(value) { field = value.coerceIn(0, MAX_DELAY_MS) }

    /** Why the last start() failed or the loop died; null when healthy. Sanitized: it embeds USB data (SEC-04). */
    @Volatile var lastError: String? = null
        private set(value) { field = value?.let { deviceText(it, MAX_ERROR_CHARS) } }

    /** Name of the input in use, for the UI. Sanitized: iProduct comes straight from the device (SEC-03). */
    @Volatile var inputName: String? = null
        private set(value) { field = value?.let { deviceText(it, MAX_NAME_CHARS) }?.takeIf { it.isNotEmpty() } }

    private val audioManager = context.getSystemService(AudioManager::class.java)
    private var source: PcmSource? = null
    private var track: AudioTrack? = null
    private var thread: Thread? = null
    @Volatile private var running = false

    val isRunning get() = running

    /** RN-19: the card comes through the system's AudioRecord (ADR-002), the one capture the mic can conflict with. */
    val usesSystemInput get() = source is SystemSource

    /** RN-19: the system muted the card's AudioRecord (another capture, like the mic, took the input). */
    fun inputSilenced() = (source as? SystemSource)?.record?.silenced() == true

    fun usbInput(): AudioDeviceInfo? = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
        .firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET }

    fun start(): Result {
        if (running) return Result.STARTED
        stop() // BUG-04: release objects left behind by a loop that died on error
        lastError = null
        val granted = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val device = if (granted) usbInput() else null
        val choice = chooseSource(granted, device?.let { { openSystem(it) } }, usbFallback)
        lastError = choice.error
        val src = choice.source ?: return choice.result
        val outMin = AudioTrack.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        val t = try {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(maxOf(outMin, CHUNK_BYTES * 2))
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .setTransferMode(AudioTrack.MODE_STREAM).build()
        } catch (e: Exception) { src.close(); return fail("AudioTrack: ${e.message}") }
        if (t.state != AudioTrack.STATE_INITIALIZED) { src.close(); t.release(); return fail("AudioTrack not initialized") }
        t.setVolume(playbackVolume)
        source = src; track = t; running = true; inputName = src.name
        t.play()
        thread = Thread({ loop(src, t) }, "audio-monitor").apply { start() }
        return Result.STARTED
    }

    fun stop() {
        running = false
        thread?.join()
        thread = null
        source?.close()
        track?.run { stop(); release() }
        source = null; track = null
    }

    /**
     * Some HALs reject UNPROCESSED (or even MIC) for USB inputs, so try sources from least to most processed.
     * The preferred device is set before startRecording so capture routes to the capture card.
     */
    @SuppressLint("MissingPermission") // only called when RECORD_AUDIO is granted
    private fun openSystem(device: AudioDeviceInfo): PcmSource {
        val inMin = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        check(inMin > 0) { "AudioRecord buffer size unsupported ($inMin)" }
        val format = AudioFormat.Builder().setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_IN_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
        val sources = buildList {
            if (audioManager.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true") add(MediaRecorder.AudioSource.UNPROCESSED)
            add(MediaRecorder.AudioSource.MIC)
            add(MediaRecorder.AudioSource.DEFAULT)
        }
        val errors = mutableListOf<String>()
        for (audioSource in sources) {
            val r = try {
                AudioRecord.Builder().setAudioSource(audioSource).setAudioFormat(format).setBufferSizeInBytes(inMin * 2).build()
            } catch (e: Exception) { errors += "src$audioSource: ${e.message}"; continue }
            if (r.state == AudioRecord.STATE_INITIALIZED && r.setPreferredDevice(device)) {
                r.startRecording()
                if (r.recordingState == AudioRecord.RECORDSTATE_RECORDING) return SystemSource(r, device.productName?.toString() ?: "USB")
                errors += "src$audioSource: did not start"
            } else {
                errors += "src$audioSource: state=${r.state}"
            }
            r.release()
        }
        error("AudioRecord: ${errors.joinToString("; ")}")
    }

    private class SystemSource(val record: AudioRecord, override val name: String) : PcmSource {
        override fun read(buf: ByteArray) = record.read(buf, 0, buf.size)
        override fun close() { record.stop(); record.release() }
    }

    private fun fail(reason: String): Result {
        lastError = reason
        return Result.FAILED
    }

    private fun loop(src: PcmSource, t: AudioTrack) {
        val buf = ByteArray(CHUNK_BYTES)
        val out = ByteArray(CHUNK_BYTES)
        val delay = PcmDelay(PcmDelay.bytesFor(MAX_DELAY_MS, SAMPLE_RATE, CHANNELS) + CHUNK_BYTES)
        var peak = 0
        var windowStart = SystemClock.elapsedRealtime()
        while (running) {
            val n = src.read(buf)
            if (n <= 0) {
                if (n < 0 && running) { // device removed or error; a read failing during stop() is not reported
                    lastError = "read error $n"
                    running = false
                    onStopped?.invoke(lastError)
                }
                continue
            }
            val due = delay.process(buf, n, PcmDelay.bytesFor(delayMs, SAMPLE_RATE, CHANNELS), out)
            if (due > 0) t.write(out, 0, due)
            sink?.invoke(buf, n)
            peak = maxOf(peak, peak16(buf, n))
            val now = SystemClock.elapsedRealtime()
            if (now - windowStart >= LEVEL_WINDOW_MS) {
                onLevel?.invoke(peak / 32768f)
                peak = 0
                windowStart = now
            }
        }
    }

    companion object {
        const val SAMPLE_RATE = 48_000
        const val CHANNELS = 2
        /** Same ceiling as the UI slider (Tokens.AudioDelayMaxMs); sizes the delay ring (~56 KB). */
        const val MAX_DELAY_MS = 300
        private const val LEVEL_WINDOW_MS = 250L
        /** 20 ms of 48 kHz stereo 16-bit. */
        private const val CHUNK_BYTES = SAMPLE_RATE / 50 * CHANNELS * 2
        const val MAX_NAME_CHARS = 40
        private const val MAX_ERROR_CHARS = 200
        private val CONTROL = Regex("""[\p{Cc}\p{Zl}\p{Zp}]+""") // SEC-13: U+2028/2029 break lines too
        private val FORMAT = Regex("""\p{Cf}""")

        /**
         * Device-supplied text made safe to show (SEC-03/04): control chars and line/paragraph separators become a space, format chars
         * (bidi overrides, zero-width) are dropped, and anything over [max] chars is cut with "…".
         */
        fun deviceText(raw: String, max: Int): String {
            val clean = raw.replace(CONTROL, " ").replace(FORMAT, "").trim()
            if (clean.length <= max) return clean
            var end = max - 1 // room for the ellipsis
            if (clean[end - 1].isHighSurrogate()) end-- // never split a surrogate pair
            return clean.substring(0, end).trimEnd() + "…"
        }

        /** Outcome of [chooseSource]: [source] is set iff [result] is STARTED; [error] joins every failure reason. */
        class SourceChoice<T>(val source: T?, val result: Result, val error: String?)

        /**
         * Source policy (QA BUG-01/02): the system input ([openSystem], null when absent) only with RECORD_AUDIO;
         * if absent or it throws, [openFallback]. When both are out: NO_PERMISSION without the permission (the
         * controller asks for it — the system input may then work), else FAILED if something threw, else NO_DEVICE.
         */
        fun <T> chooseSource(granted: Boolean, openSystem: (() -> T)?, openFallback: (() -> T)?): SourceChoice<T> {
            val errors = mutableListOf<String>()
            fun attempt(open: (() -> T)?, prefix: String): T? = try { open?.invoke() } catch (e: Exception) {
                errors += prefix + e.message; null
            }
            val src = (if (granted) attempt(openSystem, "") else null) ?: attempt(openFallback, "USB direto: ")
            val error = errors.takeIf { it.isNotEmpty() }?.joinToString(" · ")
            val result = when {
                src != null -> Result.STARTED
                !granted -> Result.NO_PERMISSION
                error != null -> Result.FAILED
                else -> Result.NO_DEVICE
            }
            return SourceChoice(src, result, error)
        }

        /** Largest absolute sample in little-endian PCM16. */
        fun peak16(buf: ByteArray, len: Int): Int {
            var peak = 0
            var i = 0
            while (i + 1 < len) {
                val sample = (buf[i].toInt() and 0xFF) or (buf[i + 1].toInt() shl 8)
                peak = maxOf(peak, kotlin.math.abs(sample))
                i += 2
            }
            return peak
        }
    }
}
