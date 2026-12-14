/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.common

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import java.io.ByteArrayOutputStream

// Consumes [image]: recycled here, as SkyShare does with its captures (audit-2026-08 M5).
internal actual fun encodePng(image: ImageBitmap): ByteArray? {
    val captured = image.asAndroidBitmap()
    // The capture can be a HARDWARE bitmap; copy it to software memory before compressing.
    val software =
        if (captured.config == Bitmap.Config.HARDWARE) {
            captured.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            captured
        }
    return try {
        if (software == null) {
            null
        } else {
            ByteArrayOutputStream().use { out ->
                if (software.compress(
                        Bitmap.CompressFormat.PNG,
                        100,
                        out,
                    )
                ) {
                    out.toByteArray()
                } else {
                    null
                }
            }
        }
    } finally {
        if (software !== captured) software?.recycle()
        captured.recycle()
    }
}
