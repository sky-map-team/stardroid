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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.catalog.LayerKind
import com.google.android.stardroid.catalog.ObjectInfo
import com.google.android.stardroid.catalog.TypeCode
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.render.api.StellarRamps
import com.google.android.stardroid.ui.common.rememberCelestialImage
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.ic_bookmark
import com.google.android.stardroid.ui.resources.ic_bookmark_filled
import com.google.android.stardroid.ui.resources.object_info_save
import com.google.android.stardroid.ui.resources.object_info_unsave
import com.google.android.stardroid.ui.theme.nightPhotoFilter
import com.google.android.stardroid.ui.theme.toComposeColor
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * The card's full-bleed top: the photo with the title on its faded foot, or a plain band. The
 * title row ends in the [bookmark] button when there is one (search.md, decision 9).
 */
@Composable
internal fun ObjectInfoHeader(
    info: ObjectInfo,
    live: CardLive?,
    nightMode: Boolean,
    onImageTap: (ObjectInfo) -> Unit,
    bookmark: Bookmark?,
) {
    val imageRef = info.imageRef
    if (imageRef != null && headerStyle(info) == CardHeaderStyle.PHOTO) {
        PhotoHeader(info, imageRef, nightMode, bookmark, onTap = { onImageTap(info) })
    } else {
        BandHeader(info, live, nightMode, bookmark)
    }
}

/** Whether the card's object is in Saved, and the header button that adds or removes it. */
data class Bookmark(
    val saved: Boolean,
    val onToggle: () -> Unit,
)

@Composable
private fun PhotoHeader(
    info: ObjectInfo,
    imageRef: String,
    nightMode: Boolean,
    bookmark: Bookmark?,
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
                // The title already names it.
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = nightPhotoFilter(nightMode),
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
                .padding(
                    start = 20.dp,
                    end = titleEndPadding(bookmark),
                    top = 56.dp,
                    bottom = 2.dp,
                ),
            overPhoto = true,
            bookmark = bookmark,
        )
    }
}

/**
 * Band for cards with no photo, or whose image is a chart (see [headerStyle]). It is tall only
 * when it has art specific to the object: a star's glow or a constellation's figure.
 */
@Composable
private fun BandHeader(
    info: ObjectInfo,
    live: CardLive?,
    nightMode: Boolean,
    bookmark: Bookmark?,
) {
    val art = bandArt(info, live)
    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .then(if (art == BandArt.NONE) Modifier else Modifier.heightIn(min = BAND_HEIGHT))
                .clipToBounds()
                .background(MaterialTheme.colorScheme.surfaceContainer),
        ) {
            when (art) {
                BandArt.STAR_GLOW -> StarGlow(info, nightMode)
                BandArt.FIGURE ->
                    FigureSketch(
                        live?.figure.orEmpty(),
                        clearOfButton = bookmark != null,
                    )
                BandArt.NONE -> Unit
            }
            HeaderTitle(
                info,
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(
                        start = 20.dp,
                        end = titleEndPadding(bookmark),
                        top = 20.dp,
                        bottom = 14.dp,
                    ),
                overPhoto = false,
                bookmark = bookmark,
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

private enum class BandArt { NONE, STAR_GLOW, FIGURE }

// A constellation keeps the tall band while its figure loads (live is null until then), so the
// card doesn't jump when it arrives.
private fun bandArt(
    info: ObjectInfo,
    live: CardLive?,
): BandArt =
    when {
        info.type.isA(TypeCode("star")) -> BandArt.STAR_GLOW
        info.layerKind == LayerKind.CONSTELLATIONS && (live == null || live.figure.isNotEmpty()) ->
            BandArt.FIGURE
        else -> BandArt.NONE
    }

/** A glow in the star's B-V colour at the band's right. */
@Composable
private fun BoxScope.StarGlow(
    info: ObjectInfo,
    nightMode: Boolean,
) {
    val color =
        if (nightMode) {
            MaterialTheme.colorScheme.onSurface
        } else {
            info.colorIndex?.let(StellarRamps::colorForIndex)?.toComposeColor() ?: Color.White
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
}

/**
 * The constellation's stick figure at the band's right, oriented as on the sky. Decorative. It
 * reaches down past the title row's top, so it steps left of the bookmark when [clearOfButton].
 */
@Composable
private fun BoxScope.FigureSketch(
    strokes: List<List<RaDec>>,
    clearOfButton: Boolean,
) {
    val color = MaterialTheme.colorScheme.secondary
    Spacer(
        Modifier
            .align(Alignment.TopEnd)
            .padding(top = FIGURE_TOP, end = if (clearOfButton) FIGURE_END_CLEAR else FIGURE_END)
            .size(FIGURE_SIZE)
            // One translucent layer, so crossing lines and the vertex dots don't stack alpha.
            .graphicsLayer { alpha = FIGURE_ALPHA }
            .drawWithCache {
                val sketch = sketchFigure(strokes, size.minDimension, FIGURE_INSET.toPx())
                val lineWidth = FIGURE_LINE_WIDTH.toPx()
                val dotRadius = FIGURE_DOT_RADIUS.toPx()
                onDrawBehind {
                    for (stroke in sketch) {
                        stroke.zipWithNext { from, to ->
                            drawLine(color, from, to, lineWidth, StrokeCap.Round)
                        }
                        for (vertex in stroke) drawCircle(color, dotRadius, vertex)
                    }
                }
            },
    )
}

@Composable
private fun HeaderTitle(
    info: ObjectInfo,
    modifier: Modifier,
    overPhoto: Boolean,
    bookmark: Bookmark?,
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
        KindRow(info)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                info.name,
                style = MaterialTheme.typography.headlineMedium.copy(shadow = shadow),
                color = colors.onSurface,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            bookmark?.let { BookmarkButton(it) }
        }
    }
}

/** Outlined when the object isn't saved, filled in the accent colour when it is. */
@Composable
private fun BookmarkButton(bookmark: Bookmark) {
    val colors = MaterialTheme.colorScheme
    val saved = bookmark.saved
    IconButton(onClick = bookmark.onToggle) {
        Icon(
            painter =
                painterResource(
                    if (saved) Res.drawable.ic_bookmark_filled else Res.drawable.ic_bookmark,
                ),
            contentDescription =
                stringResource(
                    if (saved) Res.string.object_info_unsave else Res.string.object_info_save,
                ),
            tint = if (saved) colors.primary else colors.onSurface,
        )
    }
}

// The button's own inset then puts the glyph 20 dp from the card's edge, where the text column
// ends.
private fun titleEndPadding(bookmark: Bookmark?): Dp = if (bookmark == null) 20.dp else 8.dp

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

private val FIGURE_SIZE = 112.dp
private val FIGURE_TOP = 18.dp
private val FIGURE_END = 20.dp

// Left of the bookmark glyph (whose left edge is 44 dp from the card's edge), with a gap.
private val FIGURE_END_CLEAR = 56.dp
private const val FIGURE_ALPHA = 0.6f
private val FIGURE_LINE_WIDTH = 1.5.dp
private val FIGURE_DOT_RADIUS = 2.dp

// Clears the dots and the round line caps at the box's edges.
private val FIGURE_INSET = 3.dp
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
