/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ios

import com.google.android.stardroid.clouds.CloudForecastResponse
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.testing.assertThat
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.runBlocking
import platform.Foundation.HTTPShouldHandleCookies
import platform.Foundation.NSData
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequest
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionResponseAllow
import platform.Foundation.NSURLSessionResponseCancel
import platform.Foundation.NSURLSessionResponseDisposition
import platform.Foundation.NSURLSessionTaskStateSuspended
import platform.Foundation.create
import platform.Foundation.dataTaskWithURL
import platform.Foundation.valueForHTTPHeaderField
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class UrlSessionCloudForecastSourceTest {
    private fun answer(
        status: Int = 200,
        retryAfter: String? = null,
        vararg chunks: String,
        failed: Boolean = false,
    ): CloudForecastResponse {
        val reader = CloudResponseReader()
        if (reader.onHeaders(status, retryAfter)) {
            chunks.forEach { reader.onBytes(it.encodeToByteArray()) }
        }
        return reader.finish(failed)
    }

    @Test
    fun aCompleteOkAnswerIsTheBody() {
        assertThat(answer(chunks = arrayOf("{\"a\":", "1}")))
            .isEqualTo(CloudForecastResponse.Body("{\"a\":1}"))
    }

    @Test
    fun aCharacterSplitBetweenChunksIsKeptWhole() {
        val bytes = "25°".encodeToByteArray()
        val reader = CloudResponseReader()
        reader.onHeaders(200, null)
        reader.onBytes(bytes.copyOfRange(0, 3))
        reader.onBytes(bytes.copyOfRange(3, bytes.size))

        assertThat(reader.finish(failed = false)).isEqualTo(CloudForecastResponse.Body("25°"))
    }

    @Test
    fun a503PassesItsRetryAfterOn() {
        // Its body is never asked for, so the task ends as cancelled.
        assertThat(answer(status = 503, retryAfter = " 120 ", failed = true))
            .isEqualTo(CloudForecastResponse.Failure(120.seconds))
    }

    @Test
    fun aRetryAfterThatIsNotWholeSecondsCountsAsAbsent() {
        for (value in listOf("Wed, 21 Oct 2026 07:28:00 GMT", "1.5", "")) {
            assertThat(answer(status = 503, retryAfter = value))
                .isEqualTo(CloudForecastResponse.Failure())
        }
    }

    @Test
    fun onlyA200IsASuccess() {
        for (status in listOf(204, 301, 302, 400, 404, 500, 502)) {
            val reader = CloudResponseReader()
            assertThat(reader.onHeaders(status, null)).isFalse()
            assertThat(reader.finish(failed = false)).isEqualTo(CloudForecastResponse.Failure())
        }
    }

    @Test
    fun noResponseIsAFailure() {
        assertThat(CloudResponseReader().finish(failed = true))
            .isEqualTo(CloudForecastResponse.Failure())
    }

    @Test
    fun aConnectionLostMidBodyIsAFailure() {
        assertThat(answer(chunks = arrayOf("{"), failed = true))
            .isEqualTo(CloudForecastResponse.Failure())
    }

    @Test
    fun aBodyOfExactlyTheCapIsAccepted() {
        val body = "x".repeat(64 * 1024)

        assertThat(answer(chunks = arrayOf(body))).isEqualTo(CloudForecastResponse.Body(body))
    }

    @Test
    fun anOversizedBodyStopsTheReadAndIsAFailure() {
        val reader = CloudResponseReader()
        reader.onHeaders(200, null)

        assertThat(reader.onBytes(ByteArray(64 * 1024))).isTrue()
        assertThat(reader.onBytes(ByteArray(1))).isFalse()
        assertThat(reader.finish(failed = false)).isEqualTo(CloudForecastResponse.Failure())
    }

    @Test
    fun theSessionKeepsNothingAndGivesUpAfterFiveSeconds() {
        val configuration = cloudForecastSessionConfiguration()

        assertThat(configuration.timeoutIntervalForRequest).isEqualTo(5.0)
        assertThat(configuration.timeoutIntervalForResource).isEqualTo(5.0)
        assertThat(configuration.waitsForConnectivity).isFalse()
        assertThat(configuration.HTTPCookieStorage).isNull()
        assertThat(configuration.URLCache).isNull()
        assertThat(configuration.URLCredentialStorage).isNull()
    }

    @Test
    fun theRequestNamesTheAppAndSendsNoCookies() {
        val url = checkNotNull(NSURL.URLWithString("https://example.com/"))
        val request = cloudForecastRequest(url, "SkyMap/2.5.0 (iOS)")

        assertThat(request.valueForHTTPHeaderField("User-Agent")).isEqualTo("SkyMap/2.5.0 (iOS)")
        assertThat(request.valueForHTTPHeaderField("Accept-Language")).isEqualTo("*")
        assertThat(request.HTTPShouldHandleCookies).isFalse()
        assertThat(request.cachePolicy).isEqualTo(NSURLRequestReloadIgnoringLocalCacheData)
    }

    private val session =
        NSURLSession.sessionWithConfiguration(cloudForecastSessionConfiguration())
    private val exampleUrl = checkNotNull(NSURL.URLWithString("https://example.com/"))

    // Never resumed, so nothing goes out: the delegate's callbacks are called by hand.
    private val task = session.dataTaskWithURL(exampleUrl)

    private val answers = mutableListOf<CloudForecastResponse>()
    private val delegate = UrlSessionCloudForecastSource.Delegate(answers::add)

    private fun respond(
        status: Long,
        headers: Map<Any?, Any> = emptyMap(),
    ): NSURLSessionResponseDisposition? {
        val response = NSHTTPURLResponse(exampleUrl, status, "HTTP/1.1", headers)
        var disposition: NSURLSessionResponseDisposition? = null
        delegate.URLSession(session, task, didReceiveResponse = response) { disposition = it }
        return disposition
    }

    @Test
    fun theDelegateFollowsNoRedirect() {
        val response = NSHTTPURLResponse(exampleUrl, 302, "HTTP/1.1", mapOf<Any?, Any>())
        var followed: NSURLRequest? = NSURLRequest.requestWithURL(exampleUrl)

        delegate.URLSession(
            session,
            task,
            willPerformHTTPRedirection = response,
            newRequest = NSURLRequest.requestWithURL(exampleUrl),
        ) { followed = it }

        assertThat(followed).isNull()
    }

    @Test
    fun theDelegateReadsA200AndReportsIt() {
        assertThat(respond(200)).isEqualTo(NSURLSessionResponseAllow)
        delegate.URLSession(session, task, didReceiveData = data("{}".encodeToByteArray()))
        delegate.URLSession(session, task, didCompleteWithError = null)

        assertThat(answers).isEqualTo(listOf(CloudForecastResponse.Body("{}")))
    }

    @Test
    fun theDelegateRefusesTheBodyOfAnythingElse() {
        assertThat(respond(503)).isEqualTo(NSURLSessionResponseCancel)
    }

    @Test
    fun theDelegateReadsRetryAfterFromTheResponse() {
        respond(503, mapOf("Retry-After" to "120"))
        delegate.URLSession(session, task, didCompleteWithError = null)

        assertThat(answers).isEqualTo(listOf(CloudForecastResponse.Failure(120.seconds)))
    }

    @Test
    fun theDelegateCancelsATaskWhoseBodyIsTooBig() {
        respond(200)
        delegate.URLSession(session, task, didReceiveData = data(ByteArray(64 * 1024 + 1)))

        assertThat(task.state).isNotEqualTo(NSURLSessionTaskStateSuspended)
    }

    private fun data(bytes: ByteArray): NSData =
        bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.convert()) }

    @Test
    fun aRefusedConnectionIsAFailure() {
        // Nothing listens on port 1.
        val source = UrlSessionCloudForecastSource("2.5.0") { "http://127.0.0.1:1/" }

        val response = runBlocking { source.fetch(LatLong(51.5, -0.25)) }

        assertThat(response).isEqualTo(CloudForecastResponse.Failure())
    }
}
