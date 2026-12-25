/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.gles3

import com.google.android.stardroid.render.api.ChartHalo
import com.google.android.stardroid.render.api.FirstMagnitudeGlow
import com.google.android.stardroid.render.api.GroundRamp
import com.google.android.stardroid.render.api.HorizonDimming
import com.google.android.stardroid.render.api.MoonShading
import com.google.android.stardroid.render.api.SpriteInstances
import com.google.android.stardroid.render.api.StellarRamps
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Asserts the constants in the GLSL shaders equal the Kotlin originals they were transcribed from.
 *
 * The conformance tests compare the shader's *functions* against `GroundRamp`, which is the right
 * guard for the algorithm but blind to the constants: they feed the shader an explicit `rampDeg`,
 * so the file's own `GROUND_EDGE_RAMP_MIN_DEG` is never read by any test. Two hand-kept copies of
 * a number with nothing comparing them is precisely the transcription drift this branch's
 * golden-reference arrangement exists to prevent — the constants had simply escaped it.
 *
 * A JVM test rather than an instrumented one: the shader sources are on disk, so this needs no
 * device and fails in `./gradlew check` where it will actually be seen.
 */
class ShaderConstantParityTest {
    private companion object {
        const val SHADER_DIR_PROPERTY = "skymap.shaderDir"
    }

    private fun source(fileName: String): String {
        // The directory comes from the build script, which also declares it as a task input, so
        // the path this reads and the path Gradle watches are one expression. Guessing working
        // directories instead would let the two drift silently apart.
        val dir =
            System.getProperty(SHADER_DIR_PROPERTY)
                ?: error("$SHADER_DIR_PROPERTY is not set; see render/gles3/build.gradle.kts")
        return File(dir, fileName).readText()
    }

    private val common: String by lazy { source("common.glsl") }

    /**
     * The literal in `const <type> <name> = <literal>;`.
     *
     * Anchored to the start of a line (allowing indentation, since some constants are
     * function-local) so a commented-out or duplicated declaration cannot be matched in place of
     * the live one — `find` returns the first hit, and the first hit should be the real one.
     */
    private fun glslLiteral(
        type: String,
        name: String,
        source: String,
    ): String {
        val pattern = Regex("(?m)^\\s*const\\s+$type\\s+$name\\s*=\\s*([-+0-9.eE]+)\\s*;")
        val match = pattern.find(source) ?: error("No `const $type $name` in the shader source")
        return match.groupValues[1]
    }

    private fun glslConstant(
        name: String,
        source: String = common,
    ): Double = glslLiteral("float", name, source).toDouble()

    @Test
    fun `the ground ramp constants match their Kotlin originals`() {
        val expected =
            mapOf(
                "GROUND_EDGE_RAMP_DEG" to GroundRamp.EDGE_RAMP_DEG,
                "GROUND_EDGE_RAMP_MIN_DEG" to GroundRamp.EDGE_RAMP_MIN_DEG,
                "GROUND_DEPTH_SCALE_DEG" to GroundRamp.DEPTH_SCALE_DEG,
                "GROUND_NADIR_FRACTION" to GroundRamp.NADIR_FRACTION,
                "GROUND_NIGHT_SUN_ALTITUDE_DEG" to GroundRamp.NIGHT_SUN_ALTITUDE_DEG,
                "GROUND_DAY_SUN_ALTITUDE_DEG" to GroundRamp.DAY_SUN_ALTITUDE_DEG,
            )
        for ((name, kotlinValue) in expected) {
            assertThat(glslConstant(name)).isWithin(1e-12).of(kotlinValue)
        }
    }

    @Test
    fun `the magnitude fade constants match their Kotlin originals`() {
        // Function-local in the GLSL rather than file-scope, and until now checked only by the
        // conformance test — which needs a device, so it never runs in `check`. Same gap this
        // test closed for the ground constants; the anchored regex reaches both scopes.
        assertThat(glslConstant("fadeRange"))
            .isWithin(1e-12)
            .of(StellarRamps.FADE_RANGE_MAGNITUDES)
        assertThat(glslConstant("faintAlphaFloor"))
            .isWithin(1e-6)
            .of(StellarRamps.FAINT_ALPHA_FLOOR.toDouble())
    }

    @Test
    fun `the point size floor matches its Kotlin original`() {
        assertThat(glslConstant("MIN_POINT_SIZE_PX", source("point.vert")))
            .isWithin(1e-12)
            .of(StellarRamps.MIN_POINT_SIZE_PX.toDouble())
    }

    @Test
    fun `the chart halo constants match their Kotlin originals`() {
        val expected =
            mapOf(
                "CHART_HALO_WIDTH_DP" to ChartHalo.WIDTH_DP,
                "CHART_HALO_ALPHA" to ChartHalo.ALPHA,
                "CHART_HALO_MIN_MAGNITUDE" to ChartHalo.MIN_MAGNITUDE,
            )
        for ((name, kotlinValue) in expected) {
            assertThat(glslConstant(name)).isWithin(1e-6).of(kotlinValue.toDouble())
        }
    }

    @Test
    fun `the ring alpha is scaled by the halo strength uniform PointDrawer sets`() {
        val vert = source("point.vert")
        assertThat(vert).containsMatch("(?m)^uniform float uHaloStrength;")
        assertThat(vert)
            .contains("vHaloAlpha = haloPx > 0.0 ? CHART_HALO_ALPHA * alpha * uHaloStrength :")
    }

    @Test
    fun `the first magnitude glow constants match their Kotlin originals`() {
        val expected =
            mapOf(
                "FIRST_MAGNITUDE_GLOW_MAX_MAGNITUDE" to FirstMagnitudeGlow.MAX_MAGNITUDE,
                "FIRST_MAGNITUDE_GLOW_DIAMETER_RATIO" to FirstMagnitudeGlow.DIAMETER_RATIO,
                "FIRST_MAGNITUDE_GLOW_ALPHA" to FirstMagnitudeGlow.ALPHA,
            )
        for ((name, kotlinValue) in expected) {
            assertThat(glslConstant(name)).isWithin(1e-6).of(kotlinValue.toDouble())
        }
    }

    @Test
    fun `the glow is scaled by the glow strength uniform PointDrawer sets`() {
        val vert = source("point.vert")
        assertThat(vert).containsMatch("(?m)^uniform float uGlowStrength;")
        assertThat(vert)
            .contains("vGlowAlpha = firstMagnitudeGlowAlpha(aMagnitude, fade, uGlowStrength);")
    }

    @Test
    fun `the horizon dimming constants match their Kotlin originals`() {
        assertThat(glslConstant("HORIZON_DIMMING_MAX_PENALTY_MAGNITUDES"))
            .isWithin(1e-12)
            .of(HorizonDimming.MAX_PENALTY_MAGNITUDES)
        assertThat(glslConstant("HORIZON_DIMMING_ONSET_ALTITUDE_DEG"))
            .isWithin(1e-12)
            .of(HorizonDimming.ONSET_ALTITUDE_DEG)
    }

    @Test
    fun `the star fade uses the limit lowered by the horizon uniforms PointDrawer sets`() {
        val vert = source("point.vert")
        assertThat(vert).containsMatch("(?m)^uniform vec3 uZenith;")
        assertThat(vert).containsMatch("(?m)^uniform float uHorizonDimming;")
        assertThat(vert)
            .contains("limit = uMagnitudeLimit - uHorizonDimming * horizonPenalty(aPos, uZenith);")
        assertThat(vert).contains("magnitudeAlpha(aMagnitude, limit)")
    }

    @Test
    fun `the moon shading constants match their Kotlin originals`() {
        // These were private in :render:gles1's PhaseCompositor and hand-copied into
        // skyquad.frag, with nothing comparing them -- parity held by convention while the design
        // doc called the compositor a golden reference. They live in :render:api now, which is
        // the only place both backends can read, since :render:gles3 may not depend on gles1.
        val skyquad = source("skyquad.frag")
        val expected =
            mapOf(
                "DARK_FLOOR" to MoonShading.DARK_FLOOR,
                "EARTHSHINE" to MoonShading.EARTHSHINE,
                "LIMB_RING" to MoonShading.LIMB_RING,
                "LIMB_RING_WIDTH" to MoonShading.LIMB_RING_WIDTH,
                "TERMINATOR_SOFTNESS" to MoonShading.TERMINATOR_SOFTNESS,
            )
        for ((name, kotlinValue) in expected) {
            assertThat(glslConstant(name, skyquad)).isWithin(1e-12).of(kotlinValue)
        }
    }

    @Test
    fun `the sprite modes match their Kotlin originals`() {
        // Halo colour and width reach the shader as uniforms, so only the modes are transcribed.
        val sprite = source("sprite.frag")
        val expected =
            mapOf(
                "MODE_ICON" to SpriteInstances.MODE_ICON,
                "MODE_GLYPH" to SpriteInstances.MODE_GLYPH,
            )
        for ((name, kotlinValue) in expected) {
            assertWithMessage(name)
                .that(glslLiteral("int", name, sprite).toInt())
                .isEqualTo(kotlinValue)
        }
    }

    @Test
    fun `the fragment stage is guaranteed full precision, which the ramp floor relies on`() {
        // EDGE_RAMP_MIN_DEG sits just above fp32 noise. At mediump it would be below half-float
        // resolution and the floor would mean nothing, so the precision qualifier is load-bearing
        // rather than boilerplate.
        val composed = ShaderProgram.compose("// common", "void main() {}", fragment = true)
        assertThat(composed).contains("precision highp float;")
    }

    @Test
    fun `the image shader applies the CPU-side object fade to the alpha`() {
        // ObjectFade.alpha is computed in Kotlin for both backends; the shader only multiplies.
        assertThat(source("skyquad.frag")).contains("texel.a * uAlpha")
    }

    @Test
    fun `the patch shader applies SkyPatch's opacity and no night factor of its own`() {
        // SkyPatch.drawnOpacity has already halved it, so a second factor here would quarter it.
        val patch = source("skypatch.frag")
        assertThat(patch)
            .contains("applyNightMode(vec4(uTint.rgb, coverage * uTint.a * uOpacity), uNightMode)")
        assertThat(patch).doesNotContainMatch("const\\s+float")
    }
}
