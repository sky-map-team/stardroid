/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.clouds

import com.google.android.stardroid.events.CloudGridCell
import com.google.android.stardroid.math.LatLong
import kotlin.time.Duration

/** What one request to the cloud forecast proxy came back with. */
sealed interface CloudForecastResponse {
    /** A successful answer, not yet parsed. */
    data class Body(
        val text: String,
    ) : CloudForecastResponse

    /** Anything else. [retryAfter] is the response's `Retry-After`, if it sent one. */
    data class Failure(
        val retryAfter: Duration? = null,
    ) : CloudForecastResponse
}

/** The platform's HTTP client for the cloud forecast proxy (cloud-forecast.md §4). */
fun interface CloudForecastSource {
    /**
     * One GET of [cloudForecastUrl], with no retries: when to ask is `CloudForecastRepository`'s
     * decision. [location] is already rounded to the 0.25° grid. Called off the main thread, which
     * it may block.
     *
     * Only a 200 is a [CloudForecastResponse.Body]; redirects are not followed, and anything else
     * is a failure. The proxy sends `Retry-After` in whole seconds only. Send no cookies,
     * credentials or identifiers.
     *
     * Implementations set their own connect and read timeouts, as a blocked call outlives the
     * repository's 5 s limit, and stop reading a body far larger than a forecast (a few KB).
     */
    suspend fun fetch(location: LatLong): CloudForecastResponse

    /** For builds without the feature (F-Droid): never makes a request. */
    data object None : CloudForecastSource {
        override suspend fun fetch(location: LatLong): CloudForecastResponse =
            CloudForecastResponse.Failure()
    }
}

/** Rounds [location] itself, so that no caller can send a precise one. */
fun cloudForecastUrl(location: LatLong): String {
    val cell = CloudGridCell.of(location)
    return "https://api.getskymap.app/v1/clouds?lat=${cell.lat}&lon=${cell.lon}"
}
