/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.clouds

import com.google.android.stardroid.clouds.CloudForecastResponse.Body
import com.google.android.stardroid.clouds.CloudForecastResponse.Failure
import com.google.android.stardroid.data.satellites.TextFiles
import com.google.android.stardroid.events.parseCloudForecast
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.settings.CloudForecastChoice
import com.google.android.stardroid.settings.FakeSettings
import com.google.android.stardroid.startup.Experiment
import com.google.android.stardroid.startup.ExperimentConfig
import com.google.android.stardroid.startup.FakeStartupState
import com.google.android.stardroid.startup.StartupRouter
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class CloudForecastRepositoryTest {
    private class MemoryFiles : TextFiles {
        var text: String? = null
        var failReads = false
        var failWrites = false

        override fun read(name: String): String? {
            check(!failReads) { "unreadable" }
            return text
        }

        override fun replace(
            name: String,
            text: String,
        ) {
            check(!failWrites) { "disk full" }
            this.text = text
        }
    }

    private class MutableClock(
        var now: Instant,
    ) : Clock {
        override fun now() = now
    }

    private class Flags : ExperimentConfig {
        var atLaunch = true
        var now = true

        override fun isEnabled(experiment: Experiment) =
            experiment == Experiment.CLOUD_FORECAST && atLaunch

        override fun isEnabledNow(experiment: Experiment) =
            experiment == Experiment.CLOUD_FORECAST && now
    }

    private val start = Instant.parse("2026-12-22T18:00:00Z")
    private val clock = MutableClock(start)
    private val files = MemoryFiles()
    private val flags = Flags()
    private val settings =
        FakeSettings().apply { cloudForecastState.value = CloudForecastChoice.ON }
    private val startupState =
        FakeStartupState().apply {
            eulaAcceptedVersionState.value = StartupRouter.EULA_VERSION_CODE
        }
    private val source = FakeCloudForecastSource { Body(body()) }
    private var failuresReported = 0

    private val requests get() = source.requests.size

    private fun TestScope.repository(
        source: CloudForecastSource = this@CloudForecastRepositoryTest.source,
        experiments: ExperimentConfig = flags,
        onRequestFailed: () -> Unit = { failuresReported++ },
    ) = CloudForecastRepository(
        source = source,
        files = files,
        experiments = experiments,
        settings = settings,
        startupRouter = StartupRouter(startupState, appVersion = 1),
        scope = backgroundScope,
        onRequestFailed = onRequestFailed,
        clock = clock,
        ioContext = StandardTestDispatcher(testScheduler),
    )

    private fun body(
        cover: Int = 10,
        fetched: Instant = clock.now,
    ) = """{"start":${start.epochSeconds},"cover":[$cover,20],
        |"fetched":${fetched.epochSeconds},
        |
        |"credit":{"text":"Weather data","url":"https://example.com/"}}
        """.trimMargin()

    private fun forecast(
        cover: Int = 10,
        fetched: Instant = start,
    ) = checkNotNull(parseCloudForecast(body(cover, fetched)))

    // Gates

    @Test
    fun aRequestIsMadeForTheRoundedLocation() =
        runTest {
            assertThat(repository().fetch(LONDON)).isEqualTo(forecast())
            assertThat(source.requests).isEqualTo(listOf(LatLong(51.5, -0.25)))
            assertThat(failuresReported).isEqualTo(0)
        }

    private fun closedGate(
        location: LatLong? = LONDON,
        close: () -> Unit,
    ) = runTest {
        val repository = repository()
        repository.fetch(LONDON)
        close()

        // Nothing from the fresh cache, and no request once that is gone.
        assertThat(repository.cached(location)).isEqualTo(CachedClouds(null, false))
        assertThat(repository.fetch(location)).isNull()
        files.text = null
        assertThat(repository.cached(location)).isEqualTo(CachedClouds(null, false))
        assertThat(repository.fetch(location)).isNull()
        assertThat(requests).isEqualTo(1)
        assertThat(failuresReported).isEqualTo(0)
    }

    @Test
    fun nothingWithTheFlagOffAtLaunch() = closedGate { flags.atLaunch = false }

    @Test
    fun nothingOnceTheFlagIsTurnedOff() = closedGate { flags.now = false }

    @Test
    fun nothingWithTheSettingOff() =
        closedGate { settings.cloudForecastState.value = CloudForecastChoice.OFF }

    @Test
    fun nothingUntilTheUserIsAsked() =
        closedGate { settings.cloudForecastState.value = CloudForecastChoice.NOT_ASKED }

    @Test
    fun nothingUntilTheTermsAreAccepted() =
        closedGate { startupState.eulaAcceptedVersionState.value = -1 }

    @Test
    fun nothingWithoutALocation() = closedGate(location = null) {}

    // Cache

    @Test
    fun anEmptyCacheSaysARequestFollowsWithoutMakingIt() =
        runTest {
            assertThat(repository().cached(LONDON)).isEqualTo(CachedClouds(null, true))
            assertThat(requests).isEqualTo(0)
        }

    @Test
    fun aCopyUnderThreeHoursOldIsUsedWithoutARequest() =
        runTest {
            repository().fetch(LONDON)
            clock.now = start + 3.hours - 1.minutes

            val restarted = repository()
            assertThat(restarted.cached(LONDON)).isEqualTo(CachedClouds(forecast(), false))
            assertThat(restarted.fetch(LONDON)).isEqualTo(forecast())
            assertThat(requests).isEqualTo(1)
        }

    @Test
    fun aCopyOverThreeHoursOldIsReplaced() =
        runTest {
            val repository = repository()
            repository.fetch(LONDON)
            clock.now = start + 3.hours + 1.minutes
            source.respond = { Body(body(cover = 90)) }

            assertThat(repository.cached(LONDON)).isEqualTo(CachedClouds(null, true))
            val replaced = forecast(90, clock.now)
            assertThat(repository.fetch(LONDON)).isEqualTo(replaced)
            assertThat(requests).isEqualTo(2)
            assertThat(repository.cached(LONDON)).isEqualTo(CachedClouds(replaced, false))
        }

    @Test
    fun aFailedRequestFallsBackToACopyUnderTwelveHoursOld() =
        runTest {
            val repository = repository()
            repository.fetch(LONDON)
            clock.now = start + 12.hours - 1.minutes
            source.respond = { Failure() }

            assertThat(repository.fetch(LONDON)).isEqualTo(forecast())
            // Still there for the next open, while no request may be made.
            assertThat(repository.cached(LONDON)).isEqualTo(CachedClouds(forecast(), false))
        }

    @Test
    fun aFailedRequestDoesNotUseACopyOverTwelveHoursOld() =
        runTest {
            val repository = repository()
            repository.fetch(LONDON)
            clock.now = start + 12.hours + 1.minutes
            source.respond = { Failure() }

            assertThat(repository.fetch(LONDON)).isNull()
            assertThat(repository.cached(LONDON)).isEqualTo(CachedClouds(null, false))
        }

    @Test
    fun theFallbackAgeCountsFromWhenTheProxyFetchedIt() =
        runTest {
            source.respond = { Body(body(fetched = start - 3.hours)) }
            val repository = repository()
            repository.fetch(LONDON)
            clock.now = start + 9.hours + 1.minutes
            source.respond = { Failure() }

            assertThat(repository.fetch(LONDON)).isNull()
        }

    @Test
    fun theFallbackIsNoYoungerThanItsDownload() =
        runTest {
            // This device's clock is two hours behind the proxy's.
            source.respond = { Body(body(fetched = start + 2.hours)) }
            val repository = repository()
            repository.fetch(LONDON)
            clock.now = start + 12.hours + 1.minutes
            source.respond = { Failure() }

            assertThat(repository.fetch(LONDON)).isNull()
        }

    @Test
    fun aCopyForAnotherCellIsNeverUsed() =
        runTest {
            val repository = repository()
            repository.fetch(LONDON)
            source.respond = { Failure() }

            assertThat(repository.cached(PARIS)).isEqualTo(CachedClouds(null, true))
            assertThat(repository.fetch(PARIS)).isNull()
            assertThat(requests).isEqualTo(2)
            assertThat(repository.cached(PARIS)).isEqualTo(CachedClouds(null, false))
        }

    @Test
    fun anUnreadableFileIsNoCache() =
        runTest {
            val repository = repository()
            repository.fetch(LONDON)
            files.failReads = true

            assertThat(repository.cached(LONDON)).isEqualTo(CachedClouds(null, true))
            assertThat(repository.fetch(LONDON)).isEqualTo(forecast())
            assertThat(requests).isEqualTo(2)
        }

    @Test
    fun aCorruptFileIsNoCache() =
        runTest {
            repository().fetch(LONDON)
            val good = checkNotNull(files.text)
            val corrupt =
                listOf(
                    "",
                    "\n\n",
                    "nonsense",
                    good.take(good.length / 2),
                    good.replace("downloadedAt=", "downloadedAt=x"),
                )
            for (text in corrupt) {
                files.text = text
                assertThat(repository().cached(LONDON)).isEqualTo(CachedClouds(null, true))
            }
        }

    @Test
    fun aFutureDatedFileIsNoCache() =
        runTest {
            repository().fetch(LONDON)
            clock.now = start - 1.hours
            source.respond = { Failure() }

            val repository = repository()
            assertThat(repository.cached(LONDON)).isEqualTo(CachedClouds(null, true))
            assertThat(repository.fetch(LONDON)).isNull()
            assertThat(requests).isEqualTo(2)
        }

    @Test
    fun aForecastThatCannotBeWrittenIsKeptInMemory() =
        runTest {
            files.failWrites = true
            val repository = repository()
            assertThat(repository.fetch(LONDON)).isEqualTo(forecast())

            clock.now = start + 3.hours - 1.minutes
            assertThat(repository.fetch(LONDON)).isEqualTo(forecast())
            assertThat(requests).isEqualTo(1)

            clock.now = start + 3.hours
            assertThat(repository.cached(LONDON)).isEqualTo(CachedClouds(null, true))
        }

    @Test
    fun theCopyInMemoryIsPreferredToAnOlderFile() =
        runTest {
            val repository = repository()
            repository.fetch(LONDON)
            files.failWrites = true
            clock.now = start + 3.hours + 1.minutes
            source.respond = { Body(body(cover = 90)) }
            repository.fetch(LONDON)

            val newer = CachedClouds(forecast(90, clock.now), false)
            assertThat(repository.cached(LONDON)).isEqualTo(newer)
            assertThat(repository.fetch(LONDON)).isEqualTo(newer.forecast)
            assertThat(requests).isEqualTo(2)
        }

    @Test
    fun aWriteThatWorksAgainReplacesTheCopyInMemory() =
        runTest {
            files.failWrites = true
            val repository = repository()
            repository.fetch(LONDON)
            clock.now = start + 4.hours
            files.failWrites = false
            source.respond = { Body(body(cover = 90)) }
            repository.fetch(LONDON)

            val saved = CachedClouds(forecast(90, clock.now), false)
            assertThat(repository.cached(LONDON)).isEqualTo(saved)
            assertThat(repository().cached(LONDON)).isEqualTo(saved)
        }

    // Failures

    private fun waitsAfter(
        failure: Failure,
        wait: Duration,
    ) = runTest {
        source.respond = { failure }
        val repository = repository()
        assertThat(repository.fetch(LONDON)).isNull()
        assertThat(failuresReported).isEqualTo(1)

        clock.now = start + wait - 1.seconds
        for (each in listOf(repository, repository())) {
            assertThat(each.cached(LONDON)).isEqualTo(CachedClouds(null, false))
            assertThat(each.fetch(LONDON)).isNull()
        }
        assertThat(requests).isEqualTo(1)
        assertThat(failuresReported).isEqualTo(1)

        clock.now = start + wait
        source.respond = { Body(body()) }
        assertThat(repository().fetch(LONDON)).isEqualTo(forecast(fetched = clock.now))
        assertThat(requests).isEqualTo(2)
    }

    @Test
    fun noRetryForFifteenMinutes() = waitsAfter(Failure(), 15.minutes)

    @Test
    fun aLongerRetryAfterIsObeyed() = waitsAfter(Failure(retryAfter = 6.hours), 6.hours)

    @Test
    fun aShorterRetryAfterIsObeyed() = waitsAfter(Failure(retryAfter = 1.minutes), 1.minutes)

    @Test
    fun aRetryAfterIsCutToADay() = waitsAfter(Failure(retryAfter = 1000.hours), 24.hours)

    @Test
    fun aNegativeRetryAfterCountsAsNone() = waitsAfter(Failure(retryAfter = -(1.hours)), 15.minutes)

    @Test
    fun aZeroRetryAfterCountsAsNone() = waitsAfter(Failure(retryAfter = Duration.ZERO), 15.minutes)

    @Test
    fun aStoredWaitIsCutToADay() =
        runTest {
            files.text = "failedAt=$start\nretryAt=${start + 1000.hours}\n\n"
            clock.now = start + 24.hours - 1.seconds
            assertThat(repository().cached(LONDON)).isEqualTo(CachedClouds(null, false))
            clock.now = start + 24.hours
            assertThat(repository().cached(LONDON)).isEqualTo(CachedClouds(null, true))
        }

    @Test
    fun aFailureStopsRequestsForEveryLocation() =
        runTest {
            source.respond = { Failure() }
            val repository = repository()
            repository.fetch(LONDON)

            assertThat(repository.cached(PARIS)).isEqualTo(CachedClouds(null, false))
            assertThat(repository.fetch(PARIS)).isNull()
            assertThat(requests).isEqualTo(1)
        }

    /** Overlapping requests, answered [first] then [second], leave a 6 h wait. */
    private fun sixHourWaitHolds(
        first: CloudForecastResponse,
        second: CloudForecastResponse,
    ) = runTest {
        source.respond = {
            if (requests == 1) delay(1.seconds).let { first } else delay(2.seconds).let { second }
        }
        val repository = repository()
        val calls = listOf(LONDON, PARIS).map { async { repository.fetch(it) } }
        calls.forEach { it.await() }
        assertThat(requests).isEqualTo(2)

        clock.now = start + 6.hours - 1.seconds
        for (each in listOf(repository, repository())) {
            assertThat(each.cached(LONDON).requestFollows).isFalse()
        }
        clock.now = start + 6.hours
        assertThat(repository.cached(LONDON).requestFollows).isTrue()
    }

    @Test
    fun anotherCellsSuccessKeepsTheWait() =
        sixHourWaitHolds(first = Failure(retryAfter = 6.hours), second = Body(body()))

    @Test
    fun aShorterWaitDoesNotReplaceALongerOne() =
        sixHourWaitHolds(first = Failure(retryAfter = 6.hours), second = Failure())

    @Test
    fun aLongerWaitReplacesAShorterOne() =
        sixHourWaitHolds(first = Failure(), second = Failure(retryAfter = 6.hours))

    @Test
    fun aThrowingFailureHookLosesNothing() =
        runTest {
            val repository = repository(onRequestFailed = { error("analytics") })
            repository.fetch(LONDON)
            clock.now = start + 4.hours
            source.respond = { Failure() }
            assertThat(repository.fetch(LONDON)).isEqualTo(forecast())

            clock.now = start + 5.hours
            source.respond = { Body(body(cover = 90)) }
            assertThat(repository.fetch(LONDON)).isEqualTo(forecast(90, clock.now))
        }

    @Test
    fun aFailureIsNotRetriedOnItsOwn() =
        runTest {
            source.respond = { Failure() }
            repository().fetch(LONDON)
            clock.now = start + 1.hours
            delay(1.hours)
            assertThat(requests).isEqualTo(1)
        }

    @Test
    fun theWaitHoldsWhenItCannotBeWritten() =
        runTest {
            files.failWrites = true
            source.respond = { Failure() }
            val repository = repository()
            repository.fetch(LONDON)
            repository.fetch(LONDON)
            assertThat(requests).isEqualTo(1)
        }

    @Test
    fun settingTheClockBackEndsTheWait() =
        runTest {
            source.respond = { Failure() }
            val repository = repository()
            repository.fetch(LONDON)
            clock.now = start - 1.hours
            assertThat(repository.cached(LONDON).requestFollows).isTrue()
        }

    private fun countsAsAFailure(respond: suspend () -> CloudForecastResponse) =
        runTest {
            source.respond = respond
            val repository = repository()
            assertThat(repository.fetch(LONDON)).isNull()
            assertThat(repository.cached(LONDON)).isEqualTo(CachedClouds(null, false))
            assertThat(failuresReported).isEqualTo(1)
        }

    @Test
    fun aMalformedBodyIsAFailure() = countsAsAFailure { Body("<html>") }

    @Test
    fun anExceptionIsAFailure() = countsAsAFailure { error("no network") }

    @Test
    fun theSourcesOwnTimeoutIsAFailure() =
        countsAsAFailure { withTimeout(1.seconds) { delay(1.hours) }.let { Failure() } }

    // Timing

    @Test
    fun aHangingSourceIsAFailureAfterFiveSeconds() =
        runTest {
            // Ignores cancellation, as a blocking HTTP call does.
            source.respond = { withContext(NonCancellable) { delay(1.hours) }.let { Failure() } }
            val repository = repository()

            assertThat(repository.fetch(LONDON)).isNull()
            assertThat(currentTime).isEqualTo(5.seconds.inWholeMilliseconds)
            assertThat(failuresReported).isEqualTo(1)
            assertThat(repository.fetch(LONDON)).isNull()
            assertThat(requests).isEqualTo(1)
        }

    @Test
    fun aSlowAnswerWithinFiveSecondsIsUsed() =
        runTest {
            source.respond = { delay(5.seconds - 1.milliseconds).let { Body(body()) } }
            assertThat(repository().fetch(LONDON)).isEqualTo(forecast())
        }

    @Test
    fun concurrentCallsShareOneRequest() =
        runTest {
            val answer = CompletableDeferred<CloudForecastResponse>()
            source.respond = { answer.await() }
            val repository = repository()
            val calls = List(3) { async { repository.fetch(LONDON) } }
            runCurrent()

            assertThat(repository.cached(LONDON)).isEqualTo(CachedClouds(null, true))
            answer.complete(Body(body()))
            calls.forEach { assertThat(it.await()).isEqualTo(forecast()) }
            assertThat(requests).isEqualTo(1)
        }

    @Test
    fun concurrentCallersReportOneFailure() =
        runTest {
            source.respond = { delay(1.seconds).let { Failure() } }
            val repository = repository()
            List(3) { async { repository.fetch(LONDON) } }.forEach { it.await() }
            assertThat(failuresReported).isEqualTo(1)
        }

    @Test
    fun anotherCellDoesNotJoinTheRequest() =
        runTest {
            source.respond = {
                val cover = if (requests == 1) 10 else 90
                delay(1.seconds).let { Body(body(cover)) }
            }
            val repository = repository()
            val london = async { repository.fetch(LONDON) }
            runCurrent()
            val paris = async { repository.fetch(PARIS) }

            assertThat(london.await()).isEqualTo(forecast(10))
            assertThat(paris.await()).isEqualTo(forecast(90))
            assertThat(requests).isEqualTo(2)
        }

    @Test
    fun theRequestSurvivesItsCallerBeingCancelled() =
        runTest {
            val answer = CompletableDeferred<CloudForecastResponse>()
            source.respond = { answer.await() }
            val repository = repository()
            val caller = launch { repository.fetch(LONDON) }
            runCurrent()
            caller.cancelAndJoin()

            // Still in flight: a second call joins it.
            val second = async { repository.fetch(LONDON) }
            runCurrent()
            answer.complete(Body(body()))

            assertThat(second.await()).isEqualTo(forecast())
            assertThat(repository.cached(LONDON)).isEqualTo(CachedClouds(forecast(), false))
            assertThat(requests).isEqualTo(1)
            assertThat(failuresReported).isEqualTo(0)
        }

    @Test
    fun theFDroidConfigMakesNoRequest() =
        runTest {
            val repository = repository(CloudForecastSource.None, ExperimentConfig.Static)
            assertThat(repository.cached(LONDON)).isEqualTo(CachedClouds(null, false))
            assertThat(repository.fetch(LONDON)).isNull()
            // None answers every request with a failure, so no failure means it was never asked.
            assertThat(failuresReported).isEqualTo(0)
            assertThat(files.text).isNull()
        }

    private companion object {
        val LONDON = LatLong(51.4779, -0.2015)
        val PARIS = LatLong(48.8566, 2.3522)
    }
}
