/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render

import com.google.android.stardroid.render.AssetImageLoader.Companion.assetPath
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class AssetImageLoaderTest {
    @Test
    fun eachNamespaceHasItsDirectory() {
        assertThat(assetPath("icon/galaxy")).isEqualTo("catalog/icons/galaxy.webp")
        assertThat(assetPath("planet/mars")).isEqualTo("planets/mars.webp")
        assertThat(assetPath("sky/milky_way_band")).isEqualTo("sky/milky_way_band.webp")
    }

    @Test
    fun malformedKeysResolveToNothing() {
        listOf(
            "",
            "sky",
            "sky/",
            "stars/sirius",
            "sky/../planets/mars",
            "sky/a/b",
            "sky/Band",
            "sky/band.webp",
            "sky/é",
        ).forEach { assertThat(assetPath(it)).isNull() }
    }
}
