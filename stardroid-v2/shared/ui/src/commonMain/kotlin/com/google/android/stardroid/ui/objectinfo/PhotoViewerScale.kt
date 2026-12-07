/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.objectinfo

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.max
import kotlin.math.min

// Scales in ImageExpandOverlay are relative to ContentScale.Fit: 1 shows the whole photo.
internal const val MIN_PHOTO_SCALE = 1f
internal const val MAX_PHOTO_SCALE = 8f

// Below this share of the photo visible in either dimension, open at fit instead of filled.
internal const val MIN_FILL_VISIBLE_FRACTION = 0.7f

private fun Size.isUsable() = width > 0f && height > 0f

private fun fitFactor(
    container: Size,
    image: Size,
) = min(container.width / image.width, container.height / image.height)

private fun coverFactor(
    container: Size,
    image: Size,
) = max(container.width / image.width, container.height / image.height)

/** The photo's size at scale 1, fitted inside [container]. */
internal fun fittedPhotoSize(
    container: Size,
    image: Size,
): Size {
    if (!container.isUsable() || !image.isUsable()) return Size.Zero
    val factor = fitFactor(container, image)
    return Size(image.width * factor, image.height * factor)
}

/** The share of the photo, in its cropped dimension, that stays on screen when it fills. */
internal fun fillVisibleFraction(
    container: Size,
    image: Size,
): Float =
    if (!container.isUsable() || !image.isUsable()) {
        1f
    } else {
        fitFactor(container, image) / coverFactor(container, image)
    }

/** The scale the viewer opens at: filling the screen, unless that would crop too much. */
internal fun initialPhotoScale(
    container: Size,
    image: Size?,
): Float {
    if (image == null || !container.isUsable() || !image.isUsable()) return MIN_PHOTO_SCALE
    val visible = fillVisibleFraction(container, image)
    if (visible < MIN_FILL_VISIBLE_FRACTION) return MIN_PHOTO_SCALE
    return (1f / visible).coerceIn(MIN_PHOTO_SCALE, MAX_PHOTO_SCALE)
}

/** How far the photo may pan from centre on each axis without uncovering its own edge. */
internal fun maxPhotoPan(
    container: Size,
    image: Size,
    scale: Float,
): Offset {
    val fitted = fittedPhotoSize(container, image)
    if (fitted == Size.Zero) return Offset.Zero
    return Offset(
        x = (scale * fitted.width - container.width).coerceAtLeast(0f) / 2f,
        y = (scale * fitted.height - container.height).coerceAtLeast(0f) / 2f,
    )
}

internal fun clampPhotoPan(
    offset: Offset,
    maxPan: Offset,
) = Offset(
    x = offset.x.coerceIn(-maxPan.x, maxPan.x),
    y = offset.y.coerceIn(-maxPan.y, maxPan.y),
)

/** Where the photo is drawn in the container, scaled about the centre and then offset. */
internal fun displayedPhotoRect(
    container: Size,
    image: Size,
    scale: Float,
    offset: Offset,
): Rect {
    val fitted = fittedPhotoSize(container, image)
    val center = Offset(container.width / 2f + offset.x, container.height / 2f + offset.y)
    return Rect(
        offset = center - Offset(scale * fitted.width / 2f, scale * fitted.height / 2f),
        size = fitted * scale,
    )
}

/**
 * How strongly to feather a photo edge [inset] px inside the screen. It ramps up over the first
 * [featherPx] so the fade grows in as a bar opens instead of popping in at full strength.
 */
internal fun edgeFeatherAlpha(
    inset: Float,
    featherPx: Float,
): Float = if (featherPx <= 0f) 0f else (inset / featherPx).coerceIn(0f, 1f)
