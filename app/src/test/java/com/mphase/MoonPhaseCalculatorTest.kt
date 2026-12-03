package com.mphase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Expected values verified against Jean Meeus, *Astronomical Algorithms* ch. 49. */
class MoonPhaseCalculatorTest {

    private fun phaseAt(iso: String): MoonPhase =
        MoonPhaseCalculator.current(Instant.parse(iso)).phase

    @Test
    fun knownNewMoonEpochK0() {
        // Meeus reference New Moon, k=0: 2000-01-06 ~18:14 UTC.
        val state = MoonPhaseCalculator.current(Instant.parse("2000-01-06T18:14:00Z"))
        assertEquals(MoonPhase.NEW_MOON, state.phase)
    }

    @Test
    fun newMoonJdeK0MatchesMeeus() {
        // Base JDE0 for k=0 plus periodic terms -> ~2451550.2603; JDE0 constant itself is 2451550.09766.
        val jde = MoonPhaseCalculator.newMoonJde(0.0)
        assertEquals(2451550.2603, jde, 0.01)
    }

    @Test
    fun newMoon2024Apr08TotalSolarEclipse() {
        // New Moon 2024-04-08 18:21 UTC (total solar eclipse).
        assertEquals(MoonPhase.NEW_MOON, phaseAt("2024-04-08T18:22:00Z"))
        val k = kotlin.math.round(
            (MoonPhaseCalculator.julianDay(Instant.parse("2024-04-08T00:00:00Z")) - 2451550.09766) / 29.530588861,
        )
        // Event JD (TT) for k=300 should be ~2460409.2653 (2024-04-08T18:22Z).
        assertEquals(2460409.2653, MoonPhaseCalculator.newMoonJde(k), 0.02)
    }

    @Test
    fun firstQuarter2024Apr15() {
        // First Quarter 2024-04-15 ~19:48 UTC.
        assertEquals(MoonPhase.FIRST_QUARTER, phaseAt("2024-04-15T18:00:00Z"))
    }

    @Test
    fun fullMoon2024Apr23() {
        // Full Moon 2024-04-23 ~23:49 UTC.
        assertEquals(MoonPhase.FULL_MOON, phaseAt("2024-04-23T23:49:00Z"))
    }

    @Test
    fun lastQuarter2024Apr30() {
        // Last Quarter 2024-04-30 ~12:14 UTC.
        assertEquals(MoonPhase.LAST_QUARTER, phaseAt("2024-04-30T12:00:00Z"))
    }

    @Test
    fun newMoon2024May08() {
        // New Moon 2024-05-08 ~03:22 UTC.
        assertEquals(MoonPhase.NEW_MOON, phaseAt("2024-05-08T03:22:00Z"))
    }

    @Test
    fun waningCrescent2026Dec03() {
        // Dec 3 2026 is a Waning Crescent (~25% lit). The previous New Moon was
        // 2026-11-09, the next is 2026-12-09, and Last Quarter was 2026-12-01 —
        // so a naive equal-time-slice split misclassifies this as Last Quarter.
        val state = MoonPhaseCalculator.current(Instant.parse("2026-12-03T03:13:00Z"))
        assertEquals(MoonPhase.WANING_CRESCENT, state.phase)
        assertTrue("illumination=${state.illumination}", state.illumination in 0.24..0.33)
    }

    @Test
    fun waxingWaningGibbousAndCrescent() {
        assertEquals(MoonPhase.WAXING_CRESCENT, phaseAt("2024-04-12T00:00:00Z"))
        assertEquals(MoonPhase.WAXING_GIBBOUS, phaseAt("2024-04-20T00:00:00Z"))
        assertEquals(MoonPhase.WANING_GIBBOUS, phaseAt("2024-04-27T00:00:00Z"))
        assertEquals(MoonPhase.WANING_CRESCENT, phaseAt("2024-05-05T00:00:00Z"))
    }

    @Test
    fun eightPhasesInCycleOrder() {
        // Walk a full lunation and check we visit phases in order.
        val start = Instant.parse("2024-04-08T18:22:00Z") // New Moon
        val lunationDays = 29.53
        var previousIndex = -1
        var sawAll = BooleanArray(8)
        var step = 0.0
        while (step <= lunationDays) {
            val state = MoonPhaseCalculator.current(start.plusMillis((step * 86_400_000).toLong()))
            sawAll[state.index] = true
            if (previousIndex >= 0) {
                // index advances by 0 or 1 (mod 8) as we walk forward.
                val advance = (state.index - previousIndex).mod(8)
                assertTrue("index jumped $previousIndex -> ${state.index}", advance == 0 || advance == 1)
            }
            previousIndex = state.index
            step += 0.25
        }
        assertTrue("not all 8 phases seen", sawAll.all { it })
    }

    @Test
    fun illuminationExtremes() {
        val newMoon = MoonPhaseCalculator.current(Instant.parse("2024-04-08T18:22:00Z"))
        assertTrue(newMoon.illumination < 0.01)
        val fullMoon = MoonPhaseCalculator.current(Instant.parse("2024-04-23T23:49:00Z"))
        assertTrue(fullMoon.illumination > 0.99)
    }

    @Test
    fun lunationFractionRange() {
        val state = MoonPhaseCalculator.current(Instant.now())
        assertTrue(state.lunationFraction in 0.0..1.0)
        assertTrue(state.lunationLengthDays in 29.0..30.0)
        assertTrue(state.ageDays in 0.0..30.0)
    }
}
