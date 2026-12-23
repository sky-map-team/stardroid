/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import com.google.android.stardroid.clouds.CachedClouds
import com.google.android.stardroid.clouds.CloudForecastRepository
import com.google.android.stardroid.events.CloudCredit
import com.google.android.stardroid.events.CloudForecast
import com.google.android.stardroid.events.CloudHour
import com.google.android.stardroid.events.CloudOutlook
import com.google.android.stardroid.events.NightWindow
import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.events.cloudNight
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.settings.CloudForecastChoice
import com.google.android.stardroid.settings.Settings
import com.google.android.stardroid.startup.Experiment
import com.google.android.stardroid.startup.ExperimentConfig
import kotlinx.coroutines.flow.first
import kotlinx.datetime.Instant

/** Where the Tonight sheet gets its cloud forecast, and records the user's answer to the offer. */
interface TonightClouds {
    /** Whether to offer the forecast: the feature is on and the user has not been asked. */
    suspend fun offered(): Boolean

    suspend fun cached(location: LatLong): CachedClouds

    suspend fun fetch(location: LatLong): CloudForecast?

    suspend fun agree()

    suspend fun decline()
}

/** [TonightClouds] over the app's one [repository]. */
class RepositoryTonightClouds(
    private val repository: CloudForecastRepository,
    private val settings: Settings,
    private val experiments: ExperimentConfig,
) : TonightClouds {
    override suspend fun offered(): Boolean =
        experiments.isEnabled(Experiment.CLOUD_FORECAST) &&
            experiments.isEnabledNow(Experiment.CLOUD_FORECAST) &&
            settings.cloudForecast.first() == CloudForecastChoice.NOT_ASKED

    override suspend fun cached(location: LatLong): CachedClouds = repository.cached(location)

    override suspend fun fetch(location: LatLong): CloudForecast? = repository.fetch(location)

    override suspend fun agree() = settings.agreeToCloudForecast()

    override suspend fun decline() = settings.declineCloudForecast()
}

/** What the sheet shows about clouds; null in [TonightState] for nothing at all. */
sealed interface CloudsState {
    /** The user has not been asked yet: a row that opens the first-use dialog. */
    data object Offer : CloudsState

    /** A request is running: an empty lane. */
    data object Loading : CloudsState

    data class Forecast(
        val hours: List<CloudHour>,
        val sentence: CloudSentence,
        val credit: CloudCredit,
    ) : CloudsState
}

/** A [CloudOutlook] with its times formatted; the sheet supplies the words. */
sealed interface CloudSentence {
    data object ClearAllNight : CloudSentence

    data object CloudyAllNight : CloudSentence

    data object ClearRestOfNight : CloudSentence

    data object CloudyRestOfNight : CloudSentence

    data class ClearUntil(
        val until: String,
    ) : CloudSentence

    data class ClearingAfter(
        val after: String,
    ) : CloudSentence

    data class ClearestBetween(
        val from: String,
        val until: String,
    ) : CloudSentence

    data object MostlyCloudy : CloudSentence

    data object PartlyCloudy : CloudSentence
}

internal fun cloudSentence(
    outlook: CloudOutlook,
    darkHasBegun: Boolean,
    formatTime: (Instant) -> String,
): CloudSentence =
    when (outlook) {
        CloudOutlook.ClearAllNight ->
            if (darkHasBegun) CloudSentence.ClearRestOfNight else CloudSentence.ClearAllNight
        CloudOutlook.CloudyAllNight ->
            if (darkHasBegun) CloudSentence.CloudyRestOfNight else CloudSentence.CloudyAllNight
        is CloudOutlook.ClearUntil -> CloudSentence.ClearUntil(formatTime(outlook.until))
        is CloudOutlook.ClearingAfter -> CloudSentence.ClearingAfter(formatTime(outlook.after))
        is CloudOutlook.ClearestBetween ->
            CloudSentence.ClearestBetween(formatTime(outlook.from), formatTime(outlook.until))
        CloudOutlook.MostlyCloudy -> CloudSentence.MostlyCloudy
        CloudOutlook.PartlyCloudy -> CloudSentence.PartlyCloudy
    }

/**
 * Null when [forecast] has nothing to say about what is left of the night at [now]: it is for
 * another day, or dark has ended. The lane's hours are then dropped too.
 */
internal fun cloudsState(
    forecast: CloudForecast,
    window: NightWindow,
    now: Instant,
    formatTime: (Instant) -> String,
): CloudsState.Forecast? {
    val night = cloudNight(forecast, window, now)
    val outlook = night.outlook ?: return null
    return CloudsState.Forecast(
        night.hours,
        cloudSentence(outlook, night.darkHasBegun, formatTime),
        forecast.credit,
    )
}

/**
 * Whether any forecast could still say something about the night in [window] at [now]. If not,
 * there is no point in asking for one. Asks [cloudNight] about a forecast with every hour known,
 * so the two can't disagree; forecasts start on a whole UTC hour.
 */
internal fun forecastCanHelp(
    window: NightWindow,
    now: Instant,
): Boolean {
    val firstHour = window.start.epochSeconds.floorDiv(SECONDS_PER_HOUR) * SECONDS_PER_HOUR
    val start = Instant.fromEpochSeconds(firstHour)
    val hours = (window.end - start).inWholeHours.toInt() + 1
    val complete = CloudForecast(start, List(hours) { 0 }, start, CloudCredit("", null))
    return cloudNight(complete, window, now).outlook != null
}

private const val SECONDS_PER_HOUR = 3600L

/** One hour of the cloud lane as drawn: its place across the card and its opacity. */
data class CloudCell(
    val left: Float,
    val right: Float,
    val alpha: Float,
)

/** The lane's cells across [widthPx] for [span]; an hour with no value has none. */
fun cloudCells(
    hours: List<CloudHour>,
    span: TimeSpan,
    widthPx: Float,
): List<CloudCell> =
    hours.mapNotNull { hour ->
        val cover = hour.cover ?: return@mapNotNull null
        CloudCell(
            timelineX(hour.span.start, span, widthPx),
            timelineX(hour.span.end, span, widthPx),
            cloudAlpha(cover),
        )
    }

// High enough that a clear hour shows in night mode, unlike a lane with no forecast yet.
private const val CLOUD_ALPHA_MIN = 0.25f
private const val CLOUD_ALPHA_RANGE = 0.55f

internal fun cloudAlpha(cover: Int): Float =
    CLOUD_ALPHA_MIN + CLOUD_ALPHA_RANGE * cover.coerceIn(0, 100) / 100f
