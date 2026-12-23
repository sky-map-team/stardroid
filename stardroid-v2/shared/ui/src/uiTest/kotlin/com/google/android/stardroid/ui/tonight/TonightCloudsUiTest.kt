/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.events.CloudCredit
import com.google.android.stardroid.events.CloudHour
import com.google.android.stardroid.events.NightKind
import com.google.android.stardroid.events.NightTimeline
import com.google.android.stardroid.events.NightWindow
import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.ui.common.dismissDialog
import com.google.android.stardroid.ui.theme.SkyMapTheme
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours

// Runs on the iOS simulator and as an instrumented test on Android.
@OptIn(ExperimentalTestApi::class)
class TonightCloudsUiTest {
    private companion object {
        val WIDTH = 360.dp
        const val CREDIT = "Weather data by Open-Meteo.com"
        const val URL = "https://open-meteo.com/"
        const val SENTENCE = "Clearest from 11:00 PM to 2:00 AM"
        const val OFFER = "Cloud forecast"
        const val DIALOG = "Turn on the cloud forecast?"
    }

    private val start = Instant.parse("2026-12-22T17:00:00Z")
    private val window =
        NightWindow(
            NightKind.NORMAL,
            start,
            start + 14.hours,
            sunset = null,
            darkStart = null,
            darkEnd = null,
            astroStart = null,
            astroEnd = null,
            sunrise = null,
        )

    private fun forecast(url: String? = URL) =
        CloudsState.Forecast(
            hours = List(14) { CloudHour(TimeSpan(start + it.hours, start + (it + 1).hours), 50) },
            sentence = CloudSentence.ClearestBetween("11:00 PM", "2:00 AM"),
            credit = CloudCredit(CREDIT, url),
        )

    private fun state(clouds: CloudsState?) =
        TonightState(
            date = null,
            window = window,
            header = null,
            timeline = NightTimeline(window, emptyList(), null, 0.0, emptyList()),
            timelineLabels =
                TimelineLabels(emptyList(), null, emptyList(), null, null) { "Moon up." },
            notices = emptyList(),
            rows = emptyList(),
            pick = null,
            comingUp = emptyList(),
            clouds = clouds,
        )

    private val opened = mutableListOf<String>()
    private val answers = mutableListOf<String>()

    private fun ComposeUiTest.show(
        clouds: CloudsState?,
        fontScale: Float = 1f,
        direction: LayoutDirection = LayoutDirection.Ltr,
    ) = setContent {
        CompositionLocalProvider(
            LocalDensity provides Density(2f, fontScale),
            LocalLayoutDirection provides direction,
            LocalUriHandler provides
                object : UriHandler {
                    override fun openUri(uri: String) {
                        opened += uri
                    }
                },
        ) {
            SkyMapTheme(nightMode = false) {
                Box(Modifier.width(WIDTH)) {
                    TonightContent(
                        state = state(clouds),
                        nightMode = false,
                        onOpenObject = {},
                        onOpenComingUp = {},
                        onNoticeFind = { _, _ -> },
                        onFind = {},
                        onOpenPick = {},
                        onFindPick = {},
                        onSetLocation = {},
                        onAgreeToClouds = { answers += "on" },
                        onDeclineClouds = { answers += "off" },
                    )
                }
            }
        }
    }

    private fun checkLayout(
        fontScale: Float,
        direction: LayoutDirection,
    ) = runComposeUiTest {
        show(forecast(), fontScale, direction)
        val card = onNodeWithContentDescription("Moon up. $SENTENCE").getBoundsInRoot()
        val sentence = onNodeWithText(SENTENCE).getBoundsInRoot()
        val credit = onNodeWithText(CREDIT).getBoundsInRoot()

        assertTrue(sentence.top >= card.bottom && credit.top >= card.bottom, "under the card")
        for (text in listOf(sentence, credit)) {
            assertTrue(text.left >= 0.dp && text.right <= WIDTH, "inside the sheet")
        }
        val beside = sentence.right <= credit.left || credit.right <= sentence.left
        assertTrue(beside || sentence.bottom <= credit.top, "no overlap")
        assertTrue(credit.bottom - credit.top >= 48.dp, "tall enough to tap")
    }

    @Test
    fun ltrNormalFont() = checkLayout(1f, LayoutDirection.Ltr)

    @Test
    fun ltrLargestFont() = checkLayout(2f, LayoutDirection.Ltr)

    @Test
    fun rtlNormalFont() = checkLayout(1f, LayoutDirection.Rtl)

    @Test
    fun rtlLargestFont() = checkLayout(2f, LayoutDirection.Rtl)

    @Test
    fun creditOpensItsLink() =
        runComposeUiTest {
            show(forecast())
            onNodeWithText(CREDIT).performClick()
            assertEquals(listOf(URL), opened)
        }

    @Test
    fun creditWithoutASafeLinkIsPlainText() =
        runComposeUiTest {
            show(forecast(url = null))
            onNodeWithText(CREDIT).assertHasNoClickAction()
        }

    @Test
    fun onlyLoadingAndAForecastAddALane() {
        val heights = mutableListOf<Float>()
        for (clouds in listOf(null, CloudsState.Offer, CloudsState.Loading, forecast())) {
            runComposeUiTest {
                show(clouds)
                val description = if (clouds is CloudsState.Forecast) " $SENTENCE" else ""
                val card = onNodeWithContentDescription("Moon up.$description").getBoundsInRoot()
                heights += (card.bottom - card.top).value
                if (description.isEmpty()) {
                    onNodeWithText(CREDIT).assertDoesNotExist()
                } else {
                    // The provider's license: wherever its data is drawn.
                    onNodeWithText(CREDIT).assertExists()
                }
                val offers = if (clouds == CloudsState.Offer) 1 else 0
                onAllNodesWithText(OFFER).assertCountEquals(offers)
            }
        }
        val (none, offer, loading, loaded) = heights
        assertEquals(none, offer, "the offer is under the card, not a lane in it")
        assertTrue(none < loading, "a lane is held while loading")
        assertEquals(loading, loaded, "the card doesn't grow when the forecast arrives")
    }

    private fun cardHeight(
        clouds: CloudsState?,
        fontScale: Float,
        direction: LayoutDirection,
    ): Float {
        var height = 0f
        runComposeUiTest {
            show(clouds, fontScale, direction)
            val description = if (clouds is CloudsState.Forecast) " $SENTENCE" else ""
            val card = onNodeWithContentDescription("Moon up.$description").getBoundsInRoot()
            height = (card.bottom - card.top).value
        }
        return height
    }

    // The label is drawn on the canvas, so the row's height is what can be seen of it.
    private fun checkCloudRow(
        fontScale: Float,
        direction: LayoutDirection,
    ) {
        val none = cardHeight(null, fontScale, direction)
        val loading = cardHeight(CloudsState.Loading, fontScale, direction)
        val loaded = cardHeight(forecast(), fontScale, direction)
        // A labelSmall line is 16 sp; the cells under it are 8 dp.
        assertTrue(loading - none >= 16 * fontScale + 8, "room for the label and the cells")
        assertEquals(loading, loaded, "the lane doesn't move when the forecast arrives")
    }

    @Test
    fun cloudRowLtrNormalFont() = checkCloudRow(1f, LayoutDirection.Ltr)

    @Test
    fun cloudRowLtrLargestFont() = checkCloudRow(2f, LayoutDirection.Ltr)

    @Test
    fun cloudRowRtlNormalFont() = checkCloudRow(1f, LayoutDirection.Rtl)

    @Test
    fun cloudRowRtlLargestFont() = checkCloudRow(2f, LayoutDirection.Rtl)

    private fun checkAnswer(
        button: String,
        expected: String,
    ) = runComposeUiTest {
        show(CloudsState.Offer)
        onNodeWithText(OFFER).performClick()
        onNodeWithText(DIALOG).assertExists()
        assertEquals(emptyList(), answers)

        onNodeWithText(button).performClick()
        onNodeWithText(DIALOG).assertDoesNotExist()
        assertEquals(listOf(expected), answers)
    }

    @Test
    fun theDialogSaysWhatIsSentAndToWhomAndHowToStop() =
        runComposeUiTest {
            show(CloudsState.Offer)
            onNodeWithText(OFFER).performClick()

            val disclosures =
                listOf(
                    "The forecast needs your approximate location. It is rounded to about 28 km " +
                        "(17 miles) and sent to Sky Map's server.",
                    "The forecast comes from Open-Meteo.",
                    "You can turn it off at any time in Settings.",
                )
            disclosures.forEach { onNodeWithText(it).assertExists() }
        }

    @Test
    fun dismissingWithoutChoosingKeepsTheOffer() =
        runComposeUiTest {
            show(CloudsState.Offer)
            onNodeWithText(OFFER).performClick()
            onNodeWithText(DIALOG).assertExists()

            dismissDialog()
            onNodeWithText(DIALOG).assertDoesNotExist()
            onNodeWithText(OFFER).assertExists()
            assertEquals(emptyList(), answers)
        }

    @Test
    fun turnOnAgrees() = checkAnswer("Turn on", "on")

    @Test
    fun notNowDeclines() = checkAnswer("Not now", "off")
}
