/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.common

import android.os.Build
import org.junit.Assume.assumeFalse

// A real Pixel 5 on Android 14 passes these tests. On CI's software-rendered google_atd emulator
// (API 34 and 35), GraphicsLayer.toImageBitmap yields no bitmap, so skip there (reported as
// skipped) and nowhere else.
internal fun assumeCaptureWorks() {
    val ciEmulator = Build.FINGERPRINT.contains("generic") || Build.HARDWARE.contains("ranchu")
    assumeFalse(
        "No layer capture on the google_atd CI image",
        ciEmulator && Build.VERSION.SDK_INT in 34..35,
    )
}
