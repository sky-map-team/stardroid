/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.settings

import com.google.android.stardroid.astronomy.ViewDirectionMode
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.render.api.LayerId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** In-memory [Settings] for JVM tests: every flow is a hot [MutableStateFlow]. */
class FakeSettings : Settings {
    private val layers = mutableMapOf<LayerId, MutableStateFlow<Boolean>>()

    private fun layerFlow(
        id: LayerId,
        default: Boolean = true,
    ) = layers.getOrPut(id) { MutableStateFlow(default) }

    override fun layerEnabled(
        id: LayerId,
        default: Boolean,
    ): Flow<Boolean> = layerFlow(id, default)

    override suspend fun setLayerEnabled(
        id: LayerId,
        enabled: Boolean,
    ) {
        layerFlow(id).value = enabled
    }

    private val parameters = mutableMapOf<String, MutableStateFlow<String>>()

    private fun parameterFlow(
        id: LayerId,
        key: String,
        default: String,
    ) = parameters.getOrPut("${id.id}/$key") { MutableStateFlow(default) }

    override fun layerParameter(
        id: LayerId,
        key: String,
        default: String,
    ): Flow<String> = parameterFlow(id, key, default)

    override suspend fun setLayerParameter(
        id: LayerId,
        key: String,
        option: String,
    ) {
        parameterFlow(id, key, option).value = option
    }

    private val night = MutableStateFlow(false)

    override val nightMode: Flow<Boolean> = night

    override suspend fun setNightMode(enabled: Boolean) {
        night.value = enabled
    }

    private val skyGradient = MutableStateFlow(true)

    override val showSkyGradient: Flow<Boolean> = skyGradient

    override suspend fun setShowSkyGradient(enabled: Boolean) {
        skyGradient.value = enabled
    }

    val faintestStarState = MutableStateFlow<Double?>(null)

    override val faintestStarMagnitude: Flow<Double?> = faintestStarState

    override suspend fun setFaintestStarMagnitude(magnitude: Double?) {
        faintestStarState.value = magnitude
    }

    val dimTowardHorizonState = MutableStateFlow(true)

    override val dimTowardHorizon: Flow<Boolean> = dimTowardHorizonState

    override suspend fun setDimTowardHorizon(enabled: Boolean) {
        dimTowardHorizonState.value = enabled
    }

    val starColorsState = MutableStateFlow(true)

    override val starColors: Flow<Boolean> = starColorsState

    override suspend fun setStarColors(enabled: Boolean) {
        starColorsState.value = enabled
    }

    val zoomRevealsState = MutableStateFlow(false)

    override val zoomReveals: Flow<Boolean> = zoomRevealsState

    override suspend fun setZoomReveals(enabled: Boolean) {
        zoomRevealsState.value = enabled
    }

    val firstMagnitudeGlowState = MutableStateFlow(true)

    override val firstMagnitudeGlow: Flow<Boolean> = firstMagnitudeGlowState

    override suspend fun setFirstMagnitudeGlow(enabled: Boolean) {
        firstMagnitudeGlowState.value = enabled
    }

    val tapToIdentifyState = MutableStateFlow(true)

    override val tapToIdentify: Flow<Boolean> = tapToIdentifyState

    override suspend fun setTapToIdentify(enabled: Boolean) {
        tapToIdentifyState.value = enabled
    }

    val tapToIdentifyInAutoModeState = MutableStateFlow(true)

    override val tapToIdentifyInAutoMode: Flow<Boolean> = tapToIdentifyInAutoModeState

    override suspend fun setTapToIdentifyInAutoMode(enabled: Boolean) {
        tapToIdentifyInAutoModeState.value = enabled
    }

    val noAutoLocateState = MutableStateFlow(false)

    override val noAutoLocate: Flow<Boolean> = noAutoLocateState

    override suspend fun setNoAutoLocate(enabled: Boolean) {
        noAutoLocateState.value = enabled
    }

    val savedLocationState = MutableStateFlow<LatLong?>(null)

    override val savedLocation: Flow<LatLong?> = savedLocationState

    override suspend fun setSavedLocation(location: LatLong) {
        savedLocationState.value = location
    }

    val showHudState = MutableStateFlow(true)

    override val showHud: Flow<Boolean> = showHudState

    override suspend fun setShowHud(enabled: Boolean) {
        showHudState.value = enabled
    }

    // Defaults to true so existing tests see the settled behavior; the first-run case sets it
    // false explicitly.
    val chromeEverToggledState = MutableStateFlow(true)

    override val chromeEverToggled: Flow<Boolean> = chromeEverToggledState

    override suspend fun setChromeEverToggled(toggled: Boolean) {
        chromeEverToggledState.value = toggled
    }

    val arAlignHintSeenState = MutableStateFlow(false)

    override val arAlignHintSeen: Flow<Boolean> = arAlignHintSeenState

    override suspend fun setArAlignHintSeen(seen: Boolean) {
        arAlignHintSeenState.value = seen
    }

    val autoLevelHorizonState = MutableStateFlow(true)

    override val autoLevelHorizon: Flow<Boolean> = autoLevelHorizonState

    override suspend fun setAutoLevelHorizon(enabled: Boolean) {
        autoLevelHorizonState.value = enabled
    }

    val fontSizeState = MutableStateFlow(FontSize.MEDIUM)

    override val fontSize: Flow<FontSize> = fontSizeState

    override suspend fun setFontSize(size: FontSize) {
        fontSizeState.value = size
    }

    val autoDimnessState = MutableStateFlow(AutoDimness.SYSTEM)

    override val autoDimness: Flow<AutoDimness> = autoDimnessState

    override suspend fun setAutoDimness(dimness: AutoDimness) {
        autoDimnessState.value = dimness
    }

    val disableGyroState = MutableStateFlow(false)

    override val disableGyro: Flow<Boolean> = disableGyroState

    override suspend fun setDisableGyro(enabled: Boolean) {
        disableGyroState.value = enabled
    }

    val smoothingEnabledState = MutableStateFlow(false)

    override val smoothingEnabled: Flow<Boolean> = smoothingEnabledState

    override suspend fun setSmoothingEnabled(enabled: Boolean) {
        smoothingEnabledState.value = enabled
    }

    val steadinessState = MutableStateFlow(OneEuroSteadiness.MEDIUM)

    override val steadiness: Flow<OneEuroSteadiness> = steadinessState

    override suspend fun setSteadiness(level: OneEuroSteadiness) {
        steadinessState.value = level
    }

    val easeOffState = MutableStateFlow(OneEuroEaseOff.MEDIUM)

    override val easeOff: Flow<OneEuroEaseOff> = easeOffState

    override suspend fun setEaseOff(level: OneEuroEaseOff) {
        easeOffState.value = level
    }

    val reverseMagneticZState = MutableStateFlow(false)

    override val reverseMagneticZ: Flow<Boolean> = reverseMagneticZState

    override suspend fun setReverseMagneticZ(enabled: Boolean) {
        reverseMagneticZState.value = enabled
    }

    val useMagneticCorrectionState = MutableStateFlow(true)

    override val useMagneticCorrection: Flow<Boolean> = useMagneticCorrectionState

    override suspend fun setUseMagneticCorrection(enabled: Boolean) {
        useMagneticCorrectionState.value = enabled
    }

    val sensorAzimuthAdjustmentState = MutableStateFlow(0.0)

    override val sensorAzimuthAdjustmentDeg: Flow<Double> = sensorAzimuthAdjustmentState

    override suspend fun setSensorAzimuthAdjustmentDeg(degrees: Double) {
        sensorAzimuthAdjustmentState.value = degrees
    }

    val sensorAltitudeAdjustmentState = MutableStateFlow(0.0)

    override val sensorAltitudeAdjustmentDeg: Flow<Double> = sensorAltitudeAdjustmentState

    override suspend fun setSensorAltitudeAdjustmentDeg(degrees: Double) {
        sensorAltitudeAdjustmentState.value = degrees
    }

    val viewDirectionModeState = MutableStateFlow(ViewDirectionMode.STANDARD)

    override val viewDirectionMode: Flow<ViewDirectionMode> = viewDirectionModeState

    override suspend fun setViewDirectionMode(mode: ViewDirectionMode) {
        viewDirectionModeState.value = mode
    }

    val compassRemindersStoppedState = MutableStateFlow(false)

    override val compassRemindersStopped: Flow<Boolean> = compassRemindersStoppedState

    override suspend fun setCompassRemindersStopped(stopped: Boolean) {
        compassRemindersStoppedState.value = stopped
    }

    val compassReminderDismissalsState = MutableStateFlow(0)

    override val compassReminderDismissals: Flow<Int> = compassReminderDismissalsState

    override suspend fun setCompassReminderDismissals(count: Int) {
        compassReminderDismissalsState.value = count
    }

    val silentCompassNoticesState = MutableStateFlow(0)

    override val silentCompassNotices: Flow<Int> = silentCompassNoticesState

    override suspend fun setSilentCompassNotices(count: Int) {
        silentCompassNoticesState.value = count
    }

    val lastCalibrationWarningMillisState = MutableStateFlow(0L)

    override val lastCalibrationWarningMillis: Flow<Long> = lastCalibrationWarningMillisState

    override suspend fun setLastCalibrationWarningMillis(timeMillis: Long) {
        lastCalibrationWarningMillisState.value = timeMillis
    }

    val enableAnalyticsState = MutableStateFlow(true)

    override val enableAnalytics: Flow<Boolean> = enableAnalyticsState

    override suspend fun setEnableAnalytics(enabled: Boolean) {
        enableAnalyticsState.value = enabled
    }

    val tonightDigestEnabledState = MutableStateFlow(false)

    override val tonightDigestEnabled: Flow<Boolean> = tonightDigestEnabledState

    override suspend fun setTonightDigestEnabled(enabled: Boolean) {
        tonightDigestEnabledState.value = enabled
    }

    val sharingEnabledState = MutableStateFlow(true)

    override val sharingEnabled: Flow<Boolean> = sharingEnabledState

    override suspend fun setSharingEnabled(enabled: Boolean) {
        sharingEnabledState.value = enabled
    }

    val hapticFeedbackState = MutableStateFlow(true)

    override val hapticFeedback: Flow<Boolean> = hapticFeedbackState

    override suspend fun setHapticFeedback(enabled: Boolean) {
        hapticFeedbackState.value = enabled
    }

    val announcementsEnabledState = MutableStateFlow(true)

    override val announcementsEnabled: Flow<Boolean> = announcementsEnabledState

    override suspend fun setAnnouncementsEnabled(enabled: Boolean) {
        announcementsEnabledState.value = enabled
    }

    val satelliteDataEnabledState = MutableStateFlow(false)

    override val satelliteDataEnabled: Flow<Boolean> = satelliteDataEnabledState

    override suspend fun setSatelliteDataEnabled(enabled: Boolean) {
        satelliteDataEnabledState.value = enabled
    }

    val cloudForecastState = MutableStateFlow(CloudForecastChoice.NOT_ASKED)

    override val cloudForecast: Flow<CloudForecastChoice> = cloudForecastState

    override suspend fun agreeToCloudForecast() {
        cloudForecastState.value = CloudForecastChoice.ON
    }

    override suspend fun declineCloudForecast() {
        cloudForecastState.value = CloudForecastChoice.OFF
    }

    val labelSizeHintShownState = MutableStateFlow(false)

    override val labelSizeHintShown: Flow<Boolean> = labelSizeHintShownState

    override suspend fun setLabelSizeHintShown() {
        labelSizeHintShownState.value = true
    }

    val rendererBackendState = MutableStateFlow(RendererBackend.GLES1)

    override val rendererBackend: Flow<RendererBackend> = rendererBackendState

    override suspend fun setRendererBackend(backend: RendererBackend) {
        rendererBackendState.value = backend
    }

    val railLabelRevealsState = MutableStateFlow(0)

    override val railLabelReveals: Flow<Int> = railLabelRevealsState

    override suspend fun incrementRailLabelReveals() {
        railLabelRevealsState.value += 1
    }

    val anchorHintsShownState = MutableStateFlow(0)

    override val anchorHintsShown: Flow<Int> = anchorHintsShownState

    override suspend fun incrementAnchorHintsShown() {
        anchorHintsShownState.value += 1
    }
}
