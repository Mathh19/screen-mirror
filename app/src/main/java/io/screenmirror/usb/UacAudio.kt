package io.screenmirror.usb

import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import io.screenmirror.domain.CardAudio
import io.screenmirror.domain.PcmSource
import io.screenmirror.domain.packetBytes
import java.io.IOException

/** One UAC1 AudioStreaming alternate setting with an isochronous IN endpoint and PCM format. */
data class UacStream(
    val interfaceNumber: Int,
    val alt: Int,
    val endpoint: Int,
    val packetBytes: Int,
    val channels: Int,
    val bits: Int,
    /** Discrete rates; for continuous ranges, [min, max]. */
    val rates: List<Int>,
    val continuous: Boolean,
)

/** How to capture: which stream, and the sampling rate to request (null = leave the device default). */
data class UacPlan(val stream: UacStream, val requestRate: Int?)

/**
 * UAC1 descriptor parsing (S-01: untrusted, bounds-checked) and stream selection.
 * Output is always 48 kHz, stereo, 16-bit PCM — what the player and the recorder expect.
 */
object UacDescriptors {
    private const val DT_INTERFACE = 0x04
    private const val DT_ENDPOINT = 0x05
    private const val CS_INTERFACE = 0x24
    private const val CLASS_AUDIO = 0x01
    private const val SC_STREAMING = 0x02
    private const val AS_GENERAL = 0x01
    private const val FORMAT_TYPE = 0x02
    private const val PCM = 0x0001
    private const val UAC2 = 0x20
    const val RATE = 48_000

    // MacroSilicon MS2109 (and clones) claim 96 kHz mono but send 48 kHz stereo (same Linux quirk).
    private const val MS2109_VID = 0x534d
    private const val MS2109_PID = 0x2109

    fun parse(raw: ByteArray): List<UacStream> {
        val out = mutableListOf<UacStream>()
        var number = -1
        var alt = 0
        var streaming = false
        var pcm = false
        var channels = 0
        var bits = 0
        var rates = emptyList<Int>()
        var continuous = false

        var i = 0
        while (i + 2 <= raw.size) {
            val len = raw.u8(i)
            if (len < 2 || i + len > raw.size) break
            val d = raw.copyOfRange(i, i + len)
            i += len
            when (d.u8(1)) {
                DT_INTERFACE -> if (len >= 9) {
                    number = d.u8(2)
                    alt = d.u8(3)
                    // ponytail: UAC1 only (MS2109/MS2130 class cards); UAC2 has another layout.
                    streaming = d.u8(5) == CLASS_AUDIO && d.u8(6) == SC_STREAMING && d.u8(7) != UAC2
                    pcm = false; channels = 0; bits = 0; rates = emptyList(); continuous = false
                }
                CS_INTERFACE -> if (streaming && len >= 3) when (d.u8(2)) {
                    AS_GENERAL -> if (len >= 7) pcm = d.u16(5) == PCM
                    FORMAT_TYPE -> if (len >= 8 && d.u8(3) == 1) {
                        channels = d.u8(4)
                        bits = d.u8(6)
                        val n = d.u8(7)
                        continuous = n == 0
                        val count = if (continuous) 2 else n
                        if (len >= 8 + 3 * count) rates = List(count) { d.u24(8 + 3 * it) }
                    }
                }
                DT_ENDPOINT -> if (streaming && pcm && len >= 7 && rates.isNotEmpty()) {
                    val address = d.u8(2)
                    val isoIn = address and 0x80 != 0 && d.u8(3) and 0x03 == 1
                    if (isoIn) out += UacStream(number, alt, address, packetBytes(d.u16(4)), channels, bits, rates, continuous)
                }
            }
        }
        return out
    }

    /** I-20: what the card's audio is to the app — the [plan]'s output if one fits, else the first stream as announced. */
    fun summary(streams: List<UacStream>, vendorId: Int, productId: Int): CardAudio? {
        if (plan(streams, vendorId, productId) != null) return CardAudio(RATE, 2, 16, supported = true)
        val s = streams.firstOrNull() ?: return null
        return CardAudio(s.rates.first(), s.channels, s.bits, supported = false)
    }

    /** Picks a 48 kHz stereo 16-bit stream (after the MS2109 quirk), or null if none fits. */
    fun plan(streams: List<UacStream>, vendorId: Int, productId: Int): UacPlan? {
        val bytesPerMs = RATE / 1000 * 2 * 2
        return streams
            .filter { it.bits == 16 && it.packetBytes >= bytesPerMs }
            .firstNotNullOfOrNull { s ->
                val ms2109 = (vendorId == MS2109_VID && productId == MS2109_PID) ||
                    (s.channels == 1 && !s.continuous && s.rates == listOf(96_000))
                when {
                    ms2109 -> UacPlan(s, requestRate = null)
                    s.channels != 2 -> null
                    s.continuous && RATE in s.rates[0]..s.rates[1] -> UacPlan(s, RATE)
                    !s.continuous && RATE in s.rates -> UacPlan(s, if (s.rates.size > 1) RATE else null)
                    else -> null
                }
            }
    }
}

/**
 * Captures the card's audio directly over USB (UAC1 isochronous), for phones whose Android build does not
 * expose the card as an audio input. Uses its own UsbDeviceConnection so its URBs never mix with video's.
 */
class UsbAudioInput private constructor(
    private val connection: android.hardware.usb.UsbDeviceConnection,
    private val idle: android.hardware.usb.UsbInterface,
    override val name: String,
) : PcmSource {

    override fun read(buf: ByteArray): Int = UvcNative.readAudio(buf, READ_TIMEOUT_MS)

    override fun close() {
        UvcNative.stopAudio() // blocks until no URB is in flight
        connection.setInterface(idle)
        connection.releaseInterface(idle)
        connection.close()
    }

    companion object {
        private const val READ_TIMEOUT_MS = 200
        private const val MAX_LISTED = 4 // SEC-04: the descriptor decides how many; keep the error line short
        private const val SET_CUR = 0x01
        private const val TYPE_ENDPOINT_OUT = 0x22 // host→device, class, endpoint
        private const val SAMPLING_FREQ_CONTROL = 0x01 shl 8

        /** Throws IOException with a user-reportable reason when the card has no usable audio stream. */
        fun open(manager: UsbManager, device: UsbDevice): UsbAudioInput {
            val connection = manager.openDevice(device) ?: throw IOException("openDevice (áudio) falhou")
            try {
                val streams = UacDescriptors.parse(connection.rawDescriptors ?: ByteArray(0))
                val plan = UacDescriptors.plan(streams, device.vendorId, device.productId)
                    ?: throw IOException("sem stream de áudio 48 kHz/16-bit (encontrados: ${streams.take(MAX_LISTED).map { "${it.channels}ch ${it.bits}bit ${it.rates.take(MAX_LISTED)}" }})")
                val s = plan.stream
                val interfaces = (0 until device.interfaceCount).map(device::getInterface).filter { it.id == s.interfaceNumber }
                val idle = interfaces.firstOrNull { it.alternateSetting == 0 } ?: throw IOException("interface de áudio ${s.interfaceNumber} sem alt 0")
                val active = interfaces.firstOrNull { it.alternateSetting == s.alt } ?: throw IOException("alt ${s.alt} não encontrado")
                // force = true takes the interface from the kernel driver: Android was not using it anyway.
                if (!connection.claimInterface(idle, true)) throw IOException("não foi possível reservar a interface de áudio")
                if (!connection.setInterface(active)) throw IOException("setInterface(áudio alt ${s.alt}) falhou")
                plan.requestRate?.let { rate ->
                    val data = byteArrayOf(rate.toByte(), (rate shr 8).toByte(), (rate shr 16).toByte())
                    // Best effort: some cards stall this control yet stream fine at their fixed rate.
                    connection.controlTransfer(TYPE_ENDPOINT_OUT, SET_CUR, SAMPLING_FREQ_CONTROL, s.endpoint, data, data.size, 1_000)
                }
                if (!UvcNative.startAudio(connection.fileDescriptor, s.endpoint, s.packetBytes)) {
                    throw IOException(UvcNative.lastAudioError() ?: "stream de áudio não iniciou")
                }
                return UsbAudioInput(connection, idle, device.productName ?: "USB")
            } catch (e: Exception) {
                connection.close()
                throw e
            }
        }
    }
}

internal fun ByteArray.u24(o: Int) = u8(o) or (u8(o + 1) shl 8) or (u8(o + 2) shl 16)
