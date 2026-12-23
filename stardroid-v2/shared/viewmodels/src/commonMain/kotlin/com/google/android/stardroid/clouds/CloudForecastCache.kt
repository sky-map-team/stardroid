/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.clouds

import com.google.android.stardroid.data.satellites.TextFiles
import com.google.android.stardroid.events.CloudForecast
import com.google.android.stardroid.events.CloudGridCell
import com.google.android.stardroid.events.parseCloudForecast
import kotlinx.datetime.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/** The last forecast downloaded, for the grid cell [cellKey]. */
internal data class CloudCopy(
    val cellKey: String,
    val downloadedAt: Instant,
    val body: String,
    val forecast: CloudForecast,
) {
    /** Null if downloaded in the future: the clock has changed, so the age is unknown. */
    fun sinceDownload(now: Instant): Duration? = (now - downloadedAt).takeUnless { it.isNegative() }

    /**
     * Age by the proxy's `fetched`, but at least the time since the download, in case this
     * device's clock is behind the proxy's.
     */
    fun age(now: Instant): Duration? = sinceDownload(now)?.let { maxOf(it, now - forecast.fetched) }
}

/** No requests, for any cell, from [failedAt] until [retryAt]. */
@ConsistentCopyVisibility
internal data class CloudWait private constructor(
    val failedAt: Instant,
    val retryAt: Instant,
) {
    // Before failedAt the clock has been set back, and the wait could last indefinitely.
    fun isOver(now: Instant): Boolean = now < failedAt || now >= retryAt

    companion object {
        private val LONGEST: Duration = 24.hours

        /** At most a day long, so that one bad value can't turn the forecast off for weeks. */
        operator fun invoke(
            failedAt: Instant,
            retryAt: Instant,
        ) = CloudWait(failedAt, minOf(retryAt, failedAt + LONGEST))
    }
}

internal data class CloudCacheState(
    val copy: CloudCopy? = null,
    val wait: CloudWait? = null,
)

internal val CloudGridCell.cacheKey: String get() = "$lat,$lon"

/** One text file: `key=value` lines, a blank line, then the response body as received. */
internal class CloudForecastCache(
    private val files: TextFiles,
) {
    // What the file doesn't hold because a write failed, so that a full disk doesn't mean a
    // request on every open.
    private var unsaved: CloudCacheState? = null

    /** Anything missing or unreadable reads as absent. */
    fun read(): CloudCacheState =
        unsaved
            ?: runCatching { files.read(FILE) }.getOrNull()?.let(::decode)
            ?: CloudCacheState()

    /** Never throws; if the write fails, [state] is kept for this process only. */
    fun write(state: CloudCacheState) {
        val written = runCatching { files.replace(FILE, encode(state)) }
        unsaved = if (written.isSuccess) null else state
    }

    private fun encode(state: CloudCacheState): String =
        buildString {
            state.wait?.let {
                append("$KEY_FAILED=${it.failedAt}\n")
                append("$KEY_RETRY=${it.retryAt}\n")
            }
            state.copy?.let {
                append("$KEY_CELL=${it.cellKey}\n")
                append("$KEY_DOWNLOADED=${it.downloadedAt}\n")
            }
            append("\n")
            state.copy?.let { append(it.body) }
        }

    private fun decode(text: String): CloudCacheState {
        val fields =
            text.substringBefore("\n\n").lines().associate {
                it.substringBefore('=') to it.substringAfter('=')
            }
        val body = text.substringAfter("\n\n", missingDelimiterValue = "")
        val cellKey = fields[KEY_CELL]
        val downloadedAt = fields[KEY_DOWNLOADED].toInstantOrNull()
        val forecast = parseCloudForecast(body)
        val failedAt = fields[KEY_FAILED].toInstantOrNull()
        val retryAt = fields[KEY_RETRY].toInstantOrNull()
        return CloudCacheState(
            copy =
                if (cellKey != null && downloadedAt != null && forecast != null) {
                    CloudCopy(cellKey, downloadedAt, body, forecast)
                } else {
                    null
                },
            wait =
                if (failedAt != null && retryAt != null) CloudWait(failedAt, retryAt) else null,
        )
    }

    private fun String?.toInstantOrNull(): Instant? =
        this?.let { runCatching { Instant.parse(it) }.getOrNull() }

    private companion object {
        const val FILE = "cloud-forecast.txt"

        const val KEY_CELL = "cell"
        const val KEY_DOWNLOADED = "downloadedAt"
        const val KEY_FAILED = "failedAt"
        const val KEY_RETRY = "retryAt"
    }
}
