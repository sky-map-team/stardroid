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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.stardroid.layers.AltAzGridLayer
import com.google.android.stardroid.layers.CatalogLayers
import com.google.android.stardroid.layers.EclipticLayer
import com.google.android.stardroid.layers.GridLayer
import com.google.android.stardroid.layers.HorizonLayer
import com.google.android.stardroid.layers.LayerParameter
import com.google.android.stardroid.layers.MeteorShowerLayer
import com.google.android.stardroid.layers.SatelliteLayer
import com.google.android.stardroid.layers.SolarSystemLayer
import com.google.android.stardroid.render.api.LayerId
import com.google.android.stardroid.settings.SkyCheck
import com.google.android.stardroid.ui.common.formattedStringResource
import com.google.android.stardroid.ui.common.rememberNotificationPermissionRequest
import com.google.android.stardroid.ui.layers.LayerDataStatus
import com.google.android.stardroid.ui.layers.LayerParameterState
import com.google.android.stardroid.ui.layers.LayerToggle
import com.google.android.stardroid.ui.layers.LayersViewModel
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.gallery_button
import com.google.android.stardroid.ui.resources.help_button
import com.google.android.stardroid.ui.resources.ic_compass
import com.google.android.stardroid.ui.resources.ic_gallery
import com.google.android.stardroid.ui.resources.ic_hand
import com.google.android.stardroid.ui.resources.ic_help
import com.google.android.stardroid.ui.resources.ic_layer_altaz_grid
import com.google.android.stardroid.ui.resources.ic_layer_camera
import com.google.android.stardroid.ui.resources.ic_layer_constellations
import com.google.android.stardroid.ui.resources.ic_layer_deep_sky
import com.google.android.stardroid.ui.resources.ic_layer_ecliptic
import com.google.android.stardroid.ui.resources.ic_layer_grid
import com.google.android.stardroid.ui.resources.ic_layer_horizon
import com.google.android.stardroid.ui.resources.ic_layer_hud
import com.google.android.stardroid.ui.resources.ic_layer_meteor_showers
import com.google.android.stardroid.ui.resources.ic_layer_satellites
import com.google.android.stardroid.ui.resources.ic_layer_sky_gradient
import com.google.android.stardroid.ui.resources.ic_layer_solar_system
import com.google.android.stardroid.ui.resources.ic_layer_stars
import com.google.android.stardroid.ui.resources.ic_layers
import com.google.android.stardroid.ui.resources.ic_location
import com.google.android.stardroid.ui.resources.ic_moon
import com.google.android.stardroid.ui.resources.ic_more_vert
import com.google.android.stardroid.ui.resources.ic_search
import com.google.android.stardroid.ui.resources.ic_settings
import com.google.android.stardroid.ui.resources.ic_sun
import com.google.android.stardroid.ui.resources.ic_support
import com.google.android.stardroid.ui.resources.ic_time_travel
import com.google.android.stardroid.ui.resources.ic_tutorial
import com.google.android.stardroid.ui.resources.ic_whats_new
import com.google.android.stardroid.ui.resources.ic_widgets
import com.google.android.stardroid.ui.resources.layer_altaz_grid
import com.google.android.stardroid.ui.resources.layer_camera
import com.google.android.stardroid.ui.resources.layer_camera_needs_sensors
import com.google.android.stardroid.ui.resources.layer_constellations
import com.google.android.stardroid.ui.resources.layer_deep_sky
import com.google.android.stardroid.ui.resources.layer_ecliptic
import com.google.android.stardroid.ui.resources.layer_grid
import com.google.android.stardroid.ui.resources.layer_help_altaz_grid
import com.google.android.stardroid.ui.resources.layer_help_camera
import com.google.android.stardroid.ui.resources.layer_help_close
import com.google.android.stardroid.ui.resources.layer_help_constellations
import com.google.android.stardroid.ui.resources.layer_help_customizable
import com.google.android.stardroid.ui.resources.layer_help_customize
import com.google.android.stardroid.ui.resources.layer_help_deep_sky
import com.google.android.stardroid.ui.resources.layer_help_ecliptic
import com.google.android.stardroid.ui.resources.layer_help_expand_hint
import com.google.android.stardroid.ui.resources.layer_help_grid
import com.google.android.stardroid.ui.resources.layer_help_horizon
import com.google.android.stardroid.ui.resources.layer_help_hud
import com.google.android.stardroid.ui.resources.layer_help_long_click_label
import com.google.android.stardroid.ui.resources.layer_help_meteor_showers
import com.google.android.stardroid.ui.resources.layer_help_options_altaz_grid
import com.google.android.stardroid.ui.resources.layer_help_options_grid
import com.google.android.stardroid.ui.resources.layer_help_options_meteor_showers
import com.google.android.stardroid.ui.resources.layer_help_options_satellites
import com.google.android.stardroid.ui.resources.layer_help_options_solar_system
import com.google.android.stardroid.ui.resources.layer_help_options_stars
import com.google.android.stardroid.ui.resources.layer_help_satellites
import com.google.android.stardroid.ui.resources.layer_help_sky_gradient
import com.google.android.stardroid.ui.resources.layer_help_solar_system
import com.google.android.stardroid.ui.resources.layer_help_stars
import com.google.android.stardroid.ui.resources.layer_horizon
import com.google.android.stardroid.ui.resources.layer_hud
import com.google.android.stardroid.ui.resources.layer_meteor_showers
import com.google.android.stardroid.ui.resources.layer_param_altaz_grid_density
import com.google.android.stardroid.ui.resources.layer_param_altaz_grid_density_coarse
import com.google.android.stardroid.ui.resources.layer_param_altaz_grid_density_coarse_desc
import com.google.android.stardroid.ui.resources.layer_param_altaz_grid_density_fine
import com.google.android.stardroid.ui.resources.layer_param_altaz_grid_density_fine_desc
import com.google.android.stardroid.ui.resources.layer_param_altaz_grid_density_medium
import com.google.android.stardroid.ui.resources.layer_param_altaz_grid_density_medium_desc
import com.google.android.stardroid.ui.resources.layer_param_disc_size
import com.google.android.stardroid.ui.resources.layer_param_disc_size_auto
import com.google.android.stardroid.ui.resources.layer_param_disc_size_auto_desc
import com.google.android.stardroid.ui.resources.layer_param_disc_size_glyphs
import com.google.android.stardroid.ui.resources.layer_param_disc_size_glyphs_desc
import com.google.android.stardroid.ui.resources.layer_param_disc_size_true
import com.google.android.stardroid.ui.resources.layer_param_disc_size_true_desc
import com.google.android.stardroid.ui.resources.layer_param_eclipse_alerts
import com.google.android.stardroid.ui.resources.layer_param_eclipse_alerts_description
import com.google.android.stardroid.ui.resources.layer_param_expand
import com.google.android.stardroid.ui.resources.layer_param_grid_brightness
import com.google.android.stardroid.ui.resources.layer_param_grid_brightness_bright
import com.google.android.stardroid.ui.resources.layer_param_grid_brightness_bright_desc
import com.google.android.stardroid.ui.resources.layer_param_grid_brightness_brightest
import com.google.android.stardroid.ui.resources.layer_param_grid_brightness_brightest_desc
import com.google.android.stardroid.ui.resources.layer_param_grid_brightness_normal
import com.google.android.stardroid.ui.resources.layer_param_grid_brightness_normal_desc
import com.google.android.stardroid.ui.resources.layer_param_pass_alerts
import com.google.android.stardroid.ui.resources.layer_param_pass_alerts_description
import com.google.android.stardroid.ui.resources.layer_param_radec_grid_density
import com.google.android.stardroid.ui.resources.layer_param_radec_grid_density_coarse_desc
import com.google.android.stardroid.ui.resources.layer_param_radec_grid_density_fine_desc
import com.google.android.stardroid.ui.resources.layer_param_radec_grid_density_medium_desc
import com.google.android.stardroid.ui.resources.layer_param_shower_alerts
import com.google.android.stardroid.ui.resources.layer_param_shower_alerts_description
import com.google.android.stardroid.ui.resources.layer_satellites
import com.google.android.stardroid.ui.resources.layer_sky_gradient
import com.google.android.stardroid.ui.resources.layer_solar_system
import com.google.android.stardroid.ui.resources.layer_stars
import com.google.android.stardroid.ui.resources.layers_group_display
import com.google.android.stardroid.ui.resources.layers_group_objects
import com.google.android.stardroid.ui.resources.layers_group_reference
import com.google.android.stardroid.ui.resources.layers_group_sky
import com.google.android.stardroid.ui.resources.layers_sheet_title
import com.google.android.stardroid.ui.resources.location_button
import com.google.android.stardroid.ui.resources.more_button
import com.google.android.stardroid.ui.resources.night_mode
import com.google.android.stardroid.ui.resources.satellites_no_data
import com.google.android.stardroid.ui.resources.search_button
import com.google.android.stardroid.ui.resources.settings_button
import com.google.android.stardroid.ui.resources.share_shutter_button
import com.google.android.stardroid.ui.resources.show_layers
import com.google.android.stardroid.ui.resources.support_button
import com.google.android.stardroid.ui.resources.switch_to_auto
import com.google.android.stardroid.ui.resources.switch_to_manual
import com.google.android.stardroid.ui.resources.time_travel_button
import com.google.android.stardroid.ui.resources.tonight_button
import com.google.android.stardroid.ui.resources.tutorial_button
import com.google.android.stardroid.ui.resources.whats_new_button
import com.google.android.stardroid.ui.resources.widgets_button
import com.google.android.stardroid.ui.theme.disabledContent
import com.google.android.stardroid.ui.theme.statusColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * One highlightable control of the map chrome, keyed for the warm-welcome tour (D61): the
 * tour hands [MapChrome] a per-target modifier so each control can report its on-screen
 * bounds, then cycles a spotlight through [CHROME_TOUR_STOPS].
 */
sealed interface ChromeTourTarget {
    data class Layer(val id: LayerId) : ChromeTourTarget

    data object SkyGradient : ChromeTourTarget

    data object LayersExpand : ChromeTourTarget

    data object Search : ChromeTourTarget

    data object TimeTravel : ChromeTourTarget

    data object NightMode : ChromeTourTarget

    data object AutoManual : ChromeTourTarget

    data object Overflow : ChromeTourTarget
}

/**
 * The three-zone map chrome (ux-polish item 1, D56): the layer rail on the left edge, the
 * primary actions at bottom-right (a right-edge column in landscape), and the ⋮ overflow
 * entry. Night mode re-tints all of it through the red scheme (D46). State is hoisted
 * ([toggles]/[onToggleLayer]) so the warm welcome can render the same chrome with canned
 * state (D61); [tourTargetModifier] lets the tour tag each control to track its position,
 * and defaults to a no-op for the real map.
 *
 * [visible] drives the show/hide transition *per zone*, each sliding toward the edge it is
 * anchored to, so the motion shows where the controls went and implies they can be brought
 * back — a plain cross-fade leaves a bare starfield and teaches nothing. The animation lives
 * here rather than in `MapScreen` because only this composable knows which edge owns which
 * zone. Defaults to `true` for the tour, which renders the chrome permanently shown.
 */
@Composable
fun MapChrome(
    toggles: List<LayerToggle>,
    nightMode: Boolean,
    referenceFrame: ReferenceFrame,
    sensorsAvailable: Boolean,
    onToggleLayer: (LayerId, Boolean) -> Unit,
    onToggleReferenceFrame: () -> Unit,
    onToggleNightMode: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenTimeTravel: () -> Unit,
    onOpenLayersSheet: () -> Unit,
    // The help popup's Customize button: the Layers sheet, opened on that layer's options.
    onCustomizeLayer: (LayerId) -> Unit,
    onOpenOverflow: () -> Unit,
    modifier: Modifier = Modifier,
    // Null hides the HUD — the warm-welcome tour renders this chrome with canned state and
    // no live pointing to show.
    hudState: HudState? = null,
    // Extra top offset for the HUD, so the host can push it below the time-travel player
    // when both occupy the top band (portrait).
    hudTopClearance: Dp = 0.dp,
    onResetAlignment: () -> Unit = {},
    // Null hides the AR exposure/dimmer panel (camera layer off, and always in the tour).
    arUi: ArUiState? = null,
    arSpecs: ArCameraSpecs? = null,
    onArScrimChange: (Double) -> Unit = {},
    onArExposureChange: (Int) -> Unit = {},
    onArIsoFractionChange: (Double) -> Unit = {},
    onArShutterFractionChange: (Double) -> Unit = {},
    arExtraControls: (@Composable () -> Unit)? = null,
    // Told where Zone B is, so the search chip can sit above it.
    bottomEdge: BottomEdgeTracker? = null,
    // Rail Display group; null hides the item (no camera, or CAMERA_AR off).
    skyGradientOn: Boolean? = null,
    onSetSkyGradient: (Boolean) -> Unit = {},
    arModeOn: Boolean? = null,
    onSetArMode: (Boolean) -> Unit = {},
    tourTargetModifier: (ChromeTourTarget) -> Modifier = { Modifier },
    // The rail's teaching labels (D83): shown for the first few reveals because the icons
    // alone read wrong to newcomers, then retired. Null means no labels at all — the tour,
    // which names each control in its own spotlight.
    railLabels: RailLabelState? = null,
    visible: Boolean = true,
) {
    val landscape = isLandscapeWindow()
    // Sizes in px, each 0 until first measured, which reads as "doesn't fit".
    var chromeHeightPx by remember { mutableIntStateOf(0) }
    var topEndHeightPx by remember { mutableIntStateOf(0) }
    var actionColumnHeightPx by remember { mutableIntStateOf(0) }
    val gapPx = with(LocalDensity.current) { 8.dp.roundToPx() }
    val fitsAboveActionColumn =
        topEndHeightPx > 0 &&
            actionColumnHeightPx > 0 &&
            topEndHeightPx + gapPx + actionColumnHeightPx <= chromeHeightPx
    val topEndMargin = if (landscape && !fitsAboveActionColumn) ACTION_COLUMN_CLEARANCE else 8.dp
    // The AR panel scrolls rather than reach the landscape action column, or the portrait
    // shutter's band; unbounded until the column has been measured.
    val arPanelMaxHeight =
        with(LocalDensity.current) {
            val reserve =
                if (landscape) (actionColumnHeightPx + gapPx).toDp() else AR_PANEL_BOTTOM_RESERVE
            if (chromeHeightPx > 0 && (!landscape || actionColumnHeightPx > 0)) {
                (chromeHeightPx.toDp() - 8.dp - hudTopClearance - reserve).coerceAtLeast(0.dp)
            } else {
                Dp.Unspecified
            }
        }
    Box(
        modifier
            .fillMaxSize()
            // Not the keyboard: iOS can leave a stale IME inset behind after search, which
            // shrank this box and floated the controls mid-screen.
            .windowInsetsPadding(WindowInsets.safeDrawing.exclude(WindowInsets.ime))
            .onSizeChanged { chromeHeightPx = it.height },
    ) {
        // Top-right (D65): top-centre belongs to the time-travel player, the rail owns the
        // left edge in landscape, and the action cluster owns the bottom/right-edge corner.
        // While the camera layer is on, the AR panel takes the HUD's slot (the HUD's alignment
        // correction rides along inside it). In landscape both sit above the action column
        // when the screen is tall enough for the two, and step left of it when not.
        if (arUi != null) {
            ChromeZone(visible, ChromeEdge.TOP, Modifier.align(Alignment.TopEnd)) {
                ArControls(
                    state = arUi,
                    specs = arSpecs,
                    onScrimChange = onArScrimChange,
                    onExposureChange = onArExposureChange,
                    onIsoFractionChange = onArIsoFractionChange,
                    onShutterFractionChange = onArShutterFractionChange,
                    extraContent = arExtraControls,
                    maxHeight = arPanelMaxHeight,
                    hudState = hudState,
                    onResetAlignment = onResetAlignment,
                    modifier =
                        Modifier
                            .onSizeChanged { topEndHeightPx = it.height }
                            .padding(top = 8.dp + hudTopClearance, end = topEndMargin),
                )
            }
        } else if (hudState != null) {
            ChromeZone(visible, ChromeEdge.TOP, Modifier.align(Alignment.TopEnd)) {
                MapHud(
                    state = hudState,
                    onResetAlignment = onResetAlignment,
                    modifier =
                        Modifier
                            .onSizeChanged { topEndHeightPx = it.height }
                            .padding(top = 8.dp + hudTopClearance, end = topEndMargin),
                )
            }
        }
        val displayItems =
            buildList {
                if (skyGradientOn != null) {
                    add(
                        RailDisplayItem(
                            icon = Res.drawable.ic_layer_sky_gradient,
                            label = Res.string.layer_sky_gradient,
                            help = LayerHelp(Res.string.layer_help_sky_gradient),
                            checked = skyGradientOn,
                            onClick = { onSetSkyGradient(!skyGradientOn) },
                            modifier = tourTargetModifier(ChromeTourTarget.SkyGradient),
                        ),
                    )
                }
                if (arModeOn != null) {
                    add(
                        RailDisplayItem(
                            icon = Res.drawable.ic_layer_camera,
                            label = Res.string.layer_camera,
                            help = LayerHelp(Res.string.layer_help_camera),
                            checked = arModeOn && sensorsAvailable,
                            // Needs sensors, as in the sheet.
                            dimmed = !sensorsAvailable,
                            onClick = { if (sensorsAvailable) onSetArMode(!arModeOn) },
                        ),
                    )
                }
            }
        ChromeZone(
            visible,
            ChromeEdge.START,
            Modifier.align(Alignment.CenterStart).fillMaxHeight(),
        ) {
            LayerRail(
                toggles = toggles,
                displayItems = displayItems,
                nightMode = nightMode,
                onToggleLayer = onToggleLayer,
                onOpenLayersSheet = onOpenLayersSheet,
                onCustomizeLayer = onCustomizeLayer,
                tourTargetModifier = tourTargetModifier,
                railLabels = railLabels,
                modifier = Modifier.fillMaxHeight().padding(start = 8.dp),
            )
        }
        // In landscape the cluster is a right-edge column, so it leaves sideways; in portrait
        // it is a bottom row and drops through the bottom edge.
        ChromeZone(
            visible,
            if (landscape) ChromeEdge.END else ChromeEdge.BOTTOM,
            Modifier.align(Alignment.BottomEnd),
        ) {
            ActionCluster(
                landscape = landscape,
                nightMode = nightMode,
                referenceFrame = referenceFrame,
                sensorsAvailable = sensorsAvailable,
                onToggleReferenceFrame = onToggleReferenceFrame,
                onToggleNightMode = onToggleNightMode,
                onOpenSearch = onOpenSearch,
                onOpenTimeTravel = onOpenTimeTravel,
                onOpenOverflow = onOpenOverflow,
                tourTargetModifier = tourTargetModifier,
                modifier =
                    Modifier
                        .onSizeChanged { actionColumnHeightPx = it.height }
                        .padding(end = 8.dp, bottom = 8.dp)
                        // After the padding, so the claim is the buttons, not their margin.
                        .claimsBottomEdge(bottomEdge),
            )
        }
    }
}

/** Which screen edge a chrome zone is anchored to, and therefore slides out toward. */
private enum class ChromeEdge { START, END, TOP, BOTTOM }

/**
 * One chrome zone's show/hide transition: a slide toward [edge] paired with a fade. The slide
 * is the load-bearing part (it shows where the controls went); the fade keeps the zone from
 * visibly clipping against the map as it crosses the edge.
 *
 * Asymmetric by design — leaving is slower than arriving. The exit is the moment that has to
 * teach, so it is given time to be read; the entry is a response to a tap and should feel
 * immediate.
 */
@Composable
private fun ChromeZone(
    visible: Boolean,
    edge: ChromeEdge,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    // Full travel: each zone hugs its edge, so its own width/height clears the screen.
    val enterSpec = tween<IntOffset>(CHROME_ENTER_MS)
    val exitSpec = tween<IntOffset>(CHROME_ZONE_EXIT_MS)
    // START/END are layout-relative and mirror under RTL (the rail sits on the right in
    // Arabic and Persian, which v2 ships), but these offsets are raw pixels and do not. Without
    // the flip a "start" zone would slide inward toward the middle of the screen instead of
    // off its own edge.
    val towardStart = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1 else -1
    val towardEnd = -towardStart
    val enter =
        when (edge) {
            ChromeEdge.START -> slideInHorizontally(enterSpec) { towardStart * it }
            ChromeEdge.END -> slideInHorizontally(enterSpec) { towardEnd * it }
            ChromeEdge.TOP -> slideInVertically(enterSpec) { -it }
            ChromeEdge.BOTTOM -> slideInVertically(enterSpec) { it }
        } + fadeIn(tween(CHROME_ENTER_MS))
    val exit =
        when (edge) {
            ChromeEdge.START -> slideOutHorizontally(exitSpec) { towardStart * it }
            ChromeEdge.END -> slideOutHorizontally(exitSpec) { towardEnd * it }
            ChromeEdge.TOP -> slideOutVertically(exitSpec) { -it }
            ChromeEdge.BOTTOM -> slideOutVertically(exitSpec) { it }
        } + fadeOut(tween(CHROME_ZONE_EXIT_MS))
    AnimatedVisibility(visible = visible, enter = enter, exit = exit, modifier = modifier) {
        content()
    }
}

/** Quick enough to feel like a direct response to the tap that asked for the chrome. */
private const val CHROME_ENTER_MS = 220

/** How long after a row toggle to watch for the layers sheet retreating from full height. */
private const val SHEET_RETREAT_WINDOW_MS = 500L

/**
 * Slow enough that the eye can follow each zone to the edge it parks at. `MapScreen` holds the
 * chrome in composition for exactly this long so the slide-out can finish before the content
 * is dropped, hence internal rather than private.
 */
const val CHROME_ZONE_EXIT_MS = 420

/**
 * Zone A: a slim vertical column of layer toggles in a translucent pill where v1's sliding
 * sidebar sat. State is shown v1-style by tint (checked = primary + faint pill; unchecked =
 * outline grey), and the expand button at the foot opens the Layers sheet. Long-press on a
 * layer explains it (and what can be customized) rather than opening the sheet.
 *
 * Rail membership borrows the action-bar mechanism (D56): `always` items and the expand
 * button are unconditional; `ifroom` items drop from the end of the rail — never from the
 * Layers sheet — when 48 dp slots run out (landscape height is the binding constraint).
 * Layers in neither list (grid, horizon and ecliptic today; new layers by default) are
 * sheet-only. The Display group (sky gradient, through-camera) sits below the object ifroom
 * items.
 */
@Composable
private fun LayerRail(
    toggles: List<LayerToggle>,
    displayItems: List<RailDisplayItem>,
    nightMode: Boolean,
    onToggleLayer: (LayerId, Boolean) -> Unit,
    onOpenLayersSheet: () -> Unit,
    onCustomizeLayer: (LayerId) -> Unit,
    tourTargetModifier: (ChromeTourTarget) -> Modifier,
    railLabels: RailLabelState?,
    modifier: Modifier = Modifier,
) {
    var helpFor by rememberSaveable { mutableStateOf<String?>(null) }
    helpFor?.let { raw ->
        val id = LayerId(raw)
        LayerHelpDialog(
            icon = layerIcon(id),
            label = layerName(id),
            help = layerHelp(id),
            onDismiss = { helpFor = null },
            onCustomize = {
                helpFor = null
                onCustomizeLayer(id)
            },
        )
    }
    var displayHelpFor by rememberSaveable { mutableStateOf<String?>(null) }
    displayHelpFor?.let { key ->
        displayItems.firstOrNull { it.label.key == key }?.let { item ->
            LayerHelpDialog(
                icon = item.icon,
                label = item.label,
                help = item.help,
                onDismiss = { displayHelpFor = null },
            )
        }
    }
    val byId = toggles.associateBy { it.id }
    val always = RAIL_ALWAYS_IDS.mapNotNull { byId[it] }
    val ifroom = RAIL_IFROOM_IDS.mapNotNull { byId[it] }
    BoxWithConstraints(modifier, contentAlignment = Alignment.CenterStart) {
        // Slots: the always toggles + the expand button + the divider above it are fixed;
        // ifroom toggles (and the divider setting them off) take whatever height remains.
        val fixed = RAIL_SLOT * (always.size + 1) + RAIL_DIVIDER_BLOCK + RAIL_CONTAINER_PAD
        // The Display group outranks the object ifroom items: it is claimed first, so a short
        // landscape screen sheds meteors and satellites before the sky gradient or AR.
        val displayShown = railSlotsThatFit(fixed, maxHeight, displayItems.size)
        val displayUsed =
            if (displayShown > 0) RAIL_DIVIDER_BLOCK + RAIL_SLOT * displayShown else 0.dp
        val ifroomShown = railSlotsThatFit(fixed + displayUsed, maxHeight, ifroom.size)
        val shownIfroom = ifroom.take(ifroomShown)
        val shownDisplay = displayItems.take(displayShown)
        val outline = MaterialTheme.colorScheme.outline
        // The expand button borrows the action cluster's glyph colour (D90): it opens a sheet
        // rather than switching a layer, so it wears neither the rail's amber "on" nor its grey
        // "off". Both of those are toggle states, and this is not a toggle.
        val expandTint = MaterialTheme.colorScheme.onSecondaryContainer
        // The labels ride *beside* the rail rather than inside it: the pill keeps its
        // icon-only width and slot arithmetic, so turning labels off again is a pure
        // deletion with no layout consequences. Row + the label column's zero-width
        // contribution when hidden keeps the rail pinned to the same x either way.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier =
                    Modifier
                        // The dividers fill the column's width; without an intrinsic-width
                        // bound they'd inflate the rail to the screen's width instead.
                        .width(IntrinsicSize.Max)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.62f))
                        .border(1.dp, outline.copy(alpha = 0.3f), CircleShape)
                        .padding(vertical = 6.dp, horizontal = 2.dp),
            ) {
                for (toggle in always) {
                    RailToggle(
                        toggle,
                        nightMode,
                        onToggleLayer,
                        tourTargetModifier,
                    ) { helpFor = toggle.id.id }
                }
                if (shownIfroom.isNotEmpty()) {
                    RailDivider()
                    for (toggle in shownIfroom) {
                        RailToggle(
                            toggle,
                            nightMode,
                            onToggleLayer,
                            tourTargetModifier,
                        ) { helpFor = toggle.id.id }
                    }
                }
                if (shownDisplay.isNotEmpty()) {
                    RailDivider()
                    for (item in shownDisplay) {
                        RailItem(
                            icon = item.icon,
                            contentDescription = stringResource(item.label),
                            checked = item.checked,
                            onClick = item.onClick,
                            onLongClick = { displayHelpFor = item.label.key },
                            modifier = item.modifier,
                            dimmed = item.dimmed,
                        )
                    }
                }
                RailDivider()
                RailItem(
                    icon = Res.drawable.ic_layers,
                    contentDescription = stringResource(Res.string.show_layers),
                    checked = null,
                    onClick = onOpenLayersSheet,
                    onLongClick = null,
                    modifier = tourTargetModifier(ChromeTourTarget.LayersExpand),
                    tint = expandTint,
                )
            }
            if (railLabels?.visible == true) {
                RailLabels(
                    always = always,
                    ifroom = shownIfroom,
                    display = shownDisplay,
                    fadingOut = railLabels.fadingOut,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}

/**
 * The floating name column beside the rail: one label per rail slot, at the same 48 dp
 * pitch so each sits on its icon's centre line, plus the dividers' spacing and a final
 * "Layers" for the expand button. Drawn over the sky rather than inside the rail pill —
 * see [LayerRail] — so it costs no permanent chrome width.
 *
 * On the last of the [MapViewModel.RAIL_LABEL_REVEALS] teaching reveals, [fadingOut] starts
 * dissolving them the moment the chrome arrives, so the user watches the labels retire
 * instead of finding them mysteriously absent next time. The fade begins immediately rather
 * than after a hold: by the third reveal the names have been read twice, and a long
 * full-opacity pause before an inevitable fade just delays the chrome settling.
 *
 * Purely decorative: the icons themselves already carry the same names as content
 * descriptions, so labelling these too would make TalkBack announce everything twice.
 */
@Composable
private fun RailLabels(
    always: List<LayerToggle>,
    ifroom: List<LayerToggle>,
    display: List<RailDisplayItem>,
    fadingOut: Boolean,
    modifier: Modifier = Modifier,
) {
    val alpha = teachingFade(fadingOut)
    Column(
        modifier = modifier.graphicsLayer { this.alpha = alpha }.clearAndSetSemantics {},
        horizontalAlignment = Alignment.Start,
    ) {
        for (toggle in always) {
            RailLabel(layerName(toggle.id), toggle.enabled)
        }
        if (ifroom.isNotEmpty()) {
            Spacer(Modifier.height(RAIL_DIVIDER_BLOCK))
            for (toggle in ifroom) {
                RailLabel(layerName(toggle.id), toggle.enabled)
            }
        }
        if (display.isNotEmpty()) {
            Spacer(Modifier.height(RAIL_DIVIDER_BLOCK))
            for (item in display) {
                RailLabel(item.label, item.checked)
            }
        }
        Spacer(Modifier.height(RAIL_DIVIDER_BLOCK))
        // Matching its icon (D90) — and, unlike the grey it used to wear, above the AA
        // contrast threshold, which `outline` is deliberately below.
        RailLabel(
            Res.string.show_layers,
            enabled = true,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

/**
 * 1f while the teaching labels are up, dissolving to 0f over [RAIL_LABEL_FADE_MS] on the
 * farewell reveal.
 *
 * An explicit Animatable seeded at 1f, *not* `animateFloatAsState(if (fadingOut) 0f else 1f)`:
 * that helper initialises at its target on first composition, so on the farewell reveal alpha
 * would start at 0f and the labels would simply be absent — which is exactly what the bug
 * looked like.
 *
 * `withFrameNanos` before animating matters for the same reason. The host only composes the
 * caller after latching a non-null reveal state, so its *first* composition already carries
 * fadingOut = true; starting the animation in that same frame means the labels are never
 * painted at full opacity, and a 3 s dissolve that begins before the first frame still reads as
 * "they just aren't there". Waiting one frame guarantees a full-opacity paint to dissolve
 * *from*.
 */
@Composable
private fun teachingFade(fadingOut: Boolean): Float {
    val alpha = remember { Animatable(1f) }
    LaunchedEffect(fadingOut) {
        if (fadingOut) {
            withFrameNanos { }
            alpha.animateTo(0f, tween(RAIL_LABEL_FADE_MS))
        }
    }
    return alpha.value
}

/**
 * One rail name, boxed to [RAIL_SLOT] so the column stays in lockstep with the icons
 * regardless of font scale. Tracks its toggle's tint like the icon does, and carries a
 * faint scrim so the text survives a bright Milky Way behind it.
 */
@Composable
private fun RailLabel(
    label: StringResource,
    enabled: Boolean,
    tint: Color? = null,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier.height(RAIL_SLOT),
    ) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            color = tint ?: if (enabled) colors.primary else colors.outline,
            modifier =
                Modifier
                    .clip(RailLabelShape)
                    .background(colors.surface.copy(alpha = 0.62f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun RailToggle(
    toggle: LayerToggle,
    nightMode: Boolean,
    onToggleLayer: (LayerId, Boolean) -> Unit,
    tourTargetModifier: (ChromeTourTarget) -> Modifier,
    onLongClick: () -> Unit,
) {
    RailItem(
        icon = layerIcon(toggle.id),
        contentDescription = stringResource(layerName(toggle.id)),
        checked = toggle.enabled,
        onClick = { onToggleLayer(toggle.id, !toggle.enabled) },
        onLongClick = onLongClick,
        modifier = tourTargetModifier(ChromeTourTarget.Layer(toggle.id)),
        dataStatus = toggle.dataStatus,
        nightMode = nightMode,
    )
}

@Composable
private fun RailDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/**
 * One rail slot: the 48 dp minimum touch target (M3/accessibility baseline) around a ~36 dp
 * visual pill, so the rail still reads slim (D56). A hand-rolled `IconToggleButton`: the M3
 * component has no long-press slot, and long-press-to-explain-the-layer is part of the
 * agreed design.
 *
 * [tint] overrides the checked/unchecked icon colour; the expand button uses it to sit outside
 * the toggle vocabulary altogether (D90).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RailItem(
    icon: DrawableResource,
    contentDescription: String,
    checked: Boolean?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    dataStatus: LayerDataStatus? = null,
    nightMode: Boolean = false,
    dimmed: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .then(if (dimmed) Modifier.alpha(0.38f) else Modifier)
                .size(48.dp)
                .clip(CircleShape)
                .combinedClickable(
                    onClick = onClick,
                    onLongClickLabel =
                        onLongClick?.let { stringResource(Res.string.layer_help_long_click_label) },
                    onLongClick = onLongClick,
                )
                .semantics {
                    if (checked != null) {
                        role = Role.Checkbox
                        toggleableState = ToggleableState(checked)
                    } else {
                        role = Role.Button
                    }
                    if (dimmed) disabled()
                },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        if (checked == true) {
                            colors.primary.copy(alpha = 0.14f)
                        } else {
                            Color.Transparent
                        },
                    ),
        ) {
            Icon(
                painterResource(icon),
                contentDescription,
                tint = tint ?: if (checked == true) colors.primary else colors.outline,
                modifier = Modifier.size(22.dp),
            )
            // A corner dot, deliberately *beside* the glyph rather than altering it: the shape
            // answers "is this layer on?" and the badge answers "is its data any good?", and
            // overloading one icon with both makes neither readable (iconography bench, panel C).
            dataStatus?.let { status ->
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 4.dp, end = 4.dp)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dataStatusColor(status, nightMode)),
                )
            }
        }
    }
}

/** Maps a layer's data health onto the two-tier status palette (AGENTS.md). */
private fun dataStatusColor(
    status: LayerDataStatus,
    nightMode: Boolean,
): Color {
    val colors = statusColors(nightMode)
    return when (status) {
        LayerDataStatus.AGEING -> colors.ok
        LayerDataStatus.STALE -> colors.warning
        LayerDataStatus.ABSENT -> colors.absent
    }
}

/**
 * Zone B: the four actions used while looking at the sky, plus overflow, in a deliberate
 * three-step hierarchy — Search is the sole filled-primary button (the marquee action),
 * Time travel / Night / Auto-Manual are tonal, and ⋮ is bare. In landscape the cluster is a
 * bottom-anchored column on the right edge (roughly v1's right panel position).
 */
@Composable
private fun ActionCluster(
    landscape: Boolean,
    nightMode: Boolean,
    referenceFrame: ReferenceFrame,
    sensorsAvailable: Boolean,
    onToggleReferenceFrame: () -> Unit,
    onToggleNightMode: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenTimeTravel: () -> Unit,
    onOpenOverflow: () -> Unit,
    tourTargetModifier: (ChromeTourTarget) -> Modifier,
    modifier: Modifier = Modifier,
) {
    val buttons: @Composable () -> Unit = {
        ActionTooltip(stringResource(Res.string.search_button)) { description ->
            FilledIconButton(
                onClick = onOpenSearch,
                modifier = tourTargetModifier(ChromeTourTarget.Search),
            ) {
                Icon(painterResource(Res.drawable.ic_search), description)
            }
        }
        ActionTooltip(stringResource(Res.string.time_travel_button)) { description ->
            FilledTonalIconButton(
                onClick = onOpenTimeTravel,
                modifier = tourTargetModifier(ChromeTourTarget.TimeTravel),
            ) {
                Icon(painterResource(Res.drawable.ic_time_travel), description)
            }
        }
        ActionTooltip(stringResource(Res.string.night_mode)) { description ->
            FilledTonalIconButton(
                onClick = onToggleNightMode,
                modifier = tourTargetModifier(ChromeTourTarget.NightMode),
            ) {
                Icon(
                    painterResource(if (nightMode) Res.drawable.ic_sun else Res.drawable.ic_moon),
                    description,
                )
            }
        }
        if (sensorsAvailable) {
            // Destination convention, like the night-mode button above: the glyph and label
            // describe the mode a tap switches INTO, not the mode the map is already in.
            val label =
                stringResource(
                    when (referenceFrame) {
                        ReferenceFrame.SENSOR -> Res.string.switch_to_manual
                        ReferenceFrame.MANUAL -> Res.string.switch_to_auto
                    },
                )
            ActionTooltip(label) { description ->
                FilledTonalIconButton(
                    onClick = onToggleReferenceFrame,
                    modifier = tourTargetModifier(ChromeTourTarget.AutoManual),
                ) {
                    Icon(
                        painterResource(
                            when (referenceFrame) {
                                ReferenceFrame.SENSOR -> Res.drawable.ic_hand
                                ReferenceFrame.MANUAL -> Res.drawable.ic_compass
                            },
                        ),
                        description,
                    )
                }
            }
        }
        // Tonal, not bare: ⋮ is the only way to reach Help, Settings and seven other
        // destinations, and as an unfilled glyph on the starfield it read as decoration and
        // went unfound (Hannah's feedback, 2026-08). Search keeps the sole filled-primary
        // slot, so promoting this to match its three neighbours costs no hierarchy.
        ActionTooltip(stringResource(Res.string.more_button)) { description ->
            FilledTonalIconButton(
                onClick = onOpenOverflow,
                modifier = tourTargetModifier(ChromeTourTarget.Overflow),
            ) {
                Icon(painterResource(Res.drawable.ic_more_vert), description)
            }
        }
    }
    if (landscape) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = modifier,
        ) { buttons() }
    } else {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier,
        ) { buttons() }
    }
}

/** Android's ORIENTATION_LANDSCAPE, for a window that fills the screen: wider than tall. */
@Composable
internal fun isLandscapeWindow(): Boolean =
    LocalWindowInfo.current.containerSize.let { it.width > it.height }

internal val SHUTTER_SIZE: Dp = 56.dp

/** Clears the portrait action row while the chrome is up; sits low once it is hidden. */
internal fun shutterBottomPadding(
    landscape: Boolean,
    chromeShown: Boolean,
): Dp =
    when {
        landscape -> 8.dp
        chromeShown -> 68.dp
        else -> 16.dp
    }

/** The in-AR share shutter: a camera-style ring, tinted through the theme for night. */
@Composable
internal fun ShareShutter(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ring = MaterialTheme.colorScheme.onSurface
    val shutterDescription = stringResource(Res.string.share_shutter_button)
    Box(
        modifier =
            modifier
                .size(SHUTTER_SIZE)
                .clip(CircleShape)
                .background(ring.copy(alpha = 0.18f))
                .border(3.dp, ring.copy(alpha = 0.85f), CircleShape)
                .clickable(onClick = onClick)
                .semantics {
                    role = Role.Button
                    contentDescription = shutterDescription
                },
    )
}

/** M3 tooltip carrying the label of an icon-only action button (D56 implementation notes). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActionTooltip(
    label: String,
    content: @Composable (contentDescription: String) -> Unit,
) {
    TooltipBox(
        positionProvider =
            TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        content(label)
    }
}

/**
 * Zone C: the ⋮ overflow sheet — destinations and one-shot actions, not sky-drawing
 * controls, so they don't earn permanent pixels. Sibling of [LayersSheet]: this sheet
 * navigates away from the map; the Layers sheet configures what it draws.
 *
 * A null action leaves its row out: iOS offers only the destinations it has screens for so
 * far (D137), and Android has every one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverflowSheet(
    onOpenTonight: (() -> Unit)?,
    onOpenGallery: (() -> Unit)?,
    onOpenWidgets: (() -> Unit)?,
    // Hidden when no widget is offerable at all, rather than opening an empty sheet.
    widgetsEnabled: Boolean = true,
    onOpenLocation: (() -> Unit)?,
    onOpenTutorial: (() -> Unit)?,
    onOpenHelp: (() -> Unit)?,
    onOpenWhatsNew: (() -> Unit)?,
    onOpenSettings: (() -> Unit)?,
    onOpenSupport: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    // Skip the half-height stop so every row is visible without a drag.
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            // Three groups: what to look at tonight; learning and supporting the app; configuration.
            OverflowRow(Res.drawable.ic_moon, Res.string.tonight_button, onOpenTonight)
            OverflowRow(Res.drawable.ic_gallery, Res.string.gallery_button, onOpenGallery)
            OverflowDivider()
            OverflowRow(Res.drawable.ic_help, Res.string.help_button, onOpenHelp)
            OverflowRow(Res.drawable.ic_tutorial, Res.string.tutorial_button, onOpenTutorial)
            OverflowRow(Res.drawable.ic_support, Res.string.support_button, onOpenSupport)
            OverflowRow(Res.drawable.ic_whats_new, Res.string.whats_new_button, onOpenWhatsNew)
            OverflowDivider()
            OverflowRow(Res.drawable.ic_settings, Res.string.settings_button, onOpenSettings)
            OverflowRow(Res.drawable.ic_location, Res.string.location_button, onOpenLocation)
            if (widgetsEnabled) {
                OverflowRow(Res.drawable.ic_widgets, Res.string.widgets_button, onOpenWidgets)
            }
        }
    }
}

@Composable
private fun OverflowDivider() {
    HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
}

@Composable
private fun OverflowRow(
    icon: DrawableResource,
    label: StringResource,
    onClick: (() -> Unit)?,
) {
    if (onClick == null) return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
    }
}

/**
 * The Layers sheet: the canonical, unbounded layer list (the rail is its primary-subset
 * shortcut). Same vector icons, labels, and M3 switches, grouped to mirror the rail:
 * object layers, then reference elements, then display state — the sky gradient is a
 * render-state, not a layer, but v1 listed it with the layers and it toggles here too.
 * Toggling a row re-tints the matching rail icon immediately (single source of truth:
 * the layer-visibility preferences behind [LayersViewModel]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayersSheet(
    layersViewModel: LayersViewModel,
    onDismiss: () -> Unit,
    // Through-camera mode (camera-ar-mode.md/D64): a Display-group mode, not a LayerId.
    // The row hides entirely on camera-less devices — and when the CAMERA_AR experiment is
    // off, which the caller folds into [hasCamera] — and disables without usable sensors.
    arModeOn: Boolean = false,
    hasCamera: Boolean = false,
    sensorsAvailable: Boolean = false,
    onSetArMode: (Boolean) -> Unit = {},
    // Opens with this layer's options already expanded (the rail's help popup → Customize).
    expandLayer: LayerId? = null,
) {
    val toggles by layersViewModel.toggles.collectAsStateWithLifecycle()
    val parameters by layersViewModel.parameters.collectAsStateWithLifecycle()
    val skyGradientEnabled by layersViewModel.skyGradientEnabled.collectAsStateWithLifecycle()
    val hudEnabled by layersViewModel.hudEnabled.collectAsStateWithLifecycle()
    val faintestStar by layersViewModel.faintestStar.collectAsStateWithLifecycle()
    val selectedPreset by layersViewModel.selectedPreset.collectAsStateWithLifecycle()
    // Picked when the button is pressed, so the chart does not change under the user's finger.
    var checkReady by remember { mutableStateOf<SkyCheck.Availability.Ready?>(null) }
    // Computed synchronously: a null first frame would hide the row, and a sheet resize drops an
    // expanded sheet to half height (#1122).
    var skyCheck by remember(layersViewModel) {
        mutableStateOf(layersViewModel.skyCheckAvailability())
    }
    // Saveable so a rotation, which recreates the composition, does not log the sheet open twice.
    var skyCheckReported by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(layersViewModel) {
        if (!skyCheckReported) {
            layersViewModel.reportSkyCheckShown(skyCheck)
            skyCheckReported = true
        }
    }
    val dimTowardHorizon by layersViewModel.dimTowardHorizon.collectAsStateWithLifecycle()
    val zoomReveals by layersViewModel.zoomReveals.collectAsStateWithLifecycle()
    val visibleStarCount by layersViewModel.visibleStarCount.collectAsStateWithLifecycle()
    val starColors by layersViewModel.starColors.collectAsStateWithLifecycle()
    val firstMagnitudeGlow by layersViewModel.firstMagnitudeGlow.collectAsStateWithLifecycle()
    val satelliteDataMissing by
        layersViewModel.satelliteDataMissing.collectAsStateWithLifecycle()
    // Reference elements are a fixed set; anything else (all object layers, and whatever
    // future layers land) stays in the object group in registry order.
    val (reference, objects) = toggles.partition { it.id in REFERENCE_LAYER_IDS }
    // Full height when opened via Customize: at half height the expanded row is usually below
    // the visible part, so scrolling can't reach it.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = expandLayer != null)
    val scope = rememberCoroutineScope()
    // While the Faintest object slider is dragged the sheet turns see-through and everything
    // but the slider fades, so the sky it is changing shows through.
    var scrubbing by remember { mutableStateOf(false) }
    val chrome by scrubChromeAlpha(scrubbing)
    val sheetAlpha by animateFloatAsState(
        targetValue = if (scrubbing) SCRUB_SHEET_ALPHA else 1f,
        animationSpec = tween(durationMillis = 250),
        label = "scrubSheet",
    )
    // Material re-targets a fully expanded sheet to half height whenever its content resizes,
    // so opening a section would undo the user's drag to full screen (#1122). Put it back.
    val keepExpanded: () -> Unit =
        remember(sheetState, scope) {
            {
                if (sheetState.targetValue == SheetValue.Expanded) {
                    scope.launch {
                        val retreated =
                            withTimeoutOrNull(SHEET_RETREAT_WINDOW_MS) {
                                snapshotFlow { sheetState.targetValue }
                                    .first { it != SheetValue.Expanded }
                            }
                        if (retreated != null && retreated != SheetValue.Hidden) {
                            sheetState.expand()
                        }
                    }
                }
            }
        }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = sheetAlpha),
        // A translucent container matches no theme colour, so Material would pick black text.
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = Color.Black.copy(alpha = SHEET_SCRIM_ALPHA * sheetAlpha),
    ) {
        // Scrollable: in landscape the rows are taller than the sheet. Always full height, so
        // opening a section never resizes the sheet — a resize makes Material drop an expanded
        // sheet back to half height (#1122), and the restore below shows as a visible dip.
        Column(
            Modifier
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
        ) {
            Text(
                stringResource(Res.string.layers_sheet_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 4.dp).alpha(chrome),
            )
            checkReady?.let { ready ->
                CheckMySkyDialog(
                    ready = ready,
                    onChoose = {
                        layersViewModel.completeSkyCheck(ready.asterism, it)
                        checkReady = null
                    },
                    onDismiss = {
                        layersViewModel.cancelSkyCheck(ready.asterism)
                        checkReady = null
                    },
                )
            }
            Box(Modifier.alpha(chrome)) { LayerGroupHeader(Res.string.layers_group_sky) }
            // First, because it decides which stars every layer below shows.
            SkySection(
                faintestStar = faintestStar,
                selectedPreset = selectedPreset,
                onPreset = layersViewModel::selectPreset,
                skyCheck = skyCheck,
                onCheckMySky = {
                    val ready = layersViewModel.openSkyCheck()
                    if (ready != null) {
                        checkReady = ready
                    } else {
                        skyCheck = layersViewModel.skyCheckAvailability()
                    }
                },
                onMagnitudeInfo = layersViewModel::magnitudeInfoOpened,
                onPreview = layersViewModel::previewFaintestStar,
                onCommit = layersViewModel::setFaintestStar,
                dimTowardHorizon = dimTowardHorizon,
                onDimTowardHorizon = layersViewModel::setDimTowardHorizon,
                zoomReveals = zoomReveals,
                onZoomReveals = layersViewModel::setZoomReveals,
                visibleStarCount = visibleStarCount,
                scrubbing = scrubbing,
                onScrubbingChange = { scrubbing = it },
            )
            Column(Modifier.alpha(chrome)) {
                @Composable
                fun ToggleRow(
                    toggle: LayerToggle,
                    extraOptions: (@Composable () -> Unit)? = null,
                ) {
                    LayerRow(
                        icon = layerIcon(toggle.id),
                        label = layerName(toggle.id),
                        checked = toggle.enabled,
                        onCheckedChange = { layersViewModel.setEnabled(toggle.id, it) },
                        // D87: a layer that declares parameters gets an inline expander, collapsed
                        // by default, so the sheet reads exactly as before until you go looking.
                        parameters = parameters.filter { it.id == toggle.id },
                        onParameterChange = { key, option ->
                            layersViewModel.setParameter(toggle.id, key, option)
                        },
                        help = layerHelp(toggle.id),
                        initiallyExpanded = toggle.id == expandLayer,
                        onExpandToggled = keepExpanded,
                        extraOptions = extraOptions,
                    )
                }
                LayerGroupHeader(Res.string.layers_group_objects)
                for (toggle in objects) {
                    ToggleRow(
                        toggle,
                        extraOptions =
                            if (toggle.id == CatalogLayers.STARS_LAYER_ID) {
                                {
                                    StarsLayerOptions(
                                        starColors = starColors,
                                        onStarColorsChange = layersViewModel::setStarColors,
                                        firstMagnitudeGlow = firstMagnitudeGlow,
                                        onFirstMagnitudeGlowChange =
                                            layersViewModel::setFirstMagnitudeGlow,
                                        enabled = toggle.enabled,
                                    )
                                }
                            } else {
                                null
                            },
                    )
                    if (toggle.id == SatelliteLayer.LAYER_ID && satelliteDataMissing) {
                        SatelliteEmptyStateCard()
                    }
                }
                LayerGroupHeader(Res.string.layers_group_reference)
                for (toggle in reference) {
                    ToggleRow(toggle)
                }
                LayerGroupHeader(Res.string.layers_group_display)
                LayerRow(
                    icon = Res.drawable.ic_layer_sky_gradient,
                    label = Res.string.layer_sky_gradient,
                    checked = skyGradientEnabled,
                    onCheckedChange = { layersViewModel.setSkyGradientEnabled(it) },
                    help = LayerHelp(Res.string.layer_help_sky_gradient),
                )
                LayerRow(
                    icon = Res.drawable.ic_layer_hud,
                    label = Res.string.layer_hud,
                    checked = hudEnabled,
                    onCheckedChange = { layersViewModel.setHudEnabled(it) },
                    help = LayerHelp(Res.string.layer_help_hud),
                )
                if (hasCamera) {
                    LayerRow(
                        icon = Res.drawable.ic_layer_camera,
                        label = Res.string.layer_camera,
                        checked = arModeOn && sensorsAvailable,
                        onCheckedChange = onSetArMode,
                        enabled = sensorsAvailable,
                        subtitle =
                            if (sensorsAvailable) null else Res.string.layer_camera_needs_sensors,
                        help = LayerHelp(Res.string.layer_help_camera),
                    )
                }
            }
        }
    }
}

private const val SHEET_SCRIM_ALPHA = 0.32f

@Composable
private fun LayerGroupHeader(label: StringResource) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun LayerRow(
    icon: DrawableResource,
    label: StringResource,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    subtitle: StringResource? = null,
    parameters: List<LayerParameterState> = emptyList(),
    onParameterChange: (String, String) -> Unit = { _, _ -> },
    help: LayerHelp,
    initiallyExpanded: Boolean = false,
    onExpandToggled: () -> Unit = {},
    // Layer-specific switches that are not LayerParameters (e.g. star appearance).
    extraOptions: (@Composable () -> Unit)? = null,
) {
    var expanded by rememberSaveable(label) { mutableStateOf(initiallyExpanded) }
    var showHelp by rememberSaveable(label) { mutableStateOf(false) }
    if (showHelp) {
        LayerHelpDialog(icon = icon, label = label, help = help, onDismiss = { showHelp = false })
    }
    val bringIntoView = remember { BringIntoViewRequester() }
    // Once only: a rotation must not undo the user's own scrolling.
    var scrolledIntoView by rememberSaveable(label) { mutableStateOf(false) }
    if (initiallyExpanded && expanded && !scrolledIntoView) {
        LaunchedEffect(Unit) {
            // After the first layout, so the row has a position to scroll to.
            withFrameNanos {}
            bringIntoView.bringIntoView()
            scrolledIntoView = true
        }
    }
    Column(Modifier.bringIntoViewRequester(bringIntoView)) {
        LayerRowContent(
            icon = icon,
            label = label,
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            subtitle = subtitle,
            expandable = parameters.isNotEmpty() || extraOptions != null,
            expanded = expanded,
            onExpandToggle = {
                onExpandToggled()
                expanded = !expanded
            },
            onLongClick = { showHelp = true },
        )
        if (expanded) {
            for (state in parameters) {
                LayerParameterChooser(
                    state = state,
                    onSelect = { onParameterChange(state.parameter.key, it) },
                )
            }
            if (extraOptions != null) {
                Column(Modifier.padding(start = 40.dp, bottom = 8.dp)) { extraOptions() }
            }
        }
    }
}

/**
 * The chooser a parameter expands into: one segmented row of options, with the selected option's
 * description beneath it, so the difference between "true scale" and "glyphs" is explained where
 * the choice is made rather than in help text nobody opens.
 */
@Composable
private fun LayerParameterChooser(
    state: LayerParameterState,
    onSelect: (String) -> Unit,
) {
    Column(Modifier.padding(start = 40.dp, top = 4.dp, bottom = 12.dp)) {
        when (val parameter = state.parameter) {
            is LayerParameter.Choice -> {
                Text(
                    stringResource(parameterLabel(parameter.key)),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                // Equal-height segments: a label that wraps at a large font scale must not make
                // its segment taller than its neighbours.
                SingleChoiceSegmentedButtonRow(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                ) {
                    parameter.options.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = option == state.selected,
                            onClick = { onSelect(option) },
                            modifier = Modifier.fillMaxHeight(),
                            shape =
                                SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = parameter.options.size,
                                ),
                        ) {
                            Text(stringResource(parameterOptionLabel(option)))
                        }
                    }
                }
                Text(
                    stringResource(parameterOptionDescription(state.selected)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            // A switch, not a two-option segmented row: a boolean rendered as a radio pair reads
            // as a choice between two things rather than as something you turn on.
            is LayerParameter.Toggle -> {
                // A denial flips the switch back rather than leaving it on and silently never
                // notifying — the same contract the Settings notification rows use.
                val requestNotifications =
                    rememberNotificationPermissionRequest(onDenied = { onSelect(false.toString()) })

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(parameterLabel(parameter.key)),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            stringResource(parameterDescription(parameter.key)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = state.selected.toBoolean(),
                        onCheckedChange = { enabled ->
                            onSelect(enabled.toString())
                            // Any toggle that leads to a notification has to ask, and this one is
                            // the first outside Settings → Notifications. Without it the switch
                            // reads as on while the permission is ungranted and the alert never
                            // arrives — a silent failure with no way for the user to diagnose it.
                            if (enabled && parameter.requiresNotificationPermission) {
                                requestNotifications()
                            }
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LayerRowContent(
    icon: DrawableResource,
    label: StringResource,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean,
    subtitle: StringResource?,
    expandable: Boolean,
    expanded: Boolean,
    onExpandToggle: () -> Unit,
    onLongClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier =
            Modifier
                .fillMaxWidth()
                // combinedClickable rather than toggleable, which has no long-press slot. The
                // row must stay long-pressable when disabled (the camera row explains why it is
                // unavailable), so the gestures are enabled regardless and only the tap is gated.
                .semantics {
                    toggleableState = ToggleableState(checked)
                    // The gestures stay live so the row can still be long-pressed, which means
                    // the row itself must say it is disabled; only the visual Switch did.
                    if (!enabled) disabled()
                }
                .combinedClickable(
                    role = Role.Switch,
                    onLongClickLabel = stringResource(Res.string.layer_help_long_click_label),
                    onLongClick = onLongClick,
                    onClick = { if (enabled) onCheckedChange(!checked) },
                )
                .padding(vertical = 8.dp),
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = if (enabled) colors.primary else colors.disabledContent,
        )
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(label),
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) colors.onSurface else colors.disabledContent,
            )
            if (subtitle != null) {
                Text(
                    stringResource(subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (enabled) colors.onSurfaceVariant else colors.disabledContent,
                )
            }
        }
        if (expandable) {
            // Its own click target inside the clickable row: tapping the chevron opens the
            // options, tapping anywhere else still toggles the layer.
            IconButton(onClick = onExpandToggle) {
                Icon(
                    imageVector =
                        if (expanded) {
                            Icons.Filled.KeyboardArrowUp
                        } else {
                            Icons.Filled.KeyboardArrowDown
                        },
                    contentDescription = formattedStringResource(Res.string.layer_param_expand, ""),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** Layer-parameter keys → their sheet labels; the same split as [layerName]. */
private fun parameterLabel(key: String): StringResource =
    when (key) {
        LayerParameter.DISC_SIZE -> Res.string.layer_param_disc_size
        LayerParameter.PASS_ALERTS -> Res.string.layer_param_pass_alerts
        LayerParameter.ECLIPSE_ALERTS -> Res.string.layer_param_eclipse_alerts
        LayerParameter.SHOWER_ALERTS -> Res.string.layer_param_shower_alerts
        LayerParameter.ALTAZ_GRID_DENSITY -> Res.string.layer_param_altaz_grid_density
        LayerParameter.RADEC_GRID_DENSITY -> Res.string.layer_param_radec_grid_density
        LayerParameter.GRID_BRIGHTNESS -> Res.string.layer_param_grid_brightness
        else -> Res.string.layer_param_disc_size
    }

/** The one-line explanation under a [LayerParameter.Toggle]'s switch. */
private fun parameterDescription(key: String): StringResource =
    when (key) {
        LayerParameter.PASS_ALERTS -> Res.string.layer_param_pass_alerts_description
        LayerParameter.ECLIPSE_ALERTS -> Res.string.layer_param_eclipse_alerts_description
        LayerParameter.SHOWER_ALERTS -> Res.string.layer_param_shower_alerts_description
        else -> Res.string.layer_param_pass_alerts_description
    }

private fun parameterOptionLabel(option: String): StringResource =
    when (option) {
        LayerParameter.DISC_SIZE_TRUE -> Res.string.layer_param_disc_size_true
        LayerParameter.DISC_SIZE_GLYPHS -> Res.string.layer_param_disc_size_glyphs
        LayerParameter.DISC_SIZE_AUTO -> Res.string.layer_param_disc_size_auto
        LayerParameter.GRID_BRIGHTNESS_NORMAL -> Res.string.layer_param_grid_brightness_normal
        LayerParameter.GRID_BRIGHTNESS_BRIGHT -> Res.string.layer_param_grid_brightness_bright
        LayerParameter.GRID_BRIGHTNESS_BRIGHTEST ->
            Res.string.layer_param_grid_brightness_brightest
        LayerParameter.ALTAZ_GRID_DENSITY_COARSE,
        LayerParameter.RADEC_GRID_DENSITY_COARSE,
        -> Res.string.layer_param_altaz_grid_density_coarse
        LayerParameter.ALTAZ_GRID_DENSITY_MEDIUM,
        LayerParameter.RADEC_GRID_DENSITY_MEDIUM,
        -> Res.string.layer_param_altaz_grid_density_medium
        else -> Res.string.layer_param_altaz_grid_density_fine
    }

private fun parameterOptionDescription(option: String): StringResource =
    when (option) {
        LayerParameter.DISC_SIZE_TRUE -> Res.string.layer_param_disc_size_true_desc
        LayerParameter.DISC_SIZE_GLYPHS -> Res.string.layer_param_disc_size_glyphs_desc
        LayerParameter.DISC_SIZE_AUTO -> Res.string.layer_param_disc_size_auto_desc
        LayerParameter.GRID_BRIGHTNESS_NORMAL ->
            Res.string.layer_param_grid_brightness_normal_desc
        LayerParameter.GRID_BRIGHTNESS_BRIGHT ->
            Res.string.layer_param_grid_brightness_bright_desc
        LayerParameter.GRID_BRIGHTNESS_BRIGHTEST ->
            Res.string.layer_param_grid_brightness_brightest_desc
        LayerParameter.ALTAZ_GRID_DENSITY_COARSE ->
            Res.string.layer_param_altaz_grid_density_coarse_desc
        LayerParameter.ALTAZ_GRID_DENSITY_MEDIUM ->
            Res.string.layer_param_altaz_grid_density_medium_desc
        LayerParameter.RADEC_GRID_DENSITY_COARSE ->
            Res.string.layer_param_radec_grid_density_coarse_desc
        LayerParameter.RADEC_GRID_DENSITY_MEDIUM ->
            Res.string.layer_param_radec_grid_density_medium_desc
        LayerParameter.RADEC_GRID_DENSITY_FINE ->
            Res.string.layer_param_radec_grid_density_fine_desc
        else -> Res.string.layer_param_altaz_grid_density_fine_desc
    }

/**
 * What the long-press popup on a layer row says: what the layer draws, and (when it has any)
 * what the user can change about it.
 */
private class LayerHelp(
    val description: StringResource,
    val options: StringResource? = null,
)

private fun layerHelp(id: LayerId): LayerHelp =
    when (id) {
        CatalogLayers.STARS_LAYER_ID ->
            LayerHelp(Res.string.layer_help_stars, Res.string.layer_help_options_stars)
        CatalogLayers.CONSTELLATIONS_LAYER_ID -> LayerHelp(Res.string.layer_help_constellations)
        CatalogLayers.DEEP_SKY_LAYER_ID -> LayerHelp(Res.string.layer_help_deep_sky)
        SolarSystemLayer.LAYER_ID ->
            LayerHelp(
                Res.string.layer_help_solar_system,
                Res.string.layer_help_options_solar_system,
            )
        MeteorShowerLayer.LAYER_ID ->
            LayerHelp(
                Res.string.layer_help_meteor_showers,
                Res.string.layer_help_options_meteor_showers,
            )
        SatelliteLayer.LAYER_ID ->
            LayerHelp(Res.string.layer_help_satellites, Res.string.layer_help_options_satellites)
        GridLayer.LAYER_ID ->
            LayerHelp(Res.string.layer_help_grid, Res.string.layer_help_options_grid)
        HorizonLayer.LAYER_ID -> LayerHelp(Res.string.layer_help_horizon)
        EclipticLayer.LAYER_ID -> LayerHelp(Res.string.layer_help_ecliptic)
        AltAzGridLayer.LAYER_ID ->
            LayerHelp(Res.string.layer_help_altaz_grid, Res.string.layer_help_options_altaz_grid)
        else -> error("No help text for layer ${id.id}")
    }

/** The popup a long-press on a layer row opens. */
@Composable
private fun LayerHelpDialog(
    icon: DrawableResource,
    label: StringResource,
    help: LayerHelp,
    onDismiss: () -> Unit,
    // Null inside the sheet itself, where the options are already a tap away.
    onCustomize: (() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(icon), contentDescription = null) },
        title = { Text(stringResource(label)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(help.description), style = MaterialTheme.typography.bodyMedium)
                if (help.options != null) {
                    Text(
                        stringResource(Res.string.layer_help_customizable),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                    )
                    Text(
                        stringResource(help.options),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (onCustomize == null) {
                        Text(
                            stringResource(Res.string.layer_help_expand_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.layer_help_close)) }
        },
        dismissButton =
            if (help.options != null && onCustomize != null) {
                {
                    TextButton(onClick = onCustomize) {
                        Text(stringResource(Res.string.layer_help_customize))
                    }
                }
            } else {
                null
            },
    )
}

/** Core object layers — `always` in the rail (D56). */
private val RAIL_ALWAYS_IDS: List<LayerId> =
    listOf(
        CatalogLayers.STARS_LAYER_ID,
        CatalogLayers.CONSTELLATIONS_LAYER_ID,
        CatalogLayers.DEEP_SKY_LAYER_ID,
        SolarSystemLayer.LAYER_ID,
    )

/** `ifroom` rail members, dropped from the end of the rail when height runs out (D56/D58). */
private val RAIL_IFROOM_IDS: List<LayerId> =
    listOf(
        MeteorShowerLayer.LAYER_ID,
        // After meteor showers so an install without the satellite experiment loses nothing from
        // the rail's order, and before the reference layers because it is an object layer.
        SatelliteLayer.LAYER_ID,
    )

/** The non-object reference elements: the Layers sheet's second group. */
private val REFERENCE_LAYER_IDS: Set<LayerId> =
    setOf(
        GridLayer.LAYER_ID,
        HorizonLayer.LAYER_ID,
        EclipticLayer.LAYER_ID,
        AltAzGridLayer.LAYER_ID,
    )

/** One rail slot: the 48 dp minimum touch target. */
private val RAIL_SLOT: Dp = 48.dp

/** A rail divider's height contribution: 1 dp hairline + 4 dp margin either side. */
private val RAIL_DIVIDER_BLOCK: Dp = 9.dp

/** The rail pill's own vertical padding. */
private val RAIL_CONTAINER_PAD: Dp = 12.dp

/**
 * The rail labels' scrim: a soft rectangle rather than the rail's own [CircleShape], whose
 * fully-round ends would eat the first and last character of a word.
 */
private val RailLabelShape = RoundedCornerShape(6.dp)

/**
 * The farewell dissolve, which begins the moment the chrome arrives on the last teaching
 * reveal. Slow on purpose: this is the one moment the labels are *saying* something by
 * leaving, and a quick fade reads as a glitch rather than as a farewell. It carries the whole
 * gesture now that no hold precedes it, so the labels stay legible for the first second or so
 * of it and a glance at the rail catches the change happening.
 */
private const val RAIL_LABEL_FADE_MS = 3000

private fun layerName(id: LayerId): StringResource =
    when (id) {
        CatalogLayers.STARS_LAYER_ID -> Res.string.layer_stars
        CatalogLayers.CONSTELLATIONS_LAYER_ID -> Res.string.layer_constellations
        CatalogLayers.DEEP_SKY_LAYER_ID -> Res.string.layer_deep_sky
        SolarSystemLayer.LAYER_ID -> Res.string.layer_solar_system
        MeteorShowerLayer.LAYER_ID -> Res.string.layer_meteor_showers
        SatelliteLayer.LAYER_ID -> Res.string.layer_satellites
        GridLayer.LAYER_ID -> Res.string.layer_grid
        HorizonLayer.LAYER_ID -> Res.string.layer_horizon
        EclipticLayer.LAYER_ID -> Res.string.layer_ecliptic
        AltAzGridLayer.LAYER_ID -> Res.string.layer_altaz_grid
        else -> error("No display name for layer ${id.id}")
    }

/** The warm-welcome tour's stops, in presentation order (rail top-to-bottom, then actions). */
val CHROME_TOUR_STOPS: List<ChromeTourTarget> by lazy {
    (RAIL_ALWAYS_IDS + RAIL_IFROOM_IDS).map { ChromeTourTarget.Layer(it) } +
        listOf(
            ChromeTourTarget.SkyGradient,
            ChromeTourTarget.LayersExpand,
            ChromeTourTarget.Search,
            ChromeTourTarget.TimeTravel,
            ChromeTourTarget.NightMode,
            ChromeTourTarget.AutoManual,
            ChromeTourTarget.Overflow,
        )
}

/** The label the warm-welcome tour shows while spotlighting [target]. */
fun chromeTourLabel(target: ChromeTourTarget): StringResource =
    when (target) {
        is ChromeTourTarget.Layer -> layerName(target.id)
        ChromeTourTarget.SkyGradient -> Res.string.layer_sky_gradient
        ChromeTourTarget.LayersExpand -> Res.string.show_layers
        ChromeTourTarget.Search -> Res.string.search_button
        ChromeTourTarget.TimeTravel -> Res.string.time_travel_button
        ChromeTourTarget.NightMode -> Res.string.night_mode
        // The tour's canned chrome is in the sensor frame, so the button shows the hand.
        ChromeTourTarget.AutoManual -> Res.string.switch_to_manual
        ChromeTourTarget.Overflow -> Res.string.more_button
    }

/**
 * Every-rail-layer-on toggle state for the warm-welcome tour's non-interactive chrome. Satellites
 * are left out unless [satellitesEnabled], so the tour never shows a control the real rail hides.
 */
fun demoChromeToggles(satellitesEnabled: Boolean): List<LayerToggle> =
    (RAIL_ALWAYS_IDS + RAIL_IFROOM_IDS)
        .filter { satellitesEnabled || it != SatelliteLayer.LAYER_ID }
        .map { LayerToggle(it, enabled = true) }

/**
 * How many of [count] rail items (plus the divider that sets them off) fit in [maxHeight] after
 * [used] is already spoken for.
 */
internal fun railSlotsThatFit(
    used: Dp,
    maxHeight: Dp,
    count: Int,
): Int =
    (count downTo 1).firstOrNull { used + RAIL_DIVIDER_BLOCK + RAIL_SLOT * it <= maxHeight } ?: 0

/** A non-layer Display control on the rail: the sky gradient or through-camera mode. */
private class RailDisplayItem(
    val icon: DrawableResource,
    val label: StringResource,
    val help: LayerHelp,
    val checked: Boolean,
    val onClick: () -> Unit,
    val modifier: Modifier = Modifier,
    val dimmed: Boolean = false,
)

private fun layerIcon(id: LayerId): DrawableResource =
    when (id) {
        CatalogLayers.STARS_LAYER_ID -> Res.drawable.ic_layer_stars
        CatalogLayers.CONSTELLATIONS_LAYER_ID -> Res.drawable.ic_layer_constellations
        CatalogLayers.DEEP_SKY_LAYER_ID -> Res.drawable.ic_layer_deep_sky
        SolarSystemLayer.LAYER_ID -> Res.drawable.ic_layer_solar_system
        MeteorShowerLayer.LAYER_ID -> Res.drawable.ic_layer_meteor_showers
        SatelliteLayer.LAYER_ID -> Res.drawable.ic_layer_satellites
        GridLayer.LAYER_ID -> Res.drawable.ic_layer_grid
        HorizonLayer.LAYER_ID -> Res.drawable.ic_layer_horizon
        EclipticLayer.LAYER_ID -> Res.drawable.ic_layer_ecliptic
        AltAzGridLayer.LAYER_ID -> Res.drawable.ic_layer_altaz_grid
        else -> error("No icon for layer ${id.id}")
    }

/**
 * Shown under the satellite row when the layer is on but nothing has been downloaded yet.
 *
 * **A card, not a missing layer** (iconography bench, panel C). Silently drawing nothing would be
 * indistinguishable from "there is nothing up there", which is both wrong and unfixable by the
 * user; saying why is the honest version.
 *
 * No action here by design: downloads are not user-triggered (#1269).
 */
@Composable
private fun SatelliteEmptyStateCard() {
    Card(
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
        modifier = Modifier.fillMaxWidth().padding(start = 36.dp, top = 4.dp, bottom = 8.dp),
    ) {
        Text(
            stringResource(Res.string.satellites_no_data),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(12.dp),
        )
    }
}

/** Landscape right inset that clears the action column: 8 dp edge + 48 dp button + 8 dp gap. */
private val ACTION_COLUMN_CLEARANCE: Dp = 64.dp

/** Portrait room kept below the AR panel: the shutter, as placed by [shutterBottomPadding]. */
private val AR_PANEL_BOTTOM_RESERVE: Dp = 136.dp
