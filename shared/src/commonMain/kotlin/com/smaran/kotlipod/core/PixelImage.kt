package com.smaran.kotlipod.core

// Opaque or translucent ARGB pixels in row-major order.
class PixelImage(val width: Int, val height: Int, val argb: IntArray) {
    init {
        require(width > 0 && height > 0 && argb.size == width * height) { "Bad image size" }
    }
}

// Box filter: each output pixel is the average of the block of source pixels it covers, which
// avoids the aliasing of picking one pixel per block. Never enlarges.
fun boxDownscale(source: PixelImage, maxWidth: Int, maxHeight: Int): PixelImage {
    val scale = minOf(1.0, maxWidth.toDouble() / source.width, maxHeight.toDouble() / source.height)
    val width = (source.width * scale).toInt().coerceAtLeast(1)
    val height = (source.height * scale).toInt().coerceAtLeast(1)
    val out = IntArray(width * height)

    for (y in 0 until height) {
        val top = y * source.height / height
        val bottom = (y + 1) * source.height / height
        for (x in 0 until width) {
            val left = x * source.width / width
            val right = (x + 1) * source.width / width
            var alpha = 0L
            var red = 0L
            var green = 0L
            var blue = 0L
            for (sy in top until bottom) {
                for (sx in left until right) {
                    val pixel = source.argb[sy * source.width + sx]
                    alpha += pixel ushr 24
                    red += (pixel shr 16) and 0xFF
                    green += (pixel shr 8) and 0xFF
                    blue += pixel and 0xFF
                }
            }
            val count = (bottom - top) * (right - left)
            out[y * width + x] = ((alpha / count).toInt() shl 24) or ((red / count).toInt() shl 16) or
                ((green / count).toInt() shl 8) or (blue / count).toInt()
        }
    }
    return PixelImage(width, height, out)
}
