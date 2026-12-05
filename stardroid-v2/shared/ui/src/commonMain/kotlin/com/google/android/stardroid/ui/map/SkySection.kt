/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.google.android.stardroid.render.api.StellarRamps
import com.google.android.stardroid.settings.SkyCheck
import com.google.android.stardroid.settings.SkyPreset
import com.google.android.stardroid.settings.SkySettings
import com.google.android.stardroid.ui.common.formattedStringResource
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.check_my_sky
import com.google.android.stardroid.ui.resources.check_my_sky_hint
import com.google.android.stardroid.ui.resources.check_my_sky_unavailable_light
import com.google.android.stardroid.ui.resources.check_my_sky_unavailable_location
import com.google.android.stardroid.ui.resources.check_my_sky_unavailable_stars
import com.google.android.stardroid.ui.resources.sky_bright_star_glow
import com.google.android.stardroid.ui.resources.sky_bright_star_glow_hint
import com.google.android.stardroid.ui.resources.sky_dim_horizon
import com.google.android.stardroid.ui.resources.sky_dim_horizon_hint
import com.google.android.stardroid.ui.resources.sky_faintest_star
import com.google.android.stardroid.ui.resources.sky_faintest_star_all
import com.google.android.stardroid.ui.resources.sky_faintest_star_hint
import com.google.android.stardroid.ui.resources.sky_faintest_star_value
import com.google.android.stardroid.ui.resources.sky_star_colors
import com.google.android.stardroid.ui.resources.sky_star_colors_hint
import com.google.android.stardroid.ui.resources.sky_star_count
import com.google.android.stardroid.ui.resources.sky_star_count_few
import com.google.android.stardroid.ui.resources.sky_zoom_reveals
import com.google.android.stardroid.ui.resources.sky_zoom_reveals_hint
import org.jetbrains.compose.resources.stringResource

/**
 * The Layers sheet's Sky section (sky-legibility.md §1.7): the "Faintest object" slider, the only
 * place the magnitude number is shown, whose right end is "Everything", no limit; a legend of
 * what each magnitude looks like and the count of stars it leaves above the horizon; then the
 * "Dim toward the horizon" switch (§10.2, W7), disabled at "Everything"; then the "Star colors"
 * (§3) and "Bright star glow" (§2.3) switches.
 */
@Composable
internal fun SkySection(
    faintestStar: Double?,
    selectedPreset: SkyPreset?,
    onPreset: (SkyPreset) -> Unit,
    // Null hides the whole row, for previews that have no location source.
    skyCheck: SkyCheck.Availability? = null,
    onCheckMySky: () -> Unit = {},
    onPreview: (Double?) -> Unit,
    onCommit: (Double?) -> Unit,
    dimTowardHorizon: Boolean,
    onDimTowardHorizon: (Boolean) -> Unit,
    zoomReveals: Boolean,
    onZoomReveals: (Boolean) -> Unit,
    visibleStarCount: Int? = null,
    starColors: Boolean,
    onStarColorsChange: (Boolean) -> Unit,
    firstMagnitudeGlow: Boolean,
    onFirstMagnitudeGlowChange: (Boolean) -> Unit,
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
        SkyPresetChips(selectedPreset) {
            dragging = null
            onPreset(it)
        }
        skyCheck?.let { CheckMySkyEntry(it, onCheckMySky) }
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
        StarLegend()
        visibleStarCount?.let { count ->
            Text(
                if (count == 0) {
                    stringResource(Res.string.sky_star_count_few)
                } else {
                    formattedStringResource(Res.string.sky_star_count, count)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        // Disabled rather than hidden at "Everything": there is no limit to lower, but the
        // choice is kept for when there is.
        SwitchRow(
            stringResource(Res.string.sky_dim_horizon),
            stringResource(Res.string.sky_dim_horizon_hint),
            dimTowardHorizon,
            onDimTowardHorizon,
            enabled = shown != null,
        )
        SwitchRow(
            stringResource(Res.string.sky_zoom_reveals),
            stringResource(Res.string.sky_zoom_reveals_hint),
            zoomReveals,
            onZoomReveals,
            enabled = shown != null,
        )
        SwitchRow(
            stringResource(Res.string.sky_star_colors),
            stringResource(Res.string.sky_star_colors_hint),
            starColors,
            onStarColorsChange,
        )
        SwitchRow(
            stringResource(Res.string.sky_bright_star_glow),
            stringResource(Res.string.sky_bright_star_glow_hint),
            firstMagnitudeGlow,
            onFirstMagnitudeGlowChange,
        )
    }
}

@Composable
private fun CheckMySkyEntry(
    availability: SkyCheck.Availability,
    onClick: () -> Unit,
) {
    val ready = availability is SkyCheck.Availability.Ready
    Column(Modifier.fillMaxWidth()) {
        TextButton(onClick = onClick, enabled = ready) {
            Text(stringResource(Res.string.check_my_sky))
        }
        Text(
            stringResource(
                when (availability) {
                    is SkyCheck.Availability.Ready -> Res.string.check_my_sky_hint
                    SkyCheck.Availability.NotDark -> Res.string.check_my_sky_unavailable_light
                    SkyCheck.Availability.NothingUp -> Res.string.check_my_sky_unavailable_stars
                    SkyCheck.Availability.NoLocation ->
                        Res.string.check_my_sky_unavailable_location
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SwitchRow(
    title: String,
    hint: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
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
                title,
                style = MaterialTheme.typography.bodyLarge,
                color =
                    if (enabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.outline
                    },
            )
            Text(
                hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // The row is the toggle; a second clickable here would be a second focus stop.
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

private val LEGEND_MAGNITUDES = 1..6

// Numbers sit quieter than the discs they label.
private const val LEGEND_LABEL_ALPHA = 0.7f

/**
 * Discs at the size and brightness the map draws each magnitude, from the renderer's own ramp so
 * the key cannot drift from the sky. Decorative: the slider already says the number.
 */
@Composable
private fun StarLegend() {
    // Theme colours, so night mode's red scheme carries through to the key.
    val sky = MaterialTheme.colorScheme.surfaceContainerLowest
    val star = MaterialTheme.colorScheme.onSurface
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .padding(vertical = 8.dp)
                .background(sky, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .clearAndSetSemantics {},
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        for (magnitude in LEGEND_MAGNITUDES) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // Room for the biggest disc, so the numbers line up.
                Box(Modifier.size(LEGEND_DISC_BOX), contentAlignment = Alignment.Center) {
                    val diameter = StellarRamps.starSizeDp(magnitude.toDouble()).dp
                    val brightness = StellarRamps.starBrightness(magnitude.toDouble())
                    Box(
                        Modifier.size(diameter)
                            .background(star.copy(alpha = brightness), CircleShape),
                    )
                }
                Text(
                    magnitude.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = star.copy(alpha = LEGEND_LABEL_ALPHA),
                )
            }
        }
    }
}

private val LEGEND_DISC_BOX = 8.dp
