/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.satellites

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.google.android.stardroid.widget.TonightWidgetReceiver
import com.google.android.stardroid.widget.WidgetScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/** What a change in the [SatelliteFetchConditions] does to the periodic fetch. */
enum class SatelliteScheduleAction {
    SCHEDULE,
    CANCEL,
    LEAVE,
}

/**
 * Only a session the user sees schedules; any other process start may only cancel (#1272).
 *
 * A background start ignores recent use: a cold start may be about to show the map, and a cancel
 * computed from the previous visit could land after `MainActivity` schedules. The worker cancels
 * once use lapses. See "Who downloads" in satellite-tracking.md.
 */
fun satelliteScheduleAction(
    conditions: SatelliteFetchConditions,
    now: Instant,
    userVisible: Boolean,
): SatelliteScheduleAction =
    when {
        userVisible && conditions.allowFetch(now) -> SatelliteScheduleAction.SCHEDULE
        userVisible || !conditions.switchedOn -> SatelliteScheduleAction.CANCEL
        else -> SatelliteScheduleAction.LEAVE
    }

/**
 * True only when the user themselves just switched the feature on during a session we were
 * already following: the data-consent or layer switch went off to on while the flag and terms
 * already held. Any other opening keeps its jitter, because the user's tap is the only trigger
 * that scatters itself. Reopening the app after lapsed use, a Remote Config flip, a staged
 * rollout and first emissions (`previous == null`) all arrive in correlated waves.
 */
fun startsImmediately(
    previous: SatelliteFetchConditions?,
    current: SatelliteFetchConditions,
): Boolean {
    if (previous == null) return false
    if (!(previous.featureEnabled && previous.termsAccepted)) return false
    if (!(current.featureEnabled && current.termsAccepted)) return false
    val consentOn = !previous.dataConsented && current.dataConsented
    val layerOn = !previous.layerEnabled && current.layerEnabled
    return consentOn || layerOn
}

/**
 * Schedules the periodic CelesTrak fetch (D92).
 *
 * Mirrors [com.google.android.stardroid.widget.WidgetScheduler] — `enqueueUniquePeriodicWork`,
 * `KEEP`, a 12-hour period — with three deliberate departures, each of which exists to keep Sky
 * Map's aggregate traffic away from CelesTrak's firewall:
 *
 *  - **A network constraint.** Nothing else in the repo sets constraints, and this job must, so it
 *    waits for connectivity rather than failing and burning a scheduled run.
 *  - **Up to five minutes of random initial delay**, except when the user has just switched the
 *    feature on ([startsImmediately]): their own timing already scatters those, and they are
 *    waiting. Installs are scattered by install time, but a staged Play rollout or a Remote Config
 *    flip reaching many devices in a coordinated window is a real herd source, and those keep the
 *    delay. Either way the delay fixes the device's phase for the 12-hour period.
 *  - **Scheduled only for people using the feature**, and only from a session they can see: see
 *    [SatelliteFetchConditions] and [satelliteScheduleAction]. Cancelled as soon as a setting
 *    turns off, and by the worker once use lapses.
 *
 * **Nothing here fetches on app open**, and nothing should. That is the most important of the
 * three herd defences: app opens are strongly diurnally correlated across a timezone, so opening
 * the app converts user behaviour directly into request volume.
 */
object SatelliteScheduler {
    private const val WORK_NAME = "satellite_element_refresh"

    /** The 12-hour period from D92: comfortably inside the 2-hour policy minimum, and matching
     * the roughly daily cadence at which element sets are actually re-issued. */
    private const val PERIOD_HOURS = 12L

    /** Upper bound on the random initial delay. */
    private const val MAX_JITTER_MINUTES = 5L

    /**
     * Ensures the periodic fetch is scheduled.
     *
     * `KEEP` means an existing schedule — including its already-drawn jitter — survives, so
     * repeated calls across app starts do not reset the clock and turn every launch into a fetch.
     *
     * Private on purpose: every automatic schedule must come through [follow], and only
     * [startsImmediately] may skip the jitter.
     */
    private fun ensureScheduled(
        context: Context,
        random: Random = Random.Default,
        immediate: Boolean = false,
    ) {
        val request =
            PeriodicWorkRequestBuilder<SatelliteRefreshWorker>(PERIOD_HOURS, TimeUnit.HOURS)
                .setConstraints(
                    Constraints
                        .Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                ).setInitialDelay(
                    if (immediate) 0L else random.nextLong(MAX_JITTER_MINUTES + 1),
                    TimeUnit.MINUTES,
                ).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    /** Stops fetching: a gate closed (see [SatelliteFetchConditions]). */
    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    /** While the map is visible. */
    suspend fun followInVisibleSession(context: Context) = follow(context, userVisible = true)

    /** On every process start, including boot and widget updates: never schedules. */
    suspend fun followInAnyProcess(context: Context) = follow(context, userVisible = false)

    private suspend fun follow(
        context: Context,
        userVisible: Boolean,
    ) {
        var previous: SatelliteFetchConditions? = null
        conditions(context).distinctUntilChanged().collect { conditions ->
            val now = Clock.System.now()
            when (satelliteScheduleAction(conditions, now, userVisible)) {
                SatelliteScheduleAction.SCHEDULE ->
                    ensureScheduled(context, immediate = startsImmediately(previous, conditions))
                SatelliteScheduleAction.CANCEL -> cancel(context)
                SatelliteScheduleAction.LEAVE -> Unit
            }
            previous = conditions
        }
    }

    /** The gates as this install stands; the worker reads fresh ones on every run. */
    fun conditions(context: Context): Flow<SatelliteFetchConditions> {
        val entryPoint = satelliteEntryPoint(context)
        val experiments = entryPoint.experimentConfig()
        val settings = entryPoint.settings()
        return satelliteFetchConditions(
            experiments = experiments,
            settings = settings,
            startupRouter = entryPoint.startupRouter(),
            startupState = entryPoint.startupState(),
            backgroundUse =
                satelliteBackgroundUseFlow(
                    settings,
                    experiments,
                    notificationsAllowed = {
                        NotificationManagerCompat.from(context).areNotificationsEnabled()
                    },
                    tonightWidgetPlaced = {
                        WidgetScheduler.hasInstances(context, TonightWidgetReceiver::class.java)
                    },
                ),
        )
    }
}
