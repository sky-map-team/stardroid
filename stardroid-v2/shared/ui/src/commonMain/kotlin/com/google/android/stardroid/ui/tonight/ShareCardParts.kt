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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.ui.common.formattedStringResource
import com.google.android.stardroid.ui.objectinfo.PhaseDisc
import com.google.android.stardroid.ui.objectinfo.nameRes
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.app_name
import com.google.android.stardroid.ui.resources.ic_layer_meteor_showers
import com.google.android.stardroid.ui.resources.ic_layer_satellites
import com.google.android.stardroid.ui.resources.ic_moon
import com.google.android.stardroid.ui.resources.share_card_handle
import com.google.android.stardroid.ui.resources.share_card_moon_lit
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val TILE_ICON_SIZE = 48.dp

// A URL or handle stays left-to-right inside an RTL paragraph.
private fun TextStyle.ltr() = copy(textDirection = TextDirection.Ltr)

/** The Moon, then the card's own tiles, one equal slot each and left-aligned. */
@Composable
internal fun TileRow(
    tiles: List<ShareCardTile>,
    images: ShareCardImages,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(SHARE_TILE_SLOTS) { slot ->
            Box(Modifier.weight(1f)) {
                when (val tile = tiles.getOrNull(slot)) {
                    is ShareCardTile.Moon -> MoonTile(tile.moon)
                    is ShareCardTile.Other -> OtherTile(tile.tile, images)
                    null -> Unit
                }
            }
        }
    }
}

@Composable
private fun MoonTile(moon: TonightMoon) {
    Tile(
        stringResource(moon.phase.nameRes()),
        formattedStringResource(Res.string.share_card_moon_lit, moon.illuminationPercent),
    ) {
        PhaseDisc(
            moon.illuminationPercent / 100f,
            moon.waxing,
            moon.mirrored,
            Modifier.size(TILE_ICON_SIZE),
        )
    }
}

@Composable
private fun OtherTile(
    tile: ShareTile,
    images: ShareCardImages,
) {
    Tile(tile.name, tile.time) {
        val photo = tile.imageRef?.let { images.bitmaps[it] }
        if (tile.imageRef != null) {
            Box(Modifier.size(TILE_ICON_SIZE).clip(CircleShape).background(placeholder())) {
                photo?.let {
                    Image(
                        it,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(TILE_ICON_SIZE),
                    )
                }
            }
        } else {
            Glyph(
                when (tile.kind) {
                    ShareTileKind.SHOWER -> Res.drawable.ic_layer_meteor_showers
                    ShareTileKind.SATELLITE -> Res.drawable.ic_layer_satellites
                    ShareTileKind.ECLIPSE, ShareTileKind.PLANET -> Res.drawable.ic_moon
                },
            )
        }
    }
}

@Composable
private fun placeholder() = MaterialTheme.colorScheme.surfaceContainerHighest

@Composable
private fun Glyph(icon: DrawableResource) {
    Box(
        Modifier.size(TILE_ICON_SIZE).clip(CircleShape).background(placeholder()),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(26.dp))
    }
}

@Composable
private fun Tile(
    title: String,
    detail: String,
    icon: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        icon()
        Text(
            title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            detail,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** App icon and name on one side, the link and handle stacked on the other. */
@Composable
internal fun Footer(
    link: String,
    appIcon: (@Composable () -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        appIcon?.let { Box(Modifier.size(28.dp).clip(RoundedCornerShape(6.dp))) { it() } }
        Text(
            stringResource(Res.string.app_name),
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall,
        )
        Column(horizontalAlignment = Alignment.End) {
            Text(
                shareCardLinkLabel(link),
                style = MaterialTheme.typography.labelMedium.ltr(),
                color = colors.onSurface,
            )
            Text(
                stringResource(Res.string.share_card_handle),
                style = MaterialTheme.typography.labelSmall.ltr(),
                color = colors.onSurfaceVariant,
            )
        }
    }
}
