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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.toUpperCase
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.stardroid.catalog.Equipment
import com.google.android.stardroid.catalog.ObjectInfo
import com.google.android.stardroid.catalog.TypeCode
import com.google.android.stardroid.ui.common.formatForLocale
import com.google.android.stardroid.ui.common.formattedStringResource
import com.google.android.stardroid.ui.common.rememberTimeFormatter
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.ic_lightbulb
import com.google.android.stardroid.ui.resources.object_info_always_above_horizon
import com.google.android.stardroid.ui.resources.object_info_always_below_horizon
import com.google.android.stardroid.ui.resources.object_info_details
import com.google.android.stardroid.ui.resources.object_info_distance
import com.google.android.stardroid.ui.resources.object_info_fun_fact_label
import com.google.android.stardroid.ui.resources.object_info_magnitude
import com.google.android.stardroid.ui.resources.object_info_mass
import com.google.android.stardroid.ui.resources.object_info_observing_note
import com.google.android.stardroid.ui.resources.object_info_radiant_rises
import com.google.android.stardroid.ui.resources.object_info_radiant_sets
import com.google.android.stardroid.ui.resources.object_info_rises
import com.google.android.stardroid.ui.resources.object_info_sets
import com.google.android.stardroid.ui.resources.object_info_size
import com.google.android.stardroid.ui.resources.object_info_spectral_class
import com.google.android.stardroid.ui.resources.object_info_tonight
import com.google.android.stardroid.ui.resources.object_info_too_faint
import com.google.android.stardroid.ui.tonight.observingNoteGlyph
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val LABEL_WIDTH = 128.dp
private val METEOR_SHOWER = TypeCode("meteor_shower")

/** A data label for the table: the strings end in a colon ("Distance:"), the column doesn't. */
internal fun tableLabel(label: String): String =
    label.trimEnd().removeSuffix(":").removeSuffix("：").trimEnd()

private sealed interface TableRow {
    data class Labeled(val label: String, val value: String) : TableRow

    data class FullWidth(val text: String) : TableRow
}

// Combining marks distinguish names in Indic and Thai scripts, so they count.
private fun nameKey(name: String): String =
    name
        .filter {
            it.isLetterOrDigit() ||
                it.category == CharCategory.NON_SPACING_MARK ||
                it.category == CharCategory.COMBINING_SPACING_MARK
        }.lowercase()

/** [names] minus any that match [name] or an earlier one, ignoring case and punctuation. */
internal fun distinctOtherNames(
    name: String,
    names: List<String>,
): List<String> {
    val seen = mutableSetOf(nameKey(name))
    // A symbol-only name has an empty key, which matches nothing.
    return names.filter { other -> nameKey(other).let { it.isEmpty() || seen.add(it) } }
}

@Composable
internal fun OtherNames(names: List<String>) {
    if (names.isEmpty()) return
    Text(
        names.joinToString(" · "),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
internal fun FunFactBox(
    text: String,
    icon: Painter = painterResource(Res.drawable.ic_lightbulb),
    iconDescription: String? = stringResource(Res.string.object_info_fun_fact_label),
) {
    Row(
        modifier =
            Modifier
                .padding(top = 16.dp)
                .fillMaxWidth()
                .background(
                    MaterialTheme.colorScheme.secondaryContainer,
                    RoundedCornerShape(12.dp),
                ).padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            painter = icon,
            contentDescription = iconDescription,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(top = 1.dp).size(18.dp),
        )
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

/**
 * "What you'll see" for the few objects that carry an observing note: styled as the fun fact,
 * with the eye, binoculars or telescope the note assumes (D151n).
 */
@Composable
internal fun ObservingNoteBox(
    note: String,
    equipment: Equipment?,
) {
    val glyph = observingNoteGlyph(equipment)
    FunFactBox(
        text = formattedStringResource(Res.string.object_info_observing_note, note),
        icon = rememberVectorPainter(glyph.icon),
        iconDescription = stringResource(glyph.label),
    )
}

/** Rise and set (or the radiant's), magnitude and the full-width lines, under a Tonight heading. */
@Composable
internal fun TonightSection(
    info: ObjectInfo,
    facts: List<CardFact>,
) {
    val moonPhase = facts.filterIsInstance<CardFact.MoonPhase>().firstOrNull()
    val timeFormatter = rememberTimeFormatter()
    val isShower = info.type.isA(METEOR_SHOWER)
    val risesLabel =
        stringResource(
            if (isShower) Res.string.object_info_radiant_rises else Res.string.object_info_rises,
        )
    val setsLabel =
        stringResource(
            if (isShower) Res.string.object_info_radiant_sets else Res.string.object_info_sets,
        )
    val aboveText = stringResource(Res.string.object_info_always_above_horizon)
    val belowText = stringResource(Res.string.object_info_always_below_horizon)
    val faintText = stringResource(Res.string.object_info_too_faint)
    val magnitudeLabel = stringResource(Res.string.object_info_magnitude)
    val liveMagnitude = facts.filterIsInstance<CardFact.Magnitude>().firstOrNull()?.value

    val rows = mutableListOf<TableRow>()
    val wide = mutableListOf<TableRow>()
    facts.forEach { fact ->
        when (fact) {
            is CardFact.RiseSet ->
                when (val state = fact.state) {
                    is RiseSetState.Times -> {
                        state.rise?.let {
                            rows += TableRow.Labeled(tableLabel(risesLabel), timeFormatter(it))
                        }
                        state.set?.let {
                            rows += TableRow.Labeled(tableLabel(setsLabel), timeFormatter(it))
                        }
                    }
                    RiseSetState.AlwaysAbove -> wide += TableRow.FullWidth(aboveText)
                    RiseSetState.AlwaysBelow -> wide += TableRow.FullWidth(belowText)
                }
            CardFact.TooFaint -> wide += TableRow.FullWidth(faintText)
            else -> Unit
        }
    }
    (liveMagnitude ?: info.magnitude)?.let {
        rows += TableRow.Labeled(tableLabel(magnitudeLabel), formatForLocale("%.1f", arrayOf(it)))
    }
    rows += wide
    if (moonPhase == null && rows.isEmpty()) return

    SectionHeading(stringResource(Res.string.object_info_tonight))
    if (moonPhase != null) {
        MoonPhasePanel(moonPhase, facts.filterIsInstance<CardFact.MoonAge>().firstOrNull())
    }
    InfoTable(rows)
}

/** The fixed facts: distance, size, mass, spectral class. Hidden when the object has none. */
@Composable
internal fun DetailsSection(info: ObjectInfo) {
    val labels =
        listOf(
            stringResource(Res.string.object_info_distance) to info.distance,
            stringResource(Res.string.object_info_size) to info.size,
            stringResource(Res.string.object_info_mass) to info.mass,
            stringResource(Res.string.object_info_spectral_class) to info.spectralClass,
        )
    val rows =
        labels.mapNotNull { (label, value) ->
            value?.let { TableRow.Labeled(tableLabel(label), it) }
        }
    if (rows.isEmpty()) return
    SectionHeading(stringResource(Res.string.object_info_details))
    InfoTable(rows)
}

@Composable
internal fun SectionHeading(
    text: String,
    modifier: Modifier = Modifier.padding(top = 20.dp, bottom = 6.dp),
) {
    Text(
        text.toUpperCase(LocaleList.current),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.2.sp,
        color = MaterialTheme.colorScheme.secondary,
        modifier = modifier,
    )
}

@Composable
private fun InfoTable(rows: List<TableRow>) {
    if (rows.isEmpty()) return
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                when (row) {
                    is TableRow.Labeled -> {
                        Text(
                            row.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(LABEL_WIDTH).padding(end = 8.dp),
                        )
                        Text(
                            row.value,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    is TableRow.FullWidth ->
                        Text(
                            row.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}
