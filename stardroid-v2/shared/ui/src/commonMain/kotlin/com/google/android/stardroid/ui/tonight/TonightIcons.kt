/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

// Drawn here because material-icons-core has none of them (D151 §4.6). Black strokes, tinted by
// Icon(tint = ...).

internal val SunsetIcon: ImageVector by lazy {
    strokedIcon(
        "Sunset",
        "M3 19h18",
        "M7 19a5 5 0 0 1 10 0",
        "M12 4v7",
        "M9.5 8.5 12 11l2.5-2.5",
    )
}

internal val SunriseIcon: ImageVector by lazy {
    strokedIcon(
        "Sunrise",
        "M3 19h18",
        "M7 19a5 5 0 0 1 10 0",
        "M12 11V4",
        "M9.5 6.5 12 4l2.5 2.5",
    )
}

internal val DarkSkyIcon: ImageVector by lazy {
    strokedIcon(
        "DarkSky",
        "M19 14.5A7.5 7.5 0 0 1 9.5 5a7.5 7.5 0 1 0 9.5 9.5z",
        "M18 3v4M16 5h4",
    )
}

private fun strokedIcon(
    name: String,
    vararg paths: String,
    strokeWidth: Float = 1.8f,
): ImageVector =
    ImageVector
        .Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            paths.forEach {
                addPath(
                    pathData = addPathNodes(it),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = strokeWidth,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
