/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.gallery

import androidx.collection.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.stardroid.catalog.GalleryItem
import com.google.android.stardroid.ui.common.SystemBackHandler
import com.google.android.stardroid.ui.common.formattedStringResource
import com.google.android.stardroid.ui.common.rememberCelestialThumbnailDecoder
import com.google.android.stardroid.ui.common.topBarWindowInsets
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.gallery_back
import com.google.android.stardroid.ui.resources.gallery_search
import com.google.android.stardroid.ui.resources.gallery_search_clear
import com.google.android.stardroid.ui.resources.gallery_search_close
import com.google.android.stardroid.ui.resources.gallery_search_hint
import com.google.android.stardroid.ui.resources.gallery_search_no_results
import com.google.android.stardroid.ui.resources.gallery_title
import com.google.android.stardroid.ui.theme.nightPhotoFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/**
 * The image gallery — v1's `ImageGalleryActivity` grid as a full-screen Compose overlay:
 * three columns of celestial photos with their names, red-tinted in night mode. Tapping a
 * tile opens the object's info card (v1's `ObjectInfoDialogFragment` wiring), whose Find
 * button routes into the search flow. The top bar's search icon filters the grid by name; back
 * closes that search first, and otherwise belongs to the host.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    viewModel: GalleryViewModel,
    nightMode: Boolean,
    onItemClick: (GalleryItem) -> Unit,
    onBack: () -> Unit,
) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val decode = rememberCelestialThumbnailDecoder(TARGET_THUMBNAIL_PX)
    // Null while search is closed. Held here, not in the view model, so it lasts as long as this
    // visit to the gallery; the view model outlives it.
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    val index = remember(items) { GallerySearchIndex(items) }
    val shown = remember(index, query) { index.matching(query.orEmpty()) }
    // Results get their own scroll position, so closing search returns to where the user was.
    val allGridState = rememberLazyGridState()
    val resultsGridState = rememberLazyGridState()
    val setQuery = { text: String ->
        query = text
        resultsGridState.requestScrollToItem(0)
    }
    val searchFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val closeSearch = {
        focusManager.clearFocus()
        keyboard?.hide()
        query = null
    }
    SystemBackHandler(enabled = query != null, onBack = closeSearch)
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val text = query
                    if (text == null) {
                        Text(stringResource(Res.string.gallery_title))
                    } else {
                        GallerySearchField(text, searchFocus, onQueryChange = setQuery)
                    }
                },
                // No title, as the bar has a trailing action (see topBarWindowInsets).
                windowInsets = topBarWindowInsets(),
                navigationIcon = {
                    IconButton(onClick = { if (query == null) onBack() else closeSearch() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription =
                                stringResource(
                                    if (query == null) {
                                        Res.string.gallery_back
                                    } else {
                                        Res.string.gallery_search_close
                                    },
                                ),
                        )
                    }
                },
                actions = {
                    if (query == null) {
                        IconButton(onClick = { setQuery("") }) {
                            Icon(
                                Icons.Filled.Search,
                                contentDescription = stringResource(Res.string.gallery_search),
                            )
                        }
                    } else if (!query.isNullOrEmpty()) {
                        IconButton(
                            onClick = {
                                setQuery("")
                                searchFocus.requestFocus()
                                // The field may still have focus with the keyboard dismissed.
                                keyboard?.show()
                            },
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription =
                                    stringResource(Res.string.gallery_search_clear),
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Surface(Modifier.fillMaxSize()) {
            val contentModifier =
                Modifier
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .imePadding()
            // Not while the catalog is still loading: there is nothing to have missed yet.
            if (shown.isEmpty() && items.isNotEmpty()) {
                Box(contentModifier.fillMaxSize()) {
                    Text(
                        formattedStringResource(
                            Res.string.gallery_search_no_results,
                            query.orEmpty(),
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    state = if (query.isNullOrBlank()) allGridState else resultsGridState,
                    modifier = contentModifier,
                    contentPadding = PaddingValues(4.dp),
                ) {
                    items(shown, key = { it.item.id.value }) { (item, otherName) ->
                        GalleryTile(
                            item,
                            otherName,
                            nightMode,
                            decode,
                            onClick = {
                                // Else closing the info card brings the keyboard back.
                                focusManager.clearFocus()
                                onItemClick(item)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GallerySearchField(
    query: String,
    focusRequester: FocusRequester,
    onQueryChange: (String) -> Unit,
) {
    // As in SearchDialog: focus can only be requested once the field has been placed.
    // Saveable, so a rotation doesn't bring back a keyboard the user dismissed.
    var hasRequestedFocus by rememberSaveable { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    TextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(stringResource(Res.string.gallery_search_hint)) },
        textStyle = MaterialTheme.typography.bodyLarge,
        singleLine = true,
        // Names aren't words: autocorrect would "fix" them as they're typed.
        keyboardOptions =
            KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
        keyboardActions =
            KeyboardActions(
                onSearch = {
                    keyboard?.hide()
                    focusManager.clearFocus()
                },
            ),
        colors =
            TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
            ),
        modifier =
            Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onGloballyPositioned {
                    if (!hasRequestedFocus) {
                        hasRequestedFocus = true
                        focusRequester.requestFocus()
                    }
                },
    )
}

@Composable
private fun GalleryTile(
    item: GalleryItem,
    otherName: String?,
    nightMode: Boolean,
    decode: (imageRef: String) -> ImageBitmap?,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .padding(4.dp)
            .clickable(onClick = onClick),
    ) {
        // remember(item.imageRef), not produceState: a recycled tile must show the cached
        // bitmap (or nothing) the instant its key changes, not one frame later once the
        // LaunchedEffect coroutine below gets to run.
        val bitmapState = remember(item.imageRef) { mutableStateOf(thumbnails[item.imageRef]) }
        LaunchedEffect(item.imageRef) {
            if (bitmapState.value == null) {
                bitmapState.value =
                    withContext(Dispatchers.IO) {
                        decode(item.imageRef)?.also { thumbnails.put(item.imageRef, it) }
                    }
            }
        }
        val bitmap by bitmapState
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp)),
        ) {
            bitmap?.let { image ->
                Image(
                    bitmap = image,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    colorFilter = nightPhotoFilter(nightMode),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Text(
            item.name,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = if (otherName == null) 4.dp else 0.dp),
        )
        if (otherName != null) {
            Text(
                otherName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            )
        }
    }
}

/**
 * Warm thumbnails, kept for the app's life so rotation doesn't discard them; Android's
 * activity-scoped view model held them for as long before the screen was shared. Those a
 * screenful either side of the viewport stay warm; the rest re-decode on scroll-back.
 * ~48 tiles × ~256 KB ≈ 12 MB ceiling.
 */
private val thumbnails = LruCache<String, ImageBitmap>(48)

private const val TARGET_THUMBNAIL_PX = 256
