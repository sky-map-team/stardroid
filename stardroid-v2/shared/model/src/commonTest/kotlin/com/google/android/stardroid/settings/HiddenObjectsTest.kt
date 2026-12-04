/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.settings

import com.google.android.stardroid.catalog.LayerKind
import com.google.android.stardroid.testing.assertThat
import kotlin.test.Test

class HiddenObjectsTest {
    @Test
    fun `a star fainter than the limit is hidden`() {
        assertThat(HiddenObjects.isHidden(LayerKind.STARS, 5.0, 4.0)).isTrue()
    }

    @Test
    fun `a star at or brighter than the limit is not hidden`() {
        assertThat(HiddenObjects.isHidden(LayerKind.STARS, 4.0, 4.0)).isFalse()
        assertThat(HiddenObjects.isHidden(LayerKind.STARS, 1.0, 4.0)).isFalse()
    }

    @Test
    fun `a star in the fade band past the limit is still hidden`() {
        // Stars up to 0.5 mag past the limit are partly drawn, but taps and cards treat them as
        // hidden; moving the threshold to limit + 0.5 must fail this.
        assertThat(HiddenObjects.isHidden(LayerKind.STARS, 4.1, 4.0)).isTrue()
        assertThat(HiddenObjects.isHidden(LayerKind.STARS, 4.4, 4.0)).isTrue()
    }

    @Test
    fun `no limit hides nothing`() {
        assertThat(HiddenObjects.isHidden(LayerKind.STARS, 12.0, null)).isFalse()
    }

    @Test
    fun `objects that are not catalog stars are never hidden by the limit`() {
        // Planets and the Moon have no layer kind in the catalog; Neptune is magnitude 7.8.
        assertThat(HiddenObjects.isHidden(null, 7.8, 4.0)).isFalse()
        assertThat(HiddenObjects.isHidden(LayerKind.DEEP_SKY, 9.0, 4.0)).isFalse()
        assertThat(HiddenObjects.isHidden(LayerKind.STARS, null, 4.0)).isFalse()
    }
}
