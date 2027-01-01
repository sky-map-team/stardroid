/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.map

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.google.android.stardroid.camera.SkyCameraPreview
import com.google.android.stardroid.share.ShareLayouts

/** State that must survive activity recreation; [SkyCameraPreview] itself does not. */
class ArCaptureViewModel : ViewModel() {
    // Night by default; takeStill falls back to auto where the device has no night mode.
    var stillMode by mutableStateOf(SkyCameraPreview.StillMode.NIGHT)

    // TODO(ar-debug-stamp): temporary, with the share stamp. On by default; MapRoute only
    // honours it where the stamp is available (debug builds or the beta flag).
    var debugStamp by mutableStateOf(true)

    // One shot at a time: further taps would queue a capture and a share sheet each.
    var capturing by mutableStateOf(false)

    // Never recycled here: the layout sheet may still be drawing them (see SkyShare).
    var shareLayouts by mutableStateOf<ShareLayouts?>(null)

    // Whether shareLayouts carry the debug stamp, which is what makes them worth sending us.
    var stamped by mutableStateOf(false)
}
