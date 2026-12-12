/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.search

import com.google.android.stardroid.catalog.NameMatch
import com.google.android.stardroid.catalog.NameNormalizer

/** Which part of a name a query matched, for the bold on a result row. */
object SearchMatch {
    // The characters NameNormalizer keeps: the words the catalog search indexes.
    private val WORD = Regex("[\\p{L}\\p{M}\\p{Nd}\\p{Nl}\\p{No}]+")

    /**
     * The spans of [text] that [query] matched, as the catalog matches ([NameMatch]): each query
     * word as the start of a word, or failing that the query with spaces dropped, from the start
     * of the name or inside it ("geuse" in Betelgeuse). Case and accents are ignored. Sorted,
     * and never overlapping.
     */
    fun ranges(
        text: String,
        query: String,
    ): List<IntRange> {
        val normalizedQuery = NameNormalizer.normalize(query)
        if (normalizedQuery.isEmpty()) return emptyList()
        return when (NameMatch.of(NameNormalizer.normalize(text), normalizedQuery)) {
            NameMatch.JOINED_EXACT, NameMatch.JOINED_PREFIX, NameMatch.SUBSTRING ->
                joinedRanges(text, NameMatch.joined(normalizedQuery))
            // No match at all (a did-you-mean guess) still bolds any word it starts.
            else -> wordStartRanges(text, normalizedQuery.split(' '))
        }
    }

    private fun wordStartRanges(
        text: String,
        tokens: List<String>,
    ): List<IntRange> =
        WORD
            .findAll(text)
            .mapNotNull { word ->
                tokens
                    .mapNotNull { matchedLength(word.value, it) }
                    .maxOrNull()
                    ?.let { word.range.first until word.range.first + it }
            }.toList()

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

    /**
     * Where [joinedQuery] first sits in [text]'s words run together: one span per word it
     * covers, so the gaps stay plain.
     */
    private fun joinedRanges(
        text: String,
        joinedQuery: String,
    ): List<IntRange> {
        val words = WORD.findAll(text).toList()
        // For each word, how many normalized characters each of its prefixes spells.
        val spelled =
            words.map { word ->
                IntArray(word.value.length + 1) {
                    NameNormalizer.normalize(word.value.substring(0, it)).length
                }
            }
        val joinedName = words.joinToString("") { NameNormalizer.normalize(it.value) }
        val start = joinedName.indexOf(joinedQuery)
        if (start < 0) return emptyList()
        val end = start + joinedQuery.length
        val ranges = mutableListOf<IntRange>()
        var offset = 0
        for ((word, counts) in words.zip(spelled)) {
            val length = counts.last()
            val from = maxOf(start - offset, 0)
            val to = minOf(end - offset, length)
            if (from < to) {
                // First character that spells position `from`; last that is needed for `to`,
                // plus any marks after it, which spell nothing on their own.
                val first = counts.indexOfLast { it <= from }
                var last = counts.indexOfFirst { it >= to }
                while (last < counts.lastIndex && counts[last + 1] == counts[last]) last++
                ranges += word.range.first + first until word.range.first + last
            }
            offset += length
        }
        return ranges
    }
}
