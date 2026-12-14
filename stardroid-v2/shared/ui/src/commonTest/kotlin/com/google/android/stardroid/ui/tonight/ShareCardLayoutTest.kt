/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import com.google.android.stardroid.astronomy.LunarPhase
import com.google.android.stardroid.catalog.Equipment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class ShareCardLayoutTest {
    private val moon = TonightMoon(LunarPhase.WAXING_CRESCENT, 42, waxing = true, mirrored = false)

    private fun tile(
        kind: ShareTileKind,
        id: String,
        imageRef: String? = null,
    ) = ShareTile(kind, id, "19:04", id, imageRef)

    private fun card(
        id: String = "pleiades",
        reason: PickChip? = PickChip.AtItsBest,
    ) = PickState.Card(
        objectId = id,
        name = id,
        imageRef = "dso/$id.webp",
        credit = "NASA",
        equipment = Equipment.NAKED_EYE,
        direction = "East",
        from = "21:00",
        best = "23:00",
        upNow = false,
        note = "An observing note",
        reason = reason,
    )

    private fun state(
        tiles: List<ShareTile> = emptyList(),
        pick: PickState? = null,
        next: ComingUpRow? = null,
        share: Boolean = true,
    ) = TonightState(
        date = "13 Dec",
        window = null,
        header = null,
        timeline = null,
        timelineLabels = null,
        notices = emptyList(),
        rows = emptyList(),
        pick = pick,
        comingUp = emptyList(),
        share = if (share) TonightShareCard("Sat 13 Dec 2026", moon, tiles, next) else null,
    )

    @Test
    fun `the pick is the hero when there is one`() {
        val hero = shareHero(card(), listOf(tile(ShareTileKind.PLANET, "jupiter", "p/j.webp")))
        assertIs<ShareHero.Pick>(hero)
        assertEquals("dso/pleiades.webp", hero.imageRef)
    }

    @Test
    fun `without a pick the top planet with a photo is the hero`() {
        val tiles =
            listOf(
                tile(ShareTileKind.SATELLITE, "iss"),
                tile(ShareTileKind.PLANET, "venus"),
                tile(ShareTileKind.PLANET, "jupiter", "planets/jupiter.webp"),
                tile(ShareTileKind.PLANET, "saturn", "planets/saturn.webp"),
            )
        val hero = shareHero(null, tiles)
        assertIs<ShareHero.Planet>(hero)
        assertEquals("planets/jupiter.webp", hero.imageRef)
    }

    @Test
    fun `a loading or location-less pick falls back like no pick`() {
        val tiles = listOf(tile(ShareTileKind.PLANET, "mars", "planets/mars.webp"))
        assertIs<ShareHero.Planet>(shareHero(PickState.Loading, tiles))
        assertEquals(ShareHero.Moon, shareHero(PickState.NoLocation, emptyList()))
    }

    @Test
    fun `with no pick and no planet the Moon is the hero`() {
        val hero = shareHero(null, listOf(tile(ShareTileKind.SHOWER, "geminids")))
        assertEquals(ShareHero.Moon, hero)
        assertEquals("planets/moon_lroc.webp", hero.imageRef)
    }

    @Test
    fun `the Moon tile comes first and the card's tiles follow in order`() {
        val plan =
            checkNotNull(
                shareCardPlan(
                    state(
                        listOf(
                            tile(ShareTileKind.SATELLITE, "iss"),
                            tile(ShareTileKind.PLANET, "jupiter", "j"),
                            tile(ShareTileKind.SHOWER, "geminids"),
                        ),
                    ),
                ),
            )
        assertEquals(4, plan.tiles.size)
        assertEquals(ShareCardTile.Moon(moon), plan.tiles[0])
        assertEquals(
            listOf("iss", "jupiter", "geminids"),
            plan.tiles.drop(1).map { (it as ShareCardTile.Other).tile.name },
        )
    }

    @Test
    fun `never more than four tiles`() {
        val many = List(6) { tile(ShareTileKind.PLANET, "p$it") }
        assertEquals(SHARE_TILE_SLOTS, checkNotNull(shareCardPlan(state(many))).tiles.size)
    }

    @Test
    fun `a night with no highlights still has the Moon tile`() {
        val plan = checkNotNull(shareCardPlan(state()))
        assertEquals(listOf<ShareCardTile>(ShareCardTile.Moon(moon)), plan.tiles)
    }

    @Test
    fun `next shows only when the share data carries it`() {
        val row =
            ComingUpRow(
                ComingUpKind.NEW_MOON,
                "",
                "14 Dec",
                1,
                darkSkies = true,
                dot = com.google.android.stardroid.surfaces.HighlightDot.DIM,
                targetId = "moon",
            )
        assertEquals(row, checkNotNull(shareCardPlan(state(next = row))).next)
        assertNull(checkNotNull(shareCardPlan(state())).next)
    }

    @Test
    fun `no share data means no poster`() {
        assertNull(shareCardPlan(state(share = false)))
    }

    @Test
    fun `the photos to wait for are the hero and the tile photos without repeats`() {
        val tiles =
            listOf(
                tile(ShareTileKind.PLANET, "jupiter", "planets/jupiter.webp"),
                tile(ShareTileKind.PLANET, "saturn", "planets/saturn.webp"),
                tile(ShareTileKind.SATELLITE, "iss"),
            )
        val plan = checkNotNull(shareCardPlan(state(tiles)))
        assertEquals(listOf("planets/jupiter.webp", "planets/saturn.webp"), plan.imageRefs)
        assertEquals(
            listOf("dso/pleiades.webp", "planets/jupiter.webp", "planets/saturn.webp"),
            checkNotNull(shareCardPlan(state(tiles, pick = card()))).imageRefs,
        )
        assertEquals(
            listOf("planets/moon_lroc.webp"),
            checkNotNull(shareCardPlan(state())).imageRefs,
        )
    }

    @Test
    fun `the link prints without its scheme`() {
        assertEquals("getskymap.app", shareCardLinkLabel("https://getskymap.app"))
        assertEquals("getskymap.app/es", shareCardLinkLabel("https://getskymap.app/es"))
    }
}
