/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ios

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.share.ShareBranding
import com.google.android.stardroid.share.encodePng
import com.google.android.stardroid.share.rememberShareCompositor
import com.google.android.stardroid.ui.common.formattedStringResource
import com.google.android.stardroid.ui.map.MapViewModel
import com.google.android.stardroid.ui.map.ShareLayoutSheet
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.app_name
import com.google.android.stardroid.ui.resources.ar_permission_settings_action
import com.google.android.stardroid.ui.resources.photo_save_failed_message
import com.google.android.stardroid.ui.resources.photos_permission_denied
import com.google.android.stardroid.ui.resources.photos_saved_message
import com.google.android.stardroid.ui.resources.save_chooser_title
import com.google.android.stardroid.ui.resources.share_chooser_title
import com.google.android.stardroid.ui.resources.share_failed_message
import com.google.android.stardroid.ui.resources.share_invitation
import com.google.android.stardroid.ui.resources.share_text
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIBezierPath
import platform.UIKit.UIImage

@Composable
internal fun rememberSkySharing(
    map: MapViewController,
    ar: IosArMode,
    mapViewModel: MapViewModel,
    snackbarHostState: SnackbarHostState,
    sharingEnabled: Boolean,
    onOpenAppSettings: () -> Unit,
): SkySharing {
    val scope = rememberCoroutineScope()
    val compositor = rememberShareCompositor()
    val currentSharingEnabled by rememberUpdatedState(sharingEnabled)
    val currentOnOpenAppSettings by rememberUpdatedState(onOpenAppSettings)
    val strings = shareStrings()
    val sharing =
        remember(map, ar, compositor, strings) {
            val host =
                IosSkySharingHost(
                    map,
                    ar,
                    mapViewModel,
                    snackbarHostState,
                    strings,
                    isSharingEnabled = { currentSharingEnabled },
                    openAppSettings = { currentOnOpenAppSettings() },
                )
            SkySharing(scope, compositor, host)
        }
    val arModeOn by mapViewModel.arMode.collectAsState()
    // Don't hold ~25 MB of layouts once the camera layer is off.
    LaunchedEffect(arModeOn) { if (!arModeOn) sharing.dismiss() }
    return sharing
}

@Composable
internal fun SkySharingSheet(
    sharing: SkySharing,
    sharingEnabled: Boolean,
) {
    sharing.layouts?.let { layouts ->
        // Declared before the sheet, so it's disposed after it.
        DisposableEffect(layouts) { onDispose { sharing.onSheetGone(layouts) } }
        ShareLayoutSheet(
            layouts,
            title =
                stringResource(
                    if (sharingEnabled) {
                        Res.string.share_chooser_title
                    } else {
                        Res.string.save_chooser_title
                    },
                ),
            onPick = sharing::pick,
            onDismiss = sharing::dismiss,
        )
    }
}

private data class ShareStrings(
    val appName: String,
    val invitation: String,
    val link: String,
    val text: String,
    val captureFailed: String,
    val saved: String,
    val saveFailed: String,
    val photosDenied: String,
    val settingsAction: String,
)

@Composable
private fun shareStrings(): ShareStrings {
    val link = shareLink()
    return ShareStrings(
        appName = stringResource(Res.string.app_name),
        invitation = stringResource(Res.string.share_invitation),
        link = link,
        text = formattedStringResource(Res.string.share_text, link),
        captureFailed = stringResource(Res.string.share_failed_message),
        saved = stringResource(Res.string.photos_saved_message),
        saveFailed = stringResource(Res.string.photo_save_failed_message),
        photosDenied = stringResource(Res.string.photos_permission_denied),
        settingsAction = stringResource(Res.string.ar_permission_settings_action),
    )
}

private class IosSkySharingHost(
    private val map: MapViewController,
    private val ar: IosArMode,
    private val mapViewModel: MapViewModel,
    private val snackbarHostState: SnackbarHostState,
    private val strings: ShareStrings,
    private val isSharingEnabled: () -> Boolean,
    private val openAppSettings: () -> Unit,
) : SkySharingHost {
    override val sharingEnabled: Boolean get() = isSharingEnabled()
    override val arModeOn: Boolean get() = mapViewModel.arMode.value

    override suspend fun captureMap(): ImageBitmap? = map.captureForShare()

    override suspend fun takeStill(): ImageBitmap? = ar.takeStill()

    // Squared: the renderers blend the scrim's alpha with the colour's factors, so that is how
    // much the screen dims the camera (camera-ar-launch.md §4.7).
    override suspend fun cameraDim(): Double =
        mapViewModel.renderState.first().cameraScrim.let { it * it }

    override fun branding() =
        ShareBranding(appIcon(), strings.appName, strings.invitation, strings.link)

    override fun logShare() = mapViewModel.logMenuItem(AnalyticsEvents.SHARE_SKY_LABEL)

    override suspend fun send(image: ImageBitmap): Boolean {
        val png = withContext(Dispatchers.Default) { image.encodePng() } ?: return false
        val sheet = sharePng(png, strings.text) ?: return false
        // Polled: its completion handler also fires for activities that leave the sheet up.
        while (sheet.presentingViewController != null) delay(SHEET_POLL_MILLIS)
        return true
    }

    override suspend fun save(image: ImageBitmap): PhotoSave {
        val png = withContext(Dispatchers.Default) { image.encodePng()?.toNSData() }
        return if (png == null) PhotoSave.FAILED else saveToPhotos(png)
    }

    override suspend fun showCaptureFailed() {
        snackbarHostState.showSnackbar(strings.captureFailed)
    }

    override suspend fun showSaveResult(result: PhotoSave) {
        when (result) {
            PhotoSave.SAVED -> snackbarHostState.showSnackbar(strings.saved)
            PhotoSave.FAILED -> snackbarHostState.showSnackbar(strings.saveFailed)
            PhotoSave.NOT_ALLOWED -> {
                // iOS asks once, so the way on is always Settings.
                val answer =
                    snackbarHostState.showSnackbar(
                        strings.photosDenied,
                        actionLabel = strings.settingsAction,
                        duration = SnackbarDuration.Long,
                    )
                if (answer == SnackbarResult.ActionPerformed) openAppSettings()
            }
        }
    }
}

// The app's own icon, masked as Android's launcher icon arrives.
@OptIn(ExperimentalForeignApi::class)
private fun appIcon(): ImageBitmap? {
    val icon = appIconBytes()?.let { UIImage.imageWithData(it.toNSData()) } ?: return null
    val side = ICON_SIZE_PX.toDouble()
    val bounds = CGRectMake(0.0, 0.0, side, side)
    return drawImageBitmap(ICON_SIZE_PX, ICON_SIZE_PX) {
        UIBezierPath.bezierPathWithRoundedRect(bounds, cornerRadius = side * ICON_CORNER).addClip()
        icon.drawInRect(bounds)
    }
}

private const val ICON_SIZE_PX = 180
private const val ICON_CORNER = 0.225
private const val SHEET_POLL_MILLIS = 500L
