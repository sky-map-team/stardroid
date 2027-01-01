/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ios

import com.google.android.stardroid.startup.Experiment
import com.google.android.stardroid.startup.FlagSource
import com.google.android.stardroid.testing.assertThat
import kotlin.test.Test

class IosExperimentsTest {
    private class Server(
        private val cloudForecast: Boolean? = null,
        private val milkyWay: Boolean? = null,
        private val silentCompass: Boolean? = null,
        private val cameraAr: Boolean? = null,
        private val shareSky: Boolean? = null,
    ) : FlagSource {
        override val canFetch = true

        override fun serverValue(key: String) =
            when (key) {
                Experiment.CLOUD_FORECAST.key -> cloudForecast
                Experiment.MILKY_WAY.key -> milkyWay
                Experiment.SILENT_COMPASS_NOTICE.key -> silentCompass
                Experiment.CAMERA_AR.key -> cameraAr
                Experiment.SHARE_SKY.key -> shareSky
                else -> null
            }

        override fun serverText(key: String): String? = null

        override val lastFetchTimeMillis: Long? = null

        override fun fetch(
            ignoreThrottle: Boolean,
            onDone: (updated: Boolean, error: String?) -> Unit,
        ) = onDone(false, null)
    }

    @Test
    fun theCloudForecastIsOffUntilTheServerTurnsItOn() {
        assertThat(iosExperiments(NoFlagSource).isEnabled(Experiment.CLOUD_FORECAST)).isFalse()
        assertThat(iosExperiments(Server()).isEnabled(Experiment.CLOUD_FORECAST)).isFalse()
        assertThat(
            iosExperiments(Server(cloudForecast = true)).isEnabled(Experiment.CLOUD_FORECAST),
        ).isTrue()
    }

    @Test
    fun cameraArIsOffUntilTheServerTurnsItOn() {
        assertThat(iosExperiments(Server()).isEnabled(Experiment.CAMERA_AR)).isFalse()
        assertThat(iosExperiments(Server(cameraAr = true)).isEnabled(Experiment.CAMERA_AR))
            .isTrue()
    }

    @Test
    fun skySharingIsOffUntilTheServerTurnsItOn() {
        assertThat(iosExperiments(Server()).isEnabled(Experiment.SHARE_SKY)).isFalse()
        assertThat(iosExperiments(Server(shareSky = true)).isEnabled(Experiment.SHARE_SKY))
            .isTrue()
    }

    @Test
    fun theSilentCompassNoticeIsOnUntilTheServerTurnsItOff() {
        assertThat(iosExperiments(Server()).isEnabled(Experiment.SILENT_COMPASS_NOTICE)).isTrue()
        assertThat(
            iosExperiments(Server(silentCompass = false))
                .isEnabled(Experiment.SILENT_COMPASS_NOTICE),
        ).isFalse()
    }

    // On only while it is tested. To switch it off, change ExperimentConfig.MILKY_WAY_DEFAULT,
    // milky_way_enabled in remote_config_defaults.xml and the isTrue() below.
    @Test
    fun theMilkyWayIsOnUntilTheServerTurnsItOff() {
        assertThat(iosExperiments(Server()).isEnabled(Experiment.MILKY_WAY)).isTrue()
        assertThat(iosExperiments(Server(milkyWay = false)).isEnabled(Experiment.MILKY_WAY))
            .isFalse()
    }
}
