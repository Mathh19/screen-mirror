package io.screenmirror.media

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Yuy2Test {
    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    @Test fun `converts known BT601 limited range colors`() {
        // 4x1: black|white pair, then a pure red pair.
        val src = bytes(16, 128, 235, 128, 81, 90, 81, 240)
        val dst = IntArray(4)
        assertTrue(yuy2ToArgb(src, src.size, 4, 1, dst))
        assertArrayEquals(
            intArrayOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFFFF0000.toInt(), 0xFFFF0000.toInt()),
            dst,
        )
    }

    @Test fun `hostile sizes are rejected without touching dst (S-01, S-02)`() {
        val src = ByteArray(8)
        val dst = IntArray(4) { 7 }
        assertFalse(yuy2ToArgb(src, 6, 2, 2, dst))          // short frame
        assertFalse(yuy2ToArgb(src, 16, 2, 2, dst))         // len past the buffer
        assertFalse(yuy2ToArgb(src, 8, 2, 2, IntArray(3)))  // dst too small
        assertFalse(yuy2ToArgb(src, 8, 3, 1, dst))          // odd width
        assertFalse(yuy2ToArgb(src, 8, 65535, 65535, dst))  // w*h overflows Int
        assertArrayEquals(IntArray(4) { 7 }, dst)
    }
}
