/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.common

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.test.espresso.Espresso

/** Leaves the open dialog without choosing: system back here. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.dismissDialog() {
    waitForIdle()
    Espresso.pressBack()
}
