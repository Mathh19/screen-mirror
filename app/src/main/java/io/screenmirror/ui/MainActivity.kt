package io.screenmirror.ui

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
import androidx.compose.ui.graphics.toArgb
import io.screenmirror.app.MonitorController
import io.screenmirror.usb.isUvc

/** Android plumbing only: USB permission/attach/detach, immersive window, lifecycle → controller. */
class MainActivity : ComponentActivity() {
    private lateinit var controller: MonitorController
    private val usbManager by lazy { getSystemService(UsbManager::class.java) }

    private val audioPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        controller.onAudioPermissionResult(it)
    }

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val device = intent.usbDevice() ?: return
            when (intent.action) {
                ACTION_USB_PERMISSION ->
                    if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)) controller.connect(device)
                    else controller.onPermissionDenied()
                UsbManager.ACTION_USB_DEVICE_DETACHED -> controller.onDeviceDetached(device)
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
        // S-05: only the system and this app can deliver these broadcasts.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) registerReceiver(usbReceiver, filter, RECEIVER_NOT_EXPORTED)
        else registerReceiver(usbReceiver, filter)

        setContent { AppTheme { MonitorScreen(controller) } }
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
        val device = intent?.usbDevice()?.takeIf { it.isUvc() }
            ?: usbManager.deviceList.values.firstOrNull { it.isUvc() }
            ?: return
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

    private companion object {
        const val ACTION_USB_PERMISSION = "io.screenmirror.USB_PERMISSION"

        fun Intent.usbDevice(): UsbDevice? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
            else @Suppress("DEPRECATION") getParcelableExtra(UsbManager.EXTRA_DEVICE)
    }
}
