/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.layers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.stardroid.analytics.Analytics
import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.analytics.NoOpAnalytics
import com.google.android.stardroid.data.satellites.ElementFreshness
import com.google.android.stardroid.layers.LayerParameter
import com.google.android.stardroid.layers.LayerRegistry
import com.google.android.stardroid.layers.SatelliteLayer
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.render.api.LayerId
import com.google.android.stardroid.satellites.SatelliteUiStatus
import com.google.android.stardroid.settings.Settings
import com.google.android.stardroid.settings.SkyCheck
import com.google.android.stardroid.settings.SkyPreset
import com.google.android.stardroid.settings.SkySettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlin.math.roundToInt

/**
 * How healthy a layer's underlying data is, shown as a corner badge on its glyph.
 *
 * A UI-agnostic enum rather than a colour, so the ViewModel stays free of Compose; the mapping to
 * the AGENTS.md status palette happens at the drawing site.
 *
 * Only satellites use this today. The glyph's *shape* stays fixed whatever the badge says, so
 * "is the layer on?" and "is its data any good?" stay two separately readable questions rather
 * than one overloaded icon (the iconography bench, panel C).
 */
enum class LayerDataStatus {
    /** 3–10 days old: usable, worth mentioning. `status_ok`. */
    AGEING,

    /** Past 10 days: degraded enough that pass times are suppressed. `status_warning`. */
    STALE,

    /** Nothing cached at all. `status_absent`. */
    ABSENT,
}

/** One row of the layer-toggle UI. */
data class LayerToggle(
    val id: LayerId,
    val enabled: Boolean,
    /**
     * Data-freshness badge, or null when the layer has no data health to report — which is every
     * layer but satellites, since a star catalog shipped in the APK cannot go stale.
     */
    val dataStatus: LayerDataStatus? = null,
)

/** A layer's declared parameter plus the option currently in force (D87). */
data class LayerParameterState(
    val id: LayerId,
    val parameter: LayerParameter,
    val selected: String,
)

/**
 * Toggle states ↔ DataStore (layers-and-app.md). The registry's toggleable set is static;
 * enablement comes from [Settings], so a change from any writer (this sheet, a future
 * settings screen) reaches both the checkboxes and the render binder.
 */
class LayersViewModel(
    private val settings: Settings,
    private val skySettings: SkySettings,
    private val analytics: Analytics = NoOpAnalytics,
    // No default. A defaulted gate is one nobody has to wire, and an unwired one silently hides
    // the feature with nothing failing to say so — which is exactly what happened first time.
    satellitesEnabled: Boolean,
    /**
     * Whether the notifications experiment is on. Parameters that exist only to opt in to a
     * notification are withheld from [parameters] when it is off: nothing would ever be sent, so
     * offering the switch — and asking for POST_NOTIFICATIONS to back it — is a silent failure.
     * No default, for the same reason as [satellitesEnabled].
     */
    notificationsEnabled: Boolean,
    /**
     * Freshness of the cached satellite element sets, or null where there is no satellite feature
     * to report on (the tour's canned chrome, and tests that do not care).
     */
    satelliteStatus: Flow<SatelliteUiStatus?> = flowOf(null),
    /** Null where there is no catalogue or location to count from; the Sky section then omits it. */
    visibleStars: VisibleStarCounter? = null,
    /** Where the user is, for "Check my sky"; null while unknown, which disables that button. */
    private val skyCheckLocation: () -> LatLong? = { null },
    private val skyCheckClock: () -> Instant = { Clock.System.now() },
) : ViewModel() {
    private val toggleableIds = LayerRegistry.toggleableIds(satellitesEnabled)

    val toggles: StateFlow<List<LayerToggle>> =
        combine(
            combine(
                toggleableIds.map { id ->
                    LayerRegistry.layerEnabled(settings, id).map { LayerToggle(id, it) }
                },
            ) { it.toList() },
            satelliteStatus,
        ) { rows, status ->
            rows.map { row ->
                if (row.id == SatelliteLayer.LAYER_ID) {
                    row.copy(dataStatus = status?.freshness?.asDataStatus())
                } else {
                    row
                }
            }
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            toggleableIds.map { LayerToggle(it, enabled = LayerRegistry.defaultEnabled(it)) },
        )

    /**
     * True when satellites are on but there is nothing cached to draw — the state the empty-state
     * card explains. Distinct from "the layer is off", which needs no explanation.
     */
    val satelliteDataMissing: StateFlow<Boolean> =
        combine(
            LayerRegistry.layerEnabled(settings, SatelliteLayer.LAYER_ID),
            satelliteStatus,
        ) { enabled, status ->
            satellitesEnabled && enabled && status?.freshness == ElementFreshness.ABSENT
        }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /**
     * The sky gradient rides along with the layer toggles in the UI (as it did in v1's layer
     * list) even though it's a render-state, not a layer (layers-and-app.md).
     */
    val skyGradientEnabled: StateFlow<Boolean> =
        settings.showSkyGradient.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    /**
     * The pointing HUD, alongside the sky gradient as display state rather than a layer. Off
     * removes it entirely; on leaves it showing and hiding with the rest of the chrome.
     */
    val hudEnabled: StateFlow<Boolean> =
        settings.showHud.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setHudEnabled(enabled: Boolean) {
        trackToggle("hud", enabled)
        viewModelScope.launch { settings.setShowHud(enabled) }
    }

    /** The Sky section's "Faintest object" limit; null is the slider's "Everything" end. */
    val faintestStar: StateFlow<Double?> =
        skySettings.faintestStarMagnitude.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * Stars above the horizon under the current limit, rounded for display (0 means fewer than
     * 10), or null while unknown. May lag the clock by up to one time bucket
     * ([VisibleStarCounter.BUCKET_MS]). Only computed while the sheet observes it.
     */
    val visibleStarCount: StateFlow<Int?> =
        (visibleStars?.counts(skySettings.faintestStarMagnitude) ?: emptyFlow())
            .map(VisibleStarCounter::displayCount)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** While the slider is dragged: the map follows, nothing is written yet. */
    fun previewFaintestStar(magnitude: Double?) {
        skySettings.preview(magnitude)
    }

    /** When the drag ends (or a tap or accessibility action sets the slider). */
    fun setFaintestStar(magnitude: Double?) {
        trackLimit(magnitude, AnalyticsEvents.FAINTEST_LIMIT_SOURCE_SLIDER)
        viewModelScope.launch { skySettings.commit(magnitude) }
    }

    /** Whether "Check my sky" can run now; asked when the sheet opens and when it is pressed. */
    fun skyCheckAvailability(): SkyCheck.Availability =
        skyCheckLocation()?.let { SkyCheck.availability(it, skyCheckClock()) }
            ?: SkyCheck.Availability.NoLocation

    fun magnitudeInfoOpened() {
        analytics.trackEvent(AnalyticsEvents.MAGNITUDE_INFO_OPENED_EVENT, emptyMap())
    }

    /** [skyCheckAvailability] for when the sheet opens; reports why the button is disabled. */
    fun skyCheckShown(): SkyCheck.Availability {
        val availability = skyCheckAvailability()
        val reason =
            when (availability) {
                is SkyCheck.Availability.Ready -> null
                SkyCheck.Availability.NotDark -> AnalyticsEvents.CHECK_MY_SKY_REASON_NOT_DARK
                SkyCheck.Availability.NothingUp -> AnalyticsEvents.CHECK_MY_SKY_REASON_NOTHING_UP
                SkyCheck.Availability.NoLocation ->
                    AnalyticsEvents.CHECK_MY_SKY_REASON_NO_LOCATION
            }
        if (reason != null) {
            trackSkyCheck(
                AnalyticsEvents.CHECK_MY_SKY_STEP_UNAVAILABLE,
                AnalyticsEvents.CHECK_MY_SKY_REASON to reason,
            )
        }
        return availability
    }

    /** The user pressed "Check my sky"; null if it is no longer available. */
    fun openSkyCheck(): SkyCheck.Availability.Ready? {
        val ready = skyCheckAvailability() as? SkyCheck.Availability.Ready ?: return null
        trackSkyCheck(AnalyticsEvents.CHECK_MY_SKY_STEP_OPENED, asterismParam(ready.asterism))
        return ready
    }

    fun cancelSkyCheck(asterism: SkyCheck.Asterism) {
        trackSkyCheck(AnalyticsEvents.CHECK_MY_SKY_STEP_CANCELLED, asterismParam(asterism))
    }

    /** Null [group] is "I can't see any". */
    fun completeSkyCheck(
        asterism: SkyCheck.Asterism,
        group: Int?,
    ) {
        if (group == null) {
            trackSkyCheck(AnalyticsEvents.CHECK_MY_SKY_STEP_NONE_VISIBLE, asterismParam(asterism))
            applySkyCheck(SkyCheck.NOTHING_LIMIT)
        } else {
            val limit = SkyCheck.limitForGroup(group) ?: return
            trackSkyCheck(
                AnalyticsEvents.CHECK_MY_SKY_STEP_COMPLETED,
                asterismParam(asterism),
                AnalyticsEvents.CHECK_MY_SKY_GROUP to ('A' + group).toString(),
            )
            applySkyCheck(limit)
        }
    }

    /** A "Check my sky" answer: eases the limit there like a preset, and outlives the dialog. */
    fun applySkyCheck(magnitude: Double) {
        trackLimit(magnitude, AnalyticsEvents.FAINTEST_LIMIT_SOURCE_CHECK_MY_SKY)
        viewModelScope.launch { skySettings.setLimit(magnitude, animate = true) }
    }

    private fun asterismParam(asterism: SkyCheck.Asterism) =
        AnalyticsEvents.CHECK_MY_SKY_ASTERISM to asterism.id.name.lowercase()

    private fun trackSkyCheck(
        step: String,
        vararg params: Pair<String, String>,
    ) {
        analytics.trackEvent(
            AnalyticsEvents.CHECK_MY_SKY_EVENT,
            mapOf(AnalyticsEvents.CHECK_MY_SKY_STEP to step) + params,
        )
    }

    private fun trackLimit(
        magnitude: Double?,
        source: String,
        preset: SkyPreset? = null,
    ) {
        val mag =
            if (magnitude == null || SkySettings.normalize(magnitude) == null) {
                AnalyticsEvents.FAINTEST_LIMIT_ALL
            } else {
                ((magnitude * 2).roundToInt() / 2.0).toString()
            }
        val params =
            mutableMapOf(
                AnalyticsEvents.FAINTEST_LIMIT_MAG to mag,
                AnalyticsEvents.FAINTEST_LIMIT_SOURCE to source,
            )
        preset?.let { params[AnalyticsEvents.FAINTEST_LIMIT_PRESET] = it.name.lowercase() }
        analytics.trackEvent(AnalyticsEvents.FAINTEST_LIMIT_EVENT, params)
    }

    /** The preset the limit is at, or heading to; null once anything else moves it. */
    val selectedPreset: StateFlow<SkyPreset?> =
        skySettings.selectedPreset.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** A preset chip: eases the limit there over 600 ms; it outlives the sheet closing. */
    fun selectPreset(preset: SkyPreset) {
        trackLimit(preset.magnitude, AnalyticsEvents.FAINTEST_LIMIT_SOURCE_PRESET, preset)
        viewModelScope.launch { skySettings.setLimit(preset.magnitude, animate = true) }
    }

    /** The Sky section's "Dim toward the horizon" switch. */
    val dimTowardHorizon: StateFlow<Boolean> =
        skySettings.dimTowardHorizon.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setDimTowardHorizon(enabled: Boolean) {
        trackToggle("dim_toward_horizon", enabled)
        viewModelScope.launch { skySettings.setDimTowardHorizon(enabled) }
    }

    /** The Sky section's "Star colors" switch (sky-legibility.md §3). */
    val starColors: StateFlow<Boolean> =
        settings.starColors.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setStarColors(enabled: Boolean) {
        trackToggle("star_colors", enabled)
        viewModelScope.launch { settings.setStarColors(enabled) }
    }

    /** The Sky section's "Reveal fainter stars when zoomed in" switch. */
    val zoomReveals: StateFlow<Boolean> =
        skySettings.zoomReveals.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setZoomReveals(enabled: Boolean) {
        trackToggle("zoom_reveals", enabled)
        viewModelScope.launch { skySettings.setZoomReveals(enabled) }
    }

    /** The Sky section's "Bright star glow" switch (sky-legibility.md §2.3). */
    val firstMagnitudeGlow: StateFlow<Boolean> =
        settings.firstMagnitudeGlow.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setFirstMagnitudeGlow(enabled: Boolean) {
        trackToggle("bright_star_glow", enabled)
        viewModelScope.launch { settings.setFirstMagnitudeGlow(enabled) }
    }

    // Registry parameters minus notification opt-ins while the experiment is off.
    private val offeredParameters =
        LayerRegistry.PARAMETERS.filter { (_, parameter) ->
            notificationsEnabled ||
                !(parameter is LayerParameter.Toggle && parameter.requiresNotificationPermission)
        }

    /**
     * The parameters every layer declares, with their current selections — one entry per
     * (layer, parameter). Empty for every layer but the solar system so far.
     */
    val parameters: StateFlow<List<LayerParameterState>> =
        if (offeredParameters.isEmpty()) {
            MutableStateFlow(emptyList<LayerParameterState>()).asStateFlow()
        } else {
            combine(
                offeredParameters.map { (id, parameter) ->
                    settings
                        .layerParameter(id, parameter.key, parameter.defaultValue)
                        .map { LayerParameterState(id, parameter, it) }
                },
            ) { it.toList() }
                .stateIn(
                    viewModelScope,
                    SharingStarted.Eagerly,
                    offeredParameters.map { (id, p) ->
                        LayerParameterState(id, p, p.defaultValue)
                    },
                )
        }

    fun setParameter(
        id: LayerId,
        key: String,
        option: String,
    ) {
        analytics.trackEvent(
            AnalyticsEvents.LAYER_PARAMETER_EVENT,
            mapOf(
                AnalyticsEvents.LAYER_PARAMETER_LAYER to id.id,
                AnalyticsEvents.LAYER_PARAMETER_KEY to key,
                AnalyticsEvents.LAYER_PARAMETER_VALUE to option,
            ),
        )
        viewModelScope.launch { settings.setLayerParameter(id, key, option) }
    }

    fun setEnabled(
        id: LayerId,
        enabled: Boolean,
    ) {
        trackToggle(id.id, enabled)
        viewModelScope.launch { settings.setLayerEnabled(id, enabled) }
    }

    fun setSkyGradientEnabled(enabled: Boolean) {
        // Not a layer internally, but it toggles alongside them in the sheet.
        trackToggle("sky_gradient", enabled)
        viewModelScope.launch { settings.setShowSkyGradient(enabled) }
    }

    /** v1's layer toggle event; the stable `LayerId` replaces the `source_provider.N` map. */
    private fun trackToggle(
        name: String,
        enabled: Boolean,
    ) {
        analytics.trackEvent(
            AnalyticsEvents.LAYER_TOGGLED_EVENT,
            mapOf(
                AnalyticsEvents.LAYER_TOGGLED_NAME to name,
                AnalyticsEvents.LAYER_TOGGLED_ENABLED to enabled.toString(),
            ),
        )
    }
}

/** The AGENTS.md status band a given freshness falls in. Fresh data earns no badge at all. */
private fun ElementFreshness.asDataStatus(): LayerDataStatus? =
    when (this) {
        ElementFreshness.FRESH -> null
        ElementFreshness.AGEING -> LayerDataStatus.AGEING
        ElementFreshness.STALE -> LayerDataStatus.STALE
        ElementFreshness.ABSENT -> LayerDataStatus.ABSENT
    }
