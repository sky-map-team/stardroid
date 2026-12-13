/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.share

import com.google.android.stardroid.catalog.LocaleSpec
import com.google.android.stardroid.testing.assertThat
import kotlin.test.Test

class ShareLinksTest {
    private fun link(tag: String) = homeLink(LocaleSpec(tag))

    @Test
    fun englishIsUnprefixedWithNoTrailingSlash() {
        assertThat(link("en")).isEqualTo("https://getskymap.app")
        assertThat(link("en-GB")).isEqualTo("https://getskymap.app")
    }

    @Test
    fun everySiteLocaleGetsItsPrefix() {
        for (code in SITE_LOCALES) {
            assertThat(link(code)).isEqualTo("https://getskymap.app/$code")
        }
    }

    @Test
    fun regionalTagsReduceToTheLanguage() {
        assertThat(link("pt-BR")).isEqualTo("https://getskymap.app/pt")
        assertThat(link("pt_PT")).isEqualTo("https://getskymap.app/pt")
        assertThat(link("es-419")).isEqualTo("https://getskymap.app/es")
        assertThat(link("de-AT")).isEqualTo("https://getskymap.app/de")
    }

    @Test
    fun legacyAndroidIndonesianCodeMapsToId() {
        assertThat(link("in")).isEqualTo("https://getskymap.app/id")
        assertThat(link("in-ID")).isEqualTo("https://getskymap.app/id")
    }

    @Test
    fun localesTheSiteLacksGetEnglish() {
        assertThat(link("ru")).isEqualTo("https://getskymap.app")
        assertThat(link("zh-Hans-CN")).isEqualTo("https://getskymap.app")
        assertThat(link("")).isEqualTo("https://getskymap.app")
    }

    @Test
    fun caseDoesNotMatter() {
        assertThat(link("FR")).isEqualTo("https://getskymap.app/fr")
    }
}
