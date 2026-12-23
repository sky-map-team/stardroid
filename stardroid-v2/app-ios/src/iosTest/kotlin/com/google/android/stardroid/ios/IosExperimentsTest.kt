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
        private val cloudForecast: Boolean?,
    ) : FlagSource {
        override val canFetch = true

        override fun serverValue(key: String) =
            cloudForecast.takeIf { key == Experiment.CLOUD_FORECAST.key }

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
        assertThat(iosExperiments(Server(null)).isEnabled(Experiment.CLOUD_FORECAST)).isFalse()
        assertThat(iosExperiments(Server(true)).isEnabled(Experiment.CLOUD_FORECAST)).isTrue()
    }
}
