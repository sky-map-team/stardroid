/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.metal

import com.google.android.stardroid.render.api.ChartHalo
import com.google.android.stardroid.render.api.FirstMagnitudeGlow
import com.google.android.stardroid.render.api.GroundRamp
import com.google.android.stardroid.render.api.HorizonDimming
import com.google.android.stardroid.render.api.MoonShading
import com.google.android.stardroid.render.api.SkyPatchMesh
import com.google.android.stardroid.render.api.SpriteInstances
import com.google.android.stardroid.render.api.StellarRamps
import com.google.android.stardroid.testing.assertThat
import com.google.android.stardroid.testing.assertWithMessage
import kotlin.test.Test

/**
 * The Metal shaders' tuning constants and sprite modes match their Kotlin originals in
 * `:render:api`, the golden references — the counterpart of `:render:gles3`'s
 * ShaderConstantParityTest. Transcription drift, not a wrong algorithm, is the realistic failure,
 * and a constant changed on one side only would stay invisible until someone looked at a sunset.
 * Reads the exact source the renderer compiles (MetalShaderSource), so it cannot check a stale
 * copy.
 */
class MetalShaderConstantParityTest {
    /**
     * The literal in `constant <type> <name> = <literal>;` or its function-local `const` form,
     * anchored to a line start so a commented-out declaration cannot match in place of the live
     * one.
     */
    private fun metalLiteral(
        type: String,
        name: String,
    ): String {
        val pattern =
            Regex("(?m)^\\s*(?:constant|const)\\s+$type\\s+$name\\s*=\\s*([-+0-9.eE]+)\\s*;")
        val match =
            pattern.find(MetalShaderSource.SOURCE) ?: error("No `$type $name` in the Metal source")
        return match.groupValues[1]
    }

    private fun metalConstant(name: String): Double = metalLiteral("float", name).toDouble()

    private fun metalIntConstant(name: String): Int = metalLiteral("int", name).toInt()

    @Test
    fun theGroundRampConstantsMatchTheirKotlinOriginals() {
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
            assertThat(metalConstant(name)).isWithin(1e-12).of(kotlinValue)
        }
    }

    @Test
    fun theMagnitudeFadeConstantsMatchTheirKotlinOriginals() {
        assertThat(metalConstant("fadeRange"))
            .isWithin(1e-12)
            .of(StellarRamps.FADE_RANGE_MAGNITUDES)
        assertThat(metalConstant("faintAlphaFloor"))
            .isWithin(1e-6)
            .of(StellarRamps.FAINT_ALPHA_FLOOR.toDouble())
    }

    @Test
    fun thePointSizeFloorMatchesItsKotlinOriginal() {
        assertThat(metalConstant("MIN_POINT_SIZE_PX"))
            .isWithin(1e-12)
            .of(StellarRamps.MIN_POINT_SIZE_PX.toDouble())
    }

    @Test
    fun theChartHaloConstantsMatchTheirKotlinOriginals() {
        val expected =
            mapOf(
                "CHART_HALO_WIDTH_DP" to ChartHalo.WIDTH_DP,
                "CHART_HALO_ALPHA" to ChartHalo.ALPHA,
                "CHART_HALO_MIN_MAGNITUDE" to ChartHalo.MIN_MAGNITUDE,
            )
        for ((name, kotlinValue) in expected) {
            assertThat(metalConstant(name)).isWithin(1e-6).of(kotlinValue.toDouble())
        }
    }

    @Test
    fun theRingAlphaIsScaledByTheSlotTheRendererWritesTheHaloStrengthTo() {
        // FrameUniforms is a float4x4, then the viewport float4, then params.
        val paramsStart = 16 + 4
        assertThat(MAGNITUDE_LIMIT_SLOT).isEqualTo(paramsStart)
        assertThat(HALO_STRENGTH_SLOT - paramsStart in 1..3).isTrue()
        val component = "xyzw"[HALO_STRENGTH_SLOT - paramsStart]
        val haloAlpha =
            "out.haloAlpha = haloPx > 0.0 ? CHART_HALO_ALPHA * alpha * u.params.$component :"
        assertThat(MetalShaderSource.SOURCE).contains(haloAlpha)
    }

    @Test
    fun theFirstMagnitudeGlowConstantsMatchTheirKotlinOriginals() {
        val expected =
            mapOf(
                "FIRST_MAGNITUDE_GLOW_MAX_MAGNITUDE" to FirstMagnitudeGlow.MAX_MAGNITUDE,
                "FIRST_MAGNITUDE_GLOW_DIAMETER_RATIO" to FirstMagnitudeGlow.DIAMETER_RATIO,
                "FIRST_MAGNITUDE_GLOW_ALPHA" to FirstMagnitudeGlow.ALPHA,
            )
        for ((name, kotlinValue) in expected) {
            assertThat(metalConstant(name)).isWithin(1e-6).of(kotlinValue.toDouble())
        }
    }

    @Test
    fun theGlowIsScaledByTheSlotTheRendererWritesTheGlowStrengthTo() {
        val paramsStart = 16 + 4
        assertThat(GLOW_STRENGTH_SLOT - paramsStart in 1..3).isTrue()
        assertThat(GLOW_STRENGTH_SLOT).isNotEqualTo(HALO_STRENGTH_SLOT)
        val component = "xyzw"[GLOW_STRENGTH_SLOT - paramsStart]
        val glowAlpha =
            "out.glowAlpha = firstMagnitudeGlowAlpha(p.magnitude, fade, u.params.$component);"
        assertThat(MetalShaderSource.SOURCE).contains(glowAlpha)
    }

    @Test
    fun theHorizonDimmingConstantsMatchTheirKotlinOriginals() {
        assertThat(metalConstant("HORIZON_DIMMING_MAX_PENALTY_MAGNITUDES"))
            .isWithin(1e-12)
            .of(HorizonDimming.MAX_PENALTY_MAGNITUDES)
        assertThat(metalConstant("HORIZON_DIMMING_ONSET_ALTITUDE_DEG"))
            .isWithin(1e-12)
            .of(HorizonDimming.ONSET_ALTITUDE_DEG)
    }

    @Test
    fun theStarFadeReadsTheHorizonFromTheSlotTheRendererWritesItTo() {
        // FrameUniforms is a float4x4, the viewport float4, params, then horizon.
        assertThat(HORIZON_SLOT).isEqualTo(16 + 4 + 4)
        assertThat(MetalShaderSource.SOURCE)
            .contains("limit = u.params.x - u.horizon.w * horizonPenalty(pos, u.horizon.xyz);")
        assertThat(MetalShaderSource.SOURCE).contains("magnitudeAlpha(p.magnitude, limit)")
    }

    @Test
    fun theImageFadeIsReadFromTheSlotTheRendererWritesItTo() {
        val struct =
            MetalShaderSource.SOURCE
                .substringAfter("struct ImageUniforms {")
                .substringBefore("};")
        val fields = Regex("""float4 (\w+);""").findAll(struct).map { it.groupValues[1] }.toList()
        assertThat(fields.indexOf("fade") * 4).isEqualTo(IMAGE_FADE_SLOT)
        assertThat(MetalShaderSource.SOURCE).contains("texel.a * img.fade.x")
    }

    @Test
    fun theMoonShadingConstantsMatchTheirKotlinOriginals() {
        val expected =
            mapOf(
                "DARK_FLOOR" to MoonShading.DARK_FLOOR,
                "EARTHSHINE" to MoonShading.EARTHSHINE,
                "LIMB_RING" to MoonShading.LIMB_RING,
                "LIMB_RING_WIDTH" to MoonShading.LIMB_RING_WIDTH,
                "TERMINATOR_SOFTNESS" to MoonShading.TERMINATOR_SOFTNESS,
            )
        for ((name, kotlinValue) in expected) {
            assertThat(metalConstant(name)).isWithin(1e-12).of(kotlinValue)
        }
    }

    @Test
    fun theSkyPatchVertexMatchesTheMeshLayout() {
        // SkyPatch's rules run on the CPU, so the vertex layout is all the shader transcribes.
        val struct =
            MetalShaderSource.SOURCE
                .substringAfter("struct SkyPatchVertex {")
                .substringBefore("};")
        val fields =
            Regex("""packed_float(\d) (\w+);""")
                .findAll(struct)
                .map { it.groupValues[2] to it.groupValues[1].toInt() }
                .toList()
        assertThat(fields).isEqualTo(listOf("position" to 3, "uv" to 2))
        assertThat(fields.sumOf { it.second }).isEqualTo(SkyPatchMesh.FLOATS_PER_VERTEX)
    }

    @Test
    fun theSpriteModesMatchTheirKotlinOriginals() {
        // Halo colour and width reach the shader as uniforms, so only the modes are transcribed.
        val expected =
            mapOf(
                "MODE_ICON" to SpriteInstances.MODE_ICON,
                "MODE_GLYPH" to SpriteInstances.MODE_GLYPH,
            )
        for ((name, kotlinValue) in expected) {
            assertWithMessage(name).that(metalIntConstant(name)).isEqualTo(kotlinValue)
        }
    }
}
