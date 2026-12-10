/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.google.android.stardroid.R
import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.ui.objectinfo.WidgetPitchRow
import com.google.android.stardroid.widget.TonightWidgetReceiver
import com.google.android.stardroid.widget.WidgetScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The Tonight sheet's add-a-widget row (D151o), the Moon card's pattern: the pitch while no
 * Tonight widget is placed, a quiet "Add widget" once one is.
 */
@Composable
fun TonightWidgetRow() {
    val context = LocalContext.current.applicationContext
    // A Binder call to system_server: off the main thread. Nothing shows until it answers, and
    // the row is last in the sheet, so nothing below it moves.
    val placed =
        produceState<Boolean?>(null, context) {
            value =
                withContext(Dispatchers.IO) {
                    WidgetScheduler.hasInstances(context, TonightWidgetReceiver::class.java)
                }
        }.value
    if (placed == null) return
    WidgetPitchRow(
        placed = placed,
        receiver = TonightWidgetReceiver::class.java,
        source = AnalyticsEvents.WIDGET_PIN_SOURCE_TONIGHT_SHEET,
        title = stringResource(R.string.tonight_widget_promo_title),
        subtitle = stringResource(R.string.tonight_widget_promo_subtitle),
    )
}
