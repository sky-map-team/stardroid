/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.diagnostics

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.google.android.stardroid.R

/**
 * Hands a formatted diagnostics report to the user's mail client, addressed to the developers,
 * or to any app that accepts plain text.
 *
 * `ACTION_SENDTO` with a `mailto:` URI is the right intent here rather than the general share
 * sheet: it is meant for mail apps, and it pre-fills the recipient, so the user does not
 * have to know or type the address. The address is the one the app already publishes in the
 * help text and the one in `SECURITY.md`.
 *
 * **The subject and body go in the URI, not in intent extras.** Gmail's `ACTION_SENDTO`
 * handler silently drops `EXTRA_SUBJECT`/`EXTRA_TEXT` — verified on a Pixel 5 — and opens an
 * empty draft, which is worse than useless because it looks like it worked. `mailto:`'s own
 * `?subject=&body=` query is what every client honours. The extras are set only on the
 * `ACTION_SEND` alternate, where they are the only mechanism there is.
 *
 * The report lands in the composer as an **editable body**. That is the consent model: the user
 * sees exactly what would be sent — including their coordinates — and can trim it or abandon it.
 * The app never transmits anything itself.
 *
 * Always a chooser: non-mail apps can claim `mailto:` (issue 1209), and a lone match would open
 * with no way out. The plain-text `ACTION_SEND` rides along as an alternate intent, so there is
 * still somewhere to go with no mail client.
 */
object DiagnosticsShare {
    fun send(
        context: Context,
        subject: String,
        body: String,
    ) {
        val address = context.getString(R.string.support_email)
        val mail = Intent(Intent.ACTION_SENDTO, mailtoUri(address, subject, body))
        val share =
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
            }
        val chooser =
            Intent.createChooser(mail, subject).apply {
                putExtra(Intent.EXTRA_ALTERNATE_INTENTS, arrayOf(share))
            }
        try {
            context.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            // The system chooser should always exist; failing silently beats crashing the
            // diagnostics screen on a build that strips it.
        }
    }

    /**
     * `mailto:address?subject=…&body=…` with both fields percent-encoded, which is how the
     * newlines in the report survive the trip into the composer.
     */
    internal fun mailtoUri(
        address: String,
        subject: String,
        body: String,
    ): Uri =
        Uri.parse(
            "mailto:" + Uri.encode(address) +
                "?subject=" + Uri.encode(subject) +
                "&body=" + Uri.encode(body),
        )
}
