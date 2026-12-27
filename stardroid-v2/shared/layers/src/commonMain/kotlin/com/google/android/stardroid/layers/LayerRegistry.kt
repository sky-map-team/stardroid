/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.layers

import com.google.android.stardroid.astronomy.Ephemeris
import com.google.android.stardroid.astronomy.SkyTime
import com.google.android.stardroid.catalog.CatalogRepository
import com.google.android.stardroid.catalog.LocaleSpec
import com.google.android.stardroid.data.satellites.SatelliteElements
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.render.api.LayerId
import com.google.android.stardroid.settings.Settings
import com.google.android.stardroid.settings.SkySettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Instant

/**
 * Owns the full set of [SkyLayer] instances (layers-and-app.md). Constructed once per process
 * in the app graph; a future downloaded pack can contribute additional catalog-backed layers
 * as data. Visibility toggles live in DataStore, keyed by [LayerId] — the registry itself
 * knows nothing about preferences.
 */
class LayerRegistry(
    val layers: List<SkyLayer>,
) {
    companion object {
        /**
         * The current layers in toggle-UI display order (count deliberately not stated here —
         * it drifted stale twice as layers were added; check `.size` if you need it). Static so
         * the toggle UI can enumerate ids before the catalog DB has opened; [create] builds the
         * matching instances. Comets and the sky-gradient render state are later slices (D37).
         */
        val TOGGLEABLE_IDS: List<LayerId> =
            listOf(
                CatalogLayers.STARS_LAYER_ID,
                CatalogLayers.CONSTELLATIONS_LAYER_ID,
                CatalogLayers.DEEP_SKY_LAYER_ID,
                MilkyWayLayer.LAYER_ID,
                SolarSystemLayer.LAYER_ID,
                MeteorShowerLayer.LAYER_ID,
                HorizonLayer.LAYER_ID,
                EclipticLayer.LAYER_ID,
                GridLayer.LAYER_ID,
                AltAzGridLayer.LAYER_ID,
                SatelliteLayer.LAYER_ID,
            )

        /**
         * Layers that ship off until the user opts in, unlike every other layer's visible-by-
         * default (#1022): the alt/az grid is a niche aid for naked-eye/manual-mount observers,
         * not something to surface unasked. Satellites are off because turning them on is what
         * lets the app download orbit data, which shows the user's IP address to CelesTrak, so
         * the user decides. [Settings.layerEnabled]'s own default stays `true`; callers resolve
         * a layer's actual default through [defaultEnabled].
         */
        private val DEFAULT_DISABLED_IDS: Set<LayerId> =
            setOf(AltAzGridLayer.LAYER_ID, SatelliteLayer.LAYER_ID)

        /**
         * Whether [id]'s labels are drawn: on unless the stored value is exactly `"false"`, so a
         * layer with nothing stored (the search pin has no switch) keeps its labels.
         */
        fun labelsEnabled(
            settings: Settings,
            id: LayerId,
        ): Flow<Boolean> =
            settings
                .layerParameter(
                    id,
                    LayerParameter.LABELS,
                    LayerParameter.LABELS_PARAMETER.defaultValue,
                ).map { it != "false" }
                .distinctUntilChanged()

        /** Whether [id] should be visible the first time a user ever sees it. */
        fun defaultEnabled(id: LayerId): Boolean = id !in DEFAULT_DISABLED_IDS

        /**
         * [Settings.layerEnabled] resolved with this layer's own default (#1038 review):
         * centralizes the `settings.layerEnabled(id, defaultEnabled(id))` pairing so a caller
         * can't forget the default and silently fall back to [Settings.layerEnabled]'s own
         * (always-`true`) one.
         */
        fun layerEnabled(
            settings: Settings,
            id: LayerId,
        ): Flow<Boolean> = settings.layerEnabled(id, defaultEnabled(id))

        /**
         * The toggle rows to show: satellites only when [Experiment.SATELLITES] is on (D92), the
         * Milky Way only when [Experiment.MILKY_WAY] is.
         *
         * Absent rather than disabled, matching how the `CAMERA_AR`-gated surfaces behave: a
         * toggle for a feature that cannot do anything is worse than no toggle, because it invites
         * a user to turn it on and conclude the app is broken.
         */
        fun toggleableIds(
            satellitesEnabled: Boolean,
            milkyWayEnabled: Boolean,
        ): List<LayerId> =
            TOGGLEABLE_IDS.filter {
                (satellitesEnabled || it != SatelliteLayer.LAYER_ID) &&
                    (milkyWayEnabled || it != MilkyWayLayer.LAYER_ID)
            }

        /**
         * Every (layer, parameter) pair the Layers sheet can render, in the same static form
         * and for the same reason as [TOGGLEABLE_IDS]: the sheet lays out its rows before the
         * catalog DB has opened, so it cannot ask live layer instances. Each entry references
         * the declaring layer's own list rather than copying it (D91), so a parameter exists
         * in exactly one place.
         */
        val PARAMETERS: List<Pair<LayerId, LayerParameter>> =
            TOGGLEABLE_IDS.map { it to LayerParameter.LABELS_PARAMETER } +
                SolarSystemLayer.PARAMETERS.map { SolarSystemLayer.LAYER_ID to it } +
                SatelliteLayer.PARAMETERS.map { SatelliteLayer.LAYER_ID to it } +
                MeteorShowerLayer.PARAMETERS.map { MeteorShowerLayer.LAYER_ID to it } +
                GridLayer.PARAMETERS.map { GridLayer.LAYER_ID to it } +
                AltAzGridLayer.PARAMETERS.map { AltAzGridLayer.LAYER_ID to it }

        /**
         * Wires every layer to its declared dependencies — no shared context bundle. [settings]
         * is one such dependency: a layer with user-settable parameters (D87) reads its own
         * values from it, so the registry never names an individual parameter (D91).
         *
         * [clock] and [skyClock] are `TimeController.times` and `skyTimes`. The Sun, Moon and
         * planets and the horizon dimming take the sky's time, so they glide in whole-day
         * playback; satellites and meteor showers keep the time on screen.
         */
        fun create(
            catalog: CatalogRepository,
            locale: Flow<LocaleSpec>,
            strings: Flow<LayerStrings>,
            clock: Flow<Instant>,
            skyClock: Flow<SkyTime>,
            location: Flow<LatLong>,
            ephemeris: Ephemeris,
            settings: Settings,
            skySettings: SkySettings,
            satelliteElements: Flow<SatelliteElements>,
            satellitesEnabled: Boolean,
            milkyWayEnabled: Boolean,
            realTime: Flow<Boolean> = flowOf(false),
        ): LayerRegistry {
            val rotations = skyClock.map { it.rotation }
            return LayerRegistry(
                CatalogLayers.create(catalog, locale, settings.starColors) +
                    listOfNotNull(
                        // Not registered at all when the experiment is off, so the feature is
                        // absent rather than present-but-inert.
                        SatelliteLayer(satelliteElements, clock, location, realTime)
                            .takeIf { satellitesEnabled },
                        MilkyWayLayer(skySettings.effectiveLimit, catalog, locale)
                            .takeIf { milkyWayEnabled },
                        MeteorShowerLayer(catalog, locale, clock),
                        SearchPinLayer(
                            skySettings.searchPin.pinned,
                            skySettings.effectiveLimit,
                            skySettings.horizonZeniths(rotations, location),
                            settings.starColors,
                            strings,
                            skySettings.searchPin.extent,
                        ),
                        GridLayer.create(strings, settings),
                        EclipticLayer(strings),
                        HorizonLayer(strings),
                        AltAzGridLayer.create(strings, settings),
                        SolarSystemLayer.create(
                            ephemeris,
                            skyClock,
                            strings,
                            location,
                            settings,
                            skySettings.searchPin.body,
                            skySettings.effectiveLimit,
                            skySettings.horizonZeniths(rotations, location),
                        ),
                    ),
            )
        }
    }
}
