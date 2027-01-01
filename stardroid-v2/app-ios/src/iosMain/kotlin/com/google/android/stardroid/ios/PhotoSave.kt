/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ios

import kotlinx.coroutines.CompletableDeferred
import platform.Foundation.NSData
import platform.Photos.PHAccessLevelAddOnly
import platform.Photos.PHAssetCreationRequest
import platform.Photos.PHAssetResourceTypePhoto
import platform.Photos.PHAuthorizationStatusAuthorized
import platform.Photos.PHAuthorizationStatusLimited
import platform.Photos.PHPhotoLibrary

internal enum class PhotoSave { SAVED, NOT_ALLOWED, FAILED }

/** Adds [png] to Photos, asking first for permission to add, which is all Sky Map ever gets. */
internal suspend fun saveToPhotos(png: NSData): PhotoSave {
    val allowed = CompletableDeferred<Boolean>()
    PHPhotoLibrary.requestAuthorizationForAccessLevel(PHAccessLevelAddOnly) { status ->
        allowed.complete(
            status == PHAuthorizationStatusAuthorized || status == PHAuthorizationStatusLimited,
        )
    }
    if (!allowed.await()) return PhotoSave.NOT_ALLOWED
    val saved = CompletableDeferred<Boolean>()
    PHPhotoLibrary.sharedPhotoLibrary().performChanges(
        {
            PHAssetCreationRequest
                .creationRequestForAsset()
                .addResourceWithType(PHAssetResourceTypePhoto, data = png, options = null)
        },
        completionHandler = { success, _ -> saved.complete(success) },
    )
    return if (saved.await()) PhotoSave.SAVED else PhotoSave.FAILED
}
