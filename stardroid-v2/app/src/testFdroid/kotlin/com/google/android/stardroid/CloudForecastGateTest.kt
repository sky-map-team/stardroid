/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid

import android.app.Application
import com.google.android.stardroid.clouds.CloudForecastSource
import com.google.android.stardroid.startup.Experiment
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock

/** F-Droid never gets the cloud forecast (cloud-forecast.md §6). */
class CloudForecastGateTest {
    private val application = mock(Application::class.java)

    @Test
    fun `the flag is off`() {
        val config = FlavorEdges.experimentConfig(application)

        assertThat(config.isEnabled(Experiment.CLOUD_FORECAST)).isFalse()
    }

    @Test
    fun `there is no HTTP client to ask with`() {
        assertThat(FlavorEdges.cloudForecastSource(application))
            .isSameInstanceAs(CloudForecastSource.None)
    }
}
