/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.search

import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.math.RaDec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

/** Something the user went to from search: a catalog object, or a point they typed. */
sealed interface SearchEntry {
    /**
     * A catalog object or a satellite. [name] is the name it had when stored: the view shows the
     * current locale's name where the catalog has one, and this where it hasn't (a satellite).
     */
    data class Object(
        val id: CelestialObjectId,
        val name: String,
    ) : SearchEntry

    data class Coordinates(
        val raDec: RaDec,
    ) : SearchEntry

    /** Two entries for the same place in the sky are one entry, whatever name each carries. */
    fun sameAs(other: SearchEntry): Boolean =
        when (this) {
            is Object -> other is Object && other.id == id
            is Coordinates -> other == this
        }
}

/**
 * A short list of [SearchEntry]s kept on the device, newest first: the search view's Recent
 * (search.md, decision 6), and the shape Saved (decision 9) reuses under its own key.
 */
interface SearchEntryStore {
    val entries: Flow<List<SearchEntry>>

    /** Puts [entry] first. One already there moves up, taking [entry]'s name. */
    suspend fun add(entry: SearchEntry)

    suspend fun remove(entry: SearchEntry)

    suspend fun clear()
}

/** The list operations, shared by every store so they can't disagree. */
internal fun List<SearchEntry>.adding(
    entry: SearchEntry,
    limit: Int?,
): List<SearchEntry> {
    val added = listOf(entry) + filterNot { it.sameAs(entry) }
    return if (limit == null) added else added.take(limit)
}

internal fun List<SearchEntry>.removing(entry: SearchEntry): List<SearchEntry> =
    filterNot { it.sameAs(entry) }

/**
 * [SearchEntryStore] as one JSON string under [key] in the shared settings DataStore, at most
 * [limit] entries (null for no cap): `[{"id":"dso/m31","n":"Andromeda Galaxy"},{"ra":83.8,
 * "dec":-5.4}]`. One preference, as for the announcements' seen-state, so `edit` keeps each
 * change atomic.
 */
class DataStoreSearchEntryStore(
    private val dataStore: DataStore<Preferences>,
    key: String,
    private val limit: Int?,
) : SearchEntryStore {
    private val prefKey = stringPreferencesKey(key)

    override val entries: Flow<List<SearchEntry>> =
        dataStore.data
            .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
            .map { decode(it[prefKey]) }
            .distinctUntilChanged()

    override suspend fun add(entry: SearchEntry) = update { it.adding(entry, limit) }

    override suspend fun remove(entry: SearchEntry) = update { it.removing(entry) }

    override suspend fun clear() = update { emptyList() }

    private suspend fun update(transform: (List<SearchEntry>) -> List<SearchEntry>) {
        dataStore.edit { prefs ->
            val before = decode(prefs[prefKey])
            val after = transform(before)
            if (after != before) prefs[prefKey] = encode(after)
        }
    }

    internal companion object {
        fun encode(entries: List<SearchEntry>): String =
            buildJsonArray {
                for (entry in entries) {
                    add(
                        buildJsonObject {
                            when (entry) {
                                is SearchEntry.Object -> {
                                    put("id", entry.id.value)
                                    put("n", entry.name)
                                }
                                is SearchEntry.Coordinates -> {
                                    put("ra", entry.raDec.raDeg)
                                    put("dec", entry.raDec.decDeg)
                                }
                            }
                        },
                    )
                }
            }.toString()

        /** Lenient: an unreadable value is an empty list, and an unreadable entry is skipped. */
        fun decode(raw: String?): List<SearchEntry> {
            val root =
                try {
                    raw?.let { Json.parseToJsonElement(it) as? JsonArray }
                } catch (e: IllegalArgumentException) {
                    null
                } ?: return emptyList()
            return root.mapNotNull { element ->
                val obj = element as? JsonObject ?: return@mapNotNull null
                val id = obj.string("id")
                if (id != null) {
                    SearchEntry.Object(CelestialObjectId(id), obj.string("n") ?: id)
                } else {
                    val ra = obj.double("ra") ?: return@mapNotNull null
                    val dec = obj.double("dec") ?: return@mapNotNull null
                    SearchEntry.Coordinates(RaDec(ra, dec))
                }
            }
        }

        private fun JsonObject.string(name: String) = (get(name) as? JsonPrimitive)?.contentOrNull

        private fun JsonObject.double(name: String) = (get(name) as? JsonPrimitive)?.doubleOrNull
    }
}

/** A [SearchEntryStore] that keeps nothing past the process: for tests and previews. */
class InMemorySearchEntryStore(
    private val limit: Int? = null,
    initial: List<SearchEntry> = emptyList(),
) : SearchEntryStore {
    private val state = MutableStateFlow(initial)
    override val entries: Flow<List<SearchEntry>> = state.asStateFlow()

    override suspend fun add(entry: SearchEntry) = state.update { it.adding(entry, limit) }

    override suspend fun remove(entry: SearchEntry) = state.update { it.removing(entry) }

    override suspend fun clear() = state.update { emptyList() }
}

/** How many searches Recent keeps (search.md, decision 6). */
const val RECENT_SEARCHES_LIMIT = 8

/** The search view's Recent, in the app's settings DataStore. Both platforms open it this way. */
fun recentSearchesStore(dataStore: DataStore<Preferences>): SearchEntryStore =
    DataStoreSearchEntryStore(dataStore, key = "search_recent", limit = RECENT_SEARCHES_LIMIT)

/**
 * The search view's lists kept on the device, each under its own key in the settings
 * DataStore. One per process, as the DataStore is; Saved (decision 9) joins Recent here.
 */
class SearchLists(
    dataStore: DataStore<Preferences>,
) {
    val recent: SearchEntryStore = recentSearchesStore(dataStore)
}
