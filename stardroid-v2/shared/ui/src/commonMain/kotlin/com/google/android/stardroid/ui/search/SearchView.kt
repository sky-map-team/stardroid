/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.LayerKind
import com.google.android.stardroid.catalog.SearchHit
import com.google.android.stardroid.catalog.SolarSystemIds
import com.google.android.stardroid.search.SearchEntry
import com.google.android.stardroid.settings.SkyCheck
import com.google.android.stardroid.ui.common.SystemBackHandler
import com.google.android.stardroid.ui.common.formattedStringResource
import com.google.android.stardroid.ui.common.rememberDateTimeFormatter
import com.google.android.stardroid.ui.common.rememberTimeFormatter
import com.google.android.stardroid.ui.common.rememberWeekdayTimeFormatter
import com.google.android.stardroid.ui.objectinfo.kindIcon
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.ic_history
import com.google.android.stardroid.ui.resources.ic_layer_constellations
import com.google.android.stardroid.ui.resources.ic_layer_deep_sky
import com.google.android.stardroid.ui.resources.ic_layer_meteor_showers
import com.google.android.stardroid.ui.resources.ic_layer_satellites
import com.google.android.stardroid.ui.resources.ic_layer_solar_system
import com.google.android.stardroid.ui.resources.satellites_no_data
import com.google.android.stardroid.ui.resources.search_browse_constellations
import com.google.android.stardroid.ui.resources.search_browse_deep_sky
import com.google.android.stardroid.ui.resources.search_browse_empty
import com.google.android.stardroid.ui.resources.search_browse_meteor_showers
import com.google.android.stardroid.ui.resources.search_browse_planets
import com.google.android.stardroid.ui.resources.search_browse_satellites
import com.google.android.stardroid.ui.resources.search_clear_description
import com.google.android.stardroid.ui.resources.search_close_description
import com.google.android.stardroid.ui.resources.search_coordinates_kind
import com.google.android.stardroid.ui.resources.search_coordinates_tip
import com.google.android.stardroid.ui.resources.search_direction_east
import com.google.android.stardroid.ui.resources.search_direction_north
import com.google.android.stardroid.ui.resources.search_direction_north_east
import com.google.android.stardroid.ui.resources.search_direction_north_west
import com.google.android.stardroid.ui.resources.search_direction_south
import com.google.android.stardroid.ui.resources.search_direction_south_east
import com.google.android.stardroid.ui.resources.search_direction_south_west
import com.google.android.stardroid.ui.resources.search_direction_west
import com.google.android.stardroid.ui.resources.search_hint
import com.google.android.stardroid.ui.resources.search_near_there
import com.google.android.stardroid.ui.resources.search_no_match
import com.google.android.stardroid.ui.resources.search_recent
import com.google.android.stardroid.ui.resources.search_recent_clear
import com.google.android.stardroid.ui.resources.search_result_info_description
import com.google.android.stardroid.ui.resources.search_row_detail
import com.google.android.stardroid.ui.resources.search_satellite_offer
import com.google.android.stardroid.ui.resources.search_saved
import com.google.android.stardroid.ui.resources.search_saved_all
import com.google.android.stardroid.ui.resources.search_saved_hint
import com.google.android.stardroid.ui.resources.search_separation
import com.google.android.stardroid.ui.resources.search_standing_on_earth
import com.google.android.stardroid.ui.resources.search_status_below_horizon
import com.google.android.stardroid.ui.resources.search_travel_band
import com.google.android.stardroid.ui.resources.search_up_now
import com.google.android.stardroid.ui.resources.search_visibility_high
import com.google.android.stardroid.ui.resources.search_visibility_low
import com.google.android.stardroid.ui.resources.search_visibility_midway
import com.google.android.stardroid.ui.resources.search_visibility_next_pass
import com.google.android.stardroid.ui.resources.search_visibility_overhead
import com.google.android.stardroid.ui.resources.search_visibility_passes_at
import com.google.android.stardroid.ui.resources.search_visibility_rises
import com.google.android.stardroid.ui.resources.search_visibility_too_faint
import com.google.android.stardroid.ui.theme.statusColors
import kotlinx.datetime.Instant
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * The search view (search.md, "Find"): a full-screen page over the map, replacing v1's search
 * dialog. Each result says what it is and whether it can be seen; ⓘ calls [onInfo] to open its
 * card without going there, and a tap goes there through the view model's go-to, which ends
 * the view (the host closes it when a target engages). Typed coordinates become a result with
 * the objects near them. [travelling] adds frame 11's band: visibility is then for the
 * travelled time, which is the map's. Before anything is typed it shows frame 1's empty state:
 * Saved, Recent, Up now and a coordinates tip; the browse chips above the list stay while typing.
 * [onInfo] carries the part of the view the row was in, so the card's Find can log it.
 *
 * Not a dialog: a lazy list inside a popup crashed Compose on iOS as its items changed (#1104).
 * Drawn in the map's own composition, the list can be lazy.
 */
@Composable
fun SearchView(
    viewModel: SearchViewModel,
    travelling: Boolean,
    nightMode: Boolean,
    onInfo: (CelestialObjectId, SearchSource) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // The field keeps its own text rather than showing the view model's: that StateFlow lags a
    // frame behind the keyboard, and a recomposition in the gap put the cursor back to the start,
    // so on iOS "Mars" could come out as "arsM" (#1104). Saveable with its cursor, which starts at
    // the end, so typing after a rotation carries on where it was.
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        val query = viewModel.query.value
        mutableStateOf(TextFieldValue(query, TextRange(query.length)))
    }
    val text = field.text
    val results by viewModel.results.collectAsStateWithLifecycle()
    val noResults by viewModel.noResults.collectAsStateWithLifecycle()
    val standingOnEarth by viewModel.standingOnEarth.collectAsStateWithLifecycle()
    val category by viewModel.category.collectAsStateWithLifecycle()
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    val upNow by viewModel.upNow.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val allSavedShown by viewModel.allSavedShown.collectAsStateWithLifecycle()
    // Read once: the flag doesn't change while the view is open.
    val categories = remember { viewModel.browseCategories() }
    // The map's time when the view opened, for the band until the first results carry theirs.
    val openedAt = remember { viewModel.shownTime() }
    // After process death the field is restored but the view model starts empty: catch it up.
    LaunchedEffect(Unit) {
        if (viewModel.query.value != field.text) viewModel.setQuery(field.text)
    }
    val focusManager = LocalFocusManager.current
    // Dragging the list puts the keyboard away, as a search page should.
    val hideKeyboardOnDrag =
        remember(focusManager) {
            object : NestedScrollConnection {
                override fun onPreScroll(
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (source == NestedScrollSource.UserInput) focusManager.clearFocus()
                    return Offset.Zero
                }
            }
        }
    // Back and the field's arrow leave the All list first, then the view.
    val back = if (allSavedShown) ({ viewModel.showAllSaved(false) }) else onDismiss
    SystemBackHandler(enabled = true, onBack = back)

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
            SearchField(
                value = field,
                onValueChange = {
                    // A cursor move is no new query, and mustn't clear "no match".
                    if (it.text != field.text) viewModel.setQuery(it.text)
                    field = it
                },
                onSearch = { viewModel.submit(SearchSource.TYPED) },
                onClose = back,
            )
            if (travelling) TravelBand(results.at ?: openedAt)
            BrowseChips(categories, category, viewModel::setCategory)
            val query = text.trim()
            // Results for an older query linger until the debounce catches up: show those
            // rather than flashing "no match" at every keystroke.
            val answered = results.query == query && results.category == category
            LazyColumn(
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier.fillMaxSize().nestedScroll(hideKeyboardOnDrag),
            ) {
                if (standingOnEarth) {
                    item(
                        key = "earth",
                    ) { Note(stringResource(Res.string.search_standing_on_earth)) }
                }
                when {
                    query.isEmpty() && category == null && allSavedShown -> {
                        allSaved(saved.orEmpty(), nightMode, viewModel, onInfo)
                    }
                    query.isEmpty() && category == null -> {
                        emptyState(saved, recent, upNow, nightMode, viewModel, onInfo)
                    }
                    query.isEmpty() ->
                        if (answered) {
                            browseResults(
                                results,
                                nightMode,
                                viewModel,
                                onInfo,
                            )
                        }
                    results.coordinates != null -> {
                        coordinateResults(results, nightMode, viewModel, onInfo)
                    }
                    !results.isEmpty -> {
                        satelliteOffers(results.satelliteOffers, nightMode, viewModel)
                        items(results.rows, key = { it.hit.id.value }) { row ->
                            HitRow(
                                row,
                                results.query,
                                SearchSource.TYPED,
                                nightMode,
                                viewModel,
                                onInfo,
                            )
                        }
                    }
                    answered || noResults -> noMatch(query)
                }
            }
        }
    }
}

/** Frame 1: the view before anything is typed or a chip is on. */
private fun LazyListScope.emptyState(
    saved: List<SearchRow>?,
    recent: List<RecentSearch>,
    upNow: List<SearchRow>,
    nightMode: Boolean,
    viewModel: SearchViewModel,
    onInfo: (CelestialObjectId, SearchSource) -> Unit,
) {
    // First, so the keyboard doesn't cover it: it's for someone about to type.
    item(key = "tip") { CoordinatesTip() }
    if (saved != null) savedSection(saved, nightMode, viewModel, onInfo)
    if (recent.isNotEmpty()) {
        item(key = "recent-header") {
            SectionHeader(
                stringResource(Res.string.search_recent),
                action = stringResource(Res.string.search_recent_clear),
                onAction = viewModel::clearRecent,
            )
        }
        item(key = "recent") { RecentChips(recent, viewModel::selectRecent) }
    }
    if (upNow.isNotEmpty()) {
        item(key = "up-now-header") { SectionHeader(stringResource(Res.string.search_up_now)) }
        items(upNow, key = { "up-now/" + it.hit.id.value }) { row ->
            HitRow(row, "", SearchSource.UP_NOW, nightMode, viewModel, onInfo)
        }
    }
}

/**
 * Saved (decision 9): the newest few, then an All link when there are more. Before anything is
 * saved, a line says how, since the card's bookmark is the only way to.
 */
private fun LazyListScope.savedSection(
    saved: List<SearchRow>,
    nightMode: Boolean,
    viewModel: SearchViewModel,
    onInfo: (CelestialObjectId, SearchSource) -> Unit,
) {
    val more = saved.size > SearchViewModel.SAVED_PREVIEW_LIMIT
    item(key = "saved-header") {
        SectionHeader(
            stringResource(Res.string.search_saved),
            action =
                if (more) {
                    formattedStringResource(
                        Res.string.search_saved_all,
                        saved.size,
                    )
                } else {
                    null
                },
            onAction = { viewModel.showAllSaved(true) },
        )
    }
    if (saved.isEmpty()) {
        item(key = "saved-hint") { Note(stringResource(Res.string.search_saved_hint)) }
        return
    }
    savedRows(saved.take(SearchViewModel.SAVED_PREVIEW_LIMIT), nightMode, viewModel, onInfo)
}

/** Saved's All list, in place of the empty state until Back. */
private fun LazyListScope.allSaved(
    saved: List<SearchRow>,
    nightMode: Boolean,
    viewModel: SearchViewModel,
    onInfo: (CelestialObjectId, SearchSource) -> Unit,
) {
    item(key = "saved-header") { SectionHeader(stringResource(Res.string.search_saved)) }
    savedRows(saved, nightMode, viewModel, onInfo)
}

private fun LazyListScope.savedRows(
    rows: List<SearchRow>,
    nightMode: Boolean,
    viewModel: SearchViewModel,
    onInfo: (CelestialObjectId, SearchSource) -> Unit,
) {
    items(rows, key = { "saved/" + it.hit.id.value }) { row ->
        HitRow(row, query = "", SearchSource.SAVED, nightMode, viewModel, onInfo)
    }
}

/** A browse chip's list, with nothing typed (decision 4). */
private fun LazyListScope.browseResults(
    results: SearchResults,
    nightMode: Boolean,
    viewModel: SearchViewModel,
    onInfo: (CelestialObjectId, SearchSource) -> Unit,
) {
    satelliteOffers(results.satelliteOffers, nightMode, viewModel)
    if (results.isEmpty) {
        item(key = "browse-empty") { Note(stringResource(Res.string.search_browse_empty)) }
        return
    }
    items(results.rows, key = { "browse/" + it.hit.id.value }) { row ->
        HitRow(row, "", SearchSource.BROWSE, nightMode, viewModel, onInfo)
    }
}

/**
 * A tracked station with no orbit data downloaded (decision 14): a tap turns Satellites on; once
 * on, the row waits for the download and does nothing.
 */
private fun LazyListScope.satelliteOffers(
    offers: List<SatelliteOffer>,
    nightMode: Boolean,
    viewModel: SearchViewModel,
) {
    items(offers, key = { "offer/" + it.noradId }) { offer ->
        ResultRow(
            icon = {
                Icon(
                    painterResource(Res.drawable.ic_layer_satellites),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(KIND_ICON),
                )
            },
            title = AnnotatedString(offer.name),
            detail =
                stringResource(
                    if (offer.downloading) {
                        Res.string.satellites_no_data
                    } else {
                        Res.string.search_satellite_offer
                    },
                ),
            // Never cut short: it is the privacy disclosure.
            detailMaxLines = Int.MAX_VALUE,
            dot = null,
            nightMode = nightMode,
            onClick = if (offer.downloading) null else viewModel::turnOnSatellites,
            onInfo = null,
        )
    }
}

/** Slice F puts the near misses ("Did you mean", frame 3, decision 8) under this line. */
private fun LazyListScope.noMatch(query: String) {
    item(key = "no-match") { Note(formattedStringResource(Res.string.search_no_match, query)) }
}

private fun LazyListScope.coordinateResults(
    results: SearchResults,
    nightMode: Boolean,
    viewModel: SearchViewModel,
    onInfo: (CelestialObjectId, SearchSource) -> Unit,
) {
    val coordinates = results.coordinates ?: return
    item(key = "coordinates") {
        ResultRow(
            icon = { CrosshairIcon() },
            title = AnnotatedString(coordinates.label),
            detail =
                detailLine(
                    stringResource(Res.string.search_coordinates_kind),
                    coordinates.visibility.text(),
                ),
            dot = coordinates.visibility.dot,
            nightMode = nightMode,
            onClick = { viewModel.selectCoordinates(coordinates.raDec, SearchSource.TYPED) },
            onInfo = null,
        )
    }
    if (results.nearThere.isEmpty()) return
    item(key = "near-there") { SectionHeader(stringResource(Res.string.search_near_there)) }
    items(results.nearThere, key = { "near/" + it.hit.id.value }) { row ->
        val separation =
            row.separationDeg?.let { formattedStringResource(Res.string.search_separation, it) }
        ResultRow(
            icon = { KindIcon(row.hit) },
            title = AnnotatedString(row.hit.name),
            detail = detailLine(row.hit.whatItIs(), separation),
            dot = row.visibility?.dot,
            nightMode = nightMode,
            onClick = { viewModel.select(row.hit, SearchSource.TYPED) },
            onInfo = { onInfo(row.hit.id, SearchSource.TYPED) },
        )
    }
}

/** A result row; [source] is the part of the view it is in, for the `search` event. */
@Composable
private fun HitRow(
    row: SearchRow,
    query: String,
    source: SearchSource,
    nightMode: Boolean,
    viewModel: SearchViewModel,
    onInfo: (CelestialObjectId, SearchSource) -> Unit,
) {
    val hit = row.hit
    ResultRow(
        icon = { KindIcon(hit) },
        title = titleOf(hit, query),
        detail = detailLine(hit.whatItIs(), row.visibility?.text()),
        dot = row.visibility?.dot,
        nightMode = nightMode,
        onClick = { viewModel.select(hit, source) },
        onInfo = { onInfo(hit.id, source) },
    )
}

/**
 * Decision 4's filters, in the rail's layer icons. Once one is on, it is the only chip shown,
 * with ✓ (frame 2b), and a tap turns it off.
 */
@Composable
private fun BrowseChips(
    categories: List<BrowseCategory>,
    selected: BrowseCategory?,
    onSelect: (BrowseCategory?) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 14.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
    ) {
        items(categories.filter { selected == null || it == selected }, key = { it.name }) {
            val on = it == selected
            FilterChip(
                selected = on,
                onClick = { onSelect(if (on) null else it) },
                label = { Text(stringResource(it.label)) },
                leadingIcon = {
                    if (on) {
                        Icon(Icons.Default.Check, null, Modifier.size(CHIP_ICON))
                    } else {
                        Icon(painterResource(it.icon), null, Modifier.size(CHIP_ICON))
                    }
                },
                colors =
                    FilterChipDefaults.filterChipColors(
                        iconColor = colors.primary,
                        selectedContainerColor = colors.primary.copy(alpha = SELECTED_CHIP_ALPHA),
                        selectedLabelColor = colors.onSurface,
                        selectedLeadingIconColor = colors.primary,
                    ),
                border =
                    FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = on,
                        selectedBorderColor = colors.primary,
                        selectedBorderWidth = 1.dp,
                    ),
            )
        }
    }
}

private val BrowseCategory.label: StringResource
    get() =
        when (this) {
            BrowseCategory.PLANETS -> Res.string.search_browse_planets
            BrowseCategory.CONSTELLATIONS -> Res.string.search_browse_constellations
            BrowseCategory.DEEP_SKY -> Res.string.search_browse_deep_sky
            BrowseCategory.SATELLITES -> Res.string.search_browse_satellites
            BrowseCategory.METEOR_SHOWERS -> Res.string.search_browse_meteor_showers
        }

private val BrowseCategory.icon: DrawableResource
    get() =
        when (this) {
            BrowseCategory.PLANETS -> Res.drawable.ic_layer_solar_system
            BrowseCategory.CONSTELLATIONS -> Res.drawable.ic_layer_constellations
            BrowseCategory.DEEP_SKY -> Res.drawable.ic_layer_deep_sky
            BrowseCategory.SATELLITES -> Res.drawable.ic_layer_satellites
            BrowseCategory.METEOR_SHOWERS -> Res.drawable.ic_layer_meteor_showers
        }

/** Recent's chips (frame 1), newest first; coordinates are named as the target chip names them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecentChips(
    recent: List<RecentSearch>,
    onPick: (SearchEntry) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 16.dp),
    ) {
        recent.forEach { item ->
            AssistChip(
                onClick = { onPick(item.entry) },
                label = { Text(item.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = {
                    Icon(
                        painterResource(Res.drawable.ic_history),
                        contentDescription = null,
                        modifier = Modifier.size(CHIP_ICON),
                    )
                },
                shape = CircleShape,
                colors =
                    AssistChipDefaults.assistChipColors(
                        containerColor = colors.surfaceContainerHigh,
                        leadingIconContentColor = colors.onSurfaceVariant,
                    ),
                border = null,
            )
        }
    }
}

/** Frame 1's last line: typed coordinates are a search too. */
@Composable
private fun CoordinatesTip() {
    val example = COORDINATES_EXAMPLE
    val line = formattedStringResource(Res.string.search_coordinates_tip, example)
    val bold =
        SpanStyle(fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
    val text =
        remember(line, bold) {
            buildAnnotatedString {
                append(line)
                val at = line.indexOf(example)
                if (at >= 0) addStyle(bold, at, at + example.length)
            }
        }
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

/**
 * The object's name with the typed part bold, and the name it matched when that was another
 * of its names ("Betelgeuse  α Orionis").
 */
@Composable
private fun titleOf(
    hit: SearchHit,
    query: String,
): AnnotatedString {
    val bold = SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    val aliasStyle =
        SpanStyle(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = MaterialTheme.typography.bodyMedium.fontSize,
        )
    return remember(hit, query, bold, aliasStyle) {
        buildAnnotatedString {
            val primary = hit.primaryName
            if (primary == null) {
                appendMatched(hit.name, query, bold)
            } else {
                append(primary)
                append("  ")
                withStyle(aliasStyle) { appendMatched(hit.name, query, bold) }
            }
        }
    }
}

private fun AnnotatedString.Builder.appendMatched(
    text: String,
    query: String,
    bold: SpanStyle,
) {
    var at = 0
    for (range in SearchMatch.ranges(text, query)) {
        append(text.substring(at, range.first))
        withStyle(bold) { append(text.substring(range.first, range.last + 1)) }
        at = range.last + 1
    }
    append(text.substring(at))
}

/** What the object is: its curated subtext ("Moon of Jupiter"), else its type ("Nebula"). */
private fun SearchHit.whatItIs(): String? =
    (subtext ?: typeName)?.takeUnless { it.equals(primaryName ?: name, ignoreCase = true) }

@Composable
private fun detailLine(
    what: String?,
    visibility: String?,
): String =
    when {
        what != null && visibility != null ->
            formattedStringResource(Res.string.search_row_detail, what, visibility)
        else -> what ?: visibility.orEmpty()
    }

@Composable
private fun Visibility.text(): String {
    val time = rememberTimeFormatter()
    val weekdayTime = rememberWeekdayTimeFormatter()
    return when (this) {
        is Visibility.Up ->
            when (height) {
                Visibility.Height.OVERHEAD -> stringResource(Res.string.search_visibility_overhead)
                Visibility.Height.HIGH ->
                    formattedStringResource(Res.string.search_visibility_high, compass.word())
                Visibility.Height.MIDWAY ->
                    formattedStringResource(Res.string.search_visibility_midway, compass.word())
                Visibility.Height.LOW ->
                    formattedStringResource(Res.string.search_visibility_low, compass.word())
            }
        Visibility.TooFaint -> stringResource(Res.string.search_visibility_too_faint)
        is Visibility.Rises -> formattedStringResource(Res.string.search_visibility_rises, time(at))
        Visibility.BelowHorizon -> stringResource(Res.string.search_status_below_horizon)
        is Visibility.Passes ->
            if (withinDay) {
                formattedStringResource(Res.string.search_visibility_passes_at, time(at))
            } else {
                formattedStringResource(Res.string.search_visibility_next_pass, weekdayTime(at))
            }
    }
}

@Composable
private fun SkyCheck.Compass.word(): String =
    stringResource(
        when (this) {
            SkyCheck.Compass.NORTH -> Res.string.search_direction_north
            SkyCheck.Compass.NORTH_EAST -> Res.string.search_direction_north_east
            SkyCheck.Compass.EAST -> Res.string.search_direction_east
            SkyCheck.Compass.SOUTH_EAST -> Res.string.search_direction_south_east
            SkyCheck.Compass.SOUTH -> Res.string.search_direction_south
            SkyCheck.Compass.SOUTH_WEST -> Res.string.search_direction_south_west
            SkyCheck.Compass.WEST -> Res.string.search_direction_west
            SkyCheck.Compass.NORTH_WEST -> Res.string.search_direction_north_west
        },
    )

@Composable
private fun SearchField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onSearch: () -> Unit,
    onClose: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    // Focus can only be requested once the field has been placed. Saveable, so a rotation
    // doesn't bring back a keyboard the user put away.
    var hasRequestedFocus by rememberSaveable { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .padding(start = 10.dp, end = 10.dp, top = 10.dp)
                .fillMaxWidth()
                .heightIn(min = FIELD_HEIGHT)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
    ) {
        IconButton(onClick = onClose) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                stringResource(Res.string.search_close_description),
            )
        }
        TextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(stringResource(Res.string.search_hint)) },
            textStyle = MaterialTheme.typography.bodyLarge,
            singleLine = true,
            // Names aren't words: autocorrect would "fix" them as they're typed.
            keyboardOptions =
                KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            colors =
                TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            modifier =
                Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .onGloballyPositioned {
                        if (!hasRequestedFocus) {
                            hasRequestedFocus = true
                            focusRequester.requestFocus()
                        }
                    },
        )
        if (value.text.isNotEmpty()) {
            IconButton(onClick = {
                onValueChange(TextFieldValue())
                focusRequester.requestFocus()
            }) {
                Icon(Icons.Default.Close, stringResource(Res.string.search_clear_description))
            }
        }
    }
}

/** Frame 11: which sky the results are for, in the time-travel player's colours. */
@Composable
private fun TravelBand(at: Instant) {
    val dateTime = rememberDateTimeFormatter()
    val colors = MaterialTheme.colorScheme
    Text(
        formattedStringResource(Res.string.search_travel_band, dateTime(at)),
        style = MaterialTheme.typography.labelLarge,
        color = colors.onTertiaryContainer,
        modifier =
            Modifier
                .padding(start = 14.dp, end = 14.dp, top = 10.dp)
                .fillMaxWidth()
                .background(colors.tertiaryContainer, RoundedCornerShape(10.dp))
                .border(
                    BorderStroke(1.dp, colors.tertiary.copy(alpha = BAND_BORDER_ALPHA)),
                    RoundedCornerShape(10.dp),
                ).padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

@Composable
private fun ResultRow(
    icon: @Composable () -> Unit,
    title: AnnotatedString,
    detail: String,
    dot: Visibility.Dot?,
    nightMode: Boolean,
    onClick: (() -> Unit)?,
    onInfo: (() -> Unit)?,
    detailMaxLines: Int = 1,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier =
            Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .heightIn(min = ROW_MIN_HEIGHT)
                .padding(start = 16.dp, end = if (onInfo == null) 16.dp else 4.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(ICON_DISC)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
        ) { icon() }
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (dot != null) StatusDot(dot, nightMode)
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = detailMaxLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onInfo != null) {
            IconButton(onClick = onInfo) {
                Icon(
                    Icons.Outlined.Info,
                    stringResource(Res.string.search_result_info_description),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun StatusDot(
    dot: Visibility.Dot,
    nightMode: Boolean,
) {
    val color =
        when (dot) {
            Visibility.Dot.UP -> statusColors(nightMode).good
            Visibility.Dot.SOON -> MaterialTheme.colorScheme.primary
            Visibility.Dot.NOT_UP -> MaterialTheme.colorScheme.outline
        }
    Box(Modifier.size(DOT_SIZE).background(color, CircleShape))
}

/** The rail's layer icon (decision 4), so a kind looks the same everywhere. */
@Composable
private fun KindIcon(hit: SearchHit) {
    Icon(
        painterResource(hit.icon()),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(KIND_ICON),
    )
}

// The Sun's type is a star, but it belongs with the planets, as on the rail. An asterism the
// deep-sky layer draws (M73) is listed under Deep sky, so it takes that icon.
internal fun SearchHit.icon(): DrawableResource =
    when {
        SolarSystemIds.bodyFor(id) != null -> Res.drawable.ic_layer_solar_system
        layerKind == LayerKind.DEEP_SKY -> Res.drawable.ic_layer_deep_sky
        else -> type?.let(::kindIcon) ?: Res.drawable.ic_layer_solar_system
    }

/** v1's crosshair, the search glyph, for a coordinates row. */
@Composable
private fun CrosshairIcon() {
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(KIND_ICON)) { drawCrosshair(center, size.minDimension / 2f, color) }
}

/** A section's heading, with a link at its end ([action]) where the section has one. */
@Composable
private fun SectionHeader(
    text: String,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(top = 8.dp, bottom = 4.dp),
        )
        if (action != null) {
            TextButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

private val FIELD_HEIGHT = 56.dp
private val ROW_MIN_HEIGHT = 58.dp
private val ICON_DISC = 36.dp
private val KIND_ICON = 20.dp
private val DOT_SIZE = 7.dp
private val CHIP_ICON = 18.dp
private const val SELECTED_CHIP_ALPHA = 0.16f

// Frame 1's example: right ascension and declination as people type them.
private const val COORDINATES_EXAMPLE = "5h35m −5"
private const val BAND_BORDER_ALPHA = 0.42f
