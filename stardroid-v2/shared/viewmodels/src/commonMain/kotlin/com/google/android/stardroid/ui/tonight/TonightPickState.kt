/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import com.google.android.stardroid.astronomy.azimuthDeg
import com.google.android.stardroid.catalog.CatalogRepository
import com.google.android.stardroid.catalog.Equipment
import com.google.android.stardroid.catalog.FeaturedCandidate
import com.google.android.stardroid.catalog.LocaleSpec
import com.google.android.stardroid.catalog.MeteorShower
import com.google.android.stardroid.events.NightWindow
import com.google.android.stardroid.events.PickHistory
import com.google.android.stardroid.events.PickReason
import com.google.android.stardroid.events.TonightPick
import com.google.android.stardroid.events.pickHistory
import com.google.android.stardroid.events.pickTonight
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.settings.Settings
import com.google.android.stardroid.surfaces.NotificationText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Instant

/** The "Tonight's pick" section (D151 §6.6); null in [TonightState] when nothing qualifies. */
sealed interface PickState {
    /** No saved location: the sheet asks for one instead. */
    data object NoLocation : PickState

    /** Still being worked out: the sheet keeps the card's space so nothing jumps (D151m). */
    data object Loading : PickState

    data class Card(
        val objectId: String,
        val name: String,
        val imageRef: String,
        val credit: String?,
        val equipment: Equipment,
        /** The compass point it is in: now while its window is under way, else at the start. */
        val direction: String,
        val from: String,
        val best: String,
        /** Its window is under way, so the sheet says "now" rather than "from". */
        val upNow: Boolean,
        /** The observing note, or the card's description when there is none. */
        val note: String?,
        val reason: PickChip?,
    ) : PickState
}

/** The reason chip's wording inputs (§6.5); the sheet holds the strings. */
sealed interface PickChip {
    data class AlgolMinimum(
        val time: String,
    ) : PickChip

    data class ShowerRadiant(
        val shower: String,
    ) : PickChip

    data object NearMoon : PickChip

    data object AtItsBest : PickChip

    data object BrightMoon : PickChip
}

fun pickCard(
    pick: TonightPick,
    now: Instant,
    location: LatLong,
    text: NotificationText,
    formatTime: (Instant) -> String,
): PickState.Card {
    val c = pick.candidate
    val window = pick.window
    val upNow = now in window
    val best =
        pick.meridianTime.takeIf { it in window }
            ?: (window.start + (window.end - window.start) / 2)
    return PickState.Card(
        objectId = c.id.value,
        name = c.name,
        imageRef = c.imageRef,
        credit = c.imageCredit,
        equipment = c.equipment,
        direction =
            text.compassPoint(azimuthDeg(c.position, if (upNow) now else window.start, location)),
        from = formatTime(window.start),
        best = formatTime(best),
        upNow = upNow,
        note = c.observingNote ?: c.description,
        reason =
            when (val reason = pick.reason) {
                is PickReason.AlgolMinimum -> PickChip.AlgolMinimum(formatTime(reason.time))
                is PickReason.ShowerRadiant -> PickChip.ShowerRadiant(reason.shower.name)
                PickReason.NearMoon -> PickChip.NearMoon
                PickReason.AtItsBest -> PickChip.AtItsBest
                PickReason.BrightMoon -> PickChip.BrightMoon
                null -> null
            },
    )
}

/** Everything besides the night that a pick and its history depend on. */
data class PickInputs(
    val location: LatLong,
    val candidates: List<FeaturedCandidate>,
    val faintestLimit: Double?,
    val showers: List<MeteorShower>,
)

/**
 * The pick's inputs at [where]. The sheet and the warm-up both read them here, so they agree on
 * the cache's key: if they drifted, the warm-up would replay for nothing (D151m).
 */
suspend fun pickInputs(
    where: LatLong,
    catalog: CatalogRepository,
    settings: Settings,
    locale: LocaleSpec,
): PickInputs =
    PickInputs(
        where,
        catalog.featuredCandidates(locale),
        settings.faintestStarMagnitude.first(),
        catalog.meteorShowers(locale).first(),
    )

/**
 * Tonight's pick, remembered so a block's history is replayed once rather than on every open
 * (§6.4, §6.8). A history is reused only for the [PickInputs] it was built with and while it
 * [PickHistory.covers] the night; the last night's pick is kept as well. One per app, shared by
 * the sheet and [TonightPickWarmUp] (D151m).
 */
class TonightPickCache(
    private val replay: (NightWindow, PickInputs) -> PickHistory = { night, it ->
        pickHistory(night, it.location, it.candidates, it.faintestLimit, it.showers)
    },
    private val choose: (NightWindow, PickInputs, PickHistory) -> TonightPick? = { night, it, h ->
        pickTonight(night, it.location, it.candidates, it.faintestLimit, it.showers, history = h)
    },
) {
    private class Replayed(
        val inputs: PickInputs,
        val history: PickHistory,
    )

    private class Picked(
        val night: NightWindow,
        val inputs: PickInputs,
        val pick: TonightPick?,
    )

    // A reopened sheet's build (or the sheet and the warm-up) can overlap another still
    // computing. The replay doesn't check for cancellation, so even a cancelled caller fills the
    // cache before it returns, and the one waiting on the lock then finds it there.
    private val lock = Mutex()
    private var replayed: Replayed? = null
    private var picked: Picked? = null

    /** Blocking work: call it off the main thread. */
    suspend fun pick(
        night: NightWindow,
        inputs: PickInputs,
    ): TonightPick? =
        lock.withLock {
            // No pool, no pick: skip a whole block's replay.
            if (inputs.candidates.isEmpty()) return null
            picked?.takeIf { it.night == night && it.inputs == inputs }?.let { return it.pick }
            val history =
                replayed
                    ?.takeIf { it.inputs == inputs && it.history.covers(night, inputs.location) }
                    ?.history
                    ?: replay(night, inputs).also { replayed = Replayed(inputs, it) }
            choose(night, inputs, history).also { picked = Picked(night, inputs, it) }
        }
}
