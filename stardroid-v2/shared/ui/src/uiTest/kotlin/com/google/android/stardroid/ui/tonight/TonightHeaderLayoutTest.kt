/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.google.android.stardroid.ui.tonight

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.google.android.stardroid.astronomy.LunarPhase
import com.google.android.stardroid.ui.theme.SkyMapTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Runs on the iOS simulator and as an instrumented test on Android.
@OptIn(ExperimentalTestApi::class)
class TonightHeaderLayoutTest {
    private companion object {
        const val DATE = "Wednesday 30 September"
    }

    private val state =
        TonightState(
            date = DATE,
            window = null,
            header = null,
            timeline = null,
            timelineLabels = null,
            notices = emptyList(),
            rows = emptyList(),
            pick = null,
            comingUp = emptyList(),
            share =
                TonightShareCard(
                    "Wed 30 Sep 2026",
                    TonightMoon(LunarPhase.FULL, 100, waxing = true, mirrored = false),
                    emptyList(),
                    null,
                ),
        )

    private fun check(
        fontScale: Float,
        direction: LayoutDirection,
    ) = runComposeUiTest {
        setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(2f, fontScale),
                LocalLayoutDirection provides direction,
            ) {
                SkyMapTheme(nightMode = false) {
                    TonightContent(
                        state = state,
                        nightMode = false,
                        onOpenObject = {},
                        onOpenComingUp = {},
                        onNoticeFind = { _, _ -> },
                        onFind = {},
                        onOpenPick = {},
                        onFindPick = {},
                        onSetLocation = {},
                        onAgreeToClouds = {},
                        onDeclineClouds = {},
                        shareButton = TonightShareButtonState(busy = false) {},
                    )
                }
            }
        }
        val title = onNodeWithText("Tonight").getBoundsInRoot()
        val date = onNodeWithText(DATE).getBoundsInRoot()
        val button = onNodeWithContentDescription("Share tonight's sky").getBoundsInRoot()

        assertEquals(48.dp, button.width)
        assertEquals(48.dp, button.height)
        // The date sits under the title, and neither reaches the button.
        assertTrue(date.top >= title.bottom - 1.dp, "date below title")
        if (direction == LayoutDirection.Ltr) {
            assertTrue(title.right <= button.left && date.right <= button.left, "no overlap (LTR)")
        } else {
            assertTrue(title.left >= button.right && date.left >= button.right, "no overlap (RTL)")
        }
        // Centred on the title block.
        val blockMid = (title.top + date.bottom) / 2
        val buttonMid = (button.top + button.bottom) / 2
        assertTrue((blockMid - buttonMid).value in -1f..1f, "centred on the title block")
    }

    @Test
    fun ltrNormalFont() = check(1f, LayoutDirection.Ltr)

    @Test
    fun ltrLargestFont() = check(2f, LayoutDirection.Ltr)

    @Test
    fun rtlNormalFont() = check(1f, LayoutDirection.Rtl)

    @Test
    fun rtlLargestFont() = check(2f, LayoutDirection.Rtl)
}
