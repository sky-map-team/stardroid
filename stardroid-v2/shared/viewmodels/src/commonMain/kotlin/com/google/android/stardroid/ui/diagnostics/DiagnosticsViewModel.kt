/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.diagnostics

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.stardroid.analytics.Analytics
import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.analytics.NoOpAnalytics
import com.google.android.stardroid.astronomy.LocalFrame
import com.google.android.stardroid.astronomy.SkyModel
import com.google.android.stardroid.astronomy.ViewDirectionMode
import com.google.android.stardroid.location.LocationState
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.render.api.RendererInfo
import com.google.android.stardroid.render.api.SkyCamera
import com.google.android.stardroid.sensors.MagneticDeclinationSource
import com.google.android.stardroid.sensors.OrientationSource
import com.google.android.stardroid.sensors.SENSOR_SILENT_AFTER_MILLIS
import com.google.android.stardroid.sensors.SensorKind
import com.google.android.stardroid.sensors.SensorPath
import com.google.android.stardroid.sensors.SensorReading
import com.google.android.stardroid.sensors.SensorStatusSource
import com.google.android.stardroid.settings.OneEuroEaseOff
import com.google.android.stardroid.settings.OneEuroSteadiness
import com.google.android.stardroid.settings.Settings
import com.google.android.stardroid.startup.ExperimentConfig
import com.google.android.stardroid.startup.FetchResult
import com.google.android.stardroid.ui.map.ReferenceFrame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlin.coroutines.CoroutineContext
import kotlin.math.sqrt

/** GPS provider status (v1's `updateLocation` provider probe). */
enum class GpsStatus {
    NO_GPS,
    ENABLED,
    DISABLED,

    /** Probing the provider threw a `SecurityException` (v1's "Permission disabled"). */
    PERMISSION_DISABLED,
}

/** Network connectivity as v1 reported it: connected or not, and over what. */
enum class NetworkStatus {
    DISCONNECTED,
    CONNECTED,
    CONNECTED_WIFI,
    CONNECTED_CELL,
}

/** One sensor's diagnostics row: absent, or present with its latest reading (if any). */
sealed class SensorRow {
    data object Absent : SensorRow()

    data class Present(val reading: SensorReading?) : SensorRow()

    /** Listed and registered, but silent past [SENSOR_SILENT_AFTER_MILLIS]: a hung driver. */
    data object NoData : SensorRow()
}

/** The 500 ms snapshot of everything the diagnostics screen polls (v1's update runnable). */
data class DiagnosticsSnapshot(
    val locationPermissionGranted: Boolean = false,
    val gpsStatus: GpsStatus = GpsStatus.NO_GPS,
    val locationState: LocationState = LocationState.Unset,
    val magneticCorrectionDeg: Double = 0.0,
    /** The drag-to-align correction pair (D64), read-only here — the setter is the drag. */
    val alignmentAzimuthDeg: Double = 0.0,
    val alignmentAltitudeDeg: Double = 0.0,
    val pointing: RaDec? = null,
    val time: Instant = Instant.fromEpochMilliseconds(0),
    val network: NetworkStatus = NetworkStatus.DISCONNECTED,
    /** Null until the GL surface has been created at least once. */
    val rendererInfo: RendererInfo? = null,
    /** The orientation-pipeline settings that shape what the sensor rows above are showing. */
    val disableGyro: Boolean = false,
    val smoothingEnabled: Boolean = false,
    val steadiness: OneEuroSteadiness = OneEuroSteadiness.MEDIUM,
    val easeOff: OneEuroEaseOff = OneEuroEaseOff.MEDIUM,
    val reverseMagneticZ: Boolean = false,
    val useMagneticCorrection: Boolean = true,
    val viewDirectionMode: ViewDirectionMode = ViewDirectionMode.STANDARD,
    val sensorPath: SensorPath = SensorPath.FUSED,
    /** The map's own view of its sensor pipeline (issue #1109), next to the settings above. */
    val mapReferenceFrame: ReferenceFrame = ReferenceFrame.SENSOR,
    /** Seconds since the map last took a sensor orientation; null if it never has. */
    val mapOrientationAgeSeconds: Double? = null,
    val rejectedSensorSamples: Int = 0,
    val smootherHeals: Int = 0,
    /** Gates the map's sensor listeners: anything below STARTED unregisters them. */
    val processLifecycleState: Lifecycle.State? = null,
)

/** [Settings.useMagneticCorrection] plus the rest of [Settings]'s orientation-pipeline knobs. */
private data class SmoothingSettings(
    val useMagneticCorrection: Boolean,
    val disableGyro: Boolean,
    val smoothingEnabled: Boolean,
    val steadiness: OneEuroSteadiness,
    val easeOff: OneEuroEaseOff,
)

/** The trailing-window pointing jitter (see [PointingJitterAccumulator]) for both pipeline stages. */
data class PointingJitterSnapshot(val raw: PointingJitter, val smoothed: PointingJitter)

/** Every [Settings] flow that shapes the sensor pipeline, bundled so it fits one combine slot. */
private data class OrientationSettingsSnapshot(
    val useMagneticCorrection: Boolean,
    val disableGyro: Boolean,
    val smoothingEnabled: Boolean,
    val steadiness: OneEuroSteadiness,
    val easeOff: OneEuroEaseOff,
    val reverseMagneticZ: Boolean,
    val viewDirectionMode: ViewDirectionMode,
)

/**
 * Feeds the diagnostics screen (screens-and-startup.md): live per-sensor rows plus a polled
 * snapshot of location/pointing/time/network state, both active only while the screen
 * collects — the sensors unregister the moment the screen closes (v1 onPause).
 *
 * Static device/app facts (model, versions) don't belong here: the screen reads them straight
 * from `Build` and the package info.
 */
@OptIn(FlowPreview::class)
class DiagnosticsViewModel(
    sensorStatus: SensorStatusSource,
    private val locationStates: StateFlow<LocationState>,
    private val camera: StateFlow<SkyCamera>,
    private val settings: Settings,
    private val declinationSource: MagneticDeclinationSource,
    private val now: () -> Instant,
    private val isLocationPermissionGranted: () -> Boolean,
    private val gpsStatus: () -> GpsStatus,
    private val networkStatus: () -> NetworkStatus,
    private val orientationSource: OrientationSource,
    private val localFrame: StateFlow<LocalFrame>,
    private val rendererInfo: () -> RendererInfo? = { null },
    private val ioContext: CoroutineContext = Dispatchers.IO,
    // Wall-clock, not [now] — [now] is celestial simulation time (time-travel-aware, per
    // screens-and-startup.md), which can sit paused while real sensor events keep arriving.
    // A jitter window keyed to a paused clock would never evict old samples.
    private val wallClockMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val analytics: Analytics = NoOpAnalytics,
    private val mapReferenceFrame: () -> ReferenceFrame = { ReferenceFrame.SENSOR },
    private val lastMapOrientationAtMillis: () -> Long? = { null },
    private val processLifecycleState: () -> Lifecycle.State? = { null },
) : ViewModel() {
    /** The "Fetch experiment flags now" button: forces a fetch and records that it was used. */
    suspend fun fetchExperiments(config: ExperimentConfig): FetchResult {
        val result = config.fetchNow()
        val outcome =
            when (result) {
                FetchResult.Unsupported -> null
                is FetchResult.Success ->
                    if (result.updated) {
                        AnalyticsEvents.EXPERIMENT_FETCH_OUTCOME_UPDATED
                    } else {
                        AnalyticsEvents.EXPERIMENT_FETCH_OUTCOME_UNCHANGED
                    }
                is FetchResult.Failure -> AnalyticsEvents.EXPERIMENT_FETCH_OUTCOME_FAILED
            }
        if (outcome != null) {
            analytics.trackEvent(
                AnalyticsEvents.EXPERIMENT_FETCH_REQUESTED_EVENT,
                mapOf(AnalyticsEvents.EXPERIMENT_FETCH_OUTCOME to outcome),
            )
        }
        return result
    }

    /**
     * The "Compass accuracy reminders" switch (C4), live rather than from the polled snapshot
     * so it moves when tapped. Null until the stored value loads, so it never flashes on.
     */
    val compassRemindersOn: StateFlow<Boolean?> =
        settings.compassRemindersStopped
            .map<Boolean, Boolean?> { !it }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Turning reminders back on restarts the count, so Stop reminders isn't offered at once. */
    fun setCompassRemindersOn(on: Boolean) {
        viewModelScope.launch {
            settings.setCompassRemindersStopped(!on)
            if (on) settings.setCompassReminderDismissals(0)
        }
    }

    /** One rate tracker per sensor kind — fed by the same collection [sensors] registers. */
    private val sensorRateAccumulators: Map<SensorKind, SensorRateAccumulator> =
        SensorKind.entries.associateWith { SensorRateAccumulator(SENSOR_RATE_WINDOW_MILLIS) }

    /** Sensor rows keyed in v1's display order. */
    val sensors: Map<SensorKind, StateFlow<SensorRow>> =
        SensorKind.entries.associateWith { kind ->
            if (!sensorStatus.hasSensor(kind)) {
                MutableStateFlow(SensorRow.Absent)
            } else {
                channelFlow<SensorRow> {
                    // Light reports only on change, so its silence means nothing.
                    val silenceTimer =
                        if (kind == SensorKind.LIGHT) {
                            null
                        } else {
                            launch {
                                delay(SENSOR_SILENT_AFTER_MILLIS)
                                send(SensorRow.NoData)
                            }
                        }
                    sensorStatus
                        .readings(kind)
                        // Runs on every raw event, ahead of the sample() below, so the rate
                        // tracker sees the sensor's real arrival cadence rather than one sample
                        // every UPDATE_PERIOD_MILLIS.
                        .onEach {
                            silenceTimer?.cancel()
                            sensorRateAccumulators.getValue(kind).recordEvent(wallClockMillis())
                        }
                        // Sensors can report far faster than the eye can read; match the polled
                        // snapshot's cadence instead of recomposing on every raw sample.
                        .sample(UPDATE_PERIOD_MILLIS)
                        .collect { send(SensorRow.Present(it)) }
                }
                    .stateIn(
                        viewModelScope,
                        // A short timeout survives config-change recomposition without
                        // unregistering and immediately re-registering the sensor listener.
                        SharingStarted.WhileSubscribed(5_000),
                        SensorRow.Present(reading = null),
                    )
            }
        }

    /**
     * How often each sensor is actually delivering events, polled at [UPDATE_PERIOD_MILLIS] so a
     * sensor that's gone silent shows growing staleness rather than a frozen last-good reading.
     * Absent sensors always report zero rate / null staleness.
     */
    val sensorRates: StateFlow<Map<SensorKind, SensorRateInfo>> =
        flow {
            while (true) {
                val now = wallClockMillis()
                emit(
                    SensorKind.entries.associateWith {
                        sensorRateAccumulators.getValue(it).snapshot(now)
                    },
                )
                delay(UPDATE_PERIOD_MILLIS)
            }
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            SensorKind.entries.associateWith { SensorRateInfo(0.0, null) },
        )

    /**
     * The rotation-vector quaternion as a row-major rotation matrix — v1 showed
     * `getRotationMatrixFromVector`'s output; this is the same construction in pure Kotlin
     * (Android's helper is unavailable to JVM tests).
     */
    val rotationMatrix: Flow<List<Float>?> =
        sensors.getValue(SensorKind.ROTATION_VECTOR).map { row ->
            val values = (row as? SensorRow.Present)?.reading?.values ?: return@map null
            if (values.size < 3) return@map null
            rotationMatrixFromVector(values)
        }

    /** Bundles every settings flow the sensor pipeline reads, one combine slot's worth. */
    private val orientationSettings: Flow<OrientationSettingsSnapshot> =
        combine(
            combine(
                settings.useMagneticCorrection,
                settings.disableGyro,
                settings.smoothingEnabled,
                settings.steadiness,
                settings.easeOff,
                ::SmoothingSettings,
            ),
            settings.reverseMagneticZ,
            settings.viewDirectionMode,
        ) { smoothing, reverseMagneticZ, viewDirectionMode ->
            OrientationSettingsSnapshot(
                useMagneticCorrection = smoothing.useMagneticCorrection,
                disableGyro = smoothing.disableGyro,
                smoothingEnabled = smoothing.smoothingEnabled,
                steadiness = smoothing.steadiness,
                easeOff = smoothing.easeOff,
                reverseMagneticZ = reverseMagneticZ,
                viewDirectionMode = viewDirectionMode,
            )
        }

    private val rawJitter = PointingJitterAccumulator(JITTER_WINDOW_MILLIS)
    private val smoothedJitter = PointingJitterAccumulator(JITTER_WINDOW_MILLIS)

    /**
     * How much the phone's resolved sky-pointing wobbles over the trailing
     * [JITTER_WINDOW_MILLIS], before and after the 1€ filter — the number that answers whether
     * [Settings.smoothingEnabled] and its steadiness/ease-off are actually doing anything.
     * Collecting this registers its own sensor listeners via
     * [OrientationSource.orientationSamples] independent of the map's; it only runs while the
     * diagnostics screen is open.
     */
    val pointingJitter: StateFlow<PointingJitterSnapshot?> =
        orientationSource
            .orientationSamples()
            .combine(settings.viewDirectionMode) { sample, mode -> sample to mode }
            .map { (sample, mode) ->
                val frame = localFrame.value
                val rawAzAlt = frame.azAlt(SkyModel.pointing(frame, sample.raw, mode).lineOfSight)
                val smoothedAzAlt =
                    frame.azAlt(SkyModel.pointing(frame, sample.smoothed, mode).lineOfSight)
                val timeMillis = wallClockMillis()
                PointingJitterSnapshot(
                    raw = rawJitter.add(timeMillis, rawAzAlt.azimuthDeg, rawAzAlt.altitudeDeg),
                    smoothed =
                        smoothedJitter.add(
                            timeMillis,
                            smoothedAzAlt.azimuthDeg,
                            smoothedAzAlt.altitudeDeg,
                        ),
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * The correction the map actually applies (MapViewModel's declination plus the
     * drag-to-align azimuth offset, D64 — v1 showed its model's live value the same way),
     * plus the raw alignment pair as its own read-only row. Reactive to settings changes
     * rather than only re-sampling them on the next 500 ms tick.
     */
    val snapshots: StateFlow<DiagnosticsSnapshot> =
        combine(
            flow {
                while (true) {
                    emit(now())
                    delay(UPDATE_PERIOD_MILLIS)
                }
            },
            locationStates,
            orientationSettings,
            settings.sensorAzimuthAdjustmentDeg,
            settings.sensorAltitudeAdjustmentDeg,
        ) { time, locationState, orientation, azimuthAdjustment, altitudeAdjustment ->
            val location = (locationState as? LocationState.Confirmed)?.location
            val declination =
                if (location != null && orientation.useMagneticCorrection) {
                    declinationSource.declinationDeg(location, time)
                } else {
                    0.0
                }
            DiagnosticsSnapshot(
                locationPermissionGranted = isLocationPermissionGranted(),
                gpsStatus = gpsStatus(),
                locationState = locationState,
                magneticCorrectionDeg = declination + azimuthAdjustment,
                alignmentAzimuthDeg = azimuthAdjustment,
                alignmentAltitudeDeg = altitudeAdjustment,
                pointing = RaDec.fromGeocentricVector(camera.value.lineOfSight),
                time = time,
                network = networkStatus(),
                rendererInfo = rendererInfo(),
                disableGyro = orientation.disableGyro,
                smoothingEnabled = orientation.smoothingEnabled,
                steadiness = orientation.steadiness,
                easeOff = orientation.easeOff,
                reverseMagneticZ = orientation.reverseMagneticZ,
                useMagneticCorrection = orientation.useMagneticCorrection,
                viewDirectionMode = orientation.viewDirectionMode,
                sensorPath = orientationSource.sensorPath(orientation.disableGyro),
                mapReferenceFrame = mapReferenceFrame(),
                mapOrientationAgeSeconds =
                    lastMapOrientationAtMillis()?.let {
                        // The wall clock can step backwards (NTP, a manual change).
                        ((wallClockMillis() - it) / 1000.0).coerceAtLeast(0.0)
                    },
                rejectedSensorSamples = orientationSource.rejectedSampleCount,
                smootherHeals = orientationSource.smootherHealCount,
                processLifecycleState = processLifecycleState(),
            )
        }.flowOn(ioContext)
            // Matches the sensor flows' timeout: survives config-change recomposition without
            // redoing the IPC-backed gpsStatus()/networkStatus() calls.
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DiagnosticsSnapshot())

    companion object {
        /** v1 `DiagnosticActivity.UPDATE_PERIOD_MILLIS`. */
        const val UPDATE_PERIOD_MILLIS = 500L

        /** Trailing window for [pointingJitter] — long enough to settle, short enough to react. */
        const val JITTER_WINDOW_MILLIS = 5_000L

        /** Trailing window for [sensorRates]' Hz estimate. */
        const val SENSOR_RATE_WINDOW_MILLIS = 3_000L

        /**
         * `SensorManager.getRotationMatrixFromVector` in pure Kotlin: the standard
         * quaternion-to-matrix expansion, deriving the scalar term when the sensor only
         * reports the vector part.
         */
        internal fun rotationMatrixFromVector(values: List<Float>): List<Float> {
            val x = values[0]
            val y = values[1]
            val z = values[2]
            val w =
                if (values.size >= 4 && values[3] != 0f) {
                    values[3]
                } else {
                    val remainder = 1f - x * x - y * y - z * z
                    if (remainder > 0f) sqrt(remainder) else 0f
                }
            return listOf(
                1f - 2f * (y * y + z * z), 2f * (x * y - z * w), 2f * (x * z + y * w),
                2f * (x * y + z * w), 1f - 2f * (x * x + z * z), 2f * (y * z - x * w),
                2f * (x * z - y * w), 2f * (y * z + x * w), 1f - 2f * (x * x + y * y),
            )
        }
    }
}
