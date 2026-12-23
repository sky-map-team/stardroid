/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.events.CloudCredit
import com.google.android.stardroid.ui.common.formattedStringResource
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.cloud_forecast_dialog_location
import com.google.android.stardroid.ui.resources.cloud_forecast_dialog_not_now
import com.google.android.stardroid.ui.resources.cloud_forecast_dialog_settings
import com.google.android.stardroid.ui.resources.cloud_forecast_dialog_source
import com.google.android.stardroid.ui.resources.cloud_forecast_dialog_title
import com.google.android.stardroid.ui.resources.cloud_forecast_dialog_turn_on
import com.google.android.stardroid.ui.resources.tonight_clouds_clear_all_night
import com.google.android.stardroid.ui.resources.tonight_clouds_clear_rest_of_night
import com.google.android.stardroid.ui.resources.tonight_clouds_clear_until
import com.google.android.stardroid.ui.resources.tonight_clouds_clearest_between
import com.google.android.stardroid.ui.resources.tonight_clouds_clearing_after
import com.google.android.stardroid.ui.resources.tonight_clouds_cloudy_all_night
import com.google.android.stardroid.ui.resources.tonight_clouds_cloudy_rest_of_night
import com.google.android.stardroid.ui.resources.tonight_clouds_mostly_cloudy
import com.google.android.stardroid.ui.resources.tonight_clouds_offer_detail
import com.google.android.stardroid.ui.resources.tonight_clouds_offer_title
import com.google.android.stardroid.ui.resources.tonight_clouds_partly_cloudy
import org.jetbrains.compose.resources.stringResource

private val MIN_TAP_HEIGHT = 48.dp

@Composable
internal fun cloudText(sentence: CloudSentence): String =
    when (sentence) {
        CloudSentence.ClearAllNight -> stringResource(Res.string.tonight_clouds_clear_all_night)
        CloudSentence.CloudyAllNight -> stringResource(Res.string.tonight_clouds_cloudy_all_night)
        CloudSentence.ClearRestOfNight ->
            stringResource(Res.string.tonight_clouds_clear_rest_of_night)
        CloudSentence.CloudyRestOfNight ->
            stringResource(Res.string.tonight_clouds_cloudy_rest_of_night)
        is CloudSentence.ClearUntil ->
            formattedStringResource(Res.string.tonight_clouds_clear_until, sentence.until)
        is CloudSentence.ClearingAfter ->
            formattedStringResource(Res.string.tonight_clouds_clearing_after, sentence.after)
        is CloudSentence.ClearestBetween ->
            formattedStringResource(
                Res.string.tonight_clouds_clearest_between,
                sentence.from,
                sentence.until,
            )
        CloudSentence.MostlyCloudy -> stringResource(Res.string.tonight_clouds_mostly_cloudy)
        CloudSentence.PartlyCloudy -> stringResource(Res.string.tonight_clouds_partly_cloudy)
    }

/** The forecast in a sentence, and the provider's credit, whose license requires the link. */
@Composable
internal fun CloudLine(
    sentence: String,
    credit: CloudCredit,
) {
    val uriHandler = LocalUriHandler.current
    // Wraps, so a large font puts the credit below the sentence.
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            sentence,
            Modifier.padding(end = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
        // Null unless it is https.
        val url = credit.url
        val link =
            if (url == null) {
                Modifier
            } else {
                Modifier
                    .clickable(role = Role.Button) { uriHandler.openUri(url) }
                    .heightIn(min = MIN_TAP_HEIGHT)
            }
        Box(link, contentAlignment = Alignment.Center) {
            Text(
                credit.text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textDecoration = TextDecoration.Underline.takeIf { url != null },
            )
        }
    }
}

/** The row shown instead of the lane until the user has been asked; it opens the dialog. */
@Composable
internal fun CloudOffer(
    onTurnOn: () -> Unit,
    onNotNow: () -> Unit,
) {
    var asking by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(role = Role.Button) { asking = true }
            .heightIn(min = MIN_TAP_HEIGHT)
            .padding(12.dp),
    ) {
        Text(
            stringResource(Res.string.tonight_clouds_offer_title),
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            stringResource(Res.string.tonight_clouds_offer_detail),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (asking) {
        CloudForecastDialog(onTurnOn, onNotNow, onDismiss = { asking = false })
    }
}

/**
 * Says what the cloud forecast sends, and to whom, and asks (cloud-forecast.md §6). It must be
 * shown before the forecast is turned on from anywhere. [onDismiss] must close it: it is called
 * alone on leaving without choosing, and before [onTurnOn] or [onNotNow].
 */
@Composable
fun CloudForecastDialog(
    onTurnOn: () -> Unit,
    onNotNow: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.cloud_forecast_dialog_title)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(Res.string.cloud_forecast_dialog_location))
                Text(stringResource(Res.string.cloud_forecast_dialog_source))
                Text(stringResource(Res.string.cloud_forecast_dialog_settings))
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    onTurnOn()
                },
            ) {
                Text(stringResource(Res.string.cloud_forecast_dialog_turn_on))
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    onNotNow()
                },
            ) {
                Text(stringResource(Res.string.cloud_forecast_dialog_not_now))
            }
        },
    )
}
