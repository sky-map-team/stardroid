/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.gles3

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.os.SystemClock
import com.google.android.stardroid.render.api.ChartHalo
import com.google.android.stardroid.render.api.FirstMagnitudeGlow
import com.google.android.stardroid.render.api.FrameLimit
import com.google.android.stardroid.render.api.IconSprites
import com.google.android.stardroid.render.api.ImageRef
import com.google.android.stardroid.render.api.LabelAtlas
import com.google.android.stardroid.render.api.LabelFader
import com.google.android.stardroid.render.api.LabelFrame
import com.google.android.stardroid.render.api.LayerId
import com.google.android.stardroid.render.api.LayerScene
import com.google.android.stardroid.render.api.RenderState
import com.google.android.stardroid.render.api.RendererInfo
import com.google.android.stardroid.render.api.Rgba
import com.google.android.stardroid.render.api.SceneViews
import com.google.android.stardroid.render.api.SkyCamera
import com.google.android.stardroid.render.api.SkyGradient
import com.google.android.stardroid.render.api.SkyRenderer
import com.google.android.stardroid.render.api.SpriteInstances
import com.google.android.stardroid.render.api.Viewport
import com.google.android.stardroid.render.api.alignedWith
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * The GL ES 3.0 [SkyRenderer] backend — a sibling of `:render:gles1`, not a replacement.
 *
 * Both backends ship and a setting picks between them, which is what makes every visual
 * difference an A/B you can flip on a real device rather than an argument. The contract, the
 * thread model and the resource lifecycle are identical:
 *
 * - **Painter's algorithm, depth test off** (D18). Layer order by [LayerScene.depth]; within a
 *   layer, lines → patches → glow-only points → images → points → icons → labels. GL ES 3.0
 *   makes a depth buffer cheap and we still do not want one: the sky is a sphere at unit distance
 *   and the ordering is semantic, not geometric.
 * - **`RENDERMODE_WHEN_DIRTY`** (D23). A still device draws nothing. The one new exception is
 *   label fading, which asks for the next frame through [onAnimating] and only while a fade is
 *   actually in flight.
 * - **G9 resource lifecycle.** CPU-retained [LayerScene]s are the source of truth; GPU resources
 *   are a derived cache rebuilt after EGL context loss with no producer involvement.
 *
 * Where it differs from GLES1 is in what the CPU stops doing: no per-frame quad rebuilds, no
 * per-size draw-call runs, no CPU phase compositor, no second red-shifted copy of every texture.
 *
 * @param assets source of the shader sources under `assets/shaders`.
 * @param density the display density (dp→px multiplier) of the surface.
 * @param imageLoader resolves an [ImageRef] to a [Bitmap]; `null` skips that image (D24). Called
 *   on the GL thread, once per ref and [TextureFormat] — unlike GLES1, never a second time for a
 *   night-mode variant.
 * @param onRendererInfo invoked on the GL thread once per surface creation with what the GPU and
 *   driver turned out to be. Called again after EGL context loss.
 * @param onAnimating invoked on the GL thread at the end of any frame that left an animation in
 *   flight, to ask for another. Wire it to `GLSurfaceView.requestRender`.
 */
class GLES3SkyRenderer(
    private val assets: AssetManager,
    private val density: Float,
    private val imageLoader: (ImageRef) -> Bitmap?,
    private val onRendererInfo: (RendererInfo) -> Unit = {},
    private val onAnimating: () -> Unit = {},
) : GLSurfaceView.Renderer, SkyRenderer {
    @Volatile private var camera: SkyCamera? = null

    @Volatile private var renderState: RenderState = RenderState()

    @Volatile private var viewport: Viewport? = null
    private val scenes = ConcurrentHashMap<LayerId, LayerScene>()

    /** Bumped after every [scenes] mutation so the GL thread knows to rebuild [drawOrder]. */
    private val scenesVersion = AtomicLong()

    // ---- GL-thread-only state -------------------------------------------------------------

    private val gl = GlState()
    private var programs = emptyMap<String, ShaderProgram>()
    private var spriteBatch: SpriteBatch? = null
    private var emptyVao = 0

    /** `GL_MAX_TEXTURE_SIZE`, which caps the label atlas's pages. Read once per context. */
    private var maxTextureSizePx = MIN_GLES3_TEXTURE_SIZE_PX

    private var drawOrder: List<Pair<LayerId, LayerScene>> = emptyList()
    private var drawOrderVersion = -1L

    private val textureCache = TextureCache(imageLoader, gl)
    private val patchTextureCache = TextureCache(imageLoader, gl, TextureFormat.RED)

    private val pointCache = HashMap<LayerId, PointCache>()
    private val lineCache = HashMap<LayerId, LineCache>()
    private val patchCache = HashMap<LayerId, PatchLayerCache>()
    private val imageCache = HashMap<LayerId, ImageLayerCache>()
    private val iconCache = HashMap<LayerId, IconLayerCache>()
    private val labelCache = HashMap<LayerId, LabelLayerCache>()

    /**
     * Per-frame scratch, reused so a steady frame allocates nothing (audit-2026-08 M2). Layers
     * draw one at a time, so one of each is safe.
     */
    private val sprites = SpriteInstances()
    private val labelFrame = LabelFrame()
    private val glyphRasterizer = AndroidGlyphRasterizer()

    /**
     * Per-layer fade state. Keyed per layer because label texts are only unique within one, and
     * because a layer being switched off should take its fades with it.
     */
    private val faders = HashMap<LayerId, LabelFader>()

    /** This frame's per-layer point uniforms, which depend on the state alone. */
    private class PointUniforms(
        val haloStrength: Float,
        val glowStrength: Float,
    )

    private class PointCache(val scene: LayerScene, val mesh: Mesh, val glowCount: Int)

    private class LineCache(
        val scene: LayerScene,
        val density: Float,
        val mesh: Mesh,
        val segments: List<LineBuffers.Segment>,
    )

    private class PatchLayerCache(val scene: LayerScene, val gpuData: SkyPatchGpuData)

    private class ImageLayerCache(val scene: LayerScene, val gpuData: ImageGpuData)

    private class IconLayerCache(
        val scene: LayerScene,
        val density: Float,
        val icons: IconSprites,
    )

    private class LabelLayerCache(
        val scene: LayerScene,
        val labelScaleFactor: Double,
        val density: Float,
        val atlas: LabelAtlas,
        /** One `R8` texture per [LabelAtlas.pages] entry. */
        val pageTextureIds: IntArray,
        /** One texel's size in each page, which the halo taps step by. */
        val pageTexelSizes: List<FloatArray>,
    )

    // ---- SkyRenderer ------------------------------------------------------------------------

    override fun submit(
        layerId: LayerId,
        scene: LayerScene?,
    ) {
        if (scene == null) scenes.remove(layerId) else scenes[layerId] = scene
        // Bump after the map write: a GL thread that sees the new version also sees the new map.
        scenesVersion.incrementAndGet()
    }

    override fun setCamera(camera: SkyCamera) {
        this.camera = camera
    }

    override fun setRenderState(state: RenderState) {
        this.renderState = state
    }

    // ---- GLSurfaceView.Renderer -------------------------------------------------------------

    override fun onSurfaceCreated(
        gl10: GL10,
        config: EGLConfig?,
    ) {
        // The EGL context is new, so every GL name we hold refers to something that no longer
        // exists. Drop them all; the retained scenes rebuild everything on the next frame (G9).
        // Nothing is deleted here — the context loss already freed it.
        textureCache.onContextLost()
        patchTextureCache.onContextLost()
        pointCache.clear()
        lineCache.clear()
        patchCache.clear()
        imageCache.clear()
        iconCache.clear()
        labelCache.clear()
        faders.clear()
        gl.invalidate()
        spriteBatch?.onContextLost()
        emptyVao = Mesh.genVertexArray()

        programs =
            ShaderProgram.PROGRAM_NAMES.associateWith { ShaderProgram.fromAssets(assets, it) }
        spriteBatch = SpriteBatch(program("sprite"))

        // No depth buffer: ordering is semantic (D18), not geometric.
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glClearColor(0f, 0f, 0f, 1f)

        val info = queryRendererInfo()
        // Below 64 is a failed query, not a real limit.
        maxTextureSizePx = info.maxTextureSizePx.takeIf { it >= 64 } ?: MIN_GLES3_TEXTURE_SIZE_PX
        onRendererInfo(info)
    }

    private fun program(name: String): ShaderProgram =
        programs[name] ?: error("Shader program '$name' was not compiled")

    /** Reads the GL implementation's identity and its observable capability ranges. */
    private fun queryRendererInfo(): RendererInfo {
        val maxTexture = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, maxTexture, 0)
        return RendererInfo(
            backend = BACKEND_NAME,
            vendor = GLES30.glGetString(GLES30.GL_VENDOR).orEmpty(),
            renderer = GLES30.glGetString(GLES30.GL_RENDERER).orEmpty(),
            version = GLES30.glGetString(GLES30.GL_VERSION).orEmpty(),
            maxTextureSizePx = maxTexture[0],
            lineWidthRange = queryRange(GLES30.GL_ALIASED_LINE_WIDTH_RANGE),
            // The point-size range is reported for completeness, but unlike GLES1 nothing here
            // depends on it: the fragment shader draws the disc, so a driver with a narrow range
            // cannot collapse every star to one aliased pixel (the D31 hazard).
            pointSizeRange = queryRange(GLES30.GL_ALIASED_POINT_SIZE_RANGE),
        )
    }

    private fun queryRange(name: Int): RendererInfo.Range? {
        val values = floatArrayOf(0f, 0f)
        GLES30.glGetFloatv(name, values, 0)
        if (values[1] <= 0f) return null
        return RendererInfo.Range(values[0], values[1])
    }

    override fun onSurfaceChanged(
        gl10: GL10,
        width: Int,
        height: Int,
    ) {
        GLES30.glViewport(0, 0, width, height)
        viewport = Viewport(width, height, density)
    }

    override fun onDrawFrame(gl10: GL10) {
        val state = renderState
        // Transparent background (D64): an alpha-0 clear lets the composited camera plane below
        // the surface show through the empty sky.
        GLES30.glClearColor(0f, 0f, 0f, if (state.transparentBackground) 0f else 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        val camera = camera ?: return
        val viewport = viewport ?: return
        val batch = spriteBatch ?: return

        // Sky and ground-frame scenes both draw from this one camera snapshot.
        val views = SceneViews(camera, viewport, FrameLimit.of(state, camera.fovDeg))
        val skyViewProj = views.sky.projection.viewProjection.toFloatArray()
        val groundViewProj = views.ground?.projection?.viewProjection?.toFloatArray()

        if (state.transparentBackground && state.cameraScrim > 0.0) {
            CameraScrimDrawer.draw(gl, program("scrim"), state.cameraScrim.toFloat(), emptyVao)
        }

        // 0. The sky behind everything, skipped in night mode (as v1's SkyBox was) and while the
        // background is transparent, where an opaque sky would wall off the camera.
        val gradient = state.drawnSkyGradient?.alignedWith(camera)
        if (gradient != null) {
            SkyGradientDrawer.draw(
                gl = gl,
                program = program("sky"),
                gradient = gradient,
                camera = camera,
                viewport = viewport,
                emptyVao = emptyVao,
                frameSeed = (SystemClock.uptimeMillis() % DITHER_SEED_PERIOD_MS).toFloat(),
            )
        }

        refreshDrawOrder()
        val pointUniforms =
            PointUniforms(
                haloStrength = ChartHalo.strength(state),
                glowStrength = FirstMagnitudeGlow.strength(state),
            )

        val nowMillis = SystemClock.uptimeMillis()
        var animating = false
        // The ground draws part-way through the layer order, not around it: after everything it
        // should occlude, but before the horizon layer's line and cardinal labels, which have to
        // stay legible on top of it. `groundDrawn` covers the case where the horizon layer is
        // switched off, leaving nothing deeper than the ground for the loop to trip over.
        var groundDrawn = false
        for (i in drawOrder.indices) {
            val (layerId, scene) = drawOrder[i]
            if (!groundDrawn && scene.depth >= LayerScene.GROUND_DEPTH) {
                drawGround(gradient, camera, viewport)
                groundDrawn = true
            }
            val view = views.forScene(scene)
            val viewProj = if (view === views.ground) groundViewProj else skyViewProj
            if (view == null || viewProj == null) continue
            val limit = view.limit

            // 1. Lines.
            val lines = cachedLines(layerId, scene, viewport.density)
            LineDrawer.draw(
                gl,
                program("line"),
                lines.mesh,
                lines.segments,
                viewProj,
                state.nightMode,
            )

            // 2. Sky patches: large washes, so everything but the layer's lines goes on top.
            SkyPatchDrawer.draw(
                gl = gl,
                program = program("skypatch"),
                gpu = cachedPatches(layerId, scene),
                cache = patchTextureCache,
                viewProj = viewProj,
                state = state,
            )

            // 3. Images, over the layer's glow-only points, so a planet hides its own glow
            // wherever it is drawn larger than it. Points are not baked with magnitudeLimit or
            // night mode, so neither invalidates this buffer: they are uniforms.
            val points = cachedPoints(layerId, scene)
            drawPoints(
                state.nightMode,
                points,
                viewProj,
                viewport.density,
                pointUniforms,
                limit,
                0,
                points.glowCount,
            )
            val imageGpu = cachedImage(layerId, scene)
            ImageDrawer.draw(
                gl = gl,
                program = program("skyquad"),
                gpu = imageGpu,
                cache = textureCache,
                camera = view.camera,
                viewport = viewport,
                viewProj = viewProj,
                nightMode = state.nightMode,
                emptyVao = emptyVao,
                limit = limit,
            )

            // 4. Points.
            drawPoints(
                state.nightMode,
                points,
                viewProj,
                viewport.density,
                pointUniforms,
                limit,
                points.glowCount,
                points.mesh.count - points.glowCount,
            )

            // 4b. Icon points: screen-space quads above the dots, one instanced draw per image.
            val icons = cachedIcon(layerId, scene, viewport.density)
            sprites.clear()
            icons.layout(view.camera, view.projection, viewport, sprites, limit)
            batch.drawRuns(
                gl = gl,
                instances = sprites,
                viewportWidthPx = viewport.widthPx.toFloat(),
                viewportHeightPx = viewport.heightPx.toFloat(),
                nightMode = state.nightMode,
                haloColor = Rgba.TRANSPARENT,
                haloTexels = 0f,
                textureId = { textureCache.textureId(icons.refs[it]) },
                texelSize = { SpriteBatch.NO_TEXEL },
            )

            // 5. Labels: laid out, decluttered and faded by LabelFrame; one run per atlas page.
            val labels = cachedLabel(layerId, scene, state, viewport.density)
            val fader = faders.getOrPut(layerId) { LabelFader() }
            fader.beginFrame(nowMillis)
            sprites.clear()
            labelFrame.layout(
                labels.atlas,
                fader,
                view.camera,
                view.projection,
                viewport,
                sprites,
                limit,
                overCamera = state.transparentBackground,
            )
            fader.endFrame()
            animating = animating || fader.animating
            batch.drawRuns(
                gl = gl,
                instances = sprites,
                viewportWidthPx = viewport.widthPx.toFloat(),
                viewportHeightPx = viewport.heightPx.toFloat(),
                nightMode = state.nightMode,
                haloColor = LabelFrame.HALO_COLOR,
                haloTexels = LabelFrame.HALO_TEXELS,
                textureId = { labels.pageTextureIds[it] },
                texelSize = { labels.pageTexelSizes[it] },
            )
        }
        if (!groundDrawn) drawGround(gradient, camera, viewport)

        // The one place RENDERMODE_WHEN_DIRTY yields, and only for as long as something is
        // actually moving: a settled label set asks for nothing and the device goes quiet again.
        if (animating) onAnimating()
    }

    /**
     * Draws the ground, skipped under the same conditions as the sky dome it meets at the horizon.
     *
     * Night mode skips it because the sky behind it is already black, so the ground could only dim
     * stars — and not dimming stars is the point of a view that looks through the Earth. Transparent
     * background (AR) skips it for the dome's reason: there is a camera image behind the surface and
     * the real ground is already in it.
     */
    private fun drawGround(
        gradient: SkyGradient?,
        camera: SkyCamera,
        viewport: Viewport,
    ) {
        if (gradient == null) return
        GroundDrawer.draw(
            gl = gl,
            program = program("ground"),
            gradient = gradient,
            camera = camera,
            viewport = viewport,
            emptyVao = emptyVao,
        )
    }

    // ---- cache helpers (all GL-thread-only) -------------------------------------------------

    /** Re-sorts layers and releases resources for any removed by `submit(id, null)`. */
    private fun refreshDrawOrder() {
        // Read the version before snapshotting the map: a submit that races with the sort bumps
        // it again, so the next frame re-sorts.
        val version = scenesVersion.get()
        if (version == drawOrderVersion) return
        pruneCache(patchCache) { SkyPatchDrawer.release(gl, patchTextureCache, it.gpuData) }
        pruneCache(imageCache) { ImageDrawer.release(textureCache, it.gpuData) }
        pruneCache(iconCache) { releaseIcons(it.icons) }
        pruneCache(labelCache) { deleteTextures(gl, it.pageTextureIds) }
        pruneCache(pointCache) { it.mesh.release(gl) }
        pruneCache(lineCache) { it.mesh.release(gl) }
        faders.keys.retainAll(scenes.keys)
        drawOrder = scenes.entries.sortedBy { it.value.depth }.map { it.key to it.value }
        drawOrderVersion = version
    }

    private fun cachedPoints(
        layerId: LayerId,
        scene: LayerScene,
    ): PointCache {
        val existing = pointCache[layerId]
        if (existing != null && existing.scene === scene) return existing
        existing?.mesh?.release(gl)
        val buffers = PointDrawer.build(scene.points)
        val cache =
            PointCache(scene, PointDrawer.upload(gl, buffers, program("point")), buffers.glowCount)
        pointCache[layerId] = cache
        return cache
    }

    private fun drawPoints(
        nightMode: Boolean,
        points: PointCache,
        viewProj: FloatArray,
        density: Float,
        uniforms: PointUniforms,
        limit: FrameLimit,
        first: Int,
        count: Int,
    ) = PointDrawer.draw(
        gl = gl,
        program = program("point"),
        mesh = points.mesh,
        viewProj = viewProj,
        density = density,
        limit = limit,
        nightMode = nightMode,
        haloStrength = uniforms.haloStrength,
        glowStrength = uniforms.glowStrength,
        first = first,
        count = count,
    )

    private fun cachedLines(
        layerId: LayerId,
        scene: LayerScene,
        density: Float,
    ): LineCache {
        val existing = lineCache[layerId]
        if (existing != null && existing.scene === scene && existing.density == density) {
            return existing
        }
        existing?.mesh?.release(gl)
        val buffers = LineDrawer.build(scene.lines, density)
        val cache =
            LineCache(
                scene,
                density,
                LineDrawer.upload(gl, buffers, program("line")),
                buffers.segments,
            )
        lineCache[layerId] = cache
        return cache
    }

    /** Meshes carry over from the previous scene by identity, so only new ones are uploaded. */
    private fun cachedPatches(
        layerId: LayerId,
        scene: LayerScene,
    ): SkyPatchGpuData {
        val existing = patchCache[layerId]
        if (existing != null && existing.scene === scene) return existing.gpuData
        val gpu =
            SkyPatchDrawer.build(
                gl,
                program("skypatch"),
                scene.patches,
                patchTextureCache,
                existing?.gpuData,
            )
        patchCache[layerId] = PatchLayerCache(scene, gpu)
        return gpu
    }

    /**
     * Rebuilds image texture claims on scene change. The new data claims its textures *before*
     * the old data lets go, so a ref both scenes use is never dropped to zero holders in between.
     */
    private fun cachedImage(
        layerId: LayerId,
        scene: LayerScene,
    ): ImageGpuData {
        val existing = imageCache[layerId]
        if (existing != null && existing.scene === scene) return existing.gpuData
        val gpu = ImageDrawer.build(scene.images, textureCache)
        existing?.let { ImageDrawer.release(textureCache, it.gpuData) }
        imageCache[layerId] = ImageLayerCache(scene, gpu)
        return gpu
    }

    private fun cachedIcon(
        layerId: LayerId,
        scene: LayerScene,
        density: Float,
    ): IconSprites {
        val existing = iconCache[layerId]
        if (existing != null && existing.scene === scene && existing.density == density) {
            return existing.icons
        }
        // Claim the new icons' textures before releasing the old ones, so an image both use
        // keeps its texture.
        val icons = IconSprites.build(scene.points, density)
        for (ref in icons.refs) textureCache.retain(ref)
        existing?.let { releaseIcons(it.icons) }
        iconCache[layerId] = IconLayerCache(scene, density, icons)
        return icons
    }

    private fun releaseIcons(icons: IconSprites) {
        for (ref in icons.refs) textureCache.release(ref)
    }

    private fun cachedLabel(
        layerId: LayerId,
        scene: LayerScene,
        state: RenderState,
        density: Float,
    ): LabelLayerCache {
        val existing = labelCache[layerId]
        if (existing != null &&
            existing.scene === scene &&
            existing.labelScaleFactor == state.labelScaleFactor &&
            existing.density == density
        ) {
            return existing
        }
        existing?.let { deleteTextures(gl, it.pageTextureIds) }
        val atlas =
            LabelAtlas.build(
                scene.labels,
                state.labelScaleFactor,
                density,
                glyphRasterizer,
                maxTextureSizePx,
            )
        val labels =
            LabelLayerCache(
                scene,
                state.labelScaleFactor,
                density,
                atlas,
                // glTexImage2D reads the pixels during the call, so a heap buffer needs no copy.
                IntArray(atlas.pages.size) {
                    val page = atlas.pages[it]
                    uploadR8Texture(
                        gl,
                        page.widthPx,
                        page.heightPx,
                        ByteBuffer.wrap(page.coverage),
                    )
                },
                atlas.pages.map { floatArrayOf(1f / it.widthPx, 1f / it.heightPx) },
            )
        labelCache[layerId] = labels
        return labels
    }

    /** Releases resources for every [layerId] in [cache] that is no longer in [scenes]. */
    private fun <T> pruneCache(
        cache: HashMap<LayerId, T>,
        release: (T) -> Unit,
    ) {
        val iter = cache.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            if (!scenes.containsKey(entry.key)) {
                release(entry.value)
                iter.remove()
            }
        }
    }

    companion object {
        /** GL ES 3.0's guaranteed `GL_MAX_TEXTURE_SIZE`. */
        private const val MIN_GLES3_TEXTURE_SIZE_PX = 2048

        /** Identifies this backend in [RendererInfo.backend] and in the diagnostics screen. */
        const val BACKEND_NAME = "gles3"

        /** Wraps the dither seed often enough to animate, slowly enough to stay float-precise. */
        private const val DITHER_SEED_PERIOD_MS = 10_000L
    }
}
