package io.screenmirror.usb

import io.screenmirror.domain.AltSetting
import io.screenmirror.domain.VideoFormat
import io.screenmirror.domain.VideoMode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class UvcDescriptorsTest {
    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
    private fun le16(v: Int) = intArrayOf(v and 0xFF, (v shr 8) and 0xFF)
    private fun le32(v: Int) = le16(v) + le16(v shr 16)

    private fun frame(subtype: Int, index: Int, w: Int, h: Int, vararg intervals: Int): ByteArray {
        val body = intArrayOf(0x24, subtype, index, 0) + le16(w) + le16(h) +
            le32(0) + le32(0) + le32(w * h * 2) + le32(intervals[0]) + intArrayOf(intervals.size) +
            intervals.flatMap { le32(it).toList() }
        return bytes(body.size + 1, *body)
    }

    private val head = bytes(9, 4, 0, 0, 0, 0x0E, 0x01, 0, 0) + // VideoControl
        bytes(9, 4, 1, 0, 0, 0x0E, 0x02, 0, 0) + // VideoStreaming alt 0
        bytes(8, 0x24, 0x01, 2, 0, 0, 0x81, 0) + // input header, endpoint 0x81
        bytes(11, 0x24, 0x06, 1, 1, 0, 1, 0, 0, 0, 0) + // MJPEG format #1
        frame(0x07, 1, 1920, 1080, 333_333, 166_666) +
        bytes(27, 0x24, 0x04, 2, *IntArray(23)) + // uncompressed format #2
        frame(0x05, 1, 640, 480, 333_333)
    private val alts = bytes(9, 4, 1, 1, 1, 0x0E, 0x02, 0, 0) + bytes(7, 5, 0x81, 0x05, *le16(0x0200), 1) +
        bytes(9, 4, 1, 2, 1, 0x0E, 0x02, 0, 0) + bytes(7, 5, 0x81, 0x05, *le16(0x1400), 1)
    private val audio = bytes(9, 4, 2, 0, 0, 0x01, 0x01, 0, 0) // must not interfere
    private val companion = bytes(6, 0x30, 15, 0, *le16(24_576))
    private val device = head + alts + audio

    @Test fun `parses interfaces modes and iso alt settings`() {
        val info = UvcDescriptors.parse(device)!!
        assertEquals(0, info.controlInterface)
        assertEquals(1, info.streamingInterface)
        assertEquals(0x81, info.endpoint)
        assertTrue(info.iso)
        assertEquals(listOf(AltSetting(1, 512), AltSetting(2, 3072)), info.alts)
        assertEquals(
            VideoMode(VideoFormat.MJPEG, 1, 1, 1920, 1080, listOf(333_333, 166_666), 1920 * 1080 * 2),
            info.modes[0],
        )
        assertEquals(listOf(60, 30), info.modes[0].fpsOptions)
        assertEquals(VideoFormat.UNSUPPORTED, info.modes[1].format)
    }

    private val yuy2Guid = intArrayOf(0x59, 0x55, 0x59, 0x32, 0, 0, 0x10, 0, 0x80, 0, 0, 0xAA, 0, 0x38, 0x9B, 0x71)
    private val nv12Guid = intArrayOf(0x4E, 0x56, 0x31, 0x32) + yuy2Guid.copyOfRange(4, 16)
    private fun uncompressed(index: Int, guid: IntArray) = bytes(27, 0x24, 0x04, index, 1, *guid, 16, 1, 0, 0, 0, 0)

    @Test fun `uncompressed YUY2 is supported, NV12 is not (RN-02)`() {
        val info = UvcDescriptors.parse(
            head + uncompressed(3, yuy2Guid) + frame(0x05, 1, 1280, 720, 1_000_000) +
                uncompressed(4, nv12Guid) + frame(0x05, 1, 1280, 720, 333_333) + alts,
        )!!
        assertEquals(VideoMode(VideoFormat.YUY2, 3, 1, 1280, 720, listOf(1_000_000), 1280 * 720 * 2), info.modes[2])
        assertTrue(info.modes[2].supported)
        assertEquals(VideoFormat.UNSUPPORTED, info.modes[3].format)
        assertEquals(4, info.modes[3].formatIndex)
        assertEquals("NV12", info.modes[3].formatName) // B-21: named in reports
        assertEquals("00000000", info.modes[1].formatName) // GUID without a printable fourcc: hex, never raw bytes
        // Format descriptor too short to hold the GUID: unsupported, never read past the end (S-01).
        val short = bytes(20, 0x24, 0x04, 5, *yuy2Guid) + frame(0x05, 1, 8, 8, 333_333)
        assertEquals(VideoFormat.UNSUPPORTED, UvcDescriptors.parse(head + short + alts)!!.modes.last().format)
    }

    @Test fun `UVC version comes from the VideoControl header`() {
        val vcHeader = bytes(13, 0x24, 0x01, *le16(0x0110), *le16(13), *le32(0), 1, 1)
        val withHeader = head.copyOfRange(0, 9) + vcHeader + head.copyOfRange(9, head.size) + alts
        assertEquals(0x0110, UvcDescriptors.parse(withHeader)!!.uvcVersion)
        assertEquals(0, UvcDescriptors.parse(device)!!.uvcVersion)
    }

    @Test fun `superspeed companion overrides packet size`() {
        assertEquals(24_576, UvcDescriptors.parse(head + alts + companion + audio)!!.alts.last().packetBytes)
        // A companion that does not follow the streaming endpoint is ignored.
        assertEquals(3072, UvcDescriptors.parse(device + companion)!!.alts.last().packetBytes)
    }

    @Test fun `hostile input never throws (S-01)`() {
        assertNull(UvcDescriptors.parse(ByteArray(0)))
        assertNull(UvcDescriptors.parse(bytes(0, 4, 1)))                // bLength 0
        assertNull(UvcDescriptors.parse(bytes(200, 4, 1, 0)))           // bLength past end
        for (cut in device.indices) UvcDescriptors.parse(device.copyOf(cut)) // every truncation
        val huge = frame(0x07, 2, 65535, 65535, -1)                    // interval 0xFFFFFFFF
        val mode = UvcDescriptors.parse(head + huge + alts)!!.modes.last()
        assertEquals(listOf(Int.MAX_VALUE), mode.intervals)
        assertFalse(mode.supported) // 1e7 / 2^31 rounds to 0 fps → unusable, never picked
    }

    @Test fun `continuous interval range offers standard fps on the step grid (B-11)`() {
        fun fpsOf(min: Int, max: Int, step: Int): List<Int> {
            val continuous = frame(0x07, 2, 1280, 720, min, max, step).also { it[25] = 0 } // bFrameIntervalType = 0
            return UvcDescriptors.parse(head + continuous + alts)!!.modes.last().fpsOptions
        }
        assertEquals(listOf(60, 50, 30, 25, 24, 20, 15, 10, 5), fpsOf(166_666, 2_000_000, 1))
        assertEquals(listOf(30, 15, 10), fpsOf(333_333, 1_000_000, 333_333)) // 10 fps is off-grid: only max gives it
        assertEquals(listOf(60, 5), fpsOf(166_666, 2_000_000, 0)) // no step: min/max only
    }

    @Test fun `probe commit sets indexes and reads sizes`() {
        val sent = mutableListOf<ByteArray>()
        val result = UvcProbe.negotiate(1, 2, 3, 333_333) { type, _, _, _, buf, len ->
            if (type == 0x21) sent += buf.copyOf(len) else {
                buf.fill(0, 0, len); buf[18] = 0x10; buf[22] = 0x00; buf[23] = 0x0C // 16, 3072
            }
            if (type == 0xA1) 34 else len
        }
        assertEquals(UvcProbe.Result(16, 3072, 0), result) // fake device leaves dwFrameInterval at 0
        assertArrayEquals(bytes(1, 0, 2, 3, *le32(333_333)), sent[0].copyOf(8))
        assertEquals(34, sent[0].size)
    }

    @Test(expected = IOException::class)
    fun `probe rejects short device answer`() {
        UvcProbe.negotiate(1, 1, 1, 1) { _, _, _, _, _, _ -> 4 }
    }

    @Test fun `frame buffer is always capped (S-02)`() {
        val mode = VideoMode(VideoFormat.MJPEG, 1, 1, 65535, 65535, listOf(1), 0)
        assertEquals(UvcProbe.MAX_FRAME_BYTES, UvcProbe.frameBufferSize(0, mode))
        assertEquals(UvcProbe.MAX_FRAME_BYTES, UvcProbe.frameBufferSize(Int.MAX_VALUE, mode))
        assertEquals(1000, UvcProbe.frameBufferSize(1000, mode))
    }
}
