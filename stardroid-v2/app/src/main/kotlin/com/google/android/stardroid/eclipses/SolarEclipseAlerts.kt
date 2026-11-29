/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.eclipses

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.google.android.stardroid.R
import com.google.android.stardroid.astronomy.SolarEclipseCircumstances
import com.google.android.stardroid.astronomy.nextSolarEclipse
import com.google.android.stardroid.events.SOLAR_ECLIPSE_MIN_OBSCURATION
import com.google.android.stardroid.layers.LayerParameter
import com.google.android.stardroid.layers.SolarSystemLayer
import com.google.android.stardroid.notifications.SkyNotification
import com.google.android.stardroid.notifications.SkyNotifier
import com.google.android.stardroid.notifications.notificationText
import com.google.android.stardroid.startup.Experiment
import com.google.android.stardroid.surfaces.NotificationPlanAhead
import com.google.android.stardroid.surfaces.PlannedSolarEclipseAlert
import com.google.android.stardroid.surfaces.SolarEclipseAlertKind
import com.google.android.stardroid.surfaces.SolarEclipseAlertPlanner
import com.google.android.stardroid.ui.MainActivity
import com.google.android.stardroid.widget.MoonWidget
import com.google.android.stardroid.widget.widgetEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.hours

/**
 * Solar eclipse alerts: the evening before, and 30 minutes before the eclipse is visible. The
 * same daily planner and one-time poster shape as the lunar [EclipseAlertScheduler], behind the
 * same opt-in, but each alert's key is recorded once posted, so replanning during an eclipse
 * (every cold start arms a planner run) never posts it twice.
 */
object SolarEclipseAlertScheduler {
    private const val PLAN_WORK = "solar_eclipse_alert_plan"
    private const val PLAN_ONCE_WORK = "solar_eclipse_alert_plan_once"
    private const val POST_WORK_PREFIX = "solar_eclipse_alert_post_"
    internal const val TAG = "SolarEclipseAlerts"
    internal const val KEY_KIND = "kind"
    internal const val KEY_ALERT = "alert_key"

    /** Wider than the daily cadence, so a late planner run still arms in time. */
    internal val PLAN_HORIZON = 30.hours

    fun ensureScheduled(context: Context) {
        // Up front, so the channel can be configured before the first alert arrives.
        SolarEclipseNotifier.ensureChannel(context)
        val zone = TimeZone.currentSystemDefault()
        val now = Clock.System.now()
        // 09:00, ten hours ahead of the 19:00 "tomorrow" alert it most often arms.
        var nextPlan = now.toLocalDateTime(zone).date.atTime(LocalTime(9, 0)).toInstant(zone)
        if (nextPlan <= now) nextPlan = nextPlan.plus(1, DateTimeUnit.DAY, zone)
        val workManager = WorkManager.getInstance(context)
        workManager.enqueueUniquePeriodicWork(
            PLAN_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SolarEclipseAlertPlannerWorker>(24, TimeUnit.HOURS)
                .setInitialDelay((nextPlan - now).inWholeMilliseconds, TimeUnit.MILLISECONDS)
                .build(),
        )
        workManager.enqueueUniqueWork(
            PLAN_ONCE_WORK,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<SolarEclipseAlertPlannerWorker>().build(),
        )
    }

    fun cancel(context: Context) {
        val workManager = WorkManager.getInstance(context)
        workManager.cancelUniqueWork(PLAN_WORK)
        workManager.cancelUniqueWork(PLAN_ONCE_WORK)
        SolarEclipseAlertKind.entries.forEach { workManager.cancelUniqueWork(postWork(it)) }
    }

    // One unique job per kind, and KEEP: replanning while a poster is already waiting (or
    // running, when the poster's own process start triggers a replan) leaves it alone.
    internal fun armPoster(
        context: Context,
        alert: PlannedSolarEclipseAlert,
        delayMillis: Long,
    ) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            postWork(alert.kind),
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<SolarEclipseAlertPosterWorker>()
                .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf(KEY_KIND to alert.kind.name, KEY_ALERT to alert.key))
                .build(),
        )
    }

    private fun postWork(kind: SolarEclipseAlertKind) = POST_WORK_PREFIX + kind.name.lowercase()

    internal suspend fun alertsWanted(context: Context): Boolean {
        val entryPoint = widgetEntryPoint(context)
        if (!entryPoint.experimentConfig().isEnabled(Experiment.NOTIFICATIONS)) return false
        return entryPoint
            .settings()
            .layerParameter(
                SolarSystemLayer.LAYER_ID,
                LayerParameter.ECLIPSE_ALERTS,
                LayerParameter.ECLIPSE_ALERTS_PARAMETER.defaultValue,
            ).first()
            .toBoolean()
    }

    internal suspend fun nextEclipse(context: Context): SolarEclipseCircumstances? {
        val location = widgetEntryPoint(context).settings().savedLocation.first() ?: return null
        return nextSolarEclipse(Clock.System.now(), location, SOLAR_ECLIPSE_MIN_OBSCURATION)
    }
}

/** Which alerts have been posted, by planner key; kept short, since keys name a date. */
internal object PostedSolarEclipseAlerts {
    private const val PREFS = "solar_eclipse_alerts"
    private const val POSTED = "posted"
    private const val KEEP = 8

    fun contains(
        context: Context,
        key: String,
    ): Boolean = key in posted(context)

    fun add(
        context: Context,
        key: String,
    ) {
        // Keys sort by date, so the oldest are the first to go.
        val kept = (posted(context) + key).sorted().takeLast(KEEP).toSet()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putStringSet(POSTED, kept)
        }
    }

    private fun posted(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(POSTED, null)
            ?: emptySet()
}

/** Arms a poster for each alert due within the plan horizon that hasn't been posted. */
class SolarEclipseAlertPlannerWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        if (!SolarEclipseAlertScheduler.alertsWanted(applicationContext)) return Result.success()
        val now = Clock.System.now()
        val alerts =
            SolarEclipseAlertPlanner.plan(
                now,
                SolarEclipseAlertScheduler.nextEclipse(applicationContext),
                TimeZone.currentSystemDefault(),
                SolarEclipseAlertScheduler.PLAN_HORIZON,
            )
        for (alert in alerts) {
            if (PostedSolarEclipseAlerts.contains(applicationContext, alert.key)) continue
            Log.i(SolarEclipseAlertScheduler.TAG, "Arming ${alert.key} for ${alert.fireAt}")
            SolarEclipseAlertScheduler.armPoster(
                applicationContext,
                alert,
                (alert.fireAt - now).inWholeMilliseconds,
            )
        }
        return Result.success()
    }
}

/**
 * Recomputes at fire time and posts only if the eclipse it was armed for is still the next one,
 * still visible, and this alert hasn't been posted already.
 */
class SolarEclipseAlertPosterWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        if (!SolarEclipseAlertScheduler.alertsWanted(applicationContext)) return Result.success()
        val kindName = inputData.getString(SolarEclipseAlertScheduler.KEY_KIND)
        val kind = SolarEclipseAlertKind.entries.firstOrNull { it.name == kindName }
        val armedKey = inputData.getString(SolarEclipseAlertScheduler.KEY_ALERT)
        if (kind == null || armedKey == null) return Result.success()
        val eclipse = SolarEclipseAlertScheduler.nextEclipse(applicationContext)
        val zone = TimeZone.currentSystemDefault()
        val now = Clock.System.now()
        val stillDue =
            eclipse != null &&
                now < eclipse.visibleEnd &&
                SolarEclipseAlertPlanner.keyFor(kind, eclipse, zone) == armedKey &&
                (kind != SolarEclipseAlertKind.TOMORROW || stillTheDayBefore(now, eclipse, zone))
        if (!stillDue || PostedSolarEclipseAlerts.contains(applicationContext, armedKey)) {
            Log.i(SolarEclipseAlertScheduler.TAG, "Not posting $armedKey")
            return Result.success()
        }
        if (SolarEclipseNotifier.post(applicationContext, kind, eclipse!!)) {
            PostedSolarEclipseAlerts.add(applicationContext, armedKey)
        }
        return Result.success()
    }
}

/** A delayed "tomorrow" alert that runs past midnight would be wrong, so it is dropped. */
private fun stillTheDayBefore(
    now: Instant,
    eclipse: SolarEclipseCircumstances,
    zone: TimeZone,
): Boolean =
    now.toLocalDateTime(zone).date.plus(1, DateTimeUnit.DAY) ==
        eclipse.visibleBegin.toLocalDateTime(zone).date

/** The solar eclipse notification, on its own channel. Opens the Sun's card when tapped. */
object SolarEclipseNotifier {
    const val CHANNEL_SOLAR_ECLIPSES = "solar_eclipses"

    fun ensureChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(
                CHANNEL_SOLAR_ECLIPSES,
                context.getString(R.string.channel_solar_eclipses_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.channel_solar_eclipses_description)
            },
        )
    }

    /** True once posted; false when notifications are off, so a later run can try again. */
    fun post(
        context: Context,
        kind: SolarEclipseAlertKind,
        eclipse: SolarEclipseCircumstances,
    ): Boolean {
        if (!SkyNotifier.canPost(context, CHANNEL_SOLAR_ECLIPSES)) return false
        ensureChannel(context)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        val words = notificationText(context)
        val title =
            when (kind) {
                SolarEclipseAlertKind.TOMORROW -> words.solarEclipseTomorrowTitle(eclipse)
                SolarEclipseAlertKind.SOON -> words.solarEclipseSoonTitle(eclipse)
            }
        val body = words.solarEclipseBody(eclipse)
        val contentIntent =
            Intent(context, MainActivity::class.java).apply {
                putExtra(MoonWidget.EXTRA_SHOW_OBJECT_ID, NotificationPlanAhead.SUN_OBJECT_ID)
            }
        val notification =
            NotificationCompat
                .Builder(context, CHANNEL_SOLAR_ECLIPSES)
                .setSmallIcon(R.drawable.ic_stat_skymap)
                .setColor(0xFFFFC107.toInt())
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setContentIntent(
                    PendingIntent.getActivity(
                        context,
                        SkyNotification.SOLAR_ECLIPSE.id,
                        contentIntent,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                ).build()
        return try {
            // One id for both kinds: the "soon" alert replaces yesterday's "tomorrow".
            NotificationManagerCompat
                .from(context)
                .notify(SkyNotification.SOLAR_ECLIPSE.id, notification)
            true
        } catch (e: SecurityException) {
            false
        }
    }
}
