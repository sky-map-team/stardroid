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
 * Algol's primary-minimum ephemeris (tonight-sheet-redesign.md §6.5).
 *
 * Period: 2.86730431 d, the GCVS linear ephemeris for β Per as used by Jetsu, "Say hello to
 * Algol's new companion candidates" (arXiv:2005.13360). GCVS's own epoch (HJD
 * 2445641.5135) now runs about four hours early: Algol's O−C has drifted since 1983 (third body,
 * mass transfer), which is why Sky & Telescope revised its prediction formula in December 2021.
 * So the epoch is a current published minimum instead: Sky & Telescope's "This Week's Sky at a
 * Glance", Friday November 6, 2026, "centered on 10:34 p.m. EST". Good to a few minutes for some
 * years either side; re-anchor it if published minima drift more than about 20 minutes from it.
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
