/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.startup

/** Feature-flag experiments, keyed as v1's Remote Config parameters. */
enum class Experiment(val key: String) {
    /** Shower-peak and tonight-digest notifications and their settings section (D77). */
    NOTIFICATIONS("notifications_enabled"),

    /** Through-camera AR mode and its Layers-sheet toggle (camera-ar-mode.md/D64). */
    CAMERA_AR("camera_ar_enabled"),

    /** Sharing the sky: the overflow row and the in-AR share shutter. */
    SHARE_SKY("share_sky_enabled"),

    /** Sharing an object or the Tonight card as an image (share-object-card.md). */
    SHARE_OBJECT("share_object_enabled"),

    /**
     * Satellite tracking — the layer, the pass predictor and the CelesTrak fetch (D92).
     *
     * The primary gate: nothing satellite-related is reachable unless this is on. It matters more
     * than the other flags here because the feature depends on a third party whose usage policy
     * firewalls misbehaving clients, so this is the lever that turns the whole thing off remotely
     * if our traffic ever looks wrong.
     *
     * The key is `satellites_v2_enabled`, not `satellites_enabled`: 2.3.0-2.3.2 read the old key
     * with the old on-by-default behaviour (issue #1269), so it stays false in Remote Config for
     * good rather than gating them by app version.
     */
    SATELLITES("satellites_v2_enabled"),

    /**
     * The GL ES 3.0 rendering backend and the settings row that selects it
     * (render-gles3.md, PR #1058).
     *
     * A kill switch as much as a rollout gate, and the reason it is a *remote* flag rather than
     * a build-time one: a rendering backend is the component most likely to fail in ways we
     * cannot reproduce — a driver that mis-compiles a shader or ignores a GL guarantee shows up
     * as a black sky on one vendor's GPU and nowhere else. With this off, the backend cannot be
     * selected and any device that already chose it falls back to GLES1 on the next launch,
     * without shipping a release.
     *
     * On by default; see `Settings.rendererBackend` for how it also sets the default engine.
     */
    GLES3_RENDERER("gles3_renderer_enabled"),

    /**
     * Remotely authored announcements on the notification, widget and interstitial surfaces
     * (docs/design/remote-announcements.md). The kill switch for the whole feature.
     *
     * `announcements_enabled` is the old key: builds reading it poll from every install, so it
     * can be turned off for them without affecting later builds (#1498).
     */
    ANNOUNCEMENTS("announcements_v2_enabled"),

    /**
     * The "Debug stamp" switch in the AR still controls, which prints capture diagnostics onto
     * the shared image. Debug builds always have it.
     */
    AR_DEBUG_STAMP("ar_debug_stamp_enabled"),

    /** The Tonight sheet's cloud forecast, its setting and its requests (cloud-forecast.md). */
    CLOUD_FORECAST("cloud_forecast_enabled"),

    /**
     * The Milky Way band, its names, the tap on them, its Layers-sheet row and its search
     * highlight (sky-legibility.md §6).
     */
    MILKY_WAY("milky_way_enabled"),

    /**
     * The "your compass isn't responding" notice on the map and the liveness check behind it
     * (compass-expectations.md C10). On by default: a kill switch, because the 5-second silence
     * threshold can't be tried on every phone's sensor hub. The Diagnostics "No data" row is not
     * gated.
     */
    SILENT_COMPASS_NOTICE("silent_compass_notice_enabled"),
}

/** The outcome of [ExperimentConfig.fetchNow]. */
sealed interface FetchResult {
    /** This config has no server to fetch from. */
    data object Unsupported : FetchResult

    /** Fetched and activated; [updated] is true when the activated values changed. */
    data class Success(val updated: Boolean) : FetchResult

    data class Failure(val message: String) : FetchResult
}

/**
 * Which experiments are on. The gms flavor backs this with Firebase Remote Config
 * (`RemoteConfigExperimentConfig`); the fdroid flavor answers [Static] — the shipped
 * defaults, as in v1 (D49).
 */
fun interface ExperimentConfig {
    fun isEnabled(experiment: Experiment): Boolean

    /**
     * [experiment] as the config stands now, for a gate about to cause network traffic. The same
     * as [isEnabled] unless the config freezes its values for the launch.
     */
    fun isEnabledNow(experiment: Experiment): Boolean = isEnabled(experiment)

    /**
     * [experiment]'s value for Diagnostics: the server's, if it has sent one, marked "(ignored)"
     * where this platform doesn't use it.
     */
    fun diagnosticValue(experiment: Experiment): String = isEnabled(experiment).toString()

    /**
     * Epoch millis of the last successful fetch from the server, or null if there has been none
     * (or this config never fetches, as on fdroid).
     */
    val lastFetchTimeMillis: Long? get() = null

    /** Whether [fetchNow] does anything — false for configs with no server. */
    val canFetch: Boolean get() = false

    /**
     * Fetches and activates the server config now, ignoring the usual 12-hour throttle — a
     * testing aid for Diagnostics. Only meaningful when [canFetch] is true.
     */
    suspend fun fetchNow(): FetchResult = FetchResult.Unsupported

    /**
     * Fetches and activates so a gate about to cause network traffic reads a current value; false
     * if the values may be stale. The caller bounds the wait. Configs with no server are current.
     */
    suspend fun awaitFresh(): Boolean = if (canFetch) fetchNow() is FetchResult.Success else true

    companion object {
        /**
         * The shipped default of [Experiment.MILKY_WAY]: on while it is tested, to be switched
         * off before the Euclid launch, here and in `remote_config_defaults.xml`.
         */
        const val MILKY_WAY_DEFAULT = true

        /**
         * The shipped defaults, kept in sync with `remote_config_defaults.xml` except for
         * [Experiment.ANNOUNCEMENTS], which that file turns on: fdroid has no messages to show.
         */
        val Static: ExperimentConfig =
            ExperimentConfig {
                when (it) {
                    Experiment.NOTIFICATIONS -> true
                    Experiment.CAMERA_AR -> false
                    Experiment.SHARE_SKY -> false
                    Experiment.SHARE_OBJECT -> false
                    // Emergency 2.3.2: off while CelesTrak traffic is investigated (issue #1269).
                    Experiment.SATELLITES -> false
                    Experiment.GLES3_RENDERER -> true
                    Experiment.ANNOUNCEMENTS -> false
                    Experiment.AR_DEBUG_STAMP -> false
                    Experiment.CLOUD_FORECAST -> false
                    Experiment.MILKY_WAY -> MILKY_WAY_DEFAULT
                    Experiment.SILENT_COMPASS_NOTICE -> true
                }
            }
    }
}
