package io.screenmirror.media

import io.screenmirror.media.AudioMonitor.Companion.deviceText
import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceTextTest {
    @Test fun `control chars become spaces and format chars are dropped`() {
        assertEquals("USB Video  Card", deviceText("USB\nVideo\u0000\u0007 Card\r\n", 40))
        assertEquals("Placaevil", deviceText("Placa‮evil​", 40)) // bidi override, zero-width space
    }

    @Test fun `line and paragraph separators become spaces`() { // SEC-13: no forged lines in the report
        assertEquals("A B", deviceText("A${Char(0x2028)}B", 40))
        assertEquals("A B", deviceText("A${Char(0x2029)}B", 40))
    }

    @Test fun `long text is cut with an ellipsis within the limit`() {
        val out = deviceText("x".repeat(100), 40)
        assertEquals(40, out.length)
        assertEquals("x".repeat(39) + "…", out)
        assertEquals("curto", deviceText("curto", 40))
    }

    @Test fun `cut never splits a surrogate pair`() {
        val out = deviceText("abc" + "🎮".repeat(10), 5) // 🎮 x10
        assertEquals("abc…", out)
    }
}
