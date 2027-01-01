/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ios

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.google.android.stardroid.share.ShareBranding
import com.google.android.stardroid.share.ShareCompositor
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlin.test.Test

/** What the shutter leads to, with Settings' Sharing on and off. */
class SkySharingTest {
    private class FakeHost(
        override var sharingEnabled: Boolean = true,
        override var arModeOn: Boolean = true,
        private val mapWorks: Boolean = true,
        private val cameraWorks: Boolean = true,
        private val saveResult: PhotoSave = PhotoSave.SAVED,
    ) : SkySharingHost {
        val events = mutableListOf<String>()
        var stillGate: CompletableDeferred<Unit>? = null

        override suspend fun captureMap() = ImageBitmap(40, 80).takeIf { mapWorks }

        override suspend fun takeStill(): ImageBitmap? {
            events += "still"
            stillGate?.await()
            return ImageBitmap(60, 80).takeIf { cameraWorks }
        }

        override suspend fun cameraDim() = 0.0

        override fun branding() = ShareBranding(null, "Sky Map", "Get it", "https://getskymap.app")

        override fun logShare() {
            events += "logged"
        }

        override suspend fun send(image: ImageBitmap): Boolean {
            events += "sent ${image.width}"
            return true
        }

        override suspend fun save(image: ImageBitmap): PhotoSave {
            events += "saved ${image.width}"
            return saveResult
        }

        override suspend fun showCaptureFailed() {
            events += "capture failed"
        }

        override suspend fun showSaveResult(result: PhotoSave) {
            events += "told $result"
        }
    }

    private fun share(
        host: FakeHost,
        act: suspend SkySharing.(settle: suspend () -> Unit) -> Unit,
    ) = runBlocking {
        val job = Job()
        val compositor =
            ShareCompositor(
                TextMeasurer(createFontFamilyResolver(), Density(1f), LayoutDirection.Ltr, 0),
            )
        val sharing =
            SkySharing(CoroutineScope(coroutineContext + job), compositor, host)
        sharing.act {
            while (job.children.any { it.isActive }) job.children.first { it.isActive }.join()
        }
        job.complete()
    }

    @Test
    fun withSharingOnAPickedLayoutIsSentAndNotSaved() {
        val host = FakeHost()
        share(host) { settle ->
            start(null)
            settle()
            pick(layouts!!.overlay)
            assertThat(layouts).isNull()
            assertThat(inProgress).isTrue()
            settle()
            assertThat(inProgress).isFalse()
        }
        assertThat(host.events).isEqualTo(listOf("logged", "still", "sent 40"))
    }

    @Test
    fun withSharingOffAPickedLayoutIsSavedAndNotSentOrLogged() {
        val host = FakeHost(sharingEnabled = false)
        share(host) { settle ->
            start(null)
            settle()
            pick(layouts!!.sideBySide)
            settle()
        }
        assertThat(host.events).isEqualTo(listOf("still", "saved 80", "told SAVED"))
    }

    @Test
    fun aRefusedPhotosPermissionIsReported() {
        val host = FakeHost(sharingEnabled = false, saveResult = PhotoSave.NOT_ALLOWED)
        share(host) { settle ->
            start(null)
            settle()
            pick(layouts!!.overlay)
            settle()
        }
        assertThat(host.events.last()).isEqualTo("told NOT_ALLOWED")
    }

    @Test
    fun withoutAStillTheMapAloneIsSentOnlyIfSharingIsOn() {
        val on = FakeHost(cameraWorks = false)
        val off = FakeHost(cameraWorks = false, sharingEnabled = false)
        for (host in listOf(on, off)) {
            share(host) { settle ->
                start(null)
                settle()
                assertThat(layouts).isNull()
            }
        }
        assertThat(on.events).isEqualTo(listOf("logged", "still", "sent 40"))
        assertThat(off.events).isEqualTo(listOf("still", "capture failed"))
    }

    @Test
    fun aFailedMapCaptureIsReportedAndTakesNoPhoto() {
        val host = FakeHost(mapWorks = false)
        share(host) { settle ->
            start(null)
            settle()
        }
        assertThat(host.events).isEqualTo(listOf("logged", "capture failed"))
    }

    @Test
    fun theShutterIsIgnoredWhileAPhotoIsBeingTaken() {
        val host = FakeHost().apply { stillGate = CompletableDeferred() }
        share(host) { settle ->
            start(null)
            start(null)
            host.stillGate!!.complete(Unit)
            settle()
            // Nor while the choice is up.
            start(null)
            settle()
        }
        assertThat(host.events).isEqualTo(listOf("logged", "still"))
    }

    @Test
    fun nothingIsOfferedIfTheCameraWasTurnedOffMeanwhile() {
        val host = FakeHost().apply { stillGate = CompletableDeferred() }
        share(host) { settle ->
            start(null)
            while (host.events.lastOrNull() != "still") yield()
            host.arModeOn = false
            host.stillGate!!.complete(Unit)
            settle()
            assertThat(layouts).isNull()
            assertThat(inProgress).isFalse()
        }
    }
}
