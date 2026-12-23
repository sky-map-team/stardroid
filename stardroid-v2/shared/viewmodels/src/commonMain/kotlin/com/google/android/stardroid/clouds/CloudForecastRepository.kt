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
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.settings.CloudForecastChoice
import com.google.android.stardroid.settings.Settings
import com.google.android.stardroid.startup.Experiment
import com.google.android.stardroid.startup.ExperimentConfig
import com.google.android.stardroid.startup.StartupRouter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * What can be drawn without waiting. While a request follows, [forecast] is null even if an older
 * copy is cached: that one is only for when the request fails.
 */
data class CachedClouds(
    val forecast: CloudForecast?,
    /** Whether [CloudForecastRepository.fetch] would make, or join, a request. */
    val requestFollows: Boolean,
)

/**
 * Tonight's cloud forecast, and every rule about when it may be requested (cloud-forecast.md §5).
 * Call it only when the Tonight sheet opens: never from a widget, worker, notification or app
 * start.
 *
 * Requests run in [scope], which must outlive the sheet, so that closing it doesn't waste a
 * request, and have a SupervisorJob, so that one failure can't end every later request.
 * [files] belongs in the platform's cache directory. Use one instance per process.
 */
class CloudForecastRepository(
    private val source: CloudForecastSource,
    files: TextFiles,
    private val experiments: ExperimentConfig,
    private val settings: Settings,
    private val startupRouter: StartupRouter,
    private val scope: CoroutineScope,
    private val onRequestFailed: () -> Unit = {},
    private val clock: Clock = Clock.System,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) {
    // Guards cache and inFlight.
    private val lock = Mutex()
    private val cache = CloudForecastCache(files)
    private val inFlight = mutableMapOf<CloudGridCell, Deferred<CloudForecast?>>()

    /** Never makes a request. */
    suspend fun cached(location: LatLong?): CachedClouds {
        val cell = permittedCell(location) ?: return NOTHING
        return lock.withLock { if (activeRequest(cell) != null) PENDING else lookUp(cell) }
    }

    /**
     * The forecast, from the cache or by a request if one is due. Null if there is none, or if
     * the request fails or takes over 5 s and no recent enough copy is cached.
     */
    suspend fun fetch(location: LatLong?): CloudForecast? {
        val cell = permittedCell(location) ?: return null
        val request =
            lock.withLock {
                activeRequest(cell) ?: run {
                    val cached = lookUp(cell)
                    if (!cached.requestFollows) return cached.forecast
                    scope.async { request(cell) }.also { inFlight[cell] = it }
                }
            }
        return request.await()
    }

    /** The cell to ask about, or null unless the flag, the user and the terms all allow it. */
    private suspend fun permittedCell(location: LatLong?): CloudGridCell? {
        // Both reads: a feature that appears only at the next launch, but stops at once.
        val permitted =
            location != null &&
                experiments.isEnabled(Experiment.CLOUD_FORECAST) &&
                settings.cloudForecast.first() == CloudForecastChoice.ON &&
                !startupRouter.needsEula.first() &&
                experiments.isEnabledNow(Experiment.CLOUD_FORECAST)
        return if (permitted) CloudGridCell.of(location) else null
    }

    private fun activeRequest(cell: CloudGridCell): Deferred<CloudForecast?>? {
        inFlight.values.removeAll { !it.isActive }
        return inFlight[cell]
    }

    private suspend fun lookUp(cell: CloudGridCell): CachedClouds {
        val state = withContext(ioContext) { cache.read() }
        val now = clock.now()
        val copy = state.copy?.takeIf { it.cellKey == cell.cacheKey }
        val sinceDownload = copy?.sinceDownload(now)
        return when {
            sinceDownload != null && sinceDownload < FRESH_FOR -> CachedClouds(copy.forecast, false)
            state.wait?.isOver(now) == false -> CachedClouds(copy.fallback(now), false)
            else -> PENDING
        }
    }

    private suspend fun request(cell: CloudGridCell): CloudForecast? {
        // Not a child, so a source that ignores cancellation can't hold up the caller.
        val call = scope.async(ioContext) { ask(cell) }
        val response = withTimeoutOrNull(REQUEST_TIMEOUT) { call.await() }
        call.cancel()

        val body = (response as? CloudForecastResponse.Body)?.text
        val forecast = body?.let(::parseCloudForecast)
        if (forecast != null) {
            updateCache { state, now ->
                // Another cell's request may have failed meanwhile, and its wait still holds.
                val wait = state.wait?.takeUnless { it.isOver(now) }
                cache.write(CloudCacheState(CloudCopy(cell.cacheKey, now, body, forecast), wait))
            }
            return forecast
        }

        val pause =
            (response as? CloudForecastResponse.Failure)?.retryAfter?.takeIf { it.isPositive() }
                ?: RETRY_AFTER
        val fallback =
            updateCache { state, now ->
                val earlier = state.wait?.takeUnless { it.isOver(now) }
                val wait = CloudWait(now, now + pause)
                val longer = listOfNotNull(earlier, wait).maxBy(CloudWait::retryAt)
                cache.write(state.copy(wait = longer))
                state.copy?.takeIf { it.cellKey == cell.cacheKey }.fallback(now)
            }
        // Only a report: if it throws, the caller still gets its answer.
        runCatching(onRequestFailed)
        return fallback
    }

    private suspend fun ask(cell: CloudGridCell): CloudForecastResponse =
        try {
            source.fetch(LatLong(cell.lat.toDouble(), cell.lon.toDouble()))
        } catch (e: Exception) {
            // Rethrows if cancelled; a CancellationException from inside the source is a failure.
            currentCoroutineContext().ensureActive()
            CloudForecastResponse.Failure()
        }

    // The time is read under the lock: an update with an earlier time than a saved wait would
    // take the clock to have been set back, and drop the wait.
    private suspend fun <T> updateCache(update: (CloudCacheState, Instant) -> T): T =
        lock.withLock {
            withContext(ioContext) { update(cache.read(), clock.now()) }
        }

    private fun CloudCopy?.fallback(now: Instant): CloudForecast? {
        val age = this?.age(now) ?: return null
        return forecast.takeIf { age < FALLBACK_FOR }
    }

    private companion object {
        val NOTHING = CachedClouds(forecast = null, requestFollows = false)
        val PENDING = CachedClouds(forecast = null, requestFollows = true)

        val FRESH_FOR: Duration = 3.hours
        val FALLBACK_FOR: Duration = 12.hours
        val RETRY_AFTER: Duration = 15.minutes
        val REQUEST_TIMEOUT: Duration = 5.seconds
    }
}
