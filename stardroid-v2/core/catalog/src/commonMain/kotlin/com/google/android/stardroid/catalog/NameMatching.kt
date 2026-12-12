/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.catalog

/**
 * How a catalog name matches a search query, best first: search ranks every hit by this before
 * anything else, so prefix and word-start matches always lead. Both arguments are
 * [NameNormalizer] output.
 */
enum class NameMatch {
    /** The whole name ("mars" for Mars). */
    EXACT,

    /** The name starts with the query ("bet" for Betelgeuse). */
    NAME_PREFIX,

    /** Every query word starts some word of the name ("andr gal" for Andromeda Galaxy). */
    WORD_PREFIX,

    /** The same once spaces are dropped from both ("ton618" for TON 618). */
    JOINED_EXACT,

    /** The name starts with the query once spaces are dropped ("ngc22" for NGC 224). */
    JOINED_PREFIX,

    /** The query sits inside the name once spaces are dropped ("geuse" for Betelgeuse). */
    SUBSTRING,
    ;

    companion object {
        /**
         * The shortest query, spaces dropped, that may match mid-word. Shorter ones match far
         * too much ("ar" is inside half the catalog) to be worth listing.
         */
        const val MIN_SUBSTRING_LENGTH = 3

        fun of(
            name: String,
            query: String,
        ): NameMatch? {
            if (query.isEmpty()) return null
            if (name == query) return EXACT
            if (name.startsWith(query)) return NAME_PREFIX
            val nameWords = name.split(' ')
            if (query.split(' ').all { term -> nameWords.any { it.startsWith(term) } }) {
                return WORD_PREFIX
            }
            val joinedName = joined(name)
            val joinedQuery = joined(query)
            return when {
                joinedName == joinedQuery -> JOINED_EXACT
                joinedName.startsWith(joinedQuery) -> JOINED_PREFIX
                joinedQuery.length >= MIN_SUBSTRING_LENGTH && joinedQuery in joinedName ->
                    SUBSTRING
                else -> null
            }
        }

        /** A normalized name or query with its word breaks removed. */
        fun joined(normalized: String): String = normalized.replace(" ", "")
    }
}

/**
 * How close a name came to a mistyped query: [distance] edits, then where in the name the match
 * was. Ordered best first.
 */
data class FuzzyMatch(
    val distance: Int,
    val kind: Kind,
) : Comparable<FuzzyMatch> {
    enum class Kind {
        /** The query is a misspelling of the whole name ("betelguese", Betelgeuse). */
        WHOLE_NAME,

        /** ...of the start of the name ("andromda gal", Andromeda Galaxy). */
        NAME_START,

        /** ...of a later word of the name, or its start ("diper", Big Dipper). */
        LATER_WORD,
    }

    override fun compareTo(other: FuzzyMatch): Int =
        compareValuesBy(this, other, { it.distance }, { it.kind })
}

/**
 * "Did you mean" for one [query] (a [NameNormalizer]-normalized string): how close each catalog
 * name, or its tail from any word on, comes to it in optimal-string-alignment edits (a swapped
 * pair is one edit, so "betelguese" is one from Betelgeuse). The query may be a misspelled
 * start ("betelgue"). Lengths count UTF-16 units and suit alphabetic scripts: a CJK query is
 * rarely four characters long, so it seldom gets suggestions.
 *
 * Holds scratch buffers, so one instance serves one thread.
 */
class FuzzyNameMatcher(private val query: String) {
    val maxDistance: Int =
        when {
            query.length < MIN_QUERY_LENGTH -> -1
            query.length < TWO_EDIT_QUERY_LENGTH -> 1
            else -> 2
        }

    // A query prefix of length i can only match text prefixes within maxDistance of i long.
    private val maxTextLength = query.length + maxOf(maxDistance, 0)
    private var twoRowsBack = IntArray(maxTextLength + 1)
    private var oneRowBack = IntArray(maxTextLength + 1)
    private var row = IntArray(maxTextLength + 1)

    /** The best match in [name] within [maxDistance], or null. */
    fun match(name: String): FuzzyMatch? {
        if (maxDistance < 0) return null
        var best: FuzzyMatch? = null
        var start = 0
        while (true) {
            val found = matchFrom(name, start)
            if (found != null && (best == null || found < best)) best = found
            val space = name.indexOf(' ', start)
            if (space < 0) return best
            start = space + 1
        }
    }

    private fun matchFrom(
        name: String,
        start: Int,
    ): FuzzyMatch? {
        val m = query.length
        val textLength = name.length - start
        // Too short to cover the query, even spending every edit on insertions.
        if (textLength < m - maxDistance) return null
        val n = minOf(textLength, maxTextLength)
        for (j in 0..n) oneRowBack[j] = j
        var previousRowMin = 0
        for (i in 1..m) {
            row[0] = i
            var rowMin = i
            val q = query[i - 1]
            for (j in 1..n) {
                val t = name[start + j - 1]
                var d =
                    minOf(
                        oneRowBack[j] + 1,
                        row[j - 1] + 1,
                        oneRowBack[j - 1] + if (q == t) 0 else 1,
                    )
                if (i > 1 && j > 1 && q == name[start + j - 2] && query[i - 2] == t) {
                    d = minOf(d, twoRowsBack[j - 2] + 1)
                }
                row[j] = d
                if (d < rowMin) rowMin = d
            }
            // Every later cell derives from one of the last two rows, so if both are over budget,
            // nothing later can come back under it.
            if (rowMin > maxDistance && previousRowMin > maxDistance) return null
            previousRowMin = rowMin
            val recycled = twoRowsBack
            twoRowsBack = oneRowBack
            oneRowBack = row
            row = recycled
        }
        // oneRowBack now holds the last row: the query against each prefix of the text.
        var prefixDistance = Int.MAX_VALUE
        for (j in 0..n) prefixDistance = minOf(prefixDistance, oneRowBack[j])
        if (prefixDistance > maxDistance) return null
        val kind =
            when {
                start > 0 -> FuzzyMatch.Kind.LATER_WORD
                n == textLength && oneRowBack[n] == prefixDistance -> FuzzyMatch.Kind.WHOLE_NAME
                else -> FuzzyMatch.Kind.NAME_START
            }
        return FuzzyMatch(prefixDistance, kind)
    }

    companion object {
        /** Shorter queries are too ambiguous to guess at: "mon" is one edit from dozens. */
        const val MIN_QUERY_LENGTH = 4

        /** From this length on, a query may be two edits off. */
        const val TWO_EDIT_QUERY_LENGTH = 6
    }
}
