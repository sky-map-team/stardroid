/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.hardware.Sensor
import android.hardware.SensorManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Surface
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.google.android.stardroid.CatalogAccess
import com.google.android.stardroid.R
import com.google.android.stardroid.analytics.Analytics
import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.analytics.SessionBucket
import com.google.android.stardroid.announcements.AnnouncementAction
import com.google.android.stardroid.announcements.AnnouncementSource
import com.google.android.stardroid.announcements.AnnouncementState
import com.google.android.stardroid.announcements.EXTRA_ANNOUNCEMENT_OBJECT
import com.google.android.stardroid.announcements.EXTRA_ANNOUNCEMENT_SEARCH
import com.google.android.stardroid.announcements.appVersionCode
import com.google.android.stardroid.announcements.tonightNotices
import com.google.android.stardroid.appVersionName
import com.google.android.stardroid.astronomy.MeeusEphemeris
import com.google.android.stardroid.camera.SkyCameraPreview
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.LayerKind
import com.google.android.stardroid.clouds.CloudForecastRepository
import com.google.android.stardroid.locale.LocaleSource
import com.google.android.stardroid.location.AndroidGeocoding
import com.google.android.stardroid.location.LocationController
import com.google.android.stardroid.location.LocationSource
import com.google.android.stardroid.location.LocationState
import com.google.android.stardroid.notifications.formatDateFor
import com.google.android.stardroid.notifications.formatDateMediumFor
import com.google.android.stardroid.notifications.formatHourFor
import com.google.android.stardroid.notifications.formatTimeFor
import com.google.android.stardroid.render.AssetImageLoader
import com.google.android.stardroid.render.RenderBinder
import com.google.android.stardroid.render.RenderConnector
import com.google.android.stardroid.render.RendererInfoStore
import com.google.android.stardroid.render.createRendererBackend
import com.google.android.stardroid.render.supportsGles3
import com.google.android.stardroid.satellites.SatelliteScheduler
import com.google.android.stardroid.satellites.satelliteEntryPoint
import com.google.android.stardroid.satellites.satelliteUiStatusFlow
import com.google.android.stardroid.satellites.tonightSatellitePasses
import com.google.android.stardroid.satellites.trackedSatellites
import com.google.android.stardroid.satellites.upcomingGoodPasses
import com.google.android.stardroid.search.SearchLists
import com.google.android.stardroid.sensors.DisplayRotationBus
import com.google.android.stardroid.sensors.MagneticDeclinationSource
import com.google.android.stardroid.sensors.MagnetometerZReporter
import com.google.android.stardroid.sensors.OrientationSource
import com.google.android.stardroid.sensors.SensorKind
import com.google.android.stardroid.sensors.SensorStatusSource
import com.google.android.stardroid.settings.AutoDimness
import com.google.android.stardroid.settings.RendererBackend
import com.google.android.stardroid.settings.SkySettings
import com.google.android.stardroid.share.tonightShareAction
import com.google.android.stardroid.startup.Experiment
import com.google.android.stardroid.startup.ExperimentConfig
import com.google.android.stardroid.startup.StartupRouter
import com.google.android.stardroid.startup.StartupState
import com.google.android.stardroid.surfaces.NotificationText
import com.google.android.stardroid.time.TimeController
import com.google.android.stardroid.ui.calibration.CompassCalibrationViewModel
import com.google.android.stardroid.ui.diagnostics.DiagnosticsViewModel
import com.google.android.stardroid.ui.diagnostics.GpsStatus
import com.google.android.stardroid.ui.diagnostics.NetworkStatus
import com.google.android.stardroid.ui.gallery.GalleryViewModel
import com.google.android.stardroid.ui.gallery.satelliteGalleryLabel
import com.google.android.stardroid.ui.gallery.satelliteGallerySearchNames
import com.google.android.stardroid.ui.gallery.satelliteSearchAliases
import com.google.android.stardroid.ui.layers.LayersViewModel
import com.google.android.stardroid.ui.layers.VisibleStarCounter
import com.google.android.stardroid.ui.location.LocationViewModel
import com.google.android.stardroid.ui.map.ChoreographerFrameTicker
import com.google.android.stardroid.ui.map.MapViewModel
import com.google.android.stardroid.ui.map.ReferenceFrame
import com.google.android.stardroid.ui.objectinfo.ObjectInfoViewModel
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.satellite_description
import com.google.android.stardroid.ui.search.SearchViewModel
import com.google.android.stardroid.ui.settings.SettingsViewModel
import com.google.android.stardroid.ui.startup.AnnouncementDialog
import com.google.android.stardroid.ui.startup.AnnouncementViewModel
import com.google.android.stardroid.ui.startup.EulaScreen
import com.google.android.stardroid.ui.startup.StartupViewModel
import com.google.android.stardroid.ui.startup.VersionBanner
import com.google.android.stardroid.ui.startup.WhatsNewDialog
import com.google.android.stardroid.ui.theme.SkyMapTheme
import com.google.android.stardroid.ui.timetravel.TimeTravelViewModel
import com.google.android.stardroid.ui.timetravel.scrubberOverlaySource
import com.google.android.stardroid.ui.timetravel.toScrubberObjectRef
import com.google.android.stardroid.ui.tonight.RepositoryTonightClouds
import com.google.android.stardroid.ui.tonight.TonightPickCache
import com.google.android.stardroid.ui.tonight.TonightPickWarmUp
import com.google.android.stardroid.ui.tonight.TonightSheet
import com.google.android.stardroid.ui.tonight.TonightViewModel
import com.google.android.stardroid.ui.tonight.TonightWidgetRow
import com.google.android.stardroid.ui.tonight.TonightWords
import com.google.android.stardroid.ui.tonight.loadTextSource
import com.google.android.stardroid.ui.tonight.pickInputs
import com.google.android.stardroid.widget.MoonWidget
import com.google.android.stardroid.widget.MoonWidgetReceiver
import com.google.android.stardroid.widget.TonightWidget
import com.google.android.stardroid.widget.WidgetScheduler
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.Clock
import org.jetbrains.compose.resources.getString
import java.util.Calendar
import javax.inject.Inject
import com.google.android.stardroid.settings.Settings as SkyMapSettings

/**
 * The single-activity Compose shell (layers-and-app.md): builds the GL surface, wires the
 * layer/camera/render-state flows into it through [RenderBinder], and hosts the
 * [SkyMapNavHost] graph behind the startup gates (splash → EULA → warm welcome/What's New,
 * screens-and-startup.md).
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private lateinit var glSurfaceView: GLSurfaceView

    /**
     * The backend this activity's surface was built for. The EGL context version is fixed when
     * the surface is created, so a change to the preference means a new activity, not a new
     * surface.
     */
    private var requestedBackend: RendererBackend? = null

    @Inject lateinit var settings: SkyMapSettings

    @Inject lateinit var analytics: Analytics

    @Inject lateinit var timeController: TimeController

    @Inject lateinit var locationController: LocationController

    @Inject lateinit var orientationSource: OrientationSource

    @Inject lateinit var declinationSource: MagneticDeclinationSource

    @Inject lateinit var magnetometerZReporter: MagnetometerZReporter

    @Inject lateinit var sensorStatusSource: SensorStatusSource

    @Inject lateinit var experimentConfig: ExperimentConfig

    @Inject lateinit var startupRouter: StartupRouter

    @Inject lateinit var cloudForecastRepository: CloudForecastRepository

    @Inject lateinit var startupState: StartupState

    @Inject lateinit var localeSource: LocaleSource

    @Inject lateinit var displayRotation: DisplayRotationBus

    @Inject lateinit var announcementSource: AnnouncementSource

    @Inject lateinit var announcementState: AnnouncementState

    @Inject lateinit var catalogAccess: CatalogAccess

    @Inject lateinit var tonightPickCache: TonightPickCache

    @Inject lateinit var tonightPickWarmUp: TonightPickWarmUp

    @Inject lateinit var skySettings: SkySettings

    @Inject lateinit var searchLists: SearchLists

    /** Filled in by the GL backend once its surface exists; read by the diagnostics screen. */
    @Inject lateinit var rendererInfoStore: RendererInfoStore

    /** v1's session anchor: foreground time between onStart and onStop. */
    private var sessionStartTimeMillis = 0L

    /** A launch or [onNewIntent] intent, held until the nav graph exists to act on it. */
    private val pendingDeepLink = MutableStateFlow<Intent?>(null)

    private val mapViewModel: MapViewModel by viewModels {
        viewModelFactory {
            initializer {
                MapViewModel(
                    orientationSource = orientationSource,
                    declinationSource = declinationSource,
                    locations = locationController.locations,
                    settings = settings,
                    skySettings = skySettings,
                    ephemeris = MeeusEphemeris,
                    timeFlow = timeController.skyTimes,
                    now = timeController::skyNow,
                    timeTravelTrip = timeController.trip,
                    analytics = analytics,
                    frameTicker = ChoreographerFrameTicker,
                )
            }
        }
    }

    private val layersViewModel: LayersViewModel by viewModels {
        viewModelFactory {
            initializer {
                val appContext = applicationContext
                LayersViewModel(
                    settings,
                    skySettings,
                    analytics,
                    satellitesEnabled = experimentConfig.isEnabled(Experiment.SATELLITES),
                    milkyWayEnabled = experimentConfig.isEnabled(Experiment.MILKY_WAY),
                    notificationsEnabled =
                        experimentConfig.isEnabled(Experiment.NOTIFICATIONS),
                    satelliteStatus =
                        satelliteUiStatusFlow(
                            satelliteEntryPoint(appContext)
                                .satelliteElementsRepository(),
                        ),
                    visibleStars =
                        VisibleStarCounter(
                            stars = {
                                catalogAccess.repository()
                                    .layerObjects(LayerKind.STARS, localeSource.current)
                                    .first()
                            },
                            locations = locationController.locations,
                            times = timeController.times,
                            logError = { message, cause ->
                                Log.e("VisibleStarCounter", message, cause)
                            },
                        ),
                    skyCheckLocation = { locationController.locations.value },
                )
            }
        }
    }

    private val timeTravelViewModel: TimeTravelViewModel by viewModels {
        viewModelFactory {
            initializer {
                val locations = locationController.locations
                TimeTravelViewModel(
                    timeController = timeController,
                    ephemeris = MeeusEphemeris,
                    meteorShowers =
                        flow {
                            emitAll(
                                catalogAccess.repository().meteorShowers(localeSource.current),
                            )
                        },
                    analytics = analytics,
                    location = { locations.value },
                    scrubberOverlaySource =
                        scrubberOverlaySource(
                            objectRef = { id ->
                                catalogAccess
                                    .repository()
                                    .objectInfo(id, localeSource.current)
                                    ?.toScrubberObjectRef()
                            },
                            locations = locations,
                            logError = { message, cause ->
                                Log.e("ScrubberOverlay", message, cause)
                            },
                        ),
                )
            }
        }
    }

    private val searchViewModel: SearchViewModel by viewModels {
        viewModelFactory {
            initializer {
                val appContext = applicationContext
                val locations = locationController.locations
                val time = timeController
                val map = mapViewModel
                SearchViewModel(
                    catalog = catalogAccess::repository,
                    searchPin = skySettings.searchPin,
                    milkyWayEnabled = { experimentConfig.isEnabled(Experiment.MILKY_WAY) },
                    locale = localeSource.specs,
                    ephemeris = MeeusEphemeris,
                    now = timeController::now,
                    skyTimes = timeController.skyTimes,
                    skyNow = timeController::skyNow,
                    settings = settings,
                    logError = { message, cause -> Log.e("SearchViewModel", message, cause) },
                    analytics = analytics,
                    isManualMode = { map.referenceFrame.value == ReferenceFrame.MANUAL },
                    locations = locations,
                    satellites = {
                        trackedSatellites(
                            appContext,
                            locations.value,
                            getString(Res.string.satellite_description),
                            time.now(),
                            requireLayerEnabled = false,
                        )
                    },
                    // Read on every search so the names follow a language switch: the view model
                    // outlives the activity whose context would be frozen at its creation locale.
                    satelliteAliases = ::satelliteSearchAliases,
                    satellitePasses = { norad ->
                        upcomingGoodPasses(appContext, norad, locations.value, time.now())
                    },
                    limitsToward = skySettings::limitsToward,
                    recentSearches = searchLists.recent,
                    savedObjects = searchLists.saved,
                    tonightPasses = { tonightSatellitePasses(appContext, it) },
                    satellitesEnabled = { experimentConfig.isEnabled(Experiment.SATELLITES) },
                    satelliteStatus =
                        satelliteUiStatusFlow(
                            satelliteEntryPoint(appContext).satelliteElementsRepository(),
                        ),
                    stationNames = ::satelliteGallerySearchNames,
                )
            }
        }
    }

    private val tonightViewModel: TonightViewModel by viewModels {
        viewModelFactory {
            initializer {
                val appContext = applicationContext
                TonightViewModel(
                    now = Clock.System::now,
                    location = { settings.savedLocation.first() },
                    showers = {
                        catalogAccess.repository().meteorShowers(localeSource.current).first()
                    },
                    passes = { tonightSatellitePasses(appContext, it) },
                    pickInputs = {
                        pickInputs(it, catalogAccess.repository(), settings, localeSource.current)
                    },
                    notices = {
                        if (experimentConfig.isEnabled(Experiment.ANNOUNCEMENTS) &&
                            settings.announcementsEnabled.first()
                        ) {
                            tonightNotices(
                                Clock.System.now(),
                                announcementSource,
                                announcementState.seen.first(),
                                appVersionCode(appContext),
                                localeSource.current,
                            )
                        } else {
                            emptyList()
                        }
                    },
                    words = {
                        val format = formatTimeFor(appContext)
                        TonightWords(
                            NotificationText(loadTextSource(), format),
                            format,
                            formatDateFor(),
                            formatDateMediumFor(),
                            formatHourFor(appContext),
                        )
                    },
                    tileImage = {
                        catalogAccess.repository()
                            .objectInfo(CelestialObjectId(it), localeSource.current)
                            ?.imageRef
                    },
                    analytics = analytics,
                    pick = { night, inputs ->
                        tonightPickWarmUp.hurry()
                        tonightPickCache.pick(night, inputs)
                    },
                    cloudSource =
                        RepositoryTonightClouds(
                            cloudForecastRepository,
                            settings,
                            experimentConfig,
                        ),
                )
            }
        }
    }

    private val objectInfoViewModel: ObjectInfoViewModel by viewModels {
        viewModelFactory {
            initializer {
                val appContext = applicationContext
                val locations = locationController.locations
                val time = timeController
                ObjectInfoViewModel(
                    catalog = catalogAccess::repository,
                    locale = localeSource.specs,
                    ephemeris = MeeusEphemeris,
                    now = timeController::now,
                    settings = settings,
                    skySettings = skySettings,
                    analytics = analytics,
                    milkyWayEnabled = experimentConfig.isEnabled(Experiment.MILKY_WAY),
                    savedObjects = searchLists.saved,
                    logError = { message, cause -> Log.e("ObjectInfoViewModel", message, cause) },
                    location = { locations.value },
                    moonWidgetPlaced = {
                        WidgetScheduler.hasInstances(
                            appContext,
                            MoonWidgetReceiver::class.java,
                        )
                    },
                    satellites = {
                        trackedSatellites(
                            appContext,
                            locations.value,
                            getString(Res.string.satellite_description),
                            time.now(),
                        )
                    },
                    passTimesReliable = {
                        satelliteEntryPoint(appContext)
                            .satelliteElementsRepository()
                            .current()
                            .mayShowPassTimes
                    },
                    upcomingPasses = { norad ->
                        upcomingGoodPasses(
                            appContext,
                            norad,
                            locations.value,
                            time.now(),
                        )
                    },
                )
            }
        }
    }

    private val settingsViewModel: SettingsViewModel by viewModels {
        viewModelFactory {
            initializer {
                SettingsViewModel(
                    settings,
                    analytics,
                    experimentConfig,
                    fusedSensorAvailable =
                        getSystemService(SensorManager::class.java)
                            ?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null,
                    gles3Available =
                        supportsGles3(this@MainActivity) &&
                            experimentConfig.isEnabled(Experiment.GLES3_RENDERER),
                )
            }
        }
    }

    private val galleryViewModel: GalleryViewModel by viewModels {
        viewModelFactory {
            initializer {
                GalleryViewModel(
                    catalogAccess::repository,
                    localeSource.specs,
                    ::satelliteGalleryLabel,
                    ::satelliteGallerySearchNames,
                )
            }
        }
    }

    private val diagnosticsViewModel: DiagnosticsViewModel by viewModels {
        viewModelFactory {
            initializer {
                val appContext = applicationContext
                val map = mapViewModel
                DiagnosticsViewModel(
                    sensorStatus = sensorStatusSource,
                    locationStates = locationController.state,
                    camera = map.camera,
                    settings = settings,
                    declinationSource = declinationSource,
                    now = timeController::now,
                    isLocationPermissionGranted = {
                        appContext.checkSelfPermission(
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        ) == PackageManager.PERMISSION_GRANTED
                    },
                    gpsStatus = { gpsStatus(appContext) },
                    networkStatus = { networkStatus(appContext) },
                    orientationSource = orientationSource,
                    localFrame = map.localFrame,
                    rendererInfo = rendererInfoStore::get,
                    analytics = analytics,
                    mapReferenceFrame = { map.referenceFrame.value },
                    lastMapOrientationAtMillis = { map.lastOrientationAtMillis },
                    processLifecycleState = {
                        // Runs off the main thread; currentState's getter doesn't check.
                        ProcessLifecycleOwner.get().lifecycle.currentState
                    },
                )
            }
        }
    }

    private val calibrationViewModel: CompassCalibrationViewModel by viewModels {
        viewModelFactory {
            initializer {
                CompassCalibrationViewModel(
                    sensorStatus = sensorStatusSource,
                    settings = settings,
                    nowMillis = System::currentTimeMillis,
                    analytics = analytics,
                    silentCompassNoticeEnabled = {
                        experimentConfig.isEnabled(Experiment.SILENT_COMPASS_NOTICE)
                    },
                )
            }
        }
    }

    private val startupViewModel: StartupViewModel by viewModels {
        viewModelFactory {
            initializer {
                StartupViewModel(startupRouter, startupState, analytics)
            }
        }
    }

    private val announcementViewModel: AnnouncementViewModel by viewModels {
        viewModelFactory {
            initializer {
                val appContext = applicationContext
                val locales = localeSource
                AnnouncementViewModel(
                    source = announcementSource,
                    state = announcementState,
                    settings = settings,
                    experimentConfig = experimentConfig,
                    locale = { locales.current },
                    appVersion =
                        packageManager.getPackageInfo(packageName, 0).longVersionCode,
                    analytics = analytics,
                    onDismissed = { runCatching { TonightWidget().updateAll(appContext) } },
                )
            }
        }
    }

    private val locationViewModel: LocationViewModel by viewModels {
        viewModelFactory {
            initializer {
                LocationViewModel(locationController, AndroidGeocoding(applicationContext))
            }
        }
    }

    // v1 DynamicStarMapActivity's launcher: grant switches to auto; denial reports whether the
    // system will let us ask again, driving the denied vs permanently-denied states.
    private val locationPermissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (isGranted) {
                locationController.switchToAuto()
            } else {
                locationController.onPermissionDenied(
                    shouldShowRequestPermissionRationale(
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    ),
                )
            }
        }

    /** The through-camera preview's hardware edge; bound/released by the map screen. */
    private val skyCameraPreview by lazy { SkyCameraPreview(this) }

    // The camera layer's permission launcher (same shape as location's): grant turns the
    // layer on; denial reaches the map's snackbar with the can-ask-again verdict.
    private val cameraPermissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (isGranted) {
                mapViewModel.setArMode(true)
            } else {
                mapViewModel.arPermissionDenials.tryEmit(
                    shouldShowRequestPermissionRationale(Manifest.permission.CAMERA),
                )
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The themed splash (AndroidX SplashScreen) covers the startup-state read; there is
        // no splash activity (screens-and-startup.md).
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        splashScreen.setKeepOnScreenCondition { startupViewModel.state.value == null }
        // v1 kept the screen alive unconditionally while the map is up (stargazers stare,
        // they don't touch); the flag replaces v1's belt-and-braces SCREEN_BRIGHT_WAKE_LOCK.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // The postSplashScreenTheme's windowFullscreen hides the status bar, but leaves the
        // window fitting itself around the navigation bar — opaque nav bar on API <35, where
        // the OS doesn't yet force edge-to-edge (R2.2/R2.4's cutout fixes already assume the
        // sky extends under both bars). This is what makes every navigationBarsPadding() call
        // in MapScreen/MapChrome mean something instead of resolving to ~0.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // API 29+ only; approved exception to the "no API 28 guards" policy (D9) rather than
        // raising minSdk back to 29 for this one cosmetic call — see build-and-tooling.md.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        displayRotation.rotation.value = currentDisplayRotation()
        // v1 StardroidApplication's per-process start snapshot; rotation recreates this
        // activity, so only the first creation logs.
        if (savedInstanceState == null) {
            logStartupSnapshot()
            pendingDeepLink.value = intent
        } else {
            sessionStartTimeMillis = savedInstanceState.getLong(SAVED_SESSION_START_TIME_KEY, 0L)
        }

        val imageLoader = AssetImageLoader(assets)
        // The EGL context version is fixed when the surface is created and cannot change
        // afterwards, so the backend choice is read once, here, and a change to it takes effect
        // on the next map launch (the settings row recreates the activity to make that prompt).
        // One blocking read of one preference at startup; the alternative is deferring surface
        // creation behind a coroutine, which buys nothing and costs a frame.
        val chosenBackend = runBlocking { settings.rendererBackend.first() }
        requestedBackend = chosenBackend
        var requestRender: () -> Unit = {}
        val backend =
            createRendererBackend(
                context = this,
                assets = assets,
                backend = chosenBackend,
                gles3Enabled = experimentConfig.isEnabled(Experiment.GLES3_RENDERER),
                density = resources.displayMetrics.density,
                imageLoader = imageLoader::load,
                onRendererInfo = rendererInfoStore::set,
                requestRender = { requestRender() },
            )
        // The backend in use, not the one requested: the kill switch or a device without GL ES 3.0
        // can force a fallback.
        lifecycleScope.launch {
            if (settings.enableAnalytics.first()) {
                analytics.setUserProperty(AnalyticsEvents.RENDERER_BACKEND, backend.backendName)
            }
        }
        glSurfaceView =
            GLSurfaceView(this).apply {
                setEGLContextClientVersion(backend.eglContextClientVersion)
                setEGLConfigChooser(8, 8, 8, 8, 16, 0)
                setRenderer(backend.surfaceRenderer)
                renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
                // Through-camera mode (camera-ar-mode.md/D64, Option A): the surface holds
                // alpha and composites above the CameraX preview plane but below the window.
                // Costless when the renderer clears opaque (the non-AR default).
                holder.setFormat(PixelFormat.TRANSLUCENT)
                setZOrderMediaOverlay(true)
            }
        // Only the GLES3 backend uses this, and only while a label fade is in flight; the rest
        // of the time RENDERMODE_WHEN_DIRTY still means a still device draws nothing (D23).
        requestRender = glSurfaceView::requestRender

        // Recreate when the backend preference stops matching what this activity asked for.
        //
        // Driving this from the preference rather than from the settings row's click is what
        // makes it work: the row's write is a suspending DataStore edit, so recreating straight
        // after the tap read the *old* value back and silently rebuilt the same backend, which
        // is why the change appeared to need a manual app restart. Comparing against what was
        // requested — not against the backend actually running — also means a device that
        // cannot do GL ES 3.0, and so falls back, does not recreate itself forever.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                settings.rendererBackend.collect { backend ->
                    if (backend != requestedBackend) recreate()
                }
            }
        }
        val connector = RenderConnector(backend.skyRenderer, glSurfaceView)
        val binder = RenderBinder(connector)
        lifecycleScope.launch {
            try {
                val layers = catalogAccess.layerRegistry().layers
                repeatOnLifecycle(Lifecycle.State.STARTED) {
                    binder.bindCamera(this, mapViewModel.camera)
                    binder.bindRenderState(this, mapViewModel.renderState)
                    binder.bindLayers(this, layers, settings)
                }
            } catch (e: Exception) {
                // TODO: Handle database/registry load failure gracefully per D24
            }
        }

        // v1 ActivityLightLevelChanger: night mode dims the screen by the auto-dimness
        // preference; day mode always restores the system brightness.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(
                    settings.nightMode,
                    settings.autoDimness,
                    ::Pair,
                ).collect { (night, dimness) -> applyScreenDimming(night, dimness) }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { magnetometerZReporter.run() }
        }

        // Fetches announcements and feature flags here, not at process start (#1498).
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { announcementSource.refresh() }
        }

        // Satellite downloads are scheduled only here (#1272). Recording the visit first means
        // the 14-day window the gates check already includes this one.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                startupState.setLastForegroundAt(Clock.System.now())
                SatelliteScheduler.followInVisibleSession(applicationContext)
            }
        }

        // Once per process (D151m): a recreated activity doesn't start it again.
        tonightPickWarmUp.start()

        val appVersionName = appVersionName(this)

        setContent {
            val nightMode by mapViewModel.nightMode.collectAsStateWithLifecycle()
            val startup by startupViewModel.state.collectAsStateWithLifecycle()
            val sharingEnabled = settingsViewModel.state.collectAsStateWithLifecycle().value.sharing
            val sensorWarningSuppressed by startupViewModel
                .suppressMissingSensorWarning
                .collectAsStateWithLifecycle()
            SkyMapTheme(nightMode) {
                // The splash holds until this first non-null state (v1's splash covered the
                // same routing decision), so the gate values are ready before anything shows.
                val gates = startup ?: return@SkyMapTheme
                // The start destination is decided once; the gates keep flowing after.
                val startOnWelcome = remember { gates.needsWarmWelcome }
                val sensorPresence = remember { sensorPresence() }
                val navController = rememberNavController()
                SkyMapNavHost(
                    navController = navController,
                    startOnWelcome = startOnWelcome,
                    welcomeVisible = gates.welcomeVisible,
                    glSurfaceView = glSurfaceView,
                    mapViewModel = mapViewModel,
                    layersViewModel = layersViewModel,
                    timeTravelViewModel = timeTravelViewModel,
                    searchViewModel = searchViewModel,
                    objectInfoViewModel = objectInfoViewModel,
                    locationViewModel = locationViewModel,
                    settingsViewModel = settingsViewModel,
                    galleryViewModel = galleryViewModel,
                    diagnosticsViewModel = diagnosticsViewModel,
                    calibrationViewModel = calibrationViewModel,
                    sensorPresence = sensorPresence,
                    sensorWarningSuppressed = sensorWarningSuppressed,
                    onWelcomeFinished = startupViewModel::completeWarmWelcome,
                    onWelcomeSkipped = startupViewModel::skipWarmWelcome,
                    onWelcomeStarted = startupViewModel::warmWelcomeStarted,
                    onWelcomeSlideViewed = startupViewModel::warmWelcomeSlideViewed,
                    onOpenTonight = {
                        tonightViewModel.open(AnalyticsEvents.TONIGHT_SOURCE_MENU)
                    },
                    onCardShown = tonightViewModel::cardShown,
                    onCardClosed = tonightViewModel::cardClosed,
                    onSearchStarted = tonightViewModel::searchStarted,
                    onSearchEnded = tonightViewModel::searchEnded,
                    onRequestLocationPermission = ::requestLocationPermission,
                    onRequestAutoLocation = ::requestAutoLocation,
                    onOpenAppSettings = ::openAppSettings,
                    arCamera = skyCameraPreview,
                    hasCameraPermission = {
                        checkSelfPermission(Manifest.permission.CAMERA) ==
                            PackageManager.PERMISSION_GRANTED
                    },
                    onRequestCameraPermission = {
                        cameraPermissionRequest.launch(Manifest.permission.CAMERA)
                    },
                    experimentConfig = experimentConfig,
                )
                // An open request made over the terms or the tour is kept (visible stays true)
                // and shows once they clear.
                if (!gates.needsEula && !gates.needsWarmWelcome) {
                    TonightSheet(
                        viewModel = tonightViewModel,
                        nightMode = nightMode,
                        onOpenObject = { objectInfoViewModel.show(CelestialObjectId(it)) },
                        onSearch = ::runSearch,
                        resolveSearch = {
                                id,
                                query,
                            ->
                            searchViewModel.resolveAnnounced(id, query)?.value
                        },
                        onFind = { id ->
                            navController.popBackStack(Routes.MAP, inclusive = false)
                            searchViewModel.selectById(CelestialObjectId(id))
                        },
                        // The map owns the location sheet, as for the menu's location item.
                        onSetLocation = {
                            navController.popBackStack(Routes.MAP, inclusive = false)
                            locationViewModel.requestSheet()
                        },
                        widgetRow = { TonightWidgetRow() },
                        share =
                            remember(experimentConfig, sharingEnabled) {
                                if (sharingEnabled &&
                                    experimentConfig.isEnabled(Experiment.SHARE_OBJECT)
                                ) {
                                    tonightShareAction(this@MainActivity, lifecycleScope)
                                } else {
                                    null
                                }
                            },
                    )
                }
                // The info card is a dialog window and would float above the EULA, so links
                // wait for acceptance; the pending intent is kept until then.
                if (!gates.needsEula) {
                    LaunchedEffect(navController) {
                        pendingDeepLink.filterNotNull().collect {
                            pendingDeepLink.value = null
                            handleDeepLink(it, navController)
                        }
                    }
                }
                // v1 SplashScreenActivity's gating order: the EULA blocks everything until
                // accepted (declining exits); What's New then shows on upgrades only. A true
                // fresh install never gets it (nothing to report); anyone with real
                // prior-version history who also needs the warm welcome gets What's New first,
                // as an overlay ahead of the still-pending tour underneath
                // (needsWhatsNewDuringWarmWelcome).
                if (gates.needsEula) {
                    // BACK exits without logging: a back gesture isn't a decision about the terms.
                    BackHandler(onBack = ::finish)
                    EulaScreen(
                        nightMode = nightMode,
                        onAccept = startupViewModel::acceptEula,
                        onDecline = {
                            startupViewModel.rejectEula()
                            finish()
                        },
                    )
                } else if (gates.whatsNewShowing) {
                    WhatsNewDialog(
                        nightMode = nightMode,
                        onDismiss = startupViewModel::dismissWhatsNew,
                        onOpenSupport = { navController.navigate(Routes.SUPPORT) },
                        onShown = startupViewModel::whatsNewShown,
                        onSupportAction = startupViewModel::whatsNewSupportAction,
                    )
                }
                // Remote announcement interstitial: only once every startup gate has cleared,
                // so it never stacks on the EULA, the tour or What's New.
                val gatesClear = !gates.needsEula && !gates.needsWarmWelcome && !gates.needsWhatsNew
                LaunchedEffect(gatesClear) {
                    if (gatesClear) announcementViewModel.loadIfNeeded()
                }
                val announcement by announcementViewModel.pending.collectAsStateWithLifecycle()
                announcement?.let { pending ->
                    AnnouncementDialog(
                        announcement = pending,
                        onOpen = {
                            (pending.action as? AnnouncementAction.Search)?.let {
                                searchViewModel.findAnnounced(it.objectId, it.query)
                            }
                            announcementViewModel.close()
                        },
                        onDismiss = announcementViewModel::dismiss,
                    )
                }
                // The branded version banner: shown once per cold start, covering the app while
                // it loads, then faded out to reveal the map (survives rotation via
                // rememberSaveable, so it plays once).
                var showBanner by rememberSaveable { mutableStateOf(true) }
                if (showBanner) {
                    VersionBanner(
                        versionName = appVersionName,
                        onFinished = { showBanner = false },
                        fallbackLogo = {
                            Image(
                                painter = painterResource(R.drawable.ic_launcher_foreground),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                            )
                        },
                    )
                }
            }
        }
    }

    // singleTop: a widget or notification tap while the app is open arrives here instead of
    // stacking a fresh copy of the app on top of the running one (#1105).
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingDeepLink.value = intent
    }

    private fun handleDeepLink(
        intent: Intent,
        navController: NavController,
    ) {
        // A widget tap (D75) lands on the tapped object's info card. Cards show on the map and
        // over the gallery, and leaving the gallery dismisses its card, so only other screens
        // return to the map. During the first-run tour there is no map yet; the card appears
        // when the tour ends and the map is composed.
        intent.getStringExtra(MoonWidget.EXTRA_SHOW_OBJECT_ID)?.let {
            if (navController.currentDestination?.route != Routes.GALLERY) {
                navController.popBackStack(Routes.MAP, inclusive = false)
            }
            objectInfoViewModel.show(CelestialObjectId(it))
            intent.removeExtra(MoonWidget.EXTRA_SHOW_OBJECT_ID)
        }
        // The widget header or background, or a digest or announcement notification (D149).
        if (intent.getBooleanExtra(EXTRA_SHOW_TONIGHT, false)) {
            navController.popBackStack(Routes.MAP, inclusive = false)
            tonightViewModel.open(
                intent.getStringExtra(EXTRA_TONIGHT_SOURCE)
                    ?: AnalyticsEvents.TONIGHT_SOURCE_NOTIFICATION,
            )
            intent.removeExtra(EXTRA_SHOW_TONIGHT)
            intent.removeExtra(EXTRA_TONIGHT_SOURCE)
        }
        // A widget banner whose announcement is a search.
        intent.getStringExtra(EXTRA_ANNOUNCEMENT_SEARCH)?.let {
            navController.popBackStack(Routes.MAP, inclusive = false)
            searchViewModel.findAnnounced(intent.getStringExtra(EXTRA_ANNOUNCEMENT_OBJECT), it)
            intent.removeExtra(EXTRA_ANNOUNCEMENT_SEARCH)
            intent.removeExtra(EXTRA_ANNOUNCEMENT_OBJECT)
        }
    }

    private fun runSearch(query: String) {
        searchViewModel.setQuery(query)
        searchViewModel.submit()
    }

    private fun sensorPresence(): SensorPresence {
        val sensors = sensorStatusSource
        return SensorPresence(
            hasCompass = sensors.hasSensor(SensorKind.MAGNETOMETER),
            hasAccelerometer = sensors.hasSensor(SensorKind.ACCELEROMETER),
            hasGyroscope = sensors.hasSensor(SensorKind.GYROSCOPE),
        )
    }

    private fun applyScreenDimming(
        nightMode: Boolean,
        dimness: AutoDimness,
    ) {
        val brightness =
            if (!nightMode) {
                WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            } else {
                when (dimness) {
                    AutoDimness.SYSTEM -> WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    AutoDimness.DIM -> WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF
                    // v1's hand-tuned level: dimmer than most system settings but visible on
                    // every device it was ever tried on (20/255).
                    AutoDimness.CLASSIC -> 20f / 255f
                }
            }
        window.attributes = window.attributes.also { it.screenBrightness = brightness }
    }

    /**
     * v1's start-of-session event and device user properties (`setUpAnalytics` +
     * `performFeatureCheck`): what sensors exist, which sensor path the map will take, the
     * local hour/day, and whether the user runs in night mode.
     */
    private fun logStartupSnapshot() {
        // The opt-out preference loads from DataStore asynchronously (AppModule's
        // enableAnalytics collector), racing this synchronous onCreate call — wait for it
        // first so an opted-out user's device/session details never reach Firebase.
        lifecycleScope.launch {
            if (!settings.enableAnalytics.first()) return@launch
            val analytics = analytics
            val sensors = sensorStatusSource
            val present =
                buildList {
                    if (sensors.hasSensor(SensorKind.ACCELEROMETER)) {
                        add(AnalyticsEvents.DEVICE_SENSORS_ACCELEROMETER)
                    }
                    if (sensors.hasSensor(SensorKind.GYROSCOPE)) {
                        add(AnalyticsEvents.DEVICE_SENSORS_GYRO)
                    }
                    if (sensors.hasSensor(SensorKind.MAGNETOMETER)) {
                        add(AnalyticsEvents.DEVICE_SENSORS_MAGNETIC)
                    }
                    if (sensors.hasSensor(SensorKind.ROTATION_VECTOR)) {
                        add(AnalyticsEvents.DEVICE_SENSORS_ROTATION)
                    }
                }
            analytics.setUserProperty(
                AnalyticsEvents.DEVICE_SENSORS,
                present.ifEmpty { listOf(AnalyticsEvents.DEVICE_SENSORS_NONE) }.joinToString("|"),
            )
            analytics.setUserProperty(
                AnalyticsEvents.HAS_GYRO,
                sensors.hasSensor(SensorKind.GYROSCOPE).toString(),
            )
            analytics.setUserProperty(
                AnalyticsEvents.HAS_ROTATION_VECTOR,
                sensors.hasSensor(SensorKind.ROTATION_VECTOR).toString(),
            )
            analytics.setUserProperty(AnalyticsEvents.USER_LOCALE, localeSource.current.tag)
            val nightMode = settings.nightMode.first()
            val disableGyro = settings.disableGyro.first()
            val sensorPath =
                when {
                    !orientationSource.available -> AnalyticsEvents.SENSOR_PATH_NONE
                    sensors.hasSensor(SensorKind.ROTATION_VECTOR) && !disableGyro ->
                        AnalyticsEvents.SENSOR_PATH_ROTATION_VECTOR
                    else -> AnalyticsEvents.SENSOR_PATH_ACCEL_MAG
                }
            val calendar = Calendar.getInstance()
            analytics.trackEvent(
                AnalyticsEvents.START_EVENT,
                mapOf(
                    AnalyticsEvents.START_EVENT_HOUR to calendar[Calendar.HOUR_OF_DAY],
                    // 0-based like v1 (Calendar.DAY_OF_WEEK - 1; Sunday = 0).
                    AnalyticsEvents.START_EVENT_DAY_OF_WEEK to
                        calendar[Calendar.DAY_OF_WEEK] - 1,
                    AnalyticsEvents.START_EVENT_NIGHT_MODE to nightMode,
                    AnalyticsEvents.START_EVENT_SENSOR_PATH to sensorPath,
                    AnalyticsEvents.START_EVENT_NAV_MODE to navigationMode(),
                ),
            )
        }
    }

    /**
     * Issue #1033: legacy 3-button nav shows a bright, unthemed system nav bar on API <=34.
     * `navigation_mode` is a hidden but permission-free `Settings.Secure` key (0 = 3-button,
     * 1 = 2-button/pie, deprecated pre-Q, 2 = gesture) — reading it here sizes how many users
     * are actually affected, since neither OS version nor OEM is a reliable proxy for nav mode.
     */
    private fun navigationMode(): String =
        try {
            when (Settings.Secure.getInt(contentResolver, "navigation_mode", -1)) {
                0 -> AnalyticsEvents.NAV_MODE_THREE_BUTTON
                1 -> AnalyticsEvents.NAV_MODE_TWO_BUTTON
                2 -> AnalyticsEvents.NAV_MODE_GESTURE
                else -> AnalyticsEvents.NAV_MODE_UNKNOWN
            }
        } catch (e: SecurityException) {
            AnalyticsEvents.NAV_MODE_UNKNOWN
        }

    override fun onStart() {
        super.onStart()
        if (sessionStartTimeMillis == 0L) {
            sessionStartTimeMillis = SystemClock.elapsedRealtime()
        }
        // v1 checkLocationPermissionOnResume: the user may have revoked the permission in
        // system settings while we were backgrounded.
        val state = locationController.state.value
        if (state is LocationState.Confirmed &&
            state.source == LocationSource.AUTO &&
            !hasLocationPermission()
        ) {
            locationController.onPermissionRevoked()
        }
        locationController.start()
    }

    override fun onStop() {
        // v1's session definition: map-foreground time, bucketed (`SessionBucketLength`).
        // Rotation tears this activity down and immediately recreates it, so skip logging
        // when a config change is in flight to avoid a spurious short session.
        if (!isChangingConfigurations && sessionStartTimeMillis != 0L) {
            val sessionLengthSeconds =
                ((SystemClock.elapsedRealtime() - sessionStartTimeMillis) / 1000)
                    .coerceAtLeast(0L)
                    .toInt()
            analytics.trackEvent(
                AnalyticsEvents.SESSION_LENGTH_EVENT,
                mapOf(
                    AnalyticsEvents.SESSION_LENGTH_TIME_VALUE to sessionLengthSeconds,
                    AnalyticsEvents.SESSION_BUCKET to
                        SessionBucket.forSeconds(sessionLengthSeconds).name,
                ),
            )
            sessionStartTimeMillis = 0L
        }
        locationController.stop()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // Called before onStop, so only persist across an actual recreation — otherwise a
        // background-then-killed process would restore this stale start time later and
        // inflate the next session's logged length.
        if (isChangingConfigurations) {
            outState.putLong(SAVED_SESSION_START_TIME_KEY, sessionStartTimeMillis)
        }
    }

    override fun onResume() {
        super.onResume()
        glSurfaceView.onResume()
    }

    override fun onPause() {
        super.onPause()
        glSurfaceView.onPause()
    }

    private fun currentDisplayRotation(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display?.rotation ?: Surface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.rotation
        }

    private fun hasLocationPermission(): Boolean =
        checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun requestLocationPermission() {
        locationPermissionRequest.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    /** The sheet's "Use Automatic Location": straight to auto if permitted, else ask first. */
    private fun requestAutoLocation() {
        if (hasLocationPermission()) {
            locationController.switchToAuto()
        } else {
            requestLocationPermission()
        }
    }

    /** The permanently-denied dialog's exit: this app's system settings page (v1). */
    private fun openAppSettings() {
        startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null),
            ),
        )
    }

    companion object {
        /** Intent extra: open the Tonight sheet (D149). */
        const val EXTRA_SHOW_TONIGHT = "extra_show_tonight"

        /** Intent extra: where the Tonight sheet was asked for (`AnalyticsEvents.TONIGHT_SOURCE_*`). */
        const val EXTRA_TONIGHT_SOURCE = "extra_tonight_source"

        private const val SAVED_SESSION_START_TIME_KEY = "saved_session_start_time"

        /** v1 `DiagnosticActivity.updateLocation`'s GPS-provider probe. */
        private fun gpsStatus(context: Context): GpsStatus {
            val manager =
                context.getSystemService(LocationManager::class.java)
                    ?: return GpsStatus.NO_GPS
            return try {
                when {
                    LocationManager.GPS_PROVIDER !in manager.allProviders -> GpsStatus.NO_GPS
                    manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> GpsStatus.ENABLED
                    else -> GpsStatus.DISABLED
                }
            } catch (e: SecurityException) {
                GpsStatus.PERMISSION_DISABLED
            }
        }

        /** v1's `updateNetwork`, on the non-deprecated `NetworkCapabilities` API. */
        private fun networkStatus(context: Context): NetworkStatus {
            val manager =
                context.getSystemService(ConnectivityManager::class.java)
                    ?: return NetworkStatus.DISCONNECTED
            return try {
                val activeNetwork = manager.activeNetwork ?: return NetworkStatus.DISCONNECTED
                val capabilities =
                    manager.getNetworkCapabilities(activeNetwork)
                        ?: return NetworkStatus.DISCONNECTED
                when {
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ->
                        NetworkStatus.CONNECTED_WIFI
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ->
                        NetworkStatus.CONNECTED_CELL
                    else -> NetworkStatus.CONNECTED
                }
            } catch (e: SecurityException) {
                NetworkStatus.DISCONNECTED
            }
        }
    }
}
