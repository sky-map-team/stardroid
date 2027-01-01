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

/**
 * Sky-label size (v1's `font_size`); [scale] feeds `RenderState.labelScaleFactor` (D18).
 * The ladder is re-based from v1's 0.75–2.0: the old LARGE (1.5) is the new MEDIUM default —
 * user feedback was that the original sizes ran too small on modern screens.
 */
enum class FontSize(val scale: Double) {
    SMALL(1.0),
    MEDIUM(1.5),
    LARGE(2.0),
    EXTRA_LARGE(2.5),
}

/** How hard night mode dims the screen (v1's `auto_dimness`). */
enum class AutoDimness {
    /** Leave the brightness at the system setting. */
    SYSTEM,

    /** As dim as the platform allows. */
    DIM,

    /** v1's original hand-tuned dim level (20/255). */
    CLASSIC,
}

/**
 * How steady the view is held while the phone is still — the 1€ filter's cutoff frequency at
 * rest, named in the direction the user cares about (steadier = lower cutoff). Higher settings
 * shake less but take longer to settle.
 *
 * Exposed alongside [OneEuroEaseOff] rather than as one combined level because the two are
 * meant to be tuned one at a time, in that order (issue #1007). Expect to collapse them into a
 * single ladder once field data says where the useful range is. Whether smoothing runs at all
 * is [Settings.smoothingEnabled], not a rung here — a strength ladder whose first rung is
 * secretly a power switch is the thing that made the previous arrangement confusing.
 */
enum class OneEuroSteadiness {
    LOW,
    MEDIUM,
    HIGH,
    VERY_HIGH,
    EXTREME,
}

/**
 * How much the steadying relaxes once the phone starts moving, so the view keeps up — the 1€
 * filter's `beta`. `NONE` never relaxes, leaving a plain low-pass that lags movement as much as
 * it lags jitter; it's where the paper's tuning procedure starts, with [OneEuroSteadiness]
 * tuned first against it.
 */
enum class OneEuroEaseOff {
    NONE,
    LOW,
    MEDIUM,
    HIGH,
}

/**
 * Which rendering backend draws the map.
 *
 * Two backends ship: the GL ES 1.x fixed-function one the app has always used, and a GL ES 3.0
 * one (`docs/design/render-gles3.md`). They are near-identical by design, so that the places
 * they deliberately differ — the sky gradient, label halos, the has-an-info-card marker, label
 * fading — can be judged by flipping between them on real hardware rather than argued about.
 *
 * The EGL context version is fixed when the surface is created, so a change takes effect on the
 * next map launch, not immediately.
 */
enum class RendererBackend {
    /** Fixed-function fallback: devices without GL ES 3.0, and the kill switch's target. */
    GLES1,

    /** The default where supported. Programmable pipeline; falls back to [GLES1] without 3.0. */
    GLES3,
}

/** The user's answer to the cloud forecast's first-use dialog, or their later change of mind. */
enum class CloudForecastChoice {
    /** Counts as off. */
    NOT_ASKED,
    ON,
    OFF,
}

/**
 * The app's persisted preferences, as flows so consumers react to changes from any writer
 * (map controls now, the settings screen later). Keys are new — v1's `source_provider.N`
 * SharedPreferences are deliberately not migrated (D1).
 */
interface Settings {
    /**
     * Whether [id]'s layer is drawn. Layers default to visible, as in v1, except where the
     * caller passes [default] `false` for a layer that should start off (e.g.
     * `LayerRegistry.defaultEnabled`, #1022).
     */
    fun layerEnabled(
        id: LayerId,
        default: Boolean = true,
    ): Flow<Boolean>

    suspend fun setLayerEnabled(
        id: LayerId,
        enabled: Boolean,
    )

    /**
     * The chosen option for one of [id]'s declared parameters (D87), or [default] if the user has
     * never set it. Values are the parameter's option keys.
     */
    fun layerParameter(
        id: LayerId,
        key: String,
        default: String,
    ): Flow<String>

    suspend fun setLayerParameter(
        id: LayerId,
        key: String,
        option: String,
    )

    /** One preference drives both worlds: the Compose theme and `RenderState.nightMode`. */
    val nightMode: Flow<Boolean>

    suspend fun setNightMode(enabled: Boolean)

    /**
     * Whether the sun-position sky dome is drawn. Not a layer (layers-and-app.md: the gradient
     * is a render-state), but it sits alongside the layer toggles in the UI, as in v1.
     */
    val showSkyGradient: Flow<Boolean>

    suspend fun setShowSkyGradient(enabled: Boolean)

    /**
     * The manual "Faintest object" limit (sky-legibility.md §1.7), or null for no limit. Read it
     * through [SkySettings], which also carries the live value while the slider is dragged.
     */
    val faintestStarMagnitude: Flow<Double?>

    /** Null removes the limit. */
    suspend fun setFaintestStarMagnitude(magnitude: Double?)

    /** "Dim toward the horizon" (sky-legibility.md §1.7): lowers the limit near the horizon. */
    val dimTowardHorizon: Flow<Boolean>

    suspend fun setDimTowardHorizon(enabled: Boolean)

    /** "Reveal fainter objects when zoomed in" (sky-legibility.md §1.8): default off. */
    val zoomReveals: Flow<Boolean>

    suspend fun setZoomReveals(enabled: Boolean)

    /** Whether bright stars are tinted by their B−V colour (sky-legibility.md §3). */
    val starColors: Flow<Boolean>

    suspend fun setStarColors(enabled: Boolean)

    /** Whether the brightest stars and planets get a soft glow (sky-legibility.md §2.3). */
    val firstMagnitudeGlow: Flow<Boolean>

    suspend fun setFirstMagnitudeGlow(enabled: Boolean)

    /** Whether a sky tap identifies the nearest object (v1's `show_object_info_on_tap2`). */
    val tapToIdentify: Flow<Boolean>

    suspend fun setTapToIdentify(enabled: Boolean)

    /**
     * Whether tap-to-identify also works in the sensor frame, where the view is constantly
     * moving (v1's `show_object_info_auto_mode`; on by default in v2, unlike v1).
     */
    val tapToIdentifyInAutoMode: Flow<Boolean>

    suspend fun setTapToIdentifyInAutoMode(enabled: Boolean)

    /** Manual location mode: don't acquire automatically (v1's `no_auto_locate`). */
    val noAutoLocate: Flow<Boolean>

    suspend fun setNoAutoLocate(enabled: Boolean)

    /**
     * The last confirmed observer position — written on every provider fix and manual entry,
     * read back in manual mode and as the startup seed (v1's `latitude`/`longitude` pair).
     * Null until a location has ever been set.
     */
    val savedLocation: Flow<LatLong?>

    suspend fun setSavedLocation(location: LatLong)

    /**
     * Whether the map's pointing HUD is drawn at all. On by default; when on, the HUD still
     * shows and hides with the rest of the chrome rather than being pinned on screen.
     */
    val showHud: Flow<Boolean>

    suspend fun setShowHud(enabled: Boolean)

    /**
     * Whether the user has ever shown or hidden the map chrome themselves.
     *
     * The chrome auto-hides shortly after the map opens (v1's `FullscreenControlsManager`),
     * which leaves a first-time user looking at a bare starfield with no hint that tapping
     * brings the controls back. Until they have worked the toggle once, the chrome stays put
     * and the tap teaches itself; from then on the auto-hide behaves as it always has.
     */
    val chromeEverToggled: Flow<Boolean>

    suspend fun setChromeEverToggled(toggled: Boolean)

    /** Whether the user has dismissed, or no longer needs, the AR align gesture banner. */
    val arAlignHintSeen: Flow<Boolean>

    suspend fun setArAlignHintSeen(seen: Boolean)

    /**
     * After a manual drag ends, spring the horizon back to level (v1's `auto_level_horizon`,
     * on by default).
     */
    val autoLevelHorizon: Flow<Boolean>

    suspend fun setAutoLevelHorizon(enabled: Boolean)

    /**
     * Whether the app may give haptic feedback (on by default). One switch for every haptic in
     * the app, so later ones share it; the first is the search ring landing (search.md).
     */
    val hapticFeedback: Flow<Boolean>

    suspend fun setHapticFeedback(enabled: Boolean)

    /** Sky-label size; drives `RenderState.labelScaleFactor` (v1's `font_size`). */
    val fontSize: Flow<FontSize>

    suspend fun setFontSize(size: FontSize)

    /** Night-mode screen dimming strength (v1's `auto_dimness`). */
    val autoDimness: Flow<AutoDimness>

    suspend fun setAutoDimness(dimness: AutoDimness)

    /**
     * Skip the fused rotation-vector sensor and use the classic accelerometer+magnetometer
     * path (v1's `disable_gyro`) — the escape hatch for devices with bad fused sensors.
     */
    val disableGyro: Flow<Boolean>

    suspend fun setDisableGyro(enabled: Boolean)

    /**
     * Whether the view is smoothed at all, on either sensor path (issues #963 / #1001 /
     * #1007). Off by default: most devices fuse cleanly already and 2.0.3 shipped smoothing
     * off for that reason, and an honest A/B needs a real off switch.
     */
    val smoothingEnabled: Flow<Boolean>

    suspend fun setSmoothingEnabled(enabled: Boolean)

    /** How steady the view is held while the phone is still. See [OneEuroSteadiness]. */
    val steadiness: Flow<OneEuroSteadiness>

    suspend fun setSteadiness(level: OneEuroSteadiness)

    /** How much that steadying relaxes when the phone moves. See [OneEuroEaseOff]. */
    val easeOff: Flow<OneEuroEaseOff>

    suspend fun setEaseOff(level: OneEuroEaseOff)

    /**
     * Negate the magnetometer's Z axis before fusion (v1's `reverse_magnetic_z`) — a
     * workaround for devices with a mis-mounted magnetometer.
     */
    val reverseMagneticZ: Flow<Boolean>

    suspend fun setReverseMagneticZ(enabled: Boolean)

    /**
     * Correct compass headings for local magnetic declination (v1's
     * `use_magnetic_correction`, on by default).
     */
    val useMagneticCorrection: Flow<Boolean>

    suspend fun setUseMagneticCorrection(enabled: Boolean)

    /**
     * Azimuth half of the drag-to-align sensor correction (D64): a rotation about the
     * zenith, in degrees. Set only by dragging in AR mode; shown in the map HUD and
     * diagnostics, cleared by the HUD's reset (D65). Never exposed in the settings screen.
     * Not persisted, and [AlignmentExpiry] clears it.
     */
    val sensorAzimuthAdjustmentDeg: Flow<Double>

    suspend fun setSensorAzimuthAdjustmentDeg(degrees: Double)

    /**
     * Altitude half of the drag-to-align sensor correction (D64): a rotation about the
     * camera-right axis, in degrees. Same lifecycle as [sensorAzimuthAdjustmentDeg].
     */
    val sensorAltitudeAdjustmentDeg: Flow<Double>

    suspend fun setSensorAltitudeAdjustmentDeg(degrees: Double)

    /** Which phone axis points at the sky in sensor mode (v1's `viewing_direction`). */
    val viewDirectionMode: Flow<ViewDirectionMode>

    suspend fun setViewDirectionMode(mode: ViewDirectionMode)

    /** Compass reminders off (C4); the old page's "don't show again" key, so that carries over. */
    val compassRemindersStopped: Flow<Boolean>

    suspend fun setCompassRemindersStopped(stopped: Boolean)

    /** How many times the user has dismissed the compass reminder, across sessions (C4). */
    val compassReminderDismissals: Flow<Int>

    suspend fun setCompassReminderDismissals(count: Int)

    /**
     * How many "compass isn't responding" notices have been shown since the compass last worked.
     * Caps the notice for a phone whose compass is listed but never answers; reset on recovery.
     */
    val silentCompassNotices: Flow<Int>

    suspend fun setSilentCompassNotices(count: Int)

    /**
     * Whether usage statistics are collected (v1's `enable_analytics`). The default is
     * per-flavor, as in v1: opted in on gms, permanently false on fdroid (whose analytics
     * edge is a no-op regardless).
     */
    val enableAnalytics: Flow<Boolean>

    suspend fun setEnableAnalytics(enabled: Boolean)

    /**
     * When the low-accuracy warning last fired, epoch millis; 0 until the first warning
     * (v1's `Last calibration warning time`). Throttles the calibration nudge.
     */
    val lastCalibrationWarningMillis: Flow<Long>

    suspend fun setLastCalibrationWarningMillis(timeMillis: Long)

    /** The tonight's-sky digest notification (D77). Off until the user opts in. */
    val tonightDigestEnabled: Flow<Boolean>

    suspend fun setTonightDigestEnabled(enabled: Boolean)

    /**
     * Messages from the Sky Map team (remote announcements) on every surface — notification,
     * widget banner and launch dialog. On by default, since they are rare; this is the opt-out.
     */
    val announcementsEnabled: Flow<Boolean>

    suspend fun setAnnouncementsEnabled(enabled: Boolean)

    /**
     * Off hides every share entry point and keeps AR photos save-only. New share features must
     * check it.
     */
    val sharingEnabled: Flow<Boolean>

    suspend fun setSharingEnabled(enabled: Boolean)

    /**
     * Consent to fetch satellite element sets from CelesTrak (D92).
     *
     * Not the same act as wanting to *see* the satellite layer — a user can have the feature and
     * still decline the network request — so it is a separate gate from the layer's visibility.
     * The default differs by flavor: on for gms, whose users already run a build that talks to
     * Firebase, and off for fdroid, where network access is flagged in the anti-features metadata
     * and the audience expects opt-in.
     */
    val satelliteDataEnabled: Flow<Boolean>

    suspend fun setSatelliteDataEnabled(enabled: Boolean)

    /**
     * The user's answer on sending a coarse location for the cloud forecast: not asked yet, on or
     * off (cloud-forecast.md §6). Only [CloudForecastChoice.ON] permits a request.
     */
    val cloudForecast: Flow<CloudForecastChoice>

    /**
     * Records the user's agreement, given in a dialog that says what is sent, and turns the
     * forecast on. The only way to turn it on, so nothing can do so without asking.
     */
    suspend fun agreeToCloudForecast()

    /** The user said no when asked, or turned the forecast off later. */
    suspend fun declineCloudForecast()

    /**
     * Whether the "labels don't scale with zoom" hint has been shown. Fires at most once ever,
     * on the first deep zoom — the moment the user is actually wondering why the names stayed
     * small — and points at [fontSize], which they would otherwise never find.
     */
    val labelSizeHintShown: Flow<Boolean>

    suspend fun setLabelSizeHintShown()

    /**
     * Which rendering backend draws the map. See [RendererBackend]. An explicit choice wins;
     * otherwise GLES3 while the remote flag is on, else GLES1. GLES3 silently falls back to GLES1
     * wherever the flag is off or the device has no GL ES 3.0.
     */
    val rendererBackend: Flow<RendererBackend>

    suspend fun setRendererBackend(backend: RendererBackend)

    /**
     * How many times the map chrome has been revealed with the rail's name labels attached.
     * The labels teach what the icons mean and then get out of the way: they ride the first
     * few reveals and fade out on the last one, so the final appearance is itself the lesson
     * that they are leaving. Counts reveals, not sessions — a user who opens the app three
     * times without ever showing the chrome has been taught nothing.
     */
    val railLabelReveals: Flow<Int>

    suspend fun incrementRailLabelReveals()

    /** How many time-travel anchor changes have been explained with a hint. */
    val anchorHintsShown: Flow<Int>

    suspend fun incrementAnchorHintsShown()
}
