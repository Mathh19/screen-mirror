package io.screenmirror.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ViewTransformTest {
    @Test fun `I-01 rotate 180 is both mirrors and cancels a mirror`() {
        assertEquals(1f to 1f, Orientation().let { it.scaleX to it.scaleY })
        assertEquals(-1f to -1f, Orientation(rotate180 = true).let { it.scaleX to it.scaleY })
        assertEquals(-1f to 1f, Orientation(mirrorH = true).let { it.scaleX to it.scaleY })
        assertEquals(1f to -1f, Orientation(mirrorV = true).let { it.scaleX to it.scaleY })
        assertEquals(1f to -1f, Orientation(rotate180 = true, mirrorH = true).let { it.scaleX to it.scaleY })
        assertEquals(1f to 1f, Orientation(rotate180 = true, mirrorH = true, mirrorV = true).let { it.scaleX to it.scaleY })
    }
}
