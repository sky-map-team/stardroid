/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.announcements

import com.google.android.stardroid.settings.FakeSettings
import com.google.android.stardroid.settings.setEclipseAlertsEnabled
import com.google.android.stardroid.settings.setPassAlertsEnabled
import com.google.android.stardroid.settings.setShowerAlertsEnabled
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class AnnouncementPollWantedTest {
    private val settings = FakeSettings()
    private val widgetPlaced = MutableStateFlow(false)

    private suspend fun wanted() = announcementPollWanted(settings, widgetPlaced).first()

    @Test
    fun `an install with no widget or alert does not poll`() =
        runTest {
            assertThat(wanted()).isFalse()
        }

    @Test
    fun `a placed widget polls until it is removed`() =
        runTest {
            widgetPlaced.value = true
            assertThat(wanted()).isTrue()

            widgetPlaced.value = false
            assertThat(wanted()).isFalse()
        }

    @Test
    fun `shower alerts poll`() =
        runTest {
            settings.setShowerAlertsEnabled(true)
            assertThat(wanted()).isTrue()
        }

    @Test
    fun `the tonight digest polls`() =
        runTest {
            settings.setTonightDigestEnabled(true)
            assertThat(wanted()).isTrue()
        }

    @Test
    fun `eclipse alerts poll`() =
        runTest {
            settings.setEclipseAlertsEnabled(true)
            assertThat(wanted()).isTrue()
        }

    @Test
    fun `pass alerts poll`() =
        runTest {
            settings.setPassAlertsEnabled(true)
            assertThat(wanted()).isTrue()
        }

    @Test
    fun `opting out of announcements stops polling`() =
        runTest {
            widgetPlaced.value = true
            settings.setShowerAlertsEnabled(true)
            settings.setAnnouncementsEnabled(false)

            assertThat(wanted()).isFalse()
        }
}
