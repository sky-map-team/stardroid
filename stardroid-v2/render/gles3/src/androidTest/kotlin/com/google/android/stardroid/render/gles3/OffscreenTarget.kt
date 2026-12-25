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
import org.junit.AssumptionViolatedException
import org.junit.rules.ExternalResource
import java.lang.reflect.Proxy
import javax.microedition.khronos.opengles.GL10

/**
 * An [OffscreenGlContext] with an RGBA8 [width] x [height] texture as the bound framebuffer's
 * colour attachment. Skips the test when the device has no GL ES 3.0 context.
 */
class OffscreenTarget(
    private val width: Int,
    private val height: Int,
) : ExternalResource() {
    private lateinit var context: OffscreenGlContext
    private var fbo = 0
    private var texture = 0

    /** Inert GL10 for GLSurfaceView.Renderer callbacks; all drawing goes through GLES30. */
    val gl10: GL10 =
        Proxy.newProxyInstance(GL10::class.java.classLoader, arrayOf(GL10::class.java)) { _, _, _ ->
            null
        } as GL10

    fun bind() = GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)

    /** Loses the EGL context and every GL object in it, then sets the target up in a new one. */
    fun recreateContext() {
        after()
        before()
    }

    // ExternalResource skips after() when this throws, so release the context ourselves.
    override fun before() {
        val ctx =
            OffscreenGlContext.createOrNull()
                ?: throw AssumptionViolatedException(
                    "No GL ES 3.0 context available on this device",
                )
        context = ctx
        try {
            texture = genTexture()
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
            fbo = names[0]
            bind()
            GLES30.glFramebufferTexture2D(
                GLES30.GL_FRAMEBUFFER,
                GLES30.GL_COLOR_ATTACHMENT0,
                GLES30.GL_TEXTURE_2D,
                texture,
                0,
            )
        } catch (e: Throwable) {
            ctx.release()
            throw e
        }
    }

    override fun after() {
        try {
            if (fbo != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(fbo), 0)
            // Throwaway GlState: required by the signature, nothing here binds through it.
            if (texture != 0) deleteTextures(GlState(), intArrayOf(texture))
        } finally {
            context.release()
        }
    }
}
