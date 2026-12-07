/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.objectinfo

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.catalog.ObjectInfo
import com.google.android.stardroid.catalog.TypeCode
import com.google.android.stardroid.render.api.Rgba
import com.google.android.stardroid.render.api.StellarRamps
import com.google.android.stardroid.ui.common.rememberCelestialImage
import com.google.android.stardroid.ui.theme.NightPhotoTint
import org.jetbrains.compose.resources.painterResource

/** The card's full-bleed top: the photo with the title on its faded foot, or a plain band. */
@Composable
internal fun ObjectInfoHeader(
    info: ObjectInfo,
    nightMode: Boolean,
    onImageTap: (ObjectInfo) -> Unit,
) {
    val imageRef = info.imageRef
    if (imageRef != null && headerStyle(info) == CardHeaderStyle.PHOTO) {
        PhotoHeader(info, imageRef, nightMode, onTap = { onImageTap(info) })
    } else {
        BandHeader(info, nightMode)
    }
}

@Composable
private fun PhotoHeader(
    info: ObjectInfo,
    imageRef: String,
    nightMode: Boolean,
    onTap: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val fade = colors.surfaceContainerHigh
    val image = rememberCelestialImage(imageRef)
    // A min height rather than a fixed one, so a title wrapped at a large font scale grows the
    // header instead of being clipped.
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = photoHeaderHeight())
            .then(if (image != null) Modifier.clickable(onClick = onTap) else Modifier),
    ) {
        image?.let { image ->
            Image(
                bitmap = image,
                contentDescription = info.name,
                contentScale = ContentScale.Crop,
                colorFilter =
                    if (nightMode) {
                        ColorFilter.tint(NightPhotoTint, BlendMode.Modulate)
                    } else {
                        null
                    },
                modifier = Modifier.matchParentSize(),
            )
        }
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    FADE_START to fade.copy(alpha = 0f),
                    FADE_MID to fade.copy(alpha = FADE_MID_ALPHA),
                    1f to fade,
                ),
            ),
        )
        HeaderTitle(
            info,
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 20.dp, end = 20.dp, top = 56.dp, bottom = 2.dp),
            overPhoto = true,
        )
    }
}

/** Band for cards with no photo, or whose image is a chart (see [headerStyle]). */
@Composable
private fun BandHeader(
    info: ObjectInfo,
    nightMode: Boolean,
) {
    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = BAND_HEIGHT)
                .clipToBounds()
                .background(MaterialTheme.colorScheme.surfaceContainer),
        ) {
            if (BAND_ART) BandArt(info, nightMode)
            HeaderTitle(
                info,
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 14.dp),
                overPhoto = false,
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** A faint kind icon, or for stars a glow in the star's B-V colour, at the band's right. */
@Composable
private fun BoxScope.BandArt(
    info: ObjectInfo,
    nightMode: Boolean,
) {
    if (info.type.isA(TypeCode("star"))) {
        val color =
            if (nightMode) {
                MaterialTheme.colorScheme.onSurface
            } else {
                info.colorIndex?.let(StellarRamps::colorForIndex)?.toColor() ?: Color.White
            }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = GLOW_TOP, end = GLOW_END)
                .size(GLOW_SIZE)
                .background(
                    Brush.radialGradient(
                        0f to lerp(Color.White, color, GLOW_CORE_TINT),
                        GLOW_MID to color,
                        GLOW_EDGE to color.copy(alpha = 0f),
                    ),
                    CircleShape,
                ),
        )
    } else {
        kindIcon(info.type)?.let {
            Icon(
                painter = painterResource(it),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary.copy(alpha = ICON_ALPHA),
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = ICON_TOP, end = ICON_END)
                        .size(ICON_SIZE),
            )
        }
    }
}

private fun Rgba.toColor() = Color(r, g, b, a)

@Composable
private fun HeaderTitle(
    info: ObjectInfo,
    modifier: Modifier,
    overPhoto: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val shadow =
        if (!overPhoto) {
            null
        } else {
            with(density) {
                Shadow(
                    color = colors.surfaceContainerLowest.copy(alpha = SHADOW_ALPHA),
                    offset = Offset(0f, 1.dp.toPx()),
                    blurRadius = 4.dp.toPx(),
                )
            }
        }
    Column(modifier) {
        if (showKindLabel(info)) KindRow(info)
        Text(
            info.name,
            style = MaterialTheme.typography.headlineMedium.copy(shadow = shadow),
            color = colors.onSurface,
            modifier = Modifier.semantics { heading() },
        )
    }
}

/** Shorter on a landscape phone, so the header doesn't fill the dialog. */
@Composable
private fun photoHeaderHeight(): Dp {
    val windowHeight =
        with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    return if (windowHeight < SHORT_WINDOW) PHOTO_HEIGHT_SHORT else PHOTO_HEIGHT
}

private val PHOTO_HEIGHT = 220.dp
private val PHOTO_HEIGHT_SHORT = 140.dp
private val SHORT_WINDOW = 480.dp
private val BAND_HEIGHT = 150.dp

// Design doc section 8: large band art (true) against the compact band (false). Pending the
// device check; the losing branch is then deleted.
private const val BAND_ART = true
private val ICON_SIZE = 112.dp
private val ICON_TOP = 18.dp
private val ICON_END = 20.dp
private const val ICON_ALPHA = 0.45f
private val GLOW_SIZE = 84.dp
private val GLOW_TOP = 26.dp
private val GLOW_END = 36.dp
private const val GLOW_CORE_TINT = 0.15f
private const val GLOW_MID = 0.28f
private const val GLOW_EDGE = 0.7f

// The mockup's fade: clear photo for the top 30%, nearly card colour by 72%.
private const val FADE_START = 0.3f
private const val FADE_MID = 0.72f
private const val FADE_MID_ALPHA = 0.88f
private const val SHADOW_ALPHA = 0.8f
