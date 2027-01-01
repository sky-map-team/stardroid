/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.android.stardroid.astronomy.ViewDirectionMode
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.render.api.LayerId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** [Settings] on Preferences DataStore; the app's single settings file. */
class DataStoreSettings(
    private val dataStore: DataStore<Preferences>,
    enableAnalyticsDefault: Boolean = true,
    satelliteDataDefault: Boolean = true,
    smoothingEnabledDefault: Boolean = false,
    private val rendererBackendDefault: () -> RendererBackend = { RendererBackend.GLES1 },
) : Settings {
    override fun layerEnabled(
        id: LayerId,
        default: Boolean,
    ): Flow<Boolean> = boolean(layerKey(id), default)

    override suspend fun setLayerEnabled(
        id: LayerId,
        enabled: Boolean,
    ) {
        dataStore.edit { it[layerKey(id)] = enabled }
    }

    override fun layerParameter(
        id: LayerId,
        key: String,
        default: String,
    ): Flow<String> =
        safeData()
            .map { it[layerParameterKey(id, key)] ?: default }
            .distinctUntilChanged()

    override suspend fun setLayerParameter(
        id: LayerId,
        key: String,
        option: String,
    ) {
        dataStore.edit { it[layerParameterKey(id, key)] = option }
    }

    override val nightMode: Flow<Boolean> = boolean(NIGHT_MODE, default = false)

    override suspend fun setNightMode(enabled: Boolean) {
        dataStore.edit { it[NIGHT_MODE] = enabled }
    }

    override val showSkyGradient: Flow<Boolean> = boolean(SHOW_SKY_GRADIENT, default = true)

    override suspend fun setShowSkyGradient(enabled: Boolean) {
        dataStore.edit { it[SHOW_SKY_GRADIENT] = enabled }
    }

    override val faintestStarMagnitude: Flow<Double?> =
        safeData()
            .map { it[FAINTEST_STAR_MAGNITUDE] }
            .distinctUntilChanged()

    override suspend fun setFaintestStarMagnitude(magnitude: Double?) {
        dataStore.edit {
            if (magnitude == null) {
                it.remove(FAINTEST_STAR_MAGNITUDE)
            } else {
                it[FAINTEST_STAR_MAGNITUDE] = magnitude
            }
        }
    }

    override val dimTowardHorizon: Flow<Boolean> = boolean(DIM_TOWARD_HORIZON, default = true)

    override suspend fun setDimTowardHorizon(enabled: Boolean) {
        dataStore.edit { it[DIM_TOWARD_HORIZON] = enabled }
    }

    override val starColors: Flow<Boolean> = boolean(STAR_COLORS, default = true)

    override suspend fun setStarColors(enabled: Boolean) {
        dataStore.edit { it[STAR_COLORS] = enabled }
    }

    override val zoomReveals: Flow<Boolean> = boolean(ZOOM_REVEALS, default = false)

    override suspend fun setZoomReveals(enabled: Boolean) {
        dataStore.edit { it[ZOOM_REVEALS] = enabled }
    }

    override val firstMagnitudeGlow: Flow<Boolean> = boolean(FIRST_MAGNITUDE_GLOW, default = true)

    override suspend fun setFirstMagnitudeGlow(enabled: Boolean) {
        dataStore.edit { it[FIRST_MAGNITUDE_GLOW] = enabled }
    }

    override val tapToIdentify: Flow<Boolean> = boolean(TAP_TO_IDENTIFY, default = true)

    override suspend fun setTapToIdentify(enabled: Boolean) {
        dataStore.edit { it[TAP_TO_IDENTIFY] = enabled }
    }

    override val tapToIdentifyInAutoMode: Flow<Boolean> =
        boolean(TAP_TO_IDENTIFY_AUTO_MODE, default = true)

    override suspend fun setTapToIdentifyInAutoMode(enabled: Boolean) {
        dataStore.edit { it[TAP_TO_IDENTIFY_AUTO_MODE] = enabled }
    }

    override val noAutoLocate: Flow<Boolean> = boolean(NO_AUTO_LOCATE, default = false)

    override suspend fun setNoAutoLocate(enabled: Boolean) {
        dataStore.edit { it[NO_AUTO_LOCATE] = enabled }
    }

    override val savedLocation: Flow<LatLong?> =
        safeData()
            .map { prefs ->
                val latitude = prefs[LATITUDE] ?: return@map null
                val longitude = prefs[LONGITUDE] ?: return@map null
                LatLong(latitude, longitude)
            }
            .distinctUntilChanged()

    override suspend fun setSavedLocation(location: LatLong) {
        dataStore.edit {
            it[LATITUDE] = location.latitudeDeg
            it[LONGITUDE] = location.longitudeDeg
        }
    }

    override val showHud: Flow<Boolean> = boolean(SHOW_HUD, default = true)

    override suspend fun setShowHud(enabled: Boolean) {
        dataStore.edit { it[SHOW_HUD] = enabled }
    }

    override val chromeEverToggled: Flow<Boolean> = boolean(CHROME_EVER_TOGGLED, default = false)

    override suspend fun setChromeEverToggled(toggled: Boolean) {
        dataStore.edit { it[CHROME_EVER_TOGGLED] = toggled }
    }

    override val arAlignHintSeen: Flow<Boolean> = boolean(AR_ALIGN_HINT_SEEN, default = false)

    override suspend fun setArAlignHintSeen(seen: Boolean) {
        dataStore.edit { it[AR_ALIGN_HINT_SEEN] = seen }
    }

    override val autoLevelHorizon: Flow<Boolean> = boolean(AUTO_LEVEL_HORIZON, default = true)

    override suspend fun setAutoLevelHorizon(enabled: Boolean) {
        dataStore.edit { it[AUTO_LEVEL_HORIZON] = enabled }
    }

    override val fontSize: Flow<FontSize> = enum(FONT_SIZE, FontSize.MEDIUM)

    override suspend fun setFontSize(size: FontSize) {
        dataStore.edit { it[FONT_SIZE] = size.name }
    }

    override val autoDimness: Flow<AutoDimness> = enum(AUTO_DIMNESS, AutoDimness.SYSTEM)

    override suspend fun setAutoDimness(dimness: AutoDimness) {
        dataStore.edit { it[AUTO_DIMNESS] = dimness.name }
    }

    override val disableGyro: Flow<Boolean> = boolean(DISABLE_GYRO, default = false)

    override suspend fun setDisableGyro(enabled: Boolean) {
        dataStore.edit { it[DISABLE_GYRO] = enabled }
    }

    // New keys rather than reusing rotation_low_pass/rotation_deadband/sensor_damping: those
    // held levels for filters that no longer exist, so an old value would be meaningless here
    // (issue #1007). Anyone who had tuned them starts from these defaults instead.
    override val smoothingEnabled: Flow<Boolean> =
        boolean(SMOOTHING_ENABLED, default = smoothingEnabledDefault)

    override suspend fun setSmoothingEnabled(enabled: Boolean) {
        dataStore.edit { it[SMOOTHING_ENABLED] = enabled }
    }

    override val steadiness: Flow<OneEuroSteadiness> =
        enum(STEADINESS, OneEuroSteadiness.HIGH)

    override suspend fun setSteadiness(level: OneEuroSteadiness) {
        dataStore.edit { it[STEADINESS] = level.name }
    }

    override val easeOff: Flow<OneEuroEaseOff> = enum(EASE_OFF, OneEuroEaseOff.MEDIUM)

    override suspend fun setEaseOff(level: OneEuroEaseOff) {
        dataStore.edit { it[EASE_OFF] = level.name }
    }

    override val reverseMagneticZ: Flow<Boolean> = boolean(REVERSE_MAGNETIC_Z, default = false)

    override suspend fun setReverseMagneticZ(enabled: Boolean) {
        dataStore.edit { it[REVERSE_MAGNETIC_Z] = enabled }
    }

    override val useMagneticCorrection: Flow<Boolean> =
        boolean(USE_MAGNETIC_CORRECTION, default = true)

    override suspend fun setUseMagneticCorrection(enabled: Boolean) {
        dataStore.edit { it[USE_MAGNETIC_CORRECTION] = enabled }
    }

    // Held in memory only: a saved correction goes stale and leaves the map wrong.
    private val azimuthAdjustment = MutableStateFlow(0.0)
    private val altitudeAdjustment = MutableStateFlow(0.0)

    override val sensorAzimuthAdjustmentDeg: Flow<Double> = azimuthAdjustment.asStateFlow()

    override suspend fun setSensorAzimuthAdjustmentDeg(degrees: Double) {
        azimuthAdjustment.value = degrees
    }

    override val sensorAltitudeAdjustmentDeg: Flow<Double> = altitudeAdjustment.asStateFlow()

    override suspend fun setSensorAltitudeAdjustmentDeg(degrees: Double) {
        altitudeAdjustment.value = degrees
    }

    override val viewDirectionMode: Flow<ViewDirectionMode> =
        enum(VIEW_DIRECTION_MODE, ViewDirectionMode.STANDARD)

    override suspend fun setViewDirectionMode(mode: ViewDirectionMode) {
        dataStore.edit { it[VIEW_DIRECTION_MODE] = mode.name }
    }

    override val compassRemindersStopped: Flow<Boolean> =
        boolean(COMPASS_REMINDERS_STOPPED, default = false)

    override suspend fun setCompassRemindersStopped(stopped: Boolean) {
        dataStore.edit { it[COMPASS_REMINDERS_STOPPED] = stopped }
    }

    override val compassReminderDismissals: Flow<Int> =
        safeData()
            .map { it[COMPASS_REMINDER_DISMISSALS] ?: 0 }
            .distinctUntilChanged()

    override suspend fun setCompassReminderDismissals(count: Int) {
        dataStore.edit { it[COMPASS_REMINDER_DISMISSALS] = count }
    }

    override val silentCompassNotices: Flow<Int> =
        safeData()
            .map { it[SILENT_COMPASS_NOTICES] ?: 0 }
            .distinctUntilChanged()

    override suspend fun setSilentCompassNotices(count: Int) {
        dataStore.edit { it[SILENT_COMPASS_NOTICES] = count }
    }

    override val enableAnalytics: Flow<Boolean> =
        boolean(ENABLE_ANALYTICS, default = enableAnalyticsDefault)

    override suspend fun setEnableAnalytics(enabled: Boolean) {
        dataStore.edit { it[ENABLE_ANALYTICS] = enabled }
    }

    override val lastCalibrationWarningMillis: Flow<Long> =
        safeData()
            .map { it[LAST_CALIBRATION_WARNING] ?: 0L }
            .distinctUntilChanged()

    override suspend fun setLastCalibrationWarningMillis(timeMillis: Long) {
        dataStore.edit { it[LAST_CALIBRATION_WARNING] = timeMillis }
    }

    override val satelliteDataEnabled: Flow<Boolean> =
        boolean(SATELLITE_DATA_ENABLED, default = satelliteDataDefault)

    override suspend fun setSatelliteDataEnabled(enabled: Boolean) {
        dataStore.edit { it[SATELLITE_DATA_ENABLED] = enabled }
    }

    override val cloudForecast: Flow<CloudForecastChoice> =
        enum(CLOUD_FORECAST, CloudForecastChoice.NOT_ASKED)

    override suspend fun agreeToCloudForecast() {
        dataStore.edit { it[CLOUD_FORECAST] = CloudForecastChoice.ON.name }
    }

    override suspend fun declineCloudForecast() {
        dataStore.edit { it[CLOUD_FORECAST] = CloudForecastChoice.OFF.name }
    }

    override val tonightDigestEnabled: Flow<Boolean> =
        boolean(TONIGHT_DIGEST_ENABLED, default = false)

    override suspend fun setTonightDigestEnabled(enabled: Boolean) {
        dataStore.edit { it[TONIGHT_DIGEST_ENABLED] = enabled }
    }

    override val sharingEnabled: Flow<Boolean> = boolean(SHARING_ENABLED, default = true)

    override suspend fun setSharingEnabled(enabled: Boolean) {
        dataStore.edit { it[SHARING_ENABLED] = enabled }
    }

    override val hapticFeedback: Flow<Boolean> = boolean(HAPTIC_FEEDBACK, default = true)

    override suspend fun setHapticFeedback(enabled: Boolean) {
        dataStore.edit { it[HAPTIC_FEEDBACK] = enabled }
    }

    override val announcementsEnabled: Flow<Boolean> =
        boolean(ANNOUNCEMENTS_ENABLED, default = true)

    override suspend fun setAnnouncementsEnabled(enabled: Boolean) {
        dataStore.edit { it[ANNOUNCEMENTS_ENABLED] = enabled }
    }

    override val labelSizeHintShown: Flow<Boolean> =
        boolean(LABEL_SIZE_HINT_SHOWN, default = false)

    override suspend fun setLabelSizeHintShown() {
        dataStore.edit { it[LABEL_SIZE_HINT_SHOWN] = true }
    }

    override val rendererBackend: Flow<RendererBackend> =
        enum(RENDERER_BACKEND) { rendererBackendDefault() }

    override suspend fun setRendererBackend(backend: RendererBackend) {
        dataStore.edit { it[RENDERER_BACKEND] = backend.name }
    }

    override val railLabelReveals: Flow<Int> =
        safeData()
            .map { it[RAIL_LABEL_REVEALS] ?: 0 }
            .distinctUntilChanged()

    override suspend fun incrementRailLabelReveals() {
        // Saturates rather than wrapping: this only ever gets compared against a small
        // threshold, and an Int that overflows would silently bring the labels back.
        dataStore.edit {
            val seen = it[RAIL_LABEL_REVEALS] ?: 0
            if (seen < Int.MAX_VALUE) it[RAIL_LABEL_REVEALS] = seen + 1
        }
    }

    override val anchorHintsShown: Flow<Int> =
        safeData()
            .map { it[ANCHOR_HINTS_SHOWN] ?: 0 }
            .distinctUntilChanged()

    override suspend fun incrementAnchorHintsShown() {
        dataStore.edit { it[ANCHOR_HINTS_SHOWN] = (it[ANCHOR_HINTS_SHOWN] ?: 0) + 1 }
    }

    private fun boolean(
        key: Preferences.Key<Boolean>,
        default: Boolean,
    ): Flow<Boolean> =
        safeData()
            .map { it[key] ?: default }
            .distinctUntilChanged()

    /** An enum stored by name; unknown stored values fall back to [default]. */
    private inline fun <reified T : Enum<T>> enum(
        key: Preferences.Key<String>,
        default: T,
    ): Flow<T> = enum(key) { default }

    /** Lazy default, for values decided by a remote flag. */
    private inline fun <reified T : Enum<T>> enum(
        key: Preferences.Key<String>,
        crossinline default: () -> T,
    ): Flow<T> =
        safeData()
            .map { prefs ->
                prefs[key]?.let { name -> enumValues<T>().firstOrNull { it.name == name } }
                    ?: default()
            }
            .distinctUntilChanged()

    /** The preferences stream with the standard unreadable-file fallback. */
    private fun safeData(): Flow<Preferences> =
        dataStore.data
            .catch { e ->
                if (e is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw e
                }
            }

    companion object {
        /** Namespaced by the stable `LayerId`, e.g. `layer_visible/catalog/stars`. */
        private fun layerKey(id: LayerId) = booleanPreferencesKey("layer_visible/${id.id}")

        private fun layerParameterKey(
            id: LayerId,
            key: String,
        ) = stringPreferencesKey("layer_param/${id.id}/$key")

        private val NIGHT_MODE = booleanPreferencesKey("night_mode")

        private val SHOW_SKY_GRADIENT = booleanPreferencesKey("show_sky_gradient")

        private val FAINTEST_STAR_MAGNITUDE = doublePreferencesKey("faintest_star_magnitude")

        private val DIM_TOWARD_HORIZON = booleanPreferencesKey("dim_toward_horizon")

        private val STAR_COLORS = booleanPreferencesKey("star_colors")

        private val ZOOM_REVEALS = booleanPreferencesKey("zoom_reveals")

        private val FIRST_MAGNITUDE_GLOW = booleanPreferencesKey("first_magnitude_glow")

        private val TAP_TO_IDENTIFY = booleanPreferencesKey("tap_to_identify")

        private val TAP_TO_IDENTIFY_AUTO_MODE = booleanPreferencesKey("tap_to_identify_auto_mode")

        private val NO_AUTO_LOCATE = booleanPreferencesKey("no_auto_locate")

        private val LATITUDE = doublePreferencesKey("latitude")

        private val LONGITUDE = doublePreferencesKey("longitude")

        private val SHOW_HUD = booleanPreferencesKey("show_hud")

        private val CHROME_EVER_TOGGLED = booleanPreferencesKey("chrome_ever_toggled")
        private val AR_ALIGN_HINT_SEEN = booleanPreferencesKey("ar_align_hint_seen")

        private val AUTO_LEVEL_HORIZON = booleanPreferencesKey("auto_level_horizon")

        private val FONT_SIZE = stringPreferencesKey("font_size")

        private val AUTO_DIMNESS = stringPreferencesKey("auto_dimness")

        private val DISABLE_GYRO = booleanPreferencesKey("disable_gyro")

        private val SMOOTHING_ENABLED = booleanPreferencesKey("sensor_smoothing_enabled")

        private val STEADINESS = stringPreferencesKey("sensor_steadiness")

        private val EASE_OFF = stringPreferencesKey("sensor_ease_off")

        private val REVERSE_MAGNETIC_Z = booleanPreferencesKey("reverse_magnetic_z")

        private val USE_MAGNETIC_CORRECTION = booleanPreferencesKey("use_magnetic_correction")

        private val VIEW_DIRECTION_MODE = stringPreferencesKey("view_direction_mode")

        // The old page's "don't show again" key, kept so that opt-out survives (C4).
        private val COMPASS_REMINDERS_STOPPED =
            booleanPreferencesKey("dont_show_calibration_dialog")

        private val COMPASS_REMINDER_DISMISSALS =
            intPreferencesKey("compass_reminder_dismissals")

        private val SILENT_COMPASS_NOTICES = intPreferencesKey("silent_compass_notices")

        private val LAST_CALIBRATION_WARNING = longPreferencesKey("last_calibration_warning")

        private val ENABLE_ANALYTICS = booleanPreferencesKey("enable_analytics")

        private val SATELLITE_DATA_ENABLED = booleanPreferencesKey("satellite_data_enabled")

        private val CLOUD_FORECAST = stringPreferencesKey("cloud_forecast")

        private val TONIGHT_DIGEST_ENABLED = booleanPreferencesKey("tonight_digest_enabled")

        private val ANNOUNCEMENTS_ENABLED = booleanPreferencesKey("announcements_enabled")

        private val SHARING_ENABLED = booleanPreferencesKey("sharing_enabled")

        private val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")

        private val LABEL_SIZE_HINT_SHOWN = booleanPreferencesKey("label_size_hint_shown")

        private val RAIL_LABEL_REVEALS = intPreferencesKey("rail_label_reveals")
        private val ANCHOR_HINTS_SHOWN = intPreferencesKey("anchor_hints_shown")
        private val RENDERER_BACKEND = stringPreferencesKey("renderer_backend")
    }
}
