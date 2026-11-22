package io.screenmirror.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.screenmirror.domain.CardInfo
import io.screenmirror.domain.CodecChoice
import io.screenmirror.domain.Guides
import io.screenmirror.domain.HevcFallback
import io.screenmirror.domain.RecordQuality
import io.screenmirror.domain.TIMER_MINUTES
import io.screenmirror.domain.Orientation
import io.screenmirror.domain.ScaleMode
import io.screenmirror.domain.Settings
import io.screenmirror.domain.VideoCodec
import io.screenmirror.domain.VideoFormat
import io.screenmirror.domain.AUDIO_BITRATE
import io.screenmirror.domain.VideoMode
import io.screenmirror.domain.REPLAY_SECONDS
import io.screenmirror.domain.chooseCodec
import io.screenmirror.domain.effectiveBitrate
import io.screenmirror.domain.pickMode
import io.screenmirror.domain.recordingSecondsLeft
import io.screenmirror.domain.replayBytes
import io.screenmirror.domain.replayDurations
import io.screenmirror.domain.replaySecondsFor
import io.screenmirror.domain.timerLeftMs
import io.screenmirror.media.AudioMonitor
import io.screenmirror.media.FrameRenderer
import io.screenmirror.media.Narration
import io.screenmirror.media.Recorder
import io.screenmirror.media.VideoPipeline
import io.screenmirror.usb.UsbAudioInput
import io.screenmirror.usb.UvcCamera
import io.screenmirror.usb.UvcNative
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

enum class Connection { NO_DEVICE, WAITING_PERMISSION, CONNECTING, STREAMING }

enum class Notice { RECORDING_SAVED, TIMER_SAVED, RECORDING_FAILED, REPLAY_SAVED, REPLAY_FAILED, LOW_STORAGE, REPLAY_LOW_STORAGE, SIGNAL_LOST, NO_SUPPORTED_FORMAT, OPEN_FAILED, MODE_FAILED, PERMISSION_DENIED, FPS_ADJUSTED, TOUCH_LOCKED,
    VIDEO_DELETED, DELETE_FAILED, RENAME_FAILED, NO_PLAYER, MIC_DENIED, MIC_STOPPED;

    /** §7.5: errors stay on screen until dismissed; the rest auto-hide. */
    val isError get() = this == RECORDING_FAILED || this == REPLAY_FAILED || this == OPEN_FAILED

    /** About the previous connection attempt; a new connect() clears these but keeps recording outcomes (BUG-04). */
    val isConnection get() = this !in setOf(RECORDING_SAVED, TIMER_SAVED, RECORDING_FAILED, REPLAY_SAVED, REPLAY_FAILED, LOW_STORAGE, REPLAY_LOW_STORAGE, TOUCH_LOCKED,
        VIDEO_DELETED, DELETE_FAILED, RENAME_FAILED, NO_PLAYER, MIC_DENIED, MIC_STOPPED)
}

/** One notice on screen; [detail] is the technical line, shown in mono so field failures can be reported without adb. */
data class NoticeItem(val notice: Notice, val detail: String? = null, val id: Long = SystemClock.elapsedRealtimeNanos())

data class UiState(
    val connection: Connection = Connection.NO_DEVICE,
    val modes: List<VideoMode> = emptyList(),
    /** I-20: set while a card is open (even with no usable format), null otherwise. */
    val card: CardInfo? = null,
    val mode: VideoMode? = null,
    val fps: Int = 0,
    /** fps the device committed in probe/commit (may differ from [fps]). */
    val appliedFps: Int = 0,
    val measuredFps: Int = 0,
    val scale: ScaleMode = ScaleMode.FIT,
    val orientation: Orientation = Orientation(),
    val guides: Guides = Guides.NONE,
    val audioOn: Boolean = true,
    val audio: AudioMonitor.Result? = null,
    /** USB input name, failure reason and live peak level (0..1; -1 = not measured yet) — shown in the audio section. */
    val audioInput: String? = null,
    val audioError: String? = null,
    val audioLevel: Float = 0f,
    val volume: Float = 1f,
    /** I-14: speaker only, never remembered (the app always opens with sound). */
    val muted: Boolean = false,
    val audioDelayMs: Int = 0,
    val recording: Boolean = false,
    /** Stop pressed, file still being finalized. */
    val saving: Boolean = false,
    val recordingSince: Long = 0,
    /** Estimated recording time that fit in free storage when recording started. */
    val recordingSecondsLeft: Long = 0,
    /** Last recording or replay saved in this session: the notice's Abrir (§14). The thumbnail comes from MediaStore. */
    val lastRecording: Uri? = null,
    /** RN-13: the user's switch (persisted). Active only when [replayDurations] isn't empty. */
    val replayOn: Boolean = false,
    /** Durations that fit the 128 MB ceiling in the current mode; empty with no mode or when none fits (4K60). */
    val replayDurations: List<Int> = emptyList(),
    /** Duration in use: the chosen one, or the longest that fits the current mode. */
    val replaySeconds: Int = 30,
    /** Seconds the buffer holds right now (updated ~1x/s). */
    val replayBufferedSeconds: Int = 0,
    val replaySaving: Boolean = false,
    /** RN-16: minutes, one of [TIMER_MINUTES] (0 = off). Session only, locked while recording. */
    val timerMinutes: Int = 0,
    /** RN-17 (persisted, locked while recording): applies to the recording and the replay. */
    val quality: RecordQuality = RecordQuality.STANDARD,
    /** The user's H.265 switch; offered only when [hevcAvailable]. */
    val hevc: Boolean = false,
    val hevcAvailable: Boolean = false,
    /** Why the current mode is encoded in H.264 although [hevc] is on; null otherwise. */
    val hevcFallback: HevcFallback? = null,
    /** RN-19 (I-13): the section is hidden without a microphone. */
    val narrationAvailable: Boolean = false,
    /** The switch; never remembered (every session starts off). */
    val narrationOn: Boolean = false,
    /** The device can't capture the mic alongside the card's system input: the switch is disabled with the reason. */
    val narrationBlocked: Boolean = false,
    /** RECORD_AUDIO denied with "don't ask again": §14.4 points to the Android settings. */
    val micDeniedForever: Boolean = false,
    /** The mic is capturing right now (privacy indicator and meter); level 0..1, -1 = not measured yet. */
    val micActive: Boolean = false,
    val micLevel: Float = 0f,
    /** RN-19 mix volumes (persisted, free while recording). */
    val cardMixVolume: Float = 1f,
    val micVolume: Float = 1f,
    /** Stacked, newest last (§4.2). */
    val notices: List<NoticeItem> = emptyList(),
) {
    /** Replaces any notice of the same kind, keeps at most [MAX_NOTICES]. */
    fun withNotice(notice: Notice, detail: String? = null) =
        copy(notices = (notices.filter { it.notice != notice } + NoticeItem(notice, detail)).takeLast(MAX_NOTICES))

    fun withoutConnectionNotices() = copy(notices = notices.filterNot { it.notice.isConnection })

    /** Device gone (detach, app left the foreground, failure). SEC-16: the narration goes off with the session (RN-19). */
    fun disconnected() = copy(
        connection = Connection.NO_DEVICE, mode = null, modes = emptyList(), card = null, measuredFps = 0, audio = null, audioError = null,
        replayDurations = emptyList(), replayBufferedSeconds = 0, narrationOn = false, micActive = false, micLevel = 0f,
    )

    /** Sound is reaching the speaker (or would, unmuted): what Silenciar and the volume gesture act on (§13.2). */
    val soundPlaying get() = audioOn && audio == AudioMonitor.Result.STARTED

    /** RN-13: the switch is on and some duration fits this mode, so the encoder keeps a ring. */
    val replayActive get() = replayOn && replayDurations.isNotEmpty()

    /** RN-16: whole seconds (rounded up) before the timer stops this recording; null when off or not recording. */
    fun timerSecondsLeft(nowMs: Long): Long? =
        if (!recording) null else timerLeftMs(recordingSince, nowMs, timerMinutes)?.let { (it + 999) / 1000 }

    private companion object { const val MAX_NOTICES = 3 }
}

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
    private val narration = Narration(context)
    /** RN-19: session only, so a forgotten switch never leaves the mic open with the replay on. */
    private var narrationOn = false
    /** RN-19: the mic cost the card's system input once; stays off for the session. */
    private var narrationBlocked = false
    /** Main thread: a narration switch-on waiting on the RECORD_AUDIO dialog. */
    private var narrationAsked = false
    private val pipeline = VideoPipeline(
        renderer,
        onFps = { fps ->
            val buffered = ((recorder?.replay?.bufferedUs() ?: 0L) / 1_000_000).toInt()
            ui { it.copy(measuredFps = fps, replayBufferedSeconds = buffered) }
        },
        onSignalLost = { detail ->
            work {
                disconnect(Notice.SIGNAL_LOST, detail ?: UvcNative.lastError())
            }
        },
    )

    private var camera: UvcCamera? = null
    private var deviceName: String? = null
    /** ADR-007 encoder session: alive while recording and/or while replay is active. Volatile: onFps reads it. */
    @Volatile private var recorder: Recorder? = null
    /** What [recorder] was opened with; null with no session. */
    private var recorderPlan: EncoderPlan? = null
    private var recording = false
    /** elapsedRealtime() at the recording start; tells the RN-16 timer callback which recording it belongs to. */
    private var recordingSince = 0L
    /** RN-16: session only (a forgotten timer must not stop a recording in a later session). */
    private var timerMinutes = 0
    /** RN-17: offered only with a hardware HEVC encoder (PO); MediaCodecList is device-constant. */
    private val hevcAvailable by lazy { Recorder.hevcEncoders(0, 0, 0).any { it.hardware } }
    /** Mode/fps where the HEVC encoder failed to configure/start: it records in H.264 there for the rest of the session. */
    private var hevcFailedIn: Pair<VideoMode, Int>? = null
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
        renderer.orientation = settings.orientation
        audio.volume = settings.volume
        audio.delayMs = settings.audioDelayMs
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
        narration.cardGain = settings.cardMixVolume
        narration.micGain = settings.micVolume
        narration.onLevel = { level -> ui { it.copy(micLevel = level) } }
        narration.onStopped = { reason ->
            Log.w(TAG, "mic stopped: $reason")
            work {
                if (narration.isRunning) return@work // a restart already took over
                narration.stop()
                narrationOn = false
                ui { it.copy(narrationOn = false, micActive = false, micLevel = 0f).withNotice(Notice.MIC_STOPPED, reason) }
                syncRecorder() // mic only: the replay drops its now silent audio track
            }
        }
        state = UiState(
            scale = settings.scale, orientation = settings.orientation, guides = settings.guides, audioOn = settings.audioOn,
            volume = settings.volume, audioDelayMs = audio.delayMs, replayOn = settings.replayOn, replaySeconds = settings.replaySeconds,
            quality = settings.quality, hevc = settings.hevc, narrationAvailable = narration.available,
            cardMixVolume = narration.cardGain, micVolume = narration.micGain,
        )
        audioManager.registerAudioDeviceCallback(audioDevices, main)
        work { publishEncoder() } // hevcAvailable: MediaCodecList stays off the main thread
    }

    // ---- device lifecycle ------------------------------------------------------------------

    fun onWaitingPermission() = ui { it.copy(connection = Connection.WAITING_PERMISSION) }

    fun onPermissionDenied() {
        if (state.connection != Connection.STREAMING) ui { it.copy(connection = Connection.NO_DEVICE).withNotice(Notice.PERMISSION_DENIED) }
    }

    fun connect(device: UsbDevice) = work {
        if (camera != null && deviceName == device.deviceName) return@work
        disconnect(null)
        ui { it.copy(connection = Connection.CONNECTING).withoutConnectionNotices() }
        val cam = try {
            UvcCamera.open(usbManager, device)
        } catch (e: Exception) {
            Log.w(TAG, "open failed", e)
            ui { it.copy(connection = Connection.NO_DEVICE).withNotice(Notice.OPEN_FAILED, e.message) }
            return@work
        }
        camera = cam
        deviceName = device.deviceName
        // Phones that don't expose the card as an audio input get it straight from USB (UAC1).
        audio.usbFallback = { UsbAudioInput.open(usbManager, device) }
        val modes = cam.info.modes
        val card = CardInfo(
            AudioMonitor.deviceText(device.productName ?: "", AudioMonitor.MAX_NAME_CHARS), // SEC-03: iProduct is device-supplied
            device.vendorId, device.productId, cam.info.uvcVersion, cam.audio,
        )
        val (mode, fps) = pickMode(modes, settings) ?: run {
            ui { it.copy(connection = Connection.NO_DEVICE, modes = modes, card = card).withNotice(Notice.NO_SUPPORTED_FORMAT, formatsFound(modes)) }
            return@work
        }
        ui { it.copy(modes = modes, card = card) }
        // BUG-06: video first, the encoder once the audio decision is known (it fixes the AAC track), not twice.
        startStream(mode, fps, openEncoder = false)
        startAudioIfWanted()
        syncRecorder() // no-op when startAudioIfWanted() already opened it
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

    /** Keeps the current fps when the new mode offers it (resolution chips); presets pass their own. */
    fun selectMode(mode: VideoMode, fps: Int = state.fps) {
        if (state.recording || !mode.supported) return // RN-04, RN-02
        val chosen = fps.takeIf { it in mode.fpsOptions } ?: mode.fpsOptions.first()
        work { switchTo(mode, chosen) }
    }

    fun selectFps(fps: Int) {
        val mode = state.mode ?: return
        if (state.recording || fps !in mode.fpsOptions) return // RN-04, RN-01
        work { switchTo(mode, fps) }
    }

    fun setScale(scale: ScaleMode) {
        renderer.scale = scale
        ui { it.copy(scale = scale) }
        work { saveSettings(settings.copy(scale = scale)) }
    }

    /** I-01. Locked while recording: it changes the file (§12.1). */
    fun setOrientation(orientation: Orientation) {
        if (state.recording) return
        work {
            if (recording) return@work // state.recording lags the worker (BUG-01)
            renderer.orientation = orientation
            recorder?.orientation = orientation // the replay follows it
            ui { it.copy(orientation = orientation) }
            saveSettings(settings.copy(orientation = orientation))
        }
    }

    /** I-04: screen only, so free while recording. */
    fun setGuides(guides: Guides) {
        ui { it.copy(guides = guides) }
        work { saveSettings(settings.copy(guides = guides)) }
    }

    fun setAudioOn(on: Boolean) {
        if (state.recording) return // track layout is fixed while recording
        ui { it.copy(audioOn = on) }
        work {
            saveSettings(settings.copy(audioOn = on))
            if (on) startAudioIfWanted() else {
                audio.stop()
                ui { it.copy(audio = null, audioError = null, audioLevel = 0f) }
                syncRecorder()
            }
        }
    }

    /** [deniedForever]: "don't ask again", so the dialog won't show anymore (§14.4 points to the Android settings). */
    fun onAudioPermissionResult(granted: Boolean, deniedForever: Boolean) {
        val narrate = narrationAsked
        narrationAsked = false
        if (granted) {
            work { startAudioIfWanted() } // before the mic: the card's input goes first (RN-19)
            if (narrate) setNarration(true)
        } else if (narrate) {
            ui { it.copy(micDeniedForever = deniedForever).withNotice(Notice.MIC_DENIED) }
        }
    }

    /** RN-19: locked while recording (it changes the file's audio); asks for the mic permission when switching on. */
    fun setNarration(on: Boolean) {
        if (state.recording || state.narrationBlocked || !narration.available) return
        if (on && context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            narrationAsked = true
            requestAudioPermission()
            return
        }
        work {
            if (recording) return@work // state.recording lags the worker (BUG-01)
            narrationOn = on
            ui { it.copy(narrationOn = on, micDeniedForever = false) }
            syncRecorder()
        }
    }

    fun setCardMixVolume(volume: Float) {
        narration.cardGain = volume
        val v = narration.cardGain
        ui { it.copy(cardMixVolume = v) }
        work { saveSettings(settings.copy(cardMixVolume = v)) }
    }

    fun setMicVolume(volume: Float) {
        narration.micGain = volume
        val v = narration.micGain
        ui { it.copy(micVolume = v) }
        work { saveSettings(settings.copy(micVolume = v)) }
    }

    /** Moving the volume (slider or gesture) also unmutes (§13.2). */
    fun setVolume(volume: Float) {
        audio.volume = volume
        audio.muted = false
        ui { it.copy(volume = volume, muted = false) }
        work { saveSettings(settings.copy(volume = volume)) }
    }

    /** I-14 / RN-15: speaker only; the recording and the replay keep the sound. */
    fun setMuted(muted: Boolean) {
        audio.muted = muted
        ui { it.copy(muted = muted) }
    }

    /** I-12: playback only, so free while recording (the file never gets the delay). */
    fun setAudioDelay(ms: Int) {
        audio.delayMs = ms
        val clamped = audio.delayMs
        ui { it.copy(audioDelayMs = clamped) }
        work { saveSettings(settings.copy(audioDelayMs = clamped)) }
    }

    /** Ignored while a replay is being saved: queued behind the save, it would land on a state the user didn't see (BUG-03). */
    fun toggleRecording() {
        if (state.replaySaving) return
        work { if (recording) { stopRecording(keepSession = true); syncRecorder() } else startRecording() }
    }

    /**
     * RN-13. [seconds] is one of [REPLAY_SECONDS] (null = keep the chosen one, which the UI doesn't see when it doesn't
     * fit); a duration that doesn't fit the mode falls back to the longest that does. Any change zeroes the buffer.
     * Locked while recording (BUG-04): the screen would show the new duration while the encoder kept the old ring.
     */
    fun setReplay(on: Boolean, seconds: Int? = null) {
        if (state.recording || (seconds != null && seconds !in REPLAY_SECONDS)) return
        work {
            if (recording) return@work // state.recording lags the worker (BUG-01)
            saveSettings(settings.copy(replayOn = on, replaySeconds = seconds ?: settings.replaySeconds))
            syncRecorder()
            publishEncoder()
        }
    }

    /** RN-16: [minutes] is one of [TIMER_MINUTES]; locked while recording. */
    fun setTimer(minutes: Int) {
        if (state.recording || minutes !in TIMER_MINUTES) return
        work {
            if (recording) return@work // state.recording lags the worker (BUG-01)
            timerMinutes = minutes
            ui { it.copy(timerMinutes = minutes) }
        }
    }

    /** RN-17: locked while recording; a change opens a new encoder session, which zeroes the replay. */
    fun setQuality(quality: RecordQuality) = changeEncoder { it.copy(quality = quality) }

    fun setHevc(on: Boolean) = changeEncoder { it.copy(hevc = on) }

    private fun changeEncoder(change: (Settings) -> Settings) {
        if (state.recording) return
        work {
            if (recording) return@work
            saveSettings(change(settings))
            syncRecorder()
            publishEncoder()
        }
    }

    /**
     * RN-13: writes the buffer to Movies/ScreenMirror, also while recording; same space rule as a recording (RN-08).
     * Muxing takes the worker for a few seconds, but never the encoders: they drain on the decode and audio threads, so
     * video, recording and the ring keep going (the ring drops pushes while frozen). Kept on the worker on purpose: a
     * close() can't unmap the ring under the muxer. The ring keeps its content, so a 2nd save may overlap the 1st.
     */
    fun saveReplay() {
        if (state.replaySaving) return // a 2nd tap (PiP action) while the 1st is queued or muxing
        // Set right away, not from the worker, so a Gravar tapped meanwhile already sees it (BUG-03).
        state = state.copy(replaySaving = true)
        work { saveReplayNow() }
    }

    private fun saveReplayNow() {
        val rec = recorder?.takeIf { (it.replay?.bufferedUs() ?: 0L) > 0 } ?: run {
            ui { it.copy(replaySaving = false) }
            return
        }
        if (Recorder.freeBytes() < Recorder.MIN_FREE_BYTES) {
            ui { it.copy(replaySaving = false).withNotice(Notice.REPLAY_LOW_STORAGE) }
            return
        }
        val result = runCatching { rec.saveReplay() }
        val uri = result.getOrNull()
        if (uri == null) Log.w(TAG, "replay save failed", result.exceptionOrNull())
        ui {
            val done = it.copy(replaySaving = false, lastRecording = uri ?: it.lastRecording)
            if (uri != null) done.withNotice(Notice.REPLAY_SAVED)
            else done.withNotice(Notice.REPLAY_FAILED, result.exceptionOrNull()?.message)
        }
    }

    /** UI-only notices (I-07 touch lock, I-17 gallery) share the same stack as the device ones. */
    fun showNotice(notice: Notice, detail: String? = null) = ui { it.withNotice(notice, detail) }

    fun dismissNotice(id: Long) = ui { s -> s.copy(notices = s.notices.filter { it.id != id }) }

    // ---- worker-thread internals ---------------------------------------------------------------

    /**
     * User-requested mode change. Re-checked here because `state.recording` lags the worker: a tap right after
     * Gravar would otherwise restart the stream under the recorder (BUG-01, RN-04/05). Same mode = no-op (BUG-03).
     */
    private fun switchTo(mode: VideoMode, fps: Int) {
        if (recording || active == mode to fps) return
        startStream(mode, fps)
    }

    /** [openEncoder] = false leaves the replay encoder to the caller. */
    private fun startStream(mode: VideoMode, requested: Int, fallback: Pair<VideoMode, Int>? = active, openEncoder: Boolean = true) {
        val cam = camera ?: return
        val fps = requested.takeIf { it in mode.fpsOptions } ?: mode.fpsOptions.firstOrNull() ?: return // RN-01
        active = null
        runCatching { closeRecorder() } // RN-13: a new mode zeroes the replay (never reached while recording, RN-04)
        pipeline.stop() // also stops the native stream, flagged as intentional (BUG-01)
        cam.stop()
        val started = try {
            cam.start(mode, fps).also { pipeline.start(mode, it.maxFrameBytes) }
        } catch (e: Exception) {
            Log.w(TAG, "start ${mode.label}@$fps failed", e)
            val previous = fallback?.takeIf { it != mode to fps }
            val detail = listOfNotNull("pedido ${mode.label} · $fps fps", e.message ?: UvcNative.lastError()).joinToString(" · ")
            if (previous != null) {
                startStream(previous.first, previous.second, fallback = null, openEncoder = openEncoder)
                // BUG-02: if the fallback failed too it already disconnected with OPEN_FAILED.
                if (active != null) ui { it.withNotice(Notice.MODE_FAILED, detail) }
            } else {
                disconnect(Notice.OPEN_FAILED, detail) // nothing to fall back to: the card never streamed
            }
            return
        }
        // Show what the device really applied; cheap capture cards may ignore the requested interval.
        val applied = started.appliedFps
        active = mode to fps
        saveSettings(settings.copy(width = mode.width, height = mode.height, fps = fps))
        ui {
            val streaming = it.copy(connection = Connection.STREAMING, mode = mode, fps = fps, appliedFps = applied, measuredFps = 0)
            if (applied == fps) streaming else streaming.withNotice(Notice.FPS_ADJUSTED, "pedido $fps fps · placa aplicou $applied fps")
        }
        if (openEncoder) syncRecorder()
    }

    private fun startAudioIfWanted() {
        if (!settings.audioOn || camera == null) return
        var result = audio.start()
        if (result == AudioMonitor.Result.FAILED && narration.isRunning) { // RN-19: the mic may hold the only input; the card wins
            narration.stop()
            result = audio.start()
            // Else the mic wasn't it: reopen it (or switch it off with MIC_STOPPED). BUG-01: syncRecorder() below skips the
            // mic while recording, so the recording reopens it here.
            if (result == AudioMonitor.Result.STARTED) blockNarration() else if (recording) syncMic(session = true)
        }
        if (narration.isRunning && audio.inputSilenced()) blockNarration()
        if (result == AudioMonitor.Result.NO_PERMISSION) main.post(requestAudioPermission)
        val input = audio.inputName
        val error = audio.lastError
        if (error != null) Log.w(TAG, "audio: $error")
        ui { it.copy(audio = result, audioInput = input, audioError = error, audioLevel = -1f) }
        syncRecorder() // the replay's audio track follows the input (RN-06)
    }

    private fun startRecording() {
        val plan = encoderPlan() ?: return
        val free = Recorder.freeBytes()
        if (free < Recorder.MIN_FREE_BYTES) { // RN-08
            ui { it.withNotice(Notice.LOW_STORAGE) }
            return
        }
        syncMic(session = true)
        val withAudio = hasAudio() // RN-06; the mic alone also needs the AAC track (RN-19)
        try {
            // ADR-007: reuse the replay's encoder; reopen it only if its audio track no longer matches.
            val rec = recorder?.takeIf { it.withAudio == withAudio && recorderPlan == plan } ?: run { closeRecorder(); openRecorder(plan) }
            rec.startRecording()
        } catch (e: Exception) {
            Log.w(TAG, "recorder start failed", e)
            ui { it.withNotice(Notice.RECORDING_FAILED, e.message) }
            syncRecorder() // drops an encoder opened just for this recording
            return
        }
        recording = true
        val since = SystemClock.elapsedRealtime()
        recordingSince = since
        val bitrate = recorderPlan?.bitrate ?: plan.bitrate // openRecorder may have fallen back to H.264
        val left = recordingSecondsLeft(free, bitrate + if (withAudio) AUDIO_BITRATE else 0)
        ui { it.copy(recording = true, recordingSince = since, recordingSecondsLeft = left) }
        checkTimer(since)
    }

    /**
     * RN-16: stops and saves like the Parar button once due, else checks again when it should be. Re-checked against
     * the clock because Handler delays run on uptime; a callback from an earlier recording finds another [since].
     */
    private fun checkTimer(since: Long) {
        if (!recording || recordingSince != since) return
        val left = timerLeftMs(since, SystemClock.elapsedRealtime(), timerMinutes) ?: return
        if (left > 0) main.postDelayed({ work { checkTimer(since) } }, left)
        else { stopRecording(keepSession = true, saved = Notice.TIMER_SAVED); syncRecorder() }
    }

    /** [keepSession]: the encoder goes on for the replay if it still has the ring the settings want. [saved] = success notice. */
    private fun stopRecording(keepSession: Boolean, saved: Notice = Notice.RECORDING_SAVED) {
        val rec = recorder?.takeIf { recording } ?: return
        recording = false
        ui { it.copy(saving = true) }
        val plan = encoderPlan()
        val keep = keepSession && plan != null && plan.hasRing && plan == recorderPlan
        val result = runCatching { if (keep) rec.stopRecording() else closeRecorder() }
        val uri = result.getOrNull()
        ui {
            val done = it.copy(recording = false, saving = false, lastRecording = uri ?: it.lastRecording)
            if (uri != null) done.withNotice(saved)
            else done.withNotice(Notice.RECORDING_FAILED, result.exceptionOrNull()?.message ?: "arquivo vazio")
        }
    }

    /** What an encoder session for the current mode and settings has: codec, bitrate (RN-17) and ring (RN-13). */
    private data class EncoderPlan(val bitrate: Int, val codec: CodecChoice, val ringBytes: Int, val ringSeconds: Int) {
        val hasRing get() = ringBytes > 0
    }

    /** Null when not streaming; no ring when replay is off or no duration fits. */
    private fun encoderPlan(): EncoderPlan? {
        val (mode, fps) = active ?: return null
        val encoders = if (settings.hevc) Recorder.hevcEncoders(mode.width, mode.height, fps) else emptyList()
        val codec = chooseCodec(settings.hevc, encoders, failed = hevcFailedIn == active)
        val bitrate = effectiveBitrate(mode.width, mode.height, fps, settings.quality, codec.codec)
        val seconds = if (settings.replayOn) replaySecondsFor(replayDurations(bitrate), settings.replaySeconds) else null
        return EncoderPlan(bitrate, codec, seconds?.let { replayBytes(bitrate, it).toInt() } ?: 0, seconds ?: 0)
    }

    /** Not recording: opens, reopens or closes the encoder so it matches what the replay needs now. Reopening zeroes it. */
    private fun syncRecorder() {
        if (recording) return
        val plan = encoderPlan()?.takeIf { it.hasRing }
        syncMic(session = plan != null)
        val rec = recorder
        if (rec != null && plan != null && plan == recorderPlan && rec.withAudio == hasAudio()) return
        runCatching { closeRecorder() }
        if (plan != null) {
            try {
                openRecorder(plan)
                // BUG-03: the H.264 fallback may leave no replay duration that fits; a ring-less encoder only records.
                if (recorderPlan?.hasRing == false) { runCatching { closeRecorder() }; syncMic(session = false) }
            } catch (e: Exception) {
                Log.w(TAG, "replay start failed", e)
                ui { it.withNotice(Notice.REPLAY_FAILED, e.message) }
            }
        }
        publishEncoder()
    }

    private fun hasAudio() = audio.isRunning || narration.isRunning

    /**
     * RN-19: the mic captures only for an encoder [session] with the narration on (the meter never opens it alone).
     * Opened after the card's input; if it can't start, or it silences the card's system input, the narration goes off.
     */
    private fun syncMic(session: Boolean) {
        if (!session || !narrationOn || narrationBlocked) {
            if (narration.isRunning) { narration.stop(); publishMic() }
            return
        }
        if (narration.isRunning) return
        val started = narration.start()
        when {
            // ponytail: any start failure next to the system input counts as the conflict; tell them apart if QA finds a false one
            !started && audio.usesSystemInput -> blockNarration()
            !started -> {
                narrationOn = false
                ui { it.copy(narrationOn = false, micActive = false, micLevel = 0f).withNotice(Notice.MIC_STOPPED, narration.lastError) }
            }
            audio.inputSilenced() -> blockNarration()
            else -> publishMic()
        }
    }

    /** RN-19: the device won't capture the mic with the card's sound; the sound stays, the switch is disabled with the reason. */
    private fun blockNarration() {
        Log.w(TAG, "narration blocked: ${narration.lastError}")
        narration.stop()
        narrationBlocked = true
        narrationOn = false
        ui { it.copy(narrationOn = false, narrationBlocked = true, micActive = false, micLevel = 0f) }
    }

    private fun publishMic() {
        val on = narration.isRunning
        ui { it.copy(micActive = on, micLevel = if (on) -1f else 0f) }
    }

    /**
     * Throws MediaCodec/ashmem errors (encoder can't do this size, no memory). An HEVC encoder that fails falls back to
     * H.264 in this mode without an error notice (PO): [UiState.hevcFallback] tells why.
     */
    private fun openRecorder(plan: EncoderPlan): Recorder = try {
        newRecorder(plan)
    } catch (e: Exception) {
        if (plan.codec.codec != VideoCodec.HEVC) throw e
        Log.w(TAG, "hevc encoder ${plan.codec.encoder} failed, using h264", e)
        hevcFailedIn = active
        newRecorder(checkNotNull(encoderPlan())).also { publishEncoder() }
    }

    private fun newRecorder(plan: EncoderPlan): Recorder {
        val (mode, fps) = checkNotNull(active) { "not streaming" }
        val rec = Recorder(
            context, mode.width, mode.height, fps, plan.bitrate, plan.codec, hasAudio(), renderer.orientation, plan.ringBytes, plan.ringSeconds,
        )
        recorder = rec
        recorderPlan = plan
        pipeline.recorder = rec
        audio.sink = { pcm, len -> rec.writeAudio(narration.mix(pcm, len), len) } // RN-19: the mix goes to the encoder only
        narration.sink = rec::writeAudio
        return rec
    }

    /** Stops the encoder; returns the Uri of a recording it was still writing (RN-07). */
    private fun closeRecorder(): Uri? {
        val rec = recorder ?: return null
        recorder = null
        recorderPlan = null
        pipeline.recorder = null
        audio.sink = null
        narration.sink = null
        return rec.close()
    }

    private fun publishEncoder() {
        val plan = encoderPlan()
        val durations = plan?.let { replayDurations(it.bitrate) }.orEmpty()
        val seconds = replaySecondsFor(durations, settings.replaySeconds) ?: settings.replaySeconds
        val s = settings
        val available = hevcAvailable
        ui {
            it.copy(
                replayOn = s.replayOn, replayDurations = durations, replaySeconds = seconds, replayBufferedSeconds = 0,
                quality = s.quality, hevc = s.hevc, hevcAvailable = available, hevcFallback = plan?.codec?.fallback,
            )
        }
    }

    /** Technical detail for NO_SUPPORTED_FORMAT: what the card offers vs. what we decode (RN-02). */
    private fun formatsFound(modes: List<VideoMode>): String {
        val found = modes.map { if (it.format == VideoFormat.UNSUPPORTED) it.formatName else "${it.format} sem fps válido" }
            .distinct().take(MAX_LISTED).joinToString().ifEmpty { "nenhum" } // SEC-04: the device decides how many
        return "Suportados: MJPEG, YUY2 · encontrados: $found"
    }

    private fun disconnect(notice: Notice?, detail: String? = null) {
        stopRecording(keepSession = false) // RN-07: always finalize the file first
        runCatching { closeRecorder() } // replay-only encoder (RN-12)
        narrationOn = false // SEC-16: a replug or coming back never reopens the mic by itself (RN-19)
        syncMic(session = false)
        audio.stop()
        audio.usbFallback = null
        pipeline.stop()
        camera?.stop()
        camera?.close()
        camera = null
        deviceName = null
        active = null
        ui { if (notice != null) it.disconnected().withNotice(notice, detail) else it.disconnected() }
    }

    private fun loadSettings() = Settings(
        width = prefs.getInt("w", 0),
        height = prefs.getInt("h", 0),
        fps = prefs.getInt("fps", 0),
        scale = runCatching { ScaleMode.valueOf(prefs.getString("scale", null)!!) }.getOrDefault(ScaleMode.FIT),
        audioOn = prefs.getBoolean("audio", true),
        volume = prefs.getFloat("volume", 1f),
        audioDelayMs = prefs.getInt("audioDelay", 0),
        orientation = Orientation(prefs.getBoolean("rotate180", false), prefs.getBoolean("mirrorH", false), prefs.getBoolean("mirrorV", false)),
        guides = runCatching { Guides.valueOf(prefs.getString("guides", null)!!) }.getOrDefault(Guides.NONE),
        replayOn = prefs.getBoolean("replay", false),
        replaySeconds = prefs.getInt("replaySeconds", 30).takeIf { it in REPLAY_SECONDS } ?: 30,
        quality = runCatching { RecordQuality.valueOf(prefs.getString("quality", null)!!) }.getOrDefault(RecordQuality.STANDARD),
        hevc = prefs.getBoolean("hevc", false),
        cardMixVolume = prefs.getFloat("mixCard", 1f),
        micVolume = prefs.getFloat("mixMic", 1f),
    )

    private fun saveSettings(s: Settings) {
        settings = s
        prefs.edit().putInt("w", s.width).putInt("h", s.height).putInt("fps", s.fps)
            .putString("scale", s.scale.name).putBoolean("audio", s.audioOn).putFloat("volume", s.volume)
            .putInt("audioDelay", s.audioDelayMs)
            .putBoolean("rotate180", s.orientation.rotate180).putBoolean("mirrorH", s.orientation.mirrorH)
            .putBoolean("mirrorV", s.orientation.mirrorV).putString("guides", s.guides.name)
            .putBoolean("replay", s.replayOn).putInt("replaySeconds", s.replaySeconds)
            .putString("quality", s.quality.name).putBoolean("hevc", s.hevc)
            .putFloat("mixCard", s.cardMixVolume).putFloat("mixMic", s.micVolume).apply()
    }

    /** BUG-02: callbacks may still fire after release() shut the worker down. */
    private fun work(block: () -> Unit) {
        try { worker.execute(block) } catch (e: RejectedExecutionException) { }
    }

    private fun ui(update: (UiState) -> UiState) {
        main.post { state = update(state) }
    }

    private companion object {
        const val TAG = "MonitorController"
        const val MAX_LISTED = 6
    }
}
