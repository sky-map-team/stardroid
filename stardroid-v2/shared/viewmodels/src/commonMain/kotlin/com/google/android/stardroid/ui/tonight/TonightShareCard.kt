/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import com.google.android.stardroid.astronomy.LunarPhase
import com.google.android.stardroid.astronomy.illuminationPercent
import com.google.android.stardroid.astronomy.moonWidgetModel
import com.google.android.stardroid.events.DARK_MOON_FRACTION
import com.google.android.stardroid.events.SkyEvent
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.surfaces.NotificationText
import com.google.android.stardroid.surfaces.targetObjectId
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** The Moon as the share card draws it (share-object-card.md section 9a). */
data class TonightMoon(
    val phase: LunarPhase,
    val illuminationPercent: Int,
    val waxing: Boolean,
    /** Drawn mirrored: a southern-hemisphere observer sees the lit limb on the other side. */
    val mirrored: Boolean,
)

enum class ShareTileKind { PLANET, SHOWER, SATELLITE, ECLIPSE }

/** One tile after the Moon: a short [name] and its [time]; for a shower, a date or note instead. */
data class ShareTile(
    val kind: ShareTileKind,
    val name: String,
    val time: String,
    val objectId: String,
    /** A bundled photo; null for a glyph (showers, eclipses, satellites). */
    val imageRef: String?,
)

/**
 * Everything the Tonight share card draws that the rest of [TonightState] doesn't already hold.
 * [tiles] follow the Moon tile, at most [SHARE_EXTRA_TILES] of them. [next] is set only when the
 * card has room for it.
 */
data class TonightShareCard(
    val date: String,
    val moon: TonightMoon,
    val tiles: List<ShareTile>,
    val next: ComingUpRow?,
)

/** Highlights to fetch: room for [SHARE_EXTRA_TILES] after the Moon's events drop out, usually. */
internal const val SHARE_HIGHLIGHT_FETCH = 4

/** Public: the card composable in `:shared:ui` lays out this many tiles after the Moon. */
const val SHARE_EXTRA_TILES = 3

/** Passes below this quality are too ordinary to put on a poster. */
internal const val SHARE_MIN_PASS_QUALITY = 0.55

private const val MIN_TILES_BEFORE_NEXT = 2

/** The share card for [at]; null without a [location], as it is never made for an unknown place. */
@Suppress("LongParameterList")
fun tonightShareCard(
    at: Instant,
    location: LatLong?,
    highlights: List<SkyEvent>,
    date: String,
    comingUp: List<ComingUpRow>,
    dull: Boolean,
    text: NotificationText,
    formatTime: (Instant) -> String,
    formatDate: (LocalDate) -> String,
    zone: TimeZone,
    imageFor: (String) -> String? = { null },
): TonightShareCard? {
    if (location == null) return null
    // Not NightTimeline.moonIllumination, which is null on a night with no timeline.
    val model = moonWidgetModel(at, location)
    val eventPhase = highlights.filterIsInstance<SkyEvent.MoonPhaseTonight>().firstOrNull()?.phase
    val moon =
        TonightMoon(
            phase = eventPhase ?: model.phase,
            illuminationPercent = model.illuminationPercent,
            waxing = model.waxing,
            mirrored = model.mirrored,
        )
    val tiles =
        highlights
            .mapNotNull { shareTile(it, text, formatTime, formatDate, zone, imageFor) }
            .take(SHARE_EXTRA_TILES)
    val tileCount = tiles.size + 1 // the Moon's is always first
    val roomForNext = dull || tileCount < MIN_TILES_BEFORE_NEXT
    return TonightShareCard(date, moon, tiles, comingUp.firstOrNull().takeIf { roomForNext })
}

private fun shareTile(
    event: SkyEvent,
    text: NotificationText,
    formatTime: (Instant) -> String,
    formatDate: (LocalDate) -> String,
    zone: TimeZone,
    imageFor: (String) -> String?,
): ShareTile? {
    val id = event.targetObjectId
    return when (event) {
        // The Moon tile carries both; they add nothing of their own.
        is SkyEvent.MoonPhaseTonight,
        is SkyEvent.BrightMoon,
        -> null
        is SkyEvent.WellPlacedPlanet ->
            ShareTile(
                ShareTileKind.PLANET,
                text.laneName(event).orEmpty(),
                formatTime(event.from),
                id,
                imageFor(id),
            )
        is SkyEvent.ShowerPeak ->
            ShareTile(
                ShareTileKind.SHOWER,
                event.shower.name,
                if (event.moonIllumination < DARK_MOON_FRACTION) {
                    text.highlight(event).trailing
                } else {
                    formatDate(event.peakTime.toLocalDateTime(zone).date)
                },
                id,
                null,
            )
        is SkyEvent.SatellitePassTonight ->
            if (event.quality < SHARE_MIN_PASS_QUALITY) {
                null
            } else {
                ShareTile(
                    ShareTileKind.SATELLITE,
                    text.laneName(event).orEmpty(),
                    formatTime(event.pass.start),
                    id,
                    null,
                )
            }
        is SkyEvent.LunarEclipseUpcoming ->
            eclipseTile(
                text.eclipseType(event.circumstances),
                event.circumstances.greatestEclipse,
                id,
                formatTime,
            )
        is SkyEvent.SolarEclipseUpcoming ->
            eclipseTile(
                text.solarEclipseType(event.circumstances),
                event.circumstances.greatestEclipse,
                id,
                formatTime,
            )
    }
}

private fun eclipseTile(
    name: String,
    greatest: Instant,
    id: String,
    formatTime: (Instant) -> String,
) = ShareTile(ShareTileKind.ECLIPSE, name, formatTime(greatest), id, null)
