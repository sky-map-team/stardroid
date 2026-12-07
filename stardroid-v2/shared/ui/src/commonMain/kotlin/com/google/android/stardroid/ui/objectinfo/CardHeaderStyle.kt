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

/**
 * A chart can't carry the title: the IAU charts are white diagrams, so text over them is
 * illegible. They take a band and are shown inset in the body instead.
 */
fun headerStyle(info: ObjectInfo): CardHeaderStyle =
    if (info.imageRef?.let(::isChart) == false) CardHeaderStyle.PHOTO else CardHeaderStyle.BAND

fun isChart(imageRef: String): Boolean = imageRef.startsWith("constellations/")
