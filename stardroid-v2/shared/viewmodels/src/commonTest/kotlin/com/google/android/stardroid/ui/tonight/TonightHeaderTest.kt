/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import com.google.android.stardroid.events.NightKind
import com.google.android.stardroid.events.NightWindow
import com.google.android.stardroid.testing.assertThat
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours

class TonightHeaderTest {
    private val format: (Instant) -> String = { "${(it - T0).inWholeHours}h" }

    @Test
    fun `a normal night shows sunset - the dark span and sunrise`() {
        val header = tonightHeader(window(NightKind.NORMAL), format)

        assertThat(header).isEqualTo(
            TonightHeader(NightKind.NORMAL, "0h", DarkSpan("2h", "12h"), "14h"),
        )
    }

    @Test
    fun `a night without full darkness shows only sunset and sunrise`() {
        val header =
            tonightHeader(
                window(NightKind.NO_FULL_DARKNESS).copy(darkStart = null, darkEnd = null),
                format,
            )

        assertThat(header).isEqualTo(TonightHeader(NightKind.NO_FULL_DARKNESS, "0h", null, "14h"))
    }

    @Test
    fun `midnight sun shows no items`() {
        val sunUp =
            NightWindow(
                NightKind.MIDNIGHT_SUN,
                start = T0,
                end = T0 + 24.hours,
                sunset = null,
                darkStart = null,
                darkEnd = null,
                astroStart = null,
                astroEnd = null,
                sunrise = null,
            )
        val header = tonightHeader(sunUp, format)

        assertThat(header).isEqualTo(TonightHeader(NightKind.MIDNIGHT_SUN, null, null, null))
    }

    @Test
    fun `a polar night shows only the dark span`() {
        val header =
            tonightHeader(
                window(NightKind.POLAR_NIGHT).copy(sunset = null, sunrise = null),
                format,
            )

        assertThat(header).isEqualTo(
            TonightHeader(NightKind.POLAR_NIGHT, null, DarkSpan("2h", "12h"), null),
        )
    }

    @Test
    fun `the last sunset before polar night shows sunset and dark sky but no sunrise`() {
        val header = tonightHeader(window(NightKind.NORMAL).copy(sunrise = null), format)

        assertThat(header).isEqualTo(
            TonightHeader(NightKind.NORMAL, "0h", DarkSpan("2h", "12h"), null),
        )
    }

    @Test
    fun `a polar night dark from noon to noon shows no dark span`() {
        val header =
            tonightHeader(
                window(NightKind.POLAR_NIGHT).copy(
                    sunset = null,
                    sunrise = null,
                    darkStart = T0,
                    darkEnd = T0 + 14.hours,
                ),
                format,
            )

        assertThat(header).isEqualTo(TonightHeader(NightKind.POLAR_NIGHT, null, null, null))
    }

    private fun window(kind: NightKind) =
        NightWindow(
            kind = kind,
            start = T0,
            end = T0 + 14.hours,
            sunset = T0,
            darkStart = T0 + 2.hours,
            darkEnd = T0 + 12.hours,
            astroStart = null,
            astroEnd = null,
            sunrise = T0 + 14.hours,
        )

    private companion object {
        val T0: Instant = Instant.fromEpochSeconds(1_796_659_200)
    }
}
