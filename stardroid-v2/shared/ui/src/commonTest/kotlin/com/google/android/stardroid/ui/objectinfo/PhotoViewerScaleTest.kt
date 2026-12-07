/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.objectinfo

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PhotoViewerScaleTest {
    // The info card photos are 480×800 (3:5).
    private val photo = Size(480f, 800f)

    // A 20:9 phone, portrait and landscape.
    private val portrait = Size(1080f, 2400f)
    private val landscape = Size(2400f, 1080f)

    private fun assertNear(
        expected: Float,
        actual: Float,
    ) = assertTrue(abs(expected - actual) < 1e-3f, "expected $expected but was $actual")

    private fun assertNear(
        expected: Offset,
        actual: Offset,
    ) {
        assertNear(expected.x, actual.x)
        assertNear(expected.y, actual.y)
    }

    private fun assertNear(
        expected: Size,
        actual: Size,
    ) {
        assertNear(expected.width, actual.width)
        assertNear(expected.height, actual.height)
    }

    @Test
    fun portraitPhoneOpensFilled() {
        // Fit is width-bound (1080/480 = 2.25), cover is height-bound (2400/800 = 3).
        assertNear(0.75f, fillVisibleFraction(portrait, photo))
        assertNear(3f / 2.25f, initialPhotoScale(portrait, photo))
    }

    @Test
    fun filledPhotoCoversTheScreen() {
        val scale = initialPhotoScale(portrait, photo)
        val rect = displayedPhotoRect(portrait, photo, scale, Offset.Zero)
        assertTrue(rect.left <= 0f && rect.top <= 1e-3f)
        assertTrue(rect.right >= portrait.width && rect.bottom >= portrait.height - 1e-3f)
    }

    @Test
    fun landscapePhoneOpensAtFitBecauseFillingCropsTooMuch() {
        assertTrue(fillVisibleFraction(landscape, photo) < MIN_FILL_VISIBLE_FRACTION)
        assertEquals(MIN_PHOTO_SCALE, initialPhotoScale(landscape, photo))
    }

    @Test
    fun widePhotoOnPortraitPhoneOpensAtFit() {
        // 800×480 fills by height: only 27% of its width would show.
        assertEquals(MIN_PHOTO_SCALE, initialPhotoScale(portrait, Size(800f, 480f)))
    }

    @Test
    fun fillGuardBoundary() {
        val square = Size(1000f, 1000f)
        // Exactly 70% visible still fills; just under opens at fit.
        assertNear(1f / 0.7f, initialPhotoScale(Size(700f, 1000f), square))
        assertEquals(MIN_PHOTO_SCALE, initialPhotoScale(Size(699f, 1000f), square))
    }

    @Test
    fun matchingAspectOpensAtFit() {
        assertEquals(1f, initialPhotoScale(Size(960f, 1600f), photo))
    }

    @Test
    fun unknownSizesOpenAtFit() {
        assertEquals(1f, initialPhotoScale(portrait, null))
        assertEquals(1f, initialPhotoScale(Size.Zero, photo))
        assertEquals(1f, initialPhotoScale(portrait, Size.Zero))
    }

    @Test
    fun fittedSizeKeepsTheAspectInsideTheContainer() {
        assertEquals(Size(1080f, 1800f), fittedPhotoSize(portrait, photo))
        assertNear(Size(648f, 1080f), fittedPhotoSize(landscape, photo))
    }

    @Test
    fun noPanAtFit() {
        assertEquals(Offset.Zero, maxPhotoPan(portrait, photo, 1f))
    }

    @Test
    fun filledPhotoPansOnlyAcrossItsCroppedWidth() {
        val maxPan = maxPhotoPan(portrait, photo, initialPhotoScale(portrait, photo))
        // Displayed 1440 wide on a 1080 screen: 180 px spare on each side, none vertically.
        assertNear(180f, maxPan.x)
        assertNear(0f, maxPan.y)
    }

    @Test
    fun panAtMaxScale() {
        // Fitted 1080×1800, so 8640×14400 at 8×.
        assertNear(Offset(3780f, 6000f), maxPhotoPan(portrait, photo, MAX_PHOTO_SCALE))
    }

    @Test
    fun unknownSizesDoNotPan() {
        assertEquals(Offset.Zero, maxPhotoPan(Size.Zero, photo, 2f))
        assertEquals(Offset.Zero, maxPhotoPan(portrait, Size.Zero, 2f))
        assertTrue(displayedPhotoRect(portrait, Size.Zero, 2f, Offset.Zero).isEmpty)
    }

    @Test
    fun panIsClampedToTheBounds() {
        val maxPan = Offset(180f, 0f)
        // Compared by component: clamping to ±0 can give -0, which Offset equality tells apart.
        assertNear(Offset(180f, 0f), clampPhotoPan(Offset(500f, 40f), maxPan))
        assertNear(Offset(-180f, 0f), clampPhotoPan(Offset(-500f, -40f), maxPan))
        assertNear(Offset(90f, 0f), clampPhotoPan(Offset(90f, 0f), maxPan))
    }

    @Test
    fun displayedRectFollowsScaleAndOffset() {
        val rect = displayedPhotoRect(portrait, photo, 2f, Offset(100f, -50f))
        // 2160×3600 centred on (640, 1150).
        assertEquals(Rect(-440f, -650f, 1720f, 2950f), rect)
    }

    @Test
    fun featherGrowsWithTheBar() {
        assertEquals(0f, edgeFeatherWidth(-10f, 2000f, 100f))
        assertEquals(0f, edgeFeatherWidth(0f, 2000f, 100f))
        assertEquals(50f, edgeFeatherWidth(50f, 2000f, 100f))
    }

    @Test
    fun featherIsCappedByItsWidthAndThePhotoSize() {
        assertEquals(100f, edgeFeatherWidth(300f, 2000f, 100f))
        // 8% of a 500 px photo.
        assertNear(40f, edgeFeatherWidth(300f, 500f, 100f))
        assertEquals(0f, edgeFeatherWidth(300f, 2000f, 0f))
    }
}
