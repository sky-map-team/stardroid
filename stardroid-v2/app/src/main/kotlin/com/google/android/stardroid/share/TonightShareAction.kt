/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.share

import android.content.Context
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.google.android.stardroid.ui.tonight.TonightShareAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.IOException

/** The Tonight sheet's share action: the shared poster out through [SkyShare]'s FileProvider. */
fun tonightShareAction(
    context: Context,
    scope: CoroutineScope,
): TonightShareAction =
    TonightShareAction(
        link = SkyShare.siteLink(context),
        appIcon = {
            // The launcher icon, as SkyShare's footer draws it.
            val icon =
                remember {
                    context.packageManager
                        .getApplicationIcon(context.packageName)
                        .toBitmap()
                        .asImageBitmap()
                }
            Image(icon, contentDescription = null, modifier = Modifier.fillMaxSize())
        },
        send = { png, text ->
            scope.launch {
                try {
                    SkyShare.sendPng(context, png, text)
                } catch (e: IOException) {
                    Log.w("TonightShare", "Could not write the share image", e)
                }
            }
        },
    )
