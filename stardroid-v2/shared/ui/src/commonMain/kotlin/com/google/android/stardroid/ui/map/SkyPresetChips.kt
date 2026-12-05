/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.render.api.StellarRamps
import com.google.android.stardroid.settings.SkyPreset
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.sky_preset_city
import com.google.android.stardroid.ui.resources.sky_preset_country
import com.google.android.stardroid.ui.resources.sky_preset_dark
import com.google.android.stardroid.ui.resources.sky_preset_group
import com.google.android.stardroid.ui.resources.sky_preset_suburb
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SkyPresetChips(
    selected: SkyPreset?,
    onSelect: (SkyPreset) -> Unit,
) {
    val group = stringResource(Res.string.sky_preset_group)
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics {
                contentDescription = group
            },
    ) {
        for ((i, preset) in SkyPreset.entries.withIndex()) {
            val previous = SkyPreset.entries.getOrNull(i - 1)?.magnitude
            PresetChip(
                preset,
                previous,
                preset == selected,
                { onSelect(preset) },
                Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PresetChip(
    preset: SkyPreset,
    previousLimit: Double?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val label = stringResource(preset.labelRes())
    val colors = MaterialTheme.colorScheme
    val outline = if (selected) colors.primary else colors.outlineVariant
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(if (selected) 2.dp else 1.dp, outline),
        modifier =
            modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
        ) {
            OrionThumbnail(preset.magnitude, previousLimit)
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

private fun SkyPreset.labelRes() =
    when (this) {
        SkyPreset.CITY -> Res.string.sky_preset_city
        SkyPreset.SUBURB -> Res.string.sky_preset_suburb
        SkyPreset.COUNTRY -> Res.string.sky_preset_country
        SkyPreset.DARK -> Res.string.sky_preset_dark
    }

/**
 * Orion as that sky shows it: catalogue stars at or brighter than [limit], drawn like the map
 * draws them. Those fainter than [previousLimit], the step below, are tinted: what this sky adds.
 */
@Composable
private fun OrionThumbnail(
    limit: Double,
    previousLimit: Double?,
) {
    val sky = MaterialTheme.colorScheme.surfaceContainerLowest
    val star = MaterialTheme.colorScheme.onSurface
    val added = MaterialTheme.colorScheme.primary
    Canvas(
        Modifier.fillMaxWidth().height(THUMBNAIL_HEIGHT).background(sky, RoundedCornerShape(8.dp))
            .clearAndSetSemantics {},
    ) {
        val data = ORION_STAR_DATA
        for (i in data.indices step 3) {
            val magnitude = data[i + 2].toDouble()
            if (magnitude > limit) break
            val diameter = StellarRamps.starSizeDp(magnitude) * THUMBNAIL_STAR_SCALE
            val radius = maxOf(diameter.dp.toPx() / 2, THUMBNAIL_MIN_RADIUS.toPx())
            val brightness = StellarRamps.starBrightness(magnitude).coerceIn(0.0f, 1.0f)
            val isNew = previousLimit != null && magnitude > previousLimit
            drawCircle(
                color = (if (isNew) added else star).copy(alpha = brightness),
                radius = radius,
                center = Offset(data[i] * size.width, data[i + 1] * size.height),
            )
        }
    }
}

private val THUMBNAIL_HEIGHT = 64.dp
private val THUMBNAIL_MIN_RADIUS = 0.7.dp
private const val THUMBNAIL_STAR_SCALE = 0.9f
