/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.catalog

import com.google.android.stardroid.catalog.FuzzyMatch.Kind.LATER_WORD
import com.google.android.stardroid.catalog.FuzzyMatch.Kind.NAME_START
import com.google.android.stardroid.catalog.FuzzyMatch.Kind.WHOLE_NAME
import com.google.android.stardroid.testing.assertThat
import kotlin.test.Test

class NameMatchTest {
    private fun match(
        name: String,
        query: String,
    ) = NameMatch.of(NameNormalizer.normalize(name), NameNormalizer.normalize(query))

    @Test
    fun `classifies each tier`() {
        assertThat(match("Mars", "mars")).isEqualTo(NameMatch.EXACT)
        assertThat(match("Betelgeuse", "Betel")).isEqualTo(NameMatch.NAME_PREFIX)
        assertThat(match("Andromeda Galaxy", "andr gal")).isEqualTo(NameMatch.WORD_PREFIX)
        assertThat(match("Andromeda Galaxy", "gal andr")).isEqualTo(NameMatch.WORD_PREFIX)
        assertThat(match("TON 618", "ton618")).isEqualTo(NameMatch.JOINED_EXACT)
        assertThat(match("NGC 224", "ngc22")).isEqualTo(NameMatch.JOINED_PREFIX)
        assertThat(match("Betelgeuse", "geuse")).isEqualTo(NameMatch.SUBSTRING)
        assertThat(match("Andromeda Galaxy", "meda gal")).isEqualTo(NameMatch.SUBSTRING)
    }

    @Test
    fun `tiers rank prefix and word-start matches ahead of substrings`() {
        assertThat(NameMatch.entries.sorted()).containsExactly(
            NameMatch.EXACT,
            NameMatch.NAME_PREFIX,
            NameMatch.WORD_PREFIX,
            NameMatch.JOINED_EXACT,
            NameMatch.JOINED_PREFIX,
            NameMatch.SUBSTRING,
        ).inOrder()
    }

    @Test
    fun `short queries match only at a start`() {
        assertThat(match("Mars", "ar")).isNull()
        assertThat(match("Mars", "ars")).isEqualTo(NameMatch.SUBSTRING)
        // Joined matching has no minimum: it still anchors at the start.
        assertThat(match("M 3", "m3")).isEqualTo(NameMatch.JOINED_EXACT)
    }

    @Test
    fun `non-matches and empty queries are null`() {
        assertThat(match("Sirius", "vega")).isNull()
        assertThat(match("Andromeda Galaxy", "andr nebula")).isNull()
        assertThat(NameMatch.of("sirius", "")).isNull()
    }

    @Test
    fun `matches CJK names inside a word`() {
        // FTS keeps a CJK name as one word, so only a substring match finds its end, and only
        // from three characters on like any other script.
        assertThat(match("南十字座", "十字座")).isEqualTo(NameMatch.SUBSTRING)
        assertThat(match("大熊座", "熊座")).isNull()
    }
}

class FuzzyNameMatcherTest {
    private fun match(
        query: String,
        name: String,
    ) = FuzzyNameMatcher(NameNormalizer.normalize(query)).match(NameNormalizer.normalize(name))

    @Test
    fun `a swapped pair of letters is one edit`() {
        assertThat(match("betelguese", "Betelgeuse")).isEqualTo(FuzzyMatch(1, WHOLE_NAME))
        assertThat(match("satrun", "Saturn")).isEqualTo(FuzzyMatch(1, WHOLE_NAME))
    }

    @Test
    fun `substitutions insertions and deletions are one edit each`() {
        assertThat(match("moom", "Moon")).isEqualTo(FuzzyMatch(1, WHOLE_NAME))
        assertThat(match("jupter", "Jupiter")).isEqualTo(FuzzyMatch(1, WHOLE_NAME))
        assertThat(match("siriuss", "Sirius")).isEqualTo(FuzzyMatch(1, WHOLE_NAME))
        assertThat(match("pleiadies", "Pleiades")).isEqualTo(FuzzyMatch(1, WHOLE_NAME))
    }

    @Test
    fun `a misspelled start of the name matches`() {
        assertThat(match("andromda gal", "Andromeda Galaxy")).isEqualTo(FuzzyMatch(1, NAME_START))
        assertThat(match("betelgue", "Betelgeuse")).isEqualTo(FuzzyMatch(1, NAME_START))
    }

    @Test
    fun `a later word of the name matches`() {
        assertThat(match("diper", "Big Dipper")).isEqualTo(FuzzyMatch(1, LATER_WORD))
    }

    @Test
    fun `the whole name beats its start at equal distance`() {
        assertThat(match("orian", "Orion")).isEqualTo(FuzzyMatch(1, WHOLE_NAME))
        assertThat(match("orian", "Orionids")).isEqualTo(FuzzyMatch(1, NAME_START))
        assertThat(FuzzyMatch(1, WHOLE_NAME)).isLessThan(FuzzyMatch(1, NAME_START))
        assertThat(FuzzyMatch(1, LATER_WORD)).isLessThan(FuzzyMatch(2, WHOLE_NAME))
    }

    @Test
    fun `the edit budget grows with the query`() {
        assertThat(FuzzyNameMatcher("mon").maxDistance).isEqualTo(-1)
        assertThat(FuzzyNameMatcher("moom").maxDistance).isEqualTo(1)
        assertThat(FuzzyNameMatcher("betelg").maxDistance).isEqualTo(2)
        // Two edits: within budget at six letters or more, not below.
        assertThat(match("betlegeuze", "Betelgeuse")).isEqualTo(FuzzyMatch(2, WHOLE_NAME))
        assertThat(match("mxxn", "Moon")).isNull()
    }

    @Test
    fun `short queries get no suggestions`() {
        assertThat(match("mon", "Moon")).isNull()
        assertThat(match("io", "Io")).isNull()
    }

    @Test
    fun `names too short to cover the query are skipped`() {
        assertThat(match("andromeda", "Io")).isNull()
        assertThat(match("andromeda", "Andromeda Galaxy")).isEqualTo(FuzzyMatch(0, NAME_START))
    }

    @Test
    fun `reusing one matcher gives the same answers`() {
        val matcher = FuzzyNameMatcher("betelguese")
        val names = listOf("betelgeuse", "rigel", "big dipper", "betelgeuse")
        assertThat(names.map { matcher.match(it) }).containsExactly(
            FuzzyMatch(1, WHOLE_NAME),
            null,
            null,
            FuzzyMatch(1, WHOLE_NAME),
        ).inOrder()
    }
}
