/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.map

import com.google.android.stardroid.math.RADIANS_TO_DEGREES
import com.google.android.stardroid.math.Vector3
import kotlinx.datetime.Instant
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

// TODO(ar-debug-stamp): temporary, for tuning the AR share still against the drawn sky. Remove
// with the "Debug stamp" switch once the still/overlay mismatch is understood.

/** Where the phone pointed and when, sampled around a share capture. */
data class ArStampPointing(
    val epochMillis: Long,
    val skyEpochMillis: Long,
    val raDeg: Double,
    val decDeg: Double,
    val azDeg: Double,
    val altDeg: Double,
    val rollDeg: Double,
    val sensorFrame: Boolean,
    val declinationDeg: Double,
    val magneticCorrection: Boolean,
    val correctionAzDeg: Double,
    val correctionAltDeg: Double,
)

/** The map side of the overlay: the FOV it drew, the lens FOV it was locked to, the settings. */
data class ArStampMap(
    val fovDeg: Double,
    val lensFovDeg: Double?,
    val zoomRequested: Double,
    val widthPx: Int,
    val heightPx: Int,
    val exposureIndex: Int,
    val manual: ArManualExposure?,
    val scrimUser: Double,
    val scrimApplied: Double,
    val previewLuma: Double,
)

/** What the camera edge knows about the still it just took; null fields were not available. */
data class ArStillReport(
    val path: String,
    val extension: String,
    val extensionReport: String,
    val lens: String,
    val zoomReported: Double?,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val rotationDegrees: Int,
    val width: Int,
    val height: Int,
    val captureMillis: Long,
    val exposureTimeSec: Double?,
    val iso: Int?,
    val fNumber: Double?,
    val focalLengthMm: Double?,
    val focalLength35mm: Int?,
    val exifNote: String?,
    val scalerCrop: String = "n/a",
    val resultExtras: String = "",
    val fovInputs: String = "",
)

/** The share's centre-crop of the still, in the still's pixels. */
data class ArStampCrop(
    val width: Int,
    val height: Int,
)

object ArStampMath {
    /**
     * The screen-up direction's tilt from the zenith, about the line of sight (right-hand rule),
     * in degrees. Zero when the phone is held upright; unstable near the zenith, where it is 0.
     */
    fun rollDeg(
        lineOfSight: Vector3,
        screenUp: Vector3,
        zenith: Vector3,
    ): Double {
        val zenithOnScreen = zenith - lineOfSight * (zenith dot lineOfSight)
        if (zenithOnScreen.length2 < 1e-9) return 0.0
        val x = zenithOnScreen dot screenUp
        val y = (zenithOnScreen cross screenUp) dot lineOfSight
        return atan2(y, x) * RADIANS_TO_DEGREES
    }
}

/**
 * The stamp as `key=value` tokens packed into lines, for a program to read back: split on
 * whitespace, then on the first `=`. Spaces inside a value become `_`.
 */
object ArStampFormat {
    private val WHITESPACE = Regex("\\s")
    private const val WRAP_COLUMNS = 100
    private const val SKY_TIME_DIFF_MS = 2_000L
    private const val TRACK_SAMPLES = 5

    fun lines(
        before: ArStampPointing,
        after: ArStampPointing?,
        map: ArStampMap,
        still: ArStillReport,
        crop: ArStampCrop,
        appVersion: String,
        device: String,
        track: List<ArStampPointing> = emptyList(),
    ): List<String> {
        val tokens =
            buildList {
                add(token("skymap", appVersion))
                add(token("dev", device))
                addAll(poseTokens(before, after, still, track))
                addAll(mapTokens(map))
                addAll(stillTokens(still, crop))
                addAll(settingTokens(map))
            }
        return pack(tokens)
    }

    private fun token(
        key: String,
        value: String,
    ): String = "$key=${value.replace(WHITESPACE, "_")}"

    /** [text] is `key=value` pairs from the camera; a piece without `=` is kept under `note`. */
    private fun split(text: String): List<String> =
        text.split(WHITESPACE)
            .filter { it.isNotEmpty() }
            .map { if ('=' in it) it else token("note", it) }

    private fun pack(tokens: List<String>): List<String> =
        buildList {
            var line = ""
            for (token in tokens) {
                line =
                    when {
                        line.isEmpty() -> token
                        line.length + 1 + token.length <= WRAP_COLUMNS -> "$line $token"
                        else -> token.also { add(line) }
                    }
            }
            if (line.isNotEmpty()) add(line)
        }

    private fun utc(epochMillis: Long): String =
        Instant.fromEpochMilliseconds(epochMillis).toString().take(19) + "Z"

    private fun poseTokens(
        before: ArStampPointing,
        after: ArStampPointing?,
        still: ArStillReport,
        track: List<ArStampPointing>,
    ): List<String> =
        buildList {
            add(token("utc", utc(before.epochMillis)))
            if (abs(before.skyEpochMillis - before.epochMillis) > SKY_TIME_DIFF_MS) {
                add(token("sky", utc(before.skyEpochMillis)))
            }
            add(token("took", fixed(still.captureMillis / 1000.0, 1)))
            add(token("decl", signed(before.declinationDeg, 1)))
            add(token("declon", if (before.magneticCorrection) "1" else "0"))
            add(token("ra", fixed(before.raDeg / 15.0, 2)))
            add(token("dec", signed(before.decDeg, 1)))
            add(token("az", fixed(before.azDeg, 1)))
            add(token("alt", signed(before.altDeg, 1)))
            add(token("roll", signed(before.rollDeg, 1)))
            add(
                token(
                    "drag",
                    "${signed(before.correctionAzDeg, 1)},${signed(before.correctionAltDeg, 1)}",
                ),
            )
            add(token("frame", if (before.sensorFrame) "sensor" else "manual"))
            if (after != null) {
                val dAz = signed(wrap180(after.azDeg - before.azDeg), 2)
                add(token("moved", "$dAz,${signed(after.altDeg - before.altDeg, 2)}"))
            }
            if (track.size >= 2) add(trackToken(before, track))
        }

    /** Up to [TRACK_SAMPLES] evenly spaced pose samples taken during the capture. */
    private fun trackToken(
        before: ArStampPointing,
        track: List<ArStampPointing>,
    ): String {
        val picks =
            (0 until TRACK_SAMPLES)
                .map { track[it * (track.size - 1) / (TRACK_SAMPLES - 1)] }
                .distinct()
        return token(
            "track",
            picks.joinToString(";") { sample ->
                val t = (sample.epochMillis - before.epochMillis) / 1000.0
                "${fixed(t, 1)}:${signed(wrap180(sample.azDeg - before.azDeg), 1)}/" +
                    signed(sample.altDeg - before.altDeg, 1)
            },
        )
    }

    private fun mapTokens(map: ArStampMap): List<String> =
        listOf(
            token("fov", fixed(map.fovDeg, 1)),
            token("lensfov", map.lensFovDeg?.let { fixed(it, 1) } ?: "none"),
            token("zoom", fixed(map.zoomRequested, 2)),
            token("pane", "${map.widthPx}x${map.heightPx}"),
        )

    private fun stillTokens(
        still: ArStillReport,
        crop: ArStampCrop,
    ): List<String> =
        buildList {
            add(token("path", still.path))
            add(token("ext", still.extension))
            add(token("src", "${still.sourceWidth}x${still.sourceHeight}"))
            add(token("rot", still.rotationDegrees.toString()))
            add(token("img", "${still.width}x${still.height}"))
            add(token("crop", "${crop.width}x${crop.height}"))
            still.zoomReported?.let { add(token("camzoom", fixed(it, 2))) }
            add(token("scaler", still.scalerCrop))
            addAll(split(still.resultExtras))
            addAll(split(still.fovInputs))
            still.exposureTimeSec?.let { add(token("shutter", shutter(it))) }
            still.iso?.let { add(token("iso", it.toString())) }
            still.fNumber?.let { add(token("f", fixed(it, 2))) }
            still.focalLengthMm?.let { add(token("mm", fixed(it, 1))) }
            still.focalLength35mm?.let { add(token("mm35", it.toString())) }
            still.exifNote?.let { add(token("exifnote", it)) }
            addAll(split(still.lens))
            add(token("extensions", still.extensionReport))
        }

    private fun settingTokens(map: ArStampMap): List<String> =
        listOf(
            token("ev", map.exposureIndex.toString()),
            token(
                "manual",
                map.manual?.let { "${it.iso},${shutter(it.exposureTimeNs / 1e9)}" } ?: "off",
            ),
            token("scrim", "${fixed(map.scrimUser, 2)},${fixed(map.scrimApplied, 2)}"),
            token("luma", fixed(map.previewLuma, 2)),
        )

    private fun shutter(seconds: Double): String =
        if (seconds > 0.0 && seconds < 1.0) {
            "1/${(1.0 / seconds).roundToInt()}"
        } else {
            fixed(seconds, 1)
        }

    private fun wrap180(deg: Double): Double {
        var d = deg % 360.0
        if (d > 180.0) d -= 360.0
        if (d < -180.0) d += 360.0
        return d
    }

    /** [value] to [decimals] places without locale or JDK formatting (shared code). */
    internal fun fixed(
        value: Double,
        decimals: Int,
    ): String {
        val factor = 10.0.pow(decimals).roundToLong()
        val scaled = (abs(value) * factor).roundToLong()
        val sign = if (value < 0 && scaled != 0L) "-" else ""
        val whole = scaled / factor
        if (decimals == 0) return "$sign$whole"
        val frac = (scaled % factor).toString().padStart(decimals, '0')
        return "$sign$whole.$frac"
    }

    internal fun signed(
        value: Double,
        decimals: Int,
    ): String {
        val text = fixed(value, decimals)
        return if (text.startsWith("-")) text else "+$text"
    }
}
