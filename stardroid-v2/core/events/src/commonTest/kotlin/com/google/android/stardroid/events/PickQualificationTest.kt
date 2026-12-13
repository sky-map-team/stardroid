/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.events

import com.google.android.stardroid.astronomy.meanSiderealTimeDeg
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.MeteorShower
import com.google.android.stardroid.catalog.MonthDay
import com.google.android.stardroid.catalog.PickKind
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.testing.assertThat
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** §6.3, one rule at a time, and the §6.5 reasons. */
class PickQualificationTest {
    // Rule 1: high enough for long enough.

    @Test
    fun `an object high through the dark window qualifies with its longest run as the window`() {
        val option = evaluate(listOf(candidate("dso/a"))).single()

        assertThat(option.window.start).isAtLeast(JAN_NIGHT.darkStart!!)
        assertThat(option.window.end).isAtMost(JAN_NIGHT.darkEnd!!)
        assertThat(option.window.end - option.window.start).isAtLeast(6.hours)
        assertThat(option.bestAltitudeDeg).isAtLeast(89.0)
        assertThat(option.meridianTime - JAN_DARK_MIDDLE).isIn(-1.minutes..1.minutes)
    }

    @Test
    fun `a cluster that never reaches 30 degrees is out but a star there is in`() {
        val low = culminating(maxAltDeg = 28.0)

        assertThat(evaluate(listOf(candidate("dso/low", position = low)))).isEmpty()
        assertThat(evaluate(listOf(candidate("star/low", PickKind.STAR, low)))).hasSize(1)
        assertThat(evaluate(listOf(candidate("con/low", PickKind.CONSTELLATION, low)))).hasSize(1)
    }

    @Test
    fun `an object above 30 degrees for under an hour is out`() {
        // Culminating at 30.2° it spends about 45 minutes above 30°; at 32°, over two hours.
        val brief = candidate("dso/brief", position = culminating(maxAltDeg = 30.2))
        val long = candidate("dso/long", position = culminating(maxAltDeg = 32.0))

        assertThat(evaluate(listOf(brief, long)).map { it.candidate.id.value })
            .isEqualTo(listOf("dso/long"))
    }

    // Rule 2: dark enough.

    @Test
    fun `a galaxy needs an astronomically dark window`() {
        val noAstro = JAN_NIGHT.copy(astroStart = null, astroEnd = null)
        val galaxy = candidate("dso/g", PickKind.GALAXY_NEBULA)

        assertThat(evaluate(listOf(galaxy), night = noAstro)).isEmpty()
        assertThat(evaluate(listOf(candidate("dso/c")), night = noAstro)).hasSize(1)
        val option = evaluate(listOf(galaxy)).single()
        assertThat(option.window.start).isAtLeast(JAN_NIGHT.astroStart!!)
        assertThat(option.window.end).isAtMost(JAN_NIGHT.astroEnd!!)
    }

    // Rule 3: the Moon allows it.

    @Test
    fun `a galaxy is out when a Moon over 40 percent lit is up for most of its window`() {
        val galaxy = listOf(candidate("dso/g", PickKind.GALAXY_NEBULA))

        assertThat(evaluate(galaxy, moonUpAllNight(0.45))).isEmpty()
        assertThat(evaluate(galaxy, moonUpAllNight(0.15))).hasSize(1)
    }

    @Test
    fun `a galaxy is out within 30 degrees of a Moon over 20 percent lit`() {
        val galaxy = candidate("dso/g", PickKind.GALAXY_NEBULA, culminating(maxAltDeg = 60.0))

        assertThat(evaluate(listOf(galaxy), moonBeside(galaxy.position, 20.0, 0.25))).isEmpty()
        assertThat(evaluate(listOf(galaxy), moonBeside(galaxy.position, 20.0, 0.15))).hasSize(1)
        assertThat(evaluate(listOf(galaxy), moonBeside(galaxy.position, 35.0, 0.25))).hasSize(1)
    }

    @Test
    fun `nothing is picked within 5 degrees of a Moon over half lit`() {
        val kinds = PickKind.entries.map { candidate("x/${it.name}", it, culminating(60.0)) }

        kinds.forEach { c ->
            assertThat(evaluate(listOf(c), moonBeside(c.position, 3.0, 0.6))).isEmpty()
        }
    }

    @Test
    fun `a cluster close to a Moon half lit or less is allowed`() {
        val cluster = candidate("dso/c", position = culminating(60.0))

        assertThat(evaluate(listOf(cluster), moonBeside(cluster.position, 3.0, 0.5))).hasSize(1)
    }

    // Rule 4: the sky allows it.

    @Test
    fun `a dark-sky object is out under a sky limit brighter than 5 point 5`() {
        val faint = listOf(candidate("dso/f", needsDarkSky = true))

        assertThat(evaluate(faint, faintestLimit = 5.0)).isEmpty()
        assertThat(evaluate(faint, faintestLimit = 6.0)).hasSize(1)
        assertThat(evaluate(faint, faintestLimit = null)).hasSize(1)
    }

    @Test
    fun `a dark-sky object is out while a Moon over 25 percent lit is up`() {
        val faint = listOf(candidate("dso/f", needsDarkSky = true))

        assertThat(evaluate(faint, moonUpAllNight(0.3))).isEmpty()
        assertThat(evaluate(faint, moonUpAllNight(0.2))).hasSize(1)
        assertThat(evaluate(faint, FixedMoon(RaDec(0.0, -85.0), 0.9))).hasSize(1)
    }

    @Test
    fun `a galaxy fainter than magnitude 5 is out under a sky limit of 4 point 5 or brighter`() {
        val faint = listOf(candidate("dso/g", PickKind.GALAXY_NEBULA, magnitude = 6.0))
        val bright = listOf(candidate("dso/b", PickKind.GALAXY_NEBULA, magnitude = 4.0))

        assertThat(evaluate(faint, faintestLimit = 4.5)).isEmpty()
        assertThat(evaluate(faint, faintestLimit = 5.0)).hasSize(1)
        assertThat(evaluate(faint, faintestLimit = null)).hasSize(1)
        assertThat(evaluate(bright, faintestLimit = 4.5)).hasSize(1)
    }

    // Rule 5: no full darkness.

    @Test
    fun `with no full darkness only stars of magnitude 1 point 5 or brighter qualify`() {
        val location = LatLong(60.0, 0.0)
        val night = nightWindow(Instant.parse("2027-06-21T12:00:00Z"), location)
        assertThat(night.kind).isEqualTo(NightKind.NO_FULL_DARKNESS)
        val vega = RaDec(279.23, 38.78)
        val candidates =
            listOf(
                candidate("star/bright", PickKind.STAR, vega, magnitude = 0.0),
                candidate("star/dim", PickKind.STAR, vega, magnitude = 2.0),
                candidate("dso/c", PickKind.CLUSTER, vega, magnitude = 0.0),
                candidate("con/c", PickKind.CONSTELLATION, vega, magnitude = null),
            )

        val options =
            evaluate(candidates, night = night, date = LocalDate(2027, 6, 21), location = location)

        val option = options.single()
        assertThat(option.candidate.id.value).isEqualTo("star/bright")
        assertThat(option.window.start).isAtLeast(night.start)
        assertThat(option.window.end).isAtMost(night.end)
    }

    @Test
    fun `with no full darkness a bright star below 20 degrees at the darkest moment is out`() {
        val location = LatLong(60.0, 0.0)
        val night = nightWindow(Instant.parse("2027-06-21T12:00:00Z"), location)
        // Culminating at noon, it is near its lowest around midnight.
        val low = RaDec(raOnMeridianAt(Instant.parse("2027-06-21T12:00:00Z")), 30.0)

        val options =
            evaluate(
                listOf(candidate("star/low", PickKind.STAR, low, magnitude = 0.0)),
                night = night,
                date = LocalDate(2027, 6, 21),
                location = location,
            )

        assertThat(options).isEmpty()
    }

    @Test
    fun `a one-sample twilight span gives a finite score`() {
        // Sunset and sunrise on the same 10-minute sample: the dark window has no length.
        val at = Instant.parse("2027-06-21T23:00:00Z")
        val location = LatLong(60.0, 0.0)
        val night =
            JAN_NIGHT.copy(
                kind = NightKind.NO_FULL_DARKNESS,
                start = at,
                end = at,
                sunset = at,
                darkStart = null,
                darkEnd = null,
                astroStart = null,
                astroEnd = null,
                sunrise = at,
            )
        val overhead = RaDec(meanSiderealTimeDeg(at, 0.0), 60.0)

        val option =
            evaluate(
                listOf(candidate("star/s", PickKind.STAR, overhead, magnitude = 0.0)),
                night = night,
                date = LocalDate(2027, 6, 21),
                location = location,
            ).single()

        assertThat(option.score.isNaN()).isFalse()
        assertThat(windowShare(0.minutes, 0.minutes)).isEqualTo(1.0)
        assertThat(windowShare(2.hours, 4.hours)).isEqualTo(0.5)
        assertThat(windowShare(5.hours, 4.hours)).isEqualTo(1.0)
    }

    @Test
    fun `a night of midnight sun has no pick`() {
        val location = LatLong(70.0, 0.0)
        val night = nightWindow(Instant.parse("2027-06-21T12:00:00Z"), location)
        assertThat(night.kind).isEqualTo(NightKind.MIDNIGHT_SUN)

        assertThat(evaluate(listOf(candidate("star/s", PickKind.STAR)), night = night)).isEmpty()
    }

    // §6.5 reasons.

    @Test
    fun `Algol with a minimum in its window gets the Algol reason`() {
        // The night of 2026-11-06 at 51°N: Algol is high all night, and ALGOL_EPOCH (03:42 UT)
        // falls in it.
        val night =
            JAN_NIGHT.copy(
                start = Instant.parse("2026-11-06T16:30:00Z"),
                darkStart = Instant.parse("2026-11-06T17:50:00Z"),
                darkEnd = Instant.parse("2026-11-07T05:20:00Z"),
                astroStart = Instant.parse("2026-11-06T18:30:00Z"),
                astroEnd = Instant.parse("2026-11-07T04:40:00Z"),
            )
        val algol = candidate("star/algol", PickKind.STAR, RaDec(47.04, 40.96), magnitude = 2.1)

        val option = evaluate(listOf(algol), night = night, date = LocalDate(2026, 11, 6)).single()

        val reason = option.reason as PickReason.AlgolMinimum
        assertThat(reason.time - ALGOL_EPOCH).isIn(-1.minutes..1.minutes)
    }

    @Test
    fun `Algol with no minimum in its window has no Algol reason`() {
        // The minima either side of JAN_NIGHT: about 2027-01-09 05:30 and 2027-01-12 02:19 UT.
        val algol = candidate("star/algol", PickKind.STAR, RaDec(47.04, 40.96), magnitude = 2.1)

        val option = evaluate(listOf(algol)).single()

        assertThat(option.reason is PickReason.AlgolMinimum).isFalse()
    }

    @Test
    fun `a radiant constellation gets the shower reason on the peak night only`() {
        val constellation =
            candidate(
                "constellation/orion",
                PickKind.CONSTELLATION,
                culminating(transit = OFF_BEST),
            )
        // JAN_NIGHT_DATE (the 10th) is the night that ends on the 11th.
        val shower = shower(peak = MonthDay(1, 11), constellation.id)

        val onPeak = evaluate(listOf(constellation), showers = listOf(shower)).single()
        val dayAfter =
            evaluate(listOf(constellation), showers = listOf(shower.copy(peak = MonthDay(1, 10))))
                .single()

        assertThat(onPeak.reason).isEqualTo(PickReason.ShowerRadiant(shower))
        assertThat(onPeak.showerPeak).isTrue()
        assertThat(dayAfter.reason).isNull()
        assertThat(dayAfter.showerPeak).isFalse()
        assertThat(onPeak.score - dayAfter.score).isWithin(1e-9).of(0.4)
    }

    @Test
    fun `a radiant constellation too low on its peak night still does not qualify`() {
        val low =
            candidate("constellation/low", PickKind.CONSTELLATION, culminating(maxAltDeg = 20.0))
        val shower = shower(peak = MonthDay(1, 11), low.id)

        assertThat(evaluate(listOf(low), showers = listOf(shower))).isEmpty()
    }

    @Test
    fun `a star close to a Moon half lit or less is close to the Moon`() {
        val star = candidate("star/s", PickKind.STAR, culminating(60.0, transit = OFF_BEST))

        val near = evaluate(listOf(star), moonBeside(star.position, 3.0, 0.3)).single()
        val far = evaluate(listOf(star), moonBeside(star.position, 8.0, 0.3)).single()

        assertThat(near.reason).isEqualTo(PickReason.NearMoon)
        assertThat(far.reason).isNull()
    }

    @Test
    fun `an object crossing the meridian near the middle of the dark window is at its best`() {
        val best = candidate("dso/best", position = culminating(60.0, JAN_DARK_MIDDLE + 40.minutes))
        val off = candidate("dso/off", position = culminating(60.0, OFF_BEST))

        val options = evaluate(listOf(best, off)).associateBy { it.candidate.id.value }

        assertThat(options.getValue("dso/best").reason).isEqualTo(PickReason.AtItsBest)
        assertThat(options.getValue("dso/off").reason).isNull()
        assertThat(options.getValue("dso/best").score)
            .isGreaterThan(options.getValue("dso/off").score)
    }

    @Test
    fun `a bright Moon up most of the night gives the bright-Moon reason when nothing else does`() {
        val cluster = candidate("dso/c", position = culminating(60.0, OFF_BEST))
        val atBest = candidate("dso/b", position = culminating(60.0))

        val options =
            evaluate(
                listOf(cluster, atBest),
                moonUpAllNight(0.8),
            ).associateBy { it.candidate.id.value }

        assertThat(options.getValue("dso/c").reason).isEqualTo(PickReason.BrightMoon)
        assertThat(options.getValue("dso/b").reason).isEqualTo(PickReason.AtItsBest)
        assertThat(evaluate(listOf(cluster), moonUpAllNight(0.5)).single().reason).isNull()
    }

    @Test
    fun `the strongest reason wins when several apply`() {
        val constellation =
            candidate("constellation/orion", PickKind.CONSTELLATION, culminating(60.0))
        val shower = shower(peak = MonthDay(1, 11), constellation.id)

        val option = evaluate(listOf(constellation), showers = listOf(shower)).single()

        assertThat(option.reason).isEqualTo(PickReason.ShowerRadiant(shower))
    }

    private fun shower(
        peak: MonthDay,
        constellation: CelestialObjectId,
    ) = MeteorShower(
        id = CelestialObjectId("shower/test"),
        name = "Test shower",
        radiant = RaDec(90.0, 20.0),
        activeFrom = MonthDay(1, 1),
        peak = peak,
        activeTo = MonthDay(1, 20),
        peakZhr = 50,
        constellationIds = listOf(constellation),
    )

    private companion object {
        // Three hours off the dark window's middle: no "at its best", still high for hours.
        val OFF_BEST = JAN_DARK_MIDDLE - 3.hours
    }
}
