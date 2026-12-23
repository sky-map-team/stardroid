/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.events.NightKind
import com.google.android.stardroid.surfaces.HighlightDot
import com.google.android.stardroid.surfaces.highlightDot
import com.google.android.stardroid.ui.common.OffscreenRenderHost
import com.google.android.stardroid.ui.common.formattedStringResource
import com.google.android.stardroid.ui.common.rememberOffscreenRenderer
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.countdown_full_moon
import com.google.android.stardroid.ui.resources.countdown_new_moon
import com.google.android.stardroid.ui.resources.countdown_shower_peak
import com.google.android.stardroid.ui.resources.ic_share
import com.google.android.stardroid.ui.resources.tonight_announcements_heading
import com.google.android.stardroid.ui.resources.tonight_coming_up_heading
import com.google.android.stardroid.ui.resources.tonight_coming_up_new_moon_detail
import com.google.android.stardroid.ui.resources.tonight_dark_skies
import com.google.android.stardroid.ui.resources.tonight_dark_span
import com.google.android.stardroid.ui.resources.tonight_find
import com.google.android.stardroid.ui.resources.tonight_header_dark
import com.google.android.stardroid.ui.resources.tonight_header_sunrise
import com.google.android.stardroid.ui.resources.tonight_header_sunset
import com.google.android.stardroid.ui.resources.tonight_in_days
import com.google.android.stardroid.ui.resources.tonight_midnight_sun
import com.google.android.stardroid.ui.resources.tonight_no_darkness
import com.google.android.stardroid.ui.resources.tonight_polar_night
import com.google.android.stardroid.ui.resources.tonight_quiet
import com.google.android.stardroid.ui.resources.tonight_quiet_detail
import com.google.android.stardroid.ui.resources.tonight_share_button
import com.google.android.stardroid.ui.resources.tonight_sheet_title
import com.google.android.stardroid.ui.resources.tonight_tomorrow
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * The Tonight sheet (D149). [nightMode] is for the pick's photo, which needs the red tint
 * explicitly; [onSetLocation] opens the map's location sheet, from the pick's no-location line.
 * [widgetRow] offers the Tonight widget at the bottom (D151o); null where there are no widgets.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TonightSheet(
    viewModel: TonightViewModel,
    nightMode: Boolean,
    onOpenObject: (String) -> Unit,
    onSearch: (String) -> Unit,
    resolveSearch: suspend (objectId: String?, query: String) -> String?,
    onFind: (String) -> Unit,
    onSetLocation: () -> Unit,
    widgetRow: (@Composable () -> Unit)? = null,
    share: TonightShareAction? = null,
) {
    val visible by viewModel.visible.collectAsState()
    val state by viewModel.state.collectAsState()
    // Held back until loaded, so it doesn't open as a title-only sliver and then jump.
    if (!visible || state == null) return
    val renderer = rememberOffscreenRenderer()
    val shareButton = rememberTonightShareButton(state, share, renderer, viewModel::logShare)
    ModalBottomSheet(onDismissRequest = viewModel::close) {
        OffscreenRenderHost(renderer)
        TonightContent(
            state = state,
            nightMode = nightMode,
            onOpenObject = {
                viewModel.logAction(AnalyticsEvents.TONIGHT_ACTION_CARD, it)
                viewModel.leave(TonightExit.CARD, it)
                onOpenObject(it)
            },
            onOpenComingUp = {
                viewModel.logAction(AnalyticsEvents.TONIGHT_ACTION_COMING_UP, it)
                viewModel.leave(TonightExit.CARD, it)
                onOpenObject(it)
            },
            onNoticeFind = { notice, query ->
                val resolve = suspend { resolveSearch(notice.objectId, query) }
                viewModel.findForNotice(query, resolve, onFind, onSearch)
            },
            onFind = { viewModel.find(it, onFind) },
            onOpenPick = {
                viewModel.logAction(AnalyticsEvents.TONIGHT_ACTION_PICK_CARD, it)
                viewModel.leave(TonightExit.CARD, it)
                onOpenObject(it)
            },
            onFindPick = {
                viewModel.logAction(AnalyticsEvents.TONIGHT_ACTION_PICK_FIND, it)
                viewModel.leave(TonightExit.FIND, it)
                onFind(it)
            },
            onSetLocation = {
                viewModel.close()
                onSetLocation()
            },
            onAgreeToClouds = viewModel::agreeToClouds,
            onDeclineClouds = viewModel::declineClouds,
            widgetRow = widgetRow,
            shareButton = shareButton,
        )
    }
}

@Composable
private fun ShareButton(button: TonightShareButtonState) {
    FilledTonalIconButton(
        onClick = button.onClick,
        enabled = !button.busy,
        modifier = Modifier.size(48.dp),
    ) {
        Icon(
            painterResource(Res.drawable.ic_share),
            contentDescription = stringResource(Res.string.tonight_share_button),
        )
    }
}

@Composable
internal fun TonightContent(
    state: TonightState?,
    nightMode: Boolean,
    onOpenObject: (String) -> Unit,
    onOpenComingUp: (String) -> Unit,
    onNoticeFind: (TonightNotice, String) -> Unit,
    onFind: (String) -> Unit,
    onOpenPick: (String) -> Unit,
    onFindPick: (String) -> Unit,
    onSetLocation: () -> Unit,
    onAgreeToClouds: () -> Unit,
    onDeclineClouds: () -> Unit,
    widgetRow: (@Composable () -> Unit)? = null,
    shareButton: TonightShareButtonState? = null,
) {
    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The weight keeps a long date or a large font from pushing the button off the row.
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(Res.string.tonight_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                state?.date?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            shareButton?.let { ShareButton(it) }
        }
        if (state == null) return@Column
        state.header?.let { Header(it) }
        val timeline = state.timeline
        val labels = state.timelineLabels
        if (timeline != null && labels != null) {
            val clouds = state.clouds
            val forecast = clouds as? CloudsState.Forecast
            val cloudSentence = forecast?.let { cloudText(it.sentence) }
            TimelineCard(
                timeline,
                labels,
                pickPending = state.pick == PickState.Loading,
                clouds = clouds,
                cloudSentence = cloudSentence,
            )
            if (forecast != null && cloudSentence != null) CloudLine(cloudSentence, forecast.credit)
            if (clouds == CloudsState.Offer) CloudOffer(onAgreeToClouds, onDeclineClouds)
        }
        if (state.notices.isNotEmpty()) {
            Text(
                stringResource(Res.string.tonight_announcements_heading),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.notices.forEach { Notice(it, onNoticeFind) }
        }
        if (state.rows.isEmpty()) {
            Quiet()
        } else {
            state.rows.forEach { Highlight(it, onOpenObject, onFind) }
        }
        state.pick?.let { PickSection(it, nightMode, onOpenPick, onFindPick, onSetLocation) }
        if (state.comingUp.isNotEmpty()) {
            Text(
                stringResource(Res.string.tonight_coming_up_heading),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.comingUp.forEach { ComingUpItem(it, onOpenComingUp) }
        }
        widgetRow?.invoke()
    }
}

@Composable
private fun Header(header: TonightHeader) {
    val colors = MaterialTheme.colorScheme
    val dark = header.dark
    if (header.sunset != null || dark != null || header.sunrise != null) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            header.sunset?.let {
                HeaderItem(SunsetIcon, colors.primary, it, Res.string.tonight_header_sunset)
            }
            dark?.let {
                HeaderItem(
                    DarkSkyIcon,
                    colors.secondary,
                    formattedStringResource(Res.string.tonight_dark_span, it.start, it.end),
                    Res.string.tonight_header_dark,
                )
            }
            header.sunrise?.let {
                HeaderItem(SunriseIcon, colors.primary, it, Res.string.tonight_header_sunrise)
            }
        }
    }
    val note = header.kind.noteRes()
    note?.let {
        Text(
            stringResource(it),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}

internal fun NightKind.noteRes(): StringResource? =
    when (this) {
        NightKind.NORMAL -> null
        NightKind.NO_FULL_DARKNESS -> Res.string.tonight_no_darkness
        NightKind.MIDNIGHT_SUN -> Res.string.tonight_midnight_sun
        NightKind.POLAR_NIGHT -> Res.string.tonight_polar_night
    }

@Composable
internal fun HeaderItem(
    icon: ImageVector,
    tint: Color,
    time: String,
    caption: StringResource,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Decorative: the caption beside it says the same.
        Icon(icon, contentDescription = null, Modifier.size(22.dp), tint = tint)
        Column {
            Text(time, style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(caption),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Notice(
    notice: TonightNotice,
    onFind: (TonightNotice, String) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            notice.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        if (notice.body.isNotBlank()) {
            Text(notice.body, style = MaterialTheme.typography.bodyMedium)
        }
        notice.searchQuery?.let { query ->
            FindButton { onFind(notice, query) }
        }
    }
}

@Composable
private fun Highlight(
    row: TonightRow,
    onOpenObject: (String) -> Unit,
    onFind: (String) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onOpenObject(row.targetId) }
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .padding(top = 6.dp)
                .size(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.dotColor(row.quality)),
        )
        Column(Modifier.weight(1f, fill = true)) {
            Text(row.text, style = MaterialTheme.typography.bodyLarge)
            if (row.trailing.isNotBlank()) {
                Text(
                    row.trailing,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        FindButton { onFind(row.targetId) }
    }
}

// One style for every Find in the sheet (D151q).
@Composable
internal fun FindButton(onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.heightIn(min = 44.dp)) {
        Icon(FindIcon, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(Res.string.tonight_find))
    }
}

@Composable
private fun Quiet() {
    Text(stringResource(Res.string.tonight_quiet), style = MaterialTheme.typography.bodyLarge)
    Text(
        stringResource(Res.string.tonight_quiet_detail),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ComingUpItem(
    row: ComingUpRow,
    onOpenObject: (String) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onOpenObject(row.targetId) }
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .padding(top = 6.dp)
                .size(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.dotColor(row.dot)),
        )
        Column(Modifier.weight(1f, fill = true)) {
            Text(comingUpName(row), style = MaterialTheme.typography.bodyLarge)
            Text(
                comingUpDetail(row),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            if (row.days == 1) {
                stringResource(Res.string.tonight_tomorrow)
            } else {
                formattedStringResource(Res.string.tonight_in_days, row.days)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun comingUpName(row: ComingUpRow): String =
    when (row.kind) {
        ComingUpKind.SHOWER_PEAK ->
            formattedStringResource(Res.string.countdown_shower_peak, row.title)
        ComingUpKind.NEW_MOON -> stringResource(Res.string.countdown_new_moon)
        ComingUpKind.FULL_MOON -> stringResource(Res.string.countdown_full_moon)
        ComingUpKind.ECLIPSE -> row.title
    }

@Composable
private fun comingUpDetail(row: ComingUpRow): String {
    val extra =
        when {
            row.kind == ComingUpKind.NEW_MOON ->
                stringResource(Res.string.tonight_coming_up_new_moon_detail)
            row.darkSkies -> stringResource(Res.string.tonight_dark_skies)
            else -> null
        }
    return if (extra == null) row.date else "${row.date} · $extra"
}

internal fun ColorScheme.dotColor(quality: Double): Color = dotColor(highlightDot(quality))

/** By day these are the widgets' dot colours; the night scheme makes them red. */
internal fun ColorScheme.dotColor(dot: HighlightDot): Color =
    when (dot) {
        HighlightDot.GOLD -> primary
        HighlightDot.BLUE -> secondary
        HighlightDot.DIM -> outline
    }
