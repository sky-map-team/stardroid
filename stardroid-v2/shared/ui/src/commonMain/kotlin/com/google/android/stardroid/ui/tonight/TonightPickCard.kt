/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.catalog.Equipment
import com.google.android.stardroid.ui.common.formattedStringResource
import com.google.android.stardroid.ui.common.rememberCelestialImage
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.tonight_equipment_binoculars
import com.google.android.stardroid.ui.resources.tonight_equipment_naked_eye
import com.google.android.stardroid.ui.resources.tonight_equipment_telescope
import com.google.android.stardroid.ui.resources.tonight_find
import com.google.android.stardroid.ui.resources.tonight_pick_algol
import com.google.android.stardroid.ui.resources.tonight_pick_best
import com.google.android.stardroid.ui.resources.tonight_pick_bright_moon
import com.google.android.stardroid.ui.resources.tonight_pick_heading
import com.google.android.stardroid.ui.resources.tonight_pick_more
import com.google.android.stardroid.ui.resources.tonight_pick_near_moon
import com.google.android.stardroid.ui.resources.tonight_pick_no_location
import com.google.android.stardroid.ui.resources.tonight_pick_radiant
import com.google.android.stardroid.ui.resources.tonight_pick_where
import com.google.android.stardroid.ui.resources.tonight_pick_where_now
import com.google.android.stardroid.ui.theme.nightPhotoFilter
import org.jetbrains.compose.resources.stringResource

private const val CREDIT_BACKGROUND_ALPHA = 0.7f

// A card's text and buttons with a three-line note and no reason chip, as measured: other cards
// move Coming up a little when the pick arrives, but the image and everything above stay put.
private val PLACEHOLDER_BODY_HEIGHT = 206.dp

// The bundled photos are portrait; a 16:9 crop just above the middle keeps the object in frame.
private const val IMAGE_ASPECT = 16f / 9f
private val IMAGE_ALIGNMENT = BiasAlignment(0f, -0.2f)

/** "Tonight's pick" (D151 §6.6): the heading and its card, or the line asking for a location. */
@Composable
internal fun PickSection(
    pick: PickState,
    nightMode: Boolean,
    onOpenObject: (String) -> Unit,
    onFind: (String) -> Unit,
    onSetLocation: () -> Unit,
) {
    Text(
        stringResource(Res.string.tonight_pick_heading),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    when (pick) {
        PickState.NoLocation ->
            Text(
                stringResource(Res.string.tonight_pick_no_location),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clickable(role = Role.Button, onClick = onSetLocation)
                        .padding(vertical = 12.dp),
            )
        PickState.Loading -> PickPlaceholder()
        is PickState.Card -> PickCard(pick, nightMode, onOpenObject, onFind)
    }
}

/** The card's space, empty, while the pick is worked out: the rest of the sheet doesn't move. */
@Composable
private fun PickPlaceholder() {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceContainer),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(IMAGE_ASPECT)
                .background(colors.surfaceContainerLowest),
        )
        Spacer(Modifier.height(PLACEHOLDER_BODY_HEIGHT))
    }
}

@Composable
private fun PickCard(
    card: PickState.Card,
    nightMode: Boolean,
    onOpenObject: (String) -> Unit,
    onFind: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceContainer),
    ) {
        PickImage(card, nightMode) { onOpenObject(card.objectId) }
        Column(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    card.name,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f, fill = true).padding(end = 8.dp),
                )
                EquipmentChip(card.equipment)
            }
            Text(
                if (card.upNow) {
                    formattedStringResource(
                        Res.string.tonight_pick_where_now,
                        card.direction,
                        card.best,
                    )
                } else {
                    formattedStringResource(
                        Res.string.tonight_pick_where,
                        card.direction,
                        card.from,
                        card.best,
                    )
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            card.note?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            card.reason?.let { ReasonChip(it) }
            Row(
                Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { onFind(card.objectId) },
                    modifier = Modifier.heightIn(min = 44.dp),
                ) {
                    Icon(FindIcon, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(Res.string.tonight_find))
                }
                TextButton(
                    onClick = { onOpenObject(card.objectId) },
                    modifier = Modifier.heightIn(min = 44.dp),
                ) {
                    Text(stringResource(Res.string.tonight_pick_more))
                }
            }
        }
    }
}

/**
 * The photo with its credit, which shows even while the photo loads or if it fails: several
 * pictures are CC BY or CC BY-SA and must be credited wherever they appear.
 */
@Composable
private fun PickImage(
    card: PickState.Card,
    nightMode: Boolean,
    onTap: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val bitmap = rememberCelestialImage(card.imageRef)
    val moreLabel = stringResource(Res.string.tonight_pick_more)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(IMAGE_ASPECT)
            .background(colors.surfaceContainerLowest)
            .clickable(onClickLabel = moreLabel, role = Role.Button, onClick = onTap),
    ) {
        bitmap?.let {
            Image(
                bitmap = it,
                contentDescription = card.name,
                contentScale = ContentScale.Crop,
                alignment = IMAGE_ALIGNMENT,
                colorFilter = nightPhotoFilter(nightMode),
                modifier = Modifier.matchParentSize(),
            )
        }
        card.credit?.let {
            Text(
                it,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurface,
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(start = 8.dp, end = 8.dp, bottom = 6.dp)
                        .background(
                            colors.surfaceContainerLowest.copy(alpha = CREDIT_BACKGROUND_ALPHA),
                            RoundedCornerShape(4.dp),
                        ).padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun EquipmentChip(equipment: Equipment) {
    val (icon, label) =
        when (equipment) {
            Equipment.NAKED_EYE -> NakedEyeIcon to Res.string.tonight_equipment_naked_eye
            Equipment.BINOCULARS -> BinocularsIcon to Res.string.tonight_equipment_binoculars
            Equipment.TELESCOPE -> TelescopeIcon to Res.string.tonight_equipment_telescope
        }
    Chip(
        icon,
        stringResource(label),
        MaterialTheme.colorScheme.secondaryContainer,
        MaterialTheme.colorScheme.onSecondaryContainer,
    )
}

@Composable
private fun ReasonChip(reason: PickChip) {
    val colors = MaterialTheme.colorScheme
    val text =
        when (reason) {
            is PickChip.AlgolMinimum ->
                formattedStringResource(Res.string.tonight_pick_algol, reason.time)
            is PickChip.ShowerRadiant ->
                formattedStringResource(Res.string.tonight_pick_radiant, reason.shower)
            PickChip.NearMoon -> stringResource(Res.string.tonight_pick_near_moon)
            PickChip.AtItsBest -> stringResource(Res.string.tonight_pick_best)
            PickChip.BrightMoon -> stringResource(Res.string.tonight_pick_bright_moon)
        }
    if (reason == PickChip.BrightMoon) {
        Chip(BrightMoonIcon, text, colors.surfaceContainerHighest, colors.onSurface)
    } else {
        Chip(StarIcon, text, colors.tertiaryContainer, colors.onTertiaryContainer)
    }
}

@Composable
private fun Chip(
    icon: ImageVector,
    text: String,
    background: Color,
    content: Color,
) {
    Row(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(background)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, Modifier.size(14.dp), tint = content)
        Text(text, style = MaterialTheme.typography.labelMedium, color = content)
    }
}
