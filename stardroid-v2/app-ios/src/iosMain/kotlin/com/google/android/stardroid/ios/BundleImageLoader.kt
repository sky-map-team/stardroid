/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ios

import com.google.android.stardroid.render.api.ImageRef
import platform.Foundation.NSBundle
import platform.UIKit.UIImage

/**
 * The renderer's images from the app bundle — the iOS twin of Android's `AssetImageLoader`,
 * with the same keys and paths: the Xcode project copies `app/src/main/assets/catalog`,
 * `planets` and `sky` into the bundle as they are. iOS decodes WebP natively.
 */
object BundleImageLoader {
    private val DIRECTORIES =
        mapOf("icon" to "catalog/icons", "planet" to "planets", "sky" to "sky")

    fun load(ref: ImageRef): UIImage? {
        val (directory, name) = resource(ref.key) ?: return null
        val path = NSBundle.mainBundle.pathForResource(name, "webp", directory) ?: return null
        return UIImage.imageWithContentsOfFile(path)
    }

    /** The bundle (directory, name) for a key. A malformed one never becomes a path. */
    internal fun resource(key: String): Pair<String, String>? {
        val directory = DIRECTORIES[key.substringBefore('/', "")] ?: return null
        val name = key.substringAfter('/')
        if (name.isEmpty() || !name.all { it in 'a'..'z' || it in '0'..'9' || it == '_' }) {
            return null
        }
        return directory to name
    }
}
