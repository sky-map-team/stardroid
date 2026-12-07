/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.objectinfo

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.toUpperCase
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.stardroid.astronomy.LunarEclipseCircumstances
import com.google.android.stardroid.astronomy.LunarEclipseType
import com.google.android.stardroid.astronomy.LunarPhase
import com.google.android.stardroid.astronomy.SatellitePass
import com.google.android.stardroid.astronomy.SolarEclipseCircumstances
import com.google.android.stardroid.astronomy.SolarEclipseType
import com.google.android.stardroid.astronomy.isCentral
import com.google.android.stardroid.catalog.ObjectInfo
import com.google.android.stardroid.catalog.SearchHit
import com.google.android.stardroid.events.DARK_MOON_FRACTION
import com.google.android.stardroid.events.SkyEvent
import com.google.android.stardroid.ui.common.formatForLocale
import com.google.android.stardroid.ui.common.formattedStringResource
import com.google.android.stardroid.ui.common.rememberCelestialImage
import com.google.android.stardroid.ui.common.rememberDateFormatter
import com.google.android.stardroid.ui.common.rememberDateTimeFormatter
import com.google.android.stardroid.ui.common.rememberTimeFormatter
import com.google.android.stardroid.ui.map.HudFormats
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.hud_cardinal_directions
import com.google.android.stardroid.ui.resources.moon_phase_first_quarter
import com.google.android.stardroid.ui.resources.moon_phase_full
import com.google.android.stardroid.ui.resources.moon_phase_last_quarter
import com.google.android.stardroid.ui.resources.moon_phase_new
import com.google.android.stardroid.ui.resources.moon_phase_waning_crescent
import com.google.android.stardroid.ui.resources.moon_phase_waning_gibbous
import com.google.android.stardroid.ui.resources.moon_phase_waxing_crescent
import com.google.android.stardroid.ui.resources.moon_phase_waxing_gibbous
import com.google.android.stardroid.ui.resources.moon_widget_age
import com.google.android.stardroid.ui.resources.moon_widget_illumination
import com.google.android.stardroid.ui.resources.object_info_also_known_as
import com.google.android.stardroid.ui.resources.object_info_always_above_horizon
import com.google.android.stardroid.ui.resources.object_info_always_below_horizon
import com.google.android.stardroid.ui.resources.object_info_close
import com.google.android.stardroid.ui.resources.object_info_distance
import com.google.android.stardroid.ui.resources.object_info_eclipse_greatest
import com.google.android.stardroid.ui.resources.object_info_eclipse_totality
import com.google.android.stardroid.ui.resources.object_info_find_in_sky
import com.google.android.stardroid.ui.resources.object_info_fun_fact
import com.google.android.stardroid.ui.resources.object_info_magnitude
import com.google.android.stardroid.ui.resources.object_info_mass
import com.google.android.stardroid.ui.resources.object_info_rises
import com.google.android.stardroid.ui.resources.object_info_see_also
import com.google.android.stardroid.ui.resources.object_info_sets
import com.google.android.stardroid.ui.resources.object_info_size
import com.google.android.stardroid.ui.resources.object_info_solar_eclipse_annularity
import com.google.android.stardroid.ui.resources.object_info_solar_eclipse_covered
import com.google.android.stardroid.ui.resources.object_info_solar_eclipse_greatest
import com.google.android.stardroid.ui.resources.object_info_solar_eclipse_safety
import com.google.android.stardroid.ui.resources.object_info_spectral_class
import com.google.android.stardroid.ui.resources.object_info_too_faint
import com.google.android.stardroid.ui.resources.object_info_upcoming
import com.google.android.stardroid.ui.resources.satellite_no_pass
import com.google.android.stardroid.ui.resources.satellite_pass_col_magnitude
import com.google.android.stardroid.ui.resources.satellite_pass_col_peak
import com.google.android.stardroid.ui.resources.satellite_pass_col_rises
import com.google.android.stardroid.ui.resources.satellite_pass_col_when
import com.google.android.stardroid.ui.resources.satellite_pass_shadow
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
import com.google.android.stardroid.ui.resources.upcoming_shower_peak
import com.google.android.stardroid.ui.resources.upcoming_well_placed
import com.google.android.stardroid.ui.theme.NightPhotoTint
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * v1's `ObjectInfoDialogFragment` as a Compose dialog: photo header, description,
 * fun fact, the scientific-data rows (each hidden when absent), and the see-also chips. [onFind]
 * is non-null only when the object's direction is resolvable — it re-aims the search overlay
 * exactly like a search (D33/D45); v1's map dialog had no Find, so this is the v2 upgrade that
 * makes see-also browsing navigable. Tapping the photo expands it full-screen
 * ([ImageExpandOverlay], v1's `onImageClicked`). [live] carries the object-specific facts and
 * upcoming events (D141), such as the next rise/set at the observer's location (D51).
 *
 * A [BasicAlertDialog] rather than an `AlertDialog`, which pads its content and so keeps the
 * photo off the card's edges (info-card-visual-refresh.md §6.5).
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ObjectInfoCard(
    info: ObjectInfo,
    live: CardLive?,
    nightMode: Boolean,
    onSeeAlso: (SearchHit) -> Unit,
    onFind: ((ObjectInfo) -> Unit)?,
    onImageTap: (ObjectInfo) -> Unit,
    onDismiss: () -> Unit,
    promoRow: (@Composable () -> Unit)? = null,
) {
    BasicAlertDialog(onDismissRequest = onDismiss) {
        val surface = MaterialTheme.colorScheme.surfaceContainerHigh
        val scrollState = rememberScrollState()
        // Alpha only, so nothing moves when the cue appears.
        val moreBelow by animateFloatAsState(if (scrollState.canScrollForward) 1f else 0f)
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = surface,
        ) {
            Column {
                ObjectInfoBody(
                    info = info,
                    live = live,
                    nightMode = nightMode,
                    onSeeAlso = onSeeAlso,
                    onImageTap = onImageTap,
                    modifier =
                        Modifier
                            .weight(1f, fill = false)
                            // Outside the scroll, so it sits at the viewport's foot and takes
                            // no touches.
                            .drawWithContent {
                                drawContent()
                                val fadeHeight =
                                    SCROLL_FADE_HEIGHT.toPx().coerceAtMost(size.height / 3)
                                drawRect(
                                    brush =
                                        Brush.verticalGradient(
                                            colors =
                                                listOf(
                                                    surface.copy(alpha = 0f),
                                                    surface.copy(alpha = moreBelow),
                                                ),
                                            startY = size.height - fadeHeight,
                                            endY = size.height,
                                        ),
                                    topLeft = Offset(0f, size.height - fadeHeight),
                                    size = Size(size.width, fadeHeight),
                                )
                            }.verticalScroll(scrollState),
                    promoRow = promoRow,
                )
                HorizontalDivider(
                    modifier = Modifier.alpha(moreBelow),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(Res.string.object_info_close))
                    }
                    if (onFind != null) {
                        Button(onClick = { onFind(info) }) {
                            Text(stringResource(Res.string.object_info_find_in_sky))
                        }
                    }
                }
            }
        }
    }
}

/** Kind icon and uppercased type name; callers check [showKindLabel] first. */
@Composable
internal fun KindRow(
    info: ObjectInfo,
    modifier: Modifier = Modifier,
) {
    val typeName = info.typeName ?: return
    val color = MaterialTheme.colorScheme.onSecondaryContainer
    Row(
        modifier = modifier.padding(bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        kindIcon(info.type)?.let {
            Icon(
                painter = painterResource(it),
                contentDescription = null,
                tint = color,
                modifier = Modifier.padding(end = 6.dp).size(14.dp),
            )
        }
        Text(
            text = typeName.toUpperCase(LocaleList.current),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            letterSpacing = 1.2.sp,
            color = color,
        )
    }
}

/**
 * The card's content above the buttons: header, description, fun fact, data rows, see-also
 * chips. Extracted from [ObjectInfoCard] so the warm welcome can show the same card with a
 * canned object (D61). The header is full-bleed and the rest is padded here, so callers must
 * not pad it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ObjectInfoBody(
    info: ObjectInfo,
    live: CardLive?,
    nightMode: Boolean,
    onSeeAlso: (SearchHit) -> Unit,
    onImageTap: (ObjectInfo) -> Unit,
    modifier: Modifier = Modifier,
    // An action, not a fact about the object, so it fits neither of [live]'s sections (D141).
    promoRow: (@Composable () -> Unit)? = null,
) {
    Column(modifier) {
        ObjectInfoHeader(info, live, nightMode, onImageTap)
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
            // An image that isn't the header (a chart) goes inset, first in the body.
            if (headerStyle(info) == CardHeaderStyle.BAND) {
                info.imageRef?.let {
                    CelestialImage(
                        imageRef = it,
                        name = info.name,
                        nightMode = nightMode,
                        onTap = { onImageTap(info) },
                    )
                }
            }
            info.description?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            info.funFact?.let {
                // Set apart by lower emphasis, not italics: iOS's text renderer slants italics
                // more steeply than Android's, which read as too much on the card. So the fun
                // fact steps down from the body's onSurface to onSurfaceVariant at reduced
                // opacity.
                Text(
                    formattedStringResource(Res.string.object_info_fun_fact, it),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = FUN_FACT_ALPHA),
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            OtherNames(info)
            DataRows(info, live?.now.orEmpty())
            live?.upcoming?.let { UpcomingSection(it) }
            promoRow?.invoke()
            if (info.links.isNotEmpty()) {
                Text(
                    stringResource(Res.string.object_info_see_also),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 12.dp),
                )
                FlowRow {
                    for (link in info.links) {
                        SuggestionChip(
                            onClick = { onSeeAlso(link) },
                            label = { Text(link.name) },
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * The "also known as" section: the object's alternative searchable names (aliases and catalog
 * designations), joined into one line. Now that search matches every name but map labels show
 * only the primary, this tells a user who searched, say, "M31" why the card is titled "Andromeda
 * Galaxy". Hidden when the object has no other names.
 */
@Composable
private fun OtherNames(info: ObjectInfo) {
    if (info.otherNames.isEmpty()) return
    Column(Modifier.padding(top = 8.dp)) {
        Text(
            stringResource(Res.string.object_info_also_known_as),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            info.otherNames.joinToString(", "),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** The v1 scientific-data section: label/value rows, absent fields skipped. */
@Composable
private fun DataRows(
    info: ObjectInfo,
    facts: List<CardFact>,
) {
    Column(Modifier.padding(top = 8.dp)) {
        DataRow(Res.string.object_info_distance, info.distance)
        DataRow(Res.string.object_info_size, info.size)
        DataRow(Res.string.object_info_mass, info.mass)
        DataRow(Res.string.object_info_spectral_class, info.spectralClass)
        val liveMagnitude = facts.filterIsInstance<CardFact.Magnitude>().firstOrNull()?.value
        DataRow(
            Res.string.object_info_magnitude,
            (liveMagnitude ?: info.magnitude)?.let { formatForLocale("%.1f", arrayOf(it)) },
        )
        facts.forEach { fact ->
            when (fact) {
                is CardFact.Magnitude -> Unit
                is CardFact.RiseSet -> RiseSetRows(fact.state)
                is CardFact.MoonPhase -> MoonPhaseRows(fact)
                CardFact.TooFaint ->
                    Text(
                        stringResource(Res.string.object_info_too_faint),
                        style = MaterialTheme.typography.bodySmall,
                    )
                is CardFact.MoonAge ->
                    Text(
                        formattedStringResource(Res.string.moon_widget_age, fact.dayOfCycle),
                        style = MaterialTheme.typography.bodySmall,
                    )
            }
        }
    }
}

/**
 * The rise/set line (D51): the next crossings as locale short times — always within a day, so
 * the hour alone reads naturally — or the single circumpolar/never-rises line when the object
 * doesn't cross the horizon at the observer's location.
 */
@Composable
private fun RiseSetRows(riseSet: RiseSetState) {
    when (riseSet) {
        is RiseSetState.Times -> {
            val formatter = rememberTimeFormatter()
            DataRow(
                Res.string.object_info_rises,
                riseSet.rise?.let { formatter(it) },
            )
            DataRow(
                Res.string.object_info_sets,
                riseSet.set?.let { formatter(it) },
            )
        }
        RiseSetState.AlwaysAbove ->
            Text(
                stringResource(Res.string.object_info_always_above_horizon),
                style = MaterialTheme.typography.bodySmall,
            )
        RiseSetState.AlwaysBelow ->
            Text(
                stringResource(Res.string.object_info_always_below_horizon),
                style = MaterialTheme.typography.bodySmall,
            )
    }
}

@Composable
private fun MoonPhaseRows(fact: CardFact.MoonPhase) {
    Text(stringResource(fact.phase.nameRes()), style = MaterialTheme.typography.bodySmall)
    Text(
        formattedStringResource(
            Res.string.moon_widget_illumination,
            fact.illuminationPercent,
        ),
        style = MaterialTheme.typography.bodySmall,
    )
}

private fun LunarPhase.nameRes(): StringResource =
    when (this) {
        LunarPhase.NEW -> Res.string.moon_phase_new
        LunarPhase.WAXING_CRESCENT -> Res.string.moon_phase_waxing_crescent
        LunarPhase.FIRST_QUARTER -> Res.string.moon_phase_first_quarter
        LunarPhase.WAXING_GIBBOUS -> Res.string.moon_phase_waxing_gibbous
        LunarPhase.FULL -> Res.string.moon_phase_full
        LunarPhase.WANING_GIBBOUS -> Res.string.moon_phase_waning_gibbous
        LunarPhase.LAST_QUARTER -> Res.string.moon_phase_last_quarter
        LunarPhase.WANING_CRESCENT -> Res.string.moon_phase_waning_crescent
    }

@Composable
private fun DataRow(
    label: StringResource,
    value: String?,
) {
    if (value == null) return
    Row(Modifier.fillMaxWidth()) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 8.dp),
        )
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

/**
 * An image shown inset in the body rather than as the header (a constellation chart, see
 * [headerStyle]), decoded off the main thread from the bundled `celestial_images/` asset tree
 * (v1's Coil `file:///android_asset/` load, without the dependency). A missing or corrupt
 * asset simply shows no image — the card's text is the content of record. Red-tinted in night
 * mode, like every photo (v1's `PorterDuff.MULTIPLY` filter).
 */
@Composable
private fun CelestialImage(
    imageRef: String,
    name: String,
    nightMode: Boolean,
    onTap: () -> Unit,
) {
    val bitmap = rememberCelestialImage(imageRef)
    bitmap?.let { image ->
        // v1's layout: 180 dp tall, centerCrop, rounded corners.
        Image(
            bitmap = image,
            contentDescription = name,
            contentScale = ContentScale.Crop,
            colorFilter =
                if (nightMode) {
                    ColorFilter.tint(NightPhotoTint, BlendMode.Modulate)
                } else {
                    null
                },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onTap),
        )
    }
}

/**
 * The card's "when to look" section (D141): one exhaustive rendering of [Upcoming], so a new
 * kind of object adds a case here rather than a parameter to the card. Pass events render as one
 * table ahead of the other events, which is only right while a card never mixes the two.
 */
@Composable
private fun UpcomingSection(upcoming: Upcoming) {
    Text(
        stringResource(Res.string.object_info_upcoming),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 12.dp),
    )
    when (upcoming) {
        is Upcoming.Events -> {
            val passes =
                upcoming.events.filterIsInstance<SkyEvent.SatellitePassTonight>().map { it.pass }
            if (passes.isNotEmpty()) SatellitePassRow(passes, passTimesReliable = true)
            upcoming.events.forEach { event ->
                when (event) {
                    is SkyEvent.MoonPhaseTonight -> MoonPhaseRow(event)
                    is SkyEvent.LunarEclipseUpcoming -> EclipseRow(event.circumstances)
                    is SkyEvent.SolarEclipseUpcoming -> SolarEclipseRow(event.circumstances)
                    is SkyEvent.ShowerPeak -> ShowerPeakRow(event)
                    is SkyEvent.WellPlacedPlanet -> WellPlacedPlanetRow(event)
                    // Passes are the table above; other events have no card row.
                    else -> Unit
                }
            }
        }
        is Upcoming.NothingComing ->
            when (upcoming.kind) {
                UpcomingKind.SATELLITE_PASSES ->
                    SatellitePassRow(emptyList(), passTimesReliable = true)
            }
        Upcoming.DataTooOld -> SatellitePassRow(emptyList(), passTimesReliable = false)
    }
}

@Composable
private fun ShowerPeakRow(event: SkyEvent.ShowerPeak) {
    val formatter = rememberDateFormatter()
    val moonNote =
        if (event.moonIllumination < DARK_MOON_FRACTION) {
            stringResource(Res.string.tonight_dark_skies)
        } else {
            formattedStringResource(
                Res.string.tonight_trailing_moon,
                (event.moonIllumination * PERCENT).roundToInt(),
            )
        }
    UpcomingRow(
        formattedStringResource(Res.string.upcoming_shower_peak, formatter(event.peakTime)),
        moonNote,
    )
}

@Composable
private fun WellPlacedPlanetRow(event: SkyEvent.WellPlacedPlanet) {
    val timeFormatter = rememberTimeFormatter()
    val cardinals = stringArrayResource(Res.array.hud_cardinal_directions)
    UpcomingRow(
        formattedStringResource(Res.string.upcoming_well_placed, timeFormatter(event.from)),
        formattedStringResource(
            Res.string.tonight_trailing_direction,
            cardinals[HudFormats.cardinalIndex(event.azimuthDeg)],
            event.bestAltitudeDeg.roundToInt(),
        ),
    )
}

@Composable
private fun UpcomingRow(
    text: String,
    trailing: String,
) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Text(trailing, style = MaterialTheme.typography.bodySmall)
    }
}

/** A full or new moon in the Moon's upcoming list. */
@Composable
private fun MoonPhaseRow(event: SkyEvent.MoonPhaseTonight) {
    val formatter = rememberDateTimeFormatter()
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(
            stringResource(event.phase.nameRes()),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
        )
        Text(formatter(event.time), style = MaterialTheme.typography.bodySmall)
    }
}

/**
 * The upcoming good passes, as a table on a satellite's info card (D92 phase 4b).
 *
 * This is the answer the design argues is the whole point of the feature: for a satellite,
 * "what is that?" is mostly *"and here is when to look again"*. Tapping it is where someone
 * already is when they want to know.
 *
 * Both empty cases render explicitly rather than collapsing the section, because they mean
 * different things: [passes] empty with fresh data is "nothing is coming, which is normal" —
 * visible passes cluster into multi-day seasons separated by multi-week gaps — while stale data
 * means "we could tell you, but the answer would be wrong".
 */
@Composable
private fun SatellitePassRow(
    passes: List<SatellitePass>,
    passTimesReliable: Boolean,
) {
    val formatter = rememberDateTimeFormatter()
    val timeFormatter = rememberTimeFormatter()
    when {
        !passTimesReliable ->
            Text(
                stringResource(Res.string.satellite_pass_unknown),
                style = MaterialTheme.typography.bodySmall,
            )
        passes.isEmpty() ->
            Text(
                stringResource(Res.string.satellite_no_pass),
                style = MaterialTheme.typography.bodySmall,
            )
        else -> {
            val cardinals = stringArrayResource(Res.array.hud_cardinal_directions)
            PassTableRow(
                stringResource(Res.string.satellite_pass_col_when),
                stringResource(Res.string.satellite_pass_col_rises),
                stringResource(Res.string.satellite_pass_col_peak),
                stringResource(Res.string.satellite_pass_col_magnitude),
                MaterialTheme.typography.labelSmall,
            )
            passes.forEach { pass ->
                PassTableRow(
                    formatter(pass.start),
                    cardinals[HudFormats.cardinalIndex(pass.startAzimuthDeg)],
                    "${pass.maxAltitudeDeg.roundToInt()}°",
                    // One decimal and no more: the model is only good to about half a magnitude.
                    formatForLocale("%.1f", arrayOf(pass.peakMagnitude)),
                    MaterialTheme.typography.bodySmall,
                )
                pass.shadowEntry?.let { shadow ->
                    Text(
                        formattedStringResource(
                            Res.string.satellite_pass_shadow,
                            timeFormatter(shadow),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun PassTableRow(
    whenText: String,
    rises: String,
    peak: String,
    magnitude: String,
    style: TextStyle,
) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(whenText, style = style, modifier = Modifier.weight(3f))
        Text(rises, style = style, modifier = Modifier.weight(1f))
        Text(peak, style = style, modifier = Modifier.weight(1f))
        Text(magnitude, style = style, modifier = Modifier.weight(1f))
    }
}

/** The next lunar eclipse, on the Moon's info card (D106). */
@Composable
private fun EclipseRow(circumstances: LunarEclipseCircumstances) {
    val typeRes =
        when (circumstances.type) {
            LunarEclipseType.TOTAL -> Res.string.tonight_lunar_eclipse_total
            LunarEclipseType.PARTIAL -> Res.string.tonight_lunar_eclipse_partial
            LunarEclipseType.PENUMBRAL -> Res.string.tonight_lunar_eclipse_penumbral
            // nextLunarEclipse never returns a NONE-type result; nothing to render for one.
            LunarEclipseType.NONE -> return
        }
    val dateFormatter = rememberDateFormatter()
    val timeFormatter = rememberTimeFormatter()
    val greatest = circumstances.greatestEclipse
    Text(
        formattedStringResource(
            Res.string.object_info_eclipse_greatest,
            stringResource(typeRes),
            dateFormatter(greatest),
            timeFormatter(greatest),
        ),
        style = MaterialTheme.typography.bodySmall,
    )
    val totalityBegin = circumstances.totalityBegin
    val totalityEnd = circumstances.totalityEnd
    if (totalityBegin != null && totalityEnd != null) {
        Text(
            formattedStringResource(
                Res.string.object_info_eclipse_totality,
                timeFormatter(totalityBegin),
                timeFormatter(totalityEnd),
            ),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** The next solar eclipse seen from the user's location, on the Sun's info card. */
@Composable
private fun SolarEclipseRow(eclipse: SolarEclipseCircumstances) {
    val typeRes =
        when {
            eclipse.nearPathEdge && eclipse.pathType == SolarEclipseType.TOTAL ->
                Res.string.tonight_solar_eclipse_edge_total
            eclipse.nearPathEdge -> Res.string.tonight_solar_eclipse_edge_annular
            eclipse.type == SolarEclipseType.TOTAL -> Res.string.tonight_solar_eclipse_total
            eclipse.type == SolarEclipseType.ANNULAR -> Res.string.tonight_solar_eclipse_annular
            else -> Res.string.tonight_solar_eclipse_partial
        }
    val dateFormatter = rememberDateFormatter()
    val timeFormatter = rememberTimeFormatter()
    val style = MaterialTheme.typography.bodySmall
    Text(
        formattedStringResource(
            Res.string.object_info_solar_eclipse_greatest,
            stringResource(typeRes),
            dateFormatter(eclipse.greatestEclipse),
            timeFormatter(eclipse.greatestEclipse),
        ),
        style = style,
    )
    val centralBegin = eclipse.centralBegin
    val centralEnd = eclipse.centralEnd
    if (eclipse.isCentral && !eclipse.nearPathEdge && centralBegin != null && centralEnd != null) {
        Text(
            formattedStringResource(
                if (eclipse.type == SolarEclipseType.TOTAL) {
                    Res.string.object_info_eclipse_totality
                } else {
                    Res.string.object_info_solar_eclipse_annularity
                },
                timeFormatter(maxOf(centralBegin, eclipse.visibleBegin)),
                timeFormatter(minOf(centralEnd, eclipse.visibleEnd)),
            ),
            style = style,
        )
    } else {
        Text(
            formattedStringResource(
                Res.string.object_info_solar_eclipse_covered,
                (eclipse.obscuration * PERCENT).roundToInt(),
            ),
            style = style,
        )
    }
    Text(stringResource(Res.string.object_info_solar_eclipse_safety), style = style)
}

/** The fun fact's emphasis against the description above it (Material's medium emphasis). */
private const val FUN_FACT_ALPHA = 0.74f
private const val PERCENT = 100

// Tall enough to reach past a section gap to text; at most a third of a short landscape view.
private val SCROLL_FADE_HEIGHT = 72.dp
