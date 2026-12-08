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

internal val NakedEyeIcon: ImageVector by lazy {
    strokeIcon(
        "NakedEye",
        2f,
        "M2 12s3.5-6 10-6 10 6 10 6-3.5 6-10 6S2 12 2 12z",
        "M9.5 12a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0",
    )
}

internal val BinocularsIcon: ImageVector by lazy {
    strokeIcon(
        "Binoculars",
        2f,
        "M2.5 15a4 4 0 1 0 8 0a4 4 0 1 0 -8 0",
        "M13.5 15a4 4 0 1 0 8 0a4 4 0 1 0 -8 0",
        "M10.5 15h3M5 11l2-6h3l1 4M19 11l-2-6h-3l-1 4",
    )
}

internal val TelescopeIcon: ImageVector by lazy {
    strokeIcon(
        "Telescope",
        2f,
        "M3 13l12-6 2 4-12 6z",
        "M15 7l2.5-1.2 2 4L17 11",
        "M10 15l-3 6M10 15l3 6",
    )
}

internal val BrightMoonIcon: ImageVector by lazy {
    strokeIcon("BrightMoon", 2f, "M5 12a7 7 0 1 0 14 0a7 7 0 1 0 -14 0")
}

internal val StarIcon: ImageVector by lazy {
    ImageVector
        .Builder(
            name = "Star",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData =
                addPathNodes(
                    "M12 3l2.6 5.6 6 .6-4.5 4 1.3 6L12 16.2 6.6 19.2l1.3-6-4.5-4 6-.6z",
                ),
            fill = SolidColor(Color.Black),
        ).build()
}
