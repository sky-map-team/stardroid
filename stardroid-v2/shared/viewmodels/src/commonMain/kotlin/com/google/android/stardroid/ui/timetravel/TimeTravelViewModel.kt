/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.timetravel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.stardroid.analytics.Analytics
import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.analytics.NoOpAnalytics
import com.google.android.stardroid.astronomy.Ephemeris
import com.google.android.stardroid.astronomy.LunarPhase
import com.google.android.stardroid.astronomy.RiseSetIndicator
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.astronomy.nextLunarPhaseEvent
import com.google.android.stardroid.astronomy.nextRiseSetTime
import com.google.android.stardroid.astronomy.nextSolarEclipse
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.MeteorShower
import com.google.android.stardroid.events.SOLAR_ECLIPSE_MIN_OBSCURATION
import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.events.nextMajorShowerPeak
import com.google.android.stardroid.events.nextVisibleLunarEclipse
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.time.TimeController
import com.google.android.stardroid.time.TimeTravelEventType
import com.google.android.stardroid.time.TimeTravelState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** About 20 years: places such as Tokyo can wait longer than the solver's default for one. */
private const val SOLAR_ECLIPSE_NEW_MOONS_SEARCHED = 250

private val NOW_MARK_REFRESH = 1.minutes

/** About 5 km: bands and ticks move by seconds over that, and GPS jitter stays inside it. */
private const val OVERLAY_LOCATION_STEP_DEG = 0.05

private val OVERLAY_LOCATION_SETTLE = 1.seconds

private fun LatLong.snapped() =
    LatLong(
        (latitudeDeg / OVERLAY_LOCATION_STEP_DEG).roundToLong() * OVERLAY_LOCATION_STEP_DEG,
        (longitudeDeg / OVERLAY_LOCATION_STEP_DEG).roundToLong() * OVERLAY_LOCATION_STEP_DEG,
    )

/**
 * Every overlay cache is keyed on the exact place, so a drifting fix should rarely reach them;
 * one sitting on a cell boundary can still flip cells. The first place goes straight through;
 * later ones wait for the fix to settle.
 */
@OptIn(FlowPreview::class)
private fun stableLocations(raw: Flow<LatLong>): Flow<LatLong> {
    val snapped = raw.map { it.snapped() }.distinctUntilChanged()
    return flow {
        emit(snapped.first())
        emitAll(snapped.debounce(OVERLAY_LOCATION_SETTLE))
    }
}

/** Only bounds the search: a lunar eclipse with the Moon up comes far sooner everywhere. */
private val LUNAR_ECLIPSE_SEARCH = (20 * 365).days

/** An event this close to the time searched from is the one it is already at, not the next one. */
internal val ARRIVAL_SLACK = 1.minutes

/** Where a jump-sheet event leads: the instant, and the object to aim at on arrival. */
data class TimeTravelDestination(
    val time: Instant,
    val searchTarget: CelestialObjectId?,
)

/** What a relative event is searched against: where, in which zone, and which showers. */
data class ResolveContext(
    val observer: LatLong,
    val zone: TimeZone,
    val showers: List<MeteorShower>,
)

/**
 * What the track overlay needs from the app: the picker's presets, how to look up an object's
 * catalog facts, and where the observer is. [locations] may be noisy; the view-model rounds and
 * debounces it. The work runs on [dispatcher].
 */
class ScrubberOverlaySource(
    val presets: List<TimeTravelPreset>,
    val objectRef: suspend (CelestialObjectId) -> ScrubberObjectRef?,
    val locations: Flow<LatLong>,
    val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    val logError: (message: String, cause: Throwable) -> Unit = { _, _ -> },
)

/** A one-shot cue the map screen renders as v1's travel flash + toast. */
sealed interface TravelEffect {
    /** Entering travel toward [destination] ("Traveling through time to %s ..."). */
    data class Travel(val destination: Instant) : TravelEffect

    /** Coming home ("Back to the present ..."). */
    data object Return : TravelEffect
}

/**
 * The time state machine (layers-and-app.md): normal ↔ transitioning ↔ travelling, rate
 * stepping, and preset-event resolution. All clock authority lives in the app-scoped
 * [TimeController] — this ViewModel is the map screen's handle on it, so the state survives
 * activity recreation with the clock itself.
 */
class TimeTravelViewModel(
    private val timeController: TimeController,
    private val ephemeris: Ephemeris,
    meteorShowers: Flow<List<MeteorShower>>,
    private val analytics: Analytics = NoOpAnalytics,
    private val location: () -> LatLong = { LatLong(0.0, 0.0) },
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
    private val scrubberOverlaySource: ScrubberOverlaySource? = null,
) : ViewModel() {
    // Loaded up front so that picking a preset can resolve synchronously.
    private val showers: StateFlow<List<MeteorShower>> =
        meteorShowers.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val state: StateFlow<TimeTravelState> = timeController.state

    /** Playback rate in simulated seconds per wall second; 0 while frozen. */
    val rateSecondsPerSecond: StateFlow<Double> = timeController.rateSecondsPerSecond

    /** The speed Play resumes at, shown on the rate pill while paused. */
    val playRate: StateFlow<Double> = timeController.playRate

    private val _span = MutableStateFlow(ScrubberWindow.DEFAULT_SPAN)

    /** The scrubber's zoom; kept for this ViewModel's life, so a later trip reuses it. */
    val span: StateFlow<ScrubberSpan> = _span.asStateFlow()

    private val _window = MutableStateFlow(windowAround(timeController.now(), _span.value))

    /** The stretch of time the scrubber track shows. */
    val window: StateFlow<TimeSpan> = _window.asStateFlow()

    private val _scrubberObject = MutableStateFlow<CelestialObjectId?>(null)

    /** The object whose up-times the track strip shows; null shows no strip. */
    val scrubberObject: StateFlow<CelestialObjectId?> = _scrubberObject.asStateFlow()

    fun setScrubberObject(id: CelestialObjectId?) {
        _scrubberObject.value = id
    }

    /**
     * What the track draws under the thumb for [window]; empty until the first compute, and
     * for a window the state was not computed for, so the track never shows another window's.
     */
    val scrubberOverlay: StateFlow<ScrubberOverlayState> =
        scrubberOverlaySource?.let { source ->
            ScrubberOverlay(
                scope = viewModelScope,
                window = _window,
                location = stableLocations(source.locations),
                // Read once, as the player reads its own, so bands and day columns agree.
                zone = flow { emit(zone()) },
                showers = showers,
                selected = _scrubberObject,
                dispatcher = source.dispatcher,
                presets = source.presets,
                resolve = { preset, from, context ->
                    resolveDestination(
                        preset.type,
                        preset.timestamp,
                        preset.searchTarget,
                        from,
                        context,
                    )
                },
                objectRef = source.objectRef,
                ephemeris = ephemeris,
                logError = source.logError,
            ).state
        } ?: MutableStateFlow(ScrubberOverlayState.EMPTY)

    /** The clock when the current drag began; null between drags. Main thread only. */
    private var dragStart: Instant? = null

    /** The present's place across [window] (0..1), or null when it is outside the window. */
    fun nowMark(): Double? = ScrubberWindow.nowMark(_window.value, timeController.wallNow())

    /**
     * [nowMark] kept current: re-read every [NOW_MARK_REFRESH] and whenever the window moves, so
     * the mark keeps advancing while time is paused. Idle while nothing collects it.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val liveNowMark: StateFlow<Double?> =
        _window
            .flatMapLatest {
                flow {
                    while (true) {
                        emit(nowMark())
                        delay(NOW_MARK_REFRESH)
                    }
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), nowMark())

    /**
     * The travel-aware clock readout for the time-player bar (fast ticks while travelling). While
     * it is collected it also pages the window along with playback.
     */
    val currentTime: StateFlow<Instant> =
        timeController.times
            .onEach { pageAlong(it) }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(),
                timeController.now(),
            )

    private val _effects = MutableSharedFlow<TravelEffect>(extraBufferCapacity = 4)

    /** Flash-and-toast cues; v1 fired them on travel and return, never on "start from now". */
    val effects: SharedFlow<TravelEffect> = _effects.asSharedFlow()

    private val _searchTargets = MutableSharedFlow<CelestialObjectId>(extraBufferCapacity = 1)

    /**
     * The travelled-to event's object, emitted once the clock has *arrived* — v1 posted its
     * search 3 s out so the solar system had moved to the destination time before the target
     * position was read.
     */
    val searchTargets: SharedFlow<CelestialObjectId> = _searchTargets.asSharedFlow()

    private var searchJob: Job? = null

    /** The wall-clock now (greys out past fixed events in the picker). */
    fun wallTime(): Instant = timeController.wallNow()

    /**
     * Seeds the jump sheet at the live app clock: the simulated instant while travelling (so
     * re-opening it adjusts from where you are, not the present), else the wall now.
     */
    fun pickerSeed(): Instant = timeController.now()

    /**
     * Resolves a jump-sheet event to where it leads: [resolve]'s instant, and the object to aim at,
     * which is the event's own [searchTarget] except for the next major shower, whose radiant
     * depends on which shower that turns out to be.
     */
    fun resolveDestination(
        type: TimeTravelEventType,
        timestamp: Instant?,
        searchTarget: CelestialObjectId?,
        from: Instant = timeController.now(),
        context: ResolveContext = currentContext(),
    ): TimeTravelDestination? =
        if (type == TimeTravelEventType.NEXT_MAJOR_SHOWER_PEAK) {
            nextMajorShowerHere(from, context)?.let { (shower, peak) ->
                TimeTravelDestination(peak, shower.id)
            }
        } else {
            resolve(type, timestamp, from, context)?.let { TimeTravelDestination(it, searchTarget) }
        }

    /**
     * Resolves a jump-sheet event (its [type], and its [timestamp] if fixed) to its target instant.
     * Relative events ("next full moon") resolve from [from], by default the app clock's now, so
     * while travelling they look forward from the visited time rather than snapping back to the
     * present. Eclipses and shower peaks are always later than [from], so picking one again after
     * travelling to it moves on to the following one. `NOW` is the wall clock whatever [from] is.
     * [context] is where, in which zone and with which showers to search; by default the live ones.
     *
     * Null when there is nothing to go to: the sun doesn't rise or set within a day at the
     * observer's location (v1's "sun will not set" toast), no eclipse is found within the
     * search window, no major shower can be watched there, or the showers haven't loaded yet.
     */
    fun resolve(
        type: TimeTravelEventType,
        timestamp: Instant?,
        from: Instant = timeController.now(),
        context: ResolveContext = currentContext(),
    ): Instant? =
        when (type) {
            TimeTravelEventType.NOW -> timeController.wallNow()
            TimeTravelEventType.NEXT_SUNRISE -> nextSunEvent(RiseSetIndicator.RISE, from, context)
            TimeTravelEventType.NEXT_SUNSET -> nextSunEvent(RiseSetIndicator.SET, from, context)
            TimeTravelEventType.NEXT_FULL_MOON ->
                nextLunarPhaseEvent(LunarPhase.FULL, from, ephemeris)
            TimeTravelEventType.NEXT_NEW_MOON ->
                nextLunarPhaseEvent(LunarPhase.NEW, from, ephemeris)
            TimeTravelEventType.NEXT_LUNAR_ECLIPSE -> nextLunarEclipseHere(from, context)
            TimeTravelEventType.NEXT_SOLAR_ECLIPSE -> nextSolarEclipseHere(from, context)
            TimeTravelEventType.NEXT_MAJOR_SHOWER_PEAK -> nextMajorShowerHere(from, context)?.second
            TimeTravelEventType.FIXED -> requireNotNull(timestamp) { "FIXED needs a timestamp" }
        }

    /** The live location, zone and showers, to read on the main thread and resolve with elsewhere. */
    fun resolveContext(): ResolveContext = currentContext()

    private fun currentContext() = ResolveContext(location(), zone(), showers.value)

    private fun nextLunarEclipseHere(
        from: Instant,
        context: ResolveContext,
    ): Instant? {
        val horizon = from + LUNAR_ECLIPSE_SEARCH
        return firstAhead(
            from,
            search = { searchFrom ->
                nextVisibleLunarEclipse(searchFrom, context.observer, horizon)
            },
            time = { it.greatestEclipse },
            resumeFrom = { (it.penumbralEnd ?: it.greatestEclipse) + 1.hours },
        )?.greatestEclipse
    }

    private fun nextSolarEclipseHere(
        from: Instant,
        context: ResolveContext,
    ): Instant? =
        firstAhead(
            from,
            search = { searchFrom ->
                nextSolarEclipse(
                    searchFrom,
                    context.observer,
                    SOLAR_ECLIPSE_MIN_OBSCURATION,
                    SOLAR_ECLIPSE_NEW_MOONS_SEARCHED,
                )
            },
            time = { it.greatestEclipse },
            resumeFrom = { it.visibleEnd + 1.hours },
        )?.greatestEclipse

    private fun nextMajorShowerHere(
        from: Instant,
        context: ResolveContext,
    ): Pair<MeteorShower, Instant>? =
        firstAhead(
            from,
            search = { searchFrom ->
                nextMajorShowerPeak(
                    searchFrom,
                    context.showers,
                    context.observer,
                    context.zone,
                    ephemeris,
                )
            },
            time = { (_, peak) -> peak },
            // The next day, so the search moves past this peak's date.
            resumeFrom = { (_, peak) -> peak + 1.days },
        )

    /**
     * The first event [search] finds whose [time] is still ahead of [from]. The solvers also
     * return one under way, so when that is what comes back, searches again from [resumeFrom]:
     * that is past the event's end, so the second result is ahead too.
     */
    private fun <T : Any> firstAhead(
        from: Instant,
        search: (searchFrom: Instant) -> T?,
        time: (T) -> Instant,
        resumeFrom: (T) -> Instant,
    ): T? {
        val found = search(from) ?: return null
        if (time(found) > from + ARRIVAL_SLACK) return found
        return search(resumeFrom(found))
    }

    private fun nextSunEvent(
        indicator: RiseSetIndicator,
        from: Instant,
        context: ResolveContext,
    ): Instant? =
        nextRiseSetTime(
            SolarSystemBody.SUN,
            from,
            context.observer,
            indicator,
            ephemeris,
        )

    /**
     * [eventKey] names the picker preset for the analytics funnel (a resource entry name,
     * locale-independent); null means a hand-edited date/time — v1 logged the same event
     * either way. [searchTarget] aims the map at the event's object after arrival.
     */
    fun goTo(
        target: Instant,
        eventKey: String? = null,
        searchTarget: CelestialObjectId? = null,
    ) {
        trackTravel(eventKey)
        timeController.goTimeTravel(target)
        recentreToContain(target)
        _effects.tryEmit(TravelEffect.Travel(target))
        searchJob?.cancel()
        if (searchTarget != null) {
            searchJob =
                viewModelScope.launch {
                    // Wait out the transition; if the user bails home first, drop the search.
                    val settled = timeController.state.first { it != TimeTravelState.TRANSITIONING }
                    if (settled == TimeTravelState.TRAVELLING) {
                        _searchTargets.emit(searchTarget)
                    }
                }
        }
    }

    /**
     * The clock button: starts a trip at the present instant, paused, so the player opens on now.
     * Mid-trip it changes nothing, so reopening the player keeps the time travelled to.
     */
    fun enter() {
        if (state.value == TimeTravelState.REAL_TIME) goToNow()
    }

    /** Travel to the present instant, frozen, with no effects (v1's "Start from now"). */
    fun goToNow() {
        trackTravel("now")
        searchJob?.cancel()
        val now = timeController.wallNow()
        timeController.goTimeTravel(now)
        recentre(now)
    }

    fun returnToRealTime() {
        timeController.returnToRealTime()
        _effects.tryEmit(TravelEffect.Return)
    }

    /**
     * Scrubber drag: jumps to [target] with no glide or effects, and leaves time paused. The user
     * has taken over, so a pending search from [goTo] is dropped.
     */
    fun seekTo(target: Instant) {
        searchJob?.cancel()
        timeController.seekTo(target)
    }

    /** Chooses the zoom and centres the window on the app clock's current time. */
    fun setSpan(span: ScrubberSpan) {
        _span.value = span
        dragStart = null
        recentre(timeController.now())
    }

    /** Mid-drag: the thumb at [fraction] of the track (clamped) seeks the clock there. */
    fun onScrub(fraction: Double) {
        val target = ScrubberWindow.timeAt(_window.value, fraction)
        val start = dragStart ?: timeController.now().also { dragStart = it }
        seekTo(if (_span.value.wholeDays) snapToDays(start, target) else target)
    }

    /** [target] moved to the nearest whole local day from [start], at [start]'s time of day. */
    private fun snapToDays(
        start: Instant,
        target: Instant,
    ): Instant {
        val zone = zone()
        val from = start.toLocalDateTime(zone)
        val days = ((target - start) / 1.days).roundToInt()
        return from.date.plus(days, DateTimeUnit.DAY).atTime(from.time).toInstant(zone)
    }

    /**
     * Release at [fraction]: in the outer tenth the window moves to the time under the thumb.
     * Tonight steps to the next or previous night instead, as the thumb cannot leave one, and the
     * clock moves to that night's near edge so the thumb sits where the drag came from.
     */
    fun onScrubEnd(fraction: Double) {
        dragStart = null
        if (!ScrubberWindow.shouldRecentre(fraction)) return
        val window = _window.value
        if (_span.value == ScrubberSpan.TONIGHT) {
            val forward = ScrubberWindow.clamp(fraction) > 0.5
            val next = ScrubberWindow.adjacentNight(window, forward, location(), ephemeris)
            _window.value = next
            seekTo(if (forward) next.start else next.end)
        } else {
            recentre(ScrubberWindow.timeAt(window, fraction))
        }
    }

    /**
     * After [onScrubEnd], a release still moving at [widthsPerSecond] track widths a second
     * (positive forward) plays at the named speed [ScrubberFling] maps it to; slower does nothing.
     */
    fun onFling(widthsPerSecond: Double) {
        val window = _window.value
        val seconds = (window.end - window.start).inWholeSeconds.toDouble()
        ScrubberFling.rateFor(widthsPerSecond, seconds)?.let(timeController::setRate)
    }

    private fun recentre(centre: Instant) {
        _window.value = windowAround(centre, _span.value)
    }

    /**
     * Recentres on [time], widening to the day span when the Tonight window around it would leave
     * it out (a daytime solar eclipse), so a jump arrives with the thumb on the track.
     */
    private fun recentreToContain(time: Instant) {
        recentre(time)
        if (time !in _window.value) {
            _span.value = ScrubberSpan.ONE_DAY
            recentre(time)
        }
    }

    private fun windowAround(
        centre: Instant,
        span: ScrubberSpan,
    ): TimeSpan = ScrubberWindow.windowFor(centre, span, location(), ephemeris)

    /**
     * While playing, when [time] leaves the window the window recentres on it. Tonight holds whole
     * nights, so in the day between two it waits on the night ahead in the direction of play.
     */
    private fun pageAlong(time: Instant) {
        val rate = timeController.rateSecondsPerSecond.value
        val window = _window.value
        if (rate == 0.0 || state.value != TimeTravelState.TRAVELLING || time in window) return
        when {
            _span.value != ScrubberSpan.TONIGHT -> recentre(time)
            rate > 0 && time > window.end -> recentre(time)
            rate < 0 && time < window.start -> _window.value = nightAtOrBefore(time)
        }
    }

    /** The Tonight window holding [time], or in daytime the night before it. */
    private fun nightAtOrBefore(time: Instant): TimeSpan {
        val night = windowAround(time, ScrubberSpan.TONIGHT)
        return if (time < night.start) {
            ScrubberWindow.adjacentNight(night, false, location(), ephemeris)
        } else {
            night
        }
    }

    fun accelerate() = timeController.accelerate()

    fun decelerate() = timeController.decelerate()

    fun pauseTime() = timeController.pauseTime()

    /** Plays pinned at one of the ladder's named speeds (the speed menu). */
    fun setRate(rateSecondsPerSecond: Double) = timeController.setRate(rateSecondsPerSecond)

    /** Plays at the last speed used this session, or 10 minutes/sec the first time. */
    fun play() = timeController.play()

    fun togglePlay() = if (isPlaying()) pauseTime() else play()

    private fun isPlaying() = rateSecondsPerSecond.value != 0.0

    private fun trackTravel(eventKey: String?) {
        analytics.trackEvent(
            AnalyticsEvents.TIME_TRAVEL_USED_EVENT,
            mapOf(AnalyticsEvents.TIME_TRAVEL_EVENT_KEY to (eventKey ?: "custom")),
        )
    }
}
