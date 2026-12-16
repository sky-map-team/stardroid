/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.map

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.flowWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.catalog.ObjectInfo
import com.google.android.stardroid.render.api.LayerId
import com.google.android.stardroid.time.TimeTravelEventType
import com.google.android.stardroid.time.TimeTravelState
import com.google.android.stardroid.ui.calibration.CompassCalibrationViewModel
import com.google.android.stardroid.ui.common.SystemBackHandler
import com.google.android.stardroid.ui.common.rememberDateTimeFormatter
import com.google.android.stardroid.ui.layers.LayersViewModel
import com.google.android.stardroid.ui.location.LocationSheet
import com.google.android.stardroid.ui.location.LocationStateDialogs
import com.google.android.stardroid.ui.location.LocationViewModel
import com.google.android.stardroid.ui.location.ManualLocationEntryDialog
import com.google.android.stardroid.ui.location.rememberLocationSetMessage
import com.google.android.stardroid.ui.objectinfo.Bookmark
import com.google.android.stardroid.ui.objectinfo.ImageExpandOverlay
import com.google.android.stardroid.ui.objectinfo.ObjectInfoCard
import com.google.android.stardroid.ui.objectinfo.ObjectInfoViewModel
import com.google.android.stardroid.ui.objectinfo.WidgetPromo
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.ar_alignment_adjusted_message
import com.google.android.stardroid.ui.resources.ar_auto_mode_snackbar
import com.google.android.stardroid.ui.resources.ar_permission_denied
import com.google.android.stardroid.ui.resources.ar_permission_settings_action
import com.google.android.stardroid.ui.resources.auto_level_off_toast
import com.google.android.stardroid.ui.resources.auto_level_on_toast
import com.google.android.stardroid.ui.resources.hud_alignment_reset_message
import com.google.android.stardroid.ui.resources.label_size_hint_action
import com.google.android.stardroid.ui.resources.label_size_hint_message
import com.google.android.stardroid.ui.resources.no_sensor_warning
import com.google.android.stardroid.ui.resources.no_sensor_warning_dismiss
import com.google.android.stardroid.ui.resources.share_sky_time_label
import com.google.android.stardroid.ui.resources.snackbar_action_undo
import com.google.android.stardroid.ui.resources.sun_wont_set_message
import com.google.android.stardroid.ui.resources.time_travel_anchor_ground_hint
import com.google.android.stardroid.ui.resources.time_travel_anchor_sky_hint
import com.google.android.stardroid.ui.resources.time_travel_event_unavailable
import com.google.android.stardroid.ui.search.GuidancePhase
import com.google.android.stardroid.ui.search.SearchChip
import com.google.android.stardroid.ui.search.SearchGeometry
import com.google.android.stardroid.ui.search.SearchOverlay
import com.google.android.stardroid.ui.search.SearchSource
import com.google.android.stardroid.ui.search.SearchView
import com.google.android.stardroid.ui.search.SearchViewModel
import com.google.android.stardroid.ui.search.TargetStatus
import com.google.android.stardroid.ui.search.rememberSearchRingState
import com.google.android.stardroid.ui.timetravel.TimeTravelChip
import com.google.android.stardroid.ui.timetravel.TimeTravelDialog
import com.google.android.stardroid.ui.timetravel.TimeTravelFlash
import com.google.android.stardroid.ui.timetravel.TimeTravelPlayer
import com.google.android.stardroid.ui.timetravel.TimeTravelViewModel
import com.google.android.stardroid.ui.timetravel.sharedSkyTimeLabel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** What [ImageExpandOverlay] needs from an [ObjectInfo] — small enough to survive rotation. */
private data class ExpandedImage(val imageRef: String, val name: String, val credit: String?)

private val ExpandedImageSaver =
    Saver<ExpandedImage?, List<String?>>(
        save = { it?.let { image -> listOf(image.imageRef, image.name, image.credit) } },
        restore = { saved ->
            val imageRef = saved.getOrNull(0) ?: return@Saver null
            val name = saved.getOrNull(1) ?: return@Saver null
            ExpandedImage(imageRef, name, saved.getOrNull(2))
        },
    )

/**
 * The map screen, on both platforms (D137): the host's sky behind the shared control overlay.
 *
 * The host draws the sky in [sky] (Android's GL surface, iOS's Metal view) and handles its
 * gestures itself, reporting two of them back: a still tap, in pixels from the screen's top-left,
 * and a double tap. Pan, zoom, rotate and fling go straight to [MapViewModel] as v1-shaped deltas
 * (`MapMover`); the camera and scene flows reach the renderer through each host's `RenderBinder`,
 * not through composition.
 *
 * [covered] says the host is drawing something over the map: iOS's pages and startup screens,
 * Android's own sheets. The map's dialogs, its object card and the calibration nudge wait until
 * it clears. Android's other screens are navigation destinations, where the map isn't composed
 * at all.
 */
@Composable
fun MapScreen(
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
    onOpenSupport: (() -> Unit)?,
    onOpenTonight: (() -> Unit)?,
    onOpenCalibration: () -> Unit,
    // Null where the system's own prompt is the rationale (iOS).
    onRequestLocationPermission: (() -> Unit)?,
    onRequestAutoLocation: () -> Unit,
    onOpenAppSettings: () -> Unit,
    covered: Boolean = false,
    // Whether the map is bare, for a host with something to raise that mustn't interrupt.
    onIdleChanged: (Boolean) -> Unit = {},
    // The location sheet's map preview; null leaves the preview out.
    mapApiKey: String? = null,
    // Null leaves sharing out: the SHARE_SKY experiment is off, or the platform can't share yet.
    // timeLabel is what to print on the image while time travelling, when the drawn sky isn't
    // the present one.
    onShareSky: ((timeLabel: String?) -> Unit)? = null,
    // Null leaves the Widgets row out: no widget is on offer.
    onOpenWidgets: (() -> Unit)? = null,
    // The object card's moon-widget promotion; null leaves it out.
    widgetPromoRow: (@Composable (placed: Boolean, sunCard: Boolean) -> Unit)? = null,
    // The map's cards and searches coming and going, by object id, so the host can return to
    // the Tonight sheet after the one it started (D151p). back: ended by Back, not by Cancel.
    onCardShown: (String) -> Unit = {},
    onCardClosed: (String) -> Unit = {},
    onSearchStarted: (String?) -> Unit = {},
    onSearchEnded: (objectId: String?, back: Boolean) -> Unit = { _, _ -> },
    // Through-camera mode (camera-ar-mode.md/D64): whether the Layers sheet offers it (the
    // CAMERA_AR experiment folded in), and the permission hooks. The camera itself is the
    // host's, under its sky.
    hasArCamera: Boolean = false,
    hasCameraPermission: () -> Boolean = { false },
    onRequestCameraPermission: () -> Unit = {},
    // Extra rows for the AR control panel (host-specific camera options); null adds none.
    arExtraControls: (@Composable () -> Unit)? = null,
    sky: @Composable BoxScope.(onTap: (Offset) -> Unit, onDoubleTap: () -> Unit) -> Unit,
) {
    val referenceFrame by mapViewModel.referenceFrame.collectAsStateWithLifecycle()
    val nightMode by mapViewModel.nightMode.collectAsStateWithLifecycle()
    val timeTravelState by timeTravelViewModel.state.collectAsStateWithLifecycle()
    val camera by mapViewModel.camera.collectAsStateWithLifecycle()
    val searchTarget by searchViewModel.target.collectAsStateWithLifecycle()
    // The guide ring's phase, here so the search chip can follow it (search.md, slice B).
    val searchRing = rememberSearchRingState(searchTarget?.session)
    var searchBarTopPx by remember { mutableIntStateOf(0) }
    val hapticFeedbackOn by searchViewModel.hapticFeedback.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val objectInfoCard by objectInfoViewModel.card.collectAsStateWithLifecycle()
    val objectLive by objectInfoViewModel.live.collectAsStateWithLifecycle()
    val objectSaved by objectInfoViewModel.saved.collectAsStateWithLifecycle()
    val widgetPromo by objectInfoViewModel.widgetPromo.collectAsStateWithLifecycle()
    val widgetPromoIsSun by objectInfoViewModel.widgetPromoIsSun.collectAsStateWithLifecycle()
    val locationState by locationViewModel.state.collectAsStateWithLifecycle()
    val manualLocationMode by locationViewModel.manualMode.collectAsStateWithLifecycle()
    val locationStartResolved by locationViewModel.startResolved.collectAsStateWithLifecycle()
    // Saveable so the sheet/dialogs survive rotation — otherwise the dialog dismisses and the
    // rememberSaveable date/time inside it is thrown away with it.
    var showLayersSheet by rememberSaveable { mutableStateOf(false) }
    // The layer whose options the sheet opens expanded, from the rail's help popup.
    var layersSheetFocus by rememberSaveable { mutableStateOf<String?>(null) }
    var showOverflowSheet by rememberSaveable { mutableStateOf(false) }
    var showTimeTravelDialog by rememberSaveable { mutableStateOf(false) }
    var showSearchView by rememberSaveable { mutableStateOf(false) }
    // Which part of the search view a card was opened from, for its Find's `search_source`.
    var searchInfoSource by remember { mutableStateOf(SearchSource.TYPED) }
    var showLocationSheet by rememberSaveable { mutableStateOf(false) }
    var showManualLocationDialog by rememberSaveable { mutableStateOf(false) }
    // The Tonight sheet's no-location line opens the same sheet as the menu's location item.
    // Always consumed, and dropped while something covers the map, so it can't open later.
    val locationSheetRequested by locationViewModel.sheetRequested.collectAsStateWithLifecycle()
    LaunchedEffect(locationSheetRequested) {
        if (locationSheetRequested) {
            if (!covered) showLocationSheet = true
            locationViewModel.sheetRequestHandled()
        }
    }
    // Saveable via its own imageRef/name/credit strings — ObjectInfo itself isn't parcelable
    // and the full card doesn't need to survive rotation, just what the overlay renders.
    var expandedImage by rememberSaveable(stateSaver = ExpandedImageSaver) {
        mutableStateOf<ExpandedImage?>(null)
    }
    // v1 FullscreenControlsManager: the buttons flash briefly on entry so users learn where
    // they live, then hide; a tap on the sky toggles them so the map stays unobscured.
    var chromeVisible by rememberSaveable { mutableStateOf(true) }
    var chromeToggledByUser by rememberSaveable { mutableStateOf(false) }
    // Null while the stored value is still loading — the timer waits rather than guessing.
    val chromeEverToggled by mapViewModel.chromeEverToggled.collectAsStateWithLifecycle()
    LaunchedEffect(chromeToggledByUser, chromeEverToggled, covered) {
        // Until someone has worked the toggle at least once, the chrome stays up: a first-run
        // user who has never seen it hide has no way to know a sky tap brings it back. Once
        // they have done it themselves, the auto-hide resumes for every later run. The flash
        // is for the user to see, so it waits for anything drawn over the map to go.
        if (!covered && !chromeToggledByUser && chromeEverToggled == true) {
            delay(INITIAL_CHROME_FLASH_MS)
            chromeVisible = false
        }
    }
    var screenSize by remember { mutableStateOf(IntSize.Zero) }
    val bottomEdge = remember { BottomEdgeTracker() }
    // Saveable for rotation only: every trip starts expanded.
    var playerCollapsed by rememberSaveable { mutableStateOf(false) }
    val travelling = timeTravelState != TimeTravelState.REAL_TIME
    LaunchedEffect(travelling) { if (!travelling) playerCollapsed = false }
    var playerHeightPx by remember { mutableIntStateOf(0) }
    var chipHeightPx by remember { mutableIntStateOf(0) }
    // A drag on the time scrubber: the chrome fades so the sky being scrubbed shows.
    var timeScrubbing by remember { mutableStateOf(false) }
    LaunchedEffect(travelling) { if (!travelling) timeScrubbing = false }
    // Identify needs px-per-dp to size its label-inclusive tap tolerance.
    val tapDensity = LocalDensity.current.density

    // Activating a target closes the search view and, in manual mode, teleports to it (v1).
    // Keyed on the search, not the target, so a tracked satellite's position updates don't
    // re-aim the map, and picking the same object again still closes the view. Saveable, so a
    // rotation with a target held doesn't close a search view opened since; cleared with the
    // target, as sessions count from 1 again in a new process.
    var handledSession by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(searchTarget?.session) {
        val target = searchTarget
        if (target == null) {
            handledSession = null
        } else if (target.session != handledSession) {
            handledSession = target.session
            showSearchView = false
            mapViewModel.aimAt(target.direction, target.fovDeg)
        }
    }
    // v1: the hardware BACK key ends an active search (on iOS, the edge swipe).
    SystemBackHandler(enabled = searchTarget != null && !covered) {
        val ended = searchTarget?.objectId?.value
        searchViewModel.cancelSearch()
        onSearchEnded(ended, true)
    }
    // A search that goes any other way (its cancel button, or cleared by code) ends without Back.
    val searchId = searchTarget?.objectId?.value
    var searching by remember { mutableStateOf(false) }
    var lastSearchId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(searchTarget != null, searchId) {
        if (searchTarget != null) {
            onSearchStarted(searchId)
        } else if (searching) {
            onSearchEnded(lastSearchId, false)
        }
        searching = searchTarget != null
        lastSearchId = searchId
    }
    // Every way a card goes counts as closing it, not just its own buttons.
    val cardId = objectInfoCard?.id?.value
    var lastCardId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(cardId) {
        val previous = lastCardId
        lastCardId = cardId
        if (cardId != null) {
            onCardShown(cardId)
        } else if (previous != null) {
            onCardClosed(previous)
        }
    }

    // The notices' text, read here: the snackbars are shown from effects and gesture callbacks,
    // outside composition, and should follow the app's language as the rest of the screen does.
    val undoAction = stringResource(Res.string.snackbar_action_undo)
    val alignmentAdjustedMessage = stringResource(Res.string.ar_alignment_adjusted_message)
    val labelSizeHintMessage = stringResource(Res.string.label_size_hint_message)
    val labelSizeHintAction = stringResource(Res.string.label_size_hint_action)
    val arPermissionDeniedMessage = stringResource(Res.string.ar_permission_denied)
    val arPermissionSettingsAction = stringResource(Res.string.ar_permission_settings_action)
    val autoLevelOnMessage = stringResource(Res.string.auto_level_on_toast)
    val autoLevelOffMessage = stringResource(Res.string.auto_level_off_toast)
    val alignmentResetMessage = stringResource(Res.string.hud_alignment_reset_message)
    val arAutoModeMessage = stringResource(Res.string.ar_auto_mode_snackbar)
    val groundAnchorHint = stringResource(Res.string.time_travel_anchor_ground_hint)
    val skyAnchorHint = stringResource(Res.string.time_travel_anchor_sky_hint)

    // Only over the bare map, so the reminder never lands on a sheet the user is working in.
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var gracePeriodPassed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!gracePeriodPassed) {
            delay(CALIBRATION_STARTUP_GRACE_MS)
            gracePeriodPassed = true
        }
    }
    val mapIdle =
        !covered && !showSearchView && !showTimeTravelDialog && !showLayersSheet &&
            !showOverflowSheet && !showLocationSheet && !showManualLocationDialog &&
            objectInfoCard == null && expandedImage == null
    LaunchedEffect(mapIdle) { onIdleChanged(mapIdle) }
    LaunchedEffect(calibrationViewModel, lifecycleOwner, gracePeriodPassed && mapIdle) {
        if (gracePeriodPassed && mapIdle) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                calibrationViewModel.monitorLowAccuracy()
            }
        }
    }
    // The reminder is the ViewModel's state, so it hides while something covers the map and
    // comes back after; clearing it (recovery to High, or any of its buttons) cancels the
    // showSnackbar call, which takes the snackbar down.
    val compassReminder by calibrationViewModel.reminder.collectAsStateWithLifecycle()
    val compassReminderVisuals =
        rememberCompassReminderVisuals(
            onShowMe = {
                calibrationViewModel.showMeChosen()
                mapViewModel.logCalibrationOpened(AnalyticsEvents.CALIBRATION_SOURCE_SNACKBAR)
                onOpenCalibration()
            },
            onDismiss = calibrationViewModel::dismissReminder,
            onStop = calibrationViewModel::stopReminders,
        )
    LaunchedEffect(compassReminder, mapIdle) {
        val reminder = compassReminder
        if (reminder != null && mapIdle) {
            snackbarHostState.showSnackbar(compassReminderVisuals(reminder))
            calibrationViewModel.reminderTimedOut()
        }
    }

    // The track's object strip follows the search target.
    val scrubberObject = searchTarget?.objectId
    LaunchedEffect(scrubberObject) { timeTravelViewModel.setScrubberObject(scrubberObject) }

    // The per-event search target, aimed once time travel's clock has arrived. The travel
    // flash and notices are TimeTravelFlash's, over the sky below.
    LaunchedEffect(Unit) {
        // A preset aims on its own: nobody searched for it, so it stays out of Recent.
        timeTravelViewModel.searchTargets.collect {
            searchViewModel.selectById(it, addToRecent = false)
        }
    }

    // v1's "Location set to X" toast, shown on every fresh fix or manual entry — now a
    // snackbar so night mode can tint it.
    val locationSetMessage = rememberLocationSetMessage()
    LaunchedEffect(locationViewModel, lifecycleOwner) {
        locationViewModel.toasts
            .flowWithLifecycle(lifecycleOwner.lifecycle, Lifecycle.State.STARTED)
            .collect { toast ->
                launch { snackbarHostState.showSnackbar(locationSetMessage(toast)) }
            }
    }

    val arModeOn by mapViewModel.arMode.collectAsStateWithLifecycle()
    // Shared by the Layers-sheet row and the rail item.
    val onSetArMode: (Boolean) -> Unit = { on ->
        if (on && !hasCameraPermission()) {
            // The host's grant path enables the layer; denial lands in arPermissionDenials
            // above.
            onRequestCameraPermission()
        } else {
            val wasManual = referenceFrame == ReferenceFrame.MANUAL
            if (mapViewModel.setArMode(on) && on && wasManual) {
                scope.launch { snackbarHostState.showSnackbar(arAutoModeMessage) }
            }
        }
    }
    // Drag-to-align receipts (D64): every finished alignment gesture gets a visible
    // acknowledgement with a whole-gesture undo.
    LaunchedEffect(Unit) {
        mapViewModel.arAlignmentReceipts.collect {
            val result =
                snackbarHostState.showSnackbar(
                    alignmentAdjustedMessage,
                    actionLabel = undoAction,
                    duration = SnackbarDuration.Short,
                )
            if (result == SnackbarResult.ActionPerformed) mapViewModel.undoAlignmentDrag()
        }
    }
    LaunchedEffect(Unit) {
        mapViewModel.anchorHints.collect { anchor ->
            snackbarHostState.showSnackbar(
                when (anchor) {
                    TimeTravelAnchor.GROUND -> groundAnchorHint
                    TimeTravelAnchor.SKY -> skyAnchorHint
                },
                duration = SnackbarDuration.Short,
            )
        }
    }
    // The once-ever label-size hint, fired on the first deep zoom: answers "why didn't the
    // names get bigger?" at the moment it is being asked, and hands over the setting that
    // would otherwise go unfound. Long duration — it carries an action worth reading.
    LaunchedEffect(Unit) {
        mapViewModel.labelSizeHints.collect {
            // Drop the replayed value before showing: this collector restarts every time the
            // map re-enters composition (back from Settings or the gallery), and a retained
            // replay cache would re-deliver the hint on each return.
            mapViewModel.labelSizeHints.resetReplayCache()
            val result =
                snackbarHostState.showSnackbar(
                    labelSizeHintMessage,
                    actionLabel = labelSizeHintAction,
                    duration = SnackbarDuration.Long,
                )
            if (result == SnackbarResult.ActionPerformed) onOpenSettings()
        }
    }
    // Permission denials from the host's camera ask: a plain snackbar when the system will
    // ask again, an app-settings action when permanently denied (v1's location shape).
    LaunchedEffect(Unit) {
        mapViewModel.arPermissionDenials.collect { canAskAgain ->
            val result =
                snackbarHostState.showSnackbar(
                    arPermissionDeniedMessage,
                    actionLabel = if (canAskAgain) null else arPermissionSettingsAction,
                    duration = SnackbarDuration.Long,
                )
            if (result == SnackbarResult.ActionPerformed) onOpenAppSettings()
        }
    }

    // A still finger on the sky (v1's onSingleTapUp) that opens no info card toggles the chrome
    // (v1's FullscreenControlsManager).
    val onSkyTap: (Offset) -> Unit = { offset ->
        objectInfoViewModel.onSkyTap(
            xPx = offset.x,
            yPx = offset.y,
            widthPx = screenSize.width,
            heightPx = screenSize.height,
            camera = camera,
            sensorFrame = referenceFrame == ReferenceFrame.SENSOR,
            densityDpPerPx = tapDensity,
            onMiss = {
                chromeToggledByUser = true
                // Persisted, so later runs get v1's auto-hide: they have now seen the chrome go
                // away and come back by their own hand.
                mapViewModel.onChromeToggledByUser()
                chromeVisible = !chromeVisible
            },
        )
    }
    // A double tap in manual mode flips horizon auto-leveling.
    val onSkyDoubleTap: () -> Unit = {
        if (referenceFrame == ReferenceFrame.MANUAL) {
            val enabled = mapViewModel.toggleAutoLevelHorizon()
            scope.launch {
                val result =
                    snackbarHostState.showSnackbar(
                        if (enabled) autoLevelOnMessage else autoLevelOffMessage,
                        actionLabel = undoAction,
                        duration = SnackbarDuration.Short,
                    )
                if (result == SnackbarResult.ActionPerformed) {
                    mapViewModel.toggleAutoLevelHorizon()
                }
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { screenSize = it },
    ) {
        // The host's sky and its gestures, active in both frames: pinch-zoom works even in
        // sensor mode (v1 never disables its ZoomController), while the view model ignores
        // drag/rotate/fling until the user takes the camera manual.
        sky(onSkyTap, onSkyDoubleTap)

        // The time-travel flash over the sky, under the controls, exactly where v1's
        // `view_mask` sat in the layout; its notices are snackbars.
        TimeTravelFlash(
            effects = timeTravelViewModel.effects,
            onNotice = { snackbarHostState.showSnackbar(it) },
            modifier = Modifier.matchParentSize(),
        )

        // The search overlay draws above the sky but never intercepts touch: the sky stays
        // draggable mid-search, as in v1. Only Back or the chip's ✕ end a search.
        searchTarget?.let { target ->
            SearchOverlay(
                camera = camera,
                target = target,
                nightMode = nightMode,
                state = searchRing,
                // Seam for slice C: the strip below the chip's top, once the chip replaces the bar.
                bottomInsetPx =
                    if (searchBarTopPx in 1 until screenSize.height) {
                        screenSize.height - searchBarTopPx
                    } else {
                        0
                    },
                onLanded = {
                    if (hapticFeedbackOn) {
                        // Clicks on every Android API level (Confirm needs 30, the ticks 34);
                        // a light impact on iOS.
                        haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    }
                    searchViewModel.targetReached()
                },
                modifier = Modifier.matchParentSize(),
            )
            // Not part of the chrome, so it stays when the chrome hides. It sits above whatever
            // owns the bottom edge (Zone B, the AR shutter, a snackbar), measured not assumed.
            val localFrame by mapViewModel.localFrame.collectAsStateWithLifecycle()
            val status =
                SearchGeometry.targetStatus(
                    camera,
                    target.direction,
                    localFrame.up,
                    searchRing.phase.onTarget,
                )
            // Below the horizon never compacts: the words are the point.
            val compact =
                searchRing.phase == GuidancePhase.SETTLED &&
                    status.kind == TargetStatus.Kind.IN_VIEW
            AboveBottomEdge(bottomEdge) {
                SearchChip(
                    name = target.name,
                    status = status,
                    compact = compact,
                    onClear = searchViewModel::cancelSearch,
                    modifier =
                        Modifier.onGloballyPositioned {
                            searchBarTopPx = it.positionInRoot().y.roundToInt()
                        },
                    onInfo = target.objectId?.let { id -> { objectInfoViewModel.show(id) } },
                )
            }
        }

        // The chrome shows only when tapped up; a search leaves it alone.
        // The three-zone chrome (D56): layer rail left, primary actions centred right, ⋮
        // overflow. The sheets live outside this container so the auto-hide timer can't
        // dismiss an open sheet.
        //
        // Two nested gates, and the split matters. This outer one only controls *composition*:
        // its exit is a no-op animation that merely lasts as long as the zones' slide-out, so
        // the chrome stays composed long enough to animate away and is then dropped — keeping
        // the HUD flow cold while hidden (WhileSubscribed). The visible/hidden *look* is
        // MapChrome's per-zone `visible` below.
        val chromeShown = chromeVisible
        val landscape = isLandscapeWindow()
        val playerForm = timeTravelPlayerForm(travelling, playerCollapsed, chromeShown)
        // What the chrome makes room for. Keyed on the collapse choice rather than on
        // playerForm, so nothing jumps while the chrome is sliding away.
        val chromePlayerHeight =
            with(LocalDensity.current) {
                when {
                    !travelling -> 0.dp
                    playerCollapsed -> chipHeightPx.toDp()
                    else -> playerHeightPx.toDp()
                }
            }
        AnimatedVisibility(
            visible = chromeShown,
            enter = EnterTransition.None,
            exit = fadeOut(snap(delayMillis = CHROME_ZONE_EXIT_MS)),
            modifier = Modifier.matchParentSize(),
        ) {
            // The zones' own show/hide signal. `transition.targetState` is false on the frame
            // the outer gate starts its exit and true once entering, so the zones animate in
            // on appear and slide out before this container drops them.
            val zonesVisible = transition.targetState == EnterExitState.Visible
            val layerToggles by layersViewModel.toggles.collectAsStateWithLifecycle()
            val skyGradientOn by layersViewModel.skyGradientEnabled.collectAsStateWithLifecycle()
            // Collected here, not at screen level: when the chrome is hidden this content
            // leaves composition and the HUD flow goes cold (WhileSubscribed).
            val hudState by mapViewModel.hudState.collectAsStateWithLifecycle()
            // Null hides the HUD in MapChrome, so the Display toggle simply withholds it; when
            // on, it stays part of the chrome and shows/hides with everything else.
            val hudEnabled by layersViewModel.hudEnabled.collectAsStateWithLifecycle()
            val arUi by mapViewModel.arUi.collectAsStateWithLifecycle()
            val arSpecs by mapViewModel.arCameraSpecs.collectAsStateWithLifecycle()
            // The rail's teaching labels (D83). This content leaves composition whenever the
            // chrome hides (the same property that lets the HUD flow go cold above), so
            // entering it *is* a reveal and the count belongs here.
            //
            // The state is *latched* for the duration of the reveal rather than followed
            // live: recording the reveal immediately advances the stored count, which would
            // otherwise flip this same reveal's `visible` to false a frame later — the
            // farewell showing would vanish instead of fading, and the labels would appear to
            // skip their last outing entirely. Waiting for the first non-null value also keeps
            // a reveal that beats DataStore from being missed.
            val liveRailLabels by mapViewModel.railLabelState.collectAsStateWithLifecycle()
            // Seeded from the flow's current value so the labels can paint on this reveal's
            // very first frame; only a reveal that genuinely beats DataStore starts null and
            // waits. Without the seed the farewell reveal's first composition already carries
            // fadingOut, leaving no full-opacity frame to dissolve from.
            var railLabels by remember { mutableStateOf(liveRailLabels) }
            LaunchedEffect(Unit) {
                val thisReveal = snapshotFlow { liveRailLabels }.filterNotNull().first()
                railLabels = thisReveal
                if (thisReveal.visible) mapViewModel.onRailLabelsRevealed()
            }
            val scrubFade by scrubChromeAlpha(timeScrubbing)
            MapChrome(
                modifier = Modifier.graphicsLayer { alpha = scrubFade },
                visible = zonesVisible,
                railLabels = railLabels,
                playerHeight = chromePlayerHeight,
                toggles = layerToggles,
                onToggleLayer = { id, enabled -> layersViewModel.setEnabled(id, enabled) },
                nightMode = nightMode,
                referenceFrame = referenceFrame,
                sensorsAvailable = mapViewModel.sensorsAvailable,
                arUi = arUi,
                arSpecs = arSpecs,
                onArScrimChange = mapViewModel::setArScrim,
                onArExposureChange = mapViewModel::setArExposureIndex,
                onArIsoFractionChange = mapViewModel::setArIsoFraction,
                onArShutterFractionChange = mapViewModel::setArShutterFraction,
                arExtraControls = arExtraControls,
                skyGradientOn = skyGradientOn,
                onSetSkyGradient = layersViewModel::setSkyGradientEnabled,
                arModeOn = arModeOn.takeIf { hasArCamera },
                onSetArMode = onSetArMode,
                hudState = hudState.takeIf { hudEnabled },
                onResetAlignment = {
                    mapViewModel.resetAlignment()
                    scope.launch {
                        val result =
                            snackbarHostState.showSnackbar(
                                alignmentResetMessage,
                                actionLabel = undoAction,
                                duration = SnackbarDuration.Short,
                            )
                        if (result == SnackbarResult.ActionPerformed) {
                            mapViewModel.undoAlignmentReset()
                        }
                    }
                },
                onToggleReferenceFrame = { mapViewModel.toggleReferenceFrame() },
                onToggleNightMode = { mapViewModel.setNightMode(!nightMode) },
                onOpenSearch = {
                    mapViewModel.logMenuItem(AnalyticsEvents.SEARCH_REQUESTED_LABEL)
                    showSearchView = true
                },
                onOpenTimeTravel = {
                    mapViewModel.logMenuItem(AnalyticsEvents.TIME_TRAVEL_OPENED_LABEL)
                    showTimeTravelDialog = true
                    playerCollapsed = false
                    // The player rides the chrome, so the entry flash mustn't hide it.
                    chromeToggledByUser = true
                },
                onOpenLayersSheet = {
                    layersSheetFocus = null
                    showLayersSheet = true
                },
                onCustomizeLayer = {
                    layersSheetFocus = it.id
                    showLayersSheet = true
                },
                onOpenOverflow = { showOverflowSheet = true },
                bottomEdge = bottomEdge,
            )
        }

        // Hidden at home; the chip or the expanded player while travelling.
        when (playerForm) {
            TimeTravelPlayerForm.HIDDEN -> Unit
            TimeTravelPlayerForm.CHIP ->
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .windowInsetsPadding(
                            WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal),
                        ).padding(
                            start = playerSidePadding(landscape),
                            end = playerSidePadding(landscape),
                            bottom = playerBottomPadding(landscape),
                        ).onSizeChanged { chipHeightPx = it.height }
                        .claimsBottomEdge(bottomEdge),
                ) {
                    TimeTravelChip(
                        timeTravelViewModel,
                        onClick = {
                            playerCollapsed = false
                            chromeToggledByUser = true
                            chromeVisible = true
                        },
                    )
                }
            TimeTravelPlayerForm.EXPANDED ->
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .windowInsetsPadding(
                            WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal),
                        ).padding(
                            start = playerSidePadding(landscape),
                            end = playerSidePadding(landscape),
                            bottom = playerBottomPadding(landscape),
                        ).onSizeChanged { playerHeightPx = it.height }
                        // The search chip sits above the player.
                        .claimsBottomEdge(bottomEdge),
                ) {
                    val anchor by mapViewModel.timeTravelAnchor.collectAsStateWithLifecycle()
                    TimeTravelPlayer(
                        timeTravelViewModel,
                        anchor = anchor,
                        anchorSelectable = referenceFrame == ReferenceFrame.MANUAL,
                        onAnchorSelected = mapViewModel::setTimeTravelAnchor,
                        onCollapse = { playerCollapsed = true },
                        onScrubbingChange = { timeScrubbing = it },
                    )
                }
        }

        if (showLayersSheet) {
            LayersSheet(
                layersViewModel,
                onDismiss = {
                    showLayersSheet = false
                    layersSheetFocus = null
                },
                expandLayer = layersSheetFocus?.let { LayerId(it) },
                arModeOn = arModeOn,
                hasCamera = hasArCamera,
                sensorsAvailable = mapViewModel.sensorsAvailable,
                onSetArMode = onSetArMode,
            )
        }

        if (showOverflowSheet) {
            OverflowSheet(
                onOpenTonight =
                    onOpenTonight?.let { open ->
                        {
                            showOverflowSheet = false
                            mapViewModel.logMenuItem(AnalyticsEvents.TONIGHT_OPENED_LABEL)
                            open()
                        }
                    },
                onOpenGallery = {
                    showOverflowSheet = false
                    mapViewModel.logMenuItem(AnalyticsEvents.GALLERY_OPENED_LABEL)
                    onOpenGallery()
                },
                onOpenWidgets =
                    onOpenWidgets?.let { open ->
                        {
                            showOverflowSheet = false
                            mapViewModel.logMenuItem(AnalyticsEvents.WIDGETS_OPENED_LABEL)
                            open()
                        }
                    },
                widgetsEnabled = onOpenWidgets != null,
                onOpenLocation = {
                    showOverflowSheet = false
                    mapViewModel.logMenuItem(AnalyticsEvents.LOCATION_OPENED_LABEL)
                    showLocationSheet = true
                },
                onOpenTutorial = {
                    showOverflowSheet = false
                    mapViewModel.logMenuItem(AnalyticsEvents.TUTORIAL_OPENED_LABEL)
                    onOpenTutorial()
                },
                onOpenHelp = {
                    showOverflowSheet = false
                    mapViewModel.logMenuItem(AnalyticsEvents.HELP_OPENED_LABEL)
                    onOpenHelp()
                },
                onOpenWhatsNew = {
                    showOverflowSheet = false
                    mapViewModel.logMenuItem(AnalyticsEvents.WHATS_NEW_OPENED_LABEL)
                    onOpenWhatsNew()
                },
                onOpenSupport =
                    onOpenSupport?.let { open ->
                        {
                            showOverflowSheet = false
                            mapViewModel.logMenuItem(AnalyticsEvents.SUPPORT_OPENED_LABEL)
                            open()
                        }
                    },
                onOpenSettings = {
                    showOverflowSheet = false
                    mapViewModel.logMenuItem(AnalyticsEvents.SETTINGS_OPENED_LABEL)
                    onOpenSettings()
                },
                onDismiss = { showOverflowSheet = false },
            )
        }

        if (showTimeTravelDialog) {
            val sunWontSetMessage = stringResource(Res.string.sun_wont_set_message)
            val unavailableMessage = stringResource(Res.string.time_travel_event_unavailable)
            TimeTravelDialog(
                timeTravelViewModel,
                onUnresolved = { type ->
                    val message =
                        when (type) {
                            TimeTravelEventType.NEXT_SUNRISE,
                            TimeTravelEventType.NEXT_SUNSET,
                            -> sunWontSetMessage
                            TimeTravelEventType.NEXT_LUNAR_ECLIPSE,
                            TimeTravelEventType.NEXT_SOLAR_ECLIPSE,
                            TimeTravelEventType.NEXT_MAJOR_SHOWER_PEAK,
                            // These always resolve; listed so a new type needs a message.
                            TimeTravelEventType.NOW,
                            TimeTravelEventType.NEXT_FULL_MOON,
                            TimeTravelEventType.NEXT_NEW_MOON,
                            TimeTravelEventType.FIXED,
                            -> unavailableMessage
                        }
                    scope.launch { snackbarHostState.showSnackbar(message) }
                },
                onDismiss = { showTimeTravelDialog = false },
            )
        }

        if (showSearchView) {
            SearchView(
                searchViewModel,
                travelling = timeTravelState != TimeTravelState.REAL_TIME,
                nightMode = nightMode,
                onInfo = { id, source ->
                    searchInfoSource = source
                    objectInfoViewModel.show(id)
                },
                onDismiss = {
                    showSearchView = false
                    // A dismissed view abandons the session; reopening starts clean.
                    searchViewModel.clearView()
                },
                modifier = Modifier.matchParentSize(),
            )
        }

        // Covered, the card is the host's: iOS's gallery page shows its own, as Android's
        // gallery destination does.
        objectInfoCard?.takeUnless { covered }?.let { info ->
            ObjectInfoCard(
                info = info,
                live = objectLive,
                nightMode = nightMode,
                onSeeAlso = { link -> objectInfoViewModel.show(link.id) },
                // A card opened from a search result offers Find: going there is the next step.
                // One opened by tapping the sky is an object the user has already found.
                onFind =
                    if (showSearchView && objectInfoViewModel.isFindable(info)) {
                        {
                            objectInfoViewModel.dismiss()
                            searchViewModel.select(
                                objectInfoViewModel.asSearchHit(it),
                                searchInfoSource,
                            )
                        }
                    } else {
                        null
                    },
                onImageTap = { tapped ->
                    tapped.imageRef?.let { imageRef ->
                        expandedImage = ExpandedImage(imageRef, tapped.name, tapped.imageCredit)
                    }
                },
                onDismiss = { objectInfoViewModel.dismiss() },
                bookmark = Bookmark(objectSaved, objectInfoViewModel::toggleSaved),
                promoRow =
                    widgetPromoRow
                        ?.takeIf { widgetPromo != WidgetPromo.HIDDEN }
                        ?.let { row ->
                            {
                                row(
                                    widgetPromo == WidgetPromo.PLACED,
                                    widgetPromoIsSun,
                                )
                            }
                        },
            )
        }

        expandedImage?.takeUnless { covered }?.let { image ->
            ImageExpandOverlay(
                imageRef = image.imageRef,
                name = image.name,
                credit = image.credit,
                nightMode = nightMode,
                onDismiss = { expandedImage = null },
            )
        }

        if (showLocationSheet) {
            LocationSheet(
                locationViewModel,
                nightMode = nightMode,
                mapApiKey = mapApiKey,
                onRequestAutoLocation = onRequestAutoLocation,
                onEnterManually = {
                    locationViewModel.resetManualEntry()
                    showManualLocationDialog = true
                    showLocationSheet = false
                },
                onDismiss = { showLocationSheet = false },
            )
        }

        if (showManualLocationDialog) {
            ManualLocationEntryDialog(
                locationViewModel,
                onDismiss = { showManualLocationDialog = false },
            )
        }

        if (!covered) {
            LocationStateDialogs(
                locationState = locationState,
                manualLocationMode = manualLocationMode,
                locationStartResolved = locationStartResolved,
                locationViewModel = locationViewModel,
                onRequestLocationPermission = onRequestLocationPermission,
                onOpenAppSettings = onOpenAppSettings,
                onEnterManually = {
                    locationViewModel.resetManualEntry()
                    showManualLocationDialog = true
                },
            )
        }

        NoSensorWarning(
            mapViewModel.sensorsAvailable,
            sensorWarningSuppressed,
            covered = covered,
            onShown = mapViewModel::logNoSensorsWarning,
        )

        // "Photograph the moment" while the camera is live (camera-ar-mode.md slice 4). Outside
        // the chrome gate so hiding the controls for a clear view doesn't take the shutter too.
        val shutterShown = arModeOn && hasArCamera && onShareSky != null
        // Unlike chromePlayerHeight this follows playerForm: with the chrome hidden the player
        // shows as the chip, so that is what the shutter and snackbar clear.
        val bottomPlayerHeight =
            when (playerForm) {
                TimeTravelPlayerForm.HIDDEN -> 0.dp
                TimeTravelPlayerForm.CHIP -> with(LocalDensity.current) { chipHeightPx.toDp() }
                TimeTravelPlayerForm.EXPANDED -> chromePlayerHeight
            }
        if (shutterShown) {
            val formatDateTime = rememberDateTimeFormatter()
            val timeLabelTemplate = stringResource(Res.string.share_sky_time_label)
            ShareShutter(
                onClick = {
                    onShareSky?.invoke(
                        sharedSkyTimeLabel(
                            timeTravelViewModel.state.value,
                            timeTravelViewModel.currentTime.value,
                            timeLabelTemplate,
                            formatDateTime,
                        ),
                    )
                },
                // Landscape: under the right thumb, just inside the action column.
                modifier =
                    if (landscape) {
                        Modifier
                            .align(Alignment.CenterEnd)
                            .windowInsetsPadding(WindowInsets.safeDrawing.exclude(WindowInsets.ime))
                            .padding(end = ACTION_COLUMN_CLEARANCE)
                    } else {
                        Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = shutterBottomPadding(bottomPlayerHeight))
                            .claimsBottomEdge(bottomEdge)
                    },
            )
        }

        // One host for every transient notice on the map (the six v1 toast sites).
        // Above the time-travel player and the AR shutter, so a snackbar never covers them.
        MapSnackbarHost(
            snackbarHostState,
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = SNACKBAR_SIDE_CLEARANCE)
                    .padding(
                        bottom =
                            snackbarBottomPadding(landscape, shutterShown, bottomPlayerHeight),
                    ).claimsBottomEdge(bottomEdge),
        )
    }
}

/**
 * One-shot per process view: v1 showed its no-sensor warning once per launch, unless the
 * warm welcome's sensor slide had already broken the news ([suppressed], v1's
 * `no warn about missing sensors`). It waits while the map is [covered].
 */
@Composable
private fun NoSensorWarning(
    sensorsAvailable: Boolean,
    suppressed: Boolean,
    covered: Boolean,
    onShown: () -> Unit,
) {
    var dismissed by rememberSaveable { mutableStateOf(false) }
    if (!sensorsAvailable && !suppressed && !dismissed && !covered) {
        LaunchedEffect(Unit) { onShown() }
        AlertDialog(
            onDismissRequest = { dismissed = true },
            text = { Text(stringResource(Res.string.no_sensor_warning)) },
            confirmButton = {
                TextButton(onClick = { dismissed = true }) {
                    Text(stringResource(Res.string.no_sensor_warning_dismiss))
                }
            },
        )
    }
}

/** How long the auto-shown chrome lingers on entry (v1 flashed its controls similarly). */
private const val INITIAL_CHROME_FLASH_MS = 3000L

/** Startup grace before the low-accuracy calibration nudge may fire (user feedback). */
private const val CALIBRATION_STARTUP_GRACE_MS = 10_000L

/**
 * `SnackbarHost` minus its internal enter/exit animation: while the AR camera layer's
 * `SurfaceView` is composited under the map, the stock host's fade-in layer never leaves
 * alpha 0 — snackbars laid out and timed out invisibly, exactly when the drag-to-align
 * receipt (D64) needed to be seen. This host renders the current snackbar statically and
 * reproduces the timeout; the visuals are the M3 snackbar's, flat like the rest of the
 * map chrome.
 */
@Composable
private fun MapSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val data = hostState.currentSnackbarData
    LaunchedEffect(data) {
        if (data != null) {
            val millis =
                when (data.visuals.duration) {
                    SnackbarDuration.Short -> 4_000L
                    SnackbarDuration.Long -> 10_000L
                    SnackbarDuration.Indefinite -> Long.MAX_VALUE
                }
            delay(millis)
            data.dismiss()
        }
    }
    val visuals = data?.visuals
    when {
        visuals is CompassReminderVisuals -> CompassReminderSnackbar(visuals, modifier)
        data != null -> FlatSnackbar(data, modifier)
    }
}

/** Keeps the snackbar a pill on wide windows, clear of the right-edge action column. */
private val SNACKBAR_MAX_WIDTH = 560.dp

/** Each side, so the snackbar stays centred and clear of the right-edge column (8 + 48). */
private val SNACKBAR_SIDE_CLEARANCE = 56.dp

/** The M3 snackbar's container, flat like the rest of the map chrome. */
@Composable
internal fun MapSnackbarSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = SnackbarDefaults.color,
        contentColor = SnackbarDefaults.contentColor,
        modifier =
            modifier
                .padding(12.dp)
                .widthIn(max = SNACKBAR_MAX_WIDTH)
                .fillMaxWidth(),
        content = content,
    )
}

@Composable
private fun FlatSnackbar(
    data: SnackbarData,
    modifier: Modifier = Modifier,
) {
    MapSnackbarSurface(modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 8.dp),
        ) {
            Text(
                data.visuals.message,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).padding(vertical = 14.dp),
            )
            val actionLabel = data.visuals.actionLabel
            if (actionLabel != null) {
                TextButton(
                    onClick = { data.performAction() },
                    colors =
                        ButtonDefaults.textButtonColors(
                            contentColor = SnackbarDefaults.actionColor,
                        ),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}
