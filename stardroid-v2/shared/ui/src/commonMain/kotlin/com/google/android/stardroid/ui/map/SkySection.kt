/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.map

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.google.android.stardroid.ui.resources.dialog_ok_button
import com.google.android.stardroid.ui.resources.layer_param_expand
import com.google.android.stardroid.ui.resources.sky_bright_star_glow
import com.google.android.stardroid.ui.resources.sky_bright_star_glow_hint
import com.google.android.stardroid.ui.resources.sky_dim_horizon
import com.google.android.stardroid.ui.resources.sky_dim_horizon_hint
import com.google.android.stardroid.ui.resources.sky_faintest_star
import com.google.android.stardroid.ui.resources.sky_faintest_star_all
import com.google.android.stardroid.ui.resources.sky_faintest_star_hint
import com.google.android.stardroid.ui.resources.sky_faintest_star_value
import com.google.android.stardroid.ui.resources.sky_magnitude_info_body
import com.google.android.stardroid.ui.resources.sky_magnitude_info_title
import com.google.android.stardroid.ui.resources.sky_star_colors
import com.google.android.stardroid.ui.resources.sky_star_colors_hint
import com.google.android.stardroid.ui.resources.sky_star_count
import com.google.android.stardroid.ui.resources.sky_star_count_few
import com.google.android.stardroid.ui.resources.sky_zoom_reveals
import com.google.android.stardroid.ui.resources.sky_zoom_reveals_hint
import com.google.android.stardroid.ui.theme.disabledContent
import org.jetbrains.compose.resources.stringResource

/** What stays visible of everything but the slider while it is dragged. */
private const val SCRUB_CHROME_ALPHA = 0.1f

/** The sheet's own fill while the slider is dragged, so the map shows through. */
private const val SCRUB_SHEET_ALPHA = 0.12f

@Composable
internal fun scrubChromeAlpha(scrubbing: Boolean): State<Float> =
    animateFloatAsState(
        targetValue = if (scrubbing) SCRUB_CHROME_ALPHA else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "scrubChrome",
    )

@Composable
internal fun scrubSheetAlpha(scrubbing: Boolean): State<Float> =
    animateFloatAsState(
        targetValue = if (scrubbing) SCRUB_SHEET_ALPHA else 1f,
        animationSpec = tween(durationMillis = 250),
        label = "scrubSheet",
    )

/**
 * The Layers sheet's Sky section (sky-legibility.md §1.7): sky-wide controls behind one summary
 * row, collapsed by default so per-layer options stay above the fold.
 */
@Composable
internal fun SkySection(
    faintestStar: Double?,
    selectedPreset: SkyPreset?,
    onPreset: (SkyPreset) -> Unit,
    // Null hides the whole row, for previews that have no location source.
    skyCheck: SkyCheck.Availability? = null,
    onCheckMySky: () -> Unit = {},
    onMagnitudeInfo: () -> Unit = {},
    onPreview: (Double?) -> Unit,
    onCommit: (Double?) -> Unit,
    dimTowardHorizon: Boolean,
    onDimTowardHorizon: (Boolean) -> Unit,
    zoomReveals: Boolean,
    onZoomReveals: (Boolean) -> Unit,
    visibleStarCount: Int? = null,
    // The sheet fades itself and its other rows while true; see LayersSheet.
    scrubbing: Boolean = false,
    onScrubbingChange: (Boolean) -> Unit = {},
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var showInfo by rememberSaveable { mutableStateOf(false) }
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
    val touch = remember { MutableInteractionSource() }
    // A drag only: a tap on the track moves the value without hiding the sheet.
    val dragged by touch.collectIsDraggedAsState()
    val currentOnScrubbingChange by rememberUpdatedState(onScrubbingChange)
    LaunchedEffect(dragged) { currentOnScrubbingChange(dragged) }
    DisposableEffect(Unit) {
        onDispose {
            commitOnLeave()
            currentOnScrubbingChange(false)
        }
    }
    val label = stringResource(Res.string.sky_faintest_star)
    val chrome = scrubChromeAlpha(scrubbing)
    if (showInfo) MagnitudeInfoDialog { showInfo = false }
    val card =
        animateColorAsState(
            if (scrubbing) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                Color.Transparent
            },
            animationSpec = tween(durationMillis = 120),
            label = "scrubCard",
        )
    Column(Modifier.fillMaxWidth()) {
        // The title with its live readout, and the slider under it: the two things that stay
        // visible while dragging, on one solid card.
        Column(
            Modifier
                .fillMaxWidth()
                // Drawn, not laid out: the slider keeps its width as the card fades in.
                .drawBehind {
                    drawRoundRect(
                        card.value,
                        cornerRadius = CornerRadius(12.dp.toPx()),
                    )
                },
        ) {
            SkySummaryRow(
                label,
                valueText,
                expanded,
                onInfo = {
                    showInfo = true
                    onMagnitudeInfo()
                },
                onToggle = { expanded = !expanded },
            )
            if (expanded) {
                FaintestSlider(
                    position = position,
                    label = label,
                    valueText = valueText,
                    touch = touch,
                    onValueChange = {
                        dragging = it
                        onPreview(it.toDouble())
                    },
                    onValueChangeFinished = {
                        dragging?.let { onCommit(it.toDouble()) }
                        dragging = null
                    },
                )
            }
        }
        if (!expanded) return@Column
        Box(Modifier.graphicsLayer { alpha = chrome.value }) {
            SkyPresetChips(selectedPreset) {
                dragging = null
                onPreset(it)
            }
        }
        Column(Modifier.graphicsLayer { alpha = chrome.value }) {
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
            skyCheck?.let { CheckMySkyEntry(it, onCheckMySky) }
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
        }
    }
}

@Composable
private fun FaintestSlider(
    position: Float,
    label: String,
    valueText: String,
    touch: MutableInteractionSource,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Slider(
            value = position,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            interactionSource = touch,
            valueRange =
                SkySettings.MIN_FAINTEST_STAR.toFloat()..SkySettings.MAX_FAINTEST_STAR.toFloat(),
            modifier =
                Modifier.fillMaxWidth().semantics {
                    contentDescription = label
                    stateDescription = valueText
                },
        )
        Text(
            stringResource(Res.string.sky_faintest_star_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(bottom = 4.dp),
        )
    }
}

@Composable
private fun MagnitudeInfoDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.sky_magnitude_info_title)) },
        text = { Text(stringResource(Res.string.sky_magnitude_info_body)) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.dialog_ok_button)) }
        },
    )
}

@Composable
private fun SkySummaryRow(
    label: String,
    valueText: String,
    expanded: Boolean,
    onInfo: () -> Unit,
    onToggle: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onToggle)
                .heightIn(min = 48.dp)
                .padding(vertical = 4.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            valueText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (expanded) {
            IconButton(onClick = onInfo, modifier = Modifier.size(40.dp)) {
                Icon(
                    Icons.Outlined.Info,
                    contentDescription = stringResource(Res.string.sky_magnitude_info_title),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Icon(
            imageVector =
                if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            contentDescription =
                formattedStringResource(
                    Res.string.layer_param_expand,
                    stringResource(Res.string.sky_faintest_star),
                ),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The button and its reason read as one unit: the same dimming when it cannot run. */
@Composable
private fun CheckMySkyEntry(
    availability: SkyCheck.Availability,
    onClick: () -> Unit,
) {
    val ready = availability is SkyCheck.Availability.Ready
    val colors = MaterialTheme.colorScheme
    val reasonColor = if (ready) colors.onSurfaceVariant else colors.disabledContent
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        TextButton(
            onClick = onClick,
            enabled = ready,
            contentPadding = PaddingValues(0.dp),
        ) {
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
            color = reasonColor,
        )
    }
}

@Composable
internal fun StarsLayerOptions(
    starColors: Boolean,
    onStarColorsChange: (Boolean) -> Unit,
    firstMagnitudeGlow: Boolean,
    onFirstMagnitudeGlowChange: (Boolean) -> Unit,
    enabled: Boolean,
) {
    SwitchRow(
        stringResource(Res.string.sky_star_colors),
        stringResource(Res.string.sky_star_colors_hint),
        starColors,
        onStarColorsChange,
        enabled,
    )
    SwitchRow(
        stringResource(Res.string.sky_bright_star_glow),
        stringResource(Res.string.sky_bright_star_glow_hint),
        firstMagnitudeGlow,
        onFirstMagnitudeGlowChange,
        enabled,
    )
}

@Composable
private fun SwitchRow(
    title: String,
    hint: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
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
                color = if (enabled) colors.onSurface else colors.disabledContent,
            )
            Text(
                hint,
                style = MaterialTheme.typography.bodySmall,
                color = if (enabled) colors.onSurfaceVariant else colors.disabledContent,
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
                // Room for the biggest disc (magnitude 1), so the numbers line up.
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
