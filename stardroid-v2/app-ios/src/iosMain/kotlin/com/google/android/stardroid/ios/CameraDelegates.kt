/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ios

import com.google.android.stardroid.ios.objc.SMMakePhotoForwarder
import com.google.android.stardroid.ios.objc.SMMakeSampleForwarder
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.get
import kotlinx.cinterop.reinterpret
import kotlinx.coroutines.CompletableDeferred
import platform.AVFoundation.AVCapturePhotoCaptureDelegateProtocol
import platform.AVFoundation.AVCaptureVideoDataOutput
import platform.AVFoundation.AVCaptureVideoDataOutputSampleBufferDelegateProtocol
import platform.CoreMedia.CMSampleBufferGetImageBuffer
import platform.CoreMedia.CMSampleBufferRef
import platform.CoreVideo.CVPixelBufferGetBaseAddressOfPlane
import platform.CoreVideo.CVPixelBufferGetBytesPerRowOfPlane
import platform.CoreVideo.CVPixelBufferGetHeightOfPlane
import platform.CoreVideo.CVPixelBufferGetWidthOfPlane
import platform.CoreVideo.CVPixelBufferLockBaseAddress
import platform.CoreVideo.CVPixelBufferUnlockBaseAddress
import platform.CoreVideo.kCVPixelBufferLock_ReadOnly
import platform.CoreVideo.kCVPixelBufferPixelFormatTypeKey
import platform.CoreVideo.kCVPixelFormatType_420YpCbCr8BiPlanarFullRange
import platform.CoreVideo.kCVReturnSuccess
import platform.Foundation.NSData
import platform.Foundation.NSProcessInfo
import platform.darwin.dispatch_queue_t

/**
 * One photo being taken. Its delegate comes from `SMMakePhotoForwarder`: no Kotlin object may be
 * the delegate (see the .def). The output holds that weakly, so this is kept until it answers.
 */
@OptIn(ExperimentalForeignApi::class)
internal class PendingPhoto {
    private val data = CompletableDeferred<NSData?>()

    // The handler reaches only the answer, never this, so the two sides can't keep each other.
    val delegate: AVCapturePhotoCaptureDelegateProtocol =
        data.let { answer -> checkNotNull(SMMakePhotoForwarder { answer.complete(it) }) }

    fun fail() {
        data.complete(null)
    }

    /** The encoded photo, or null if the capture failed. */
    suspend fun await(): NSData? = data.await()
}

/**
 * A few brightness samples a second from the preview, as on Android, so the map can dim a camera
 * image bright enough to drown it out (`ArScrimMath`). Only the mean leaves this class.
 * Its frames come through `SMMakeSampleForwarder`: no Kotlin object may be the delegate (see the .def).
 */
@OptIn(ExperimentalForeignApi::class)
internal class PreviewLumaProbe(
    private val onLuma: (Double) -> Unit,
) {
    private var lastSampleSeconds = 0.0

    /** The output holds the returned delegate weakly, so the caller keeps it. */
    fun attachTo(
        output: AVCaptureVideoDataOutput,
        queue: dispatch_queue_t,
    ): AVCaptureVideoDataOutputSampleBufferDelegateProtocol {
        output.alwaysDiscardsLateVideoFrames = true
        // Plane 0 of this format is brightness, 0–255.
        output.videoSettings =
            mapOf<Any?, Any>(
                pixelFormatKey to kCVPixelFormatType_420YpCbCr8BiPlanarFullRange,
            )
        val forwarder = checkNotNull(SMMakeSampleForwarder(::sample))
        output.setSampleBufferDelegate(forwarder, queue)
        return forwarder
    }

    private fun sample(frame: CMSampleBufferRef?) {
        val now = NSProcessInfo.processInfo.systemUptime
        if (now - lastSampleSeconds < INTERVAL_SECONDS) return
        lastSampleSeconds = now
        val buffer = CMSampleBufferGetImageBuffer(frame) ?: return
        if (CVPixelBufferLockBaseAddress(buffer, kCVPixelBufferLock_ReadOnly) != kCVReturnSuccess) {
            return
        }
        val plane = CVPixelBufferGetBaseAddressOfPlane(buffer, 0u)?.reinterpret<UByteVar>()
        if (plane != null) {
            val width = CVPixelBufferGetWidthOfPlane(buffer, 0u).toInt()
            val height = CVPixelBufferGetHeightOfPlane(buffer, 0u).toInt()
            val rowBytes = CVPixelBufferGetBytesPerRowOfPlane(buffer, 0u).toInt()
            var sum = 0L
            for (row in 0 until GRID) {
                val y = row * (height - 1) / (GRID - 1)
                for (column in 0 until GRID) {
                    sum += plane[y * rowBytes + column * (width - 1) / (GRID - 1)].toLong()
                }
            }
            onLuma(sum / (GRID * GRID * MAX_LUMA))
        }
        CVPixelBufferUnlockBaseAddress(buffer, kCVPixelBufferLock_ReadOnly)
    }
}

private const val INTERVAL_SECONDS = 0.25
private const val GRID = 24
private const val MAX_LUMA = 255.0

@OptIn(ExperimentalForeignApi::class)
private val pixelFormatKey: Any? by lazy { bridged(kCVPixelBufferPixelFormatTypeKey) }
