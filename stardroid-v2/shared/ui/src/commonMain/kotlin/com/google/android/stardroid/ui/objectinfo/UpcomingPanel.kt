/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.objectinfo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.astronomy.LunarEclipseCircumstances
import com.google.android.stardroid.astronomy.LunarEclipseType
import com.google.android.stardroid.astronomy.SatellitePass
import com.google.android.stardroid.astronomy.SolarEclipseCircumstances
import com.google.android.stardroid.astronomy.SolarEclipseType
import com.google.android.stardroid.astronomy.isCentral
import com.google.android.stardroid.events.DARK_MOON_FRACTION
import com.google.android.stardroid.events.SkyEvent
import com.google.android.stardroid.ui.common.formatForLocale
import com.google.android.stardroid.ui.common.formattedStringResource
import com.google.android.stardroid.ui.common.rememberBadgeDateFormatter
import com.google.android.stardroid.ui.common.rememberTimeFormatter
import com.google.android.stardroid.ui.common.rememberWeekdayFormatter
import com.google.android.stardroid.ui.common.rememberWeekdayTimeFormatter
import com.google.android.stardroid.ui.map.HudFormats
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.hud_cardinal_directions
import com.google.android.stardroid.ui.resources.object_info_deepest_at
import com.google.android.stardroid.ui.resources.object_info_eclipse_totality
import com.google.android.stardroid.ui.resources.object_info_in_days
import com.google.android.stardroid.ui.resources.object_info_peaks_at
import com.google.android.stardroid.ui.resources.object_info_solar_eclipse_annularity
import com.google.android.stardroid.ui.resources.object_info_solar_eclipse_covered
import com.google.android.stardroid.ui.resources.object_info_solar_eclipse_safety
import com.google.android.stardroid.ui.resources.object_info_today
import com.google.android.stardroid.ui.resources.object_info_tomorrow
import com.google.android.stardroid.ui.resources.object_info_upcoming
import com.google.android.stardroid.ui.resources.satellite_no_pass
import com.google.android.stardroid.ui.resources.satellite_pass_shadow
import com.google.android.stardroid.ui.resources.satellite_pass_summary
import com.google.android.stardroid.ui.resources.satellite_pass_unknown
import com.google.android.stardroid.ui.resources.tonight_dark_skies
import com.google.android.stardroid.ui.resources.tonight_lunar_eclipse_partial
import com.google.android.stardroid.ui.resources.tonight_lunar_eclipse_penumbral
import com.google.android.stardroid.ui.resources.tonight_lunar_eclipse_total
import com.google.android.stardroid.ui.resources.tonight_solar_eclipse_annular
import com.google.android.stardroid.ui.resources.tonight_solar_eclipse_edge_annular
import com.google.android.stardroid.ui.resources.tonight_solar_eclipse_edge_total
import com.google.android.stardroid.ui.resources.tonight_solar_eclipse_partial
import com.google.android.stardroid.ui.resources.tonight_solar_eclipse_total
import com.google.android.stardroid.ui.resources.tonight_trailing_direction
import com.google.android.stardroid.ui.resources.tonight_trailing_moon
import com.google.android.stardroid.ui.resources.upcoming_shower_peak_title
import com.google.android.stardroid.ui.resources.upcoming_well_placed
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private const val PERCENT = 100
private val BADGE_WIDTH = 44.dp

/**
 * The card's "when to look" section (D141) as a bordered panel of calendar-badge rows (V9).
 * [time] is the map's time, which the rows count days from.
 */
@Composable
internal fun UpcomingSection(
    upcoming: Upcoming,
    time: Instant,
) {
    val events = (upcoming as? Upcoming.Events)?.events.orEmpty()
    val dated = datedEvents(events, time)
    // No empty panel when every event is one the card has no row for.
    if (upcoming is Upcoming.Events && dated.isEmpty()) return
    UpcomingPanel {
        when (upcoming) {
            is Upcoming.Events -> EventRows(dated, time)
            // Nothing coming is normal (passes come in seasons); stale data is not the same thing.
            is Upcoming.NothingComing ->
                when (upcoming.kind) {
                    UpcomingKind.SATELLITE_PASSES ->
                        UpcomingNote(stringResource(Res.string.satellite_no_pass))
                }
            Upcoming.DataTooOld -> UpcomingNote(stringResource(Res.string.satellite_pass_unknown))
        }
    }
}

/**
 * When an event's row goes on the calendar, or null for an event with no badge row. A planet
 * well placed tonight is dated today, whatever the hour it rises high enough.
 */
internal fun badgeTime(
    event: SkyEvent,
    now: Instant,
): Instant? =
    when (event) {
        is SkyEvent.MoonPhaseTonight -> event.time
        is SkyEvent.LunarEclipseUpcoming ->
            event.circumstances.greatestEclipse.takeIf {
                event.circumstances.type != LunarEclipseType.NONE
            }
        is SkyEvent.SolarEclipseUpcoming -> event.circumstances.greatestEclipse
        is SkyEvent.ShowerPeak -> event.peakTime
        is SkyEvent.WellPlacedPlanet -> now
        is SkyEvent.SatellitePassTonight -> event.pass.start
        else -> null
    }

/** The badge rows in date order, which [showBadge] relies on. */
internal fun datedEvents(
    events: List<SkyEvent>,
    now: Instant,
): List<Pair<SkyEvent, Instant>> =
    events
        .mapNotNull { event -> badgeTime(event, now)?.let { event to it } }
        .sortedBy { (_, at) -> at }

@Composable
private fun UpcomingPanel(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .padding(top = 20.dp)
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 6.dp),
    ) {
        SectionHeading(
            stringResource(Res.string.object_info_upcoming),
            Modifier.padding(bottom = 2.dp),
        )
        content()
    }
}

@Composable
private fun EventRows(
    dated: List<Pair<SkyEvent, Instant>>,
    now: Instant,
) {
    val zone = remember { TimeZone.currentSystemDefault() }
    val today = now.toLocalDateTime(zone).date
    val dates = dated.map { (_, at) -> at.toLocalDateTime(zone).date }
    dated.forEachIndexed { index, (event, at) ->
        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        val day = relativeDay(today, dates[index])
        val badge = if (showBadge(index, dates)) Badge(at, day == RelativeDay.Today) else null
        when (event) {
            is SkyEvent.MoonPhaseTonight -> MoonPhaseRow(event, badge, day)
            is SkyEvent.LunarEclipseUpcoming -> LunarEclipseRow(event.circumstances, badge, day)
            is SkyEvent.SolarEclipseUpcoming -> SolarEclipseRow(event.circumstances, badge, day)
            is SkyEvent.ShowerPeak -> ShowerPeakRow(event, badge, day)
            is SkyEvent.WellPlacedPlanet -> WellPlacedPlanetRow(event, badge)
            is SkyEvent.SatellitePassTonight -> SatellitePassRow(event.pass, badge)
            else -> Unit
        }
    }
}

/** A row's date badge; a row without one (same day as the row above) leaves its space blank. */
private data class Badge(
    val at: Instant,
    val today: Boolean,
)

/** A grey line under a row's title; [color] overrides the grey (the eclipse safety line). */
private data class RowLine(
    val text: String,
    val color: Color = Color.Unspecified,
)

@Composable
private fun MoonPhaseRow(
    event: SkyEvent.MoonPhaseTonight,
    badge: Badge?,
    day: RelativeDay,
) {
    val weekdayTime = rememberWeekdayTimeFormatter()
    EventRow(
        badge,
        stringResource(event.phase.nameRes()),
        listOf(RowLine(joinParts(weekdayTime(event.time), relativeDayText(day)))),
    )
}

/** The next lunar eclipse, on the Moon's info card (D106). */
@Composable
private fun LunarEclipseRow(
    circumstances: LunarEclipseCircumstances,
    badge: Badge?,
    day: RelativeDay,
) {
    val typeRes =
        when (circumstances.type) {
            LunarEclipseType.TOTAL -> Res.string.tonight_lunar_eclipse_total
            LunarEclipseType.PARTIAL -> Res.string.tonight_lunar_eclipse_partial
            LunarEclipseType.PENUMBRAL -> Res.string.tonight_lunar_eclipse_penumbral
            // badgeTime drops a NONE-type eclipse, so it never gets this far.
            LunarEclipseType.NONE -> return
        }
    val weekdayTime = rememberWeekdayTimeFormatter()
    val timeFormatter = rememberTimeFormatter()
    val peaks =
        formattedStringResource(
            Res.string.object_info_peaks_at,
            weekdayTime(circumstances.greatestEclipse),
        )
    val lines = mutableListOf(RowLine(joinParts(peaks, relativeDayText(day))))
    val totalityBegin = circumstances.totalityBegin
    val totalityEnd = circumstances.totalityEnd
    if (totalityBegin != null && totalityEnd != null) {
        lines +=
            RowLine(
                formattedStringResource(
                    Res.string.object_info_eclipse_totality,
                    timeFormatter(totalityBegin),
                    timeFormatter(totalityEnd),
                ),
            )
    }
    EventRow(badge, stringResource(typeRes), lines)
}

@Composable
private fun SolarEclipseRow(
    eclipse: SolarEclipseCircumstances,
    badge: Badge?,
    day: RelativeDay,
) {
    val typeRes =
        when {
            eclipse.nearPathEdge && eclipse.pathType == SolarEclipseType.TOTAL ->
                Res.string.tonight_solar_eclipse_edge_total
            eclipse.nearPathEdge -> Res.string.tonight_solar_eclipse_edge_annular
            eclipse.type == SolarEclipseType.TOTAL -> Res.string.tonight_solar_eclipse_total
            eclipse.type == SolarEclipseType.ANNULAR -> Res.string.tonight_solar_eclipse_annular
            else -> Res.string.tonight_solar_eclipse_partial
        }
    val weekdayTime = rememberWeekdayTimeFormatter()
    val timeFormatter = rememberTimeFormatter()
    val deepest =
        formattedStringResource(
            Res.string.object_info_deepest_at,
            weekdayTime(eclipse.greatestEclipse),
        )
    val centralBegin = eclipse.centralBegin
    val centralEnd = eclipse.centralEnd
    val extent =
        if (eclipse.isCentral && !eclipse.nearPathEdge && centralBegin != null &&
            centralEnd != null
        ) {
            formattedStringResource(
                if (eclipse.type == SolarEclipseType.TOTAL) {
                    Res.string.object_info_eclipse_totality
                } else {
                    Res.string.object_info_solar_eclipse_annularity
                },
                timeFormatter(maxOf(centralBegin, eclipse.visibleBegin)),
                timeFormatter(minOf(centralEnd, eclipse.visibleEnd)),
            )
        } else {
            formattedStringResource(
                Res.string.object_info_solar_eclipse_covered,
                (eclipse.obscuration * PERCENT).roundToInt(),
            )
        }
    EventRow(
        badge,
        stringResource(typeRes),
        listOf(
            RowLine(joinParts(deepest, relativeDayText(day))),
            RowLine(extent),
            RowLine(
                stringResource(Res.string.object_info_solar_eclipse_safety),
                MaterialTheme.colorScheme.error,
            ),
        ),
    )
}

@Composable
private fun ShowerPeakRow(
    event: SkyEvent.ShowerPeak,
    badge: Badge?,
    day: RelativeDay,
) {
    val weekday = rememberWeekdayFormatter()
    val moonNote =
        if (event.moonIllumination < DARK_MOON_FRACTION) {
            stringResource(Res.string.tonight_dark_skies)
        } else {
            formattedStringResource(
                Res.string.tonight_trailing_moon,
                (event.moonIllumination * PERCENT).roundToInt(),
            )
        }
    EventRow(
        badge,
        stringResource(Res.string.upcoming_shower_peak_title),
        listOf(RowLine(joinParts(weekday(event.peakTime), moonNote, relativeDayText(day)))),
    )
}

@Composable
private fun WellPlacedPlanetRow(
    event: SkyEvent.WellPlacedPlanet,
    badge: Badge?,
) {
    val timeFormatter = rememberTimeFormatter()
    val cardinals = stringArrayResource(Res.array.hud_cardinal_directions)
    EventRow(
        badge,
        formattedStringResource(Res.string.upcoming_well_placed, timeFormatter(event.from)),
        listOf(
            RowLine(
                formattedStringResource(
                    Res.string.tonight_trailing_direction,
                    cardinals[HudFormats.cardinalIndex(event.azimuthDeg)],
                    event.bestAltitudeDeg.roundToInt(),
                ),
            ),
        ),
    )
}

@Composable
private fun UpcomingNote(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 8.dp),
    )
}

@Composable
private fun SatellitePassRow(
    pass: SatellitePass,
    badge: Badge?,
) {
    val timeFormatter = rememberTimeFormatter()
    val cardinals = stringArrayResource(Res.array.hud_cardinal_directions)
    val summary =
        formattedStringResource(
            Res.string.satellite_pass_summary,
            cardinals[HudFormats.cardinalIndex(pass.startAzimuthDeg)],
            pass.maxAltitudeDeg.roundToInt(),
            // One decimal and no more: the model is only good to about half a magnitude.
            formatForLocale("%.1f", arrayOf(pass.peakMagnitude)),
        )
    val shadowLine =
        pass.shadowEntry?.let { shadow ->
            RowLine(
                formattedStringResource(Res.string.satellite_pass_shadow, timeFormatter(shadow)),
                MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    EventRow(badge, timeFormatter(pass.start), listOfNotNull(RowLine(summary), shadowLine))
}

private fun joinParts(vararg parts: String): String = parts.joinToString(" · ")

@Composable
private fun relativeDayText(day: RelativeDay): String =
    when (day) {
        RelativeDay.Today -> stringResource(Res.string.object_info_today)
        RelativeDay.Tomorrow -> stringResource(Res.string.object_info_tomorrow)
        is RelativeDay.InDays -> formattedStringResource(Res.string.object_info_in_days, day.days)
    }

@Composable
private fun EventRow(
    badge: Badge?,
    title: String,
    lines: List<RowLine>,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (badge != null) DateBadge(badge) else Spacer(Modifier.width(BADGE_WIDTH))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            lines.forEach { line ->
                Text(
                    line.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = line.color.takeOrElse { MaterialTheme.colorScheme.onSurfaceVariant },
                )
            }
        }
    }
}

/** Month over day number; today's is filled gold. Minimum sizes, so large text can grow it. */
@Composable
private fun DateBadge(badge: Badge) {
    val colors = MaterialTheme.colorScheme
    val (month, day) = rememberBadgeDateFormatter()(badge.at)
    val shape = RoundedCornerShape(10.dp)
    val fill = if (badge.today) colors.primaryContainer else colors.surfaceContainerHigh
    val edge = if (badge.today) colors.primaryContainer else colors.outlineVariant
    Column(
        Modifier
            .widthIn(min = BADGE_WIDTH)
            .heightIn(min = 48.dp)
            .background(fill, shape)
            .border(1.dp, edge, shape)
            .padding(horizontal = 2.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            month,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = if (badge.today) colors.onPrimaryContainer else colors.secondary,
            maxLines = 1,
        )
        Text(
            day,
            style = MaterialTheme.typography.titleMedium,
            color = if (badge.today) colors.onPrimaryContainer else colors.onSurface,
            maxLines = 1,
        )
    }
}
