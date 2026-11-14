package io.screenmirror.usb

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import io.screenmirror.domain.CardAudio
import io.screenmirror.domain.VideoMode
import io.screenmirror.domain.fpsOf
import io.screenmirror.domain.pickAltSetting
import java.io.Closeable
import java.io.IOException

/** JNI entry points implemented in native/src/lib.rs. */
object UvcNative {
    init { System.loadLibrary("uvcstream") }

    @JvmStatic external fun start(fd: Int, endpoint: Int, packetSize: Int, iso: Boolean, maxFrame: Int): Boolean
    /** >0 bytes · 0 timeout · -1 stopped/error · -2 buffer too small. */
    @JvmStatic external fun nextFrame(buf: ByteArray, timeoutMs: Int): Int
    @JvmStatic external fun stop()
    /** Why the last stream ended or failed to start (null if none). */
    @JvmStatic external fun lastError(): String?

    // Audio (UAC1) capture on a second connection — see UsbAudioInput.
    @JvmStatic external fun startAudio(fd: Int, endpoint: Int, packetSize: Int): Boolean
    /** >0 bytes (whole stereo frames) · 0 timeout · -1 stopped/error. */
    @JvmStatic external fun readAudio(buf: ByteArray, timeoutMs: Int): Int
    @JvmStatic external fun stopAudio()
    @JvmStatic external fun lastAudioError(): String?
}

fun UsbDevice.isUvc(): Boolean =
    (0 until interfaceCount).any { getInterface(it).interfaceClass == UsbConstants.USB_CLASS_VIDEO }

/** An open UVC device. Not thread-safe: drive it from a single thread. */
class UvcCamera private constructor(
    private val device: UsbDevice,
    private val connection: UsbDeviceConnection,
    val info: UvcInfo,
    /** I-20: the card's UAC audio as announced in the same descriptors (null = none). */
    val audio: CardAudio?,
) : Closeable {

    private val claimed = mutableListOf<UsbInterface>()

    /** Result of [start]: buffer size to allocate and the fps the device actually applied. */
    data class Started(val maxFrameBytes: Int, val appliedFps: Int)

    /** Starts streaming [mode] at [fps]. Devices may apply a different rate than requested (see [Started]). */
    fun start(mode: VideoMode, fps: Int): Started {
        stop()
        val commit = UvcProbe.negotiate(info.streamingInterface, mode.formatIndex, mode.frameIndex, mode.intervalFor(fps), ::control)
        val maxFrame = UvcProbe.frameBufferSize(commit.maxVideoFrameSize, mode)
        val packetSize = if (info.iso) {
            val alt = pickAltSetting(info.alts, commit.maxPayloadTransferSize) ?: throw IOException("no iso alt setting")
            selectAlt(alt.alt)
            alt.packetBytes
        } else {
            commit.maxPayloadTransferSize
        }
        if (!UvcNative.start(connection.fileDescriptor, info.endpoint, packetSize, info.iso, maxFrame)) {
            selectAlt(0)
            throw IOException("native stream refused to start")
        }
        return Started(maxFrame, fpsOf(commit.frameInterval).takeIf { it > 0 } ?: fps)
    }

    /** Stops streaming and releases bandwidth. Safe to call repeatedly. */
    fun stop() {
        UvcNative.stop() // blocks until no URB is in flight
        if (info.iso) selectAlt(0)
    }

    override fun close() {
        stop()
        claimed.forEach { connection.releaseInterface(it) }
        connection.close()
    }

    private fun selectAlt(alt: Int) {
        val intf = (0 until device.interfaceCount).map(device::getInterface)
            .firstOrNull { it.id == info.streamingInterface && it.alternateSetting == alt }
            ?: throw IOException("alt setting $alt not found")
        if (!connection.setInterface(intf)) throw IOException("setInterface($alt) failed")
    }

    private fun control(requestType: Int, request: Int, value: Int, index: Int, buf: ByteArray, len: Int): Int =
        connection.controlTransfer(requestType, request, value, index, buf, len, CONTROL_TIMEOUT_MS)

    private fun claim(number: Int) {
        val intf = (0 until device.interfaceCount).map(device::getInterface)
            .firstOrNull { it.id == number && it.alternateSetting == 0 } ?: return
        // force = true detaches the kernel uvcvideo driver if it grabbed the device.
        if (!connection.claimInterface(intf, true)) throw IOException("claim interface $number failed")
        claimed += intf
    }

    companion object {
        private const val CONTROL_TIMEOUT_MS = 1_000

        /** Opens and claims the video interfaces. Caller must already hold USB permission. */
        fun open(manager: UsbManager, device: UsbDevice): UvcCamera {
            val connection = manager.openDevice(device) ?: throw IOException("openDevice failed")
            try {
                val raw = connection.rawDescriptors ?: ByteArray(0)
                val info = UvcDescriptors.parse(raw) ?: throw IOException("not a UVC streaming device")
                val audio = UacDescriptors.summary(UacDescriptors.parse(raw), device.vendorId, device.productId)
                return UvcCamera(device, connection, info, audio).apply {
                    if (info.controlInterface >= 0) claim(info.controlInterface)
                    claim(info.streamingInterface)
                }
            } catch (e: Exception) {
                connection.close()
                throw e
            }
        }
    }
}

/** UVC probe/commit negotiation (UVC 1.5 §4.3.1.1). Pure: the transport is injected for tests. */
object UvcProbe {
    /** [frameInterval] is what the device actually committed (100 ns units; 0 if it did not say). */
    data class Result(val maxVideoFrameSize: Int, val maxPayloadTransferSize: Int, val frameInterval: Int)

    fun interface Control {
        fun transfer(requestType: Int, request: Int, value: Int, index: Int, buf: ByteArray, len: Int): Int
    }

    private const val SET_CUR = 0x01
    private const val GET_CUR = 0x81
    private const val TYPE_OUT = 0x21 // host→device, class, interface
    private const val TYPE_IN = 0xA1
    private const val VS_PROBE = 0x01 shl 8
    private const val VS_COMMIT = 0x02 shl 8
    private const val MIN_LEN = 26 // UVC 1.0; 1.1 = 34, 1.5 = 48
    private const val MAX_LEN = 48
    /** Mirrors native MAX_FRAME_BYTES (S-02). */
    const val MAX_FRAME_BYTES = 16 * 1024 * 1024

    fun negotiate(intf: Int, formatIndex: Int, frameIndex: Int, interval: Int, c: Control): Result {
        val buf = ByteArray(MAX_LEN)
        // The device's answer length tells us which UVC revision's probe structure it uses.
        val len = c.transfer(TYPE_IN, GET_CUR, VS_PROBE, intf, buf, MAX_LEN)
        if (len < MIN_LEN) throw IOException("GET_CUR probe failed ($len)")
        buf.putU16(0, 1) // bmHint: keep dwFrameInterval fixed
        buf[2] = formatIndex.toByte()
        buf[3] = frameIndex.toByte()
        buf.putU32(4, interval)
        if (c.transfer(TYPE_OUT, SET_CUR, VS_PROBE, intf, buf, len) != len) throw IOException("SET_CUR probe failed")
        if (c.transfer(TYPE_IN, GET_CUR, VS_PROBE, intf, buf, len) < MIN_LEN) throw IOException("probe readback failed")
        if (c.transfer(TYPE_OUT, SET_CUR, VS_COMMIT, intf, buf, len) != len) throw IOException("commit failed")
        return Result(buf.u32(18), buf.u32(22), buf.u32(4))
    }

    /** Device-reported size, falling back to descriptors / raw size, always capped (S-02). */
    fun frameBufferSize(reported: Int, mode: VideoMode): Int {
        val fallback = if (mode.maxFrameBytes > 0) mode.maxFrameBytes.toLong() else mode.width.toLong() * mode.height * 2
        val size = if (reported > 0) reported.toLong() else fallback
        return size.coerceIn(1, MAX_FRAME_BYTES.toLong()).toInt()
    }

    private fun ByteArray.putU16(o: Int, v: Int) { this[o] = v.toByte(); this[o + 1] = (v shr 8).toByte() }
    private fun ByteArray.putU32(o: Int, v: Int) { putU16(o, v); putU16(o + 2, v shr 16) }
}
