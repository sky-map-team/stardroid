/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.common

/** Apple's App Review rejects links to outside donation pages, so iOS hides them for now. */
internal expect val donationLinksAllowed: Boolean

/** The Buy Me a Coffee page, tagged with where in the app the tap came from. */
internal fun bmacUrl(campaign: String): String =
    "https://buymeacoffee.com/skymapdevs?utm_source=skymap&utm_medium=app&utm_campaign=$campaign"
