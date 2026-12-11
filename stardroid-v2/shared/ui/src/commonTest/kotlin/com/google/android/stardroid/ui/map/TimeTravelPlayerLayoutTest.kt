/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.map

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TimeTravelPlayerLayoutTest {
    private val player = 104.dp

    @Test
    fun noPlayerInRealTime() {
        for (collapsed in listOf(false, true)) {
            for (chromeShown in listOf(false, true)) {
                assertEquals(
                    TimeTravelPlayerForm.HIDDEN,
                    timeTravelPlayerForm(travelling = false, collapsed, chromeShown),
                )
            }
        }
    }

    @Test
    fun expandedWhileTravellingWithTheChromeUp() {
        assertEquals(
            TimeTravelPlayerForm.EXPANDED,
            timeTravelPlayerForm(travelling = true, collapsed = false, chromeShown = true),
        )
    }

    @Test
    fun chipWhenCollapsedOrTheChromeIsHidden() {
        for ((collapsed, chromeShown) in listOf(true to true, true to false, false to false)) {
            assertEquals(
                TimeTravelPlayerForm.CHIP,
                timeTravelPlayerForm(travelling = true, collapsed, chromeShown),
            )
        }
    }

    @Test
    fun shutterKeepsItsPlaceWithoutThePlayer() {
        assertEquals(68.dp, shutterBottomPadding(landscape = false, chromeShown = true))
        assertEquals(16.dp, shutterBottomPadding(landscape = false, chromeShown = false))
        assertEquals(8.dp, shutterBottomPadding(landscape = true, chromeShown = true))
        assertEquals(8.dp, shutterBottomPadding(landscape = true, chromeShown = false))
    }

    @Test
    fun shutterSitsAboveTheExpandedPlayer() {
        for (landscape in listOf(false, true)) {
            val shutter = shutterBottomPadding(landscape, chromeShown = true, player)
            assertTrue(shutter > playerBottomPadding(landscape) + player)
        }
    }

    @Test
    fun snackbarStaysAboveTheShutter() {
        for (landscape in listOf(false, true)) {
            for (height in listOf(0.dp, player)) {
                val shutterTop =
                    shutterBottomPadding(landscape, chromeShown = true, height) + SHUTTER_SIZE
                val snackbar =
                    snackbarBottomPadding(
                        landscape,
                        chromeShown = true,
                        shutterShown = true,
                        height,
                    )
                assertTrue(snackbar > shutterTop)
            }
        }
    }

    @Test
    fun snackbarClearsThePlayerWithoutAShutter() {
        assertEquals(
            168.dp,
            snackbarBottomPadding(
                landscape = false,
                chromeShown = true,
                shutterShown = false,
                player,
            ),
        )
        assertEquals(
            56.dp,
            snackbarBottomPadding(landscape = false, chromeShown = true, shutterShown = false),
        )
    }

    @Test
    fun arPanelReservesThePortraitShutterBand() {
        assertEquals(136.dp, arPanelBottomReserve(landscape = false, actionColumnReserve = 0.dp))
        // 64 under the player, 104 of player, 8 gap, 56 of shutter, 12 clear.
        assertEquals(
            244.dp,
            arPanelBottomReserve(landscape = false, actionColumnReserve = 0.dp, player),
        )
    }

    @Test
    fun arPanelReservesTheTallerOfColumnAndPlayerInLandscape() {
        assertEquals(272.dp, arPanelBottomReserve(true, actionColumnReserve = 272.dp, player))
        assertEquals(120.dp, arPanelBottomReserve(true, actionColumnReserve = 60.dp, player))
        assertEquals(60.dp, arPanelBottomReserve(true, actionColumnReserve = 60.dp))
    }

    @Test
    fun landscapePlayerClearsTheActionColumn() {
        assertEquals(ACTION_COLUMN_CLEARANCE, playerSidePadding(landscape = true))
    }

    @Test
    fun onlyThePortraitPlayerPushesTheRailUp() {
        assertEquals(176.dp, railBottomReserve(landscape = false, player))
        assertEquals(0.dp, railBottomReserve(landscape = false, 0.dp))
        assertEquals(0.dp, railBottomReserve(landscape = true, player))
    }
}
