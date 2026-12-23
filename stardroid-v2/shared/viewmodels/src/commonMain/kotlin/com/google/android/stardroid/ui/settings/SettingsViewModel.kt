/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.stardroid.analytics.Analytics
import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.analytics.NoOpAnalytics
import com.google.android.stardroid.astronomy.ViewDirectionMode
import com.google.android.stardroid.settings.AutoDimness
import com.google.android.stardroid.settings.CloudForecastChoice
import com.google.android.stardroid.settings.FontSize
import com.google.android.stardroid.settings.OneEuroEaseOff
import com.google.android.stardroid.settings.OneEuroSteadiness
import com.google.android.stardroid.settings.RendererBackend
import com.google.android.stardroid.settings.Settings
import com.google.android.stardroid.settings.eclipseAlertsEnabled
import com.google.android.stardroid.settings.passAlertsEnabled
import com.google.android.stardroid.settings.setEclipseAlertsEnabled
import com.google.android.stardroid.settings.setPassAlertsEnabled
import com.google.android.stardroid.settings.setShowerAlertsEnabled
import com.google.android.stardroid.settings.showerAlertsEnabled
import com.google.android.stardroid.startup.Experiment
import com.google.android.stardroid.startup.ExperimentConfig
import com.google.android.stardroid.ui.CLOUD_FORECAST_PREFERENCE
import com.google.android.stardroid.ui.trackPreferenceChange
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Everything the settings screen shows, in v1's four-section order. */
data class SettingsUiState(
    val tapToIdentify: Boolean = true,
    val tapToIdentifyInAutoMode: Boolean = true,
    val autoLevelHorizon: Boolean = true,
    val hapticFeedback: Boolean = true,
    val fontSize: FontSize = FontSize.MEDIUM,
    val autoDimness: AutoDimness = AutoDimness.SYSTEM,
    val disableGyro: Boolean = false,
    val smoothingEnabled: Boolean = true,
    val steadiness: OneEuroSteadiness = OneEuroSteadiness.HIGH,
    val easeOff: OneEuroEaseOff = OneEuroEaseOff.MEDIUM,
    val reverseMagneticZ: Boolean = false,
    val useMagneticCorrection: Boolean = true,
    val viewDirectionMode: ViewDirectionMode = ViewDirectionMode.STANDARD,
    val enableAnalytics: Boolean = true,
    val showerAlerts: Boolean = false,
    val eclipseAlerts: Boolean = false,
    val passAlerts: Boolean = false,
    val tonightDigest: Boolean = false,
    val satelliteData: Boolean = false,
    val rendererBackend: RendererBackend = RendererBackend.GLES1,
    val announcements: Boolean = true,
    val sharing: Boolean = true,
    val cloudForecast: Boolean = false,
)

// Grouped so `state` below combines at most 5 flows at a time, each into a small typed data
// class via a constructor reference — combine's array-unpacking overload (kicks in past 5
// flows) loses static types and made the old flat version an `values[N] as T` index puzzle
// that grew more error-prone with every added setting.
private data class ControlsPrefs(
    val tapToIdentify: Boolean,
    val tapToIdentifyInAutoMode: Boolean,
    val autoLevelHorizon: Boolean,
    val hapticFeedback: Boolean,
)

private data class AppearancePrefs(
    val fontSize: FontSize,
    val autoDimness: AutoDimness,
)

private data class SensorPrefs(
    val disableGyro: Boolean,
    val reverseMagneticZ: Boolean,
    val smoothingEnabled: Boolean,
    val steadiness: OneEuroSteadiness,
    val easeOff: OneEuroEaseOff,
)

private data class MagneticPrefs(
    val useMagneticCorrection: Boolean,
    val viewDirectionMode: ViewDirectionMode,
)

private data class NotificationPrefs(
    val showerAlertsEnabled: Boolean,
    val eclipseAlertsEnabled: Boolean,
    val passAlertsEnabled: Boolean,
    val tonightDigestEnabled: Boolean,
)

private data class OtherPrefs(
    val enableAnalytics: Boolean,
    val notifications: NotificationPrefs,
    val satelliteDataEnabled: Boolean,
    val rendererBackend: RendererBackend,
    val messaging: MessagingPrefs,
)

private data class MessagingPrefs(
    val announcementsEnabled: Boolean,
    val sharingEnabled: Boolean,
    val cloudForecastEnabled: Boolean,
)

/**
 * The settings screen over the typed [Settings] flows (screens-and-startup.md): one UI state
 * combining every preference, one suspend write per control. Consumers of each preference
 * (`MapViewModel`, the sensor source, the activity's dimmer) collect [Settings] themselves —
 * this ViewModel is only the editor.
 *
 * Every write logs v1's preference-change event (`PreferenceChangeAnalyticsTracker`), with
 * the DataStore key standing in for v1's SharedPreferences key.
 */
class SettingsViewModel(
    private val settings: Settings,
    private val analytics: Analytics = NoOpAnalytics,
    experimentConfig: ExperimentConfig = ExperimentConfig.Static,
    private val fusedSensorAvailable: Boolean = true,
    gles3Available: Boolean = false,
    private val classicSensorsAvailable: Boolean = true,
    analyticsAvailable: Boolean = true,
    magneticCorrectionAvailable: Boolean = true,
) : ViewModel() {
    /**
     * Whether the "disable gyro" switch shows: it picks Android's classic accelerometer and
     * magnetometer path, and a platform without one (iOS, where Core Motion's fused attitude is
     * the only path) would show a switch that does nothing.
     */
    val classicSensorChoiceAvailable: Boolean = classicSensorsAvailable

    /**
     * Whether the analytics opt-out shows: a build that collects nothing has nothing to opt out
     * of.
     */
    val analyticsChoiceAvailable: Boolean = analyticsAvailable

    /**
     * Whether the magnetic-correction switch shows. It only hides the switch: the stored value
     * still defaults to on, so a platform that hides it must supply a zero declination (iOS,
     * where Core Motion already reports true north) or the map would correct twice.
     */
    val magneticCorrectionChoiceAvailable: Boolean = magneticCorrectionAvailable

    /** Whether the notifications section shows at all (D77 experiment gate). */
    val notificationsAvailable: Boolean =
        experimentConfig.isEnabled(Experiment.NOTIFICATIONS)

    /** Whether the "messages from Sky Map" row shows (remote announcements experiment gate). */
    val announcementsAvailable: Boolean =
        experimentConfig.isEnabled(Experiment.ANNOUNCEMENTS)

    /**
     * Whether the satellite pass-alert row shows: it needs the notifications section *and* the
     * satellites experiment, since a pass alert for a feature nobody can reach is a dead switch.
     */
    val satelliteAlertsAvailable: Boolean =
        notificationsAvailable && experimentConfig.isEnabled(Experiment.SATELLITES)

    /** Whether the cloud forecast switch shows (its experiment gate; never on F-Droid). */
    val cloudForecastAvailable: Boolean =
        experimentConfig.isEnabled(Experiment.CLOUD_FORECAST)

    /**
     * Whether to offer a choice of rendering backend at all.
     *
     * The caller folds two conditions into [gles3Available]: the [Experiment.GLES3_RENDERER]
     * flag, and whether the device can actually do GL ES 3.0. Either being false hides the row
     * rather than showing a control that silently gives you the first option back — a setting
     * that appears to do nothing is worse than an absent one.
     */
    val rendererChoiceAvailable: Boolean = gles3Available

    /**
     * Whether the classic accelerometer+magnetometer path is what's actually running, and so
     * whether its settings are the ones worth showing. `disableGyro` alone isn't enough:
     * `SensorOrientationSource` also falls back to that path on a device with no
     * `TYPE_ROTATION_VECTOR` sensor at all, where `disableGyro` stays false and the user would
     * otherwise be shown only the fused-path controls, which do nothing for them. Never, on a
     * platform without that path.
     */
    val legacyPathActive: StateFlow<Boolean> =
        settings.disableGyro
            .map { classicSensorsAvailable && (it || !fusedSensorAvailable) }
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                classicSensorsAvailable && !fusedSensorAvailable,
            )

    val state: StateFlow<SettingsUiState> =
        combine(
            combine(
                settings.tapToIdentify,
                settings.tapToIdentifyInAutoMode,
                settings.autoLevelHorizon,
                settings.hapticFeedback,
                ::ControlsPrefs,
            ),
            combine(
                settings.fontSize,
                settings.autoDimness,
                ::AppearancePrefs,
            ),
            combine(
                settings.disableGyro,
                settings.reverseMagneticZ,
                settings.smoothingEnabled,
                settings.steadiness,
                settings.easeOff,
                ::SensorPrefs,
            ),
            combine(settings.useMagneticCorrection, settings.viewDirectionMode, ::MagneticPrefs),
            combine(
                settings.enableAnalytics,
                combine(
                    settings.showerAlertsEnabled,
                    settings.eclipseAlertsEnabled,
                    settings.passAlertsEnabled,
                    settings.tonightDigestEnabled,
                    ::NotificationPrefs,
                ),
                settings.satelliteDataEnabled,
                settings.rendererBackend,
                combine(
                    settings.announcementsEnabled,
                    settings.sharingEnabled,
                    settings.cloudForecast.map { it == CloudForecastChoice.ON },
                    ::MessagingPrefs,
                ),
                ::OtherPrefs,
            ),
        ) { controls, appearance, sensors, magnetic, other ->
            SettingsUiState(
                tapToIdentify = controls.tapToIdentify,
                tapToIdentifyInAutoMode = controls.tapToIdentifyInAutoMode,
                autoLevelHorizon = controls.autoLevelHorizon,
                hapticFeedback = controls.hapticFeedback,
                fontSize = appearance.fontSize,
                autoDimness = appearance.autoDimness,
                disableGyro = sensors.disableGyro,
                reverseMagneticZ = sensors.reverseMagneticZ,
                smoothingEnabled = sensors.smoothingEnabled,
                steadiness = sensors.steadiness,
                easeOff = sensors.easeOff,
                useMagneticCorrection = magnetic.useMagneticCorrection,
                viewDirectionMode = magnetic.viewDirectionMode,
                enableAnalytics = other.enableAnalytics,
                showerAlerts = other.notifications.showerAlertsEnabled,
                eclipseAlerts = other.notifications.eclipseAlertsEnabled,
                passAlerts = other.notifications.passAlertsEnabled,
                tonightDigest = other.notifications.tonightDigestEnabled,
                satelliteData = other.satelliteDataEnabled,
                rendererBackend = other.rendererBackend,
                announcements = other.messaging.announcementsEnabled,
                sharing = other.messaging.sharingEnabled,
                cloudForecast = other.messaging.cloudForecastEnabled,
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, SettingsUiState())

    fun setTapToIdentify(enabled: Boolean) {
        trackChange("tap_to_identify", enabled)
        viewModelScope.launch { settings.setTapToIdentify(enabled) }
    }

    fun setTapToIdentifyInAutoMode(enabled: Boolean) {
        trackChange("tap_to_identify_auto_mode", enabled)
        viewModelScope.launch { settings.setTapToIdentifyInAutoMode(enabled) }
    }

    fun setAutoLevelHorizon(enabled: Boolean) {
        trackChange("auto_level_horizon", enabled)
        viewModelScope.launch { settings.setAutoLevelHorizon(enabled) }
    }

    fun setHapticFeedback(enabled: Boolean) {
        trackChange("haptic_feedback", enabled)
        viewModelScope.launch { settings.setHapticFeedback(enabled) }
    }

    fun setFontSize(size: FontSize) {
        trackChange("font_size", size)
        viewModelScope.launch { settings.setFontSize(size) }
    }

    fun setAutoDimness(dimness: AutoDimness) {
        trackChange("auto_dimness", dimness)
        viewModelScope.launch { settings.setAutoDimness(dimness) }
    }

    fun setRendererBackend(backend: RendererBackend) {
        trackChange("renderer_backend", backend)
        viewModelScope.launch { settings.setRendererBackend(backend) }
    }

    fun setDisableGyro(enabled: Boolean) {
        trackChange("disable_gyro", enabled)
        viewModelScope.launch { settings.setDisableGyro(enabled) }
    }

    fun setSmoothingEnabled(enabled: Boolean) {
        trackChange("sensor_smoothing_enabled", enabled)
        viewModelScope.launch { settings.setSmoothingEnabled(enabled) }
    }

    fun setSteadiness(level: OneEuroSteadiness) {
        trackChange("sensor_steadiness", level)
        viewModelScope.launch { settings.setSteadiness(level) }
    }

    fun setEaseOff(level: OneEuroEaseOff) {
        trackChange("sensor_ease_off", level)
        viewModelScope.launch { settings.setEaseOff(level) }
    }

    fun setReverseMagneticZ(enabled: Boolean) {
        trackChange("reverse_magnetic_z", enabled)
        viewModelScope.launch { settings.setReverseMagneticZ(enabled) }
    }

    fun setUseMagneticCorrection(enabled: Boolean) {
        trackChange("use_magnetic_correction", enabled)
        viewModelScope.launch { settings.setUseMagneticCorrection(enabled) }
    }

    fun setViewDirectionMode(mode: ViewDirectionMode) {
        trackChange("view_direction_mode", mode)
        viewModelScope.launch { settings.setViewDirectionMode(mode) }
    }

    /**
     * The opt-out switch. Tracked like any preference — the last event before collection
     * stops, mirroring v1 (the edge itself flips via `AppModule`'s settings collector).
     */
    fun setEnableAnalytics(enabled: Boolean) {
        trackChange("enable_analytics", enabled)
        viewModelScope.launch { settings.setEnableAnalytics(enabled) }
    }

    fun setShowerAlerts(enabled: Boolean) {
        trackChange("shower_alerts_enabled", enabled)
        viewModelScope.launch { settings.setShowerAlertsEnabled(enabled) }
    }

    fun setEclipseAlerts(enabled: Boolean) {
        trackChange("eclipse_alerts_enabled", enabled)
        viewModelScope.launch { settings.setEclipseAlertsEnabled(enabled) }
    }

    fun setPassAlerts(enabled: Boolean) {
        trackChange("pass_alerts_enabled", enabled)
        viewModelScope.launch { settings.setPassAlertsEnabled(enabled) }
    }

    fun setSharing(enabled: Boolean) {
        trackChange("sharing_enabled", enabled)
        viewModelScope.launch { settings.setSharingEnabled(enabled) }
    }

    /** Only for the first-use dialog's "Turn on": the switch alone must not turn it on. */
    fun agreeToCloudForecast() {
        trackChange(CLOUD_FORECAST_PREFERENCE, true)
        viewModelScope.launch { settings.agreeToCloudForecast() }
    }

    /** The switch turned off, or the dialog's "Not now". */
    fun declineCloudForecast() {
        viewModelScope.launch {
            // "Not now" after an earlier refusal changes nothing, so it isn't logged.
            val before = settings.cloudForecast.first()
            settings.declineCloudForecast()
            if (before != CloudForecastChoice.OFF) trackChange(CLOUD_FORECAST_PREFERENCE, false)
        }
    }

    fun setAnnouncements(enabled: Boolean) {
        trackChange("announcements_enabled", enabled)
        viewModelScope.launch { settings.setAnnouncementsEnabled(enabled) }
    }

    fun setTonightDigest(enabled: Boolean) {
        trackChange("tonight_digest_enabled", enabled)
        viewModelScope.launch { settings.setTonightDigestEnabled(enabled) }
    }

    /**
     * Consent to fetch satellite element sets (D92). Turning it off cancels the scheduled job on
     * the next collection in `SkyMapApplication`, so traffic stops promptly rather than at the
     * next app start.
     */
    fun setSatelliteData(enabled: Boolean) {
        viewModelScope.launch { settings.setSatelliteDataEnabled(enabled) }
    }

    /**
     * A menu destination opened from Settings, logged on the same event as the ⋮ overflow's
     * rows so the Diagnostics counter stays continuous across its move into this screen.
     */
    fun logMenuItem(label: String) {
        analytics.trackEvent(
            AnalyticsEvents.MENU_ITEM_EVENT,
            mapOf(AnalyticsEvents.MENU_ITEM_EVENT_VALUE to label),
        )
    }

    private fun trackChange(
        key: String,
        value: Any,
    ) = analytics.trackPreferenceChange(key, value)
}
