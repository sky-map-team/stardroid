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

/** Records each request and answers with whatever [respond] does. */
class FakeCloudForecastSource(
    var respond: suspend () -> CloudForecastResponse = { CloudForecastResponse.Failure() },
) : CloudForecastSource {
    val requests = mutableListOf<LatLong>()

    override suspend fun fetch(location: LatLong): CloudForecastResponse {
        requests += location
        return respond()
    }
}
