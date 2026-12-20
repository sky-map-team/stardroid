/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.startup

private const val PART_LIMIT = 100L

/**
 * A rising startup-gate key from a marketing version: "2.6.0" is 20600.
 *
 * iOS build numbers restart with every release, so two releases can share one and the What's
 * New gate (`seen != current`) skips it. The version string only moves forward. Returns null
 * unless it is plain digits as `major.minor[.patch]`, which is all Apple allows.
 */
fun marketingVersionKey(version: String?): Long? {
    val parts =
        version?.trim()?.split('.')?.map { part ->
            if (part.isEmpty() || part.any { it !in '0'..'9' }) return null
            part.toLongOrNull() ?: return null
        } ?: return null
    if (parts.size !in 2..3) return null
    val (major, minor, patch) = parts + List(3 - parts.size) { 0L }
    if (minor >= PART_LIMIT || patch >= PART_LIMIT) return null
    return (major * PART_LIMIT + minor) * PART_LIMIT + patch
}
