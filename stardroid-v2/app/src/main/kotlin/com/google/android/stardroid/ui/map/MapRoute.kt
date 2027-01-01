/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.map

import android.graphics.Bitmap
import android.opengl.GLSurfaceView
import android.view.ViewGroup
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnLayout
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.android.stardroid.BuildConfig
import com.google.android.stardroid.R
import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.camera.SkyCameraPreview
import com.google.android.stardroid.share.SkyShare
import com.google.android.stardroid.share.rememberShareCompositor
import com.google.android.stardroid.startup.Experiment
import com.google.android.stardroid.startup.ExperimentConfig
import com.google.android.stardroid.ui.calibration.CompassCalibrationViewModel
import com.google.android.stardroid.ui.common.WidgetsSheet
import com.google.android.stardroid.ui.common.widgetOffers
import com.google.android.stardroid.ui.layers.LayersViewModel
import com.google.android.stardroid.ui.location.LocationViewModel
import com.google.android.stardroid.ui.objectinfo.ObjectInfoViewModel
import com.google.android.stardroid.ui.objectinfo.WidgetPromoRow
import com.google.android.stardroid.ui.search.SearchViewModel
import com.google.android.stardroid.ui.timetravel.TimeTravelViewModel
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Android's map destination: the shared [MapScreen] over what only Android has — the GL sky and
 * its Compose gesture detector, the CameraX plane under it for through-camera mode, sharing the
 * sky, the home-screen widgets, and the Geoapify key from the build.
 */
@Composable
fun MapRoute(
    glSurfaceView: GLSurfaceView,
    snackbarHostState: SnackbarHostState,
    mapViewModel: MapViewModel,
    layersViewModel: LayersViewModel,
    timeTravelViewModel: TimeTravelViewModel,
    searchViewModel: SearchViewModel,
    objectInfoViewModel: ObjectInfoViewModel,
    locationViewModel: LocationViewModel,
    calibrationViewModel: CompassCalibrationViewModel,
    sensorWarningSuppressed: Boolean,
    onOpenSettings: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenTutorial: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenWhatsNew: () -> Unit,
    onOpenSupport: () -> Unit,
    onOpenTonight: () -> Unit,
    onOpenCalibration: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRequestAutoLocation: () -> Unit,
    onOpenAppSettings: () -> Unit,
    sharingEnabled: Boolean,
    onCardShown: (String) -> Unit,
    onCardClosed: (String) -> Unit,
    onSearchStarted: (String?) -> Unit,
    onSearchEnded: (objectId: String?, back: Boolean) -> Unit,
    // Through-camera mode (camera-ar-mode.md/D64): the CameraX edge and permission hooks.
    arCamera: SkyCameraPreview,
    hasCameraPermission: () -> Boolean,
    onRequestCameraPermission: () -> Unit,
    experimentConfig: ExperimentConfig = ExperimentConfig.Static,
) {
    // Through-camera mode and sharing are independently flagged. Camera-on is session state
    // (D64) and sharing is a one-shot action, so neither leaves anything stranded when a flag
    // flips off mid-flight: the entry points simply stop being offered.
    val cameraArEnabled = experimentConfig.isEnabled(Experiment.CAMERA_AR)
    val shareEnabled = experimentConfig.isEnabled(Experiment.SHARE_SKY)
    // The share stamp is a tuning aid: beta (via the flag) and debug builds only.
    val debugStampAvailable =
        BuildConfig.DEBUG || experimentConfig.isEnabled(Experiment.AR_DEBUG_STAMP)
    var showWidgetsSheet by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val arModeOn by mapViewModel.arMode.collectAsStateWithLifecycle()
    val previewLuma by mapViewModel.arPreviewLuma.collectAsStateWithLifecycle()
    val appliedScrim by remember {
        mapViewModel.renderState.map { it.cameraScrim }
    }.collectAsStateWithLifecycle(0.0)
    val capture: ArCaptureViewModel = viewModel()
    val shareLayouts = capture.shareLayouts
    // Don't hold ~25 MB of layouts once the camera layer is off.
    LaunchedEffect(arModeOn) { if (!arModeOn) capture.shareLayouts = null }
    val shareFailedMessage = stringResource(R.string.share_failed_message)
    val noMailAppMessage = stringResource(R.string.share_to_developer_no_app)
    val photoSavedMessage = stringResource(R.string.photo_saved_message)
    val saveFailedMessage = stringResource(R.string.photo_save_failed_message)
    val compositor = rememberShareCompositor()
    val startShare: (String?) -> Unit = { timeLabel ->
        if (sharingEnabled) mapViewModel.logMenuItem(AnalyticsEvents.SHARE_SKY_LABEL)
        scope.launch {
            val map = if (arModeOn) SkyShare.captureMap(glSurfaceView) else null
            val pointingBefore = if (map != null) mapViewModel.arStampPointing() else null
            // The one place the stamp's availability and the user's switch are combined.
            val stampOn = debugStampAvailable && capture.debugStamp && pointingBefore != null
            var still: Bitmap? = null
            val track = mutableListOf<ArStampPointing>()
            // Samples the pose through the exposure so the stamp shows how the phone drifted.
            val sampler =
                if (stampOn) {
                    track += pointingBefore
                    launch {
                        while (isActive && track.size < STAMP_TRACK_MAX_SAMPLES) {
                            delay(STAMP_TRACK_INTERVAL_MS)
                            track += mapViewModel.arStampPointing()
                        }
                    }
                } else {
                    null
                }
            try {
                still =
                    if (map != null) {
                        arCamera.takeStill(capture.stillMode, diagnostics = stampOn)
                    } else {
                        null
                    }
                sampler?.cancel()
                if (map != null && still != null) {
                    // The composites use the scrim exactly as rendered (night floor included).
                    val scrim = mapViewModel.renderState.first().cameraScrim
                    val stamp =
                        if (stampOn) {
                            debugStampLines(
                                context,
                                mapViewModel,
                                arCamera,
                                pointingBefore,
                                track,
                                map,
                                still,
                                scrim,
                            )
                        } else {
                            null
                        }
                    capture.stamped = stamp != null
                    capture.shareLayouts =
                        SkyShare.arShareLayouts(
                            context,
                            compositor,
                            map,
                            still,
                            scrim,
                            timeLabel,
                            stamp,
                        )
                } else if (
                    // Reached only when the AR capture failed; the non-AR path is share-only.
                    !sharingEnabled ||
                    !SkyShare.shareSky(context, glSurfaceView, compositor, timeLabel)
                ) {
                    snackbarHostState.showSnackbar(shareFailedMessage)
                }
            } finally {
                sampler?.cancel()
                // We own both captures (SkyShare never recycles what it is handed), and the
                // null-still path falls back to shareSky, which takes its own capture.
                map?.recycle()
                still?.recycle()
            }
        }
    }

    MapScreen(
        snackbarHostState,
        mapViewModel,
        layersViewModel,
        timeTravelViewModel,
        searchViewModel,
        objectInfoViewModel,
        locationViewModel,
        calibrationViewModel,
        sensorWarningSuppressed = sensorWarningSuppressed,
        onOpenSettings = onOpenSettings,
        onOpenGallery = onOpenGallery,
        onOpenTutorial = onOpenTutorial,
        onOpenHelp = onOpenHelp,
        onOpenWhatsNew = onOpenWhatsNew,
        onOpenSupport = onOpenSupport,
        onOpenTonight = onOpenTonight,
        onOpenCalibration = onOpenCalibration,
        onRequestLocationPermission = onRequestLocationPermission,
        onRequestAutoLocation = onRequestAutoLocation,
        onOpenAppSettings = onOpenAppSettings,
        // This route's own sheets cover the map as the shared ones do.
        covered = showWidgetsSheet || shareLayouts != null,
        mapApiKey =
            stringResource(R.string.geoapify_maps_api_key)
                .takeUnless { it == "unset" || it.isEmpty() },
        onShareSky = startShare.takeIf { shareEnabled },
        onOpenWidgets = { showWidgetsSheet = true },
        widgetPromoRow = { placed, sunCard -> WidgetPromoRow(placed, sunCard) },
        onCardShown = onCardShown,
        onCardClosed = onCardClosed,
        onSearchStarted = onSearchStarted,
        onSearchEnded = onSearchEnded,
        hasArCamera = arCamera.hasCamera && cameraArEnabled,
        hasCameraPermission = hasCameraPermission,
        onRequestCameraPermission = onRequestCameraPermission,
        arExtraControls = {
            StillModeControl(capture, arCamera, previewLuma, appliedScrim, debugStampAvailable)
        },
    ) { onTap, onDoubleTap ->
        // The camera layer's plumbing lives while the layer is on: the preview binds under the
        // GL surface, the view model's zoom/exposure decisions reach the hardware, and leaving
        // composition (toggle off, navigation away) unbinds and releases the camera. The camera
        // plane sits under the (translucent, media-overlay) GL surface — the stacked-surface
        // compositing model of camera-ar-mode.md/D64, Option A.
        if (arModeOn) {
            LaunchedEffect(Unit) {
                mapViewModel.arZoomRatio.collect { arCamera.setZoomRatio(it) }
            }
            LaunchedEffect(Unit) {
                mapViewModel.arExposureIndex.collect { arCamera.setExposureIndex(it) }
            }
            LaunchedEffect(Unit) {
                mapViewModel.arManualExposure.collect { arCamera.setManualExposure(it) }
            }
            AndroidView(
                factory = { viewContext ->
                    PreviewView(viewContext).also { view ->
                        // The FOV maths needs the preview's real aspect: displayMetrics can
                        // exclude system bars the view still fills, skewing the map's FOV.
                        view.doOnLayout {
                            // The layer may have been toggled off before the first layout.
                            if (!view.isAttachedToWindow) return@doOnLayout
                            val long = maxOf(it.width, it.height).toDouble()
                            val short = minOf(it.width, it.height).toDouble()
                            arCamera.bind(
                                previewView = view,
                                lifecycleOwner = lifecycleOwner,
                                viewAspectLongOverShort = long / short,
                                onPreviewLuma = mapViewModel::onArPreviewLuma,
                                onReady = mapViewModel::onArCameraReady,
                            )
                        }
                    }
                },
                modifier = Modifier.matchParentSize(),
            )
            DisposableEffect(Unit) {
                onDispose { arCamera.unbind() }
            }
        }
        AndroidView(
            factory = {
                // Activity-owned view: a stale holder may still parent it, and addView would throw.
                (glSurfaceView.parent as? ViewGroup)?.removeView(glSurfaceView)
                glSurfaceView
            },
            modifier = Modifier.matchParentSize(),
        )

        // Transparent gesture layer above the GL surface. The detector outlives recompositions
        // (it restarts only when the screen's size does), so it calls through to the latest
        // tap handlers.
        val currentOnTap by rememberUpdatedState(onTap)
        val currentOnDoubleTap by rememberUpdatedState(onDoubleTap)
        var screenShortSidePx by remember { mutableIntStateOf(0) }
        Box(
            Modifier
                .matchParentSize()
                .onSizeChanged { screenShortSidePx = min(it.width, it.height) }
                .pointerInput(screenShortSidePx) {
                    detectSkyGestures(
                        mapViewModel,
                        screenShortSidePx = { screenShortSidePx },
                        onTap = { currentOnTap(it) },
                        onDoubleTap = { currentOnDoubleTap() },
                    )
                },
        )

        if (arCamera.capturingNight) {
            HoldStillMessage(Modifier.align(Alignment.Center))
        }
        val alignHintSeen by mapViewModel.arAlignHintSeen.collectAsStateWithLifecycle()
        if (arModeOn && alignHintSeen == false) {
            AlignHintBanner(
                onDismiss = mapViewModel::dismissArAlignHint,
                // The camera panel covers the top of the screen.
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }

    shareLayouts?.let { layouts ->
        ShareLayoutSheet(
            layouts = layouts,
            title =
                stringResource(
                    if (sharingEnabled) {
                        R.string.share_chooser_title
                    } else {
                        R.string.save_chooser_title
                    },
                ),
            onPick = { image ->
                capture.shareLayouts = null
                val picked = image.asAndroidBitmap()
                // NonCancellable: a rotation mid-save must not swallow the share.
                scope.launch(NonCancellable) {
                    // Saved so it can be shared again later; the saved copy is what is sent.
                    val saved = SkyShare.saveToGallery(context, picked)
                    when {
                        !sharingEnabled ->
                            snackbarHostState.showSnackbar(
                                if (saved != null) photoSavedMessage else saveFailedMessage,
                            )
                        saved != null -> SkyShare.sendUri(context, saved)
                        else -> SkyShare.sendBitmap(context, picked)
                    }
                }
            },
            onDismiss = { capture.shareLayouts = null },
            belowLayouts = {
                if (capture.stamped && sharingEnabled) {
                    SendToDeveloper {
                        capture.shareLayouts = null
                        scope.launch(NonCancellable) {
                            val sent =
                                SkyShare.sendToDeveloper(
                                    context,
                                    layouts.sideBySide.asAndroidBitmap(),
                                    context.getString(R.string.support_email),
                                    context.getString(R.string.share_to_developer_subject),
                                )
                            if (!sent) snackbarHostState.showSnackbar(noMailAppMessage)
                        }
                    }
                }
            },
        )
    }

    if (showWidgetsSheet) {
        WidgetsSheet(widgetOffers, onDismiss = { showWidgetsSheet = false })
    }
}

/**
 * TODO(night-still): remove, or localize the strings, once tuned.
 *
 * Switches the share still between auto exposure and the vendor night mode. Greyed with the
 * reason when the device offers no night mode.
 */
@Composable
private fun StillModeControl(
    capture: ArCaptureViewModel,
    arCamera: SkyCameraPreview,
    previewLuma: Double,
    appliedScrim: Double,
    debugStampAvailable: Boolean,
) {
    val night = capture.stillMode == SkyCameraPreview.StillMode.NIGHT
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(
                checked = night && arCamera.nightAvailable,
                enabled = arCamera.nightAvailable,
                onCheckedChange = {
                    capture.stillMode =
                        if (it) {
                            SkyCameraPreview.StillMode.NIGHT
                        } else {
                            SkyCameraPreview.StillMode.AUTO
                        }
                },
            )
            Text(
                "Night photo",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
        if (debugStampAvailable) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = capture.debugStamp,
                    onCheckedChange = { capture.debugStamp = it },
                )
                Text(
                    "Debug stamp on shared image",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
        }
        Text(
            "Preview brightness ${(previewLuma * 100).roundToInt()}% " +
                "· camera dimmed ${(appliedScrim * 100).roundToInt()}%",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!arCamera.nightAvailable) {
            Text(
                "Night not offered here (${arCamera.extensionReport})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** TODO(ar-debug-stamp): temporary, with the stamp. Asks testers to email us the picture. */
@Composable
private fun SendToDeveloper(onClick: () -> Unit) {
    Text(
        stringResource(R.string.share_to_developer_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 16.dp),
    )
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    ) {
        Text(stringResource(R.string.share_to_developer))
    }
}

/** First use of through-camera mode: the align gesture can't be discovered by chance. */
@Composable
private fun AlignHintBanner(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.End,
        modifier =
            modifier
                // Clear of the button columns on either side.
                .padding(horizontal = 96.dp)
                .background(Color.Black.copy(alpha = 0.8f), RoundedCornerShape(16.dp))
                .padding(start = 20.dp, top = 12.dp, end = 8.dp),
    ) {
        Text(
            stringResource(R.string.ar_align_hint),
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(end = 12.dp),
        )
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.ar_align_hint_dismiss)) }
    }
}

/** Shown over the sky while a night photo is taken, wherever the controls are. */
@Composable
private fun HoldStillMessage(modifier: Modifier = Modifier) {
    Text(
        "Hold still…",
        color = Color.White,
        style = MaterialTheme.typography.titleMedium,
        modifier =
            modifier
                .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                .padding(horizontal = 20.dp, vertical = 10.dp),
    )
}

/**
 * v1's `DragRotateZoomGestureDetector` + `GestureInterpreter` in Compose terms: per-event
 * pan/zoom/rotate deltas to the view model, plus v1's fling — velocity is tracked while the
 * gesture stays one-fingered and handed to [MapViewModel.onFling] on lift; a touch-down stops
 * any running fling (v1 `onDown`). Two-finger gestures never fling, exactly as v1's
 * `GestureDetector` never saw multitouch flings. iOS's UIKit recognizers do the same in
 * `MapViewController`.
 */
private suspend fun PointerInputScope.detectSkyGestures(
    mapViewModel: MapViewModel,
    screenShortSidePx: () -> Int,
    onTap: (Offset) -> Unit,
    onDoubleTap: () -> Unit,
) {
    // Double-tap state survives across gestures: two taps close in time and space are a
    // double tap (the first still fires onTap immediately — chrome toggling and identify
    // must not lag behind a wait-for-second-tap timeout).
    var lastTapUptimeMillis = 0L
    var lastTapPosition = Offset.Zero
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        mapViewModel.stopFling()
        mapViewModel.stopLeveling()
        mapViewModel.onGestureStart()
        val velocityTracker = VelocityTracker()
        velocityTracker.addPosition(down.uptimeMillis, down.position)
        var sawSecondFinger = false
        var maxTravelPx = 0f
        while (true) {
            val event = awaitPointerEvent()
            var pressed = 0
            val changes = event.changes
            for (i in 0 until changes.size) {
                if (changes[i].pressed) {
                    pressed++
                }
            }
            if (pressed == 0) break
            if (pressed > 1) sawSecondFinger = true
            val pan = event.calculatePan()
            if (pan != Offset.Zero) {
                mapViewModel.onDrag(pan.x, pan.y, screenShortSidePx(), pointerCount = pressed)
            }
            val zoom = event.calculateZoom()
            if (zoom != 1f) mapViewModel.onStretch(zoom)
            val rotation = event.calculateRotation()
            if (rotation != 0f) mapViewModel.onRotate(rotation)
            if (pressed == 1) {
                var change: PointerInputChange? = null
                for (i in 0 until changes.size) {
                    if (changes[i].pressed) {
                        change = changes[i]
                        break
                    }
                }
                if (change != null) {
                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    maxTravelPx =
                        max(maxTravelPx, (change.position - down.position).getDistance())
                }
            }
        }
        if (!sawSecondFinger) {
            // One finger that never left the touch slop is a tap (v1 onSingleTapUp), not a
            // fling — a sub-slop "fling" would nudge the manual camera for no visible reason.
            if (maxTravelPx < viewConfiguration.touchSlop) {
                val isDoubleTap =
                    lastTapUptimeMillis != 0L &&
                        down.uptimeMillis - lastTapUptimeMillis <=
                        viewConfiguration.doubleTapTimeoutMillis &&
                        (down.position - lastTapPosition).getDistance() <=
                        DOUBLE_TAP_SLOP_DP.dp.toPx()
                if (isDoubleTap) {
                    // Consume the pair: a triple tap is a double plus a fresh single.
                    lastTapUptimeMillis = 0L
                    onDoubleTap()
                } else {
                    lastTapUptimeMillis = down.uptimeMillis
                    lastTapPosition = down.position
                    onTap(down.position)
                }
            } else {
                val velocity = velocityTracker.calculateVelocity()
                mapViewModel.onFling(velocity.x, velocity.y, screenShortSidePx())
            }
        }
        // v1 fired onGestureEnd for every lifted gesture; the leveler springs alongside any
        // fling (they move different axes: the fling drags, the leveler rolls).
        if (sawSecondFinger || maxTravelPx >= viewConfiguration.touchSlop) {
            mapViewModel.onGestureEnd()
        }
    }
}

/** Max distance between two taps that still counts as a double tap (in dp). */
private const val DOUBLE_TAP_SLOP_DP = 32

// TODO(ar-debug-stamp): pose sampling through the exposure; capped so a hung capture can't grow it.
private const val STAMP_TRACK_INTERVAL_MS = 250L
private const val STAMP_TRACK_MAX_SAMPLES = 120
