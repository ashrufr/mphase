package com.mphase

import android.graphics.Bitmap
import kotlin.math.roundToInt

/**
 * Full image pipeline for the widget: converts a real moon image into a
 * background-blending bitmap, applying black→transparent **and** user-chosen
 * dark-side color + transparency **and** an adjustable slight glow on the
 * light side.
 *
 * Ordering matters:
 *   1. read source pixels (un-premultiplied ARGB),
 *   2. make pure black transparent ([BlackTransparency]),
 *   3. apply dark side (so a user-picked black dark-side color at partial
 *      transparency is not removed in step 2),
 *   4. apply glow LAST, underneath, around the lit region.
 */
object MoonImageProcessor {

    /** Default glow strength (peak added alpha, 0..1). */
    const val DEFAULT_GLOW_STRENGTH = 0.45f
    /** Default glow spread, in pixels. */
    const val DEFAULT_GLOW_RADIUS = 8
    /** Default number of blur passes. */
    const val DEFAULT_GLOW_PASSES = 2

    /**
     * @param source moon image (real phase image; pure black space removed)
     * @param darkMask optional `_darkmask` image; shadowed intensity in alpha.
     * @param darkColor packed ARGB; only RGB is used.
     * @param darkAlpha 0..255 applied alpha for dark-side pixels.
     * @param blackThreshold per-channel cutoff for black→transparent.
     * @param litMask optional `_litmask` image; opaque where the light side is.
     * @param glowStrength 0..1 peak glow alpha (0 = no glow).
     * @param glowRadius glow spread in pixels.
     * @param glowPasses blur passes.
     */
    fun process(
        source: Bitmap,
        darkMask: Bitmap?,
        darkColor: Int,
        darkAlpha: Int,
        blackThreshold: Int = BlackTransparency.DEFAULT_BLACK_THRESHOLD,
        litMask: Bitmap? = null,
        glowStrength: Float = DEFAULT_GLOW_STRENGTH,
        glowRadius: Int = DEFAULT_GLOW_RADIUS,
        glowPasses: Int = DEFAULT_GLOW_PASSES,
    ): Bitmap {
        val width = source.width
        val height = source.height
        if (width <= 0 || height <= 0) {
            return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        }

        val srcPixels = readPixels(source, width, height)
        var pixels = BlackTransparency.transparentBlackPixels(srcPixels, blackThreshold)

        // ---- dark side -----------------------------------------------------
        if (darkMask != null && darkMask.width == width && darkMask.height == height) {
            val maskPixels = readPixels(darkMask, width, height)
            val darkR = (darkColor shr 16) and 0xFF
            val darkG = (darkColor shr 8) and 0xFF
            val darkB = darkColor and 0xFF
            val darkA = darkAlpha.coerceIn(0, 255)
            for (i in pixels.indices) {
                val maskAlpha = (maskPixels[i] ushr 24) and 0xFF
                if (maskAlpha <= 0) continue
                val t = maskAlpha / 255f

                val orig = pixels[i]
                val oa = (orig ushr 24) and 0xFF
                val or_ = (orig shr 16) and 0xFF
                val og = (orig shr 8) and 0xFF
                val ob = orig and 0xFF

                val nr = lerp(or_, darkR, t)
                val ng = lerp(og, darkG, t)
                val nb = lerp(ob, darkB, t)
                val na = lerp(oa, darkA, t)

                pixels[i] = (na shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }

        // ---- slight glow on the light side --------------------------------
        if (glowStrength > 0f && litMask != null && litMask.width == width && litMask.height == height) {
            val lit = readPixels(litMask, width, height)
            pixels = applyGlow(pixels, lit, width, height, glowStrength.coerceIn(0f, 1f), glowRadius, glowPasses)
        }

        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        output.setPixels(pixels, 0, width, 0, 0, width, height)
        return output
    }

    /**
     * Add a soft white glow underneath, around the lit region.
     * `glow = blur(lit) * strength`; composites white-alpha glow UNDER the
     * current pixel (`src-over`), so it only shows in/around transparent areas.
     */
    fun applyGlow(
        pixels: IntArray,
        litMask: IntArray,
        width: Int,
        height: Int,
        strength: Float,
        radius: Int,
        passes: Int,
    ): IntArray {
        val n = width * height
        val lit = FloatArray(n) { ((litMask[it] ushr 24) and 0xFF) / 255f }
        val glow = boxBlur(lit, width, height, radius.coerceAtLeast(0), passes.coerceAtLeast(1))

        val out = pixels.copyOf()
        for (i in 0 until n) {
            val g = (glow[i] * strength).coerceIn(0f, 1f)
            if (g <= 0f) continue

            val cur = out[i]
            val curA = ((cur ushr 24) and 0xFF) / 255f
            val curR = ((cur shr 16) and 0xFF)
            val curG = ((cur shr 8) and 0xFF)
            val curB = (cur and 0xFF)

            val ga = g * (1f - curA)          // glow contribution where not already opaque
            val outA = curA + ga
            if (outA <= 0f) {
                out[i] = (((g * 255f).roundToInt()) shl 24) or 0x00FFFFFF
                continue
            }
            // white glow under current
            val nr = ((curR * curA + 255f * ga) / outA).roundToInt().coerceIn(0, 255)
            val ng = ((curG * curA + 255f * ga) / outA).roundToInt().coerceIn(0, 255)
            val nb = ((curB * curA + 255f * ga) / outA).roundToInt().coerceIn(0, 255)
            val na = (outA * 255f).roundToInt().coerceIn(0, 255)
            out[i] = (na shl 24) or (nr shl 16) or (ng shl 8) or nb
        }
        return out
    }

    /** Separable box blur on a `width*height` float field, edge-clamped. */
    private fun boxBlur(src: FloatArray, width: Int, height: Int, radius: Int, passes: Int): FloatArray {
        if (radius <= 0 || passes <= 0 || width <= 0 || height <= 0) return src.copyOf()
        var cur = src.copyOf()
        val div = (2 * radius + 1).toFloat()
        repeat(passes) {
            val tmp = FloatArray(cur.size)
            // horizontal
            for (y in 0 until height) {
                val row = y * width
                for (x in 0 until width) {
                    var acc = 0f
                    for (k in -radius..radius) {
                        val xx = (x + k).coerceIn(0, width - 1)
                        acc += cur[row + xx]
                    }
                    tmp[row + x] = acc / div
                }
            }
            val next = FloatArray(cur.size)
            // vertical
            for (y in 0 until height) {
                for (x in 0 until width) {
                    var acc = 0f
                    for (k in -radius..radius) {
                        val yy = (y + k).coerceIn(0, height - 1)
                        acc += tmp[yy * width + x]
                    }
                    next[y * width + x] = acc / div
                }
            }
            cur = next
        }
        return cur
    }

    private fun lerp(a: Int, b: Int, t: Float): Int =
        (a + ((b - a) * t)).toInt().coerceIn(0, 255)

    private fun readPixels(bmp: Bitmap, width: Int, height: Int): IntArray {
        var readable = bmp
        var copied = false
        if (bmp.config == Bitmap.Config.HARDWARE) {
            val copy = bmp.copy(Bitmap.Config.ARGB_8888, false)
            if (copy != null) {
                readable = copy
                copied = true
            }
        }
        val out = IntArray(width * height)
        readable.getPixels(out, 0, width, 0, 0, width, height)
        if (copied) readable.recycle()
        return out
    }
}
