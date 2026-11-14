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

    private val full = Bounds(0f, 0f, 1000f, 500f) // image filling a 1000×500 view
    private fun Zoom.pinch(factor: Float, cx: Float = 500f, cy: Float = 250f, dx: Float = 0f, dy: Float = 0f, image: Bounds = full) =
        pinched(factor, cx, cy, dx, dy, 1000, 500, image, 4f)

    @Test fun `I-02 pinch keeps the point under the fingers still`() {
        val z = Zoom().pinch(2f, cx = 750f)
        assertEquals(2f, z.scale)
        assertEquals(750f, z.x(750f, 500f), 0.01f)
        assertEquals(250f, z.y(250f, 250f), 0.01f)
    }

    @Test fun `I-02 zoom stays between 1x and the max`() {
        assertEquals(Zoom(), Zoom().pinch(0.5f))
        assertEquals(Zoom(), Zoom(2f, 100f, 50f).pinch(0.4f)) // back under 1×: pan is dropped too
        assertEquals(4f, Zoom(3f).pinch(3f).scale)
    }

    @Test fun `I-02 drag never shows outside the image`() {
        val z = Zoom(2f).pinch(1f, dx = 10_000f, dy = -10_000f)
        assertEquals(500f, z.panX) // (2000 − 1000) / 2
        assertEquals(-250f, z.panY) // (1000 − 500) / 2
    }

    @Test fun `I-02 an axis narrower than the view does not pan`() {
        val pillarbox = Bounds(250f, 0f, 750f, 500f) // 500 wide at 1×, 750 at 1.5×: still inside 1000
        val z = Zoom(1.5f).pinch(1f, dx = 300f, dy = 300f, image = pillarbox)
        assertEquals(0f, z.panX)
        assertEquals(125f, z.panY) // (750 − 500) / 2
    }

    @Test fun `BUG-01 rotating the screen pulls the pan back inside the new view`() {
        val landscape = Zoom(2f).pinch(1f, dx = 10_000f) // panX 500 in 1000×500
        val portrait = Bounds(0f, 375f, 500f, 625f) // same 2:1 image fit in a 500×1000 view
        val z = landscape.clamped(500, 1000, portrait, 4f)
        assertEquals(250f, z.panX) // (1000 − 500) / 2
        assertEquals(0f, z.panY) // 500 tall at 2×: still inside 1000
    }
}
