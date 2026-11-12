package io.screenmirror.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class LicensesPanelTest {
    @Test fun `paragraphs split on blank lines and unwrap hard breaks`() {
        val text = "\n   Apache License\n   Version 2.0\n\n   1. Definitions.\n  \n      \"License\" shall\n      mean.\n\n"
        assertEquals(listOf("Apache License Version 2.0", "1. Definitions.", "\"License\" shall mean."), licenseParagraphs(text))
    }

    @Test fun `CRLF line endings are handled`() {
        assertEquals(listOf("a b", "c"), licenseParagraphs("a\r\nb\r\n\r\nc\r\n"))
    }
}
