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

// Tonight sheet icons (tonight-sheet-redesign.md 4.6): the bundled icon set lacks these glyphs.
// Tinted by `Icon(tint = ...)`, so the colour here is a placeholder.

private fun strokeIcon(
    name: String,
    strokeWidth: Float,
    vararg paths: String,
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

/** A crosshair: a circle with four ticks. */
val FindIcon: ImageVector by lazy {
    strokeIcon(
        "Find",
        2f,
        "M6 12a6 6 0 1 0 12 0a6 6 0 1 0 -12 0",
        "M12 2v4M12 18v4M2 12h4M18 12h4",
    )
}

internal val SunsetIcon: ImageVector by lazy {
    strokeIcon(
        "Sunset",
        1.8f,
        "M3 19h18",
        "M7 19a5 5 0 0 1 10 0",
        "M12 4v7",
        "M9.5 8.5 12 11l2.5-2.5",
    )
}

internal val SunriseIcon: ImageVector by lazy {
    strokeIcon(
        "Sunrise",
        1.8f,
        "M3 19h18",
        "M7 19a5 5 0 0 1 10 0",
        "M12 11V4",
        "M9.5 6.5 12 4l2.5 2.5",
    )
}

internal val DarkSkyIcon: ImageVector by lazy {
    strokeIcon(
        "DarkSky",
        1.8f,
        "M19 14.5A7.5 7.5 0 0 1 9.5 5a7.5 7.5 0 1 0 9.5 9.5z",
        "M18 3v4M16 5h4",
    )
}
