/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.common

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey

/** Leaves the open dialog without choosing: Escape here, which stands in for back. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.dismissDialog() {
    onNode(isDialog()).performKeyInput { pressKey(Key.Escape) }
}
