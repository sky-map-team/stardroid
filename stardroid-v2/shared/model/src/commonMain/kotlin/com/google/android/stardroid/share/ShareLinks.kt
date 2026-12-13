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

private const val SITE = "https://getskymap.app"

/**
 * The site's translated locales, mirroring `LOCALES` in `web/src/i18n/locales.ts` minus the
 * unprefixed default (English). `SiteLocalesDriftTest` fails when the two differ.
 */
val SITE_LOCALES: List<String> = listOf("es", "pt", "de", "id", "fr", "it", "ja")

/** [SITE_LOCALES] entry for [locale], or null for English and anything the site lacks. */
private fun siteLocaleOf(locale: LocaleSpec): String? {
    val language = locale.tag.substringBefore('-')
    // Android reports Indonesian as the legacy "in".
    val code = if (language == "in") "id" else language
    return code.takeIf { it in SITE_LOCALES }
}

/**
 * The site's home link in the app's UI language, with no trailing slash: unprefixed English
 * (`https://getskymap.app`) or `https://getskymap.app/es` and so on. Carries no sender data
 * (share-object-card.md §2.2). It is the site, not a store page: the recipient's platform is
 * unknown, and the site sorts them out (D110).
 */
fun homeLink(locale: LocaleSpec): String = siteLocaleOf(locale)?.let { "$SITE/$it" } ?: SITE
