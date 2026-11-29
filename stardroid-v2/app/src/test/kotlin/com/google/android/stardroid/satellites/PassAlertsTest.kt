/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.satellites

import com.google.common.truth.Truth.assertThat
import kotlinx.datetime.Instant
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.microseconds
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

class PassAlertsTest {
    private val passStart = Instant.parse("2026-10-15T06:25:00Z")
    private val passEnd = passStart + 6.minutes

    @Test
    fun `an alert fired at its lead time lives until the pass begins`() {
        assertThat(PassAlerts.timeoutMillis(passStart, passStart - PassAlerts.LEAD_TIME))
            .isEqualTo(PassAlerts.LEAD_TIME.inWholeMilliseconds)
    }

    @Test
    fun `an alert delayed but still before the pass is posted`() {
        assertThat(PassAlerts.timeoutMillis(passStart, passStart - 1.minutes))
            .isEqualTo(1.minutes.inWholeMilliseconds)
    }

    @Test
    fun `an alert one millisecond before the pass lives one millisecond`() {
        assertThat(PassAlerts.timeoutMillis(passStart, passStart - 1.milliseconds)).isEqualTo(1L)
    }

    @Test
    fun `an alert under a millisecond before the pass is not posted`() {
        assertThat(PassAlerts.timeoutMillis(passStart, passStart - 500.microseconds)).isNull()
    }

    @Test
    fun `an alert delivered once the pass has begun is not posted`() {
        assertThat(PassAlerts.timeoutMillis(passStart, passStart)).isNull()
        assertThat(PassAlerts.timeoutMillis(passStart, passStart + 3.hours)).isNull()
    }

    @Test
    fun `a rise alert after the nominal start lives until the pass ends`() {
        assertThat(PassAlerts.timeoutMillis(passEnd, passStart))
            .isEqualTo(6.minutes.inWholeMilliseconds)
        assertThat(PassAlerts.timeoutMillis(passEnd, passEnd - 1.milliseconds)).isEqualTo(1L)
    }

    @Test
    fun `a rise alert once the pass has ended is not posted`() {
        assertThat(PassAlerts.timeoutMillis(passEnd, passEnd)).isNull()
        assertThat(PassAlerts.timeoutMillis(passEnd, passEnd + 1.hours)).isNull()
    }
}
