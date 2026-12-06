/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.metal

import com.google.android.stardroid.testing.assertThat
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.FloatVar
import kotlinx.cinterop.get
import kotlinx.cinterop.reinterpret
import platform.Metal.MTLBufferProtocol
import platform.Metal.MTLCommandBufferProtocol
import platform.posix.usleep
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.test.Test

@OptIn(ExperimentalForeignApi::class, ExperimentalAtomicApi::class)
class SpriteBufferRingTest {
    private val device = metalDevice()
    private val queue = device.newCommandQueue() ?: error("no command queue")

    private fun commandBuffer(): MTLCommandBufferProtocol =
        queue.commandBuffer() ?: error("no command buffer")

    /**
     * Commits [commands] and waits until its completed handlers have run, the ring's first: they
     * run in the order added, on Metal's thread, possibly after waitUntilCompleted returns.
     */
    private fun finish(commands: MTLCommandBufferProtocol) {
        val done = AtomicBoolean(false)
        commands.addCompletedHandler { done.store(true) }
        commands.commit()
        repeat(1000) { if (done.load()) return else usleep(1000u) }
        error("command buffer never completed")
    }

    private fun floatsAt(
        buffer: MTLBufferProtocol,
        byteOffset: Int,
        count: Int,
    ): List<Float> {
        val floats = buffer.contents()!!.reinterpret<FloatVar>()
        return List(count) { floats[byteOffset / Float.SIZE_BYTES + it] }
    }

    @Test
    fun writesInOneFrameShareABufferAtIncreasingOffsets() {
        val ring = SpriteBufferRing(device)
        ring.beginFrame(commandBuffer())
        val (first, firstAt) = ring.write(floatArrayOf(1f, 2f, 3f, 99f), 3)!!
        val (second, secondAt) = ring.write(floatArrayOf(4f, 5f), 2)!!

        assertThat(second === first).isTrue()
        assertThat(firstAt).isEqualTo(0)
        assertThat(secondAt).isEqualTo(3 * Float.SIZE_BYTES)
        assertThat(floatsAt(first, 0, 5)).isEqualTo(listOf(1f, 2f, 3f, 4f, 5f))
    }

    @Test
    fun completedSlotsAreReusedWithoutAllocating() {
        val ring = SpriteBufferRing(device, slots = 3)
        val seen = mutableListOf<MTLBufferProtocol>()
        repeat(9) { frame ->
            val commands = commandBuffer()
            ring.beginFrame(commands)
            val (buffer, at) = ring.write(floatArrayOf(frame.toFloat()), 1)!!
            assertThat(at).isEqualTo(0)
            seen += buffer
            finish(commands)
        }

        assertThat(ring.allocations).isEqualTo(3)
        for (frame in 3 until 9) assertThat(seen[frame] === seen[frame - 3]).isTrue()
    }

    @Test
    fun growsPastItsCapacityAndKeepsTheData() {
        val ring = SpriteBufferRing(device, slots = 1)
        ring.beginFrame(commandBuffer())
        val small = ring.write(floatArrayOf(7f), 1)!!.first
        val big = FloatArray(SpriteBufferRing.MIN_BYTES) { it.toFloat() }
        val (grown, at) = ring.write(big, big.size)!!

        assertThat(grown === small).isFalse()
        assertThat(at).isEqualTo(0)
        assertThat(grown.length.toInt()).isAtLeast(big.size * Float.SIZE_BYTES)
        assertThat(floatsAt(grown, 0, 3)).isEqualTo(listOf(0f, 1f, 2f))
        assertThat(floatsAt(grown, (big.size - 1) * Float.SIZE_BYTES, 1))
            .isEqualTo(listOf(big.size - 1f))
        assertThat(floatsAt(small, 0, 1)).isEqualTo(listOf(7f))
    }

    @Test
    fun aSlotTheGpuStillHoldsIsNotOverwritten() {
        val ring = SpriteBufferRing(device, slots = 1)
        val inFlight = commandBuffer()
        ring.beginFrame(inFlight)
        val (held, _) = ring.write(floatArrayOf(1f, 2f), 2)!!

        // Never committed, so it never completes: the next frame must not touch its buffer.
        ring.beginFrame(commandBuffer())
        val (fallback, at) = ring.write(floatArrayOf(8f, 9f), 2)!!

        assertThat(fallback === held).isFalse()
        assertThat(at).isEqualTo(0)
        assertThat(floatsAt(held, 0, 2)).isEqualTo(listOf(1f, 2f))
        assertThat(floatsAt(fallback, 0, 2)).isEqualTo(listOf(8f, 9f))
    }
}
