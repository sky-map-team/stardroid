/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import androidx.compose.ui.graphics.vector.ImageVector
import com.google.android.stardroid.catalog.Equipment
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.tonight_equipment_binoculars
import com.google.android.stardroid.ui.resources.tonight_equipment_naked_eye
import com.google.android.stardroid.ui.resources.tonight_equipment_telescope
import org.jetbrains.compose.resources.StringResource

/** An equipment's icon and name: the pick's chip and the info card's note (D151n). */
internal data class EquipmentGlyph(
    val icon: ImageVector,
    val label: StringResource,
)

internal fun equipmentGlyph(equipment: Equipment): EquipmentGlyph =
    when (equipment) {
        Equipment.NAKED_EYE -> EquipmentGlyph(NakedEyeIcon, Res.string.tonight_equipment_naked_eye)
        Equipment.BINOCULARS ->
            EquipmentGlyph(BinocularsIcon, Res.string.tonight_equipment_binoculars)
        Equipment.TELESCOPE -> EquipmentGlyph(TelescopeIcon, Res.string.tonight_equipment_telescope)
    }

/** A note on a card outside the pick pool has no equipment; what it describes is by eye. */
internal fun observingNoteGlyph(equipment: Equipment?): EquipmentGlyph =
    equipmentGlyph(equipment ?: Equipment.NAKED_EYE)
