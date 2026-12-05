/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.render.api.StellarRamps

/** A catalogue star drawn at the map's size and brightness; returns the radius drawn, in px. */
internal fun DrawScope.drawCatalogueStar(
    magnitude: Double,
    center: Offset,
    color: Color,
    scale: Float = 1f,
    minRadius: Dp = 0.dp,
): Float {
    val radius = maxOf(StellarRamps.starSizeDp(magnitude).dp.toPx() * scale / 2f, minRadius.toPx())
    drawCircle(color.copy(alpha = StellarRamps.starBrightness(magnitude)), radius, center)
    return radius
}
