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
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import kotlin.time.Duration.Companion.seconds

class HttpUrlConnectionCloudForecastSourceTest {
    private val location = LatLong(51.4779, -0.0015)

    private class FakeConnection(
        url: URL,
        private val status: Int = HTTP_OK,
        private val body: String = "",
        private val headers: Map<String, String> = emptyMap(),
        private val failure: IOException? = null,
        private val stream: (() -> InputStream)? = null,
    ) : HttpURLConnection(url) {
        var disconnected = false
        var bodyRead = false

        override fun getResponseCode(): Int {
            failure?.let { throw it }
            return status
        }

        override fun getInputStream(): InputStream {
            bodyRead = true
            return stream?.invoke() ?: ByteArrayInputStream(body.toByteArray())
        }

        override fun getHeaderField(name: String): String? = headers[name]

        override fun connect() = Unit

        override fun disconnect() {
            disconnected = true
        }

        override fun usingProxy(): Boolean = false
    }

    private val opened = mutableListOf<FakeConnection>()

    private fun source(connection: (URL) -> FakeConnection) =
        HttpUrlConnectionCloudForecastSource(
            appVersionName = "2.5.0:Curiosity",
            openConnection = { url -> connection(url).also(opened::add) },
        )

    @Test
    fun `makes one bounded GET of the proxy with the rounded location`() =
        runTest {
            val response = source { FakeConnection(it, body = "{}") }.fetch(location)

            assertThat(response).isEqualTo(CloudForecastResponse.Body("{}"))
            val connection = opened.single()
            assertThat(connection.url.toString())
                .isEqualTo("https://api.getskymap.app/v1/clouds?lat=51.50&lon=0.00")
            assertThat(connection.requestMethod).isEqualTo("GET")
            assertThat(connection.connectTimeout).isEqualTo(5_000)
            assertThat(connection.readTimeout).isEqualTo(5_000)
            assertThat(connection.instanceFollowRedirects).isFalse()
            assertThat(connection.getRequestProperty("User-Agent"))
                .isEqualTo("SkyMap/2.5.0 (Android; +https://github.com/sky-map-team/stardroid)")
            assertThat(connection.disconnected).isTrue()
        }

    @Test
    fun `a 503 passes its Retry-After on`() =
        runTest {
            val response =
                source {
                    FakeConnection(it, status = 503, headers = mapOf("Retry-After" to "120"))
                }.fetch(location)

            assertThat(response).isEqualTo(CloudForecastResponse.Failure(120.seconds))
        }

    @Test
    fun `a Retry-After that isn't whole seconds counts as absent`() =
        runTest {
            for (value in listOf("Wed, 21 Oct 2026 07:28:00 GMT", "1.5", "")) {
                val response =
                    source {
                        FakeConnection(it, status = 503, headers = mapOf("Retry-After" to value))
                    }.fetch(location)

                assertThat(response).isEqualTo(CloudForecastResponse.Failure())
            }
        }

    @Test
    fun `a redirect is a failure and is not followed`() =
        runTest {
            val response =
                source {
                    FakeConnection(
                        it,
                        status = 302,
                        headers = mapOf("Location" to "https://example.com/"),
                    )
                }.fetch(location)

            assertThat(response).isEqualTo(CloudForecastResponse.Failure())
            assertThat(opened).hasSize(1)
            assertThat(opened.single().instanceFollowRedirects).isFalse()
            assertThat(opened.single().bodyRead).isFalse()
        }

    @Test
    fun `a timeout is a failure`() =
        runTest {
            val response =
                source { FakeConnection(it, failure = SocketTimeoutException()) }.fetch(location)

            assertThat(response).isEqualTo(CloudForecastResponse.Failure())
            assertThat(opened.single().disconnected).isTrue()
        }

    @Test
    fun `an oversized body is a failure`() =
        runTest {
            val response =
                source { FakeConnection(it, body = "x".repeat(64 * 1024 + 1)) }.fetch(location)

            assertThat(response).isEqualTo(CloudForecastResponse.Failure())
        }

    @Test
    fun `a body of exactly the cap is accepted`() =
        runTest {
            val body = "x".repeat(64 * 1024)

            val response = source { FakeConnection(it, body = body) }.fetch(location)

            assertThat(response).isEqualTo(CloudForecastResponse.Body(body))
        }

    @Test
    fun `a connection lost mid-body is a failure`() =
        runTest {
            val broken = {
                object : InputStream() {
                    private var sent = false

                    override fun read(): Int {
                        if (sent) throw IOException("reset")
                        sent = true
                        return '{'.code
                    }
                }
            }

            val response = source { FakeConnection(it, stream = broken) }.fetch(location)

            assertThat(response).isEqualTo(CloudForecastResponse.Failure())
            assertThat(opened.single().disconnected).isTrue()
        }
}
