package com.mphase

import org.junit.Assert.assertEquals
import org.junit.Test

class MoonWidgetSettingsTest {

    @Test
    fun defaultsMatchRequirement() {
        val s = MoonWidgetSettings()
        assertEquals(70, s.darkTransparencyPercent)          // dark part 70% transparent
        assertEquals(76, s.darkAlpha)                        // -> applied alpha 0.30 * 255
        assertEquals(0xFF161514.toInt(), s.darkColor)
    }

    @Test
    fun transparencyMapsToAlpha() {
        // 0% transparent -> fully opaque; 100% transparent -> fully transparent
        assertEquals(255, MoonWidgetSettings(darkTransparencyPercent = 0).darkAlpha)
        assertEquals(0, MoonWidgetSettings(darkTransparencyPercent = 100).darkAlpha)
        assertEquals(76, MoonWidgetSettings(darkTransparencyPercent = 70).darkAlpha)
        assertEquals(127, MoonWidgetSettings(darkTransparencyPercent = 50).darkAlpha)
    }

    @Test
    fun transparencyClamped() {
        assertEquals(255, MoonWidgetSettings(darkTransparencyPercent = -20).darkAlpha)
        assertEquals(0, MoonWidgetSettings(darkTransparencyPercent = 150).darkAlpha)
    }

    @Test
    fun glowStrengthDefault() {
        assertEquals(0.45f, MoonWidgetSettings().glowStrength, 0.0001f)
    }

    @Test
    fun hemisphereDefaultsToNorth() {
        assertEquals(Hemisphere.NORTH, MoonWidgetSettings().hemisphere)
        assertEquals(Hemisphere.SOUTH, MoonWidgetSettings(hemisphere = Hemisphere.SOUTH).hemisphere)
    }

    @Test
    fun deathStarDefaultsOffAndCanBeEnabled() {
        assertEquals(false, MoonWidgetSettings().deathStar)
        assertEquals(true, MoonWidgetSettings(deathStar = true).deathStar)
    }
}
