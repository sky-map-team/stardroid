/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ios

import com.google.android.stardroid.testing.assertThat
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.runBlocking
import platform.Foundation.NSSelectorFromString
import platform.darwin.NSObject
import kotlin.test.Test

@OptIn(ExperimentalForeignApi::class)
class PhotoCaptureTest {
    // Built at run time, so nothing else would notice a mistyped selector before a phone does.
    @Test
    fun thePhotoDelegateAnswersTheCallbacksItNeeds() {
        val delegate = PendingPhoto().delegate as NSObject

        for (callback in listOf(
            "captureOutput:didFinishProcessingPhoto:error:",
            "captureOutput:didFinishCaptureForResolvedSettings:error:",
        )) {
            assertThat(delegate.respondsToSelector(NSSelectorFromString(callback))).isTrue()
        }
    }

    @Test
    fun aFailedPhotoAnswersNull() {
        val photo = PendingPhoto()
        photo.fail()
        photo.fail()

        assertThat(runBlocking { photo.await() }).isNull()
    }

    @Test
    fun onlyADarkSkyWithTheSliderUntouchedBorrowsExposure() {
        assertThat(borrowsExposure(exposureIndex = 0, previewLuma = 0.05)).isTrue()
        assertThat(borrowsExposure(exposureIndex = 0, previewLuma = 0.10)).isFalse()
        assertThat(borrowsExposure(exposureIndex = 1, previewLuma = 0.05)).isFalse()
        assertThat(borrowsExposure(exposureIndex = 0, previewLuma = null)).isFalse()
    }
}
