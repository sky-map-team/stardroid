/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.R
import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.widget.requestPinWidget
import com.google.android.stardroid.widget.trackWidgetEventInBackground
import com.google.android.stardroid.widget.widgetTypeOf

/**
 * "Add widget": launches the system pin dialog for the widget behind [receiver], falling back
 * to a how-to-add-it-by-hand dialog on launchers that can't pin (D75 discovery). Shared by the
 * Moon card's row and the Help screen so both offer exactly the same path. A cancelled pin
 * dialog is silent — the system owns that UI, and we only hear about a successful placement.
 *
 * Each tap logs `widget_pin_requested_ev`; [source] is an `AnalyticsEvents.WIDGET_PIN_SOURCE_*`
 * value saying which surface offered the button.
 */
@Composable
fun AddWidgetButton(
    receiver: Class<*>,
    source: String,
    modifier: Modifier = Modifier,
    outlined: Boolean = false,
) {
    val context = LocalContext.current
    var showManualInstructions by remember { mutableStateOf(false) }
    val onClick = {
        val pinSupported = requestPinWidget(context, receiver)
        val outcome =
            if (pinSupported) {
                AnalyticsEvents.WIDGET_PIN_DIALOG_SHOWN
            } else {
                AnalyticsEvents.WIDGET_PIN_UNSUPPORTED
            }
        trackWidgetEventInBackground(
            context,
            AnalyticsEvents.WIDGET_PIN_REQUESTED_EVENT,
            widgetTypeOf(receiver),
            mapOf(
                AnalyticsEvents.WIDGET_PIN_SOURCE to source,
                AnalyticsEvents.WIDGET_PIN_OUTCOME to outcome,
            ),
        )
        if (!pinSupported) showManualInstructions = true
    }
    val label = stringResource(R.string.moon_widget_promo_add)
    if (outlined) {
        // Recent Material3 borders OutlinedButton with outlineVariant, too faint at night.
        OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            colors =
                ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.primary,
                ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) { Text(label) }
    } else {
        TextButton(onClick = onClick, modifier = modifier) { Text(label) }
    }
    if (showManualInstructions) {
        AlertDialog(
            onDismissRequest = { showManualInstructions = false },
            title = { Text(stringResource(R.string.moon_widget_pin_unsupported_title)) },
            text = { Text(stringResource(R.string.moon_widget_pin_unsupported_body)) },
            confirmButton = {
                TextButton(onClick = { showManualInstructions = false }) {
                    Text(stringResource(R.string.moon_widget_pin_unsupported_ok))
                }
            },
        )
    }
}
