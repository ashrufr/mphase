package com.mphase

import java.time.Instant
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Computes the current moon phase for a given instant.
 *
 * The selected phase (one of the eight principal phases), the phase [index] and
 * the illuminated fraction are derived from the true geocentric **elongation**
 * of the Moon from the Sun. The solar longitude comes from Meeus,
 * *Astronomical Algorithms*, ch. 25, and the lunar longitude from Meeus ch. 47
 * (table 47.A). This follows the real, non-uniform motion of the Moon, so phase
 * boundaries are correct. (Splitting the lunation into equal *time* slices is
 * only approximate and can be off by several hours near a boundary — enough to
 * pick the wrong principal phase and therefore the wrong image.)
 *
 * New Moon instants are still computed with Meeus ch. 49 ("Phases of the
 * Moon") to report the lunation age and the surrounding New Moons.
 *
 * Only on-device math is used; no external data or network access is required.
 */
object MoonPhaseCalculator {

    /** Mean synodic month in days, used to bracket the known New Moon events. */
    private const val SYNODIC_MONTH_DAYS = 29.530588861

    /** Julian Date of the k=0 reference New Moon used by Meeus (2000-01-06T18:14Z region). */
    private const val NEW_MOON_EPOCH_JD = 2451550.09766

    /** Julian Date of the Unix epoch (1970-01-01T00:00Z). */
    private const val UNIX_EPOCH_JD = 2440587.5

    /** Julian Date of the J2000.0 epoch (2000-01-01T12:00Z). */
    private const val J2000_JD = 2451545.0

    private const val MILLIS_PER_DAY = 86_400_000.0

    /** Result of a phase computation. */
    data class PhaseState(
        /** One of the eight principal phases. */
        val phase: MoonPhase,
        /** Index 0..7 into [MoonPhase.ORDERED]; 0 = New Moon. */
        val index: Int,
        /** Fraction 0..1 of the current lunation since the last New Moon. */
        val lunationFraction: Double,
        /** Illuminated fraction of the moon's disc, 0..1. */
        val illumination: Double,
        /** Approximate days since the last New Moon. */
        val ageDays: Double,
        /** Length in days of the current lunation (last New Moon -> next New Moon). */
        val lunationLengthDays: Double,
        /** Julian Date (TT) of the surrounding last New Moon. */
        val lastNewMoonJd: Double,
        /** Julian Date (TT) of the surrounding next New Moon. */
        val nextNewMoonJd: Double,
    )

    /** One periodic term of the Moon's ecliptic longitude (Meeus table 47.A). */
    private data class LunarTerm(
        val coefficient: Double,
        val d: Int,
        val m: Int,
        val mp: Int,
        val f: Int,
    )

    /**
     * Periodic terms of the Moon's longitude (Meeus table 47.A). Coefficients are
     * in units of 1e-6 degrees; `d`, `m`, `mp`, `f` are integer multipliers of the
     * mean elongation, Sun's mean anomaly, Moon's mean anomaly and argument of
     * latitude respectively.
     */
    private val LUNAR_LONGITUDE_TERMS = listOf(
        LunarTerm(6288774.0, 0, 0, 1, 0),
        LunarTerm(1274027.0, 2, 0, -1, 0),
        LunarTerm(658314.0, 2, 0, 0, 0),
        LunarTerm(213618.0, 0, 0, 2, 0),
        LunarTerm(-185116.0, 0, 1, 0, 0),
        LunarTerm(-114332.0, 0, 0, 0, 2),
        LunarTerm(58793.0, 2, 0, -2, 0),
        LunarTerm(57066.0, 2, -1, -1, 0),
        LunarTerm(53322.0, 2, 0, 1, 0),
        LunarTerm(45758.0, 2, -1, 0, 0),
        LunarTerm(-40923.0, 0, 1, -1, 0),
        LunarTerm(-34720.0, 1, 0, 0, 0),
        LunarTerm(-30383.0, 0, 1, 1, 0),
        LunarTerm(15327.0, 2, 0, 0, -2),
        LunarTerm(-12528.0, 0, 0, 1, 2),
        LunarTerm(10980.0, 0, 0, 1, -2),
        LunarTerm(10675.0, 4, 0, -1, 0),
        LunarTerm(10034.0, 0, 0, 3, 0),
        LunarTerm(8548.0, 4, 0, -2, 0),
        LunarTerm(-7888.0, 2, 1, -1, 0),
        LunarTerm(-6766.0, 2, 1, 0, 0),
        LunarTerm(-5163.0, 1, 0, -1, 0),
        LunarTerm(4987.0, 1, 1, 0, 0),
        LunarTerm(4036.0, 2, -1, 1, 0),
        LunarTerm(3994.0, 2, 0, 2, 0),
        LunarTerm(3861.0, 4, 0, 0, 0),
        LunarTerm(3665.0, 2, 0, -3, 0),
        LunarTerm(-2689.0, 0, 1, -2, 0),
        LunarTerm(-2602.0, 2, 0, -1, 2),
        LunarTerm(2390.0, 2, -1, -2, 0),
        LunarTerm(-2348.0, 1, 0, 1, 0),
        LunarTerm(2236.0, 2, -2, 0, 0),
        LunarTerm(-2120.0, 0, 1, 2, 0),
        LunarTerm(-2069.0, 0, 2, 0, 0),
        LunarTerm(2048.0, 2, -2, -1, 0),
        LunarTerm(-1773.0, 2, 0, 1, -2),
        LunarTerm(-1595.0, 2, 0, 0, 2),
        LunarTerm(1215.0, 4, -1, -1, 0),
        LunarTerm(-1110.0, 0, 0, 2, 2),
        LunarTerm(-892.0, 3, 0, -1, 0),
        LunarTerm(-810.0, 2, 1, 1, 0),
        LunarTerm(759.0, 4, -1, -2, 0),
        LunarTerm(-713.0, 0, 2, -1, 0),
        LunarTerm(-700.0, 2, 1, -2, 0),
        LunarTerm(691.0, 2, 0, 1, -2),
        LunarTerm(-685.0, 2, 1, -1, -2),
        LunarTerm(596.0, 2, 0, -1, -2),
        LunarTerm(549.0, 4, 0, 1, 0),
        LunarTerm(537.0, 0, 0, 4, 0),
        LunarTerm(520.0, 4, -1, 0, 0),
        LunarTerm(-487.0, 1, 0, -2, 0),
        LunarTerm(-399.0, 2, 1, 0, -2),
        LunarTerm(-381.0, 0, 0, 2, -2),
        LunarTerm(351.0, 1, 1, 1, 0),
        LunarTerm(-340.0, 3, 0, -2, 0),
        LunarTerm(330.0, 4, 0, -3, 0),
        LunarTerm(327.0, 2, -1, 2, 0),
        LunarTerm(-323.0, 0, 2, 1, 0),
        LunarTerm(299.0, 1, 1, -1, 0),
        LunarTerm(294.0, 2, 0, 3, 0),
    )

    /** Current phase at [instant]. */
    fun current(instant: Instant): PhaseState = phaseAt(julianDay(instant))

    /** Phase at an absolute Julian Date. */
    fun phaseAt(jd: Double): PhaseState {
        // Bracketing New Moons (for lunation age / length).
        val kEstimate = floor((jd - NEW_MOON_EPOCH_JD) / SYNODIC_MONTH_DAYS).toInt()
        val events = (kEstimate - 2..kEstimate + 2)
            .map { k -> newMoonJde(k.toDouble()) }
            .sorted()

        var lastNew: Double? = null
        var nextNew: Double? = null
        for (event in events) {
            if (event <= jd) lastNew = event
            if (event > jd && nextNew == null) nextNew = event
        }
        val last = lastNew ?: events.first()
        val next = nextNew ?: events.last()

        val lunationLength = next - last
        val fraction = ((jd - last) / lunationLength).coerceIn(0.0, 1.0)

        // Phase selection from the true geocentric elongation (Sun -> Moon), the
        // same quantity used by almanacs. Boundaries sit halfway between the
        // principal phases (every 45 degrees), i.e. 0=New, 2=First Quarter,
        // 4=Full, 6=Last Quarter.
        val elongation = elongationDegrees(jd)
        val index = floor((elongation / 360.0 + 1.0 / 16.0) * 8.0).toInt().mod(8)
        val phase = MoonPhase.ORDERED[index]

        // Illuminated fraction of the disc from the phase angle (≈ elongation).
        val illumination = (1.0 - cos(Math.toRadians(elongation))) / 2.0

        return PhaseState(
            phase = phase,
            index = index,
            lunationFraction = fraction,
            illumination = illumination,
            ageDays = fraction * lunationLength,
            lunationLengthDays = lunationLength,
            lastNewMoonJd = last,
            nextNewMoonJd = next,
        )
    }

    /**
     * Geocentric elongation of the Moon from the Sun (Moon longitude minus Sun
     * longitude) in degrees, normalized to 0..360. 0 = New Moon, 90 = First
     * Quarter, 180 = Full Moon, 270 = Last Quarter.
     */
    fun elongationDegrees(jd: Double): Double {
        val (sunLon, moonLon) = sunMoonEclipticLongitude(jd)
        return norm360(moonLon - sunLon)
    }

    /**
     * Apparent geocentric ecliptic longitudes (degrees) of the Sun and Moon.
     * Sun: Meeus ch. 25. Moon: Meeus ch. 47 (table 47.A longitude terms plus the
     * additive A1/A2/A3 corrections).
     */
    private fun sunMoonEclipticLongitude(jd: Double): Pair<Double, Double> {
        val t = (jd - J2000_JD) / 36525.0

        // ---- Sun (Meeus ch. 25) ----
        val sunMeanLon = norm360(280.46646 + 36000.76983 * t + 0.0003032 * t * t)
        val sunMeanAnomaly = norm360(357.52911 + 35999.05029 * t - 0.0001537 * t * t)
        val sunCenter =
            (1.914602 - 0.004817 * t - 0.000014 * t * t) * sinD(sunMeanAnomaly) +
                (0.019993 - 0.000101 * t) * sinD(2.0 * sunMeanAnomaly) +
                0.000289 * sinD(3.0 * sunMeanAnomaly)
        val sunLon = norm360(sunMeanLon + sunCenter)

        // ---- Moon (Meeus ch. 47) ----
        val moonMeanLon = norm360(
            218.3164477 + 481267.88123421 * t - 0.0015786 * t * t +
                t * t * t / 538841.0 - t * t * t * t / 65194000.0,
        )
        val d = norm360(
            297.8501921 + 445267.1114034 * t - 0.0018819 * t * t +
                t * t * t / 545868.0 - t * t * t * t / 113065000.0,
        )
        val m = sunMeanAnomaly
        val mp = norm360(
            134.9633964 + 477198.8675055 * t + 0.0087414 * t * t +
                t * t * t / 69699.0 - t * t * t * t / 14712000.0,
        )
        val f = norm360(
            93.2720950 + 483202.0175233 * t - 0.0036539 * t * t -
                t * t * t / 3526000.0 + t * t * t * t / 863310000.0,
        )
        val e = 1.0 - 0.002516 * t - 0.0000074 * t * t

        var sum = 0.0
        for (term in LUNAR_LONGITUDE_TERMS) {
            val argument = term.d * d + term.m * m + term.mp * mp + term.f * f
            var contribution = term.coefficient * sinD(argument)
            when (abs(term.m)) {
                1 -> contribution *= e
                2 -> contribution *= e * e
            }
            sum += contribution
        }

        // Additive corrections (Meeus ch. 47).
        val a1 = norm360(119.75 + 131.849 * t)
        val a2 = norm360(53.09 + 479264.290 * t)
        sum += 3958.0 * sinD(a1) + 1962.0 * sinD(moonMeanLon - f) + 318.0 * sinD(a2)

        val moonLon = norm360(moonMeanLon + sum / 1_000_000.0)
        return sunLon to moonLon
    }

    /** Julian Date (UT) for [instant]. */
    fun julianDay(instant: Instant): Double =
        instant.toEpochMilli() / MILLIS_PER_DAY + UNIX_EPOCH_JD

    /**
     * Julian Ephemeris Date (TT) of the New Moon for lunation number [k]
     * (k = 0 -> 2000-01-06 New Moon; integer k = New Moon).
     *
     * Meeus, *Astronomical Algorithms*, ch. 49: base value plus periodic
     * corrections plus a small planetary correction. Terms containing M are
     * multiplied by E, terms containing 2M by E^2. TT-UTC (~seconds) is
     * ignored; it is far below phase boundaries of ~1.8 days.
     */
    fun newMoonJde(k: Double): Double {
        val t = k / 1236.85

        val jde0 = NEW_MOON_EPOCH_JD +
            SYNODIC_MONTH_DAYS * k +
            0.00015437 * t * t -
            0.000000150 * t * t * t +
            0.00000000073 * t * t * t * t

        // Eccentricity of Earth's orbit correction factor.
        val e = 1.0 - 0.002516 * t - 0.0000074 * t * t

        // Sun's mean anomaly, degrees.
        val m = norm360(2.5534 + 29.10535670 * k - 0.0000014 * t * t - 0.00000011 * t * t * t)
        // Moon's mean anomaly, degrees.
        val mp = norm360(201.5643 + 385.81693528 * k + 0.0107582 * t * t + 0.00001238 * t * t * t - 0.000000058 * t * t * t * t)
        // Moon's argument of latitude, degrees.
        val f = norm360(160.7108 + 390.67050284 * k - 0.0016118 * t * t - 0.00000227 * t * t * t + 0.000000011 * t * t * t * t)
        // Longitude of the ascending node, degrees.
        val omega = norm360(124.7746 - 1.56375588 * k + 0.0020672 * t * t + 0.00000215 * t * t * t)

        val periodic =
            -0.40720 * sinD(mp) +
                0.17241 * e * sinD(m) +
                0.01608 * sinD(2.0 * mp) +
                0.01039 * sinD(2.0 * f) +
                0.00739 * e * sinD(mp - m) +
                -0.00514 * e * sinD(mp + m) +
                0.00208 * e * e * sinD(2.0 * m) +
                -0.00111 * sinD(mp - 2.0 * f) +
                -0.00057 * sinD(mp + 2.0 * f) +
                0.00056 * e * sinD(2.0 * mp + m) +
                -0.00042 * sinD(3.0 * mp) +
                0.00042 * e * sinD(m + 2.0 * f) +
                0.00038 * e * sinD(m - 2.0 * f) +
                -0.00024 * e * sinD(2.0 * mp - m) +
                -0.00017 * sinD(omega) +
                -0.00007 * e * e * sinD(mp + 2.0 * m) +
                0.00004 * sinD(2.0 * mp - 2.0 * f) +
                0.00004 * e * sinD(3.0 * m) +
                0.00003 * e * sinD(mp + m - 2.0 * f) +
                0.00003 * sinD(2.0 * mp + 2.0 * f) +
                -0.00003 * e * sinD(mp + m + 2.0 * f) +
                0.00003 * e * sinD(mp - m + 2.0 * f) +
                -0.00002 * e * sinD(mp - m - 2.0 * f) +
                -0.00002 * e * sinD(3.0 * mp + m) +
                0.00002 * sinD(4.0 * mp)

        // Additional planetary arguments (degrees) and correction, Meeus table 49.A.
        val a1 = norm360(299.77 + 0.107408 * k - 0.009173 * t * t)
        val a2 = norm360(251.88 + 0.016321 * k)
        val a3 = norm360(251.83 + 26.651886 * k)
        val a4 = norm360(349.42 + 36.412478 * k)
        val a5 = norm360(84.66 + 18.206239 * k)
        val a6 = norm360(141.74 + 53.303771 * k)
        val a7 = norm360(207.14 + 2.453732 * k)
        val a8 = norm360(154.84 + 7.306860 * k)
        val a9 = norm360(34.52 + 27.261239 * k)
        val a10 = norm360(207.19 + 0.121824 * k)
        val a11 = norm360(291.34 + 1.844379 * k)
        val a12 = norm360(161.72 + 24.198154 * k)
        val a13 = norm360(239.56 + 25.513099 * k)
        val a14 = norm360(331.55 + 3.592518 * k)

        val planetary =
            0.000325 * sinD(a1) +
                0.000165 * sinD(a2) +
                0.000164 * sinD(a3) +
                0.000126 * sinD(a4) +
                0.000110 * sinD(a5) +
                0.000062 * sinD(a6) +
                0.000060 * sinD(a7) +
                0.000056 * sinD(a8) +
                0.000047 * sinD(a9) +
                0.000042 * sinD(a10) +
                0.000040 * sinD(a11) +
                0.000037 * sinD(a12) +
                0.000035 * sinD(a13) +
                0.000023 * sinD(a14)

        return jde0 + periodic + planetary
    }

    private fun sinD(degrees: Double): Double = sin(Math.toRadians(degrees))

    private fun norm360(degrees: Double): Double {
        val r = degrees % 360.0
        return if (r < 0.0) r + 360.0 else r
    }
}
