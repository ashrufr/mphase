package com.mphase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class MidnightRefreshSchedulerTest {

    @Test
    fun nextMidnightDuringDayReturnsTomorrowLocalMidnight() {
        val zone = ZoneId.of("Africa/Johannesburg") // Southern hemisphere, UTC+2 in December.
        val now = Instant.parse("2026-12-11T18:56:00Z") // 20:56 local, not midnight.
        val next = MidnightRefreshScheduler.nextMidnightMillis(now.toEpochMilli(), zone)

        val nextZoned = Instant.ofEpochMilli(next).atZone(zone)
        assertEquals(LocalDate.of(2026, 12, 12), nextZoned.toLocalDate())
        assertEquals(LocalTime.MIDNIGHT, nextZoned.toLocalTime())
        assertEquals(Instant.parse("2026-12-11T22:00:00Z"), Instant.ofEpochMilli(next))
    }

    @Test
    fun nextMidnightBeforeLocalMidnightReturnsTodayMidnight() {
        val zone = ZoneId.of("Africa/Johannesburg")
        val now = Instant.parse("2026-12-11T21:59:59Z") // 23:59:59 local.
        val next = MidnightRefreshScheduler.nextMidnightMillis(now.toEpochMilli(), zone)

        assertEquals(Instant.parse("2026-12-11T22:00:00Z"), Instant.ofEpochMilli(next))
        assertEquals(LocalTime.MIDNIGHT, Instant.ofEpochMilli(next).atZone(zone).toLocalTime())
    }

    @Test
    fun exactlyMidnightSchedulesNextDayNotAnImmediateDuplicate() {
        val zone = ZoneId.of("UTC")
        val now = Instant.parse("2026-12-12T00:00:00Z")
        val next = MidnightRefreshScheduler.nextMidnightMillis(now.toEpochMilli(), zone)

        assertEquals(Instant.parse("2026-12-13T00:00:00Z"), Instant.ofEpochMilli(next))
        assertTrue(next > now.toEpochMilli())
    }

    @Test
    fun localMidnightIsNotAssumedToBeUtcMidnight() {
        val zone = ZoneId.of("America/New_York")
        val now = Instant.parse("2026-12-11T12:00:00Z")
        val next = MidnightRefreshScheduler.nextMidnightMillis(now.toEpochMilli(), zone)
        val nextZoned = Instant.ofEpochMilli(next).atZone(zone)

        // In December, local midnight in New York is 05:00 UTC.
        assertEquals(Instant.parse("2026-12-12T05:00:00Z"), Instant.ofEpochMilli(next))
        assertEquals(LocalTime.MIDNIGHT, nextZoned.toLocalTime())
    }

    @Test
    fun timezoneChangesChangeTheTargetInstantForTheSameWallClockNow() {
        val now = Instant.parse("2026-12-11T12:00:00Z").toEpochMilli()
        val johannesburg = MidnightRefreshScheduler.nextMidnightMillis(now, ZoneId.of("Africa/Johannesburg"))
        val newYork = MidnightRefreshScheduler.nextMidnightMillis(now, ZoneId.of("America/New_York"))
        val utc = MidnightRefreshScheduler.nextMidnightMillis(now, ZoneId.of("UTC"))

        assertEquals(Instant.parse("2026-12-11T22:00:00Z"), Instant.ofEpochMilli(johannesburg))
        assertEquals(Instant.parse("2026-12-12T05:00:00Z"), Instant.ofEpochMilli(newYork))
        assertEquals(Instant.parse("2026-12-12T00:00:00Z"), Instant.ofEpochMilli(utc))
    }

    @Test
    fun daylightSavingTransitionsStillTargetLocalMidnight() {
        val zone = ZoneId.of("America/New_York")
        // Saturday 2026-03-07 23:30 EST; Sunday local midnight is still EST.
        val now = Instant.parse("2026-03-08T04:30:00Z").toEpochMilli()
        val next = MidnightRefreshScheduler.nextMidnightMillis(now, zone)
        val nextZoned = Instant.ofEpochMilli(next).atZone(zone)

        assertEquals(Instant.parse("2026-03-08T05:00:00Z"), Instant.ofEpochMilli(next))
        assertEquals(LocalTime.MIDNIGHT, nextZoned.toLocalTime())
    }
}
