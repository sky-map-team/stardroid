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
import com.google.android.stardroid.clouds.CloudForecastSource
import com.google.android.stardroid.clouds.cloudForecastUrl
import com.google.android.stardroid.data.skyMapUserAgent
import com.google.android.stardroid.math.LatLong
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequest
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.NSURLResponse
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.NSURLSessionDataDelegateProtocol
import platform.Foundation.NSURLSessionDataTask
import platform.Foundation.NSURLSessionResponseAllow
import platform.Foundation.NSURLSessionResponseCancel
import platform.Foundation.NSURLSessionResponseDisposition
import platform.Foundation.NSURLSessionTask
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setHTTPShouldHandleCookies
import platform.Foundation.setValue
import platform.darwin.NSObject
import platform.posix.memcpy
import kotlin.coroutines.resume
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * [CloudForecastSource] over `NSURLSession`, as Android's is over `HttpURLConnection`. A delegate
 * rather than a completion handler, which would hold the whole body before its size could be
 * checked.
 */
@OptIn(ExperimentalForeignApi::class)
internal class UrlSessionCloudForecastSource(
    appVersionName: String,
    private val url: (LatLong) -> String = ::cloudForecastUrl,
) : CloudForecastSource {
    private val userAgent = skyMapUserAgent(appVersionName, "iOS")

    override suspend fun fetch(location: LatLong): CloudForecastResponse {
        val target =
            NSURL.URLWithString(url(location)) ?: return CloudForecastResponse.Failure()
        return suspendCancellableCoroutine { continuation ->
            val session =
                NSURLSession.sessionWithConfiguration(
                    cloudForecastSessionConfiguration(),
                    Delegate(continuation::resume),
                    null,
                )
            val task = session.dataTaskWithRequest(cloudForecastRequest(target, userAgent))
            continuation.invokeOnCancellation { task.cancel() }
            task.resume()
            // Lets the task finish, then releases the delegate.
            session.finishTasksAndInvalidate()
        }
    }

    /** Called on the session's own serial queue. */
    private class Delegate(
        private val onDone: (CloudForecastResponse) -> Unit,
    ) : NSObject(),
        NSURLSessionDataDelegateProtocol {
        private val reader = CloudResponseReader()

        override fun URLSession(
            session: NSURLSession,
            task: NSURLSessionTask,
            willPerformHTTPRedirection: NSHTTPURLResponse,
            newRequest: NSURLRequest,
            completionHandler: (NSURLRequest?) -> Unit,
        ) = completionHandler(null)

        override fun URLSession(
            session: NSURLSession,
            dataTask: NSURLSessionDataTask,
            didReceiveResponse: NSURLResponse,
            completionHandler: (NSURLSessionResponseDisposition) -> Unit,
        ) {
            val http = didReceiveResponse as? NSHTTPURLResponse
            val wantsBody =
                http != null &&
                    reader.onHeaders(
                        http.statusCode.toInt(),
                        http.valueForHTTPHeaderField("Retry-After"),
                    )
            completionHandler(
                if (wantsBody) NSURLSessionResponseAllow else NSURLSessionResponseCancel,
            )
        }

        override fun URLSession(
            session: NSURLSession,
            dataTask: NSURLSessionDataTask,
            didReceiveData: NSData,
        ) {
            if (!reader.onBytes(didReceiveData.toByteArray())) dataTask.cancel()
        }

        override fun URLSession(
            session: NSURLSession,
            task: NSURLSessionTask,
            didCompleteWithError: NSError?,
        ) = onDone(reader.finish(failed = didCompleteWithError != null))
    }
}

internal fun cloudForecastSessionConfiguration(): NSURLSessionConfiguration =
    NSURLSessionConfiguration.ephemeralSessionConfiguration().apply {
        // Offline is a failure now, not a request that goes out later.
        waitsForConnectivity = false
        timeoutIntervalForRequest = TIMEOUT_SECONDS
        timeoutIntervalForResource = TIMEOUT_SECONDS
        // Ephemeral keeps these in memory; none at all means nothing is ever sent back.
        setHTTPCookieStorage(null)
        setURLCache(null)
        setURLCredentialStorage(null)
    }

internal fun cloudForecastRequest(
    url: NSURL,
    userAgent: String,
): NSURLRequest =
    NSMutableURLRequest.requestWithURL(url).apply {
        setCachePolicy(NSURLRequestReloadIgnoringLocalCacheData)
        setHTTPShouldHandleCookies(false)
        setValue(userAgent, forHTTPHeaderField = "User-Agent")
        // In place of the device's languages, which the session would otherwise send.
        setValue("*", forHTTPHeaderField = "Accept-Language")
    }

/** One response as it arrives. Apart from the session, so it is tested without a socket. */
internal class CloudResponseReader {
    private var status: Int? = null
    private var retryAfter: Duration? = null
    private var body = ByteArray(0)
    private var oversized = false

    /** Whether the body is wanted: only a 200's is. */
    fun onHeaders(
        status: Int,
        retryAfter: String?,
    ): Boolean {
        this.status = status
        // Only the whole-seconds form; the proxy sends no HTTP dates.
        this.retryAfter = retryAfter?.trim()?.toLongOrNull()?.seconds
        return status == STATUS_OK
    }

    /** False once the body is too big to be a forecast, to end the request. */
    fun onBytes(bytes: ByteArray): Boolean {
        oversized = oversized || body.size + bytes.size > MAX_BODY_BYTES
        if (!oversized) body += bytes
        return !oversized
    }

    /** [failed] is whether the task ended in an error, cancellation included. */
    fun finish(failed: Boolean): CloudForecastResponse =
        when {
            status != STATUS_OK -> CloudForecastResponse.Failure(retryAfter)
            failed || oversized -> CloudForecastResponse.Failure()
            else -> CloudForecastResponse.Body(body.decodeToString())
        }
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val bytes = ByteArray(length.toInt())
    if (bytes.isNotEmpty()) {
        bytes.usePinned { memcpy(it.addressOf(0), this.bytes, length.convert()) }
    }
    return bytes
}

private const val STATUS_OK = 200
private const val TIMEOUT_SECONDS = 5.0

/** Far above the few KB of hourly values the proxy sends. */
private const val MAX_BODY_BYTES = 64 * 1024
