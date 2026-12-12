package com.mphase

import android.content.Context
import android.content.SharedPreferences

/** Observer hemisphere. The southern sky view of the Moon is rotated 180°. */
enum class Hemisphere { NORTH, SOUTH }

/**
 * Persisted settings for the moon widget's dark (shadowed) side.
 *
 * Stored in [SharedPreferences]; applied at render time by
 * [MoonImageProcessor]. Controls exposed by [MoonWidgetConfigActivity].
 */
data class MoonWidgetSettings(
    /** Dark-side transparency, 0..100 (0 = fully opaque, 100 = fully transparent). Default 70. */
    val darkTransparencyPercent: Int = DEFAULT_DARK_TRANSPARENCY_PERCENT,
    /** Dark-side color, packed `0xFFRRGGBB`. */
    val darkColor: Int = DEFAULT_DARK_COLOR,
    /**
     * Black->transparent per-channel cutoff, 0..255. `0` removes only exact
     * `#000000`; higher values also drop near-black edge pixels (cleaner
     * blending). Default [DEFAULT_BLACK_THRESHOLD].
     */
    val blackThreshold: Int = DEFAULT_BLACK_THRESHOLD,
    /**
     * Slight glow on the light side, 0.0..1.0 peak added alpha. Default
     * [DEFAULT_GLOW_STRENGTH]; `0.0` = no glow.
     */
    val glowStrength: Float = DEFAULT_GLOW_STRENGTH,
    /**
     * Observer hemisphere. The Moon appears rotated 180° in the southern
     * hemisphere (waxing/waning sides and surface features flip), so the image
     * is flipped accordingly. Default [Hemisphere.NORTH].
     */
    val hemisphere: Hemisphere = Hemisphere.NORTH,
    /** Replace the moon source image with the real Death Star asset. Default false. */
    val deathStar: Boolean = false,
) {
    /** Dark-side alpha actually applied, 0..255. */
    val darkAlpha: Int
        get() = ((100 - darkTransparencyPercent.coerceIn(0, 100)) * 255 / 100).coerceIn(0, 255)

    companion object {
        const val DEFAULT_DARK_TRANSPARENCY_PERCENT = 70
        /** Dark moon ~ real shadowed tone. Packed ARGB. */
        const val DEFAULT_DARK_COLOR: Int = -15330028 // 0xFF161514 packed ARGB
        const val DEFAULT_BLACK_THRESHOLD = 0
        const val DEFAULT_GLOW_STRENGTH = 0.45f
    }
}

object MoonWidgetPrefs {

    private const val PREFS_NAME = "moon_widget_prefs"
    private const val KEY_DARK_TRANSPARENCY = "dark_transparency_percent"
    private const val KEY_DARK_COLOR = "dark_color"
    private const val KEY_BLACK_THRESHOLD = "black_threshold"
    private const val KEY_GLOW_STRENGTH = "glow_strength"
    private const val KEY_HEMISPHERE = "hemisphere"
    private const val KEY_DEATH_STAR = "death_star"

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(context: Context): MoonWidgetSettings {
        val p = prefs(context)
        return MoonWidgetSettings(
            darkTransparencyPercent = p.getInt(KEY_DARK_TRANSPARENCY, MoonWidgetSettings.DEFAULT_DARK_TRANSPARENCY_PERCENT),
            darkColor = p.getInt(KEY_DARK_COLOR, MoonWidgetSettings.DEFAULT_DARK_COLOR),
            blackThreshold = p.getInt(KEY_BLACK_THRESHOLD, MoonWidgetSettings.DEFAULT_BLACK_THRESHOLD),
            glowStrength = p.getFloat(KEY_GLOW_STRENGTH, MoonWidgetSettings.DEFAULT_GLOW_STRENGTH),
            hemisphere = runCatching {
                Hemisphere.valueOf(p.getString(KEY_HEMISPHERE, Hemisphere.NORTH.name)!!)
            }.getOrDefault(Hemisphere.NORTH),
            deathStar = p.getBoolean(KEY_DEATH_STAR, false),
        )
    }

    fun save(context: Context, settings: MoonWidgetSettings) {
        prefs(context).edit()
            .putInt(KEY_DARK_TRANSPARENCY, settings.darkTransparencyPercent.coerceIn(0, 100))
            .putInt(KEY_DARK_COLOR, settings.darkColor or (0xFF shl 24))
            .putInt(KEY_BLACK_THRESHOLD, settings.blackThreshold.coerceIn(0, 255))
            .putFloat(KEY_GLOW_STRENGTH, settings.glowStrength.coerceIn(0f, 1f))
            .putString(KEY_HEMISPHERE, settings.hemisphere.name)
            .putBoolean(KEY_DEATH_STAR, settings.deathStar)
            .apply()
    }
}
