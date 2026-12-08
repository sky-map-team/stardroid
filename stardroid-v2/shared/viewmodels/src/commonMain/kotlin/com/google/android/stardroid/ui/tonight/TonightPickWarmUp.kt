/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import com.google.android.stardroid.events.NightKind
import com.google.android.stardroid.events.NightWindow
import com.google.android.stardroid.events.TonightPick
import com.google.android.stardroid.events.nightWindow
import com.google.android.stardroid.math.LatLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.datetime.Instant
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Long enough for the map's first frames and the catalog's first queries to go first. */
val TONIGHT_PICK_WARM_UP_DELAY = 5.seconds

private val LOCATION_DEBOUNCE = 1.seconds

/**
 * Works tonight's pick out in the background through [pick], the app's [TonightPickCache], so
 * the sheet's first open finds the block's history already replayed (D151m): a replay takes over
 * a second on a phone. Runs once after [startDelay], so it doesn't compete with startup, and
 * again whenever the saved location changes. Nothing without a location.
 *
 * [context] should be off the main thread, and low priority where the platform allows it.
 * [inputs] should be [pickInputs], as the sheet's are. [setUrgent] raises [context]'s thread to
 * normal priority (true) or back down (false); see [hurry].
 */
class TonightPickWarmUp(
    private val pick: suspend (NightWindow, PickInputs) -> TonightPick?,
    private val locations: Flow<LatLong?>,
    private val inputs: suspend (LatLong) -> PickInputs,
    private val now: () -> Instant,
    private val context: CoroutineContext,
    private val startDelay: Duration = TONIGHT_PICK_WARM_UP_DELAY,
    private val setUrgent: (Boolean) -> Unit = {},
) {
    private var job: Job? = null

    /** Once per process: a recreated activity or a second call does nothing. Main thread only. */
    fun start() {
        if (job != null) return
        job = CoroutineScope(SupervisorJob() + context).launch { run() }
    }

    /**
     * The sheet is waiting for the pick. The cache's lock makes it wait for a replay already
     * under way here, and at low priority that can starve behind the map's rendering: a
     * one-core emulator took over a minute. Lowered at the end of the next warm-up run.
     */
    fun hurry() = setUrgent(true)

    @OptIn(FlowPreview::class)
    internal suspend fun run() {
        delay(startDelay)
        // The replay can't be cancelled, so a quick run of changes would queue one replay each.
        // The first run therefore starts about startDelay + 1 s after start().
        locations
            .filterNotNull()
            .distinctUntilChanged()
            .debounce(LOCATION_DEBOUNCE)
            .collectLatest { warm(it) }
    }

    private suspend fun warm(where: LatLong) {
        try {
            val night = nightWindow(now(), where)
            if (night.kind != NightKind.MIDNIGHT_SUN) pick(night, inputs(where))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Only a head start: the sheet works it out itself if this fails.
        } finally {
            setUrgent(false)
        }
    }
}
