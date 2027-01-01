/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ios

import com.google.android.stardroid.analytics.Analytics
import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.analytics.NoOpAnalytics
import com.google.android.stardroid.announcements.DataStoreAnnouncementState
import com.google.android.stardroid.announcements.FlagSourceAnnouncementSource
import com.google.android.stardroid.announcements.announcementsOn
import com.google.android.stardroid.announcements.tonightNotices
import com.google.android.stardroid.astronomy.MeeusEphemeris
import com.google.android.stardroid.astronomy.PassSearch
import com.google.android.stardroid.astronomy.SatellitePass
import com.google.android.stardroid.catalog.CatalogRepository
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.LayerKind
import com.google.android.stardroid.catalog.LocaleSpec
import com.google.android.stardroid.clouds.CloudForecastRepository
import com.google.android.stardroid.data.RoomCatalogRepository
import com.google.android.stardroid.data.SkyMapDatabaseFactory
import com.google.android.stardroid.data.satellites.DirectoryTextFiles
import com.google.android.stardroid.ios.widgets.WidgetSharedStore
import com.google.android.stardroid.layers.LayerRegistry
import com.google.android.stardroid.layers.SatelliteLayer
import com.google.android.stardroid.location.LocationController
import com.google.android.stardroid.location.LocationSource
import com.google.android.stardroid.location.LocationState
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.render.api.RendererInfo
import com.google.android.stardroid.satellites.SatelliteDiagnosticsState
import com.google.android.stardroid.satellites.SatelliteFlagState
import com.google.android.stardroid.satellites.TrackedSatellite
import com.google.android.stardroid.satellites.passesWithin
import com.google.android.stardroid.satellites.satelliteBackgroundUseFlow
import com.google.android.stardroid.satellites.satelliteElementsFlow
import com.google.android.stardroid.satellites.satelliteFetchConditions
import com.google.android.stardroid.satellites.satelliteFlagState
import com.google.android.stardroid.satellites.satelliteUiStatusFlow
import com.google.android.stardroid.satellites.trackedSatellites
import com.google.android.stardroid.satellites.upcomingGoodPasses
import com.google.android.stardroid.search.SearchLists
import com.google.android.stardroid.sensors.SensorConfig
import com.google.android.stardroid.sensors.ZeroMagneticDeclinationSource
import com.google.android.stardroid.settings.AlignmentExpiry
import com.google.android.stardroid.settings.DataStoreSettings
import com.google.android.stardroid.settings.Settings
import com.google.android.stardroid.settings.SkySettings
import com.google.android.stardroid.settings.settingsDataStore
import com.google.android.stardroid.startup.DataStoreStartupState
import com.google.android.stardroid.startup.Experiment
import com.google.android.stardroid.startup.ExperimentConfig
import com.google.android.stardroid.startup.FlagSource
import com.google.android.stardroid.startup.FlagSourceExperimentConfig
import com.google.android.stardroid.startup.SerializedFlagSource
import com.google.android.stardroid.startup.StartupRouter
import com.google.android.stardroid.startup.StartupState
import com.google.android.stardroid.startup.marketingVersionKey
import com.google.android.stardroid.surfaces.NotificationText
import com.google.android.stardroid.time.TimeController
import com.google.android.stardroid.ui.calibration.CompassCalibrationViewModel
import com.google.android.stardroid.ui.diagnostics.DiagnosticsViewModel
import com.google.android.stardroid.ui.gallery.GalleryViewModel
import com.google.android.stardroid.ui.gallery.satelliteGalleryLabel
import com.google.android.stardroid.ui.gallery.satelliteGallerySearchNames
import com.google.android.stardroid.ui.gallery.satelliteSearchAliases
import com.google.android.stardroid.ui.layers.LayersViewModel
import com.google.android.stardroid.ui.layers.VisibleStarCounter
import com.google.android.stardroid.ui.location.LocationViewModel
import com.google.android.stardroid.ui.map.MapViewModel
import com.google.android.stardroid.ui.map.ReferenceFrame
import com.google.android.stardroid.ui.objectinfo.ObjectInfoViewModel
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.satellite_description
import com.google.android.stardroid.ui.search.SearchViewModel
import com.google.android.stardroid.ui.settings.SettingsViewModel
import com.google.android.stardroid.ui.startup.AnnouncementViewModel
import com.google.android.stardroid.ui.startup.StartupViewModel
import com.google.android.stardroid.ui.startup.iosAppVersionName
import com.google.android.stardroid.ui.timetravel.TimeTravelViewModel
import com.google.android.stardroid.ui.timetravel.scrubberOverlaySource
import com.google.android.stardroid.ui.timetravel.toScrubberObjectRef
import com.google.android.stardroid.ui.tonight.PickInputs
import com.google.android.stardroid.ui.tonight.RepositoryTonightClouds
import com.google.android.stardroid.ui.tonight.TonightPickCache
import com.google.android.stardroid.ui.tonight.TonightPickWarmUp
import com.google.android.stardroid.ui.tonight.TonightViewModel
import com.google.android.stardroid.ui.tonight.TonightWords
import com.google.android.stardroid.ui.tonight.loadTextSource
import com.google.android.stardroid.ui.tonight.pickInputs
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import org.jetbrains.compose.resources.getString
import platform.CoreMotion.CMMotionManager
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSBundle
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSLocale
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.preferredLanguages
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import kotlin.time.Duration.Companion.seconds

/**
 * The iOS app's object graph: what Android's Hilt modules provide, built by hand. The foreground
 * drives location as Android's `onStart`/`onStop` do; the system location prompt waits for the
 * EULA and warm welcome, in place of Android's rationale dialog.
 */
@OptIn(ExperimentalForeignApi::class)
class IosAppGraph(
    private val analytics: Analytics = NoOpAnalytics,
    flags: FlagSource = NoFlagSource,
    notificationCenter: LocalNotificationCenter,
) {
    private val scope = MainScope()

    private val remoteConfig = SerializedFlagSource(flags, scope)

    /** The experiment flags, frozen for this launch (see [FlagSourceExperimentConfig]). */
    val experiments: ExperimentConfig = iosExperiments(remoteConfig)

    private val satellitesEnabled: Boolean = experiments.isEnabled(Experiment.SATELLITES)
    private val milkyWayEnabled: Boolean = experiments.isEnabled(Experiment.MILKY_WAY)

    private val supportDirectory: String =
        checkNotNull(
            NSFileManager.defaultManager
                .URLForDirectory(NSApplicationSupportDirectory, NSUserDomainMask, null, true, null)
                ?.path,
        ) { "no Application Support directory" }

    init {
        recordUncaughtExceptions(supportDirectory)
    }

    // DataStore does its file I/O on this scope, which lives as long as the process.
    private val settingsStore =
        settingsDataStore(
            "$supportDirectory/settings.preferences_pb",
            CoroutineScope(SupervisorJob() + Dispatchers.IO),
        )

    // Smoothing defaults on, as on Android while the 1€ filter is in beta (issue #1007): the
    // settings row says so, and Core Motion goes through the same filter.
    val settings: Settings = DataStoreSettings(settingsStore, smoothingEnabledDefault = true)

    private val skySettings = SkySettings(settings)

    val startupState: StartupState = DataStoreStartupState(settingsStore)

    val timeController = TimeController()

    private val foreground = AppForeground()

    val isForeground: StateFlow<Boolean> get() = foreground.isForeground

    private val satellites = IosSatellites("$supportDirectory/satellites", analytics)

    // Stands in for Android's versionCode in the startup gates. A rising key from the version:
    // build numbers restart each release (2.1.3 and 2.5.0 were both build 2). Falls back to the
    // build number, and is at least 1, the warm-welcome floor below.
    private val appVersion: Long =
        (
            marketingVersionKey(
                NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString")
                    as? String,
            )
                ?: (NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleVersion") as? String)
                    ?.toLongOrNull()
                ?: 1L
        ).coerceAtLeast(1L)

    // Android's floor is one of its own versionCodes; against it a tour seen at an iOS build
    // number would count as never seen. A floor of 1 shows it once.
    private val startupRouter =
        StartupRouter(startupState, appVersion, warmWelcomeResetVersionCode = 1L)

    /** Dims the screen in night mode, as the auto-dimness preference says. */
    private val screenDimming =
        ScreenDimming(
            settings.nightMode,
            settings.autoDimness,
            foreground.isForeground,
            scope,
        )

    private val coreLocation = CoreLocationProvider()

    // Apple asks for one CMMotionManager per app.
    private val motionManager = CMMotionManager()

    val hasCompass: Boolean get() = motionManager.magnetometerAvailable

    val hasAccelerometer: Boolean get() = motionManager.accelerometerAvailable

    val hasGyroscope: Boolean get() = motionManager.gyroAvailable

    val locationController =
        LocationController(
            provider = coreLocation,
            settings = settings,
            hasLocationPermission = { coreLocation.isAuthorized },
        )

    /** Kept current by the map's view controller; the sensors remap into this frame. */
    val displayRotation = DisplayRotationHolder()

    private val orientationSource =
        CoreMotionOrientationSource(
            motionManager = motionManager,
            config =
                combine(
                    settings.disableGyro,
                    settings.smoothingEnabled,
                    settings.steadiness,
                    settings.easeOff,
                    ::SensorConfig,
                ),
            // Core Motion corrects to true north only with the location it may then use. The
            // correction setting turns it off, as zeroing the declination does on Android.
            trueNorthAllowed =
                combine(coreLocation.authorized, settings.useMagneticCorrection) { allowed, use ->
                    allowed && use
                },
            active = foreground.isForeground,
            displayRotation = displayRotation,
        )

    /** The app's language, as the catalog reads it; iOS restarts an app whose language changes. */
    val locale: StateFlow<LocaleSpec> =
        MutableStateFlow(LocaleSpec(NSLocale.preferredLanguages.firstOrNull() as? String ?: "en"))

    init {
        // As on Android, the opt-out drives collection for the process lifetime.
        scope.launch { settings.enableAnalytics.collect { analytics.setEnabled(it) } }
        analytics.setUserProperty(AnalyticsEvents.USER_LOCALE, locale.value.tag)
        // The widget extension can't read the DataStore, so the location is mirrored into the
        // App Group. The Swift shell reloads the widgets as the app goes to the background.
        scope.launch { settings.savedLocation.collect { WidgetSharedStore.savedLocation = it } }
    }

    private val announcementSource = FlagSourceAnnouncementSource(remoteConfig)
    private val announcementState = DataStoreAnnouncementState(settingsStore)

    /** Recent searches (and later Saved), in the same DataStore file. */
    private val searchLists = SearchLists(settingsStore)

    /** The launch dialog, one for the process: the graph tells it each time the app opens. */
    val announcementViewModel =
        AnnouncementViewModel(
            source = announcementSource,
            state = announcementState,
            settings = settings,
            experimentConfig = experiments,
            locale = { locale.value },
            appVersion = ANNOUNCEMENT_APP_VERSION,
            analytics = analytics,
        )

    init {
        val alignmentExpiry = AlignmentExpiry(settings)
        scope.launch {
            foreground.isForeground.collect {
                if (it) alignmentExpiry.onForeground() else alignmentExpiry.onBackground()
            }
        }
        // Never from a background launch. Latest: leaving cancels an open still waiting.
        scope.launch {
            foreground.isForeground.collectLatest {
                if (it) announcementViewModel.onAppOpened()
            }
        }
    }

    private val catalogMutex = Mutex()
    private var catalog: CatalogRepository? = null

    /** Opens the bundled catalog (copied to Application Support, D24 recovery) on first use. */
    suspend fun catalog(): CatalogRepository =
        catalogMutex.withLock {
            catalog
                ?: RoomCatalogRepository(
                    SkyMapDatabaseFactory.createWithRecovery(
                        bundledPath =
                            checkNotNull(NSBundle.mainBundle.pathForResource("skymap", "db")) {
                                "skymap.db is missing from the app bundle"
                            },
                        databasePath = "$supportDirectory/${SkyMapDatabaseFactory.DATABASE_NAME}",
                    ),
                ).also { catalog = it }
        }

    private val registryMutex = Mutex()
    private var registry: LayerRegistry? = null

    // Shared so the layers, which each collect it, load the strings once.
    private val layerStrings =
        flow { emit(ResourceLayerStrings.load()) }.shareIn(scope, SharingStarted.Lazily, 1)

    /** Every layer, over [catalog]; built once. */
    suspend fun layerRegistry(): LayerRegistry {
        val repository = catalog()
        return registryMutex.withLock {
            registry
                ?: LayerRegistry.create(
                    catalog = repository,
                    locale = locale,
                    strings = layerStrings,
                    clock = timeController.times,
                    skyClock = timeController.skyTimes,
                    location = locationController.locations,
                    ephemeris = MeeusEphemeris,
                    settings = settings,
                    skySettings = skySettings,
                    satelliteElements =
                        if (satellitesEnabled) {
                            satelliteElementsFlow(satellites.repository)
                        } else {
                            emptyFlow()
                        },
                    satellitesEnabled = satellitesEnabled,
                    milkyWayEnabled = milkyWayEnabled,
                ).also { registry = it }
        }
    }

    private val notifications =
        IosNotificationScheduler(
            notificationCenter,
            settings,
            experiments,
            ::catalog,
            locale,
            satellites.takeIf { satellitesEnabled },
        )

    /** The download gates shared with Android (#1272). */
    private val satelliteGates =
        satelliteFetchConditions(
            experiments = experiments,
            settings = settings,
            startupRouter = startupRouter,
            startupState = startupState,
            backgroundUse =
                satelliteBackgroundUseFlow(
                    settings,
                    experiments,
                    notificationsAllowed = notifications::permitted,
                    tonightWidgetPlaced = { false },
                ),
        )

    init {
        scope.launch {
            // Whatever the plan depends on changing, or the app coming forward, replans it.
            @OptIn(FlowPreview::class)
            combine(
                // Active again also covers the system permission prompt closing and a return
                // from Settings, neither of which is entering the foreground.
                combine(foreground.isForeground, foreground.activations) { inForeground, _ ->
                    inForeground
                },
                notifications.preferences,
                settings.savedLocation,
                locale,
                if (satellitesEnabled) {
                    satelliteElementsFlow(satellites.repository)
                } else {
                    flowOf(Unit)
                },
            ) { inForeground, _, _, _, _ -> inForeground }
                .debounce(NOTIFICATION_REPLAN_DELAY)
                .collect { if (it) notifications.replan() }
        }
        scope.launch {
            // The tonight widget's showers and passes, which the extension has no database or
            // element sets to work out. Settled while open; leaving writes at once. The Swift shell's
            // reload may beat that write, so the widget can catch up at its next refresh.
            @OptIn(FlowPreview::class)
            combine(
                foreground.isForeground,
                settings.savedLocation,
                LayerRegistry.layerEnabled(settings, SatelliteLayer.LAYER_ID),
                if (satellitesEnabled) {
                    satelliteElementsFlow(satellites.repository)
                } else {
                    flowOf(Unit)
                },
            ) { inForeground, _, _, _ -> inForeground }
                .collectLatest { inForeground ->
                    if (inForeground) delay(NOTIFICATION_REPLAN_DELAY)
                    mirrorTonightWidgetInputs()
                }
        }
        scope.launch {
            // Latest: going to the background cancels a start still waiting on the EULA.
            foreground.isForeground.collectLatest {
                if (it) onStart() else locationController.stop()
            }
        }
        scope.launch {
            // Only a foreground the user sees counts as use, never a background refresh launch.
            foreground.isForeground.collect {
                if (it) startupState.setLastForegroundAt(Clock.System.now())
            }
        }
        scope.launch {
            // Opening the app, switching the layer on and accepting the terms all look for stale
            // elements, once every gate is open.
            // Latest: a gate closing cancels a refresh still waiting on the fresh flag.
            combine(foreground.isForeground, satelliteGates) { inForeground, gates ->
                inForeground && gates.allowFetch(Clock.System.now())
            }.distinctUntilChanged()
                .collectLatest { if (it) refreshSatellitesIfStale() }
        }
    }

    /**
     * The system's background refresh slot ([SatelliteBackgroundRefresh]): the same gates and
     * policy as the foreground fetch, minus the staleness test, since the system picks the time.
     * It then replans the notifications. [onDone] runs however the job ends, cancellation
     * included, so it must not throw. Both gates are read first, so an expiry or a failed download
     * cannot end the chain.
     */
    internal fun startBackgroundRefresh(
        onDone: (completed: Boolean, scheduleNext: Boolean) -> Unit,
    ): Job =
        scope.launch {
            var download = false
            var replan = false
            var completed = false
            try {
                download = mayRefreshSatellites()
                replan = notifications.allowed()
                if (download) {
                    // Read fresh, not the launch value. Off ends the chain, as Android cancels;
                    // unknown leaves it to the next slot, never retrying CelesTrak.
                    when (satelliteFlagState(experiments)) {
                        SatelliteFlagState.ON ->
                            withContext(Dispatchers.IO) { satellites.refreshNow() }
                        SatelliteFlagState.OFF -> download = false
                        SatelliteFlagState.UNKNOWN -> Unit
                    }
                }
                notifications.replan()
                // New element sets move the passes; the Swift handler then reloads the widgets.
                mirrorTonightWidgetInputs()
                completed = true
            } finally {
                onDone(completed, download || replan)
            }
        }

    /** Writes what the tonight widget reads from the App Group ([WidgetSharedStore]). */
    private suspend fun mirrorTonightWidgetInputs() {
        val showers = catalog().meteorShowers(locale.value).first()
        val location = settings.savedLocation.first()
        val passes = tonightPasses(location)
        // Back to back, so the extension never reads new showers with old passes.
        WidgetSharedStore.showers = showers
        WidgetSharedStore.passes = passes
    }

    /** Tonight's visible passes, or none with the layer off, no location or no satellites. */
    private suspend fun tonightPasses(location: LatLong?): List<SatellitePass> =
        if (satellitesEnabled &&
            location != null &&
            LayerRegistry.layerEnabled(settings, SatelliteLayer.LAYER_ID).first()
        ) {
            withContext(Dispatchers.IO) {
                passesWithin(
                    satellites.repository.current(),
                    location,
                    Clock.System.now(),
                    PassSearch.DEFAULT_SEARCH_WINDOW,
                )
            }
        } else {
            emptyList()
        }

    /** One per app: the Tonight sheet and its warm-up share it (D151m). */
    private val tonightPickCache = TonightPickCache()

    private suspend fun tonightPickInputs(where: LatLong): PickInputs =
        pickInputs(where, catalog(), settings, locale.value)

    /**
     * The pick's background replay; started from [skyMapViewController]. One thread, so it takes
     * a single core of the shared pool while the map starts. Kotlin can't lower its priority
     * here, so it needs no `hurry()`.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val tonightPickWarmUp: TonightPickWarmUp by lazy {
        TonightPickWarmUp(
            pick = tonightPickCache::pick,
            locations = settings.savedLocation,
            inputs = ::tonightPickInputs,
            now = Clock.System::now,
            context = Dispatchers.Default.limitedParallelism(1),
        )
    }

    /**
     * One per app. Its cache is in Caches, so backups leave it out. Only the Tonight sheet asks it
     * for anything (cloud-forecast.md §5).
     */
    private val cloudForecast by lazy {
        val caches =
            NSFileManager.defaultManager
                .URLForDirectory(NSCachesDirectory, NSUserDomainMask, null, true, null)
                ?.path
        CloudForecastRepository(
            source = UrlSessionCloudForecastSource(iosAppVersionName()),
            files = DirectoryTextFiles("${checkNotNull(caches) { "no Caches directory" }}/clouds"),
            experiments = experiments,
            settings = settings,
            startupRouter = startupRouter,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            onRequestFailed = {
                analytics.trackEvent(AnalyticsEvents.CLOUD_FORECAST_FAILED_EVENT)
            },
        )
    }

    /** The Tonight sheet (D149), with the messages from the team in its notices. */
    fun tonightViewModel(): TonightViewModel =
        TonightViewModel(
            now = Clock.System::now,
            location = { settings.savedLocation.first() },
            showers = { catalog().meteorShowers(locale.value).first() },
            passes = { tonightPasses(it) },
            pickInputs = ::tonightPickInputs,
            notices = {
                if (announcementsOn(experiments, settings)) {
                    tonightNotices(
                        Clock.System.now(),
                        announcementSource,
                        announcementState.seen.first(),
                        ANNOUNCEMENT_APP_VERSION,
                        locale.value,
                    )
                } else {
                    emptyList()
                }
            },
            words = {
                val format = deviceTimeFormat()
                TonightWords(
                    NotificationText(loadTextSource(), format),
                    format,
                    deviceDateFormat(),
                    deviceDateMediumFormat(),
                    deviceHourFormat(),
                )
            },
            tileImage = { catalog().objectInfo(CelestialObjectId(it), locale.value)?.imageRef },
            analytics = analytics,
            pick = tonightPickCache::pick,
            cloudSource = RepositoryTonightClouds(cloudForecast, settings, experiments),
        )

    /** Tells [onResult] whether a background refresh has anything to do now. */
    internal fun checkBackgroundRefreshWanted(onResult: (Boolean) -> Unit): Job =
        scope.launch { onResult(mayRefreshSatellites() || notifications.allowed()) }

    private suspend fun mayRefreshSatellites(): Boolean =
        satelliteGates.first().allowFetch(Clock.System.now())

    /** Satellite data status for the Diagnostics screen; null with the flag off. */
    suspend fun satelliteDiagnostics(): SatelliteDiagnosticsState? =
        if (satellitesEnabled) withContext(Dispatchers.IO) { satellites.diagnostics() } else null

    /**
     * The caller has checked the local gates; a stale cache then also needs a fresh ON flag.
     * Through the repository, so the circuit breaker and the two-hour minimum still apply.
     */
    private suspend fun refreshSatellitesIfStale() {
        withContext(Dispatchers.IO) {
            satellites.refreshIfStale { satelliteFlagState(experiments) == SatelliteFlagState.ON }
        }
    }

    /**
     * Android's `MainActivity.onStart` location handling, with iOS's prompt in place of the
     * rationale dialog Android shows for a missing permission: once per foreground, as that is.
     */
    private suspend fun onStart() {
        // The user can revoke the permission in Settings while the app is backgrounded.
        val state = locationController.state.value
        if (state is LocationState.Confirmed &&
            state.source == LocationSource.AUTO &&
            !coreLocation.isAuthorized
        ) {
            locationController.onPermissionRevoked()
        }
        locationController.start()
        // The terms carry the permissions notice, which must come before any permission prompt
        // (Korean Network Act art. 22-2; see eula.xml). The prompt then waits out the warm
        // welcome too, as Android's rationale waits for the map: it would cover the tour.
        combine(startupRouter.needsEula, startupRouter.needsWarmWelcome) { eula, welcome ->
            eula || welcome
        }.first { !it }
        if (!coreLocation.isAuthorized && !settings.noAutoLocate.first()) askForAutoLocation()
    }

    /**
     * Auto location as far as the user allows it: the system prompt if they have not been asked
     * (iOS asks only once), and otherwise, refused, the permanently-denied dialog's Settings or
     * manual-entry exits.
     */
    private suspend fun askForAutoLocation() {
        if (coreLocation.isAuthorized ||
            (coreLocation.canRequestAuthorization && coreLocation.requestAuthorization())
        ) {
            locationController.switchToAuto()
        } else {
            locationController.onPermissionDenied(canAsk = false)
        }
    }

    /** The location sheet's "Use Automatic Location" (Android's `requestAutoLocation`). */
    fun requestAutoLocation() {
        scope.launch { askForAutoLocation() }
    }

    /** The permanently-denied dialog's exit: the app's page in Settings. */
    fun openAppSettings() {
        val url = NSURL.URLWithString(UIApplicationOpenSettingsURLString) ?: return
        UIApplication.sharedApplication.openURL(url, emptyMap<Any?, Any>(), null)
    }

    /** The startup gates: the EULA, the warm welcome and What's New. */
    fun startupViewModel(): StartupViewModel =
        StartupViewModel(startupRouter, startupState, analytics = analytics)

    /** The layer rail and sheet; the alert rows show with the notifications flag. */
    fun layersViewModel(): LayersViewModel =
        LayersViewModel(
            settings,
            skySettings,
            satellitesEnabled = satellitesEnabled,
            milkyWayEnabled = milkyWayEnabled,
            notificationsEnabled = experiments.isEnabled(Experiment.NOTIFICATIONS),
            satelliteStatus =
                if (satellitesEnabled) {
                    satelliteUiStatusFlow(
                        satellites.repository,
                    )
                } else {
                    flowOf(null)
                },
            analytics = analytics,
            visibleStars =
                VisibleStarCounter(
                    stars = { catalog().layerObjects(LayerKind.STARS, locale.value).first() },
                    locations = locationController.locations,
                    times = timeController.times,
                    logError = { message, cause ->
                        println("VisibleStarCounter: $message: $cause")
                    },
                ),
            skyCheckLocation = { locationController.locations.value },
        )

    /** Search over the catalog; [map] answers whether it is in manual mode, as on Android. */
    fun searchViewModel(map: MapViewModel): SearchViewModel =
        SearchViewModel(
            catalog = ::catalog,
            searchPin = skySettings.searchPin,
            milkyWayEnabled = { milkyWayEnabled },
            locale = locale,
            ephemeris = MeeusEphemeris,
            now = timeController::now,
            skyTimes = timeController.skyTimes,
            skyNow = timeController::skyNow,
            settings = settings,
            // Android's Log.e; stdout reaches the device console (devicectl --console).
            logError = { message, cause -> println("SearchViewModel: $message: $cause") },
            isManualMode = { map.referenceFrame.value == ReferenceFrame.MANUAL },
            locations = locationController.locations,
            satellites = ::searchableSatellites,
            satelliteAliases = ::satelliteSearchAliases,
            satellitePasses = ::upcomingSatellitePasses,
            limitsToward = skySettings::limitsToward,
            analytics = analytics,
            recentSearches = searchLists.recent,
            savedObjects = searchLists.saved,
            tonightPasses = ::tonightPasses,
            satellitesEnabled = { satellitesEnabled },
            satelliteStatus =
                if (satellitesEnabled) {
                    satelliteUiStatusFlow(satellites.repository)
                } else {
                    flowOf(null)
                },
            stationNames = ::satelliteGallerySearchNames,
        )

    /** Search spans a hidden Satellites layer (and re-enables it for the hit), so no layer gate. */
    private suspend fun searchableSatellites() = satellitesFor(requireLayerEnabled = false)

    /** A hidden layer draws nothing to tap, so taps need the layer on. */
    private suspend fun tappableSatellites() = satellitesFor(requireLayerEnabled = true)

    private suspend fun satellitesFor(requireLayerEnabled: Boolean): List<TrackedSatellite> {
        if (!satellitesEnabled) return emptyList()
        if (requireLayerEnabled &&
            !LayerRegistry.layerEnabled(settings, SatelliteLayer.LAYER_ID).first()
        ) {
            return emptyList()
        }
        val elements = currentElements()
        val description = getString(Res.string.satellite_description)
        return withContext(Dispatchers.Default) {
            trackedSatellites(
                elements,
                locationController.locations.value,
                description,
                timeController.now(),
            )
        }
    }

    private suspend fun currentElements() =
        withContext(Dispatchers.IO) { satellites.repository.current() }

    private suspend fun upcomingSatellitePasses(noradId: Int): List<SatellitePass> {
        val elements = currentElements()
        return withContext(Dispatchers.Default) {
            upcomingGoodPasses(
                elements,
                noradId,
                locationController.locations.value,
                timeController.now(),
            )
        }
    }

    /** Time travel over the app's one clock; computed events (sunset...) use the map's place. */
    fun timeTravelViewModel(): TimeTravelViewModel =
        TimeTravelViewModel(
            timeController,
            MeeusEphemeris,
            meteorShowers = flow { emitAll(catalog().meteorShowers(locale.value)) },
            location = { locationController.locations.value },
            analytics = analytics,
            scrubberOverlaySource =
                scrubberOverlaySource(
                    objectRef = { id ->
                        catalog()
                            .objectInfo(id, locale.value)
                            ?.toScrubberObjectRef()
                    },
                    locations = locationController.locations,
                    logError = { message, cause -> println("ScrubberOverlay: $message: $cause") },
                ),
        )

    /** The card for a tapped object; the Moon-widget promo is Android's only. */
    fun objectInfoViewModel(): ObjectInfoViewModel =
        ObjectInfoViewModel(
            catalog = ::catalog,
            locale = locale,
            ephemeris = MeeusEphemeris,
            now = timeController::now,
            settings = settings,
            skySettings = skySettings,
            location = { locationController.locations.value },
            satellites = ::tappableSatellites,
            passTimesReliable = {
                currentElements().mayShowPassTimes
            },
            upcomingPasses = ::upcomingSatellitePasses,
            savedObjects = searchLists.saved,
            logError = { message, cause -> println("ObjectInfoViewModel: $message: $cause") },
            analytics = analytics,
            milkyWayEnabled = milkyWayEnabled,
        )

    /** Core Motion is the only sensor path and already reports true north, so those rows hide. */
    fun settingsViewModel(): SettingsViewModel =
        SettingsViewModel(
            settings,
            classicSensorsAvailable = false,
            analyticsAvailable = true,
            magneticCorrectionAvailable = false,
            analytics = analytics,
            experimentConfig = experiments,
        )

    private val networkMonitor by lazy { NetworkMonitor() }

    private val sensorStatus by lazy {
        CoreMotionStatusSource(motionManager, orientationSource.deviceMotion)
    }

    /** Over Core Motion's raw sensors; the magnetic correction row reads zero by design. */
    fun diagnosticsViewModel(
        map: MapViewModel,
        rendererInfo: RendererInfo,
    ): DiagnosticsViewModel =
        DiagnosticsViewModel(
            sensorStatus = sensorStatus,
            locationStates = locationController.state,
            camera = map.camera,
            settings = settings,
            declinationSource = ZeroMagneticDeclinationSource,
            now = timeController::now,
            isLocationPermissionGranted = { coreLocation.isAuthorized },
            gpsStatus = ::iosGpsStatus,
            networkStatus = { networkMonitor.status },
            orientationSource = orientationSource,
            localFrame = map.localFrame,
            rendererInfo = { rendererInfo },
            analytics = analytics,
        )

    /** From Core Motion's calibration level; iPhone 13 measurement in screens-and-startup.md. */
    fun calibrationViewModel(): CompassCalibrationViewModel =
        CompassCalibrationViewModel(
            sensorStatus = sensorStatus,
            settings = settings,
            nowMillis = { (NSDate().timeIntervalSince1970 * MILLIS_PER_SECOND).toLong() },
            analytics = analytics,
            silentCompassNoticeEnabled = {
                experiments.isEnabled(Experiment.SILENT_COMPASS_NOTICE)
            },
        )

    /** The photo grid over the catalog, in the app's language. */
    fun galleryViewModel(): GalleryViewModel =
        GalleryViewModel(::catalog, locale, ::satelliteGalleryLabel, ::satelliteGallerySearchNames)

    /** The location sheet and its dialogs, with Apple's geocoder behind manual entry. */
    fun locationViewModel(): LocationViewModel =
        LocationViewModel(
            locationController,
            IosGeocoding(),
        )

    fun mapViewModel(): MapViewModel =
        MapViewModel(
            orientationSource = orientationSourceForTarget(orientationSource),
            // Core Motion turns to true north itself once location is allowed; until then the
            // map is uncorrected magnetic north (see CoreMotionOrientationSource).
            declinationSource = ZeroMagneticDeclinationSource,
            locations = locationController.locations,
            settings = settings,
            skySettings = skySettings,
            ephemeris = MeeusEphemeris,
            timeFlow = timeController.skyTimes,
            now = timeController::skyNow,
            timeTravelTrip = timeController.trip,
            frameTicker = DisplayLinkFrameTicker(),
            analytics = analytics,
        )
}

private const val MILLIS_PER_SECOND = 1000

/**
 * `min_version` is an Android versionCode, and iOS build numbers restart with each release, so
 * none compares. At 0, a message with a floor stays off iOS; Remote Config conditions target it.
 */
private const val ANNOUNCEMENT_APP_VERSION = 0L

/** Settling time, so a burst of changes (a setting, then the location) plans once. */
private val NOTIFICATION_REPLAN_DELAY = 2.seconds
