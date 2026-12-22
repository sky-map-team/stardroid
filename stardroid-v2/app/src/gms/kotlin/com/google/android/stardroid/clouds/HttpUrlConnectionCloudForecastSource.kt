/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.clouds

import com.google.android.stardroid.data.satellites.CelesTrakEndpoint
import com.google.android.stardroid.math.LatLong
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.time.Duration.Companion.seconds

/**
 * [CloudForecastSource] over the JDK's [HttpURLConnection], with no HTTP library (D79). In the
 * gms source set only, so that the F-Droid APK doesn't hold it (cloud-forecast.md §6).
 */
class HttpUrlConnectionCloudForecastSource(
    appVersionName: String,
    private val openConnection: (URL) -> HttpURLConnection = {
        it.openConnection() as HttpURLConnection
    },
) : CloudForecastSource {
    private val userAgent = CelesTrakEndpoint.userAgent(appVersionName, "Android")

    override suspend fun fetch(location: LatLong): CloudForecastResponse {
        var connection: HttpURLConnection? = null
        return try {
            connection =
                openConnection(URL(cloudForecastUrl(location))).apply {
                    requestMethod = "GET"
                    // The repository stops waiting after 5 s; these end the abandoned call.
                    connectTimeout = TIMEOUT.inWholeMilliseconds.toInt()
                    readTimeout = TIMEOUT.inWholeMilliseconds.toInt()
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", userAgent)
                }
            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                readBoundedBody(connection)
            } else {
                CloudForecastResponse.Failure(retryAfter(connection))
            }
        } catch (e: IOException) {
            CloudForecastResponse.Failure()
        } finally {
            connection?.disconnect()
        }
    }

    // Only the whole-seconds form; the proxy sends no HTTP dates.
    private fun retryAfter(connection: HttpURLConnection) =
        connection.getHeaderField("Retry-After")?.trim()?.toLongOrNull()?.seconds

    private fun readBoundedBody(connection: HttpURLConnection): CloudForecastResponse =
        connection.inputStream.bufferedReader().use { reader ->
            val chunk = CharArray(CHUNK_CHARS)
            val body = StringBuilder()
            while (true) {
                val read = reader.read(chunk)
                if (read < 0) break
                if (body.length + read > MAX_BODY_CHARS) return CloudForecastResponse.Failure()
                body.appendRange(chunk, 0, read)
            }
            CloudForecastResponse.Body(body.toString())
        }

    private companion object {
        val TIMEOUT = 5.seconds

        /** Far above the three days of hourly values the proxy sends, about 500 bytes. */
        const val MAX_BODY_CHARS = 64 * 1024
        const val CHUNK_CHARS = 4 * 1024
    }
}
