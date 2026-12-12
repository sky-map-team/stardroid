/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.search

import com.google.android.stardroid.catalog.NameNormalizer

/** Which part of a name a query matched, for the bold on a result row. */
object SearchMatch {
    // The characters NameNormalizer keeps: the words the catalog search indexes.
    private val WORD = Regex("[\\p{L}\\p{M}\\p{Nd}\\p{Nl}\\p{No}]+")

    /**
     * The spans of [text] that [query] matched, as the catalog matches: each query word is the
     * start of a word, ignoring case and accents. Sorted, and never overlapping.
     */
    fun ranges(
        text: String,
        query: String,
    ): List<IntRange> {
        val tokens = NameNormalizer.normalize(query).split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()
        return WORD
            .findAll(text)
            .mapNotNull { word ->
                tokens
                    .mapNotNull { matchedLength(word.value, it) }
                    .maxOrNull()
                    ?.let { word.range.first until word.range.first + it }
            }.toList()
    }

    /** How many characters of [word] it takes to spell [token], or null if it doesn't start so. */
    private fun matchedLength(
        word: String,
        token: String,
    ): Int? {
        if (!NameNormalizer.normalize(word).startsWith(token)) return null
        // Normalizing can drop characters (accents decompose and lose their marks), so find
        // the shortest prefix that spells the token rather than assuming the same length.
        for (length in 1..word.length) {
            if (NameNormalizer.normalize(word.substring(0, length)).length >= token.length) {
                return length
            }
        }
        return word.length
    }
}
