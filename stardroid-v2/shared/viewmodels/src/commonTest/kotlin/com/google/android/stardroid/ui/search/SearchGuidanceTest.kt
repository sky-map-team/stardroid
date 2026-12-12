/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.search

import com.google.android.stardroid.render.api.ScreenPoint
import com.google.android.stardroid.testing.assertThat
import com.google.android.stardroid.ui.search.RingGuidance.Companion.FLY_MS
import com.google.android.stardroid.ui.search.RingGuidance.Companion.PULSE_MS
import com.google.android.stardroid.ui.search.RingGuidance.Companion.RETURN_MS
import kotlin.test.Test

class SearchGuidanceTest {
    private val target = ScreenPoint(300f, 400f, depth = 0.5f)

    private fun RingGuidance.poseAt(nowMs: Long) = pose(nowMs, CX, CY, target, DENSITY)

    private fun RingGuidance.stepAt(
        nowMs: Long,
        clear: Boolean = true,
        lost: Boolean = false,
    ) = step(nowMs, clear, lost, poseAt(nowMs))

    @Test
    fun `seeking holds the ring in the centre with the arrow and angle`() {
        val seeking = RingGuidance().stepAt(START, clear = false)
        assertThat(seeking.phase).isEqualTo(GuidancePhase.SEEKING)
        val pose = seeking.poseAt(START)
        assertThat(pose.x).isWithin(EPS).of(CX)
        assertThat(pose.y).isWithin(EPS).of(CY)
        assertThat(pose.radiusPx).isWithin(EPS).of(RingGuidance.RING_RADIUS_DP * DENSITY)
        assertThat(pose.arrowAlpha).isGreaterThan(0f)
        assertThat(pose.ticks).isWithin(EPS).of(0f)
        assertThat(seeking.showsAngle(START)).isTrue()
        assertThat(seeking.isAnimating(START)).isFalse()
    }

    @Test
    fun `a target clearly in view sends the ring flying to it`() {
        val landing = RingGuidance().stepAt(START)
        assertThat(landing.phase).isEqualTo(GuidancePhase.LANDING)
        assertThat(landing.showsAngle(START)).isFalse()

        // Half way in time is half way in space: the ease is symmetric.
        val mid = landing.poseAt(START + FLY_MS / 2)
        assertThat(mid.x.toDouble()).isWithin(0.5).of((CX + 300.0) / 2)
        assertThat(mid.y.toDouble()).isWithin(0.5).of((CY + 400.0) / 2)

        val landed = landing.poseAt(START + FLY_MS)
        assertThat(landed.x).isWithin(EPS).of(300f)
        assertThat(landed.y).isWithin(EPS).of(400f)
        assertThat(landed.radiusPx).isWithin(EPS).of(RingGuidance.HELD_RADIUS_DP * DENSITY)
        assertThat(landed.ticks).isWithin(EPS).of(1f)
        assertThat(landed.arrowAlpha).isEqualTo(0f)
    }

    @Test
    fun `the ring lands then pulses then settles`() {
        var g = RingGuidance().stepAt(START)
        g = g.stepAt(START + FLY_MS - 1)
        assertThat(g.phase).isEqualTo(GuidancePhase.LANDING)
        g = g.stepAt(START + FLY_MS)
        assertThat(g.phase).isEqualTo(GuidancePhase.HELD)
        assertThat(g.phase.onTarget).isTrue()
        assertThat(g.isAnimating(START + FLY_MS)).isTrue()

        g = g.stepAt(START + FLY_MS + PULSE_MS)
        assertThat(g.phase).isEqualTo(GuidancePhase.SETTLED)
        assertThat(g.isAnimating(START + FLY_MS + PULSE_MS)).isFalse()
        // Still: the same alpha a second later.
        val now = START + FLY_MS + PULSE_MS
        assertThat(g.poseAt(now + 1000).ringAlpha).isEqualTo(g.poseAt(now + 1500).ringAlpha)
    }

    @Test
    fun `the pulse starts where the flight left off and fades into the settled strength`() {
        val held = RingGuidance().stepAt(START).stepAt(START + FLY_MS)
        val landedAt = START + FLY_MS
        assertThat(held.poseAt(landedAt).ringAlpha)
            .isWithin(EPS)
            .of(RingGuidance.MOVING_ALPHA)
        // A trough half a period in, back near the peak a period in.
        assertThat(held.poseAt(landedAt + 500).ringAlpha)
            .isLessThan(held.poseAt(landedAt + 1000).ringAlpha)
        assertThat(held.poseAt(landedAt + PULSE_MS - 1).ringAlpha)
            .isWithin(EPS)
            .of(RingGuidance.SETTLED_ALPHA)
    }

    @Test
    fun `taking off again mid-return starts from where the ring is`() {
        val held = RingGuidance().stepAt(START).stepAt(START + FLY_MS)
        val lostAt = START + FLY_MS + 100
        val back = held.stepAt(lostAt, clear = false, lost = true)
        val midReturn = lostAt + RETURN_MS / 2
        val there = back.poseAt(midReturn)
        val again = back.stepAt(midReturn)
        assertThat(again.phase).isEqualTo(GuidancePhase.LANDING)
        val start = again.poseAt(midReturn)
        assertThat(start.x).isWithin(EPS).of(there.x)
        assertThat(start.y).isWithin(EPS).of(there.y)
        assertThat(start.radiusPx).isWithin(EPS).of(there.radiusPx)
    }

    @Test
    fun `taking off from rest starts from the centre`() {
        assertThat(RingGuidance().stepAt(START).departFrom).isNull()
    }

    @Test
    fun `a held target that leaves the clear box but not the screen keeps the ring`() {
        val held = RingGuidance().stepAt(START).stepAt(START + FLY_MS)
        val next = held.stepAt(START + FLY_MS + 100, clear = false, lost = false)
        assertThat(next.phase).isEqualTo(GuidancePhase.HELD)
    }

    @Test
    fun `losing the target flies the ring back from where it was`() {
        val held = RingGuidance().stepAt(START).stepAt(START + FLY_MS)
        val lostAt = START + FLY_MS + 100
        val from = held.poseAt(lostAt)
        val back = held.stepAt(lostAt, clear = false, lost = true)
        assertThat(back.phase).isEqualTo(GuidancePhase.SEEKING)
        assertThat(back.isAnimating(lostAt)).isTrue()
        assertThat(back.showsAngle(lostAt)).isFalse()

        val start = back.poseAt(lostAt)
        assertThat(start.x).isWithin(EPS).of(from.x)
        assertThat(start.y).isWithin(EPS).of(from.y)
        assertThat(start.radiusPx).isWithin(EPS).of(from.radiusPx)

        val home = back.poseAt(lostAt + RETURN_MS)
        assertThat(home.x).isWithin(EPS).of(CX)
        assertThat(home.y).isWithin(EPS).of(CY)
        assertThat(back.showsAngle(lostAt + RETURN_MS)).isTrue()
        assertThat(back.isAnimating(lostAt + RETURN_MS)).isFalse()
    }

    @Test
    fun `losing the target mid-flight returns too`() {
        val landing = RingGuidance().stepAt(START)
        val back = landing.stepAt(START + 200, clear = false, lost = true)
        assertThat(back.phase).isEqualTo(GuidancePhase.SEEKING)
        assertThat(back.returnFrom).isEqualTo(landing.poseAt(START + 200))
    }

    @Test
    fun `a settled ring stays settled while the target stays in view`() {
        val settled = RingGuidance().stepAt(START).stepAt(START + FLY_MS + PULSE_MS)
        assertThat(settled.stepAt(START + 10_000).phase).isEqualTo(GuidancePhase.SETTLED)
    }

    @Test
    fun `a ring with no target point stays in the centre`() {
        val landing = RingGuidance().stepAt(START)
        val pose = landing.pose(START + FLY_MS, CX, CY, null, DENSITY)
        assertThat(pose.x).isWithin(EPS).of(CX)
        assertThat(pose.y).isWithin(EPS).of(CY)
    }

    private companion object {
        const val CX = 500f
        const val CY = 1000f
        const val DENSITY = 2f
        const val START = 10_000L
        const val EPS = 0.01f
    }
}
