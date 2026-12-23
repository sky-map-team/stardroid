/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.stardroid.analytics.Analytics
import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.analytics.NoOpAnalytics
import com.google.android.stardroid.astronomy.LunarPhase
import com.google.android.stardroid.astronomy.SatellitePass
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.catalog.MeteorShower
import com.google.android.stardroid.catalog.SolarSystemIds
import com.google.android.stardroid.events.CloudForecast
import com.google.android.stardroid.events.ComingUp
import com.google.android.stardroid.events.NightKind
import com.google.android.stardroid.events.NightTimeline
import com.google.android.stardroid.events.NightWindow
import com.google.android.stardroid.events.SkyEvent
import com.google.android.stardroid.events.TonightPick
import com.google.android.stardroid.events.TonightSky
import com.google.android.stardroid.events.comingUp
import com.google.android.stardroid.events.nightTimeline
import com.google.android.stardroid.events.nightWindow
import com.google.android.stardroid.events.tonightSky
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.surfaces.HighlightDot
import com.google.android.stardroid.surfaces.MOON_OBJECT_ID
import com.google.android.stardroid.surfaces.NotificationText
import com.google.android.stardroid.surfaces.dayOffset
import com.google.android.stardroid.surfaces.targetObjectId
import com.google.android.stardroid.ui.CLOUD_FORECAST_PREFERENCE
import com.google.android.stardroid.ui.trackPreferenceChange
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.coroutines.CoroutineContext

/**
 * How many highlights the sheet lists. Deliberately separate from the widget's and the digest's
 * default, so the sheet can show more later without changing them (D149a).
 */
const val SHEET_HIGHLIGHT_LIMIT = 3

/** An announcement as the sheet shows it: localized, with an optional search to run. */
data class TonightNotice(
    val title: String,
    val body: String,
    val searchQuery: String?,
    val objectId: String? = null,
)

/** One highlight, worded in full. [targetId] is the catalog id of the card it opens. */
data class TonightRow(
    val text: String,
    val trailing: String,
    val quality: Double,
    val targetId: String,
)

data class TonightState(
    val date: String?,
    val window: NightWindow?,
    val header: TonightHeader?,
    val timeline: NightTimeline?,
    val timelineLabels: TimelineLabels?,
    val notices: List<TonightNotice>,
    val rows: List<TonightRow>,
    /** Tonight's pick, or the no-location line; null when nothing qualifies (D151 §6.6). */
    val pick: PickState?,
    val comingUp: List<ComingUpRow>,
    /** What the share card draws beyond the rest of the state; null without a location. */
    val share: TonightShareCard? = null,
    /** The cloud forecast, or the offer of it; null draws nothing. */
    val clouds: CloudsState? = null,
)

enum class ComingUpKind { SHOWER_PEAK, NEW_MOON, FULL_MOON, ECLIPSE }

/**
 * One "Coming up" entry (D151). [title] is the shower's name or the eclipse's wording, and empty
 * for a Moon phase, whose name the sheet takes from its own strings. [days] counts local calendar
 * days from today.
 */
data class ComingUpRow(
    val kind: ComingUpKind,
    val title: String,
    val date: String,
    val days: Int,
    val darkSkies: Boolean,
    val dot: HighlightDot,
    val targetId: String,
)

/** How a tap left the sheet, so the sheet knows what to come back from (D151p). */
enum class TonightExit {
    /** An info card opened from a highlight, the pick or a Coming up row. */
    CARD,
    FIND,
}

/** The platform's wording for the sheet: the shared sentences and its own clock and date. */
class TonightWords(
    val text: NotificationText,
    val formatTime: (Instant) -> String,
    val formatDate: (LocalDate) -> String,
    /** The date with its year, in the device's order and words: "Sat 13 Dec 2026". */
    val formatDateMedium: (LocalDate) -> String,
    /** An hour of the day, 0 to 23, the way the device's clock shows it: "18" or "6 PM". */
    val formatHour: (Int) -> String,
)

/**
 * The Tonight sheet (D149): tonight's highlights in full, the sun times, any active
 * announcements and tonight's pick. Read-only; the wording is the shared [NotificationText], so
 * it can't disagree with the widget or the digest.
 */
class TonightViewModel(
    private val now: () -> Instant,
    private val location: suspend () -> LatLong?,
    private val showers: suspend () -> List<MeteorShower>,
    private val passes: suspend (LatLong) -> List<SatellitePass>,
    private val notices: suspend () -> List<TonightNotice>,
    private val words: suspend () -> TonightWords,
    /** [pickInputs], read as the warm-up reads them, so the two share the cache's key. */
    private val pickInputs: suspend (LatLong) -> PickInputs,
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
    private val limit: Int = SHEET_HIGHLIGHT_LIMIT,
    /** The bundled photo for a catalog id (a planet's tile), or null; null means no photos. */
    private val tileImage: (suspend (String) -> String?)? = null,
    private val computeContext: CoroutineContext = Dispatchers.Default,
    private val analytics: Analytics = NoOpAnalytics,
    // The app's one TonightPickCache, which the warm-up also fills (D151m).
    private val pick: suspend (NightWindow, PickInputs) -> TonightPick? = TonightPickCache()::pick,
    /** The cloud forecast (cloud-forecast.md); null where the platform supplies none. */
    private val cloudSource: TonightClouds? = null,
) : ViewModel() {
    private companion object {
        val EMPTY =
            TonightState(null, null, null, null, null, emptyList(), emptyList(), null, emptyList())
    }

    private val _visible = MutableStateFlow(false)
    val visible: StateFlow<Boolean> = _visible.asStateFlow()

    private val _state = MutableStateFlow<TonightState?>(null)
    val state: StateFlow<TonightState?> = _state.asStateFlow()

    // Kept apart from the states built in stages below, and applied to each by [emit], so no
    // stage can drop it.
    private var clouds: CloudsState? = null
        set(value) {
            field = value
            _state.value = _state.value?.copy(clouds = value)
        }

    /** What a forecast is asked for and drawn on. */
    private class CloudInputs(
        val location: LatLong,
        val window: NightWindow,
        val formatTime: (Instant) -> String,
    )

    // The open sheet's, once its first state is out; null if it has no timeline.
    private var cloudInputs: CloudInputs? = null
    private var cloudLoad: Job? = null

    // The last answer to the offer. Waited for before reading the setting; if saving failed, the
    // setting still says unasked and the offer comes back.
    private var savingAnswer: Job? = null

    private var loading: Job? = null
    private var noticeFind: Job? = null

    // Set when a tap in the sheet closed it; ending that trip brings the sheet back (D151p).
    // Keyed to the object, so a card or search started elsewhere meanwhile can't consume it.
    // Only by id, though: the same object's card or search from elsewhere would; accepted, as it
    // needs the sheet's own to have gone without ever being reported.
    private data class Trip(
        val exit: TonightExit,
        val objectId: String,
        // CARD only: the card has appeared, so a card change is its see-also and moves the key.
        val shown: Boolean = false,
    )

    private var trip: Trip? = null

    internal val pendingReturn: TonightExit? get() = trip?.exit

    /** [source] is one of `AnalyticsEvents.TONIGHT_SOURCE_*`. */
    fun open(source: String) {
        analytics.trackEvent(
            AnalyticsEvents.TONIGHT_SHEET_OPENED_EVENT,
            mapOf(AnalyticsEvents.TONIGHT_SOURCE to source),
        )
        trip = null
        _state.value = null
        clouds = null
        show()
    }

    private fun show() {
        _visible.value = true
        loading?.cancel()
        cloudLoad?.cancel()
        cloudInputs = null
        loading =
            viewModelScope.launch {
                // Opened from a notification tap: a catalog or I/O failure shows an empty sheet
                // rather than taking the app down.
                val built = guarded { build() }
                // A returning sheet keeps its last pick until the new one is in, so the pick
                // doesn't flash back to the placeholder; the rest is fresh.
                val oldPick = _state.value?.pick?.takeIf { built?.finish != null }
                val fresh = built?.state ?: EMPTY
                val answerBefore = savingAnswer
                val firstClouds = built?.clouds?.let { cloudsWithoutRequest(it) }
                // An answer tapped during that read makes its result stale: loadClouds reads again.
                val answeredSince = built?.clouds != null && savingAnswer !== answerBefore
                if (!answeredSince) clouds = firstClouds
                emit(if (oldPick != null) fresh.copy(pick = oldPick) else fresh)
                if (built == null) return@launch
                cloudInputs = built.clouds
                if (firstClouds == CloudsState.Loading || answeredSince) loadClouds()
                // Off the first render's path: the Moon and the photo lookups would delay the sheet.
                val share = built.share()
                _state.value = _state.value?.copy(share = share)
                // The pick can take over a second the first time, so the sheet shows first.
                val finish = built.finish ?: return@launch
                // finish() rebuilds from the pre-share state, so the share card is re-attached.
                emit((guarded { finish() } ?: built.state.copy(pick = null)).copy(share = share))
            }
    }

    private fun emit(state: TonightState) {
        _state.value = state.copy(clouds = clouds)
    }

    private suspend fun cloudsWithoutRequest(inputs: CloudInputs): CloudsState? {
        val source = cloudSource ?: return null
        savingAnswer?.join()
        return guarded {
            if (!forecastCanHelp(inputs.window, now())) return@guarded null
            if (source.offered()) return@guarded CloudsState.Offer
            val cached = source.cached(inputs.location)
            cached.forecast?.let { shownClouds(it, inputs) }
                ?: CloudsState.Loading.takeIf { cached.requestFollows }
        }
    }

    private fun shownClouds(
        forecast: CloudForecast,
        inputs: CloudInputs,
    ): CloudsState? = cloudsState(forecast, inputs.window, now(), inputs.formatTime)

    private suspend fun fetchClouds(inputs: CloudInputs) {
        val result =
            guarded {
                cloudSource?.fetch(inputs.location)?.let { shownClouds(it, inputs) }
            }
        // A source that ignores cancellation must not write to a newer sheet.
        currentCoroutineContext().ensureActive()
        clouds = result
    }

    /** Reads the clouds again for the sheet as it stands; the rest of it is left alone. */
    private fun loadClouds() {
        val inputs = cloudInputs ?: return
        cloudLoad?.cancel()
        cloudLoad =
            viewModelScope.launch {
                val first = cloudsWithoutRequest(inputs)
                currentCoroutineContext().ensureActive()
                clouds = first
                if (first == CloudsState.Loading) fetchClouds(inputs)
            }
    }

    /** Turn on, in the first-use dialog: remembers it and loads the forecast into the sheet. */
    fun agreeToClouds() = answerClouds(CloudsState.Loading, on = true) { it.agree() }

    /** Not now, in the first-use dialog: the offer doesn't come back. */
    fun declineClouds() = answerClouds(null, on = false) { it.decline() }

    private fun answerClouds(
        meanwhile: CloudsState?,
        on: Boolean,
        save: suspend (TonightClouds) -> Unit,
    ) {
        val source = cloudSource ?: return
        clouds = meanwhile
        // Not cloudLoad: closing the sheet must not lose the answer.
        savingAnswer =
            viewModelScope.launch {
                guarded {
                    save(source)
                    analytics.trackPreferenceChange(CLOUD_FORECAST_PREFERENCE, on)
                }
            }
        loadClouds()
    }

    /** Closes the sheet for [objectId]'s card or Find; ending that reopens it (D151p). */
    fun leave(
        exit: TonightExit,
        objectId: String,
    ) {
        hide()
        trip = Trip(exit, objectId)
    }

    /**
     * A card appeared on the map: the sheet's own, a see-also from it (which moves the key), or an
     * unrelated one before the sheet's own appeared, which ends the trip.
     */
    fun cardShown(objectId: String) {
        val t = trip?.takeIf { it.exit == TonightExit.CARD } ?: return
        trip =
            when {
                t.shown -> t.copy(objectId = objectId)
                t.objectId == objectId -> t.copy(shown = true)
                else -> null
            }
    }

    /** The map's card went, however it was closed: back to the sheet if the sheet opened it. */
    fun cardClosed(objectId: String) {
        val t = trip ?: return
        if (t.exit == TonightExit.CARD && t.shown && t.objectId == objectId) reopen()
    }

    /** A search began; one for anything but the sheet's Find ends the trip. */
    fun searchStarted(objectId: String?) {
        val t = trip ?: return
        if (t.exit == TonightExit.FIND && t.objectId != objectId) trip = null
    }

    /**
     * A search ended: by Back ([back] true), which returns to the sheet if the sheet started it,
     * or any other way (its cancel button, or cleared by code), which ends the trip.
     */
    fun searchEnded(
        objectId: String?,
        back: Boolean,
    ) {
        val t = trip ?: return
        if (t.exit != TonightExit.FIND || t.objectId != objectId) return
        if (back) reopen() else trip = null
    }

    // Not logged as an open: it is the same visit to the sheet.
    private fun reopen() {
        trip = null
        show()
    }

    /** The share icon was tapped; nothing about the card or the place is recorded. */
    fun logShare() {
        analytics.trackEvent(AnalyticsEvents.TONIGHT_SHARE_EVENT)
    }

    /** A tap in the sheet; [action] is one of `AnalyticsEvents.TONIGHT_ACTION_*`. */
    fun logAction(
        action: String,
        objectId: String,
    ) {
        analytics.trackEvent(
            AnalyticsEvents.TONIGHT_ACTION_EVENT,
            mapOf(
                AnalyticsEvents.TONIGHT_ACTION to action,
                AnalyticsEvents.OBJECT_INFO_ID to objectId,
            ),
        )
    }

    /** A highlight row's Find, or a notice's that resolved to [objectId]. */
    fun find(
        objectId: String,
        onFind: (String) -> Unit,
    ) {
        logAction(AnalyticsEvents.TONIGHT_ACTION_FIND, objectId)
        leave(TonightExit.FIND, objectId)
        onFind(objectId)
    }

    /**
     * A notice's Find. A target that [resolve]s to one object goes the way a row's Find does, so
     * Back returns to the sheet; any other query is a plain search, with no return trip.
     */
    fun findForNotice(
        query: String,
        resolve: suspend () -> String?,
        onFind: (String) -> Unit,
        onSearch: (String) -> Unit,
    ) {
        noticeFind?.cancel()
        noticeFind =
            viewModelScope.launch {
                val id = guarded { resolve() }
                noticeFind = null
                if (id != null) {
                    find(id, onFind)
                } else {
                    close()
                    onSearch(query)
                }
            }
    }

    fun close() {
        hide()
        trip = null
    }

    // Also drops a notice's Find still resolving, so it can't act after the sheet has gone.
    private fun hide() {
        loading?.cancel()
        cloudLoad?.cancel()
        cloudInputs = null
        noticeFind?.cancel()
        _visible.value = false
    }

    /** The sheet without its pick, and how to finish it once the pick is worked out (D151m). */
    private class Built(
        val state: TonightState,
        val finish: (suspend () -> TonightState)?,
        val share: suspend () -> TonightShareCard?,
        /** Null without a timeline to draw clouds on. */
        val clouds: CloudInputs? = null,
    )

    private suspend fun build(): Built {
        val at = now()
        val where = location()
        val showerList = showers()
        val zone = zone()
        val sky =
            tonightSky(
                at,
                where,
                showerList,
                zone = zone,
                passes = where?.let { passes(it) }.orEmpty(),
                limit = maxOf(limit, SHARE_HIGHLIGHT_FETCH),
            )
        // The sheet lists [limit]; the extra highlights are for the share card's tiles.
        val shown = sky.highlights.take(limit)
        val wording = words()
        val text = wording.text
        val format = wording.formatTime
        val today = at.toLocalDateTime(zone).date
        // Not sky.sunset: after dark that is tomorrow's, and the sheet wants tonight's (D151 §4.2).
        val window =
            where?.let { guarded { withContext(computeContext) { nightWindow(at, it) } } }
        // The timeline and the pick both need a night with darkness in it.
        val night = window?.takeIf { it.kind != NightKind.MIDNIGHT_SUN }

        suspend fun timelineWith(pick: TonightPick?): Pair<NightTimeline, TimelineLabels?>? {
            if (where == null || night == null) return null
            val timeline =
                guarded {
                    withContext(computeContext) {
                        nightTimeline(
                            night,
                            where,
                            shown,
                            objectId = { it.targetObjectId },
                            pick = pick,
                        )
                    }
                } ?: return null
            val labels =
                guarded {
                    timelineLabels(
                        timeline,
                        shown,
                        at,
                        zone,
                        text,
                        format,
                        wording.formatHour,
                        pick,
                    )
                }
            return timeline to labels
        }

        val timeline = timelineWith(null)
        val state =
            TonightState(
                date = wording.formatDate(today),
                window = window,
                header = window?.let { tonightHeader(it, format) },
                timeline = timeline?.first,
                timelineLabels = timeline?.second,
                // A bad announcement source must not hide the highlights.
                notices = guarded { notices() } ?: emptyList(),
                rows =
                    shown.map {
                        val line = text.highlight(it)
                        TonightRow(line.text, line.trailing, it.quality, it.targetObjectId)
                    },
                pick =
                    when {
                        where == null -> PickState.NoLocation
                        night == null -> null
                        else -> PickState.Loading
                    },
                comingUp =
                    guarded {
                        comingUp(at, where, showerList, zone, shown = shown)
                            .map { comingUpRow(it, at, zone, text, wording.formatDate) }
                    } ?: emptyList(),
            )
        val share: suspend () -> TonightShareCard? = {
            guarded {
                withContext(computeContext) { shareCard(at, where, sky, state, wording, zone) }
            }
        }
        if (where == null || night == null) return Built(state, share = share, finish = null)
        val finish: suspend () -> TonightState = {
            val pick = guarded { tonightPick(night, where) }
            val withPick = if (pick == null) timeline else timelineWith(pick) ?: timeline
            state.copy(
                timeline = withPick?.first,
                timelineLabels = withPick?.second,
                pick = pick?.let { guarded { pickCard(it, at, where, text, format) } },
            )
        }
        val clouds = timeline?.second?.let { CloudInputs(where, night, format) }
        return Built(state, share = share, finish = finish, clouds = clouds)
    }

    private suspend fun shareCard(
        at: Instant,
        where: LatLong?,
        sky: TonightSky,
        state: TonightState,
        wording: TonightWords,
        zone: TimeZone,
    ): TonightShareCard? {
        if (where == null) return null
        val images =
            tileImage?.let { lookup ->
                sky.highlights
                    .filterIsInstance<SkyEvent.WellPlacedPlanet>()
                    .map { it.targetObjectId }
                    .associateWith { guarded { lookup(it) } }
            }.orEmpty()
        return tonightShareCard(
            at = at,
            location = where,
            highlights = sky.highlights,
            date = wording.formatDateMedium(at.toLocalDateTime(zone).date),
            comingUp = state.comingUp,
            dull = !sky.worthAnnouncing,
            text = wording.text,
            formatTime = wording.formatTime,
            formatDate = wording.formatDate,
            zone = zone,
            imageFor = images::get,
        )
    }

    private suspend fun tonightPick(
        night: NightWindow,
        where: LatLong,
    ): TonightPick? = withContext(computeContext) { pick(night, pickInputs(where)) }

    private fun comingUpRow(
        event: ComingUp,
        at: Instant,
        zone: TimeZone,
        text: NotificationText,
        formatDate: (LocalDate) -> String,
    ): ComingUpRow {
        fun row(
            kind: ComingUpKind,
            targetId: String,
            title: String = "",
            darkSkies: Boolean = false,
            dot: HighlightDot = HighlightDot.GOLD,
            date: LocalDate = event.time.toLocalDateTime(zone).date,
        ) = ComingUpRow(
            kind = kind,
            title = title,
            date = formatDate(date),
            days = dayOffset(at, event.time, zone),
            darkSkies = darkSkies,
            dot = dot,
            targetId = targetId,
        )
        return when (event) {
            is ComingUp.ShowerPeak ->
                row(
                    ComingUpKind.SHOWER_PEAK,
                    event.shower.id.value,
                    title = event.shower.name,
                    darkSkies = event.darkPeak,
                    // The peak instant is the evening the night starts; the date shown is the
                    // one the night ends on, as the peak is announced.
                    date = event.time.toLocalDateTime(zone).date.plus(1, DateTimeUnit.DAY),
                )
            is ComingUp.MoonPhase ->
                row(
                    if (event.phase == LunarPhase.NEW) {
                        ComingUpKind.NEW_MOON
                    } else {
                        ComingUpKind.FULL_MOON
                    },
                    MOON_OBJECT_ID,
                    dot = HighlightDot.BLUE,
                )
            is ComingUp.LunarEclipse ->
                row(
                    ComingUpKind.ECLIPSE,
                    MOON_OBJECT_ID,
                    title = text.eclipseType(event.circumstances),
                )
            is ComingUp.SolarEclipse ->
                row(
                    ComingUpKind.ECLIPSE,
                    SolarSystemIds.idFor(SolarSystemBody.SUN).value,
                    title = text.solarEclipseType(event.circumstances),
                )
        }
    }

    private suspend fun <T> guarded(block: suspend () -> T): T? =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Silent on purpose: commonMain has no logger, and no analytics may carry this.
            null
        }
}
