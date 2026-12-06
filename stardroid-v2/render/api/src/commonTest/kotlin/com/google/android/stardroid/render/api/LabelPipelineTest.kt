/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.api

import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.testing.assertThat
import kotlin.math.floor
import kotlin.test.Test

/**
 * The shared label and icon pipeline — [LabelAtlas], [LabelFrame], [IconSprites],
 * [SpriteInstances] — driven by a fake rasterizer whose text is 6 px per character, 8 px of
 * ascent and 3 of descent, and which fills each cell solid.
 */
class LabelPipelineTest {
    private class FakeRasterizer : GlyphRasterizer {
        val fontSizes = mutableListOf<Float>()

        override fun measure(
            text: String,
            fontSizePx: Float,
        ): GlyphMetrics {
            fontSizes += fontSizePx
            return GlyphMetrics(widthPx = 6 * text.length, ascentPx = 8, descentPx = 3)
        }

        override fun rasterizePage(
            widthPx: Int,
            heightPx: Int,
            glyphs: List<PlacedText>,
        ): ByteArray {
            val page = ByteArray(widthPx * heightPx)
            for (g in glyphs) {
                for (y in g.cell.v until g.cell.v + g.cell.h) {
                    for (x in g.cell.u until g.cell.u + g.cell.w) page[y * widthPx + x] = -1
                }
            }
            return page
        }
    }

    private val camera = SkyCamera(Vector3.UNIT_X, Vector3.UNIT_Z, fovDeg = 60.0)
    private val viewport = Viewport(600, 800, density = 2f)
    private val projection = SkyProjection(camera, viewport)
    private val white = Rgba(1f, 1f, 1f, 1f)

    private fun label(
        text: String,
        pos: Vector3 = Vector3.UNIT_X,
        priority: Int = 1,
        hasDetail: Boolean = false,
        size: LabelSize = LabelSize.STANDARD,
        magnitude: Double? = null,
        skyLimit: Double? = null,
    ) = LabelPrimitive(
        pos,
        text,
        LabelStyle(size, white),
        priority,
        magnitudeForThresholding = magnitude,
        hasDetail = hasDetail,
        skyLimitMagnitude = skyLimit,
    )

    /** A star label: both gates carry its magnitude. */
    private fun starLabel(
        text: String,
        magnitude: Double,
    ) = label(text, magnitude = magnitude, skyLimit = magnitude)

    private fun atlas(vararg labels: LabelPrimitive) =
        LabelAtlas.build(labels.toList(), 1.0, 2f, FakeRasterizer(), maxTextureSizePx = 4096)

    /** Lays [atlas] out once with an instant fader, so the frame shows the declutter decision. */
    private fun layout(
        atlas: LabelAtlas,
        magnitudeLimit: Double? = null,
        horizonZenith: Vector3? = null,
        zoomReveals: Boolean = false,
        camera: SkyCamera = this.camera,
    ): SpriteInstances {
        val out = SpriteInstances()
        val fader = LabelFader(fadeMillis = 0)
        fader.beginFrame(0)
        LabelFrame().layout(
            atlas,
            fader,
            camera,
            SkyProjection(camera, viewport),
            viewport,
            out,
            FrameLimit(
                ZoomReveal.limit(magnitudeLimit, zoomReveals, camera.fovDeg),
                horizonZenith?.normalized(),
            ),
        )
        fader.endFrame()
        return out
    }

    private fun instance(
        out: SpriteInstances,
        i: Int,
    ) = out.data.copyOfRange(
        i * SpriteInstances.FLOATS_PER_INSTANCE,
        (i + 1) * SpriteInstances.FLOATS_PER_INSTANCE,
    )

    // ---- LabelAtlas -------------------------------------------------------------------------

    @Test
    fun atlasOfNoLabelsHasNoPages() {
        val atlas =
            LabelAtlas.build(
                emptyList(),
                1.0,
                2f,
                FakeRasterizer(),
                maxTextureSizePx = 4096,
            )
        assertThat(atlas.pages.size).isEqualTo(0)
        assertThat(atlas.glyphs.size).isEqualTo(0)
    }

    @Test
    fun atlasScalesFontsByDensityAndPreference() {
        val rasterizer = FakeRasterizer()
        LabelAtlas.build(
            listOf(label("a", size = LabelSize.TITLE), label("b", size = LabelSize.MINOR)),
            labelScaleFactor = 1.5,
            density = 2f,
            rasterizer = rasterizer,
            maxTextureSizePx = 4096,
        )
        // TITLE is 15 sp and MINOR 8 sp, as on Android.
        assertThat(rasterizer.fontSizes).containsExactly(45f, 24f).inOrder()
    }

    @Test
    fun atlasCellsCarryTheirTextWithGlyphsTopRowFirst() {
        val built = atlas(label("Sirius"), label("Vega"))
        assertThat(built.pages).hasSize(1)
        val page = built.pages[0]
        val sirius = built.glyphs[0]
        assertThat(sirius.widthPx).isEqualTo(36)
        assertThat(sirius.heightPx).isEqualTo(11)
        // The quad's lower-left takes the larger v; the cell's pixels are covered.
        assertThat(sirius.v0).isGreaterThan(sirius.v1)
        val u = (sirius.u0 * page.widthPx).toInt()
        val v = (sirius.v1 * page.heightPx).toInt()
        assertThat(page.coverage[v * page.widthPx + u].toInt()).isEqualTo(-1)
    }

    // ---- LabelFrame -------------------------------------------------------------------------

    @Test
    fun aLabelHangsItsOffsetBelowItsAnchor() {
        val out = layout(atlas(label("Sirius")))
        assertThat(out.size).isEqualTo(1)
        assertThat(out.runCount).isEqualTo(1)
        val quad = instance(out, 0)
        val anchor = projection.worldToScreen(Vector3.UNIT_X)!!
        // 4 dp at density 2 to the label's top edge, so its centre is 8 + 11/2 px below.
        val expectedY = viewport.heightPx - (anchor.yPx + 8f + 5.5f)
        assertThat(quad[0]).isEqualTo(floor(anchor.xPx) + ScreenSpace.PIXEL_SNAP)
        assertThat(quad[1]).isEqualTo(floor(expectedY) + ScreenSpace.PIXEL_SNAP)
        assertThat(quad[2]).isEqualTo(36f)
        assertThat(quad[12]).isEqualTo(SpriteInstances.MODE_GLYPH.toFloat())
        // No info card: dimmed.
        assertThat(quad[11]).isWithin(1e-6f).of(LabelFrame.NO_DETAIL_ALPHA)
    }

    @Test
    fun aLabelWithAnInfoCardIsUnderlinedAtFullStrength() {
        val out = layout(atlas(label("Sirius", hasDetail = true)))
        assertThat(out.size).isEqualTo(2)
        val glyph = instance(out, 0)
        val rule = instance(out, 1)
        assertThat(glyph[11]).isEqualTo(1f)
        assertThat(rule[12]).isEqualTo(SpriteInstances.MODE_RULE.toFloat())
        assertThat(rule[2]).isWithin(1e-6f).of(36f * LabelFrame.UNDERLINE_WIDTH_FRACTION)
        assertThat(rule[11]).isWithin(1e-6f).of(LabelFrame.UNDERLINE_ALPHA)
        // Below the glyph.
        assertThat(rule[1]).isLessThan(glyph[1])
    }

    @Test
    fun aLabelBehindTheViewerIsNotDrawn() {
        assertThat(layout(atlas(label("Behind", pos = -Vector3.UNIT_X))).size).isEqualTo(0)
    }

    @Test
    fun overlappingLabelsKeepTheHigherPriority() {
        val built = atlas(label("Minor", priority = 1), label("Major", priority = 9))
        val out = layout(built)
        assertThat(out.size).isEqualTo(1)
        // The survivor samples Major's cell.
        assertThat(instance(out, 0)[4]).isEqualTo(built.glyphs[1].u0)
    }

    // ---- the sky limit and labels ---------------------------------------------------------

    // The 60-degree test camera's FOV threshold is about 3.7, so mag 2 passes it unaided.
    private val star = starLabel("Star", 2.0)

    @Test
    fun aStarLabelWithinTheLimitIsDrawn() {
        assertThat(layout(atlas(star), magnitudeLimit = 2.5).size).isEqualTo(1)
    }

    @Test
    fun aStarLabelExactlyAtTheLimitIsStillDrawn() {
        assertThat(layout(atlas(star), magnitudeLimit = 2.0).size).isEqualTo(1)
    }

    @Test
    fun aStarLabelPastTheLimitIsDroppedEvenWhenTheFovWouldShowIt() {
        assertThat(layout(atlas(star), magnitudeLimit = 1.5).size).isEqualTo(0)
    }

    @Test
    fun aStarLabelWithNoLimitFollowsTheFovThresholdAlone() {
        assertThat(layout(atlas(star), magnitudeLimit = null).size).isEqualTo(1)
    }

    @Test
    fun aLooseLimitDoesNotRaiseTheFovThreshold() {
        val faint = starLabel("Faint", 5.0)
        assertThat(layout(atlas(faint), magnitudeLimit = 9.0).size).isEqualTo(0)
    }

    @Test
    fun aStarLabelOnTheHorizonDropsWithTheDimmedLimit() {
        // The star sits on the camera's line of sight; with UNIT_Z up that is the horizon, where
        // the 2.5 limit falls to 1.0. Looking straight up the limit is untouched.
        assertThat(layout(atlas(star), 2.5, horizonZenith = Vector3.UNIT_Z).size).isEqualTo(0)
        assertThat(layout(atlas(star), 2.5, horizonZenith = Vector3.UNIT_X).size).isEqualTo(1)
        // No limit, nothing to lower.
        assertThat(layout(atlas(star), null, horizonZenith = Vector3.UNIT_Z).size).isEqualTo(1)
    }

    @Test
    fun zoomRevealsKeepsAStarLabelOnlyWhenZoomedInWithTheSwitchOn() {
        val faint = starLabel("Faint", 5.0)
        val zoomed = SkyCamera(Vector3.UNIT_X, Vector3.UNIT_Z, fovDeg = 3.0)
        // Limit 4.0 hides a magnitude 5 star; zoomed to 3 deg it rises to 5.5.
        assertThat(layout(atlas(faint), 4.0, zoomReveals = true, camera = zoomed).size).isEqualTo(1)
        assertThat(layout(atlas(faint), 4.0, camera = zoomed).size).isEqualTo(0)
    }

    @Test
    fun aSkyLimitLabelIsDroppedAsSoonAsItsObjectPassesTheLimit() {
        // A DSO or planet label: no FOV gate, just the sky limit, like a star's.
        val planet = label("Neptune", skyLimit = 7.8)
        assertThat(layout(atlas(planet), magnitudeLimit = 8.0).size).isEqualTo(1)
        assertThat(layout(atlas(planet), magnitudeLimit = 7.8).size).isEqualTo(1)
        // Past it, even within the object's 0.5 mag icon fade, the label is gone.
        assertThat(layout(atlas(planet), magnitudeLimit = 7.6).size).isEqualTo(0)
        assertThat(layout(atlas(planet), magnitudeLimit = 4.0).size).isEqualTo(0)
        assertThat(layout(atlas(planet), magnitudeLimit = null).size).isEqualTo(1)
    }

    @Test
    fun zoomRevealsKeepsASkyLimitLabelOnlyWhenZoomedInWithTheSwitchOn() {
        val planet = label("Neptune", skyLimit = 7.8)
        val zoomed = SkyCamera(Vector3.UNIT_X, Vector3.UNIT_Z, fovDeg = 3.0)
        // Limit 6.5 drops a mag 7.8 planet's label; zoomed to 3 deg it rises to 8.0 and keeps it.
        assertThat(
            layout(atlas(planet), 6.5, zoomReveals = true, camera = zoomed).size,
        ).isEqualTo(1)
        assertThat(layout(atlas(planet), 6.5, camera = zoomed).size).isEqualTo(0)
    }

    @Test
    fun aSkyLimitLabelSkipsTheFovGateAndDimsTowardTheHorizon() {
        // Mag 8.2 is far past the ~3.7 FOV threshold, yet it shows under a loose limit.
        val faint = label("Neptune", skyLimit = 8.2)
        assertThat(layout(atlas(faint), magnitudeLimit = 9.0).size).isEqualTo(1)
        // On the horizon the 9.0 limit falls to 7.5, and 8.2 is past it.
        assertThat(layout(atlas(faint), 9.0, horizonZenith = Vector3.UNIT_Z).size).isEqualTo(0)
        assertThat(layout(atlas(faint), 9.0, horizonZenith = Vector3.UNIT_X).size).isEqualTo(1)
    }

    @Test
    fun passesMagnitudeAppliesTheSkyGateAtTheLimit() {
        fun passes(
            skyMagnitude: Double?,
            skyLimit: Double?,
        ) = LabelDeclutterer.passesMagnitude(null, 4.0, skyMagnitude, skyLimit)
        assertThat(passes(5.0, 5.0)).isTrue()
        assertThat(passes(5.2, 5.0)).isFalse()
        assertThat(passes(5.5, null)).isTrue()
        assertThat(passes(null, 5.0)).isTrue()
    }

    @Test
    fun aStarPassesOnlyWithinBothTheFovCutoffAndTheSkyLimit() {
        fun passes(
            magnitude: Double,
            fovLimit: Double,
            skyLimit: Double?,
        ) = LabelDeclutterer.passesMagnitude(magnitude, fovLimit, magnitude, skyLimit)
        assertThat(passes(3.0, 4.0, 5.0)).isTrue()
        // Past the FOV cutoff only.
        assertThat(passes(4.5, 4.0, 5.0)).isFalse()
        // Past the sky limit only.
        assertThat(passes(3.0, 4.0, 2.5)).isFalse()
        // No sky limit: the FOV cutoff alone.
        assertThat(passes(3.0, 4.0, null)).isTrue()
        assertThat(passes(4.5, 4.0, null)).isFalse()
    }

    @Test
    fun labelsWithoutASkyGateAreExemptFromTheLimit() {
        // A label with only an FOV gate has no sky gate, and one with no gates is exempt from both.
        val dso = label("M57", pos = Vector3.UNIT_X, magnitude = 1.0)
        val planet = label("Neptune", pos = Vector3(1.0, 0.3, 0.0).normalized(), magnitude = null)
        assertThat(layout(atlas(dso, planet), magnitudeLimit = -5.0).size).isEqualTo(2)
    }

    @Test
    fun aStarLabelFadesOutAsTheLimitFallsRatherThanPopping() {
        val built = atlas(star)
        val fader = LabelFader(fadeMillis = 200)
        val frame = LabelFrame()

        fun alphaAt(
            nowMillis: Long,
            limit: Double,
        ): Float {
            val out = SpriteInstances()
            fader.beginFrame(nowMillis)
            frame.layout(built, fader, camera, projection, viewport, out, FrameLimit(limit, null))
            fader.endFrame()
            return if (out.size == 0) 0f else instance(out, 0)[11]
        }
        // Fully in (the fader needs a few steps from its first, zero-length frame).
        for (t in 0L..300L step 50L) alphaAt(t, limit = 2.5)
        val before = alphaAt(350L, limit = 2.5)
        val midway = alphaAt(400L, limit = 1.5)
        assertThat(before).isWithin(1e-6f).of(LabelFrame.NO_DETAIL_ALPHA)
        assertThat(midway > 0f && midway < before).isTrue()
    }

    // ---- IconSprites ------------------------------------------------------------------------

    @Test
    fun iconsAreGroupedIntoOneRunPerImageAtTheirDpSize() {
        val galaxy = ImageRef("icon/galaxy")
        val cluster = ImageRef("icon/cluster")
        val near = Vector3(1.0, 0.05, 0.0).normalized()
        val icons =
            IconSprites.build(
                listOf(
                    PointPrimitive(near, PointAppearance.Icon(galaxy, 10.0)),
                    PointPrimitive(Vector3.UNIT_X, PointAppearance.Icon(cluster, 10.0)),
                    PointPrimitive(near, PointAppearance.Icon(galaxy, 10.0)),
                    PointPrimitive(-Vector3.UNIT_X, PointAppearance.Icon(cluster, 10.0)),
                    PointPrimitive(Vector3.UNIT_X, PointAppearance.Stellar(1.0)),
                ),
                density = 2f,
            )
        assertThat(icons.refs).containsExactly(galaxy, cluster).inOrder()
        val out = SpriteInstances()
        icons.layout(camera, projection, viewport, out, FrameLimit.NONE)
        // The behind-the-viewer cluster is culled; the stellar point is not an icon.
        assertThat(out.size).isEqualTo(3)
        assertThat(out.runCount).isEqualTo(2)
        assertThat(out.runTexture[0]).isEqualTo(0)
        assertThat(out.runSize[0]).isEqualTo(2)
        assertThat(out.runTexture[1]).isEqualTo(1)
        assertThat(instance(out, 0)[2]).isEqualTo(20f)
        assertThat(instance(out, 0)[12]).isEqualTo(SpriteInstances.MODE_ICON.toFloat())
    }

    @Test
    fun iconsWithAMagnitudeFadeWithTheLimitAndThePastItAreDropped() {
        val ref = ImageRef("icon/galaxy")
        val icons =
            IconSprites.build(
                listOf(
                    PointPrimitive(
                        Vector3.UNIT_X,
                        PointAppearance.Icon(ref, 10.0, magnitude = 4.2),
                    ),
                    PointPrimitive(
                        Vector3.UNIT_X,
                        PointAppearance.Icon(ref, 10.0, magnitude = 9.0),
                    ),
                    PointPrimitive(Vector3.UNIT_X, PointAppearance.Icon(ref, 10.0)),
                ),
                density = 1f,
            )
        val out = SpriteInstances()
        icons.layout(camera, projection, viewport, out, FrameLimit(4.0, null))
        // The magnitude-less icon is opaque, the 4.2 one is partway, the 9.0 one is gone.
        assertThat(out.size).isEqualTo(2)
        val faded = (0 until out.size).map { instance(out, it)[11] }.sorted()
        assertThat(faded[1]).isEqualTo(1f)
        assertThat(faded[0]).isEqualTo(StellarRamps.magnitudeAlpha(4.2, 4.0))
    }

    // ---- SpriteInstances and ScreenSpace ----------------------------------------------------

    @Test
    fun instancesGrowAndMultiplyAlphaIntoTheTint() {
        val out = SpriteInstances()
        out.beginRun(7)
        repeat(300) { out.add(1f, 2f, 3f, 4f, 0f, 1f, 1f, 0f, Rgba(1f, 1f, 1f, 0.5f), 0.5f, 1) }
        assertThat(out.size).isEqualTo(300)
        assertThat(out.runSize[0]).isEqualTo(300)
        assertThat(instance(out, 299)[11]).isEqualTo(0.25f)
        out.clear()
        assertThat(out.size).isEqualTo(0)
        assertThat(out.runCount).isEqualTo(0)
    }

    @Test
    fun pixelsPerDegreeFollowsTheShortSide() {
        // 90° across a 600 px short side: 300 px per unit tangent, times π/180 per degree.
        val ppd =
            ScreenSpace.pixelsPerDegree(
                SkyCamera(Vector3.UNIT_X, Vector3.UNIT_Z, 90.0),
                Viewport(600, 800, 1f),
            )
        assertThat(ppd).isWithin(1e-9).of(300.0 * kotlin.math.PI / 180.0)
    }
}
