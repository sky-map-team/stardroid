/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.ar_align_hint
import com.google.android.stardroid.ui.resources.ar_align_hint_dismiss
import org.jetbrains.compose.resources.stringResource

/** First use of through-camera mode: the align gesture can't be discovered by chance. */
@Composable
fun AlignHintBanner(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.End,
        modifier =
            modifier
                // Clear of the button columns on either side.
                .padding(horizontal = 96.dp)
                .background(Color.Black.copy(alpha = 0.8f), RoundedCornerShape(16.dp))
                .padding(start = 20.dp, top = 12.dp, end = 8.dp),
    ) {
        Text(
            stringResource(Res.string.ar_align_hint),
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(end = 12.dp),
        )
        TextButton(onClick = onDismiss) { Text(stringResource(Res.string.ar_align_hint_dismiss)) }
    }
}
