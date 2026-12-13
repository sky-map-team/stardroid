/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

/** The Moon's bundled photo: the hero of last resort on a night with no pick and no planet. */
internal const val MOON_IMAGE_REF = "planets/moon_lroc.webp"

/** What the poster's big photo shows (share-object-card.md section 9a, item 3). */
internal sealed interface ShareHero {
    val imageRef: String

    data class Pick(
        val card: PickState.Card,
    ) : ShareHero {
        override val imageRef get() = card.imageRef
    }

    /** No pick: the top planet's photo. */
    data class Planet(
        val tile: ShareTile,
    ) : ShareHero {
        override val imageRef get() = checkNotNull(tile.imageRef)
    }

    data object Moon : ShareHero {
        override val imageRef = MOON_IMAGE_REF
    }
}

/** The pick if there is one, else the first planet tile with a photo, else the Moon. */
internal fun shareHero(
    pick: PickState?,
    tiles: List<ShareTile>,
): ShareHero {
    if (pick is PickState.Card) return ShareHero.Pick(pick)
    val planet = tiles.firstOrNull { it.kind == ShareTileKind.PLANET && it.imageRef != null }
    return if (planet != null) ShareHero.Planet(planet) else ShareHero.Moon
}

/** One slot in the tile row: the Moon always, then the card's own tiles. */
internal sealed interface ShareCardTile {
    data class Moon(
        val moon: TonightMoon,
    ) : ShareCardTile

    data class Other(
        val tile: ShareTile,
    ) : ShareCardTile
}

internal const val SHARE_TILE_SLOTS = SHARE_EXTRA_TILES + 1

/** Everything the poster draws, decided and ready to lay out. */
internal data class ShareCardPlan(
    val share: TonightShareCard,
    val header: TonightHeader?,
    val hero: ShareHero,
    val tiles: List<ShareCardTile>,
    /** Set only when the card has room (a dull night or fewer than two tiles). */
    val next: ComingUpRow?,
) {
    /** Every bundled photo the poster needs, without repeats. */
    val imageRefs: List<String> =
        (listOf(hero.imageRef) + tiles.mapNotNull { (it as? ShareCardTile.Other)?.tile?.imageRef })
            .distinct()
}

/** The plan for [state], or null when it has no share data (no location). */
internal fun shareCardPlan(state: TonightState): ShareCardPlan? {
    val share = state.share ?: return null
    val others = share.tiles.take(SHARE_EXTRA_TILES)
    return ShareCardPlan(
        share = share,
        header = state.header,
        hero = shareHero(state.pick, others),
        tiles = listOf(ShareCardTile.Moon(share.moon)) + others.map { ShareCardTile.Other(it) },
        next = share.next,
    )
}

/** The link as printed: without the scheme, as the sketch shows it. */
internal fun shareCardLinkLabel(link: String): String = link.removePrefix("https://")
