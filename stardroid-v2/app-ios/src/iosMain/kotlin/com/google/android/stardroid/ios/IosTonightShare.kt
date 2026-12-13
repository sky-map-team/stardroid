/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ios

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.google.android.stardroid.ui.tonight.TonightShareAction
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.create
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIImage
import platform.UIKit.UIImagePNGRepresentation
import platform.UIKit.popoverPresentationController
import platform.posix.memcpy
import org.jetbrains.skia.Image as SkiaImage

/** The Tonight sheet's share action: the poster and invitation to UIActivityViewController. */
internal fun tonightShareAction(): TonightShareAction {
    val icon = appIconBytes()
    return TonightShareAction(
        link = shareLink(),
        appIcon =
            icon?.let { bytes ->
                {
                    val bitmap =
                        remember { SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap() }
                    Image(bitmap, contentDescription = null, modifier = Modifier.fillMaxSize())
                }
            },
        send = ::sharePng,
    )
}

@OptIn(ExperimentalForeignApi::class)
private fun sharePng(
    png: ByteArray,
    text: String,
) {
    val top = topViewController() ?: return
    val image = UIImage.imageWithData(png.toNSData()) ?: return
    val sheet = UIActivityViewController(listOf(image, text), null)
    // An iPad shows the sheet as a popover, which needs an anchor (see shareText).
    sheet.popoverPresentationController?.let { popover ->
        popover.sourceView = top.view
        popover.sourceRect =
            top.view.bounds.useContents { CGRectMake(size.width / 2, size.height / 2, 0.0, 0.0) }
        popover.permittedArrowDirections = 0uL
    }
    top.presentViewController(sheet, animated = true, completion = null)
}

// The largest icon the bundle names (CFBundleIcons), as PNG. Null if it can't be found, and the
// poster's footer then has no icon.
@OptIn(ExperimentalForeignApi::class)
private fun appIconBytes(): ByteArray? {
    val primary =
        (NSBundle.mainBundle.infoDictionary?.get("CFBundleIcons") as? Map<*, *>)
            ?.get("CFBundlePrimaryIcon") as? Map<*, *>
    val name = (primary?.get("CFBundleIconFiles") as? List<*>)?.lastOrNull() as? String
    val data = name?.let { UIImage.imageNamed(it) }?.let { UIImagePNGRepresentation(it) }
    return data?.let { d ->
        ByteArray(d.length.toInt()).also { bytes ->
            if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), d.bytes, d.length) }
        }
    }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun ByteArray.toNSData(): NSData =
    if (isEmpty()) {
        NSData()
    } else {
        usePinned { NSData.create(bytes = it.addressOf(0), length = size.convert()) }
    }
