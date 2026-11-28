package com.mphase

import android.graphics.Bitmap
import android.graphics.Color

/**
 * Converts an image so it blends with any background.
 *
 * Pure black pixels (RGB 0x000000, i.e. `#000000`, with any input alpha)
 * become fully transparent (`Color.TRANSPARENT`), so a moon image on a black
 * background shows only its lit region and blends seamlessly with whatever is
 * behind the widget. A small [threshold] can additionally treat near-black
 * pixels (e.g. antialiasing artifacts) as transparent; any pixel whose red,
 * green and blue channels are all at or below [threshold] is dropped.
 * The default [DEFAULT_BLACK_THRESHOLD] is 0: only exact black `#000000`
 * is removed, so dark-but-real parts of the moon are preserved. All other
 * pixels are preserved unchanged, including their alpha — so translucent
 * pixels such as a slight white glow on the lit region survive untouched.
 */
object BlackTransparency {

    /** Default per-channel cutoff treated as "black". 0 = exact #000000 only. */
    const val DEFAULT_BLACK_THRESHOLD = 0

    /**
     * Returns a new mutable ARGB_8888 bitmap copy of [source] with black
     * pixels replaced by [Color.TRANSPARENT]. The input bitmap is not modified.
     */
    fun makeBlackTransparent(
        source: Bitmap,
        threshold: Int = DEFAULT_BLACK_THRESHOLD,
    ): Bitmap {
        val width = source.width
        val height = source.height
        if (width <= 0 || height <= 0) {
            return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.TRANSPARENT) }
        }

        // Work on a software copy; hardware bitmaps cannot be read pixel-by-pixel.
        var readable = source
        var copied = false
        if (source.config == Bitmap.Config.HARDWARE) {
            val copy = source.copy(Bitmap.Config.ARGB_8888, false)
            if (copy != null) {
                readable = copy
                copied = true
            }
        }

        val pixels = IntArray(width * height)
        readable.getPixels(pixels, 0, width, 0, 0, width, height)
        if (copied) readable.recycle()

        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        output.setPixels(transparentBlackPixels(pixels, threshold), 0, width, 0, 0, width, height)
        return output
    }

    /**
     * Pure pixel transform (no Android types): returns a copy of [pixels]
     * (packed ARGB ints) with every black pixel set to `0` ([Color.TRANSPARENT]).
     */
    fun transparentBlackPixels(pixels: IntArray, threshold: Int = DEFAULT_BLACK_THRESHOLD): IntArray {
        val t = threshold.coerceIn(0, 255)
        val out = pixels.copyOf()
        for (i in out.indices) {
            val color = out[i]
            val r = (color shr 16) and 0xFF
            val g = (color shr 8) and 0xFF
            val b = color and 0xFF
            // Drop pixels that are black: every channel at/below the cutoff.
            if (r <= t && g <= t && b <= t) {
                out[i] = Color.TRANSPARENT
            }
        }
        return out
    }
}
