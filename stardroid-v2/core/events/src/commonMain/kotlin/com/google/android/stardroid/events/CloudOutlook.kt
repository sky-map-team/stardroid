/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.events

import kotlinx.datetime.Instant
import kotlin.time.Duration.Companion.hours

/** The sentence under the timeline (cloud-forecast.md §2), in the table's order. */
sealed interface CloudOutlook {
    data object ClearAllNight : CloudOutlook

    data object CloudyAllNight : CloudOutlook

    data class ClearUntil(
        val until: Instant,
    ) : CloudOutlook

    data class ClearingAfter(
        val after: Instant,
    ) : CloudOutlook

    data class ClearestBetween(
        val from: Instant,
        val until: Instant,
    ) : CloudOutlook

    data object MostlyCloudy : CloudOutlook

    data object PartlyCloudy : CloudOutlook
}

/** One cell of the cloud lane. [cover] is null where the forecast has no value. */
data class CloudHour(
    val span: TimeSpan,
    val cover: Int?,
)

/** What the sheet shows of a forecast: the lane's [hours] and the sentence. */
data class CloudNight(
    val hours: List<CloudHour>,
    val outlook: CloudOutlook?,
    /** [outlook] is then about the rest of the night, not all of it. */
    val darkHasBegun: Boolean,
)

private const val CLEAR_BELOW_PERCENT = 30
private const val CLOUDY_ABOVE_PERCENT = 70
private const val MIN_CLEAR_RUN_HOURS = 2
private val HOUR = 1.hours

/**
 * [forecast] across [window]: the forecast's hours, clipped to the window, and an outlook for the
 * dark ones, or the whole window if it has no dark span. An hour counts when its midpoint is
 * inside that span and it hasn't ended by [now], and there is no outlook once the span is over or
 * if any hour that counts has no value. Nothing at all under a midnight sun.
 */
fun cloudNight(
    forecast: CloudForecast,
    window: NightWindow,
    now: Instant,
): CloudNight {
    if (window.kind == NightKind.MIDNIGHT_SUN) return CloudNight(emptyList(), null, false)
    val darkStart = window.darkStart
    val darkEnd = window.darkEnd
    val dark =
        if (darkStart != null && darkEnd != null) {
            TimeSpan(darkStart, darkEnd)
        } else {
            TimeSpan(window.start, window.end)
        }

    // The forecast's hour containing the window's start; negative before the forecast begins.
    var index = (window.start - forecast.start).inWholeSeconds.floorDiv(HOUR.inWholeSeconds).toInt()
    val hours = mutableListOf<CloudHour>()
    val counted = mutableListOf<CloudHour>()
    while (forecast.start + HOUR * index < window.end) {
        val start = forecast.start + HOUR * index
        val cover = forecast.cover.getOrNull(index)
        val shown = TimeSpan(maxOf(start, window.start), minOf(start + HOUR, window.end))
        hours += CloudHour(shown, cover)
        val midpoint = start + HOUR / 2
        val isLeft = start + HOUR > now && now < dark.end
        if (isLeft && midpoint >= dark.start && midpoint < dark.end) {
            counted += CloudHour(TimeSpan(start, start + HOUR), cover)
        }
        index++
    }
    return CloudNight(hours, outlook(counted), darkHasBegun = now >= dark.start)
}

private fun outlook(hours: List<CloudHour>): CloudOutlook? {
    val cover = hours.map { it.cover ?: return null }
    if (cover.isEmpty()) return null
    val clear = cover.map { it < CLEAR_BELOW_PERCENT }
    val cloudy = cover.count { it > CLOUDY_ABOVE_PERCENT }
    if (clear.all { it }) return CloudOutlook.ClearAllNight
    if (cloudy == cover.size) return CloudOutlook.CloudyAllNight

    // maxByOrNull keeps the first of equals: the earliest of the longest runs.
    val longest =
        indexRuns(clear)
            .filter { it.second }
            .map { it.first }
            .maxByOrNull { it.count() }
    if (longest != null && longest.count() >= MIN_CLEAR_RUN_HOURS) {
        val from = hours[longest.first].span.start
        val until = hours[longest.last].span.end
        return when {
            longest.first == 0 -> CloudOutlook.ClearUntil(until)
            longest.last == hours.lastIndex -> CloudOutlook.ClearingAfter(from)
            else -> CloudOutlook.ClearestBetween(from, until)
        }
    }
    return if (cloudy * 2 >= cover.size) CloudOutlook.MostlyCloudy else CloudOutlook.PartlyCloudy
}
