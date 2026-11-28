package com.mphase

import java.time.Instant
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Computes the current moon phase for a given instant.
 *
 * The timing of the four principal phases (New Moon, First Quarter, Full Moon,
 * Last Quarter) is computed with the algorithm of Jean Meeus,
 * *Astronomical Algorithms*, Chapter 49 ("Phases of the Moon"), which yields
 * New Moon times accurate to well under a minute. The current phase is then
 * classified into one of the eight principal phases using the fractional
 * position between the surrounding New Moons, with boundaries halfway between
 * the events (e.g. New Moon spans +/-1/16 of a lunation around the event).
 *
 * Only New Moon events are needed for classification; no external data or
 * network access is required.
 */
object MoonPhaseCalculator {

    /** Mean synodic month in days, used to bracket the known phase events. */
    private const val SYNODIC_MONTH_DAYS = 29.530588861

    /** Julian Date of the k=0 reference New Moon used by Meeus (2000-01-06T18:14Z region). */
    private const val NEW_MOON_EPOCH_JD = 2451550.09766

    /** Julian Date of the Unix epoch (1970-01-01T00:00Z). */
    private const val UNIX_EPOCH_JD = 2440587.5

    private const val MILLIS_PER_DAY = 86_400_000.0

    /** Result of a phase computation. */
    data class PhaseState(
        /** One of the eight principal phases. */
        val phase: MoonPhase,
        /** Index 0..7 into [MoonPhase.ORDERED]; 0 = New Moon. */
        val index: Int,
        /** Fraction 0..1 of the current lunation since the last New Moon. */
        val lunationFraction: Double,
        /** Approximate illuminated fraction of the moon's disc, 0..1. */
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

    /** Current phase at [instant]. */
    fun current(instant: Instant): PhaseState = phaseAt(julianDay(instant))

    /** Phase at an absolute Julian Date. */
    fun phaseAt(jd: Double): PhaseState {
        // k counts lunations since the Meeus reference New Moon.
        val kEstimate = floor((jd - NEW_MOON_EPOCH_JD) / SYNODIC_MONTH_DAYS).toInt()

        // Collect accurate New Moon events around the current date.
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
        // Fractional position inside the current lunation, 0 at last New Moon.
        val fraction = ((jd - last) / lunationLength).coerceIn(0.0, 1.0)

        // Eight equal phase regions, boundaries halfway between events:
        // index 0 = New Moon, 2 = First Quarter, 4 = Full Moon, 6 = Last Quarter.
        val index = floor((fraction + 1.0 / 16.0) * 8.0).toInt().mod(8)
        val phase = MoonPhase.ORDERED[index]

        // Illuminated fraction of the disc, 0 at New, 1 at Full.
        val illumination = (1.0 - cos(2.0 * Math.PI * fraction)) / 2.0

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
