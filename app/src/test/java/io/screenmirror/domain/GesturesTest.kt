package io.screenmirror.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class GesturesTest {
    @Test fun `I-08 swiping up raises the level, a full swipe covers 0 to 1`() {
        assertEquals(0.8f, swipeLevel(0.5f, -300f, 1000f, 1f), 1e-4f)
        assertEquals(0.2f, swipeLevel(0.5f, 300f, 1000f, 1f), 1e-4f)
        assertEquals(1f, swipeLevel(0f, -600f, 1000f, 0.6f), 1e-4f) // 60 % of the height = 0 → 100 %
    }

    @Test fun `I-08 the level stays between the floor and 1`() {
        assertEquals(1f, swipeLevel(0.9f, -5_000f, 1000f, 0.6f))
        assertEquals(0.01f, swipeLevel(0.5f, 5_000f, 1000f, 0.6f, floor = 0.01f))
        assertEquals(0.01f, swipeLevel(0f, 0f, 1000f, 0.6f, floor = 0.01f)) // a start under the floor is lifted
        assertEquals(0.5f, swipeLevel(0.5f, 100f, 0f, 0.6f)) // no size yet: unchanged
    }

    @Test fun `I-08 double tap toggles Ajustar and Preencher, the rest goes back to Ajustar`() {
        assertEquals(ScaleMode.FILL, ScaleMode.FIT.doubleTapped())
        assertEquals(ScaleMode.FIT, ScaleMode.FILL.doubleTapped())
        assertEquals(ScaleMode.FIT, ScaleMode.STRETCH.doubleTapped())
        assertEquals(ScaleMode.FIT, ScaleMode.ORIGINAL.doubleTapped())
    }
}
