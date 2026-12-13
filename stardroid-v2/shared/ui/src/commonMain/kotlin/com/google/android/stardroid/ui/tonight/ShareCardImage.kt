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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.ui.common.formattedStringResource
import com.google.android.stardroid.ui.common.rememberCelestialImage
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.moon
import com.google.android.stardroid.ui.resources.share_card_description
import com.google.android.stardroid.ui.resources.share_card_next
import com.google.android.stardroid.ui.resources.tonight_dark_span
import com.google.android.stardroid.ui.resources.tonight_header_dark
import com.google.android.stardroid.ui.resources.tonight_header_sunset
import com.google.android.stardroid.ui.resources.tonight_sheet_title
import com.google.android.stardroid.ui.theme.SkyMapTheme
import org.jetbrains.compose.resources.stringResource

/**
 * The poster's fixed size: 360 x 450 dp at a density of 3 is 1080 x 1350 px, whatever the
 * window, display density or font scale the host composes it under.
 */
private val CARD_WIDTH = 360.dp
private val CARD_HEIGHT = 450.dp
private const val CARD_DENSITY = 3f

private val HERO_ALIGNMENT = BiasAlignment(0f, -0.2f)

/**
 * The bundled photos the poster draws, by `imageRef`. [ready] is true once every photo the
 * poster asked for has loaded, so an off-screen renderer knows when to capture. A photo that
 * cannot be decoded never arrives; the caller should time out.
 */
class ShareCardImages(
    val bitmaps: Map<String, ImageBitmap>,
    val ready: Boolean,
)

/** Loads [refs] (see [shareCardImageRefs]) as the poster's photos. */
@Composable
fun rememberShareCardImages(refs: List<String>): ShareCardImages {
    val loaded = mutableMapOf<String, ImageBitmap>()
    refs.forEach { ref -> key(ref) { rememberCelestialImage(ref)?.let { loaded[ref] = it } } }
    return ShareCardImages(loaded, ready = loaded.size == refs.size)
}

/** The photos [ShareCardImage] will draw for [state]; empty without share data. */
fun shareCardImageRefs(state: TonightState): List<String> =
    shareCardPlan(state)?.imageRefs.orEmpty()

/**
 * The Tonight share poster (share-object-card.md section 9a): 1080 x 1350 px in the normal
 * palette, never the night one. It draws nothing without [TonightState.share]. [link] is the
 * localized home link; [appIcon] draws the app's icon in a square slot (none if null), as shared/ has no
 * launcher art of its own. Every `Row` follows the layout direction, so it mirrors under RTL.
 */
@Composable
fun ShareCardImage(
    state: TonightState,
    link: String,
    images: ShareCardImages,
    appIcon: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val plan = shareCardPlan(state) ?: return
    CompositionLocalProvider(LocalDensity provides Density(CARD_DENSITY, fontScale = 1f)) {
        SkyMapTheme(nightMode = false) {
            // The host may be a night-mode sheet; the theme swaps colours but not the inherited
            // content colour, which Text without an explicit colour reads.
            CompositionLocalProvider(
                LocalContentColor provides MaterialTheme.colorScheme.onSurface,
            ) {
                val description =
                    formattedStringResource(Res.string.share_card_description, plan.share.date)
                Column(
                    modifier
                        .size(CARD_WIDTH, CARD_HEIGHT)
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .semantics(mergeDescendants = true) { contentDescription = description },
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Title(plan.share.date)
                    plan.header?.let { NightWindow(it) }
                    Hero(plan.hero, images, Modifier.weight(1f))
                    TileRow(plan.tiles, images)
                    plan.next?.let { Next(it) }
                    Footer(link, appIcon)
                }
            }
        }
    }
}

@Composable
private fun Title(date: String) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            stringResource(Res.string.tonight_sheet_title),
            Modifier.alignByBaseline().weight(1f, fill = false).padding(end = 8.dp),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            date,
            Modifier.alignByBaseline(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// Sunset and the dark span only: with a 12-hour clock the sunrise would not fit beside them.
@Composable
private fun NightWindow(header: TonightHeader) {
    val colors = MaterialTheme.colorScheme
    val dark = header.dark
    if (header.sunset != null || dark != null) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            header.sunset?.let {
                HeaderItem(SunsetIcon, colors.primary, it, Res.string.tonight_header_sunset)
            }
            dark?.let {
                HeaderItem(
                    DarkSkyIcon,
                    colors.secondary,
                    formattedStringResource(Res.string.tonight_dark_span, it.start, it.end),
                    Res.string.tonight_header_dark,
                )
            }
        }
    }
    header.kind.noteRes()?.let {
        Text(
            stringResource(it),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}

/** The photo, filling the height the rest leaves, with its credit; then the name and chips. */
@Composable
private fun Hero(
    hero: ShareHero,
    images: ShareCardImages,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val card = (hero as? ShareHero.Pick)?.card
    val name =
        when (hero) {
            is ShareHero.Pick -> hero.card.name
            is ShareHero.Planet -> hero.tile.name
            ShareHero.Moon -> stringResource(Res.string.moon)
        }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceContainerLowest),
        ) {
            images.bitmaps[hero.imageRef]?.let {
                Image(
                    bitmap = it,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    alignment = HERO_ALIGNMENT,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            card?.credit?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .background(
                                colors.surfaceContainerLowest.copy(alpha = 0.7f),
                                RoundedCornerShape(4.dp),
                            ).padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                name,
                Modifier.weight(1f).padding(end = 8.dp),
                style = MaterialTheme.typography.titleLarge,
            )
            card?.let { EquipmentChip(it.equipment) }
        }
        card?.reason?.let { ReasonChip(it) }
    }
}

@Composable
private fun Next(row: ComingUpRow) {
    Text(
        formattedStringResource(Res.string.share_card_next, comingUpName(row), row.date),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
