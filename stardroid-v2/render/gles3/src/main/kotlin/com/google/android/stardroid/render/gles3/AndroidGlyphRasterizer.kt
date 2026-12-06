/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.gles3

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import com.google.android.stardroid.render.api.GlyphMetrics
import com.google.android.stardroid.render.api.GlyphRasterizer
import com.google.android.stardroid.render.api.PlacedText
import java.nio.ByteBuffer
import kotlin.math.ceil

/**
 * [GlyphRasterizer] on Android's `Canvas`, one `ALPHA_8` bitmap per atlas page. 
 * Not thread-safe.
 */
class AndroidGlyphRasterizer : GlyphRasterizer {
    private val paint =
        Paint().apply {
            isAntiAlias = true
            typeface = Typeface.SANS_SERIF
            color = WHITE
        }

    override fun measure(
        text: String,
        fontSizePx: Float,
    ): GlyphMetrics {
        paint.textSize = fontSizePx
        return GlyphMetrics(
            widthPx = ceil(paint.measureText(text)).toInt(),
            ascentPx = ceil(-paint.ascent()).toInt(),
            descentPx = ceil(paint.descent()).toInt(),
        )
    }

    override fun rasterizePage(
        widthPx: Int,
        heightPx: Int,
        glyphs: List<PlacedText>,
    ): ByteArray {
        // ALPHA_8 is the one-byte-per-pixel coverage the atlas wants, top row first.
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ALPHA_8)
        bitmap.eraseColor(0)
        val canvas = Canvas(bitmap)
        for (glyph in glyphs) {
            val cell = glyph.cell
            paint.textSize = glyph.fontSizePx
            canvas.save()
            canvas.clipRect(
                cell.u.toFloat(),
                cell.v.toFloat(),
                (cell.u + cell.w).toFloat(),
                (cell.v + cell.h).toFloat(),
            )
            canvas.drawText(
                glyph.text,
                cell.u.toFloat(),
                (cell.v + glyph.ascentPx).toFloat(),
                paint,
            )
            canvas.restore()
        }
        val rowBytes = bitmap.rowBytes
        val rows = ByteArray(rowBytes * heightPx)
        bitmap.copyPixelsToBuffer(ByteBuffer.wrap(rows))
        bitmap.recycle()
        if (rowBytes == widthPx) return rows
        // Defensive: if rows are ever padded past widthPx, keep each row's first widthPx bytes.
        val coverage = ByteArray(widthPx * heightPx)
        for (y in 0 until heightPx) {
            System.arraycopy(rows, y * rowBytes, coverage, y * widthPx, widthPx)
        }
        return coverage
    }

    private companion object {
        const val WHITE = -0x1
    }
}
