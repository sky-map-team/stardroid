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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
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
 * Nothing dismisses it. Instead it recedes on its own: the compact icon, title, subtitle and
 * button pitch while no moon widget exists ([placed] false), then a single quiet "Add widget"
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
    if (placed) {
        Row(
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            AddWidgetButton(MoonWidgetReceiver::class.java, source)
        }
        return
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = MaterialTheme.shapes.large,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(start = 14.dp, top = 12.dp, end = 12.dp, bottom = 12.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_widgets_promo),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(
                        if (sunCard) {
                            R.string.sun_widget_promo_title
                        } else {
                            R.string.moon_widget_promo_title
                        },
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(
                        if (sunCard) {
                            R.string.sun_widget_promo_subtitle
                        } else {
                            R.string.moon_widget_promo_subtitle
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // The button is measured first: uncapped, a long translation squeezes out the text.
            AddWidgetButton(
                MoonWidgetReceiver::class.java,
                source,
                modifier = Modifier.widthIn(max = 140.dp),
                outlined = true,
            )
        }
    }
}
