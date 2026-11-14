package io.screenmirror.usb

import io.screenmirror.domain.CardAudio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UacDescriptorsTest {
    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
    private fun le16(v: Int) = intArrayOf(v and 0xFF, (v shr 8) and 0xFF)
    private fun le24(v: Int) = intArrayOf(v and 0xFF, (v shr 8) and 0xFF, (v shr 16) and 0xFF)

    private fun card(channels: Int, rates: List<Int>, packet: Int = 0x00C4, protocol: Int = 0) =
        bytes(9, 4, 0, 0, 0, 0x0E, 0x01, 0, 0) + // video control (ignored)
            bytes(9, 4, 2, 0, 0, 1, 1, 0, 0) + // audio control
            bytes(9, 4, 3, 0, 0, 1, 2, protocol, 0) + // audio streaming alt 0 (no endpoint)
            bytes(9, 4, 3, 1, 1, 1, 2, protocol, 0) + // alt 1
            bytes(7, 0x24, 1, 1, 1, *le16(1)) + // AS_GENERAL: PCM
            bytes(8 + 3 * rates.size, 0x24, 2, 1, channels, 2, 16, rates.size, *rates.flatMap { le24(it).toList() }.toIntArray()) +
            bytes(9, 5, 0x82, 0x05, *le16(packet), 4, 0, 0) // iso IN

    @Test fun `parses ms2109 style stream`() {
        val s = UacDescriptors.parse(card(1, listOf(96_000))).single()
        assertEquals(UacStream(3, 1, 0x82, 196, 1, 16, listOf(96_000), continuous = false), s)
    }

    @Test fun `ms2109 quirk maps 96k mono to 48k stereo without rate request`() {
        val streams = UacDescriptors.parse(card(1, listOf(96_000)))
        assertEquals(null, UacDescriptors.plan(streams, 0x534d, 0x2109)?.requestRate)
        assertEquals(3, UacDescriptors.plan(streams, 0x1234, 0x5678)?.stream?.interfaceNumber) // clone, same signature
    }

    @Test fun `generic stereo card requests 48k only when it has a choice`() {
        assertEquals(48_000, UacDescriptors.plan(UacDescriptors.parse(card(2, listOf(44_100, 48_000))), 1, 1)?.requestRate)
        assertNull(UacDescriptors.plan(UacDescriptors.parse(card(2, listOf(48_000))), 1, 1)?.requestRate)
        assertEquals(1, UacDescriptors.plan(UacDescriptors.parse(card(2, listOf(48_000))), 1, 1)?.stream?.alt)
    }

    @Test fun `unsupported formats are rejected`() {
        assertNull(UacDescriptors.plan(UacDescriptors.parse(card(2, listOf(44_100))), 1, 1)) // no 48k
        assertNull(UacDescriptors.plan(UacDescriptors.parse(card(2, listOf(48_000), packet = 64)), 1, 1)) // packet too small
        assertEquals(emptyList<UacStream>(), UacDescriptors.parse(card(2, listOf(48_000), protocol = 0x20))) // UAC2
    }

    @Test fun `summary reports what the app plays, or the announced stream when unsupported (I-20)`() {
        val ms2109 = UacDescriptors.parse(card(1, listOf(96_000)))
        assertEquals(CardAudio(48_000, 2, 16, supported = true), UacDescriptors.summary(ms2109, 0x534d, 0x2109))
        val cd = UacDescriptors.parse(card(2, listOf(44_100)))
        assertEquals(CardAudio(44_100, 2, 16, supported = false), UacDescriptors.summary(cd, 1, 1))
        assertNull(UacDescriptors.summary(emptyList(), 1, 1))
    }

    @Test fun `hostile input never throws (S-01)`() {
        val full = card(2, listOf(44_100, 48_000))
        for (cut in full.indices) UacDescriptors.parse(full.copyOf(cut))
        UacDescriptors.parse(bytes(0, 4, 1))
        UacDescriptors.parse(bytes(9, 0x24, 2, 1, 2, 2, 16, 200, 0)) // claims 200 rates, has none
    }
}
