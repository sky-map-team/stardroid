/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.objectinfo

import com.google.android.stardroid.catalog.ObjectInfo

enum class CardHeaderStyle { PHOTO, BAND }

// Design doc section 7 step 2: charts inset under a band (true), or a photo header like any image
// (false). Pending the device check; the losing branch of `headerStyle` is then deleted.
private const val CHARTS_INSET = true

/**
 * With [chartsInset], a chart can't carry the title: the IAU charts are white diagrams, so text
 * over them is illegible. They take a band and are shown inset in the body instead.
 */
fun headerStyle(
    info: ObjectInfo,
    chartsInset: Boolean = CHARTS_INSET,
): CardHeaderStyle {
    val imageRef = info.imageRef ?: return CardHeaderStyle.BAND
    return if (chartsInset && isChart(imageRef)) CardHeaderStyle.BAND else CardHeaderStyle.PHOTO
}

fun isChart(imageRef: String): Boolean = imageRef.startsWith("constellations/")
