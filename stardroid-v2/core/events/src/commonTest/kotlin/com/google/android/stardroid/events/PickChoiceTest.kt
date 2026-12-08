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
import com.google.android.stardroid.catalog.Equipment
import com.google.android.stardroid.catalog.FeaturedCandidate
import com.google.android.stardroid.catalog.PickKind
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.testing.assertThat
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** §6.4: the equipment rule, the rotation rules and their relaxation, the tie-break, history. */
class PickChoiceTest {
    @Test
    fun `binocular and naked-eye objects beat a better telescope object`() {
        val decision =
            choose(
                night(
                    option("dso/scope", score = 2.0, equipment = Equipment.TELESCOPE),
                    option("dso/bino"),
                ),
                emptyList(),
            )

        assertThat(decision.option?.candidate?.id?.value).isEqualTo("dso/bino")
        assertThat(decision.telescope).isFalse()
    }

    @Test
    fun `a telescope object is picked only when nothing else qualifies`() {
        val decision =
            choose(night(option("dso/scope", equipment = Equipment.TELESCOPE)), emptyList())

        assertThat(decision.option?.candidate?.id?.value).isEqualTo("dso/scope")
        assertThat(decision.telescope).isTrue()
    }

    @Test
    fun `nothing is picked from an empty night`() {
        assertThat(choose(night(), emptyList()).option).isNull()
    }

    @Test
    fun `anything picked in the previous 30 nights is skipped`() {
        val top = option("dso/top", score = 2.0)
        val other = option("dso/other")
        val history = List(28) { null } + top.copied() + null

        val decision = choose(night(top, other), history)

        assertThat(decision.option?.candidate?.id?.value).isEqualTo("dso/other")
        assertThat(decision.relaxed).isEmpty()
    }

    @Test
    fun `an object picked 31 nights ago can be picked again`() {
        val top = option("dso/top", score = 2.0)
        val history = listOf(top.copied()) + List(30) { null }

        val decision = choose(night(top, option("dso/other")), history)

        assertThat(decision.option?.candidate?.id?.value).isEqualTo("dso/top")
    }

    @Test
    fun `the 30-night rule is relaxed when it would leave nothing`() {
        val only = option("dso/only")
        val history = List(10) { null } + only.copied() + List(5) { null }

        val decision = choose(night(only), history)

        assertThat(decision.option?.candidate?.id?.value).isEqualTo("dso/only")
        assertThat(decision.relaxed).isEqualTo(setOf(RotationRule.RECENT_REPEAT))
    }

    @Test
    fun `the previous night's kind is skipped`() {
        val star = option("star/top", PickKind.STAR, score = 2.0)
        val cluster = option("dso/c")
        val history = listOf(option("star/yesterday", PickKind.STAR))

        val decision = choose(night(star, cluster), history)

        assertThat(decision.option?.candidate?.id?.value).isEqualTo("dso/c")
    }

    @Test
    fun `the same-kind rule is relaxed when it would leave nothing`() {
        val history = listOf(option("star/yesterday", PickKind.STAR))

        val decision = choose(night(option("star/a", PickKind.STAR)), history)

        assertThat(decision.option?.candidate?.id?.value).isEqualTo("star/a")
        assertThat(decision.relaxed).isEqualTo(setOf(RotationRule.SAME_KIND))
    }

    @Test
    fun `no constellation within six nights of the last one`() {
        val constellation = option("constellation/a", PickKind.CONSTELLATION, score = 2.0)
        val cluster = option("dso/c")
        val sixAgo =
            listOf(option("constellation/old", PickKind.CONSTELLATION)) +
                List(5) {
                    option("star/s$it", PickKind.STAR)
                }
        val sevenAgo =
            listOf(option("constellation/old", PickKind.CONSTELLATION)) + sixAgo.drop(1) +
                option("dso/x")

        assertThat(choose(night(constellation, cluster), sixAgo).option?.candidate?.id?.value)
            .isEqualTo("dso/c")
        assertThat(choose(night(constellation, cluster), sevenAgo).option?.candidate?.id?.value)
            .isEqualTo("constellation/a")
    }

    @Test
    fun `the constellation rule is relaxed when only constellations are left`() {
        val history =
            listOf(
                option("constellation/old", PickKind.CONSTELLATION),
                option("star/s", PickKind.STAR),
            )

        val decision = choose(night(option("constellation/a", PickKind.CONSTELLATION)), history)

        assertThat(decision.option?.candidate?.id?.value).isEqualTo("constellation/a")
        assertThat(decision.relaxed).isEqualTo(setOf(RotationRule.CONSTELLATION_WEEK))
    }

    @Test
    fun `rules are relaxed in order and only as far as needed`() {
        // Rule 1 leaves only a star; rule 2 would remove it, so it is relaxed; rule 3 is moot.
        val star = option("star/a", PickKind.STAR)
        val repeat = option("dso/repeat", score = 2.0)
        val history = listOf(repeat.copied(), option("star/yesterday", PickKind.STAR))

        val decision = choose(night(star, repeat), history)

        assertThat(decision.option?.candidate?.id?.value).isEqualTo("star/a")
        assertThat(decision.relaxed).isEqualTo(setOf(RotationRule.SAME_KIND))
    }

    @Test
    fun `a tie goes to the lower FNV-1a hash of the date and id`() {
        val a = option("dso/a")
        val b = option("dso/b")
        val expected =
            listOf("dso/a", "dso/b").minBy { tieBreakHash("${JAN_NIGHT_DATE}|$it") }

        assertThat(
            choose(night(a, b), emptyList()).option?.candidate?.id?.value,
        ).isEqualTo(expected)
        assertThat(
            choose(night(b, a), emptyList()).option?.candidate?.id?.value,
        ).isEqualTo(expected)
    }

    @Test
    fun `the tie-break hash is 64-bit FNV-1a`() {
        assertThat(tieBreakHash("")).isEqualTo(0xcbf29ce484222325uL)
        assertThat(tieBreakHash("a")).isEqualTo(0xaf63dc4c8601ec8cuL)
        assertThat(tieBreakHash("foobar")).isEqualTo(0x85944171f73967e8uL)
    }

    @Test
    fun `the same night and place give the same pick`() {
        val first = pickTonight(nightAt("2027-01-10T23:00:00Z"), GREENWICH, POOL, null, emptyList())
        val again = pickTonight(nightAt("2027-01-10T23:00:00Z"), GREENWICH, POOL, null, emptyList())
        val later = pickTonight(nightAt("2027-01-11T02:00:00Z"), GREENWICH, POOL, null, emptyList())

        assertThat(first).isNotNull()
        assertThat(again).isEqualTo(first)
        assertThat(later).isEqualTo(first)
    }

    @Test
    fun `each night's replay remembers what the night before really showed`() {
        val picker = TonightPicker(GREENWICH, POOL, null, emptyList(), KeplerianEphemeris)
        val first = JAN_NIGHT_DATE.plus(-5, DateTimeUnit.DAY)
        val decisions =
            (0 until 15).map { picker.decide(picker.nightOn(first.plus(it, DateTimeUnit.DAY))) }

        decisions.zipWithNext().forEach { (before, after) ->
            assertThat(after.previous?.candidate?.id).isEqualTo(before.option?.candidate?.id)
        }
        decisions.zipWithNext().forEach { (before, after) ->
            assertThat(after.option?.candidate?.id).isNotEqualTo(before.option?.candidate?.id)
        }
    }

    @Test
    fun `the computed Algol minima match two published times`() {
        // Flagged for the maintainer to verify against the printed tables:
        // Sky & Telescope, This Week's Sky at a Glance, Oct 16-25 2026: 9:52 p.m. EDT on Oct 17.
        assertNearMinimum(Instant.parse("2026-10-18T01:52:00Z"))
        // Astronomy, The Sky This Week, Sep 4-11 2026: 9:50 p.m. EDT on Sep 4.
        assertNearMinimum(Instant.parse("2026-09-05T01:50:00Z"))
    }

    @Test
    fun `no Algol minimum is reported for a span between two minima`() {
        val afterEpoch = ALGOL_EPOCH + 30.minutes

        assertThat(algolMinimumBetween(afterEpoch, afterEpoch + 48.hours)).isNull()
    }

    private fun assertNearMinimum(published: Instant) {
        val computed = algolMinimumBetween(published - 12.hours, published + 12.hours)
        assertThat(computed).isNotNull()
        assertThat(computed!! - published).isIn(-15.minutes..15.minutes)
    }

    private fun nightAt(iso: String) = nightWindow(Instant.parse(iso), GREENWICH)

    private fun night(vararg options: PickOption) =
        PickNight(JAN_NIGHT_DATE, JAN_NIGHT, 0.0, options.toList())

    private fun option(
        id: String,
        kind: PickKind = PickKind.CLUSTER,
        score: Double = 1.0,
        equipment: Equipment = Equipment.BINOCULARS,
    ) = PickOption(
        candidate = candidate(id, kind, equipment = equipment),
        windowStart = JAN_NIGHT.darkStart!!,
        windowEnd = JAN_NIGHT.darkEnd!!,
        bestAltitudeDeg = 60.0,
        meridianTime = JAN_DARK_MIDDLE,
        reason = null,
        score = score,
    )

    /** The same object as a past night's pick. */
    private fun PickOption.copied() =
        PickOption(candidate, windowStart, windowEnd, bestAltitudeDeg, meridianTime, reason, score)

    private companion object {
        /** A dozen bright winter and all-year objects, enough to rotate through a fortnight. */
        val POOL: List<FeaturedCandidate> =
            listOf(
                candidate("dso/m45", position = RaDec(56.75, 24.12), interest = 1.0),
                candidate("dso/m44", position = RaDec(130.1, 19.67), interest = 0.8),
                candidate("dso/m35", position = RaDec(92.25, 24.33), interest = 0.65),
                candidate("dso/double_cluster", position = RaDec(34.75, 57.13), interest = 0.9),
                candidate("dso/m42", PickKind.GALAXY_NEBULA, RaDec(83.82, -5.39), interest = 1.0),
                candidate("dso/m31", PickKind.GALAXY_NEBULA, RaDec(10.68, 41.27), interest = 0.95),
                candidate("star/capella", PickKind.STAR, RaDec(79.17, 46.0), magnitude = 0.08),
                candidate("star/betelgeuse", PickKind.STAR, RaDec(88.79, 7.41), magnitude = 0.5),
                candidate("star/polaris", PickKind.STAR, RaDec(37.95, 89.26), magnitude = 2.0),
                candidate(
                    "constellation/orion",
                    PickKind.CONSTELLATION,
                    RaDec(83.0, 5.0),
                    magnitude = null,
                ),
                candidate(
                    "constellation/ursa_major",
                    PickKind.CONSTELLATION,
                    RaDec(165.0, 55.0),
                    magnitude = null,
                ),
                candidate(
                    "constellation/cassiopeia",
                    PickKind.CONSTELLATION,
                    RaDec(15.0, 60.0),
                    magnitude = null,
                ),
            )
    }
}
