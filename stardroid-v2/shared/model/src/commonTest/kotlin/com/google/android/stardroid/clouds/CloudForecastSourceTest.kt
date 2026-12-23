/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.clouds

import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class CloudForecastSourceTest {
    @Test
    fun theUrlCarriesTheGridCell() {
        assertThat(cloudForecastUrl(LatLong(51.5, -0.25)))
            .isEqualTo("https://api.getskymap.app/v1/clouds?lat=51.50&lon=-0.25")
    }

    @Test
    fun aPreciseLocationIsRoundedInTheUrl() {
        assertThat(cloudForecastUrl(LatLong(51.4779, -0.2015)))
            .isEqualTo("https://api.getskymap.app/v1/clouds?lat=51.50&lon=-0.25")
    }

    @Test
    fun noneNeverAnswersWithABody() =
        runTest {
            assertThat(CloudForecastSource.None.fetch(LatLong(51.5, -0.25)))
                .isEqualTo(CloudForecastResponse.Failure())
        }
}
