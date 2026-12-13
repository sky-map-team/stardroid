/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.search

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** A [SearchEntryStore] in memory, with the real one's list rules. */
class FakeSearchEntryStore(
    private val limit: Int? = null,
) : SearchEntryStore {
    private val state = MutableStateFlow(emptyList<SearchEntry>())
    override val entries: Flow<List<SearchEntry>> = state.asStateFlow()

    override suspend fun add(entry: SearchEntry) = state.update { it.adding(entry, limit) }

    override suspend fun remove(entry: SearchEntry) = state.update { it.removing(entry) }

    override suspend fun clear() = state.update { emptyList() }
}
