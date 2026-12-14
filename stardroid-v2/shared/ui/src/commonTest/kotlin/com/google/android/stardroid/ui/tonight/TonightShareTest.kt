/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.google.android.stardroid.ui.tonight

import com.google.android.stardroid.astronomy.LunarPhase
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TonightShareTest {
    private fun state(
        share: Boolean = true,
        pick: PickState? = null,
    ) = TonightState(
        date = "13 Dec",
        window = null,
        header = null,
        timeline = null,
        timelineLabels = null,
        notices = emptyList(),
        rows = emptyList(),
        pick = pick,
        comingUp = emptyList(),
        share =
            if (share) {
                TonightShareCard(
                    "Sat 13 Dec 2026",
                    TonightMoon(LunarPhase.FULL, 100, waxing = true, mirrored = false),
                    emptyList(),
                    null,
                )
            } else {
                null
            },
    )

    @Test
    fun `share is offered with share data`() {
        assertTrue(canShareTonight(state()))
    }

    @Test
    fun `share is hidden without a location or a state`() {
        assertFalse(canShareTonight(state(share = false)))
        assertFalse(canShareTonight(null))
    }

    @Test
    fun `share waits for the pick to load`() {
        assertFalse(shareReady(state(pick = PickState.Loading)))
        assertTrue(shareReady(state(pick = PickState.NoLocation)))
        assertTrue(shareReady(state(pick = null)))
    }
}
