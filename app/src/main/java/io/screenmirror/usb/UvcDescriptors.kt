package io.screenmirror.usb

import io.screenmirror.domain.AltSetting
import io.screenmirror.domain.VideoFormat
import io.screenmirror.domain.VideoMode
import io.screenmirror.domain.packetBytes

/** What we need from a UVC device's descriptors to stream from it. */
data class UvcInfo(
    val controlInterface: Int,
    val streamingInterface: Int,
    val endpoint: Int,
    val iso: Boolean,
    /** Iso: alt settings with bandwidth. Bulk: single alt 0 entry with the endpoint's packet size. */
    val alts: List<AltSetting>,
    val modes: List<VideoMode>,
    /** bcdUVC from the VideoControl header (0x0100 = 1.00); 0 if absent. */
    val uvcVersion: Int = 0,
)

/**
 * Parses raw USB descriptors (UsbDeviceConnection.getRawDescriptors).
 * Input is untrusted (S-01): every read is bounds-checked; bLength < 2 ends the walk.
 * Only the first VideoStreaming interface is used (RN-10).
 */
object UvcDescriptors {
    private const val DT_INTERFACE = 0x04
    private const val DT_ENDPOINT = 0x05
    private const val CS_INTERFACE = 0x24
    private const val DT_SS_EP_COMPANION = 0x30
    private const val CLASS_VIDEO = 0x0E
    private const val SC_CONTROL = 0x01
    private const val SC_STREAMING = 0x02
    private const val VS_INPUT_HEADER = 0x01
    private const val VC_HEADER = 0x01
    private const val VS_FORMAT_UNCOMPRESSED = 0x04
    private const val VS_FRAME_UNCOMPRESSED = 0x05
    private const val VS_FORMAT_MJPEG = 0x06
    private const val VS_FRAME_MJPEG = 0x07
    private const val VS_FORMAT_FRAME_BASED = 0x10
    private const val VS_FRAME_FRAME_BASED = 0x11

    fun parse(raw: ByteArray): UvcInfo? {
        var control = -1
        var streaming = -1
        var endpoint = -1
        var iso = true
        var inVideoStreaming = false
        var inVideoControl = false
        var uvcVersion = 0
        var streamEndpointSeen = false
        var currentAlt = 0
        var format = VideoFormat.UNSUPPORTED
        var formatIndex = 0
        var formatName = "?"
        val alts = mutableListOf<AltSetting>()
        val modes = mutableListOf<VideoMode>()

        var i = 0
        while (i + 2 <= raw.size) {
            val len = raw.u8(i)
            if (len < 2 || i + len > raw.size) break
            val d = raw.copyOfRange(i, i + len)
            i += len
            when (d.u8(1)) {
                DT_INTERFACE -> if (len >= 9) {
                    streamEndpointSeen = false
                    val number = d.u8(2)
                    val isVideo = d.u8(5) == CLASS_VIDEO
                    if (isVideo && d.u8(6) == SC_CONTROL && control < 0) control = number
                    inVideoControl = isVideo && d.u8(6) == SC_CONTROL && control == number
                    inVideoStreaming = isVideo && d.u8(6) == SC_STREAMING && (streaming < 0 || streaming == number)
                    if (inVideoStreaming) streaming = number
                    currentAlt = d.u8(3)
                }
                DT_ENDPOINT -> {
                    streamEndpointSeen = inVideoStreaming && len >= 7 && d.u8(2) == endpoint
                    if (streamEndpointSeen) {
                        iso = d.u8(3) and 0x03 == 1
                        alts += AltSetting(currentAlt, packetBytes(d.u16(4)))
                    }
                }
                // USB 3: real per-interval bandwidth lives in the companion descriptor.
                DT_SS_EP_COMPANION -> if (streamEndpointSeen && len >= 6 && d.u16(4) > 0) {
                    alts[alts.lastIndex] = alts.last().copy(packetBytes = d.u16(4))
                }
                CS_INTERFACE -> if (inVideoControl && len >= 5 && d.u8(2) == VC_HEADER && uvcVersion == 0) {
                    uvcVersion = d.u16(3)
                } else if (inVideoStreaming && len >= 3) when (d.u8(2)) {
                    VS_INPUT_HEADER -> if (len >= 7) endpoint = d.u8(6)
                    VS_FORMAT_MJPEG -> if (len >= 4) { format = VideoFormat.MJPEG; formatIndex = d.u8(3); formatName = format.name }
                    VS_FORMAT_UNCOMPRESSED -> if (len >= 4) { format = uncompressedFormat(d); formatIndex = d.u8(3); formatName = guidName(d) }
                    VS_FORMAT_FRAME_BASED -> if (len >= 4) { format = VideoFormat.UNSUPPORTED; formatIndex = d.u8(3); formatName = guidName(d) }
                    VS_FRAME_MJPEG, VS_FRAME_UNCOMPRESSED -> frame(d, format, formatIndex, formatName)?.let { modes += it }
                    VS_FRAME_FRAME_BASED -> if (len >= 9) modes += VideoMode(
                        VideoFormat.UNSUPPORTED, formatIndex, d.u8(3), d.u16(5), d.u16(7), emptyList(), 0, formatName,
                    )
                }
            }
        }
        if (streaming < 0 || endpoint < 0) return null
        return UvcInfo(control, streaming, endpoint, iso, alts, modes, uvcVersion)
    }

    /** YUY2 media subtype GUID {32595559-0000-0010-8000-00AA00389B71} as stored on the wire (little-endian fields). */
    private val GUID_YUY2 = byteArrayOf(
        0x59, 0x55, 0x59, 0x32, 0x00, 0x00, 0x10, 0x00, 0x80.toByte(), 0x00, 0x00, 0xAA.toByte(), 0x00, 0x38, 0x9B.toByte(), 0x71,
    )

    /** guidFormat lives at offset 5 (16 bytes); only YUY2 is decoded (RN-02), NV12 & co. stay unsupported. */
    private fun uncompressedFormat(d: ByteArray): VideoFormat =
        if (d.size >= 21 && d.copyOfRange(5, 21).contentEquals(GUID_YUY2)) VideoFormat.YUY2 else VideoFormat.UNSUPPORTED

    /**
     * B-21: guidFormat (offset 5) of uncompressed/frame-based formats starts with the fourcc ("NV12", "H264").
     * Untrusted (S-01): only letters/digits/spaces pass, else 8 hex digits — always short and printable.
     */
    private fun guidName(d: ByteArray): String {
        if (d.size < 9) return "?"
        val fourcc = d.copyOfRange(5, 9)
        val text = String(fourcc, Charsets.US_ASCII).trimEnd()
        if (text.isNotEmpty() && text.all { it.isLetterOrDigit() || it == ' ' }) return text
        return fourcc.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
    }

    /** VS_FRAME_MJPEG / VS_FRAME_UNCOMPRESSED share this layout (UVC 1.5 §3.9.2.6 / payload specs). */
    private fun frame(d: ByteArray, format: VideoFormat, formatIndex: Int, formatName: String): VideoMode? {
        if (d.size < 26) return null
        val type = d.u8(25)
        val intervals = if (type == 0) {
            if (d.size < 38) return null
            continuousIntervals(d.u32(26), d.u32(30), d.u32(34))
        } else {
            if (d.size < 26 + 4 * type) return null
            List(type) { d.u32(26 + 4 * it) }
        }
        return VideoMode(
            format, formatIndex, d.u8(3), d.u16(5), d.u16(7),
            intervals.filter { it > 0 }.distinct(), d.u32(17), formatName,
        )
    }

    /** Standard fps offered from a continuous interval range (B-11); fixed list, so a hostile step can't blow it up (S-01). */
    private val STANDARD_FPS = intArrayOf(60, 50, 30, 25, 24, 20, 15, 10, 5)

    /** Continuous range (100 ns units): min, max and every standard fps that lies on the step grid. */
    private fun continuousIntervals(min: Int, max: Int, step: Int): List<Int> {
        val stepped = if (step <= 0) emptyList() else STANDARD_FPS.map { 10_000_000 / it }
            .filter { it in min..max && (it - min) % step == 0 }
        return listOf(min) + stepped + max
    }
}

internal fun ByteArray.u8(o: Int) = this[o].toInt() and 0xFF
internal fun ByteArray.u16(o: Int) = u8(o) or (u8(o + 1) shl 8)
/** Clamped to Int range: values above 2^31 from a hostile device become Int.MAX_VALUE. */
internal fun ByteArray.u32(o: Int): Int {
    val v = u16(o).toLong() or (u16(o + 2).toLong() shl 16)
    return v.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
}
