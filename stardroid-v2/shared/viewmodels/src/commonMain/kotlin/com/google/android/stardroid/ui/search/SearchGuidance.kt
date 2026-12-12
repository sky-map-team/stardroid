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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow

/** Where the search ring is in guiding to its target (search.md, "Go to"). */
enum class GuidancePhase {
    /** In the centre, pointing; also while flying back there. */
    SEEKING,

    /** Flying from the centre to the target. */
    LANDING,

    /** On the target, pulsing. */
    HELD,

    /** On the target and still: the search chip can compact. */
    SETTLED,
    ;

    val onTarget: Boolean get() = this == HELD || this == SETTLED
}

/** One frame of the ring, px: where it is drawn and how strongly. */
data class RingPose(
    val x: Float,
    val y: Float,
    val radiusPx: Float,
    val ringAlpha: Float,
    val arrowAlpha: Float,
    /** How far v1's four crosshair ticks have grown in, 0..1. */
    val ticks: Float,
)

/**
 * The ring's state machine, as the mockup's render() and frame() run it. The ring leaves the
 * centre once the target is clearly in view ([SearchGeometry.isClearlyInView]), and comes back
 * only once it is lost ([SearchGeometry.isLost]): the gap between the two is the hysteresis.
 * Times are the caller's frame clock, ms.
 */
data class RingGuidance(
    val phase: GuidancePhase = GuidancePhase.SEEKING,
    val departedAtMs: Long = 0L,
    // Where a take-off started when it interrupted a return, so the ring doesn't jump.
    val departFrom: RingPose? = null,
    val returnedAtMs: Long = 0L,
    // Null if the ring never left the centre.
    val returnFrom: RingPose? = null,
) {
    /** [pose] is the ring as drawn this frame: a take-off or return starts from it. */
    fun step(
        nowMs: Long,
        clearlyInView: Boolean,
        lost: Boolean,
        pose: RingPose,
    ): RingGuidance =
        when {
            phase == GuidancePhase.SEEKING ->
                if (clearlyInView) {
                    RingGuidance(
                        GuidancePhase.LANDING,
                        departedAtMs = nowMs,
                        departFrom = pose.takeIf { isReturning(nowMs) },
                    )
                } else {
                    this
                }
            lost -> RingGuidance(returnedAtMs = nowMs, returnFrom = pose)
            else -> copy(phase = phaseAfter(nowMs - departedAtMs))
        }

    /**
     * Whether the ring changes with time alone at [nowMs], so needs drawing every frame. Callers
     * pass the last step's time: the step that ends an animation is the one that stops the loop.
     */
    fun isAnimating(nowMs: Long): Boolean =
        phase == GuidancePhase.LANDING || phase == GuidancePhase.HELD || isReturning(nowMs)

    /** Whether the angle label shows: only with the ring at rest in the centre. */
    fun showsAngle(nowMs: Long): Boolean = phase == GuidancePhase.SEEKING && !isReturning(nowMs)

    /**
     * The ring at [nowMs], centred on ([centerX], [centerY]) while seeking, or flown to [target]
     * (its current screen point). [density] turns the dp sizes into px.
     */
    fun pose(
        nowMs: Long,
        centerX: Float,
        centerY: Float,
        target: ScreenPoint?,
        density: Float,
    ): RingPose {
        val ringR = RING_RADIUS_DP * density
        if (phase != GuidancePhase.SEEKING && target != null) {
            val t = nowMs - departedAtMs
            val p = easeInOut((t.toFloat() / FLY_MS).coerceIn(0f, 1f))
            val strength =
                when (phase) {
                    GuidancePhase.HELD -> heldAlpha(t - FLY_MS)
                    GuidancePhase.SETTLED -> SETTLED_ALPHA
                    else -> MOVING_ALPHA
                }
            val from = departFrom
            return RingPose(
                x = lerp(from?.x ?: centerX, target.xPx, p),
                y = lerp(from?.y ?: centerY, target.yPx, p),
                radiusPx = lerp(from?.radiusPx ?: ringR, HELD_RADIUS_DP * density, p),
                ringAlpha = strength,
                arrowAlpha = (1f - p * 2.5f).coerceAtLeast(0f),
                ticks = ((p - 0.6f) / 0.4f).coerceIn(0f, 1f),
            )
        }
        val from = returnFrom
        if (from != null && isReturning(nowMs)) {
            val p = easeOut((nowMs - returnedAtMs).toFloat() / RETURN_MS)
            return RingPose(
                x = lerp(from.x, centerX, p),
                y = lerp(from.y, centerY, p),
                radiusPx = lerp(from.radiusPx, ringR, p),
                ringAlpha = SEEKING_ALPHA,
                arrowAlpha = SEEKING_ALPHA * p,
                ticks = 0f,
            )
        }
        return RingPose(centerX, centerY, ringR, SEEKING_ALPHA, SEEKING_ALPHA, 0f)
    }

    private fun isReturning(nowMs: Long): Boolean =
        phase == GuidancePhase.SEEKING && returnFrom != null && nowMs - returnedAtMs < RETURN_MS

    companion object {
        const val RING_RADIUS_DP = 58f
        const val HELD_RADIUS_DP = 20f
        const val FLY_MS = 650L
        const val RETURN_MS = 420L

        /** How long the landed ring pulses before it holds still. */
        const val PULSE_MS = 2500L
        const val PULSE_PERIOD_MS = 1000f

        private const val SEEKING_ALPHA = 0.9f
        internal const val MOVING_ALPHA = 0.95f
        internal const val SETTLED_ALPHA = 0.8f

        // The mockup's 0.7–1.0 swing.
        private const val PULSE_DEPTH = 0.3f

        /**
         * The landed ring's pulse, [sinceLandingMs] in: it starts at its peak, where the flight
         * left it, and fades into the settled strength, so neither end pops (unlike the mockup).
         */
        private fun heldAlpha(sinceLandingMs: Long): Float {
            val u = (sinceLandingMs.toFloat() / PULSE_MS).coerceIn(0f, 1f)
            val dip = (1f - cos(2f * PI.toFloat() * sinceLandingMs / PULSE_PERIOD_MS)) / 2f
            return lerp(MOVING_ALPHA, SETTLED_ALPHA, u) * (1f - PULSE_DEPTH * (1f - u) * dip)
        }

        private fun phaseAfter(sinceDepartureMs: Long): GuidancePhase =
            when {
                sinceDepartureMs < FLY_MS -> GuidancePhase.LANDING
                sinceDepartureMs < FLY_MS + PULSE_MS -> GuidancePhase.HELD
                else -> GuidancePhase.SETTLED
            }

        private fun lerp(
            a: Float,
            b: Float,
            t: Float,
        ) = a + (b - a) * t

        private fun easeInOut(t: Float): Float =
            if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).pow(3) / 2f

        private fun easeOut(t: Float): Float = 1f - (1f - t.coerceIn(0f, 1f)).pow(3)
    }
}
