package com.mphase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-pixel tests for the light-side glow (no Android runtime needed). */
class MoonImageProcessorGlowTest {

    private val W = 11
    private val H = 11
    private val TRANSPARENT = 0
    private val WHITE_OPAQUE = -0x1 // 0xFFFFFFFF
    private val WHITE_LITMASK = -0x1

    private fun empty(n: Int) = IntArray(n) { TRANSPARENT }

    @Test
    fun noGlowWhenStrengthZero() {
        val px = empty(W * H)
        val lit = empty(W * H).apply { this[(H / 2) * W + W / 2] = WHITE_LITMASK }
        val out = MoonImageProcessor.applyGlow(px, lit, W, H, strength = 0f, radius = 4, passes = 2)
        assertTrue(out.all { it == TRANSPARENT })
    }

    @Test
    fun glowAppearsAroundLitPixel() {
        val px = empty(W * H)
        val lit = empty(W * H).apply { this[(H / 2) * W + W / 2] = WHITE_LITMASK }
        val out = MoonImageProcessor.applyGlow(px, lit, W, H, strength = 0.45f, radius = 3, passes = 1)

        // center lit pixel becomes white-alpha glow
        val center = out[(H / 2) * W + W / 2]
        assertTrue("center should gain glow alpha", ((center ushr 24) and 0xFF) > 0)

        // a neighboring (originally transparent) pixel near it also gains glow
        val neighbor = out[(H / 2) * W + W / 2 + 1]
        assertTrue("neighbor should gain glow alpha", ((neighbor ushr 24) and 0xFF) > 0)

        // far corner should remain transparent
        assertEquals(TRANSPARENT, out[0])
    }

    @Test
    fun glowIsWhite() {
        val px = empty(W * H)
        val lit = empty(W * H).apply { this[(H / 2) * W + W / 2] = WHITE_LITMASK }
        val out = MoonImageProcessor.applyGlow(px, lit, W, H, strength = 0.45f, radius = 3, passes = 1)
        val center = out[(H / 2) * W + W / 2]
        assertEquals(255, (center shr 16) and 0xFF)
        assertEquals(255, (center shr 8) and 0xFF)
        assertEquals(255, center and 0xFF)
    }

    @Test
    fun glowDoesNotRemoveExistingContent() {
        val n = W * H
        val px = empty(n).apply { this[(H / 2) * W + W / 2] = WHITE_OPAQUE } // already opaque white
        val lit = empty(n).apply { this[(H / 2) * W + W / 2] = WHITE_LITMASK }
        val out = MoonImageProcessor.applyGlow(px, lit, W, H, strength = 0.45f, radius = 3, passes = 1)
        val center = out[(H / 2) * W + W / 2]
        assertEquals(255, (center ushr 24) and 0xFF)   // stays opaque
        assertEquals(255, center and 0xFF)             // still white
    }
}
