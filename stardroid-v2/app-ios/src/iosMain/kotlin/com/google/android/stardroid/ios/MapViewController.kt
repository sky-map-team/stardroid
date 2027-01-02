/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ios

import androidx.compose.ui.graphics.ImageBitmap
import com.google.android.stardroid.render.RenderBinder
import com.google.android.stardroid.render.api.LayerId
import com.google.android.stardroid.render.api.LayerScene
import com.google.android.stardroid.render.api.RenderState
import com.google.android.stardroid.render.api.RendererInfo
import com.google.android.stardroid.render.api.SkyCamera
import com.google.android.stardroid.render.api.SkyRenderer
import com.google.android.stardroid.render.metal.MetalSkyRenderer
import com.google.android.stardroid.render.metal.MetalSnapshot
import com.google.android.stardroid.render.metal.snapshot
import com.google.android.stardroid.share.imageBitmapOfPixels
import com.google.android.stardroid.share.toShareSize
import com.google.android.stardroid.ui.map.MapViewModel
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.readValue
import kotlinx.cinterop.useContents
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGPointZero
import platform.CoreGraphics.CGRectZero
import platform.CoreGraphics.CGSize
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSSelectorFromString
import platform.Metal.MTLCommandQueueProtocol
import platform.Metal.MTLCreateSystemDefaultDevice
import platform.Metal.MTLGPUFamilyApple4
import platform.Metal.MTLGPUFamilyApple5
import platform.Metal.MTLGPUFamilyApple6
import platform.Metal.MTLGPUFamilyApple7
import platform.Metal.MTLGPUFamilyApple8
import platform.Metal.MTLGPUFamilyApple9
import platform.Metal.MTLPixelFormatBGRA8Unorm
import platform.MetalKit.MTKView
import platform.MetalKit.MTKViewDelegateProtocol
import platform.QuartzCore.CADisplayLink
import platform.UIKit.UIColor
import platform.UIKit.UIDevice
import platform.UIKit.UIDeviceOrientationDidChangeNotification
import platform.UIKit.UIGestureRecognizer
import platform.UIKit.UIGestureRecognizerDelegateProtocol
import platform.UIKit.UIGestureRecognizerStateBegan
import platform.UIKit.UIGestureRecognizerStateCancelled
import platform.UIKit.UIGestureRecognizerStateEnded
import platform.UIKit.UIPanGestureRecognizer
import platform.UIKit.UIPinchGestureRecognizer
import platform.UIKit.UIRotationGestureRecognizer
import platform.UIKit.UIScreen
import platform.UIKit.UITapGestureRecognizer
import platform.UIKit.UIView
import platform.UIKit.UIViewController
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.min

/**
 * The map: a Metal view drawing [MapViewModel]'s camera and every layer's scenes (through the
 * shared [RenderBinder]), with gestures going to the ViewModel. Draws on demand, at most once per
 * display refresh, as Android's RENDERMODE_WHEN_DIRTY surface does (D23).
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class MapViewController(
    private val graph: IosAppGraph,
    private val mapViewModel: MapViewModel,
) {
    private val device = MTLCreateSystemDefaultDevice() ?: error("this device has no Metal GPU")
    private val view = MTKView(CGRectZero.readValue(), device)

    // Bottom to top: the camera preview (inserted while it is on), this Metal view, then Compose.
    private val container = UIView(frame = CGRectZero.readValue())
    private val queue = device.newCommandQueue() ?: error("no command queue")
    private val renderer =
        MetalSkyRenderer(
            device,
            density = UIScreen.mainScreen.scale.toFloat(),
            imageLoader = BundleImageLoader::load,
            onAnimating = { requestFrame() },
        )
    private val drawLoop =
        DrawLoop(
            renderer,
            queue,
            onResize = { requestFrame() },
        )
    private val gestures = Gestures()
    private val frames = FrameRequests()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val viewController: UIViewController = HostViewController()

    /** Where through-camera mode's preview goes. */
    val cameraTarget = ArPreviewTarget(container) { graph.displayRotation.rotation }

    /** Called after a layout or a turn, for the camera's preview to follow. */
    var onLayout: (() -> Unit)? = null

    /** Keeps [IosAppGraph.displayRotation] current (layout alone misses a 180° turn). */
    private inner class HostViewController : UIViewController(nibName = null, bundle = null) {
        override fun viewDidLayoutSubviews() {
            super.viewDidLayoutSubviews()
            this@MapViewController.view.setFrame(container.bounds)
            refreshDisplayRotation()
        }
    }

    private fun refreshDisplayRotation() {
        val scene = view.window?.windowScene ?: return
        graph.displayRotation.rotation = DisplayRotation.from(scene.interfaceOrientation)
        onLayout?.invoke()
    }

    /** Lets what is behind the map show through, while the camera layer is on. */
    fun setSeeThrough(on: Boolean) {
        view.setOpaque(!on)
        view.layer.setOpaque(!on)
        view.backgroundColor = if (on) UIColor.clearColor else UIColor.blackColor
        requestFrame()
    }

    /** The map as drawn, alpha included and without the scrim, at share size. */
    suspend fun captureForShare(): ImageBitmap? {
        val done = CompletableDeferred<MetalSnapshot?>()
        withContext(Dispatchers.Main.immediate) { snapshot(done::complete) }
        val frame = done.await() ?: return null
        return withContext(Dispatchers.Default) {
            imageBitmapOfPixels(frame.bgra, frame.width, frame.height, bgra = true)?.toShareSize()
        }
    }

    private fun snapshot(onDone: (MetalSnapshot?) -> Unit) {
        val (width, height) = view.drawableSize.useContents { width.toInt() to height.toInt() }
        renderer.snapshot(queue, width, height, onDone)
    }

    /** For Diagnostics' Graphics rows; the limits hold on every GPU iOS 15 runs on (A11+). */
    val rendererInfo: RendererInfo =
        RendererInfo(
            backend = "metal",
            vendor = "Apple",
            renderer = device.name,
            version = gpuFamily(),
            maxTextureSizePx = 16384,
            lineWidthRange = null,
            pointSizeRange = RendererInfo.Range(1f, 511f),
        )

    /** The newest Apple GPU family the device supports, e.g. "Apple8" for an A15. */
    private fun gpuFamily(): String =
        listOf(
            MTLGPUFamilyApple9 to "Apple9",
            MTLGPUFamilyApple8 to "Apple8",
            MTLGPUFamilyApple7 to "Apple7",
            MTLGPUFamilyApple6 to "Apple6",
            MTLGPUFamilyApple5 to "Apple5",
            MTLGPUFamilyApple4 to "Apple4",
        ).firstOrNull { (family, _) -> device.supportsFamily(family) }?.second ?: "Apple"

    /**
     * A still tap on the sky, in points from the view's top-left — Android's onSingleTapUp,
     * which identifies what is there (object info).
     */
    var onTap: ((xPoints: Double, yPoints: Double) -> Unit)? = null

    /** A double tap on the sky, which flips horizon auto-leveling in manual mode (Android's). */
    var onDoubleTap: (() -> Unit)? = null

    init {
        view.colorPixelFormat = MTLPixelFormatBGRA8Unorm
        view.paused = true
        view.enableSetNeedsDisplay = false
        view.delegate = drawLoop
        UIDevice.currentDevice.beginGeneratingDeviceOrientationNotifications()
        NSNotificationCenter.defaultCenter.addObserverForName(
            UIDeviceOrientationDidChangeNotification,
            null,
            NSOperationQueue.mainQueue,
        ) {
            dispatch_async(dispatch_get_main_queue()) { refreshDisplayRotation() }
        }
        listOf(
            UIPanGestureRecognizer(gestures, NSSelectorFromString("pan:")),
            UIPinchGestureRecognizer(gestures, NSSelectorFromString("pinch:")),
            UIRotationGestureRecognizer(gestures, NSSelectorFromString("rotate:")),
            UITapGestureRecognizer(gestures, NSSelectorFromString("tap:")),
        ).forEach {
            it.delegate = gestures
            view.addGestureRecognizer(it)
        }
        container.backgroundColor = UIColor.blackColor
        container.clipsToBounds = true
        container.addSubview(view)
        viewController.view = container

        val binder = RenderBinder(Redrawing(renderer))
        binder.bindCamera(scope, mapViewModel.camera)
        binder.bindRenderState(scope, mapViewModel.renderState)
        scope.launch {
            binder.bindLayers(this, graph.layerRegistry().layers, graph.settings)
        }
    }

    /** The view's shorter side, which the camera's field of view spans. */
    private fun shortSide(): Int = view.bounds.useContents { min(size.width, size.height).toInt() }

    /** Asks for one frame, drawn at the display's next refresh however many ask before then. */
    private fun requestFrame() = frames.request()

    /**
     * Draws a requested frame at the next refresh, once, as Android's GL thread does for
     * `requestRender`. Drawing at once instead (`setNeedsDisplay`, on the next run-loop turn)
     * lets a label fade request frames faster than the display shows them, and each extra frame
     * then blocks the main thread waiting for a free drawable — starving the sensors' updates.
     */
    private inner class FrameRequests {
        private var requested = false
        private val link = PausedDisplayLink(::tick)

        fun request() {
            requested = true
            link.paused = false
        }

        private fun tick(
            @Suppress("UNUSED_PARAMETER") displayLink: CADisplayLink,
        ) {
            if (!requested) {
                link.paused = true
                return
            }
            requested = false
            view.draw()
        }
    }

    /** Every change asks the paused view for one frame — iOS's `RenderConnector`. */
    private inner class Redrawing(
        private val renderer: SkyRenderer,
    ) : SkyRenderer {
        override fun submit(
            layerId: LayerId,
            scene: LayerScene?,
        ) {
            renderer.submit(layerId, scene)
            requestFrame()
        }

        override fun setCamera(camera: SkyCamera) {
            renderer.setCamera(camera)
            requestFrame()
        }

        override fun setRenderState(state: RenderState) {
            renderer.setRenderState(state)
            requestFrame()
        }
    }

    private class DrawLoop(
        private val renderer: MetalSkyRenderer,
        private val queue: MTLCommandQueueProtocol,
        private val onResize: () -> Unit,
    ) : NSObject(), MTKViewDelegateProtocol {
        // The view is paused, so a rotation would otherwise show the old frame stretched.
        override fun mtkView(
            view: MTKView,
            drawableSizeWillChange: CValue<CGSize>,
        ) = onResize()

        override fun drawInMTKView(view: MTKView) {
            val pass = view.currentRenderPassDescriptor ?: return
            val drawable = view.currentDrawable ?: return
            val commands = queue.commandBuffer() ?: return
            val (width, height) =
                view.drawableSize.useContents { width.toInt() to height.toInt() }
            renderer.encode(commands, pass, width, height)
            commands.presentDrawable(drawable)
            commands.commit()
        }
    }

    /**
     * The map's gestures, in points: the ViewModel scales a drag by the screen's short side, so
     * the unit cancels. Pinch, twist and drag may run together, as on Android.
     */
    private inner class Gestures :
        NSObject(),
        UIGestureRecognizerDelegateProtocol {
        @ObjCAction
        fun pan(recognizer: UIPanGestureRecognizer) {
            when (recognizer.state) {
                UIGestureRecognizerStateBegan -> mapViewModel.stopFling()
                UIGestureRecognizerStateEnded -> {
                    val (vx, vy) = recognizer.velocityInView(view).useContents { x to y }
                    mapViewModel.onFling(vx.toFloat(), vy.toFloat(), shortSide())
                    mapViewModel.onGestureEnd()
                    return
                }
                UIGestureRecognizerStateCancelled -> {
                    mapViewModel.onGestureEnd()
                    return
                }
                else -> Unit
            }
            val (dx, dy) = recognizer.translationInView(view).useContents { x to y }
            recognizer.setTranslation(CGPointZero.readValue(), view)
            mapViewModel.onDrag(
                dx.toFloat(),
                dy.toFloat(),
                shortSide(),
                pointerCount = recognizer.numberOfTouches.toInt(),
            )
        }

        @ObjCAction
        fun pinch(recognizer: UIPinchGestureRecognizer) {
            mapViewModel.onStretch(recognizer.scale.toFloat())
            recognizer.scale = 1.0
            endGestureIfOver(recognizer)
        }

        @ObjCAction
        fun rotate(recognizer: UIRotationGestureRecognizer) {
            // UIKit's rotation is clockwise-positive on screen, as the ViewModel expects.
            mapViewModel.onRotate((recognizer.rotation * 180.0 / PI).toFloat())
            recognizer.rotation = 0.0
            endGestureIfOver(recognizer)
        }

        // A cancelled pinch left open would go on blocking alignment.
        private fun endGestureIfOver(recognizer: UIGestureRecognizer) {
            when (recognizer.state) {
                UIGestureRecognizerStateEnded, UIGestureRecognizerStateCancelled ->
                    mapViewModel.onGestureEnd()
                else -> Unit
            }
        }

        // The last single tap, for spotting a double: the tap recognizer fires on every tap, so
        // the second of a quick pair is caught here, as Android's detector catches it. The first
        // still fires at once (the chrome and identify don't wait for a second tap), and the
        // pair is consumed, so a triple tap is a double plus a fresh single.
        private var lastTapSeconds = 0.0
        private var lastTapX = 0.0
        private var lastTapY = 0.0

        @ObjCAction
        fun tap(recognizer: UITapGestureRecognizer) {
            if (recognizer.state != UIGestureRecognizerStateEnded) return
            val (x, y) = recognizer.locationInView(view).useContents { x to y }
            val now = NSProcessInfo.processInfo.systemUptime
            val isDoubleTap =
                lastTapSeconds != 0.0 &&
                    now - lastTapSeconds <= DOUBLE_TAP_TIMEOUT_SECONDS &&
                    hypot(x - lastTapX, y - lastTapY) <= DOUBLE_TAP_SLOP_POINTS
            if (isDoubleTap) {
                lastTapSeconds = 0.0
                onDoubleTap?.invoke()
            } else {
                lastTapSeconds = now
                lastTapX = x
                lastTapY = y
                onTap?.invoke(x, y)
            }
        }

        override fun gestureRecognizer(
            gestureRecognizer: UIGestureRecognizer,
            shouldRecognizeSimultaneouslyWithGestureRecognizer: UIGestureRecognizer,
        ): Boolean = true
    }
}

/** Android's double-tap timeout (ViewConfiguration's 300 ms). */
private const val DOUBLE_TAP_TIMEOUT_SECONDS = 0.3

/** How far apart two taps may land and still be a double tap, as Android's 32 dp. */
private const val DOUBLE_TAP_SLOP_POINTS = 32.0
