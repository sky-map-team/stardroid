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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.stardroid.astronomy.LunarPhase
import com.google.android.stardroid.astronomy.SatellitePass
import com.google.android.stardroid.catalog.ObjectInfo
import com.google.android.stardroid.catalog.SearchHit
import com.google.android.stardroid.ui.common.formatForLocale
import com.google.android.stardroid.ui.common.formattedStringResource
import com.google.android.stardroid.ui.common.rememberCelestialImage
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
import com.google.android.stardroid.ui.resources.object_info_close
import com.google.android.stardroid.ui.resources.object_info_find_in_sky
import com.google.android.stardroid.ui.resources.object_info_see_also
import com.google.android.stardroid.ui.resources.satellite_no_pass
import com.google.android.stardroid.ui.resources.satellite_pass_col_magnitude
import com.google.android.stardroid.ui.resources.satellite_pass_col_peak
import com.google.android.stardroid.ui.resources.satellite_pass_col_rises
import com.google.android.stardroid.ui.resources.satellite_pass_col_when
import com.google.android.stardroid.ui.resources.satellite_pass_shadow
import com.google.android.stardroid.ui.resources.satellite_pass_unknown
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
            OtherNames(info)
            // An image that isn't the header (a chart) goes inset, first in the body.
            if (headerStyle(info) == CardHeaderStyle.BAND) {
                info.imageRef?.let {
                    CelestialImage(
                        imageRef = it,
                        name = info.name,
                        nightMode = nightMode,
                        onTap = { onImageTap(info) },
                        topPadding =
                            if (distinctOtherNames(
                                    info.name,
                                    info.otherNames,
                                ).isEmpty()
                            ) {
                                0.dp
                            } else {
                                12.dp
                            },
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
            info.funFact?.let { FunFactBox(it) }
            TonightSection(info, live?.now.orEmpty())
            DetailsSection(info)
            live?.upcoming?.let { UpcomingSection(it, live.time) }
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

internal fun LunarPhase.nameRes(): StringResource =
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
    topPadding: Dp,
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
                    .padding(top = topPadding)
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onTap),
        )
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
internal fun SatellitePassRow(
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        passes.isEmpty() ->
            Text(
                stringResource(Res.string.satellite_no_pass),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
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

// Tall enough to reach past a section gap to text; at most a third of a short landscape view.
private val SCROLL_FADE_HEIGHT = 72.dp
