/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.events

import com.google.android.stardroid.astronomy.Ephemeris
import com.google.android.stardroid.astronomy.KeplerianEphemeris
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.Equipment
import com.google.android.stardroid.catalog.FeaturedCandidate
import com.google.android.stardroid.catalog.MeteorShower
import com.google.android.stardroid.catalog.PickKind
import com.google.android.stardroid.math.LatLong
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/** Tonight's pick (tonight-sheet-redesign.md §6). */
data class TonightPick(
    val candidate: FeaturedCandidate,
    /** The longest run of the dark window with the object high enough (§6.3, rule 1). */
    val windowStart: Instant,
    val windowEnd: Instant,
    val bestAltitudeDeg: Double,
    /** The upper transit nearest the window's middle; it can fall outside the window. */
    val meridianTime: Instant,
    val reason: PickReason?,
)

/** Why tonight in particular (§6.5); worked out, never hand-written. */
sealed interface PickReason {
    /** [time] is the minimum inside the pick's window. */
    data class AlgolMinimum(val time: Instant) : PickReason

    /** A constellation holding [shower]'s radiant, on the shower's peak night. */
    data class ShowerRadiant(val shower: MeteorShower) : PickReason

    data object NearMoon : PickReason

    data object AtItsBest : PickReason

    /** Only when no other reason applies: explains a bright target over a faint one. */
    data object BrightMoon : PickReason
}

/** The score bonus (§6.5); internal so the sheet can't come to depend on scoring. */
internal val PickReason.bonus: Double
    get() =
        when (this) {
            is PickReason.AlgolMinimum -> 0.3
            is PickReason.ShowerRadiant -> 0.4
            PickReason.NearMoon -> 0.15
            PickReason.AtItsBest -> 0.1
            PickReason.BrightMoon -> 0.0
        }

/**
 * The replayed picks of one block of nights at one place (§6.4, §6.8). Every night in the block
 * replays the same history, so a caller can build this once per block with [pickHistory] and hand
 * it to [pickTonight] for each night of it. It is only valid for the inputs it was built with.
 */
class PickHistory internal constructor(
    private val location: LatLong,
    /** The first replayed night: [HISTORY_NIGHTS] before the block starts. */
    private val first: LocalDate,
    /** The block's last night. */
    private val last: LocalDate,
    internal val picks: List<PickOption?>,
) {
    /** Whether [night] at [location] falls in this block, so this history can serve it. */
    fun covers(
        night: NightWindow,
        location: LatLong,
    ): Boolean {
        if (location != this.location) return false
        val date = nightDateAt(night, location)
        return date >= first.plus(HISTORY_NIGHTS, DateTimeUnit.DAY) && date <= last
    }

    /** The picks of the nights before [date], oldest first. */
    internal fun before(date: LocalDate): List<PickOption?> =
        picks.subList(0, first.daysUntil(date))
}

/**
 * One object for tonight that can really be found from [location] (§6.3–6.4), or null when none
 * qualifies. Pure and stateless: the rotation rules' history is rebuilt by picking each night in
 * turn from a fixed start (§6.8), so the answer depends only on the night and the place. Without
 * a [history] that costs tens of milliseconds, so call it off the main thread.
 *
 * [faintestLimit] is the user's faintest-star magnitude, null when unset.
 *
 * @param history from [pickHistory] with the same arguments, it skips the replay. One that doesn't
 *   [PickHistory.covers] tonight is ignored and the replay is redone silently, so key the cache by
 *   block and by every other argument.
 */
fun pickTonight(
    night: NightWindow,
    location: LatLong,
    candidates: List<FeaturedCandidate>,
    faintestLimit: Double?,
    showers: List<MeteorShower>,
    ephemeris: Ephemeris = KeplerianEphemeris,
    history: PickHistory? = null,
): TonightPick? =
    TonightPicker(location, candidates, faintestLimit, showers, ephemeris)
        .pick(night, history?.takeIf { it.covers(night, location) })

/** The replayed history of [night]'s whole block, for [pickTonight] to reuse (§6.8). */
fun pickHistory(
    night: NightWindow,
    location: LatLong,
    candidates: List<FeaturedCandidate>,
    faintestLimit: Double?,
    showers: List<MeteorShower>,
    ephemeris: Ephemeris = KeplerianEphemeris,
): PickHistory =
    TonightPicker(location, candidates, faintestLimit, showers, ephemeris)
        .replayBlock(nightDateAt(night, location))

internal const val HISTORY_NIGHTS = 90
private const val REPLAY_BLOCK_NIGHTS = 365
private const val REPEAT_NIGHTS = 30
private const val CONSTELLATION_NIGHTS = 6

/** The rotation rules of §6.4, in the order they are applied and relaxed. */
internal enum class RotationRule { RECENT_REPEAT, SAME_KIND, CONSTELLATION_WEEK }

/** A candidate that qualifies on a night, with everything its score and the card need. */
internal class PickOption(
    val candidate: FeaturedCandidate,
    val windowStart: Instant,
    val windowEnd: Instant,
    val bestAltitudeDeg: Double,
    val meridianTime: Instant,
    val reason: PickReason?,
    val score: Double,
    /** A radiant constellation on its shower's peak night: exempt from rotation (D151k). */
    val showerPeak: Boolean = false,
) {
    fun toPick() =
        TonightPick(candidate, windowStart, windowEnd, bestAltitudeDeg, meridianTime, reason)
}

/** The night of [date] (its evening's local mean date) and who qualifies on it. */
internal class PickNight(
    val date: LocalDate,
    val window: NightWindow?,
    val moonIllumination: Double,
    val options: List<PickOption>,
)

internal class PickDecision(
    val night: PickNight,
    val option: PickOption?,
    val relaxed: Set<RotationRule>,
    /** Only telescope objects qualified (D151b). */
    val telescope: Boolean,
    /** What the replay picked the night before; the simulation checks it against that night. */
    val previous: PickOption? = null,
)

/**
 * The picker for one place. Each [pickTonight] call builds its own, so nothing outlives the call;
 * the simulation keeps one to reuse each night's evaluation across a year of history chains.
 */
internal class TonightPicker(
    private val location: LatLong,
    candidates: List<FeaturedCandidate>,
    faintestLimit: Double?,
    showers: List<MeteorShower>,
    private val ephemeris: Ephemeris,
) {
    private val evaluator =
        PickEvaluator(location, candidates, faintestLimit, showers, ephemeris)
    private val nights = HashMap<LocalDate, PickNight>()

    fun pick(
        night: NightWindow,
        history: PickHistory? = null,
    ): TonightPick? {
        val tonight = evaluator.evaluate(nightDate(night), night)
        // Rotation only chooses between options, so one or none needs no history.
        return when (tonight.options.size) {
            0 -> null
            1 -> tonight.options.single().toPick()
            else -> decide(tonight, history).option?.toPick()
        }
    }

    /** The history night on [date], cached: the simulation asks for each one many times. */
    fun nightOn(date: LocalDate): PickNight =
        nights.getOrPut(date) { evaluator.evaluate(date, windowOn(date)) }

    /**
     * Tonight's choice after replaying the nights before it from its block's fixed start, so every
     * night of a block remembers the same picks (§6.8).
     */
    fun decide(
        tonight: PickNight,
        history: PickHistory? = null,
    ): PickDecision {
        val before = history?.before(tonight.date) ?: replay(blockFirst(tonight.date), tonight.date)
        return choose(tonight, before).let {
            PickDecision(it.night, it.option, it.relaxed, it.telescope, before.lastOrNull())
        }
    }

    /** Every night of [date]'s block replayed, from [HISTORY_NIGHTS] before it to its last night. */
    fun replayBlock(date: LocalDate): PickHistory {
        val first = blockFirst(date)
        val last = first.plus(HISTORY_NIGHTS + REPLAY_BLOCK_NIGHTS - 1, DateTimeUnit.DAY)
        return PickHistory(location, first, last, replay(first, last.plus(1, DateTimeUnit.DAY)))
    }

    /** The picks of the nights from [first] up to, not including, [until]. */
    private fun replay(
        first: LocalDate,
        until: LocalDate,
    ): List<PickOption?> {
        val picks = ArrayList<PickOption?>(HISTORY_NIGHTS + REPLAY_BLOCK_NIGHTS)
        var date = first
        while (date < until) {
            picks += choose(nightOn(date), picks).option
            date = date.plus(1, DateTimeUnit.DAY)
        }
        return picks
    }

    fun nightDate(night: NightWindow): LocalDate = nightDateAt(night, location)

    /** The night that holds the local mean midnight after [date], or null if there is none. */
    fun windowOn(date: LocalDate): NightWindow? {
        val midnight =
            date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(TimeZone.UTC) -
                localMeanTimeOffset(location)
        val window = nightWindow(midnight, location, ephemeris)
        val holdsMidnight = midnight >= window.start && midnight <= window.end
        return window.takeIf { it.kind != NightKind.MIDNIGHT_SUN && holdsMidnight }
    }
}

/** The first replayed night for [date]'s block: [HISTORY_NIGHTS] before the block starts. */
private fun blockFirst(date: LocalDate): LocalDate {
    val day = date.toEpochDays()
    return LocalDate.fromEpochDays(day - day.mod(REPLAY_BLOCK_NIGHTS) - HISTORY_NIGHTS)
}

/**
 * The date a night belongs to: its evening's, in local mean time. Six hours before the start
 * keeps a sunset just past local midnight, and a polar night's noon start, on that date.
 */
internal fun nightDateAt(
    night: NightWindow,
    location: LatLong,
): LocalDate =
    (night.start - 6.hours + localMeanTimeOffset(location)).toLocalDateTime(TimeZone.UTC).date

private fun localMeanTimeOffset(location: LatLong) =
    (location.longitudeDeg * SECONDS_PER_DEGREE).seconds

/**
 * Applies the equipment rule and the rotation rules (§6.4) to one night, given the picks of the
 * nights before it, oldest first, the previous night last.
 */
internal fun choose(
    night: PickNight,
    history: List<PickOption?>,
): PickDecision {
    val everyday = night.options.filter { it.candidate.equipment != Equipment.TELESCOPE }
    val eligible = everyday.ifEmpty { night.options }
    val telescope = everyday.isEmpty() && eligible.isNotEmpty()
    if (eligible.isEmpty()) return PickDecision(night, null, emptySet(), telescope = false)

    val recent = history.takeLast(REPEAT_NIGHTS).mapNotNullTo(HashSet()) { it?.candidate?.id }
    val previousKind = history.lastOrNull()?.candidate?.kind
    val constellationLately =
        history.takeLast(CONSTELLATION_NIGHTS).any { it?.candidate?.kind == PickKind.CONSTELLATION }

    var pool = eligible
    val relaxed = mutableSetOf<RotationRule>()

    fun apply(
        rule: RotationRule,
        keep: (PickOption) -> Boolean,
    ) {
        val kept = pool.filter { it.showerPeak || keep(it) }
        if (kept.isEmpty()) relaxed += rule else pool = kept
    }
    apply(RotationRule.RECENT_REPEAT) { it.candidate.id !in recent }
    apply(RotationRule.SAME_KIND) { it.candidate.kind != previousKind }
    apply(RotationRule.CONSTELLATION_WEEK) {
        !constellationLately || it.candidate.kind != PickKind.CONSTELLATION
    }

    val day = night.date.toString()
    val byScore =
        compareByDescending<PickOption> { it.score }
            .thenBy { tieBreakHash("$day|${it.candidate.id.value}") }
    // A forced repeat brings back whatever has rested longest (D151i).
    val order =
        if (RotationRule.RECENT_REPEAT in relaxed) {
            val lastPicked = HashMap<CelestialObjectId, Int>()
            history.takeLast(REPEAT_NIGHTS).forEachIndexed { i, pick ->
                pick?.let { lastPicked[it.candidate.id] = i }
            }
            // Relaxing the 30-night rule means every candidate left was picked in those nights,
            // so the lookup always hits; the fallback only satisfies the type.
            compareBy<PickOption> { lastPicked[it.candidate.id] ?: -1 }.then(byScore)
        } else {
            byScore
        }
    return PickDecision(night, pool.minWith(order), relaxed, telescope)
}

/**
 * 64-bit FNV-1a over the UTF-8 bytes: the same on every platform, unlike `String.hashCode`'s
 * contract, so Android and iOS break a tie the same way.
 */
internal fun tieBreakHash(text: String): ULong {
    var hash = FNV_OFFSET_BASIS
    for (byte in text.encodeToByteArray()) {
        hash = (hash xor byte.toUByte().toULong()) * FNV_PRIME
    }
    return hash
}

private const val FNV_OFFSET_BASIS = 0xcbf29ce484222325uL
private const val FNV_PRIME = 0x100000001b3uL

// Longitude to local mean time: 360° a day.
private const val SECONDS_PER_DEGREE = 240.0
