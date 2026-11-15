package io.screenmirror.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class PipAspectTest {
    @Test fun `I-09 the window takes the image ratio`() {
        assertEquals(1920 to 1080, pipAspect(1920, 1080))
        assertEquals(640 to 480, pipAspect(640, 480))
        assertEquals(239 to 100, pipAspect(239, 100)) // exactly at the limit
    }

    @Test fun `I-09 ratios beyond 2,39 are clamped to what Android accepts`() {
        assertEquals(239 to 100, pipAspect(3840, 1080)) // 32:9
        assertEquals(100 to 239, pipAspect(100, 1000))
        assertEquals(239 to 100, pipAspect(65_535, 1)) // hostile descriptor sizes don't overflow
    }

    @Test fun `I-09 unknown size falls back to 16 by 9`() {
        assertEquals(16 to 9, pipAspect(0, 1080))
        assertEquals(16 to 9, pipAspect(1920, -1))
    }
}
