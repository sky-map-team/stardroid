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
import kotlin.test.Test

class BundleImageLoaderTest {
    @Test
    fun eachNamespaceHasItsDirectory() {
        assertThat(BundleImageLoader.resource("icon/galaxy"))
            .isEqualTo("catalog/icons" to "galaxy")
        assertThat(BundleImageLoader.resource("planet/mars")).isEqualTo("planets" to "mars")
        assertThat(BundleImageLoader.resource("sky/milky_way_band"))
            .isEqualTo("sky" to "milky_way_band")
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
        ).forEach { assertThat(BundleImageLoader.resource(it)).isEqualTo(null) }
    }
}
