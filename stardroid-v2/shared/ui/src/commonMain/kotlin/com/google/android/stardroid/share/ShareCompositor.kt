/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.share

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Draws every shared sky image, for both apps (camera-ar-launch.md §4.5), so the two can't
 * drift: map-only over black, the AR overlay and side-by-side layouts, and the strips under
 * them. Top to bottom: picture, time label, brand footer (D110), debug stamp. The stamp is last
 * so that cropping it off leaves the footer intact.
 *
 * Bitmaps passed in stay the caller's. Call from the main thread, which measures and paints the
 * text (Skia's font collection isn't thread-safe); the images are drawn on a background one.
 */
class ShareCompositor(
    private val textMeasurer: TextMeasurer,
) {
    /** @param timeLabel when the drawn sky is, while time travelling. */
    suspend fun mapOnly(
        map: ImageBitmap,
        branding: ShareBranding,
        timeLabel: String? = null,
    ): ImageBitmap =
        compose(
            map.width,
            map.height,
            measureStrips(map.width, map, branding, timeLabel, stampLines = null),
        ) { drawWhole(map) }

    /**
     * @param cameraDim how dark to make the camera still: 0 is as shot, 1 black.
     * @param timeLabel when the drawn sky is, while time travelling: the camera's is the present.
     * @param stampLines debug text for the bottom of the picture.
     */
    suspend fun arLayouts(
        map: ImageBitmap,
        still: ImageBitmap,
        cameraDim: Double,
        branding: ShareBranding,
        timeLabel: String? = null,
        stampLines: List<String>? = null,
    ): ShareLayouts {
        val gap = (map.width * SIDE_BY_SIDE_GAP_FRACTION).toInt()
        val pairWidth = map.width * 2 + gap
        return ShareLayouts(
            overlay =
                compose(
                    map.width,
                    map.height,
                    measureStrips(map.width, map, branding, timeLabel, stampLines),
                ) {
                    drawCamera(still, map.width, map.height, cameraDim)
                    drawWhole(map)
                },
            sideBySide =
                compose(
                    pairWidth,
                    map.height,
                    measureStrips(pairWidth, map, branding, timeLabel, stampLines),
                ) {
                    drawCamera(still, map.width, map.height, cameraDim)
                    drawWhole(map, left = map.width + gap)
                },
        )
    }

    /** What goes under the picture. Positions are in the whole image. */
    private class Strips(
        val height: Int,
        val footerTop: Int,
        val footerHeight: Int,
        val icon: ImageBitmap?,
        val iconInset: Int,
        val iconSize: Int,
        val lines: List<PlacedLine>,
    )

    private class PlacedLine(
        val layout: TextLayoutResult,
        val topLeft: Offset,
    )

    private suspend fun compose(
        width: Int,
        pictureHeight: Int,
        strips: Strips,
        drawPicture: DrawScope.() -> Unit,
    ): ImageBitmap {
        val image =
            withContext(Dispatchers.Default) {
                ImageBitmap(width, pictureHeight + strips.height).also { bitmap ->
                    drawInto(bitmap) {
                        drawRect(Color.Black)
                        drawPicture()
                        drawFooterBackground(strips)
                    }
                }
            }
        drawInto(image) { strips.lines.forEach { drawText(it.layout, topLeft = it.topLeft) } }
        return image
    }

    private fun DrawScope.drawFooterBackground(strips: Strips) {
        drawRect(
            FOOTER_BACKGROUND,
            topLeft = Offset(0f, strips.footerTop.toFloat()),
            size = Size(size.width, strips.footerHeight.toFloat()),
        )
        strips.icon?.let { icon ->
            drawImage(
                icon,
                dstOffset = IntOffset(strips.iconInset, strips.footerTop + strips.iconInset),
                dstSize = IntSize(strips.iconSize, strips.iconSize),
                filterQuality = FilterQuality.Low,
            )
        }
    }

    // The label and stamp are sized to one map column, so both AR layouts read alike.
    private fun measureStrips(
        width: Int,
        map: ImageBitmap,
        branding: ShareBranding,
        timeLabel: String?,
        stampLines: List<String>?,
    ): Strips {
        val lines = mutableListOf<PlacedLine>()
        var bottom = map.height
        if (timeLabel != null) {
            bottom += placeTimeLabel(timeLabel, width, map, lines)
        }

        // The side-by-side layout is twice as wide, so the footer follows the shorter side.
        val footerTop = bottom
        val footerHeight =
            (minOf(width, footerTop) * FOOTER_HEIGHT_FRACTION).toInt().coerceAtLeast(1)
        val padding = footerHeight * PADDING_FRACTION
        val iconSize = footerHeight - 2 * padding
        val textLeft = if (branding.icon == null) padding else padding + iconSize + padding
        placeFooterText(branding, width, footerTop, footerHeight, textLeft, lines)
        bottom += footerHeight

        if (!stampLines.isNullOrEmpty()) {
            bottom += placeStamp(stampLines, map.width, bottom, lines)
        }
        return Strips(
            height = bottom - map.height,
            footerTop = footerTop,
            footerHeight = footerHeight,
            icon = branding.icon,
            iconInset = padding.toInt(),
            iconSize = iconSize.toInt(),
            lines = lines,
        )
    }

    /** Returns the strip's height. */
    private fun placeTimeLabel(
        label: String,
        width: Int,
        map: ImageBitmap,
        lines: MutableList<PlacedLine>,
    ): Int {
        var size = minOf(map.width, map.height) * TIME_LABEL_FRACTION

        fun layout() = measure(label, size, TITLE_COLOR, weight = FontWeight.Bold)
        size *= shrinkToFit(layout().size.width, width - 2 * size)
        val text = layout()
        val left = (width - text.size.width) / 2f
        lines += placed(text, left, map.height + size * TIME_LABEL_BASELINE)
        return (size * 2).toInt()
    }

    private fun placeFooterText(
        branding: ShareBranding,
        width: Int,
        top: Int,
        height: Int,
        left: Float,
        lines: MutableList<PlacedLine>,
    ) {
        val padding = height * PADDING_FRACTION
        val titleSize = height * TITLE_FRACTION
        var bodySize = height * BODY_FRACTION

        fun body(text: String) = measure(text, bodySize, BODY_COLOR)
        val widest = maxOf(body(branding.invitation).size.width, body(branding.link).size.width)
        bodySize *= shrinkToFit(widest, width - left - padding)

        val title = measure(branding.appName, titleSize, TITLE_COLOR, weight = FontWeight.Bold)
        val titleBaseline = top + padding + titleSize
        val invitationBaseline = titleBaseline + bodySize * FOOTER_LINE_SPACING
        val linkBaseline = invitationBaseline + bodySize * FOOTER_LINE_SPACING
        lines += placed(title, left, titleBaseline)
        lines += placed(body(branding.invitation), left, invitationBaseline)
        lines += placed(body(branding.link), left, linkBaseline)
    }

    // TODO(ar-debug-stamp): temporary, with the share "Debug stamp" switch.

    /** Returns the strip's height. */
    private fun placeStamp(
        stampLines: List<String>,
        columnWidth: Int,
        top: Int,
        lines: MutableList<PlacedLine>,
    ): Int {
        val widest = stampLines.maxOf { it.length }.coerceAtLeast(1)
        val size = columnWidth * STAMP_WIDTH_FRACTION / (widest * MONOSPACE_ADVANCE)
        val lineHeight = size * STAMP_LINE_SPACING
        val padding = size * STAMP_PADDING
        stampLines.forEachIndexed { index, line ->
            val baseline = top + padding + lineHeight * (index + 1) - size * STAMP_DESCENT
            val text = measure(line, size, STAMP_COLOR, FontFamily.Monospace)
            lines += placed(text, padding, baseline)
        }
        return (padding * 2 + lineHeight * stampLines.size).toInt()
    }

    private fun shrinkToFit(
        width: Int,
        available: Float,
    ): Float = if (width > available) available / width else 1f

    private fun placed(
        layout: TextLayoutResult,
        left: Float,
        baseline: Float,
    ) = PlacedLine(layout, Offset(left, baseline - layout.firstBaseline))

    // Each line reads in its own language's direction, though the strips are laid out LTR.
    private fun measure(
        text: String,
        size: Float,
        color: Color,
        family: FontFamily = FontFamily.SansSerif,
        weight: FontWeight = FontWeight.Normal,
    ): TextLayoutResult =
        textMeasurer.measure(
            text,
            TextStyle(
                color = color,
                fontFamily = family,
                fontWeight = weight,
                fontSize = size.sp,
                textDirection = TextDirection.Content,
            ),
            softWrap = false,
            maxLines = 1,
        )

    // Cropped as the preview was, so the still shows what was behind the map.
    private fun DrawScope.drawCamera(
        still: ImageBitmap,
        width: Int,
        height: Int,
        dim: Double,
    ) {
        val crop = centerCrop(still.width, still.height, width.toDouble() / height)
        drawImage(
            still,
            srcOffset = IntOffset(crop.left, crop.top),
            srcSize = IntSize(crop.width, crop.height),
            dstSize = IntSize(width, height),
            filterQuality = FilterQuality.Low,
        )
        drawRect(
            Color.Black.copy(alpha = dim.coerceIn(0.0, 1.0).toFloat()),
            size = Size(width.toFloat(), height.toFloat()),
        )
    }

    private companion object {
        /** The seam between the two side-by-side columns, as a fraction of one column. */
        const val SIDE_BY_SIDE_GAP_FRACTION = 0.008

        /** Footer strip height as a fraction of the image's short side. */
        const val FOOTER_HEIGHT_FRACTION = 0.16

        // Of the footer's height.
        const val PADDING_FRACTION = 0.18f
        const val TITLE_FRACTION = 0.30f
        const val BODY_FRACTION = 0.17f

        // Of the text's size.
        const val FOOTER_LINE_SPACING = 1.4f
        const val TIME_LABEL_BASELINE = 1.35f
        const val STAMP_LINE_SPACING = 1.3f
        const val STAMP_PADDING = 0.6f
        const val STAMP_DESCENT = 0.25f

        /** Time label text size as a fraction of the map column's short side. */
        const val TIME_LABEL_FRACTION = 0.042f

        /** How much of the map column the stamp's longest line fills. */
        const val STAMP_WIDTH_FRACTION = 0.9f

        /** A monospace glyph's width in ems, roughly. */
        const val MONOSPACE_ADVANCE = 0.6f

        val FOOTER_BACKGROUND = Color(0xFF131720)
        val TITLE_COLOR = Color(0xFFF2B04A)
        val BODY_COLOR = Color(0xFF93A0B4)
        val STAMP_COLOR = Color(0xFFB8C4D0)
    }
}

/** A [ShareCompositor] measuring in pixels, whatever the screen's density or font scale. */
@Composable
fun rememberShareCompositor(): ShareCompositor {
    val fonts = LocalFontFamilyResolver.current
    return remember(fonts) {
        ShareCompositor(TextMeasurer(fonts, Density(1f), LayoutDirection.Ltr, cacheSize = 0))
    }
}

private fun DrawScope.drawWhole(
    image: ImageBitmap,
    left: Int = 0,
) = drawImage(
    image,
    dstOffset = IntOffset(left, 0),
    dstSize = IntSize(image.width, image.height),
)

private fun drawInto(
    image: ImageBitmap,
    draw: DrawScope.() -> Unit,
) {
    val size = Size(image.width.toFloat(), image.height.toFloat())
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), size, draw)
}
