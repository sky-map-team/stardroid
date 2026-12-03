/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.settings.SkySettings
import com.google.android.stardroid.ui.common.formattedStringResource
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.sky_dim_horizon
import com.google.android.stardroid.ui.resources.sky_dim_horizon_hint
import com.google.android.stardroid.ui.resources.sky_faintest_star
import com.google.android.stardroid.ui.resources.sky_faintest_star_all
import com.google.android.stardroid.ui.resources.sky_faintest_star_hint
import com.google.android.stardroid.ui.resources.sky_faintest_star_value
import com.google.android.stardroid.ui.resources.sky_star_colors
import com.google.android.stardroid.ui.resources.sky_star_colors_hint
import org.jetbrains.compose.resources.stringResource

/**
 * The Layers sheet's Sky section (sky-legibility.md §1.7): the "Faintest star" slider, the only
 * place the magnitude number is shown, whose right end is "All stars", no limit; then the
 * "Star colors" switch (§3).
 */
@Composable
internal fun SkySection(
    faintestStar: Double?,
    onPreview: (Double?) -> Unit,
    onCommit: (Double?) -> Unit,
    dimTowardHorizon: Boolean,
    onDimTowardHorizon: (Boolean) -> Unit,
    starColors: Boolean,
    onStarColorsChange: (Boolean) -> Unit,
) {
    // The thumb follows the finger, not the stored value, which arrives rounded to tenths.
    var dragging by remember { mutableStateOf<Float?>(null) }
    val position = dragging ?: (faintestStar ?: SkySettings.MAX_FAINTEST_STAR).toFloat()
    val shown = SkySettings.normalize(position.toDouble())
    val valueText =
        if (shown == null) {
            stringResource(Res.string.sky_faintest_star_all)
        } else {
            formattedStringResource(Res.string.sky_faintest_star_value, shown)
        }
    // A drag cut short by the sheet closing still saves what the map is already showing.
    val commitOnLeave by rememberUpdatedState { dragging?.let { onCommit(it.toDouble()) } }
    DisposableEffect(Unit) { onDispose { commitOnLeave() } }
    val label = stringResource(Res.string.sky_faintest_star)
    Column(Modifier.fillMaxWidth()) {
        // The slider announces both; these would make a linear swipe read them twice.
        Row(Modifier.fillMaxWidth()) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f).clearAndSetSemantics {},
            )
            Text(
                valueText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        Text(
            stringResource(Res.string.sky_faintest_star_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
            value = position,
            onValueChange = {
                dragging = it
                onPreview(it.toDouble())
            },
            onValueChangeFinished = {
                dragging?.let { onCommit(it.toDouble()) }
                dragging = null
            },
            valueRange =
                SkySettings.MIN_FAINTEST_STAR.toFloat()..SkySettings.MAX_FAINTEST_STAR.toFloat(),
            modifier =
                Modifier.fillMaxWidth().semantics {
                    contentDescription = label
                    stateDescription = valueText
                },
        )
        // Disabled rather than hidden at "All stars": there is no limit to lower, but the
        // choice is kept for when there is.
        val limited = dragging?.let { SkySettings.normalize(it.toDouble()) } ?: faintestStar
        DimTowardHorizonRow(dimTowardHorizon, enabled = limited != null, onDimTowardHorizon)
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(
                    value = starColors,
                    role = Role.Switch,
                    onValueChange = onStarColorsChange,
                ).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(Res.string.sky_star_colors),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    stringResource(Res.string.sky_star_colors_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // The row is the toggle; a second clickable here would be a second focus stop.
            Switch(checked = starColors, onCheckedChange = null)
        }
    }
}

@Composable
private fun DimTowardHorizonRow(
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = onCheckedChange,
                ).padding(vertical = 8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(Res.string.sky_dim_horizon),
                style = MaterialTheme.typography.bodyLarge,
                color =
                    if (enabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.outline
                    },
            )
            Text(
                stringResource(Res.string.sky_dim_horizon_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}
