/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.startup

import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class MarketingVersionKeyTest {
    @Test
    fun `encodes major minor patch`() {
        assertThat(marketingVersionKey("2.6.0")).isEqualTo(20_600L)
        assertThat(marketingVersionKey("2.1.3")).isEqualTo(20_103L)
        assertThat(marketingVersionKey("10.12.7")).isEqualTo(101_207L)
    }

    @Test
    fun `a missing patch is zero`() {
        assertThat(marketingVersionKey("2.6")).isEqualTo(20_600L)
    }

    @Test
    fun `keys rise with the version`() {
        val keys =
            listOf(
                "2.1.2",
                "2.1.3",
                "2.1.99",
                "2.2.0",
                "2.5.0",
                "2.6.0",
                "2.7.0",
                "2.99.99",
                "3.0.0",
            ).map { marketingVersionKey(it)!! }

        assertThat(keys).isEqualTo(keys.sorted())
        assertThat(keys.toSet().size).isEqualTo(keys.size)
    }

    @Test
    fun `unparseable versions give null`() {
        assertThat(marketingVersionKey(null)).isNull()
        assertThat(marketingVersionKey("")).isNull()
        assertThat(marketingVersionKey("2")).isNull()
        assertThat(marketingVersionKey("two.six")).isNull()
        assertThat(marketingVersionKey("2.100.0")).isNull()
        assertThat(marketingVersionKey("1.2.3.4")).isNull()
        assertThat(marketingVersionKey("2..")).isNull()
        assertThat(marketingVersionKey("2.6.")).isNull()
        assertThat(marketingVersionKey("2.x.3")).isNull()
        assertThat(marketingVersionKey("2.0.100")).isNull()
        assertThat(marketingVersionKey("2.6.0-beta1")).isNull()
        assertThat(marketingVersionKey("2.-6.0")).isNull()
    }

    // The 2.5.0 bug: the stored value was a build number, and 2.1.3 and 2.5.0 both shipped
    // as build 2, so an upgrade looked like no change and What's New stayed hidden.
    @Test
    fun `an upgrade that reuses the build number still shows What's New`() =
        runTest {
            val state = FakeStartupState()
            val old = StartupRouter(state, marketingVersionKey("2.1.3")!!, 1L)
            old.markWarmWelcomeSeen()
            old.markWhatsNewSeen()

            val upgraded = StartupRouter(state, marketingVersionKey("2.5.0")!!, 1L)

            assertThat(upgraded.needsWhatsNew.first()).isTrue()
        }

    @Test
    fun `a new build of the same version does not re-show What's New`() =
        runTest {
            val state = FakeStartupState()
            val key = marketingVersionKey("2.6.0")!!
            StartupRouter(state, key, 1L).markWhatsNewSeen()

            assertThat(StartupRouter(state, key, 1L).needsWhatsNew.first()).isFalse()
        }

    @Test
    fun `a build-number value stored by an older app is never equal to a version key`() =
        runTest {
            val state = FakeStartupState()
            state.whatsNewSeenVersionState.value = 2L

            assertThat(
                StartupRouter(state, marketingVersionKey("2.6.0")!!, 1L).needsWhatsNew.first(),
            ).isTrue()
        }

    @Test
    fun `a build-number-era install keeps its warm welcome and sees What's New`() =
        runTest {
            val state = FakeStartupState()
            state.warmWelcomeSeenVersionState.value = 2L
            state.whatsNewSeenVersionState.value = 2L

            val router = StartupRouter(state, marketingVersionKey("2.6.0")!!, 1L)

            assertThat(router.needsWarmWelcome.first()).isFalse()
            assertThat(router.needsWhatsNew.first()).isTrue()
        }
}
