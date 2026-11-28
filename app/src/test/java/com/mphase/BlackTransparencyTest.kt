package com.mphase

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class BlackTransparencyTest {

    private fun argb(a: Int, r: Int, g: Int, b: Int): Int =
        (a shl 24) or (r shl 16) or (g shl 8) or b

    // android.graphics.Color constants (compile-time values, no android runtime needed).
    private val TRANSPARENT = 0
    private val WHITE = argb(255, 255, 255, 255)
    private val BLACK = argb(255, 0, 0, 0)

    @Test
    fun exactBlackBecomesTransparent() {
        val out = BlackTransparency.transparentBlackPixels(intArrayOf(BLACK), threshold = 0)
        assertEquals(TRANSPARENT, out[0])
    }

    @Test
    fun whiteAndColorsPreserved() {
        val red = argb(255, 200, 10, 10)
        val out = BlackTransparency.transparentBlackPixels(intArrayOf(WHITE, red), threshold = 0)
        assertArrayEquals(intArrayOf(WHITE, red), out)
    }

    @Test
    fun blackWithAnyAlphaIsCleared() {
        val opaqueBlack = argb(255, 0, 0, 0)
        val transparentBlack = argb(0, 0, 0, 0)
        val semiBlack = argb(128, 0, 0, 0)
        val out = BlackTransparency.transparentBlackPixels(
            intArrayOf(opaqueBlack, transparentBlack, semiBlack),
            threshold = 0,
        )
        assertArrayEquals(intArrayOf(TRANSPARENT, TRANSPARENT, TRANSPARENT), out)
    }

    @Test
    fun thresholdDropsNearBlackOnlyWhenEnabled() {
        val nearBlack = argb(255, 5, 5, 5)
        val strict = BlackTransparency.transparentBlackPixels(intArrayOf(nearBlack), threshold = 0)
        assertEquals(nearBlack, strict[0]) // not exactly black -> kept
        val loose = BlackTransparency.transparentBlackPixels(intArrayOf(nearBlack), threshold = 8)
        assertEquals(TRANSPARENT, loose[0])
    }

    @Test
    fun oneBrightChannelKeepsPixel() {
        val darkBlue = argb(255, 0, 0, 12)
        val out = BlackTransparency.transparentBlackPixels(intArrayOf(darkBlue), threshold = 8)
        assertEquals(darkBlue, out[0]) // blue channel above cutoff -> kept
    }

    @Test
    fun inputNotMutated() {
        val input = intArrayOf(BLACK, WHITE)
        val snapshot = input.copyOf()
        BlackTransparency.transparentBlackPixels(input, threshold = 8)
        assertArrayEquals(snapshot, input)
    }

    @Test
    fun mixedImage() {
        val pixels = intArrayOf(BLACK, WHITE, BLACK, WHITE, BLACK, WHITE)
        val out = BlackTransparency.transparentBlackPixels(pixels, threshold = 0)
        assertArrayEquals(intArrayOf(TRANSPARENT, WHITE, TRANSPARENT, WHITE, TRANSPARENT, WHITE), out)
    }
}
