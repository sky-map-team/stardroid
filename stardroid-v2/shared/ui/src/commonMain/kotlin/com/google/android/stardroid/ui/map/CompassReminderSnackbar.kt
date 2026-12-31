/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.map

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.ui.calibration.CompassReminder
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.compass_snackbar_close
import com.google.android.stardroid.ui.resources.compass_snackbar_message
import com.google.android.stardroid.ui.resources.compass_snackbar_not_responding_message
import com.google.android.stardroid.ui.resources.compass_snackbar_repeat_message
import com.google.android.stardroid.ui.resources.compass_snackbar_show_me
import com.google.android.stardroid.ui.resources.compass_snackbar_stop
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The low-accuracy reminder (compass-expectations.md C3, C4), queued on the map's shared
 * snackbar host so it never overlaps another notice. Its buttons report straight to the
 * callbacks, which clear the reminder; the map then cancels the `showSnackbar` call, which takes
 * the snackbar down. Only a timeout ends it through the host.
 */
internal class CompassReminderVisuals(
    val reminder: CompassReminder,
    override val message: String,
    val showMeLabel: String,
    val stopLabel: String,
    val closeDescription: String,
    val onShowMe: () -> Unit,
    val onDismiss: () -> Unit,
    val onStop: () -> Unit,
) : SnackbarVisuals {
    // CompassReminderSnackbar draws its own buttons; the host reads only the duration.
    override val actionLabel: String? = null
    override val withDismissAction: Boolean = false
    override val duration: SnackbarDuration = SnackbarDuration.Long
}

/** Builds [CompassReminderVisuals] with its text in the app's language. */
@Composable
internal fun rememberCompassReminderVisuals(
    onShowMe: () -> Unit,
    onDismiss: () -> Unit,
    onStop: () -> Unit,
): (CompassReminder) -> CompassReminderVisuals {
    val message = stringResource(Res.string.compass_snackbar_message)
    val repeatMessage = stringResource(Res.string.compass_snackbar_repeat_message)
    val notRespondingMessage = stringResource(Res.string.compass_snackbar_not_responding_message)
    val showMe = stringResource(Res.string.compass_snackbar_show_me)
    val stop = stringResource(Res.string.compass_snackbar_stop)
    val close = stringResource(Res.string.compass_snackbar_close)
    return { reminder ->
        CompassReminderVisuals(
            reminder = reminder,
            message =
                when (reminder) {
                    CompassReminder.STANDARD -> message
                    CompassReminder.OFFER_STOP -> repeatMessage
                    CompassReminder.NOT_RESPONDING -> notRespondingMessage
                },
            showMeLabel = showMe,
            stopLabel = stop,
            closeDescription = close,
            onShowMe = onShowMe,
            onDismiss = onDismiss,
            onStop = onStop,
        )
    }
}

/**
 * The standard reminder is one line: message, Show me, close. The repeat one has two actions
 * and no close button (C4: three controls don't fit one line in most locales), so its actions
 * go on a row of their own. A horizontal swipe dismisses either.
 */
@Composable
internal fun CompassReminderSnackbar(
    visuals: CompassReminderVisuals,
    modifier: Modifier = Modifier,
) {
    val swipeThreshold = with(LocalDensity.current) { SWIPE_DISMISS_DISTANCE.toPx() }
    var dragX by remember(visuals) { mutableFloatStateOf(0f) }
    val actionColors = ButtonDefaults.textButtonColors(contentColor = SnackbarDefaults.actionColor)
    MapSnackbarSurface(
        modifier =
            modifier
                .offset { IntOffset(dragX.roundToInt(), 0) }
                .graphicsLayer {
                    alpha = 1f - (abs(dragX) / (2 * swipeThreshold)).coerceIn(0f, 0.6f)
                }
                .draggable(
                    rememberDraggableState { dragX += it },
                    Orientation.Horizontal,
                    onDragStopped = {
                        if (abs(dragX) > swipeThreshold) {
                            visuals.onDismiss()
                        } else {
                            animate(dragX, 0f) { value, _ -> dragX = value }
                        }
                    },
                ),
    ) {
        when (visuals.reminder) {
            CompassReminder.STANDARD, CompassReminder.NOT_RESPONDING ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 16.dp, end = 4.dp),
                ) {
                    Text(
                        visuals.message,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f).padding(vertical = 14.dp),
                    )
                    // Nothing on the Compass screen helps a compass that sends no readings.
                    if (visuals.reminder == CompassReminder.STANDARD) {
                        TextButton(onClick = visuals.onShowMe, colors = actionColors) {
                            Text(visuals.showMeLabel)
                        }
                    }
                    IconButton(onClick = visuals.onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = visuals.closeDescription)
                    }
                }
            CompassReminder.OFFER_STOP ->
                Column(
                    Modifier
                        .padding(start = 16.dp, end = 8.dp)
                        // No room for a close button (C4); screen readers still get one.
                        .semantics {
                            customActions =
                                listOf(
                                    CustomAccessibilityAction(visuals.closeDescription) {
                                        visuals.onDismiss()
                                        true
                                    },
                                )
                        },
                ) {
                    Text(
                        visuals.message,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 14.dp, end = 8.dp),
                    )
                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        TextButton(onClick = visuals.onStop, colors = actionColors) {
                            Text(visuals.stopLabel)
                        }
                        TextButton(onClick = visuals.onShowMe, colors = actionColors) {
                            Text(visuals.showMeLabel)
                        }
                    }
                }
        }
    }
}

/** How far a swipe must carry the reminder before letting go dismisses it. */
private val SWIPE_DISMISS_DISTANCE = 96.dp
