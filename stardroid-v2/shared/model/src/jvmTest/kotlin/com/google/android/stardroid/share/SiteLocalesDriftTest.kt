/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.share

import com.google.android.stardroid.testing.assertThat
import java.io.File
import kotlin.test.Test

/** Fails when [SITE_LOCALES] and the site's `LOCALES` list differ, in either direction. */
class SiteLocalesDriftTest {
    @Test
    fun siteLocalesMatchTheSitesLocaleList() {
        val source = File(System.getProperty("skymap.siteLocalesFile")).readText()
        val list =
            Regex("""LOCALES\s*=\s*\[([^\]]*)]""").find(source)?.groupValues?.get(1)
                ?: error("No LOCALES list in locales.ts")
        val site = Regex("""'([^']+)'""").findAll(list).map { it.groupValues[1] }.toList()
        val default =
            Regex("""DEFAULT_LOCALE\s*:\s*\w+\s*=\s*'([^']+)'""").find(source)?.groupValues?.get(1)
                ?: error("No DEFAULT_LOCALE in locales.ts")

        assertThat(site).contains(default)
        assertThat(SITE_LOCALES).containsExactlyElementsIn(site - default)
    }
}
