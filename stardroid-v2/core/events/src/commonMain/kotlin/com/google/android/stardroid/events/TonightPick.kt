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
    val bonus: Double

    /** [time] is the minimum inside the pick's window. */
    data class AlgolMinimum(val time: Instant) : PickReason {
        override val bonus get() = 0.3
    }

    /** A constellation holding [shower]'s radiant, on the shower's peak night. */
    data class ShowerRadiant(val shower: MeteorShower) : PickReason {
        override val bonus get() = 0.2
    }

    data object NearMoon : PickReason {
        override val bonus get() = 0.15
    }

    data object AtItsBest : PickReason {
        override val bonus get() = 0.1
    }

    /** Only when no other reason applies: explains a bright target over a faint one. */
    data object BrightMoon : PickReason {
        override val bonus get() = 0.0
    }
}

/**
 * One object for tonight that can really be found from [location] (§6.3–6.4), or null when none
 * qualifies. Pure and stateless: the rotation rules' history is rebuilt by picking each night in
 * turn from a fixed start (see [TonightPicker.decide]), so the answer depends only on the night
 * and the place. That makes it slow enough (tens of milliseconds) to call off the main thread.
 *
 * [faintestLimit] is the user's faintest-star magnitude, null when unset.
 */
fun pickTonight(
    night: NightWindow,
    location: LatLong,
    candidates: List<FeaturedCandidate>,
    faintestLimit: Double?,
    showers: List<MeteorShower>,
    ephemeris: Ephemeris = KeplerianEphemeris,
): TonightPick? = TonightPicker(location, candidates, faintestLimit, showers, ephemeris).pick(night)

internal const val HISTORY_NIGHTS = 90
private const val REPLAY_BLOCK_NIGHTS = 90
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
    ephemeris: Ephemeris,
) {
    private val evaluator =
        PickEvaluator(location, candidates, faintestLimit, showers, ephemeris)
    private val ephemeris = ephemeris
    private val nights = HashMap<LocalDate, PickNight>()

    fun pick(night: NightWindow): TonightPick? {
        val tonight = evaluator.evaluate(nightDate(night), night)
        // Rotation only chooses between options, so one or none needs no history.
        return when (tonight.options.size) {
            0 -> null
            1 -> tonight.options.single().toPick()
            else -> decide(tonight).option?.toPick()
        }
    }

    /** The history night on [date], cached: the simulation asks for each one many times. */
    fun nightOn(date: LocalDate): PickNight =
        nights.getOrPut(date) { evaluator.evaluate(date, windowOn(date)) }

    /**
     * Tonight's choice after replaying the nights before it. The replay starts [HISTORY_NIGHTS]
     * before the start of tonight's [REPLAY_BLOCK_NIGHTS]-night block, not before tonight: a replay
     * sliding with tonight starts from an empty history on a different night each time, so what it
     * thinks was picked yesterday is often not what yesterday showed, and the rotation rules stop
     * holding (the 2027 simulation saw repeats a median 3 to 8 nights apart). With a fixed start,
     * every night in a block replays the same nights the same way; only a block's first night can
     * disagree with the one before.
     */
    fun decide(tonight: PickNight): PickDecision {
        val day = tonight.date.toEpochDays()
        val blockStart = day - day.mod(REPLAY_BLOCK_NIGHTS)
        val first = LocalDate.fromEpochDays(blockStart - HISTORY_NIGHTS)
        val history = ArrayList<PickOption?>(HISTORY_NIGHTS + REPLAY_BLOCK_NIGHTS)
        var date = first
        while (date < tonight.date) {
            history += choose(nightOn(date), history).option
            date = date.plus(1, DateTimeUnit.DAY)
        }
        return choose(tonight, history).let {
            PickDecision(it.night, it.option, it.relaxed, it.telescope, history.lastOrNull())
        }
    }

    /**
     * The date a night belongs to: its evening's, in local mean time. Six hours before the start
     * keeps a sunset just past local midnight, and a polar night's noon start, on that date.
     */
    fun nightDate(night: NightWindow): LocalDate =
        (night.start - 6.hours + localMeanTimeOffset()).toLocalDateTime(TimeZone.UTC).date

    /** The night that holds the local mean midnight after [date], or null if there is none. */
    private fun windowOn(date: LocalDate): NightWindow? {
        val midnight =
            date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(TimeZone.UTC) - localMeanTimeOffset()
        val window = nightWindow(midnight, location, ephemeris)
        val holdsMidnight = midnight >= window.start && midnight <= window.end
        return window.takeIf { it.kind != NightKind.MIDNIGHT_SUN && holdsMidnight }
    }

    private fun localMeanTimeOffset() = (location.longitudeDeg * SECONDS_PER_DEGREE).seconds
}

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
        val kept = pool.filter(keep)
        if (kept.isEmpty()) relaxed += rule else pool = kept
    }
    apply(RotationRule.RECENT_REPEAT) { it.candidate.id !in recent }
    apply(RotationRule.SAME_KIND) { it.candidate.kind != previousKind }
    apply(RotationRule.CONSTELLATION_WEEK) {
        !constellationLately || it.candidate.kind != PickKind.CONSTELLATION
    }

    val day = night.date.toString()
    val best =
        pool.minWith(
            compareByDescending<PickOption> { it.score }
                .thenBy { tieBreakHash("$day|${it.candidate.id.value}") },
        )
    return PickDecision(night, best, relaxed, telescope)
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
