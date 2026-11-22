package io.screenmirror.ui

import android.Manifest
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.app.UiModeManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.lifecycleScope
import io.screenmirror.R
import io.screenmirror.app.Connection
import io.screenmirror.app.MonitorController
import io.screenmirror.domain.ScaleMode
import io.screenmirror.domain.VideoMode
import io.screenmirror.domain.pipAspect
import io.screenmirror.domain.scaleBounds
import io.screenmirror.usb.isUvc
import kotlinx.coroutines.launch

/** Android plumbing only: USB permission/attach/detach, immersive window, lifecycle → controller. */
class MainActivity : ComponentActivity() {
    private lateinit var controller: MonitorController
    private val usbManager by lazy { getSystemService(UsbManager::class.java) }
    private val prefs by lazy { getSharedPreferences("settings", MODE_PRIVATE) }
    /** §6.1: the 2 onboarding screens come before the 1st Android permission dialog, once. */
    private var onboarded by mutableStateOf(true)
    /** I-09: the window is picture-in-picture right now. */
    private var pip by mutableStateOf(false)
    /** RN-14: never on TV. */
    private val pipSupported by lazy { !isTv() && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) }
    /** What the PiP window shows and offers; [mode] is null when leaving the app must not float it. */
    private data class PipSpec(val mode: VideoMode?, val scale: ScaleMode, val muted: Boolean, val canMute: Boolean, val replay: Boolean, val canSave: Boolean)
    private var pipSpec: PipSpec? = null

    private val audioPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Denied with no rationale to show = "don't ask again": the dialog won't come back (§14.4).
        controller.onAudioPermissionResult(granted, deniedForever = !granted && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO))
    }

    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) attachDevice(intent) else controller.onPermissionDenied()
    }

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                // SEC-01/02: never trust a UsbDevice from an extra; resolve it against what is really attached.
                ACTION_USB_PERMISSION -> {
                    val device = intent.attachedDevice() ?: return
                    if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)) controller.connect(device)
                    else controller.onPermissionDenied()
                }
                // Already gone from deviceList; only used to compare names with the open device.
                UsbManager.ACTION_USB_DEVICE_DETACHED -> intent.usbDevice()?.let(controller::onDeviceDetached)
                // I-09 RemoteActions (our own immutable PendingIntents).
                ACTION_PIP_MUTE -> controller.state.let { if (it.soundPlaying) controller.setMuted(!it.muted) }
                ACTION_PIP_REPLAY -> controller.saveReplay()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) // RN-11
        window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        hideSystemBars()

        controller = MonitorController(this, Tokens.Bg.toArgb()) { audioPermission.launch(Manifest.permission.RECORD_AUDIO) }
        val filter = IntentFilter().apply {
            addAction(ACTION_USB_PERMISSION)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(ACTION_PIP_MUTE)
            addAction(ACTION_PIP_REPLAY)
        }
        // S-05: only the system and this app can deliver these broadcasts — NOT_EXPORTED on API 33+,
        // signature permission on API 29-32 (where the flag is ignored).
        registerReceiver(usbReceiver, filter, INTERNAL_BROADCAST, null, RECEIVER_NOT_EXPORTED)

        onboarded = prefs.getBoolean(KEY_ONBOARDED, false)
        setContent { AppTheme(isTv()) { if (onboarded) MonitorScreen(controller, pip) else Onboarding(::finishOnboarding) } }
        if (pipSupported) {
            lifecycleScope.launch { snapshotFlow(::currentPipSpec).collect(::applyPip) }
            // BUG-05: the hint is in window pixels, so a rotation or resize needs it again (the spec itself didn't change).
            window.decorView.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
                val resized = right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop
                if (resized && !pip) pipSpec?.let(::applyPip)
            }
        }
    }

    private fun isTv() = getSystemService(UiModeManager::class.java).currentModeType == Configuration.UI_MODE_TYPE_TELEVISION

    /** RN-14: float only with the card streaming, past the onboarding. */
    private fun currentPipSpec(): PipSpec {
        val s = controller.state
        return PipSpec(
            mode = s.mode.takeIf { onboarded && s.connection == Connection.STREAMING },
            scale = s.scale, muted = s.muted, canMute = s.soundPlaying,
            replay = s.replayActive, canSave = s.replayBufferedSeconds > 0 && !s.replaySaving,
        )
    }

    /** API 31+ enters on its own when leaving (setAutoEnterEnabled); below that, [onUserLeaveHint] does it. */
    private fun applyPip(spec: PipSpec) {
        pipSpec = spec
        runCatching { setPictureInPictureParams(pipParams(spec)) }
    }

    private fun pipParams(spec: PipSpec): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder().setActions(pipActions(spec))
        spec.mode?.let { mode ->
            val (num, den) = pipAspect(mode.width, mode.height) // the 180° turn and mirrors keep the ratio
            builder.setAspectRatio(Rational(num, den))
            imageRect(mode, spec.scale)?.let(builder::setSourceRectHint) // animates from the image, no jump
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) builder.setAutoEnterEnabled(spec.mode != null)
        return builder.build()
    }

    /** §13.4: at most 2, in this order: Silenciar/Ativar som, then Salvar replay (only with the switch on). */
    private fun pipActions(spec: PipSpec): List<RemoteAction> {
        val mute = if (spec.muted) "Ativar som" else "Silenciar"
        val muteIcon = if (spec.muted) R.drawable.ic_pip_volume_up else R.drawable.ic_pip_volume_off
        val replay = "Salvar replay"
        return listOfNotNull(
            RemoteAction(Icon.createWithResource(this, muteIcon), mute, mute, internalBroadcast(ACTION_PIP_MUTE)).apply { isEnabled = spec.canMute },
            if (!spec.replay) null else RemoteAction(Icon.createWithResource(this, R.drawable.ic_pip_replay), replay, replay, internalBroadcast(ACTION_PIP_REPLAY))
                .apply { isEnabled = spec.canSave },
        )
    }

    /** S-05: explicit package, immutable (nothing for the system to fill in). */
    private fun internalBroadcast(action: String) =
        PendingIntent.getBroadcast(this, 0, Intent(action).setPackage(packageName), PendingIntent.FLAG_IMMUTABLE)

    /** The image rectangle in window pixels (the video fills the window), clipped to it. */
    private fun imageRect(mode: VideoMode, scale: ScaleMode): Rect? {
        val (w, h) = window.decorView.width to window.decorView.height
        if (w <= 0 || h <= 0) return null
        val b = scaleBounds(scale, mode.width, mode.height, w, h)
        return Rect(b.left.toInt().coerceAtLeast(0), b.top.toInt().coerceAtLeast(0), b.right.toInt().coerceAtMost(w), b.bottom.toInt().coerceAtMost(h))
            .takeUnless { it.isEmpty }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val spec = pipSpec?.takeIf { it.mode != null } ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) runCatching { enterPictureInPictureMode(pipParams(spec)) }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pip = isInPictureInPictureMode
    }

    private fun finishOnboarding() {
        prefs.edit().putBoolean(KEY_ONBOARDED, true).apply()
        onboarded = true
        attachDevice(intent)
    }

    override fun onStart() {
        super.onStart()
        attachDevice(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        attachDevice(intent) // USB_DEVICE_ATTACHED while already open (singleTask)
    }

    // A PiP window only pauses the activity; onStop means it is gone (closed, or the screen went off), so RN-12 applies.
    override fun onStop() {
        controller.suspend() // RN-12
        super.onStop()
    }

    override fun onDestroy() {
        unregisterReceiver(usbReceiver)
        controller.release()
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun attachDevice(intent: Intent?) {
        if (!onboarded) return // finishOnboarding() picks the device up
        val device = intent?.attachedDevice()?.takeIf { it.isUvc() }
            ?: usbManager.deviceList.values.firstOrNull { it.isUvc() }
            ?: return
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            controller.onWaitingPermission()
            cameraPermission.launch(Manifest.permission.CAMERA)
            return
        }
        if (usbManager.hasPermission(device)) {
            controller.connect(device)
        } else {
            controller.onWaitingPermission()
            // S-05: explicit intent; MUTABLE is required so the system can add EXTRA_PERMISSION_GRANTED.
            val pending = PendingIntent.getBroadcast(
                this, 0, Intent(ACTION_USB_PERMISSION).setPackage(packageName), PendingIntent.FLAG_MUTABLE,
            )
            usbManager.requestPermission(device, pending)
        }
    }

    /** RF-07: immersive full screen. */
    private fun hideSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.apply {
                hide(WindowInsets.Type.systemBars())
                systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }

    private fun Intent.attachedDevice(): UsbDevice? = usbDevice()?.let { usbManager.deviceList[it.deviceName] }

    private companion object {
        const val ACTION_USB_PERMISSION = "io.screenmirror.USB_PERMISSION"
        const val INTERNAL_BROADCAST = "io.screenmirror.permission.INTERNAL_BROADCAST"
        const val ACTION_PIP_MUTE = "io.screenmirror.PIP_MUTE"
        const val ACTION_PIP_REPLAY = "io.screenmirror.PIP_REPLAY"
        const val KEY_ONBOARDED = "onboarded"

        fun Intent.usbDevice(): UsbDevice? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
            else @Suppress("DEPRECATION") getParcelableExtra(UsbManager.EXTRA_DEVICE)
    }
}
