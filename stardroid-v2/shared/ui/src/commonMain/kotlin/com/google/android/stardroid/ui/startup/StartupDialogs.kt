/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.startup

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.ui.common.APP_LINK_SCHEME
import com.google.android.stardroid.ui.common.StyledHtml
import com.google.android.stardroid.ui.common.betaHelpHtml
import com.google.android.stardroid.ui.common.bmacUrl
import com.google.android.stardroid.ui.common.donationLinksAllowed
import com.google.android.stardroid.ui.common.iosAnnouncementHtml
import com.google.android.stardroid.ui.common.releaseNameHtml
import com.google.android.stardroid.ui.common.whatsNewContentResource
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.dialog_ok_button
import com.google.android.stardroid.ui.resources.whats_new_dialog_title
import com.google.android.stardroid.ui.resources.whats_new_support_coffee
import com.google.android.stardroid.ui.resources.whats_new_support_link
import org.jetbrains.compose.resources.stringResource

// Must match the hrefs in whats_new_support_link and whats_new_support_coffee.
private const val SUPPORT_LINK = "${APP_LINK_SCHEME}support"
private const val COFFEE_LINK = "${APP_LINK_SCHEME}coffee"

/**
 * The app's version name, for the What's New and Help headings (v1 `getVersionName`): the
 * manifest's on Android, the bundle's version and release name on iOS.
 */
@Composable
expect fun appVersionName(): String

/**
 * v1 `WhatsNewDialogFragment`: the beta-feedback note leads, then the support ask (a direct coffee
 * link where donation links are allowed), the per-release feature list, the iPhone announcement
 * and the release name. The ask sits up top because the dialog scrolls and the end goes unread.
 * Shown on upgrades (never fresh installs — the warm welcome marks it seen). Any dismissal marks
 * the current version seen, as v1's single OK/close path did.
 */
@Composable
fun WhatsNewDialog(
    nightMode: Boolean,
    onDismiss: () -> Unit,
    onOpenSupport: () -> Unit,
    onShown: () -> Unit,
    onSupportAction: (String) -> Unit,
) {
    LaunchedEffect(Unit) { onShown() }
    val uriHandler = LocalUriHandler.current
    // The default AlertDialog wraps its content width, so a release with a lot of text ends up
    // tall and narrow. Pin a fixed width and cap the height to a fraction of the screen so the
    // dialog keeps a pleasing aspect ratio and scrolls internally instead of stretching.
    val screenHeight =
        with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.whats_new_dialog_title)) },
        text = {
            // The "New in version X" heading is dropped for the 2.0 launch copy, which opens
            // with its own splash line instead — restore it for later point releases once the
            // launch announcement has aged out.
            val supportAsk =
                stringResource(
                    if (donationLinksAllowed) {
                        Res.string.whats_new_support_coffee
                    } else {
                        Res.string.whats_new_support_link
                    },
                )
            val html =
                betaHelpHtml() +
                    supportAsk +
                    stringResource(whatsNewContentResource) +
                    iosAnnouncementHtml() +
                    releaseNameHtml()
            StyledHtml(
                html,
                nightMode = nightMode,
                onInternalLink = { url ->
                    when (url) {
                        COFFEE_LINK -> {
                            onSupportAction(AnalyticsEvents.SUPPORT_ACTION_BMAC_WHATS_NEW)
                            uriHandler.openUri(bmacUrl("whats_new"))
                        }
                        SUPPORT_LINK -> {
                            onSupportAction(AnalyticsEvents.SUPPORT_ACTION_SUPPORT_WHATS_NEW)
                            onDismiss()
                            onOpenSupport()
                        }
                    }
                },
                modifier =
                    Modifier
                        .width(320.dp)
                        .heightIn(max = screenHeight * 0.6f)
                        .verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.dialog_ok_button))
            }
        },
    )
}
