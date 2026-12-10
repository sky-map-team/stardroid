/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.announcements

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class AnnouncementSchedulerTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val workManager get() = WorkManager.getInstance(context)

    @Before
    @After
    fun clean() {
        workManager.cancelUniqueWork(AnnouncementScheduler.REFRESH_WORK).result.get()
        workManager.pruneWork().result.get()
    }

    private fun live() =
        workManager
            .getWorkInfosForUniqueWork(AnnouncementScheduler.REFRESH_WORK)
            .get()
            .filter { !it.state.isFinished }

    // Delayed, so it can't run and fetch during the test.
    private fun enqueueOldJob() {
        workManager
            .enqueueUniquePeriodicWork(
                AnnouncementScheduler.REFRESH_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<AnnouncementWorker>(12, TimeUnit.HOURS)
                    .setInitialDelay(1, TimeUnit.DAYS)
                    .build(),
            ).result
            .get()
    }

    @Test
    fun an_old_twelve_hour_job_becomes_daily() {
        enqueueOldJob()

        AnnouncementScheduler.syncSchedule(context, enabled = true)

        // syncSchedule doesn't wait for WorkManager; a later operation does.
        workManager.pruneWork().result.get()
        val job: WorkInfo = live().single()
        assertThat(job.periodicityInfo?.repeatIntervalMillis)
            .isEqualTo(TimeUnit.HOURS.toMillis(24))
    }

    @Test
    fun disabling_cancels_an_existing_job() {
        enqueueOldJob()

        AnnouncementScheduler.syncSchedule(context, enabled = false)

        workManager.pruneWork().result.get()
        assertThat(live()).isEmpty()
    }
}
