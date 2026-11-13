package io.screenmirror.app

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.screenmirror.domain.ScaleMode
import io.screenmirror.domain.Settings
import io.screenmirror.domain.VideoFormat
import io.screenmirror.domain.VideoMode
import io.screenmirror.domain.pickMode
import io.screenmirror.media.AudioMonitor
import io.screenmirror.media.FrameRenderer
import io.screenmirror.media.Recorder
import io.screenmirror.media.VideoPipeline
import io.screenmirror.usb.UsbAudioInput
import io.screenmirror.usb.UvcCamera
import io.screenmirror.usb.UvcNative
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

enum class Connection { NO_DEVICE, WAITING_PERMISSION, CONNECTING, STREAMING }

enum class Notice { RECORDING_SAVED, RECORDING_FAILED, LOW_STORAGE, SIGNAL_LOST, NO_SUPPORTED_FORMAT, OPEN_FAILED, MODE_FAILED, PERMISSION_DENIED, FPS_ADJUSTED;

    /** Errors stay on screen until dismissed; the rest auto-hide. */
    val isError get() = this != RECORDING_SAVED && this != FPS_ADJUSTED
}

data class UiState(
    val connection: Connection = Connection.NO_DEVICE,
    val modes: List<VideoMode> = emptyList(),
    val mode: VideoMode? = null,
    val fps: Int = 0,
    /** fps the device committed in probe/commit (may differ from [fps]). */
    val appliedFps: Int = 0,
    val measuredFps: Int = 0,
    val scale: ScaleMode = ScaleMode.FIT,
    val audioOn: Boolean = true,
    val audio: AudioMonitor.Result? = null,
    /** USB input name, failure reason and live peak level (0..1; -1 = not measured yet) — shown in the audio section. */
    val audioInput: String? = null,
    val audioError: String? = null,
    val audioLevel: Float = 0f,
    val volume: Float = 1f,
    val recording: Boolean = false,
    val recordingSince: Long = 0,
    val notice: Notice? = null,
    /** Technical reason behind [notice], shown small so field failures can be reported without adb. */
    val noticeDetail: String? = null,
)

/**
 * Owns the device session and every media component.
 * Threading: public methods are called on the main thread; all device/media work runs on one
 * worker thread that alone touches [camera], [recorder] and [settings]. [state] is written on main only.
 */
class MonitorController(private val context: Context, background: Int, private val requestAudioPermission: () -> Unit) {
    var state by mutableStateOf(UiState())
        private set

    val renderer = FrameRenderer(background)

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val usbManager = context.getSystemService(UsbManager::class.java)
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "device-worker") }
    private val audio = AudioMonitor(context)
    private val pipeline = VideoPipeline(
        renderer,
        onFps = { fps -> ui { it.copy(measuredFps = fps) } },
        onSignalLost = { detail ->
            work {
                val reason = detail ?: UvcNative.lastError()
                disconnect(Notice.SIGNAL_LOST)
                ui { it.copy(noticeDetail = reason) }
            }
        },
    )

    private var camera: UvcCamera? = null
    private var deviceName: String? = null
    private var recorder: Recorder? = null
    /** Mode/fps actually streaming (format included, unlike [settings]); null when stopped. */
    private var active: Pair<VideoMode, Int>? = null
    private var settings = loadSettings()

    private val audioDevices = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) {
            // The card's audio interface often appears a moment after the video one.
            val usb = added.any { it.isSource && (it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET) }
            if (usb) work { startAudioIfWanted() }
        }
    }

    init {
        renderer.scale = settings.scale
        audio.volume = settings.volume
        audio.onLevel = { level -> ui { it.copy(audioLevel = level) } }
        // B-06: runs on the audio thread; no restart here, AudioDeviceCallback/reconnect cover that.
        audio.onStopped = { reason ->
            Log.w(TAG, "audio stopped: $reason")
            work {
                if (audio.isRunning) return@work // a restart already took over; don't stop it or overwrite its state
                audio.stop() // BUG-03: release the USB interface the dead loop still holds
                ui { it.copy(audio = AudioMonitor.Result.FAILED, audioError = reason, audioLevel = 0f) }
            }
        }
        state = UiState(scale = settings.scale, audioOn = settings.audioOn, volume = settings.volume)
        audioManager.registerAudioDeviceCallback(audioDevices, main)
    }

    // ---- device lifecycle ------------------------------------------------------------------

    fun onWaitingPermission() = ui { it.copy(connection = Connection.WAITING_PERMISSION) }

    fun onPermissionDenied() {
        if (state.connection != Connection.STREAMING) ui { it.copy(connection = Connection.NO_DEVICE, notice = Notice.PERMISSION_DENIED, noticeDetail = null) }
    }

    fun connect(device: UsbDevice) = work {
        if (camera != null && deviceName == device.deviceName) return@work
        disconnect(null)
        ui { it.copy(connection = Connection.CONNECTING, notice = null, noticeDetail = null) }
        val cam = try {
            UvcCamera.open(usbManager, device)
        } catch (e: Exception) {
            Log.w(TAG, "open failed", e)
            ui { it.copy(connection = Connection.NO_DEVICE, notice = Notice.OPEN_FAILED, noticeDetail = e.message) }
            return@work
        }
        camera = cam
        deviceName = device.deviceName
        // Phones that don't expose the card as an audio input get it straight from USB (UAC1).
        audio.usbFallback = { UsbAudioInput.open(usbManager, device) }
        val modes = cam.info.modes
        val (mode, fps) = pickMode(modes, settings) ?: run {
            ui { it.copy(connection = Connection.NO_DEVICE, modes = modes, notice = Notice.NO_SUPPORTED_FORMAT, noticeDetail = formatsFound(modes)) }
            return@work
        }
        ui { it.copy(modes = modes) }
        startStream(mode, fps)
        startAudioIfWanted()
    }

    fun onDeviceDetached(device: UsbDevice) = work {
        if (device.deviceName == deviceName) disconnect(null)
    }

    /** App left the foreground: release the device and finalize any recording (RN-12). */
    fun suspend() = work { disconnect(null) }

    fun release() {
        audioManager.unregisterAudioDeviceCallback(audioDevices)
        work { disconnect(null) }
        worker.shutdown()
    }

    // ---- user actions ------------------------------------------------------------------------

    fun selectMode(mode: VideoMode) {
        if (state.recording || !mode.supported) return // RN-04, RN-02
        val fps = state.fps.takeIf { it in mode.fpsOptions } ?: mode.fpsOptions.first()
        work { startStream(mode, fps) }
    }

    fun selectFps(fps: Int) {
        val mode = state.mode ?: return
        if (state.recording || fps !in mode.fpsOptions) return // RN-04, RN-01
        work { startStream(mode, fps) }
    }

    fun setScale(scale: ScaleMode) {
        renderer.scale = scale
        ui { it.copy(scale = scale) }
        work { saveSettings(settings.copy(scale = scale)) }
    }

    fun setAudioOn(on: Boolean) {
        if (state.recording) return // track layout is fixed while recording
        ui { it.copy(audioOn = on) }
        work {
            saveSettings(settings.copy(audioOn = on))
            if (on) startAudioIfWanted() else { audio.stop(); ui { it.copy(audio = null, audioError = null, audioLevel = 0f) } }
        }
    }

    fun onAudioPermissionResult(granted: Boolean) {
        if (granted) work { startAudioIfWanted() }
    }

    fun setVolume(volume: Float) {
        audio.volume = volume
        ui { it.copy(volume = volume) }
        work { saveSettings(settings.copy(volume = volume)) }
    }

    fun toggleRecording() = work {
        if (recorder != null) stopRecording() else startRecording()
    }

    fun dismissNotice() = ui { it.copy(notice = null, noticeDetail = null) }

    // ---- worker-thread internals ---------------------------------------------------------------

    private fun startStream(mode: VideoMode, requested: Int, fallback: Pair<VideoMode, Int>? = active) {
        val cam = camera ?: return
        val fps = requested.takeIf { it in mode.fpsOptions } ?: mode.fpsOptions.firstOrNull() ?: return // RN-01
        active = null
        pipeline.stop() // also stops the native stream, flagged as intentional (BUG-01)
        cam.stop()
        val started = try {
            cam.start(mode, fps).also { pipeline.start(mode, it.maxFrameBytes) }
        } catch (e: Exception) {
            Log.w(TAG, "start ${mode.label}@$fps failed", e)
            val previous = fallback?.takeIf { it != mode to fps }
            if (previous != null) {
                startStream(previous.first, previous.second, fallback = null)
                ui { it.copy(notice = Notice.MODE_FAILED, noticeDetail = e.message) }
            } else {
                disconnect(Notice.MODE_FAILED)
                ui { it.copy(noticeDetail = e.message ?: UvcNative.lastError()) }
            }
            return
        }
        // Show what the device really applied; cheap capture cards may ignore the requested interval.
        val applied = started.appliedFps
        active = mode to fps
        saveSettings(settings.copy(width = mode.width, height = mode.height, fps = fps))
        ui {
            val adjusted = applied != fps
            it.copy(
                connection = Connection.STREAMING, mode = mode, fps = fps, appliedFps = applied, measuredFps = 0,
                notice = if (adjusted) Notice.FPS_ADJUSTED else it.notice,
                noticeDetail = if (adjusted) "pedido $fps fps · placa aplicou $applied fps" else it.noticeDetail,
            )
        }
    }

    private fun startAudioIfWanted() {
        if (!settings.audioOn || camera == null) return
        val result = audio.start()
        if (result == AudioMonitor.Result.NO_PERMISSION) main.post(requestAudioPermission)
        val input = audio.inputName
        val error = audio.lastError
        if (error != null) Log.w(TAG, "audio: $error")
        ui { it.copy(audio = result, audioInput = input, audioError = error, audioLevel = -1f) }
    }

    private fun startRecording() {
        val mode = active ?: return
        if (!Recorder.hasFreeSpace()) { // RN-08
            ui { it.copy(notice = Notice.LOW_STORAGE, noticeDetail = null) }
            return
        }
        val rec = try {
            Recorder.start(context, mode.first.width, mode.first.height, mode.second, withAudio = audio.isRunning) // RN-06
        } catch (e: Exception) {
            Log.w(TAG, "recorder start failed", e)
            ui { it.copy(notice = Notice.RECORDING_FAILED, noticeDetail = null) }
            return
        }
        recorder = rec
        pipeline.recorder = rec
        audio.sink = rec::writeAudio
        ui { it.copy(recording = true, recordingSince = SystemClock.elapsedRealtime()) }
    }

    private fun stopRecording() {
        val rec = recorder ?: return
        recorder = null
        pipeline.recorder = null
        audio.sink = null
        val uri = runCatching { rec.stop() }.getOrNull()
        ui { it.copy(recording = false, notice = if (uri != null) Notice.RECORDING_SAVED else Notice.RECORDING_FAILED, noticeDetail = null) }
    }

    /** Technical detail for NO_SUPPORTED_FORMAT: what the card offers vs. what we decode (RN-02). */
    private fun formatsFound(modes: List<VideoMode>): String {
        val found = modes.map { if (it.format == VideoFormat.UNSUPPORTED) "outro" else "${it.format} sem fps válido" }
            .distinct().joinToString().ifEmpty { "nenhum" }
        return "Suportados: MJPEG, YUY2 · encontrados: $found"
    }

    private fun disconnect(notice: Notice?) {
        stopRecording() // RN-07: always finalize the file first
        audio.stop()
        audio.usbFallback = null
        pipeline.stop()
        camera?.stop()
        camera?.close()
        camera = null
        deviceName = null
        active = null
        ui { it.copy(connection = Connection.NO_DEVICE, mode = null, modes = emptyList(), measuredFps = 0, audio = null, audioError = null,
            notice = notice ?: it.notice, noticeDetail = if (notice != null) null else it.noticeDetail) }
    }

    private fun loadSettings() = Settings(
        width = prefs.getInt("w", 0),
        height = prefs.getInt("h", 0),
        fps = prefs.getInt("fps", 0),
        scale = runCatching { ScaleMode.valueOf(prefs.getString("scale", null)!!) }.getOrDefault(ScaleMode.FIT),
        audioOn = prefs.getBoolean("audio", true),
        volume = prefs.getFloat("volume", 1f),
    )

    private fun saveSettings(s: Settings) {
        settings = s
        prefs.edit().putInt("w", s.width).putInt("h", s.height).putInt("fps", s.fps)
            .putString("scale", s.scale.name).putBoolean("audio", s.audioOn).putFloat("volume", s.volume).apply()
    }

    /** BUG-02: callbacks may still fire after release() shut the worker down. */
    private fun work(block: () -> Unit) {
        try { worker.execute(block) } catch (e: RejectedExecutionException) { }
    }

    private fun ui(update: (UiState) -> UiState) {
        main.post { state = update(state) }
    }

    private companion object { const val TAG = "MonitorController" }
}
