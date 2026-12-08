/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import com.google.android.stardroid.catalog.Equipment
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.tonight_equipment_binoculars
import com.google.android.stardroid.ui.resources.tonight_equipment_naked_eye
import com.google.android.stardroid.ui.resources.tonight_equipment_telescope
import kotlin.test.Test
import kotlin.test.assertEquals

class EquipmentGlyphTest {
    @Test
    fun `each equipment gets its own icon and name`() {
        assertEquals(
            EquipmentGlyph(NakedEyeIcon, Res.string.tonight_equipment_naked_eye),
            equipmentGlyph(Equipment.NAKED_EYE),
        )
        assertEquals(
            EquipmentGlyph(BinocularsIcon, Res.string.tonight_equipment_binoculars),
            equipmentGlyph(Equipment.BINOCULARS),
        )
        assertEquals(
            EquipmentGlyph(TelescopeIcon, Res.string.tonight_equipment_telescope),
            equipmentGlyph(Equipment.TELESCOPE),
        )
    }

    @Test
    fun `a note shows the equipment the pool gives the object`() {
        assertEquals(BinocularsIcon, observingNoteGlyph(Equipment.BINOCULARS).icon)
        assertEquals(TelescopeIcon, observingNoteGlyph(Equipment.TELESCOPE).icon)
    }

    @Test
    fun `a note without equipment falls back to the eye`() {
        assertEquals(equipmentGlyph(Equipment.NAKED_EYE), observingNoteGlyph(null))
    }
}
