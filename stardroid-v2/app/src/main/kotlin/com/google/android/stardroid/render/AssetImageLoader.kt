/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.google.android.stardroid.render.api.ImageRef
import java.io.IOException

/**
 * The app-side [ImageRef] resolver for the GLES1 backend: maps the `icon/<name>` namespace
 * (deep-sky type markers, [CatalogLayers.iconFor][com.google.android.stardroid.layers.CatalogLayers])
 * to the bundled `.webp` files under `assets/catalog/icons`, and the `planet/<name>` namespace
 * ([PlanetImages][com.google.android.stardroid.layers.PlanetImages]) to `assets/planets`,
 * and `sky/<name>` (large textures drawn on the celestial sphere) to `assets/sky`.
 * Unknown keys and decode failures resolve to `null`, which the backend skips silently (D24).
 *
 * Called on the GL thread; returned bitmaps are owned (and recycled) by the renderer.
 */
class AssetImageLoader(private val assets: AssetManager) {
    fun load(ref: ImageRef): Bitmap? {
        return assetPath(ref.key)?.let { decodeAsset(it) }
    }

    private fun decodeAsset(path: String): Bitmap? =
        try {
            assets.open(path).use { BitmapFactory.decodeStream(it) }
        } catch (e: IOException) {
            Log.w(TAG, "Missing image asset: $path", e)
            null
        }

    internal companion object {
        private const val TAG = "AssetImageLoader"
        private val DIRECTORIES =
            mapOf("icon" to "catalog/icons", "planet" to "planets", "sky" to "sky")

        /** Keys are internal, but cheap defense keeps a malformed one from becoming a path. */
        fun assetPath(key: String): String? {
            val directory = DIRECTORIES[key.substringBefore('/', "")] ?: return null
            val name = key.substringAfter('/')
            if (name.isEmpty() || !name.all { it.isLowerCase() || it.isDigit() || it == '_' }) {
                return null
            }
            return "$directory/$name.webp"
        }
    }
}
