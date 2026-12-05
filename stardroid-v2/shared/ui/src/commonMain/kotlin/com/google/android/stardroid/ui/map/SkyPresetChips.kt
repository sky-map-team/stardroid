/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.map

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Runs a preset's 600 ms drain or fill through the same preview/commit path as a slider drag.
 * [value] is the in-flight limit, or null when idle, so the slider thumb can follow it.
 */
@Stable
internal class PresetAnimator(
    private val scope: CoroutineScope,
    private val onPreview: (Double?) -> Unit,
    private val onCommit: (Double?) -> Unit,
) {
    var value by mutableStateOf<Double?>(null)
        private set
    var target by mutableStateOf<SkyPreset?>(null)
        private set
    private var job: Job? = null

    fun start(
        from: Double,
        preset: SkyPreset,
    ) {
        job?.cancel()
        target = preset
        job =
            scope.launch {
                val progress = Animatable(0f)
                progress.animateTo(1f, tween(SkyPreset.TRANSITION_MILLIS, easing = LinearEasing)) {
                    val v = SkyPreset.transition(from, preset.magnitude, this.value.toDouble())
                    this@PresetAnimator.value = v
                    onPreview(v)
                }
                finish(preset)
            }
    }

    /** A slider drag or a close takes over: stop, without committing the half-way value. */
    fun cancel() {
        job?.cancel()
        job = null
        value = null
        target = null
    }

    /** A close mid-animation lands on the target rather than wherever the frame stopped. */
    fun commitIfRunning() {
        target?.let {
            cancel()
            onCommit(it.magnitude)
        }
    }

    private fun finish(preset: SkyPreset) {
        onCommit(preset.magnitude)
        value = null
        target = null
    }
}

@Composable
internal fun rememberPresetAnimator(
    onPreview: (Double?) -> Unit,
    onCommit: (Double?) -> Unit,
): PresetAnimator {
    val scope = rememberCoroutineScope()
    return remember(scope) { PresetAnimator(scope, onPreview, onCommit) }
}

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
        for (preset in SkyPreset.entries) {
            PresetChip(preset, preset == selected, { onSelect(preset) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun PresetChip(
    preset: SkyPreset,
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
            OrionThumbnail(preset.magnitude)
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

/** Orion as that sky shows it: stars at or brighter than [limit], drawn like the map draws them. */
@Composable
private fun OrionThumbnail(limit: Double) {
    val sky = MaterialTheme.colorScheme.surfaceContainerLowest
    val star = MaterialTheme.colorScheme.onSurface
    Canvas(
        Modifier.fillMaxWidth().height(THUMBNAIL_HEIGHT).background(sky, RoundedCornerShape(8.dp))
            .clearAndSetSemantics {},
    ) {
        for (s in OrionStars.all) {
            if (s.magnitude > limit) continue
            val diameter = StellarRamps.starSizeDp(s.magnitude) * THUMBNAIL_STAR_SCALE
            val brightness = StellarRamps.starBrightness(s.magnitude).coerceIn(0.0f, 1.0f)
            drawCircle(
                color = star.copy(alpha = brightness),
                radius = diameter.dp.toPx() / 2,
                center = Offset(s.x * size.width, s.y * size.height),
            )
        }
    }
}

private val THUMBNAIL_HEIGHT = 56.dp
private const val THUMBNAIL_STAR_SCALE = 0.8f

/** A thumbnail star: [x] and [y] in 0..1 across the box, y down, north up, east left. */
internal class ThumbStar(
    val x: Float,
    val y: Float,
    val magnitude: Double,
)

/**
 * Orion from the catalogue's brighter stars, plotted from RA and Dec on a flat projection: a
 * sketch for the thumbnails, not a chart.
 */
internal object OrionStars {
    private const val RA_MIN = 4.78
    private const val RA_SPAN = 1.45
    private const val DEC_MAX = 11.0
    private const val DEC_SPAN = 22.0

    // RA hours, Dec degrees, magnitude.
    private val catalogue =
        listOf(
            Triple(5.919 to 7.41, "Betelgeuse", 0.5),
            Triple(5.242 to -8.20, "Rigel", 0.13),
            Triple(5.419 to 6.35, "Bellatrix", 1.64),
            Triple(5.533 to -0.30, "Mintaka", 2.23),
            Triple(5.604 to -1.20, "Alnilam", 1.69),
            Triple(5.679 to -1.94, "Alnitak", 1.77),
            Triple(5.796 to -9.67, "Saiph", 2.06),
            Triple(5.585 to 9.93, "Meissa", 3.33),
            Triple(5.408 to -2.40, "Eta", 3.36),
            Triple(5.590 to -5.91, "Iota", 2.77),
            Triple(4.831 to 6.96, "Pi3", 3.19),
            Triple(4.906 to 5.61, "Pi4", 3.69),
            Triple(4.976 to 2.44, "Pi5", 3.72),
            Triple(4.855 to 8.90, "Pi2", 4.36),
            Triple(5.007 to 1.71, "Pi6", 4.47),
            Triple(4.826 to 10.15, "Pi1", 4.65),
            Triple(5.588 to -5.39, "Theta", 4.70),
            Triple(5.582 to -4.84, "42 Ori", 4.59),
        )

    val all: List<ThumbStar> =
        catalogue.map { (pos, _, mag) ->
            ThumbStar(
                x = ((RA_MIN + RA_SPAN - pos.first) / RA_SPAN).toFloat(),
                y = ((DEC_MAX - pos.second) / DEC_SPAN).toFloat(),
                magnitude = mag,
            )
        }
}
