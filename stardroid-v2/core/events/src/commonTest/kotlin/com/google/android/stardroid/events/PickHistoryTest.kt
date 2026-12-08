/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.events

import com.google.android.stardroid.astronomy.KeplerianEphemeris
import com.google.android.stardroid.catalog.PickKind
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.testing.assertThat
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

/** The replayed history, the night's date and window, and agreement across platforms (§6.8). */
class PickHistoryTest {
    @Test
    fun `the picks for ten nights are pinned so the JVM and iOS must agree`() {
        // A golden: libm differences between platforms that flipped any comparison in the
        // replay would change these. Recompute only for a deliberate change to the rules.
        val picks =
            (0 until 10).map { day ->
                val night = nightWindow(Instant.parse("2027-01-05T22:00:00Z") + day.days, GREENWICH)
                pickTonight(
                    night,
                    GREENWICH,
                    PICK_TEST_POOL,
                    null,
                    emptyList(),
                )?.candidate?.id?.value
            }

        assertThat(picks).isEqualTo(GOLDEN_PICKS)
    }

    @Test
    fun `a cached block history gives the same picks as replaying each night`() {
        val first = nightWindow(Instant.parse("2027-01-05T22:00:00Z"), GREENWICH)
        val history = pickHistory(first, GREENWICH, PICK_TEST_POOL, null, emptyList())

        (0 until 10).forEach { day ->
            val night = nightWindow(Instant.parse("2027-01-05T22:00:00Z") + day.days, GREENWICH)
            assertThat(history.covers(night, GREENWICH)).isTrue()
            assertThat(
                pickTonight(night, GREENWICH, PICK_TEST_POOL, null, emptyList(), history = history),
            )
                .isEqualTo(pickTonight(night, GREENWICH, PICK_TEST_POOL, null, emptyList()))
        }
    }

    @Test
    fun `a history from another block or place is not used`() {
        val january = nightWindow(Instant.parse("2027-01-05T22:00:00Z"), GREENWICH)
        val march = nightWindow(Instant.parse("2027-03-10T22:00:00Z"), GREENWICH)
        val history = pickHistory(january, GREENWICH, PICK_TEST_POOL, null, emptyList())

        assertThat(history.covers(march, GREENWICH)).isFalse()
        assertThat(history.covers(january, LatLong(40.0, 0.0))).isFalse()
        assertThat(
            pickTonight(march, GREENWICH, PICK_TEST_POOL, null, emptyList(), history = history),
        )
            .isEqualTo(pickTonight(march, GREENWICH, PICK_TEST_POOL, null, emptyList()))
    }

    @Test
    fun `east of Greenwich 23 00 and 02 00 local are the same night`() {
        // 151.2°E: local mean time is UT + 10 h 05 min.
        assertSameNight(
            LatLong(-33.9, 151.2),
            LocalDate(2027, 1, 10),
            Instant.parse("2027-01-10T12:55:00Z"),
        )
    }

    @Test
    fun `west of Greenwich 23 00 and 02 00 local are the same night`() {
        // 120°W: local mean time is UT − 8 h.
        assertSameNight(
            LatLong(37.0, -120.0),
            LocalDate(2027, 1, 10),
            Instant.parse("2027-01-11T07:00:00Z"),
        )
    }

    @Test
    fun `at 60 north in June 23 00 and 02 00 are the same night`() {
        assertSameNight(
            LatLong(60.0, 0.0),
            LocalDate(2027, 6, 21),
            Instant.parse("2027-06-21T23:00:00Z"),
        )
    }

    /**
     * Opened at 23:00 and at 02:00 local mean time ([at23] is the first in UT), the night is the
     * same, belongs to [date], and the caller's window qualifies exactly what the replay's does.
     */
    private fun assertSameNight(
        location: LatLong,
        date: LocalDate,
        at23: Instant,
    ) {
        val late = nightWindow(at23, location)
        val early = nightWindow(at23 + 3.hours, location)
        val picker = TonightPicker(location, WIDE_POOL, null, emptyList(), KeplerianEphemeris)

        assertThat(early).isEqualTo(late)
        assertThat(picker.nightDate(late)).isEqualTo(date)
        assertThat(picker.windowOn(date)).isEqualTo(late)
        val fromCaller =
            PickEvaluator(location, WIDE_POOL, null, emptyList(), KeplerianEphemeris)
                .evaluate(date, late)
                .options
        assertThat(fromCaller).isNotEmpty()
        assertThat(fromCaller.map(::summary)).isEqualTo(picker.nightOn(date).options.map(::summary))
        assertThat(pickTonight(early, location, WIDE_POOL, null, emptyList()))
            .isEqualTo(pickTonight(late, location, WIDE_POOL, null, emptyList()))
    }

    private fun summary(option: PickOption) =
        listOf(
            option.candidate.id,
            option.windowStart,
            option.windowEnd,
            option.score,
            option.reason,
        )

    private companion object {
        // The test pool is small, so the 30-night rule is relaxed and the Orion Nebula returns.
        val GOLDEN_PICKS: List<String?> =
            listOf(
                "dso/m42",
                "dso/m45",
                "dso/m42",
                "dso/m45",
                "dso/m42",
                "dso/double_cluster",
                "dso/m42",
                "dso/m44",
                "constellation/orion",
                "star/betelgeuse",
            )

        /** [PICK_TEST_POOL] plus bright stars for the far south and a northern summer night. */
        val WIDE_POOL =
            PICK_TEST_POOL +
                listOf(
                    star("star/vega", RaDec(279.23, 38.78), 0.03),
                    star("star/arcturus", RaDec(213.92, 19.18), -0.05),
                    star("star/canopus", RaDec(95.99, -52.7), -0.74),
                    star("star/sirius", RaDec(101.29, -16.72), -1.46),
                )

        fun star(
            id: String,
            position: RaDec,
            magnitude: Double,
        ) = candidate(id, PickKind.STAR, position, magnitude = magnitude)
    }
}
