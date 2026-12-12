/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.search

import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.settings.settingsDataStore
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.Path.Companion.toPath
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test

class SearchEntryStoreTest {
    private val path =
        FileSystem.SYSTEM_TEMPORARY_DIRECTORY
            .resolve("search-entries-test-${Random.nextLong()}.preferences_pb")
            .toString()

    @AfterTest
    fun deleteFile() {
        FileSystem.SYSTEM.delete(path.toPath(), mustExist = false)
    }

    private fun obj(
        id: String,
        name: String = id,
    ) = SearchEntry.Object(CelestialObjectId(id), name)

    @Test
    fun addPutsNewestFirstAndKeepsTheCap() =
        runTest {
            val store = InMemorySearchEntryStore(limit = 3)
            listOf("a", "b", "c", "d").forEach { store.add(obj(it)) }
            assertThat(store.entries.first()).containsExactly(obj("d"), obj("c"), obj("b"))
                .inOrder()
        }

    @Test
    fun addingAgainMovesUpWithTheNewName() =
        runTest {
            val store = InMemorySearchEntryStore()
            store.add(obj("planet/mars", "Mars"))
            store.add(obj("planet/venus", "Venus"))
            store.add(obj("planet/mars", "Marte"))
            assertThat(store.entries.first())
                .containsExactly(obj("planet/mars", "Marte"), obj("planet/venus", "Venus"))
                .inOrder()
        }

    @Test
    fun removeAndClear() =
        runTest {
            val store = InMemorySearchEntryStore()
            val point = SearchEntry.Coordinates(RaDec(83.8, -5.4))
            store.add(obj("a"))
            store.add(point)
            store.remove(obj("a", "renamed"))
            assertThat(store.entries.first()).containsExactly(point)
            store.clear()
            assertThat(store.entries.first()).isEmpty()
        }

    @Test
    fun codecRoundTripsBothKinds() {
        val entries =
            listOf(
                obj("dso/m31", "Andromeda Galaxy"),
                SearchEntry.Coordinates(RaDec(83.75, -5.0)),
            )
        val encoded = DataStoreSearchEntryStore.encode(entries)
        assertThat(DataStoreSearchEntryStore.decode(encoded)).isEqualTo(entries)
    }

    @Test
    fun decodeIsLenient() {
        assertThat(DataStoreSearchEntryStore.decode(null)).isEmpty()
        assertThat(DataStoreSearchEntryStore.decode("not json")).isEmpty()
        assertThat(DataStoreSearchEntryStore.decode("{}")).isEmpty()
        assertThat(
            DataStoreSearchEntryStore.decode("""[{"ra":1.0},42,{"id":"star/sirius"}]"""),
        ).containsExactly(obj("star/sirius"))
    }

    @Test
    fun entriesOutliveTheStore() =
        runTest {
            val firstJob = SupervisorJob()
            val first =
                recentSearchesStore(
                    settingsDataStore(path, CoroutineScope(Dispatchers.IO + firstJob)),
                )
            (1..RECENT_SEARCHES_LIMIT + 2).forEach { first.add(obj("star/$it")) }
            firstJob.cancelAndJoin()

            val secondJob = SupervisorJob()
            val second =
                recentSearchesStore(
                    settingsDataStore(path, CoroutineScope(Dispatchers.IO + secondJob)),
                )
            val read = second.entries.first()
            assertThat(read).hasSize(RECENT_SEARCHES_LIMIT)
            assertThat(read.first()).isEqualTo(obj("star/${RECENT_SEARCHES_LIMIT + 2}"))
            secondJob.cancelAndJoin()
        }
}
