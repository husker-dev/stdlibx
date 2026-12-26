package com.huskerdev.stdlibx.graphics.gl

import android.annotation.SuppressLint
import android.opengl.EGL14
import android.opengl.EGLObjectHandle
import android.os.Build
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.huskerdev.stdlibx.graphics.GraphicsConfiguration
import com.huskerdev.stdlibx.graphics.GraphicsUIElement
import com.huskerdev.stdlibx.ui.android.AndroidViewElement
import java.io.Closeable
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.egl.EGLSurface
import javax.microedition.khronos.opengles.GL10
import javax.microedition.khronos.egl.EGLContext as NativeContext

actual sealed interface GLContext: Closeable {
    actual val handle: Long
    actual val majorVersion: Int
    actual val minorVersion: Int
    actual val profile: GLProfile
    actual val debug: Boolean
    actual val handles: LongArray

    actual fun makeCurrent() =
        (this as EGLContextImpl).bind()

    actual override fun close() =
        (this as EGLContextImpl).release()

    actual companion object {
        actual fun clear() {
            val egl = NativeContext.getEGL() as EGL10
            val display = egl.eglGetCurrentDisplay()
            if (display != EGL10.EGL_NO_DISPLAY)
                egl.unbind(display)
        }

        actual operator fun invoke(
            element: GraphicsUIElement?,
            configuration: GraphicsConfiguration
        ): GLContext {
            val holder = if (element != null) {
                val view = (element as? AndroidViewElement)?.view as? SurfaceView
                    ?: throw GLContextCreationException("An Android SurfaceView is required")
                view.holder
            } else null
            return createEglContext(holder, GLGraphicsConfiguration(configuration))
        }
    }
}

internal class EglFailure(operation: String, val error: Int) :
    IllegalStateException("$operation failed (EGL 0x${error.toString(16)})")

internal fun EGL10.requireSuccess(success: Boolean, operation: String) {
    if (!success) throw EglFailure(operation, eglGetError())
}

private fun EGL10.unbind(display: EGLDisplay) {
    requireSuccess(eglMakeCurrent(display, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_SURFACE,
        EGL10.EGL_NO_CONTEXT), "eglMakeCurrent(clear)")
}

internal class EGLContextImpl(
    private val egl: EGL10,
    private val eglDisplay: EGLDisplay,
    internal val nativeContext: NativeContext,
    private val format: EGLConfig,
    private val initialSurface: EGLSurface,
    override val majorVersion: Int,
    override val minorVersion: Int,
    override val debug: Boolean,
    internal val rendererName: String,
    override val handles: LongArray
) : EGLContext {
    override val profile = GLProfile.CORE
    override val handle = handles[0]
    override val display = handles[1]
    override val surfaceRead get() = handles[2]
    override val surfaceWrite get() = handles[3]

    private var surface = initialSurface
    private var boundSurface = initialSurface

    @Volatile
    internal var closed = false

    internal fun attachWindow(holder: SurfaceHolder) {
        if (surface != initialSurface)
            return

        val window = egl.eglCreateWindowSurface(eglDisplay, format, holder, intArrayOf(EGL10.EGL_NONE))
        egl.requireSuccess(window != EGL10.EGL_NO_SURFACE, "eglCreateWindowSurface")
        surface = window
    }

    internal fun detachWindow() {
        if (closed || surface == initialSurface)
            return

        val window = surface
        surface = initialSurface
        try {
            bind()
        } finally {
            egl.eglDestroySurface(eglDisplay, window)
        }
    }

    internal fun bind() {
        check(!closed) { "GL context is closed" }
        egl.requireSuccess(egl.eglMakeCurrent(eglDisplay, surface, surface, nativeContext), "eglMakeCurrent")
        if (surface != boundSurface) {
            if (Build.VERSION.SDK_INT >= 17) {
                val current = NativeHandles.current()
                handles[2] = current[2]
                handles[3] = current[3]
            }
            boundSurface = surface
        }
    }

    internal fun swapBuffers() {
        check(!closed) { "GL context is closed" }
        egl.requireSuccess(egl.eglSwapBuffers(eglDisplay, surface), "eglSwapBuffers")
    }

    @Synchronized
    internal fun release() {
        if (closed) return
        closed = true

        try {
            if (egl.eglGetCurrentContext() == nativeContext) egl.unbind(eglDisplay)
        } finally {
            if (surface != initialSurface)
                egl.eglDestroySurface(eglDisplay, surface)
            egl.eglDestroySurface(eglDisplay, initialSurface)
            egl.eglDestroyContext(eglDisplay, nativeContext)
            egl.eglTerminate(eglDisplay)
        }
    }
}

@SuppressLint("NewApi")
private object NativeHandles {

    @Suppress("DEPRECATION")
    private fun EGLObjectHandle.address(): Long =
        if (Build.VERSION.SDK_INT >= 21) nativeHandle else handle.toLong() and 0xffffffffL

    fun current() = longArrayOf(
        EGL14.eglGetCurrentContext().address(),
        EGL14.eglGetCurrentDisplay().address(),
        EGL14.eglGetCurrentSurface(EGL14.EGL_READ).address(),
        EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW).address()
    )
}

internal fun createEglContext(
    holder: SurfaceHolder?,
    config: GLGraphicsConfiguration,
    attachable: Boolean = false
): EGLContextImpl {
    if (holder != null && !holder.surface.isValid)
        throw GLContextCreationException("SurfaceView has no valid surface yet")

    if (config.device != null &&
        (config.device !is GLGraphicsDevice || config.device?.handle != 0L))
        throw GLContextCreationException("Android only supports the default EGL display")

    val shared = config.shareWith?.let {
        if (it !is EGLContextImpl || it.closed)
            throw GLContextCreationException("A live Android EGL context is required for sharing")
        it.nativeContext
    } ?: EGL10.EGL_NO_CONTEXT

    val egl = NativeContext.getEGL() as EGL10
    val display = egl.eglGetDisplay(EGL10.EGL_DEFAULT_DISPLAY)

    if (display == EGL10.EGL_NO_DISPLAY || !egl.eglInitialize(display, IntArray(2)))
        throw GLContextCreationException("Cannot initialize EGL: 0x${egl.eglGetError().toString(16)}")

    var context = EGL10.EGL_NO_CONTEXT
    var surface = EGL10.EGL_NO_SURFACE
    try {
        val surfaceTypes = when {
            holder != null -> EGL10.EGL_WINDOW_BIT
            attachable -> EGL10.EGL_PBUFFER_BIT or EGL10.EGL_WINDOW_BIT
            else -> EGL10.EGL_PBUFFER_BIT
        }

        val choice = chooseContext(egl, display, config, surfaceTypes, shared)
        context = choice.context

        surface = if (holder == null) {
            egl.eglCreatePbufferSurface(display, choice.format, intArrayOf(
                EGL10.EGL_WIDTH, 1, EGL10.EGL_HEIGHT, 1, EGL10.EGL_NONE
            ))
        } else egl.eglCreateWindowSurface(display, choice.format, holder, intArrayOf(EGL10.EGL_NONE))

        egl.requireSuccess(surface != EGL10.EGL_NO_SURFACE, "eglCreateSurface")

        // Inspect the new context without replacing the caller's current context.
        val oldDisplay = egl.eglGetCurrentDisplay()
        val oldContext = egl.eglGetCurrentContext()
        val oldRead = egl.eglGetCurrentSurface(EGL10.EGL_READ)
        val oldDraw = egl.eglGetCurrentSurface(EGL10.EGL_DRAW)
        egl.requireSuccess(egl.eglMakeCurrent(display, surface, surface, context), "eglMakeCurrent")

        try {
            val version = (context.gl as GL10).glGetString(GL10.GL_VERSION).orEmpty()

            val match = Regex("""(\d+)\.(\d+)""").find(version)
                ?: throw GLContextCreationException("Invalid OpenGL ES version: $version")
            val major = match.groupValues[1].toInt()
            val minor = match.groupValues[2].toInt()

            if (config.majorVersion > 0 && (major < config.majorVersion ||
                (major == config.majorVersion && minor < config.minorVersion))
            ) throw GLContextCreationException("Requested ES ${config.majorVersion}.${config.minorVersion}, got $version")

            val renderer = (context.gl as GL10).glGetString(GL10.GL_RENDERER)
                ?: "Default OpenGL ES device"

            return EGLContextImpl(
                egl = egl,
                eglDisplay = display,
                nativeContext = context,
                format = choice.format,
                initialSurface = surface,
                majorVersion = major,
                minorVersion = minor,
                debug = config.debug,
                rendererName = renderer,
                handles = if (Build.VERSION.SDK_INT >= 17) NativeHandles.current() else LongArray(4)
            )
        } finally {
            if (oldContext == EGL10.EGL_NO_CONTEXT)
                egl.unbind(display)
            else egl.requireSuccess(egl.eglMakeCurrent(oldDisplay, oldDraw, oldRead, oldContext), "restore EGL context")
        }
    } catch (e: Throwable) {
        if (surface != EGL10.EGL_NO_SURFACE)
            egl.eglDestroySurface(display, surface)
        if (context != EGL10.EGL_NO_CONTEXT)
            egl.eglDestroyContext(display, context)

        egl.eglTerminate(display)
        if (e is GLContextCreationException || e is Error)
            throw e
        throw GLContextCreationException(e.message ?: "Failed to create EGL context").apply { initCause(e) }
    }
}
