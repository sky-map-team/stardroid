/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.common

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

internal actual fun encodePng(image: ImageBitmap): ByteArray? {
    // The capture is ours alone (SkyShare's M5 rule), so its native memory is freed here.
    val bitmap = image.asSkiaBitmap()
    var skiaImage: Image? = null
    return try {
        skiaImage = Image.makeFromBitmap(bitmap)
        skiaImage.encodeToData(EncodedImageFormat.PNG)?.bytes
    } finally {
        skiaImage?.close()
        bitmap.close()
    }
}
