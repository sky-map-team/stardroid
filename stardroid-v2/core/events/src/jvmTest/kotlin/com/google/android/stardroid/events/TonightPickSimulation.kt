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
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.Equipment
import com.google.android.stardroid.catalog.FeaturedCandidate
import com.google.android.stardroid.catalog.MeteorShower
import com.google.android.stardroid.catalog.MonthDay
import com.google.android.stardroid.catalog.PickKind
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Runs the picker over every night of 2027 at eight latitudes and writes
 * docs/design/tonight-pick-simulation.md (tonight-sheet-redesign.md §6.7). Skipped by `check`;
 * run with `./gradlew :core:events:jvmTest -PtonightPickSimulation`.
 *
 * Each night is decided exactly as [pickTonight] decides it, replaying its own history
 * (tonight-sheet-redesign.md §6.8); the picker caches each night's evaluation, so the replays are
 * cheap.
 */
class TonightPickSimulation {
    @Test
    fun `simulate every night of 2027`() {
        val poolDir = File(requireNotNull(System.getProperty("skymap.pickPool")))
        val report = File(requireNotNull(System.getProperty("skymap.pickSimulationReport")))
        val pool = loadPool(File(poolDir, "pool.tsv"))
        val showers = loadShowers(File(poolDir, "showers.tsv"))
        assertTrue(pool.isNotEmpty(), "empty pool")

        val timing = timePickTonight(pool, showers)
        val results = LATITUDES.map { simulate(it, pool, showers) }
        report.writeText(render(pool, showers, timing, results))
        println("Wrote ${report.absolutePath}")
    }

    private class NightResult(
        val date: LocalDate,
        val decision: PickDecision?,
        val kind: NightKind?,
        val illumination: Double,
        val optionCount: Int,
    ) {
        val pick get() = decision?.option
    }

    private class LatitudeResult(val latitude: Double, val nights: List<NightResult>)

    private fun simulate(
        latitude: Double,
        pool: List<FeaturedCandidate>,
        showers: List<MeteorShower>,
    ): LatitudeResult {
        val picker =
            TonightPicker(LatLong(latitude, 0.0), pool, null, showers, KeplerianEphemeris)
        val nights =
            dates().map { date ->
                val night = picker.nightOn(date)
                val decision = if (night.options.isEmpty()) null else picker.decide(night)
                NightResult(
                    date,
                    decision,
                    night.window?.kind,
                    night.moonIllumination,
                    night.options.size,
                )
            }
        return LatitudeResult(latitude, nights)
    }

    private class Spread(val medianMs: Double, val minMs: Double, val maxMs: Double) {
        override fun toString() =
            "median ${fmt(medianMs)} ms, fastest ${fmt(minMs)} ms, slowest ${fmt(maxMs)} ms"
    }

    private class Timing(
        val uncached: Spread,
        val block: Spread,
        val cached: Spread,
        val runs: Int,
    )

    private fun spread(times: List<Double>) =
        times.sorted().let { Spread(it[it.size / 2], it.first(), it.last()) }

    private fun timed(action: () -> Unit): Double {
        val start = System.nanoTime()
        action()
        return (System.nanoTime() - start) / 1e6
    }

    /** One cold [pickTonight] call, as the view model will make it, at 51°N. */
    private fun timePickTonight(
        pool: List<FeaturedCandidate>,
        showers: List<MeteorShower>,
    ): Timing {
        val location = LatLong(51.0, 0.0)
        val nights =
            (0 until 40).map { i ->
                nightWindow(
                    kotlinx.datetime.Instant.parse("2027-01-05T22:00:00Z") +
                        kotlin.time.Duration.parse("${i * 9}d"),
                    location,
                )
            }
        // Warm the JIT first; the device's ART interpreter will be slower than these figures.
        repeat(2) {
            nights.forEach {
                val history = pickHistory(it, location, pool, null, showers)
                pickTonight(it, location, pool, null, showers, history = history)
                pickTonight(it, location, pool, null, showers)
            }
        }
        val uncached = nights.map { timed { pickTonight(it, location, pool, null, showers) } }
        val histories = nights.associateWith { pickHistory(it, location, pool, null, showers) }
        val block = nights.map { timed { pickHistory(it, location, pool, null, showers) } }
        val cached =
            nights.map {
                timed {
                    pickTonight(it, location, pool, null, showers, history = histories.getValue(it))
                }
            }
        return Timing(spread(uncached), spread(block), spread(cached), nights.size)
    }

    private fun dates(): List<LocalDate> {
        val first = LocalDate(2027, 1, 1)
        return (0 until first.daysUntil(LocalDate(2028, 1, 1))).map {
            first.plus(it, DateTimeUnit.DAY)
        }
    }

    private fun render(
        pool: List<FeaturedCandidate>,
        showers: List<MeteorShower>,
        timing: Timing,
        results: List<LatitudeResult>,
    ): String =
        buildString {
            appendLine("# Tonight's Pick: 2027 Simulation")
            appendLine()
            appendLine(
                "Generated by `./gradlew :core:events:jvmTest -PtonightPickSimulation` " +
                    "(`TonightPickSimulation.kt`). Do not edit by hand: rerun it.",
            )
            appendLine()
            appendLine(
                "Every night of 2027 at longitude 0, faintest-star limit unset, with the " +
                    "${pool.size}-object pool and ${showers.size} showers from `source-data/`, " +
                    "and the weights of [tonight-sheet-redesign.md](tonight-sheet-redesign.md) " +
                    "§6.4–6.5. Each night is decided as `pickTonight` decides it, replaying " +
                    "its own history (§6.8). A night belongs to the date of its evening.",
            )
            appendLine()
            appendLine(
                "**Status:** reviewed by the maintainer; this run has the decisions D151h–l " +
                    "(365-night blocks, longest-ago forced repeats, radiant bonus 0.4, shower " +
                    "peak exemption, monthly repeats until the pool grows).",
            )
            appendLine()
            appendLine("## Timing")
            appendLine()
            appendLine(
                "At 51°N on the JVM with a warmed-up JIT, over ${timing.runs} nights through " +
                    "2027. Expect several times these on a phone.",
            )
            appendLine()
            appendLine(
                "- One `pickTonight` call without a history, replaying from the block's warm-up " +
                    "up to tonight: ${timing.uncached}.",
            )
            appendLine(
                "- One `pickHistory` call, replaying a whole block and its warm-up, once per " +
                    "block: ${timing.block}.",
            )
            appendLine(
                "- One `pickTonight` call given that history, once per night: ${timing.cached}.",
            )
            appendLine()
            appendLine("## Summary")
            appendLine()
            appendLine(
                "| Latitude | Nights with no pick | Objects never picked | Constellation share | " +
                    "Relaxed: 30-night repeat / same kind / one constellation a week | " +
                    "Shortest / median repeat gap | Telescope picks | Shower radiant reasons | " +
                    "Replay disagreed with the night before | " +
                    "Block-boundary repeats (within 30 nights, rule not relaxed, not a peak) |",
            )
            appendLine("|---|---|---|---|---|---|---|---|---|---|")
            results.forEach { r ->
                val picks = r.nights.mapNotNull { it.pick }
                val never = pool.count { c -> picks.none { it.candidate.id == c.id } }
                val constellations = picks.count { it.candidate.kind == PickKind.CONSTELLATION }
                val gap = shortestGap(r)
                appendLine(
                    "| ${latitudeLabel(r.latitude)} | ${r.nights.count { it.pick == null }} | " +
                        "$never | ${percent(constellations, picks.size)} | " +
                        RotationRule.entries.joinToString(" / ") { rule ->
                            relaxedCount(r, rule).toString()
                        } +
                        " | ${gap?.let { "${it.first}" } ?: "none"} / " +
                        "${medianGap(r)?.toString() ?: "none"} nights | " +
                        "${r.nights.count { it.decision?.telescope == true }} | " +
                        "${r.nights.count { it.pick?.reason is PickReason.ShowerRadiant }} | " +
                        "${disagreements(r).size} | ${unforcedRepeats(r).size} |",
                )
            }
            appendLine()
            appendLine(
                "Moon phase classes, by the Moon's lit fraction at the middle of the night: new " +
                    "under 5%, crescent 5–35%, quarter 35–65%, gibbous 65–95%, full 95% and over.",
            )
            results.forEach { renderLatitude(it, pool, showers) }
        }

    private fun StringBuilder.renderLatitude(
        r: LatitudeResult,
        pool: List<FeaturedCandidate>,
        showers: List<MeteorShower>,
    ) {
        val picks = r.nights.mapNotNull { it.pick }
        appendLine()
        appendLine("## ${latitudeLabel(r.latitude)}")
        appendLine()
        appendLine(
            "${picks.size} picks in ${r.nights.size} nights, " +
                "${picks.map { it.candidate.id }.distinct().size} different objects.",
        )

        appendLine()
        appendLine("### By month")
        appendLine()
        appendLine(
            "| Month | No pick | " +
                "of which: no dark window / no full darkness / nothing qualified | " +
                "Picks | Constellations | Stars | Clusters | Galaxies and nebulae |",
        )
        appendLine("|---|---|---|---|---|---|---|---|")
        r.nights.groupBy { it.date.monthNumber }.forEach { (month, nights) ->
            val none = nights.filter { it.pick == null }
            val noWindow = none.count { it.kind == null }
            val noDark = none.count { it.kind == NightKind.NO_FULL_DARKNESS }
            val other = none.size - noWindow - noDark
            val monthPicks = nights.mapNotNull { it.pick }

            fun share(kind: PickKind) =
                percent(
                    monthPicks.count { it.candidate.kind == kind },
                    monthPicks.size,
                )
            appendLine(
                "| ${MONTHS[month - 1]} | ${none.size} | $noWindow / $noDark / $other | " +
                    "${monthPicks.size} | ${share(PickKind.CONSTELLATION)} | " +
                    "${share(PickKind.STAR)} | " +
                    "${share(PickKind.CLUSTER)} | ${share(PickKind.GALAXY_NEBULA)} |",
            )
        }

        appendLine()
        appendLine("### Rotation")
        appendLine()
        RotationRule.entries.forEach { rule ->
            val count = r.nights.count { rule in (it.decision?.relaxed ?: emptySet()) }
            appendLine("- ${RULE_NAMES.getValue(rule)}: relaxed on $count nights.")
        }
        val gap = shortestGap(r)
        appendLine(
            "- Shortest gap between two picks of the same object: " +
                (
                    gap?.let {
                            (days, id, date) ->
                        "$days nights ($id, again on $date)."
                    } ?: "no repeats."
                ),
        )
        val gaps = repeatGaps(r)
        if (gaps.isNotEmpty()) {
            val under30 = gaps.count { it.first < 30 }
            appendLine(
                "- Repeats: ${gaps.size}, of which $under30 within 30 nights. " +
                    "Median gap ${medianGap(r)} nights.",
            )
            val unforced = unforcedRepeats(r)
            val peak = peakRepeats(r)
            appendLine(
                "- Radiant constellations shown again within 30 nights on their shower's peak " +
                    "night (exempt, D151k): ${peak.size}" +
                    if (peak.isEmpty()) {
                        "."
                    } else {
                        " (${peak.joinToString(", ") { "${it.second} on ${it.third}" }})."
                    },
            )
            appendLine(
                "- Repeats within 30 nights that no rule allowed (not relaxed, not a shower " +
                    "peak: the replay had forgotten the earlier pick): ${unforced.size}" +
                    if (unforced.isEmpty()) {
                        "."
                    } else {
                        " (${unforced.joinToString(", ") { "${it.second} on ${it.third}" }})."
                    },
            )
        }

        val disagreed = disagreements(r)
        appendLine(
            "- Nights whose replay remembered a different pick for the night before than that " +
                "night showed: ${disagreed.size}" +
                if (disagreed.isEmpty()) "." else " (${disagreed.joinToString(", ")}).",
        )

        appendLine()
        appendLine("### Telescope picks")
        appendLine()
        val telescope = r.nights.filter { it.decision?.telescope == true }
        if (telescope.isEmpty()) {
            appendLine("None.")
        } else {
            telescope.groupBy { it.pick!!.candidate.name }.forEach { (name, nights) ->
                appendLine(
                    "- $name: ${nights.size} (${nights.joinToString(", ") { it.date.toString() }})",
                )
            }
        }

        appendLine()
        appendLine("### By Moon phase")
        appendLine()
        appendLine(
            "| Phase | Nights | Picks | Constellations | Stars | Clusters | Galaxies and nebulae |",
        )
        appendLine("|---|---|---|---|---|---|---|")
        r.nights.groupBy { phaseClass(it.illumination) }.toSortedMap().forEach { (phase, nights) ->
            val phasePicks = nights.mapNotNull { it.pick }

            fun count(kind: PickKind) = phasePicks.count { it.candidate.kind == kind }
            appendLine(
                "| ${PHASES[phase]} | ${nights.size} | ${phasePicks.size} | " +
                    "${count(PickKind.CONSTELLATION)} | ${count(PickKind.STAR)} | " +
                    "${count(PickKind.CLUSTER)} | ${count(PickKind.GALAXY_NEBULA)} |",
            )
        }

        appendLine()
        appendLine("### Reasons shown")
        appendLine()
        val reasons = picks.groupBy { reasonName(it.reason) }
        REASON_ORDER.forEach { name -> appendLine("- $name: ${reasons[name]?.size ?: 0}") }
        val missed =
            showers.mapNotNull { shower ->
                val night =
                    r.nights.firstOrNull {
                        MonthDay(it.date.monthNumber, it.date.dayOfMonth) == shower.peak
                    }
                        ?: return@mapNotNull null
                val reason = night.pick?.reason
                if (reason is PickReason.ShowerRadiant && reason.shower.id == shower.id) {
                    null
                } else {
                    val inPool =
                        shower.constellationIds.filter { id -> pool.any { it.id == id } }
                    "${shower.name} (${shower.peak.month}/${shower.peak.day}, " +
                        "ZHR ${shower.peakZhr}): " +
                        "picked ${night.pick?.candidate?.name ?: "nothing"}; " +
                        "radiant constellations " +
                        shower.constellationIds.joinToString(", ") { id ->
                            id.value.removePrefix("constellation/") +
                                if (id in inPool) "" else " (not in pool)"
                        }.ifEmpty { "none listed" }
                }
            }
        appendLine()
        appendLine("Shower peaks without the radiant reason (${missed.size} of ${showers.size}):")
        appendLine()
        missed.forEach { appendLine("- $it") }

        appendLine()
        appendLine("### Pick counts")
        appendLine()
        val counts = picks.groupingBy { it.candidate.id }.eachCount()
        appendLine("| Object | Kind | Equipment | Interest | Picks |")
        appendLine("|---|---|---|---|---|")
        pool.sortedWith(
            compareByDescending<FeaturedCandidate> {
                counts[it.id] ?: 0
            }.thenBy { it.id.value },
        )
            .filter { (counts[it.id] ?: 0) > 0 }
            .forEach { c ->
                appendLine(
                    "| ${c.name} | ${c.kind.name.lowercase()} | " +
                        "${c.equipment.name.lowercase()} | " +
                        "${c.interest} | ${counts.getValue(c.id)} |",
                )
            }
        val never = pool.filter { (counts[it.id] ?: 0) == 0 }
        appendLine()
        appendLine(
            "Never picked (${never.size}): " +
                never.joinToString(", ") {
                    it.name
                }.ifEmpty { "none" } + ".",
        )
    }

    /** (gap in nights, object id, date of the second pick), for every repeat. */
    private fun repeatGaps(r: LatitudeResult): List<Triple<Int, String, LocalDate>> {
        val last = HashMap<CelestialObjectId, LocalDate>()
        val gaps = mutableListOf<Triple<Int, String, LocalDate>>()
        r.nights.forEach { night ->
            val id = night.pick?.candidate?.id ?: return@forEach
            last[id]?.let { gaps += Triple(it.daysUntil(night.date), id.value, night.date) }
            last[id] = night.date
        }
        return gaps
    }

    private fun relaxedCount(
        r: LatitudeResult,
        rule: RotationRule,
    ) = r.nights.count { rule in (it.decision?.relaxed ?: emptySet()) }

    /** Nights whose replayed "previous night" is not what that night really showed. */
    private fun disagreements(r: LatitudeResult): List<LocalDate> =
        r.nights.zipWithNext().mapNotNull { (before, night) ->
            val decision = night.decision ?: return@mapNotNull null
            night.date.takeIf { decision.previous?.candidate?.id != before.pick?.candidate?.id }
        }

    /** Repeats within 30 nights that no rule allowed: neither relaxed nor a shower peak. */
    private fun unforcedRepeats(r: LatitudeResult): List<Triple<Int, String, LocalDate>> {
        val allowed =
            r.nights
                .filter {
                    RotationRule.RECENT_REPEAT in (it.decision?.relaxed ?: emptySet()) ||
                        it.pick?.showerPeak == true
                }.mapTo(HashSet()) { it.date }
        return repeatGaps(r).filter { it.first < 30 && it.third !in allowed }
    }

    /** Radiant constellations shown again within 30 nights on their peak night (D151k). */
    private fun peakRepeats(r: LatitudeResult): List<Triple<Int, String, LocalDate>> {
        val peaks = r.nights.filter { it.pick?.showerPeak == true }.mapTo(HashSet()) { it.date }
        return repeatGaps(r).filter { it.first < 30 && it.third in peaks }
    }

    private fun shortestGap(r: LatitudeResult) = repeatGaps(r).minByOrNull { it.first }

    private fun medianGap(r: LatitudeResult) =
        repeatGaps(r).map { it.first }.sorted().let { it.getOrNull(it.size / 2) }

    private fun loadPool(file: File): List<FeaturedCandidate> =
        file.readLines().filter { it.isNotBlank() }.map { line ->
            val f = line.split('\t')
            FeaturedCandidate(
                id = CelestialObjectId(f[0]),
                name = f[1],
                position = RaDec(f[2].toDouble(), f[3].toDouble()),
                kind = PickKind.valueOf(f[4]),
                magnitude = f[5].toDoubleOrNull(),
                equipment = Equipment.valueOf(f[6].uppercase()),
                interest = f[7].toDouble(),
                needsDarkSky = f[8].toBoolean(),
                imageRef = "",
                imageCredit = null,
                observingNote = null,
                description = null,
            )
        }

    private fun loadShowers(file: File): List<MeteorShower> =
        file.readLines().filter { it.isNotBlank() }.map { line ->
            val f = line.split('\t')
            MeteorShower(
                id = CelestialObjectId(f[0]),
                name = f[1],
                radiant = RaDec(f[2].toDouble(), f[3].toDouble()),
                activeFrom = MonthDay.parse(f[4]),
                peak = MonthDay.parse(f[5]),
                activeTo = MonthDay.parse(f[6]),
                peakZhr = f[7].toInt(),
                constellationIds =
                    f.getOrElse(
                        8,
                    ) { "" }.split(',').filter { it.isNotEmpty() }.map(::CelestialObjectId),
            )
        }

    private companion object {
        val LATITUDES = listOf(60.0, 51.0, 40.0, 20.0, 0.0, -20.0, -35.0, -45.0)
        val MONTHS =
            listOf(
                "Jan", "Feb", "Mar", "Apr", "May", "Jun",
                "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
            )
        val PHASES = listOf("New", "Crescent", "Quarter", "Gibbous", "Full")
        val RULE_NAMES =
            mapOf(
                RotationRule.RECENT_REPEAT to "Nothing picked in the previous 30 nights",
                RotationRule.SAME_KIND to "Not the previous night's kind",
                RotationRule.CONSTELLATION_WEEK to "At most one constellation in seven nights",
            )
        val REASON_ORDER =
            listOf(
                "Algol at minimum",
                "Shower radiant",
                "Close to the Moon",
                "At its best",
                "Bright Moon",
                "None",
            )

        fun reasonName(reason: PickReason?) =
            when (reason) {
                is PickReason.AlgolMinimum -> "Algol at minimum"
                is PickReason.ShowerRadiant -> "Shower radiant"
                PickReason.NearMoon -> "Close to the Moon"
                PickReason.AtItsBest -> "At its best"
                PickReason.BrightMoon -> "Bright Moon"
                null -> "None"
            }

        fun phaseClass(illumination: Double) =
            when {
                illumination < 0.05 -> 0
                illumination < 0.35 -> 1
                illumination < 0.65 -> 2
                illumination < 0.95 -> 3
                else -> 4
            }

        fun latitudeLabel(latitude: Double) =
            when {
                latitude > 0 -> "${latitude.toInt()}°N"
                latitude < 0 -> "${-latitude.toInt()}°S"
                else -> "0° (equator)"
            }

        fun percent(
            part: Int,
            whole: Int,
        ) = if (whole == 0) "–" else "${(100.0 * part / whole).roundToInt()}%"

        fun fmt(ms: Double) =
            String.format(
                Locale.US,
                when {
                    ms < 1 -> "%.2f"
                    ms < 10 -> "%.1f"
                    else -> "%.0f"
                },
                ms,
            )
    }
}
