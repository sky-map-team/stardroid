/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.metal

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.plus
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import platform.Metal.MTLBufferProtocol
import platform.Metal.MTLCommandBufferProtocol
import platform.Metal.MTLDeviceProtocol
import platform.Metal.MTLResourceStorageModeShared
import platform.posix.memcpy
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/**
 * Per-frame sprite instance data, packed into one reused buffer per frame in flight instead of a
 * new buffer per draw (audit S7b). Each slot grows to its high-water mark, as GLES3's
 * SpriteBatch does.
 *
 * A slot is busy from [beginFrame] until that frame's command buffer completes. If the GPU still
 * holds the next slot, the frame falls back to one-off buffers rather than blocking.
 */
@OptIn(ExperimentalForeignApi::class, ExperimentalAtomicApi::class)
internal class SpriteBufferRing(
    private val device: MTLDeviceProtocol,
    slots: Int = FRAMES_IN_FLIGHT,
) {
    private val buffers = arrayOfNulls<MTLBufferProtocol>(slots)
    private val busy = Array(slots) { AtomicBoolean(false) }
    private var slot = -1
    private var owned = false
    private var offset = 0

    /** Buffers created so far, reused slots excluded; for tests. */
    var allocations = 0
        private set

    fun beginFrame(commandBuffer: MTLCommandBufferProtocol) {
        slot = (slot + 1) % buffers.size
        offset = 0
        val claimed = slot
        owned = busy[claimed].compareAndSet(expectedValue = false, newValue = true)
        if (owned) commandBuffer.addCompletedHandler { busy[claimed].store(false) }
    }

    /**
     * Copies the first [floats] of [data] into this frame's buffer and returns it with the byte
     * offset the copy starts at, or null if Metal could not allocate.
     */
    fun write(
        data: FloatArray,
        floats: Int,
    ): Pair<MTLBufferProtocol, Int>? {
        val bytes = floats * Float.SIZE_BYTES
        if (!owned) {
            allocations++
            val buffer =
                data.usePinned {
                    device.newBufferWithBytes(
                        it.addressOf(0),
                        bytes.toULong(),
                        MTLResourceStorageModeShared,
                    )
                } ?: return null
            return buffer to 0
        }
        var buffer = buffers[slot]
        if (buffer == null || offset + bytes > buffer.length.toInt()) {
            // Earlier draws this frame keep the old buffer alive: the command buffer retains it.
            val capacity = maxOf(bytes, (buffer?.length?.toInt() ?: MIN_BYTES / 2) * 2)
            buffer =
                device.newBufferWithLength(capacity.toULong(), MTLResourceStorageModeShared)
                    ?: return null
            allocations++
            buffers[slot] = buffer
            offset = 0
        }
        val at = offset
        val dest = buffer.contents()?.reinterpret<ByteVar>() ?: return null
        data.usePinned { memcpy(dest + at, it.addressOf(0), bytes.toULong()) }
        offset += bytes
        return buffer to at
    }

    companion object {
        /** CAMetalLayer's default maximumDrawableCount. */
        const val FRAMES_IN_FLIGHT = 3

        const val MIN_BYTES = 4096
    }
}
