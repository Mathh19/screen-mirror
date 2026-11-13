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

/**
 * Plays the capture card's audio on the device (RF-05, ADR-002): the kernel already exposes the
 * card's UAC interface as a USB input device, so this is AudioRecord → AudioTrack.
 */
class AudioMonitor(private val context: Context) {
    enum class Result { STARTED, NO_PERMISSION, NO_DEVICE, FAILED }

    /** Receives every PCM chunk (48 kHz, stereo, 16-bit) while set — used by the recorder. */
    @Volatile var sink: ((ByteArray, Int) -> Unit)? = null

    /** Peak level 0..1 of the incoming audio, ~4×/s while running (diagnostics + UI meter). */
    @Volatile var onLevel: ((Float) -> Unit)? = null

    @Volatile var volume = 1f
        set(value) { field = value.coerceIn(0f, 1f); track?.setVolume(field) }

    /** Why the last start() failed or the loop died; null when healthy. */
    @Volatile var lastError: String? = null
        private set

    /** Name of the USB input in use (e.g. "USB Video"), for the UI. */
    @Volatile var inputName: String? = null
        private set

    private val audioManager = context.getSystemService(AudioManager::class.java)
    private var record: AudioRecord? = null
    private var track: AudioTrack? = null
    private var thread: Thread? = null
    @Volatile private var running = false

    val isRunning get() = running

    fun usbInput(): AudioDeviceInfo? = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
        .firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET }

    fun start(): Result {
        if (running) return Result.STARTED
        stop() // BUG-04: release a record/track left behind by a loop that died on error
        lastError = null
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return Result.NO_PERMISSION
        }
        val device = usbInput() ?: return Result.NO_DEVICE
        inputName = device.productName?.toString()
        val inMin = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        val outMin = AudioTrack.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        if (inMin <= 0 || outMin <= 0) return fail("buffer size unsupported (in=$inMin out=$outMin)")
        val r = openRecord(device, inMin) ?: return Result.FAILED
        val t = try {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(outMin)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .setTransferMode(AudioTrack.MODE_STREAM).build()
        } catch (e: Exception) { r.release(); return fail("AudioTrack: ${e.message}") }
        if (t.state != AudioTrack.STATE_INITIALIZED) { r.release(); t.release(); return fail("AudioTrack not initialized") }
        t.setVolume(volume)
        record = r; track = t; running = true
        r.startRecording(); t.play()
        if (r.recordingState != AudioRecord.RECORDSTATE_RECORDING) { stop(); return fail("recording did not start (input busy?)") }
        thread = Thread({ loop(r, t, inMin) }, "audio-monitor").apply { start() }
        return Result.STARTED
    }

    /**
     * Some HALs reject UNPROCESSED (or even MIC) for USB inputs, so try the sources from least to most processed.
     * The preferred device is set before startRecording so capture routes to the capture card.
     */
    @SuppressLint("MissingPermission") // checked in start()
    private fun openRecord(device: AudioDeviceInfo, inMin: Int): AudioRecord? {
        val format = AudioFormat.Builder().setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_IN_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
        val sources = buildList {
            if (audioManager.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true") add(MediaRecorder.AudioSource.UNPROCESSED)
            add(MediaRecorder.AudioSource.MIC)
            add(MediaRecorder.AudioSource.DEFAULT)
        }
        val errors = mutableListOf<String>()
        for (source in sources) {
            val r = try {
                AudioRecord.Builder().setAudioSource(source).setAudioFormat(format).setBufferSizeInBytes(inMin * 2).build()
            } catch (e: Exception) { errors += "src$source: ${e.message}"; continue }
            if (r.state == AudioRecord.STATE_INITIALIZED && r.setPreferredDevice(device)) return r
            errors += "src$source: state=${r.state}"
            r.release()
        }
        fail("AudioRecord: ${errors.joinToString("; ")}")
        return null
    }

    private fun fail(reason: String): Result {
        lastError = reason
        return Result.FAILED
    }

    fun stop() {
        running = false
        thread?.join()
        thread = null
        record?.run { stop(); release() }
        track?.run { stop(); release() }
        record = null; track = null
    }

    private fun loop(r: AudioRecord, t: AudioTrack, chunk: Int) {
        val buf = ByteArray(chunk)
        var peak = 0
        var windowStart = SystemClock.elapsedRealtime()
        while (running) {
            val n = r.read(buf, 0, buf.size)
            if (n <= 0) {
                if (n < 0) { lastError = "read error $n"; running = false } // device removed or error
                continue
            }
            t.write(buf, 0, n)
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
        private const val LEVEL_WINDOW_MS = 250L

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
