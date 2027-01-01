/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.map

import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.testing.assertThat
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test

class ArStampTest {
    private val pointing =
        ArStampPointing(
            epochMillis = 1_795_222_920_000L,
            skyEpochMillis = 1_795_222_920_000L,
            raDeg = 88.8,
            decDeg = 7.4,
            azDeg = 123.44,
            altDeg = 45.6,
            rollDeg = 2.1,
            sensorFrame = true,
            declinationDeg = -0.9,
            magneticCorrection = true,
            correctionAzDeg = 0.0,
            correctionAltDeg = 0.0,
        )

    private val map =
        ArStampMap(
            fovDeg = 35.6,
            lensFovDeg = 35.6,
            zoomRequested = 1.0,
            widthPx = 784,
            heightPx = 1750,
            exposureIndex = 0,
            manual = null,
            scrimUser = 0.0,
            scrimApplied = 0.35,
            previewLuma = 0.12,
        )

    private val still =
        ArStillReport(
            path = "night",
            extension = "night",
            extensionReport = "camerax: night",
            lens = "camera=0 sensor=9.8x7.3 lensmm=6.9",
            zoomReported = 1.0,
            sourceWidth = 4080,
            sourceHeight = 3072,
            rotationDegrees = 90,
            width = 1440,
            height = 1920,
            captureMillis = 3_200L,
            exposureTimeSec = 0.348,
            iso = 16899,
            fNumber = 1.68,
            focalLengthMm = 6.9,
            focalLength35mm = 24,
            exifNote = null,
        )

    @Test
    fun `roll is zero upright and follows the right-hand rule about the line of sight`() {
        val los = Vector3(1.0, 0.0, 0.0)
        val zenith = Vector3(0.0, 0.0, 1.0)
        assertThat(ArStampMath.rollDeg(los, zenith, zenith)).isWithin(1e-9).of(0.0)
        val a = 30.0 * kotlin.math.PI / 180.0
        val tilted = Vector3(0.0, -sin(a), cos(a))
        assertThat(ArStampMath.rollDeg(los, tilted, zenith)).isWithin(1e-9).of(30.0)
    }

    @Test
    fun `roll is zero rather than unstable when looking at the zenith`() {
        val zenith = Vector3(0.0, 0.0, 1.0)
        val up = Vector3(1.0, 0.0, 0.0)
        assertThat(ArStampMath.rollDeg(zenith, up, zenith)).isEqualTo(0.0)
    }

    @Test
    fun `fixed formats without a JDK and keeps the sign of small negatives out of zero`() {
        assertThat(ArStampFormat.fixed(3.14159, 2)).isEqualTo("3.14")
        assertThat(ArStampFormat.fixed(-0.004, 2)).isEqualTo("0.00")
        assertThat(ArStampFormat.fixed(-12.5, 1)).isEqualTo("-12.5")
        assertThat(ArStampFormat.fixed(7.0, 0)).isEqualTo("7")
        assertThat(ArStampFormat.signed(0.0, 1)).isEqualTo("+0.0")
        assertThat(ArStampFormat.signed(-0.9, 1)).isEqualTo("-0.9")
    }

    private fun tokens(lines: List<String>) = lines.flatMap { it.split(' ') }

    @Test
    fun `stamp records the key tuning numbers`() {
        val lines =
            ArStampFormat.lines(
                before = pointing,
                after = pointing.copy(azDeg = 124.44),
                map = map,
                still = still.copy(resultExtras = "vstab=0 ois=1"),
                crop = ArStampCrop(width = 864, height = 1920),
                appVersion = "2.0",
                device = "Pixel 9 Pro API36",
            )
        val tokens = tokens(lines)
        for (expected in listOf(
            "skymap=2.0",
            "dev=Pixel_9_Pro_API36",
            "utc=2026-11-21T01:02:00Z",
            "took=3.2",
            "decl=-0.9",
            "moved=+1.00,+0.00",
            "fov=35.6",
            "zoom=1.00",
            "crop=864x1920",
            "vstab=0",
            "shutter=1/3",
            "iso=16899",
            "ev=0",
            "manual=off",
        )) {
            assertThat(tokens.contains(expected)).isTrue()
        }
    }

    @Test
    fun `every token is a key and a value and lines stay within the wrap`() {
        val lines =
            ArStampFormat.lines(
                before = pointing,
                after = pointing,
                map = map,
                still = still.copy(extensionReport = "camerax: night; platform: night, #5"),
                crop = ArStampCrop(864, 1920),
                appVersion = "2.0",
                device = "a phone",
            )
        assertThat(tokens(lines).all { it.indexOf('=') > 0 }).isTrue()
        assertThat(lines.all { it.length <= 100 }).isTrue()
    }

    @Test
    fun `malformed camera strings still give keyed tokens`() {
        val lines =
            ArStampFormat.lines(
                before = pointing,
                after = null,
                map = map,
                still =
                    still.copy(
                        lens = "unknown",
                        resultExtras = "a b\tc=d",
                        fovInputs = "junk\nx=1",
                    ),
                crop = ArStampCrop(864, 1920),
                appVersion = "2.0",
                device = "x",
            )
        assertThat(tokens(lines).all { it.indexOf('=') > 0 }).isTrue()
        assertThat(tokens(lines).contains("note=unknown")).isTrue()
    }

    @Test
    fun `missing exif says why instead of printing blanks`() {
        val lines =
            ArStampFormat.lines(
                before = pointing,
                after = null,
                map = map,
                still =
                    still.copy(
                        exposureTimeSec = null,
                        iso = null,
                        fNumber = null,
                        focalLengthMm = null,
                        focalLength35mm = null,
                        exifNote = "format 35, not JPEG",
                    ),
                crop = ArStampCrop(864, 1920),
                appVersion = "2.0",
                device = "x",
            )
        val tokens = tokens(lines)
        assertThat(tokens.contains("exifnote=format_35,_not_JPEG")).isTrue()
        assertThat(tokens.none { it.startsWith("moved=") || it.startsWith("iso=") }).isTrue()
    }

    @Test
    fun `a manual exposure and a shifted sky clock are called out`() {
        val lines =
            ArStampFormat.lines(
                before = pointing.copy(skyEpochMillis = pointing.epochMillis + 3_600_000L),
                after = null,
                map =
                    map.copy(
                        manual = ArManualExposure(iso = 3200, exposureTimeNs = 2_000_000_000L),
                    ),
                still = still,
                crop = ArStampCrop(864, 1920),
                appVersion = "2.0",
                device = "x",
            )
        val tokens = tokens(lines)
        assertThat(tokens.contains("sky=2026-11-21T02:02:00Z")).isTrue()
        assertThat(tokens.contains("manual=3200,2.0")).isTrue()
    }

    @Test
    fun `track samples are shown relative to the start and evenly spaced`() {
        val track =
            (0..8).map { i ->
                pointing.copy(
                    epochMillis = pointing.epochMillis + i * 1_000L,
                    azDeg = pointing.azDeg + i * 0.5,
                    altDeg = pointing.altDeg - i * 0.25,
                )
            }
        val lines =
            ArStampFormat.lines(
                before = pointing,
                after = track.last(),
                map = map,
                still = still,
                crop = ArStampCrop(864, 1920),
                appVersion = "2.0",
                device = "x",
                track = track,
            )
        assertThat(
            tokens(lines).contains(
                "track=0.0:+0.0/+0.0;2.0:+1.0/-0.5;4.0:+2.0/-1.0;6.0:+3.0/-1.5;8.0:+4.0/-2.0",
            ),
        ).isTrue()
    }
}
