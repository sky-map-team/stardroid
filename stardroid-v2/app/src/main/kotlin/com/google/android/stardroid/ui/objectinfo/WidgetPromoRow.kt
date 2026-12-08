/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.objectinfo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.R
import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.ui.common.AddWidgetButton
import com.google.android.stardroid.widget.MoonWidgetReceiver

/**
 * The Moon and Sun cards' permanent add-a-widget row (D75 discovery), shared because both offer
 * the same widget; [sunCard] only changes the pitch and the analytics source. "Add" launches the
 * system one-tap pin dialog and never consumes the offer, so a cancelled pin keeps the row.
 *
 * Nothing dismisses it. Instead it recedes on its own: the icon, title, subtitle and button
 * pitch while no moon widget exists ([placed] false), then a single quiet "Add widget"
 * line once one does — still there for a second widget, no longer selling the first.
 */
@Composable
fun WidgetPromoRow(
    placed: Boolean,
    sunCard: Boolean = false,
) {
    val source =
        if (sunCard) {
            AnalyticsEvents.WIDGET_PIN_SOURCE_SUN_CARD
        } else {
            AnalyticsEvents.WIDGET_PIN_SOURCE_MOON_CARD
        }
    WidgetPitchRow(
        placed = placed,
        receiver = MoonWidgetReceiver::class.java,
        source = source,
        title =
            stringResource(
                if (sunCard) R.string.sun_widget_promo_title else R.string.moon_widget_promo_title,
            ),
        subtitle =
            stringResource(
                if (sunCard) {
                    R.string.sun_widget_promo_subtitle
                } else {
                    R.string.moon_widget_promo_subtitle
                },
            ),
        modifier = Modifier.padding(top = 12.dp),
    )
}

/**
 * A widget pitch: icon, [title], [subtitle] and an outlined "Add widget" while no [receiver]
 * widget is placed, then just a quiet "Add widget" button once one is. Also the Tonight
 * sheet's row (D151o).
 */
@Composable
fun WidgetPitchRow(
    placed: Boolean,
    receiver: Class<*>,
    source: String,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    if (placed) {
        Row(
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            AddWidgetButton(receiver, source)
        }
        return
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(start = 14.dp, top = 12.dp, end = 12.dp, bottom = 8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_widgets_promo),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            // Below the text: the dialog is too narrow to hold both side by side.
            AddWidgetButton(
                receiver,
                source,
                modifier = Modifier.align(Alignment.End).padding(top = 4.dp),
                outlined = true,
            )
        }
    }
}
