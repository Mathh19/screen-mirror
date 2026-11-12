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

/**
 * Plays the capture card's audio on the device (RF-05, ADR-002): the kernel already exposes the
 * card's UAC interface as a USB input device, so this is AudioRecord → AudioTrack.
 */
class AudioMonitor(private val context: Context) {
    enum class Result { STARTED, NO_PERMISSION, NO_DEVICE, FAILED }

    /** Receives every PCM chunk (48 kHz, stereo, 16-bit) while set — used by the recorder. */
    @Volatile var sink: ((ByteArray, Int) -> Unit)? = null

    @Volatile var volume = 1f
        set(value) { field = value.coerceIn(0f, 1f); track?.setVolume(field) }

    private val audioManager = context.getSystemService(AudioManager::class.java)
    private var record: AudioRecord? = null
    private var track: AudioTrack? = null
    private var thread: Thread? = null
    @Volatile private var running = false

    val isRunning get() = running

    fun usbInput(): AudioDeviceInfo? = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
        .firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET }

    @SuppressLint("MissingPermission") // checked explicitly below
    fun start(): Result {
        if (running) return Result.STARTED
        stop() // BUG-04: release a record/track left behind by a loop that died on error
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return Result.NO_PERMISSION
        }
        val device = usbInput() ?: return Result.NO_DEVICE
        val inFormat = AudioFormat.Builder().setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_IN_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
        val outFormat = AudioFormat.Builder().setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
        val unprocessed = audioManager.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
        val inMin = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        val outMin = AudioTrack.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        if (inMin <= 0 || outMin <= 0) return Result.FAILED
        val r = try {
            AudioRecord.Builder()
                .setAudioSource(if (unprocessed) MediaRecorder.AudioSource.UNPROCESSED else MediaRecorder.AudioSource.MIC)
                .setAudioFormat(inFormat).setBufferSizeInBytes(inMin * 2).build()
        } catch (e: Exception) { return Result.FAILED }
        val t = try {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
                .setAudioFormat(outFormat).setBufferSizeInBytes(outMin)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .setTransferMode(AudioTrack.MODE_STREAM).build()
        } catch (e: Exception) { r.release(); return Result.FAILED }
        if (r.state != AudioRecord.STATE_INITIALIZED || t.state != AudioTrack.STATE_INITIALIZED) {
            r.release(); t.release(); return Result.FAILED
        }
        r.setPreferredDevice(device)
        t.setVolume(volume)
        record = r; track = t; running = true
        r.startRecording(); t.play()
        thread = Thread({ loop(r, t, inMin) }, "audio-monitor").apply { start() }
        return Result.STARTED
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
        while (running) {
            val n = r.read(buf, 0, buf.size)
            if (n <= 0) {
                if (n < 0) running = false // device removed or error
                continue
            }
            t.write(buf, 0, n)
            sink?.invoke(buf, n)
        }
    }

    companion object {
        const val SAMPLE_RATE = 48_000
        const val CHANNELS = 2
    }
}
