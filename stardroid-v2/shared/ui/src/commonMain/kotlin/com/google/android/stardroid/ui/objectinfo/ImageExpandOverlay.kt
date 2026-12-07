/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.objectinfo

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.google.android.stardroid.ui.common.formattedStringResource
import com.google.android.stardroid.ui.common.fullScreenDialogProperties
import com.google.android.stardroid.ui.common.rememberCelestialImage
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.object_info_image_credit
import com.google.android.stardroid.ui.resources.object_info_tap_to_close
import com.google.android.stardroid.ui.theme.NightPhotoTint
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

private val FEATHER = 48.dp

// Of the photo's displayed width or height, so a narrow landscape photo isn't mostly fade.
private const val FEATHER_FRACTION = 0.08f
private const val CREDIT_BACKGROUND_ALPHA = 0.75f

/**
 * v1's `ImageExpandDialogFragment` as a Compose dialog: the full-resolution photo on black,
 * with a tap-to-close hint that fades after two seconds. It opens filling the screen (see
 * [initialPhotoScale]); pinch zooms between fit and 8× fit and drags, and any photo edge inside
 * the screen is feathered into the black. A tap anywhere closes, as in v1. Rendered as a
 * [Dialog] so it stacks above the info card's own dialog window.
 */
@Composable
fun ImageExpandOverlay(
    imageRef: String,
    name: String,
    credit: String?,
    nightMode: Boolean,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties =
            fullScreenDialogProperties(),
    ) {
        val bitmap = rememberCelestialImage(imageRef)
        val imageSize = bitmap?.let { Size(it.width.toFloat(), it.height.toFloat()) }
        var hintVisible by remember { mutableStateOf(true) }
        LaunchedEffect(Unit) {
            // v1: the hint starts fading after two seconds.
            delay(2_000)
            hintVisible = false
        }
        val currentOnDismiss by rememberUpdatedState(onDismiss)
        // The IAU charts are white diagrams: feathering smears their paper grey, so their bars
        // take the paper's colour instead. Same test as the card's isChart.
        val chart = imageRef.startsWith("constellations/")
        val paper = if (nightMode) NightPhotoTint else Color.White
        // BoxWithConstraints so the opening scale is known on the first frame: measuring with
        // onSizeChanged would flash the photo at fit for a frame before it fills.
        BoxWithConstraints(
            Modifier.fillMaxSize().background(if (chart) paper else Color.Black),
        ) {
            val container = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
            // Reset only when the photo or the screen changes (load, rotation), never mid-zoom.
            var scale by remember(imageRef, imageSize, container) {
                mutableFloatStateOf(initialPhotoScale(container, imageSize))
            }
            var offset by remember(imageRef, imageSize, container) {
                mutableStateOf(Offset.Zero)
            }
            val transformState =
                rememberTransformableState { zoomChange, panChange, _ ->
                    scale = (scale * zoomChange).coerceIn(MIN_PHOTO_SCALE, MAX_PHOTO_SCALE)
                    val maxPan =
                        imageSize?.let { maxPhotoPan(container, it, scale) } ?: Offset.Zero
                    offset = clampPhotoPan(offset + panChange, maxPan)
                }
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        // pointerInput is outer and transformable inner: the Main pass runs
                        // inner-to-outer, so transformable consumes pan/pinch first and this tap
                        // detector — checking isConsumed — sees it before firing. Only dismiss on
                        // an unconsumed tap that never saw a second pointer (else lifting one
                        // finger mid-pinch would dismiss).
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var isMultiTouch = false
                            var up: PointerInputChange? = null
                            while (up == null) {
                                val event = awaitPointerEvent()
                                if (event.changes.any { it.isConsumed }) break
                                if (event.changes.size > 1) isMultiTouch = true
                                up = event.changes.firstOrNull { it.changedToUp() }
                            }
                            val slop = viewConfiguration.touchSlop
                            val isTap =
                                up != null &&
                                    (up.position - down.position).getDistance() < slop
                            if (isTap && !isMultiTouch) {
                                currentOnDismiss()
                            }
                        }
                    }.transformable(transformState),
            ) {
                if (bitmap != null && imageSize != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = name,
                        contentScale = ContentScale.Fit,
                        colorFilter =
                            if (nightMode) {
                                ColorFilter.tint(NightPhotoTint, BlendMode.Modulate)
                            } else {
                                null
                            },
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = offset.x
                                    translationY = offset.y
                                },
                    )
                    if (!chart) {
                        Canvas(Modifier.fillMaxSize()) {
                            featherPhotoEdges(displayedPhotoRect(size, imageSize, scale, offset))
                        }
                    }
                }
                credit?.let { CreditChip(it, Modifier.align(Alignment.TopEnd)) }
                AnimatedVisibility(
                    hintVisible,
                    exit = fadeOut(tween(500)),
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(16.dp),
                ) {
                    Text(
                        stringResource(Res.string.object_info_tap_to_close),
                        color =
                            when {
                                chart -> Color.Black
                                nightMode -> NightPhotoTint
                                else -> Color.White
                            },
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/** The small credit label the card's photo header used to carry. */
@Composable
private fun CreditChip(
    credit: String,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Text(
        formattedStringResource(Res.string.object_info_image_credit, credit),
        style = MaterialTheme.typography.labelSmall,
        color = colors.onSurfaceVariant,
        modifier =
            modifier
                .statusBarsPadding()
                // Android's fullscreen theme can hide the status bar, leaving a notch uncleared.
                .displayCutoutPadding()
                .padding(start = 48.dp, top = 12.dp, end = 12.dp)
                .background(
                    colors.surfaceContainerLowest.copy(alpha = CREDIT_BACKGROUND_ALPHA),
                    RoundedCornerShape(4.dp),
                ).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/**
 * Fades each edge of [photo] that lies inside the screen into the background. Black drawn over
 * the photo does the job of a mask because the background is black.
 */
private fun DrawScope.featherPhotoEdges(photo: Rect) {
    val across = minOf(FEATHER.toPx(), photo.width * FEATHER_FRACTION)
    val down = minOf(FEATHER.toPx(), photo.height * FEATHER_FRACTION)
    val visible = photo.intersect(Rect(Offset.Zero, size))
    if (visible.isEmpty) return

    fun fade(alpha: Float) = listOf(Color.Black.copy(alpha = alpha), Color.Transparent)

    edgeFeatherAlpha(photo.left, across).takeIf { it > 0f }?.let { alpha ->
        drawRect(
            Brush.horizontalGradient(fade(alpha), photo.left, photo.left + across),
            topLeft = Offset(photo.left, visible.top),
            size = Size(across, visible.height),
        )
    }
    edgeFeatherAlpha(size.width - photo.right, across).takeIf { it > 0f }?.let { alpha ->
        drawRect(
            Brush.horizontalGradient(fade(alpha), photo.right, photo.right - across),
            topLeft = Offset(photo.right - across, visible.top),
            size = Size(across, visible.height),
        )
    }
    edgeFeatherAlpha(photo.top, down).takeIf { it > 0f }?.let { alpha ->
        drawRect(
            Brush.verticalGradient(fade(alpha), photo.top, photo.top + down),
            topLeft = Offset(visible.left, photo.top),
            size = Size(visible.width, down),
        )
    }
    edgeFeatherAlpha(size.height - photo.bottom, down).takeIf { it > 0f }?.let { alpha ->
        drawRect(
            Brush.verticalGradient(fade(alpha), photo.bottom, photo.bottom - down),
            topLeft = Offset(visible.left, photo.bottom - down),
            size = Size(visible.width, down),
        )
    }
}
