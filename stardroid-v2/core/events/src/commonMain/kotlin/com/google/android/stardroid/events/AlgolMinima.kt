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
import kotlin.math.ceil
import kotlin.time.Duration.Companion.days

/**
 * Algol's primary minima (tonight-sheet-redesign.md §6.5, §6.8). Period: GCVS, as used by Jetsu,
 * arXiv:2005.13360. Epoch: Sky & Telescope's minimum of 2026-11-06, 10:34 p.m. EST, because the
 * GCVS epoch now runs hours early. Re-anchor it if published minima drift more than about 20
 * minutes from these.
 */
internal val ALGOL_EPOCH: Instant = Instant.parse("2026-11-07T03:34:00Z")
internal const val ALGOL_PERIOD_DAYS = 2.86730431

private val ALGOL_PERIOD = ALGOL_PERIOD_DAYS.days

/** The first minimum of Algol at or after [from], if it falls no later than [to]. */
internal fun algolMinimumBetween(
    from: Instant,
    to: Instant,
): Instant? {
    val cycles = ceil((from - ALGOL_EPOCH) / ALGOL_PERIOD)
    val minimum = ALGOL_EPOCH + ALGOL_PERIOD * cycles
    return minimum.takeIf { it <= to }
}
