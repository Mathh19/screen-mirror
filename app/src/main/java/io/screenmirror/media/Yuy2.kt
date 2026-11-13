package io.screenmirror.media

/**
 * YUY2 (Y0 U Y1 V, BT.601 limited range) → opaque ARGB_8888 into a reused [dst] (RN-02).
 * Frame data comes from the device and is hostile (S-01/S-02): sizes are checked first and a short
 * or odd-width frame returns false without touching [dst].
 * ponytail: plain Kotlin loop; move to Rust/GPU if 1080p YUY2 at high fps is ever needed.
 */
fun yuy2ToArgb(src: ByteArray, len: Int, width: Int, height: Int, dst: IntArray): Boolean {
    if (width <= 0 || height <= 0 || width % 2 != 0) return false
    val pixels = width.toLong() * height
    if (len > src.size || len < pixels * 2 || dst.size < pixels) return false
    var s = 0
    var p = 0
    while (p < pixels) {
        val u = (src[s + 1].toInt() and 0xFF) - 128
        val v = (src[s + 3].toInt() and 0xFF) - 128
        val r = 409 * v + 128
        val g = -100 * u - 208 * v + 128
        val b = 516 * u + 128
        dst[p] = argb(src[s].toInt() and 0xFF, r, g, b)
        dst[p + 1] = argb(src[s + 2].toInt() and 0xFF, r, g, b)
        s += 4
        p += 2
    }
    return true
}

private fun argb(y: Int, r: Int, g: Int, b: Int): Int {
    val c = 298 * (y - 16)
    return (0xFF shl 24) or (clamp(c + r) shl 16) or (clamp(c + g) shl 8) or clamp(c + b)
}

private fun clamp(v: Int): Int = (v shr 8).coerceIn(0, 255)
