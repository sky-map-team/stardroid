/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.gles3

import android.opengl.GLES30
import org.junit.Assume.assumeTrue
import java.lang.reflect.Proxy
import javax.microedition.khronos.opengles.GL10

/**
 * An [OffscreenGlContext] with an RGBA8 texture bound as the framebuffer's colour attachment,
 * which is bound on creation. Call [release] from `@After`.
 */
class OffscreenTarget private constructor(
    private val context: OffscreenGlContext,
    private val fbo: Int,
    private val texture: Int,
) {
    /** `GLSurfaceView.Renderer` takes a GL10 it never uses here: every call goes through GLES30. */
    val gl10: GL10 =
        Proxy.newProxyInstance(GL10::class.java.classLoader, arrayOf(GL10::class.java)) { _, _, _ ->
            null
        } as GL10

    fun bind() = GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)

    fun release() {
        GLES30.glDeleteFramebuffers(1, intArrayOf(fbo), 0)
        // A throwaway cache: nothing here binds through GlState, so there is nothing for the
        // delete notification to correct.
        deleteTextures(GlState(), intArrayOf(texture))
        context.release()
    }

    companion object {
        /** Skips the test (via an assumption) when the device has no GL ES 3.0 context. */
        fun createOrSkip(
            width: Int,
            height: Int,
        ): OffscreenTarget {
            val context = OffscreenGlContext.createOrNull()
            assumeTrue("No GL ES 3.0 context available on this device", context != null)
            val texture = genTexture()
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D,
                0,
                GLES30.GL_RGBA8,
                width,
                height,
                0,
                GLES30.GL_RGBA,
                GLES30.GL_UNSIGNED_BYTE,
                null,
            )
            val names = IntArray(1)
            GLES30.glGenFramebuffers(1, names, 0)
            val target = OffscreenTarget(context!!, names[0], texture)
            target.bind()
            GLES30.glFramebufferTexture2D(
                GLES30.GL_FRAMEBUFFER,
                GLES30.GL_COLOR_ATTACHMENT0,
                GLES30.GL_TEXTURE_2D,
                texture,
                0,
            )
            return target
        }
    }
}
