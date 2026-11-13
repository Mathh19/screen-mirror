package io.screenmirror.ui

import android.Manifest
import android.app.PendingIntent
import android.app.UiModeManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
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
import androidx.compose.ui.graphics.toArgb
import io.screenmirror.app.MonitorController
import io.screenmirror.usb.isUvc

/** Android plumbing only: USB permission/attach/detach, immersive window, lifecycle → controller. */
class MainActivity : ComponentActivity() {
    private lateinit var controller: MonitorController
    private val usbManager by lazy { getSystemService(UsbManager::class.java) }
    private val prefs by lazy { getSharedPreferences("settings", MODE_PRIVATE) }
    /** §6.1: the 2 onboarding screens come before the 1st Android permission dialog, once. */
    private var onboarded by mutableStateOf(true)

    private val audioPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        controller.onAudioPermissionResult(it)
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
        }
        // S-05: only the system and this app can deliver these broadcasts — NOT_EXPORTED on API 33+,
        // signature permission on API 29-32 (where the flag is ignored).
        registerReceiver(usbReceiver, filter, INTERNAL_BROADCAST, null, RECEIVER_NOT_EXPORTED)

        onboarded = prefs.getBoolean(KEY_ONBOARDED, false)
        val tv = getSystemService(UiModeManager::class.java).currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
        setContent { AppTheme(tv) { if (onboarded) MonitorScreen(controller) else Onboarding(::finishOnboarding) } }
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
        const val KEY_ONBOARDED = "onboarded"

        fun Intent.usbDevice(): UsbDevice? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
            else @Suppress("DEPRECATION") getParcelableExtra(UsbManager.EXTRA_DEVICE)
    }
}
