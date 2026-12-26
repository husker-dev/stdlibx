package com.huskerdev.stdlibx.graphics.gl

import android.os.Build
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLContext as NativeContext
import javax.microedition.khronos.egl.EGLDisplay

// EGL10 does not expose the ES version and EGL_KHR_create_context tokens.
private const val EGL_CONTEXT_CLIENT_VERSION = 0x3098
private const val EGL_CONTEXT_MINOR_VERSION_KHR = 0x30fb
private const val EGL_CONTEXT_FLAGS_KHR = 0x30fc
private const val EGL_CONTEXT_OPENGL_DEBUG_BIT_KHR = 1
private const val EGL_OPENGL_ES_BIT = 1
private const val EGL_OPENGL_ES2_BIT = 4
private const val EGL_OPENGL_ES3_BIT_KHR = 0x40

internal class ContextChoice(val format: EGLConfig, val context: NativeContext)

internal fun chooseContext(
    egl: EGL10,
    display: EGLDisplay,
    config: GLGraphicsConfiguration,
    surfaceTypes: Int,
    shared: NativeContext
): ContextChoice {
    val pixel = config.pixelFormat
    val extended = "EGL_KHR_create_context" in egl.eglQueryString(display, EGL10.EGL_EXTENSIONS).orEmpty().split(' ')

    if (config.debug && !extended)
        throw GLContextCreationException("Debug contexts require EGL_KHR_create_context")
    if ((surfaceTypes and EGL10.EGL_WINDOW_BIT) != 0 && !pixel.doubleBuffering)
        throw GLContextCreationException("Single-buffered SurfaceView rendering is unsupported")

    val versions = when (config.majorVersion) {
        -1 -> when {
            Build.VERSION.SDK_INT >= 18 -> listOf(3, 2, 1)
            Build.VERSION.SDK_INT >= 8 -> listOf(2, 1)
            else -> listOf(1)
        }
        in 1..3 -> listOf(config.majorVersion)
        else -> throw GLContextCreationException("Unsupported OpenGL ES version: ${config.majorVersion}")
    }

    var failure = "No compatible EGL configuration"
    for (major in versions) {
        val renderable = when (major) {
            3 -> EGL_OPENGL_ES3_BIT_KHR
            2 -> EGL_OPENGL_ES2_BIT
            else -> EGL_OPENGL_ES_BIT
        }
        val attrs = intArrayOf(
            EGL10.EGL_RENDERABLE_TYPE, renderable,
            EGL10.EGL_SURFACE_TYPE, surfaceTypes,
            EGL10.EGL_RED_SIZE, pixel.redBits,
            EGL10.EGL_GREEN_SIZE, pixel.greenBits,
            EGL10.EGL_BLUE_SIZE, pixel.blueBits,
            EGL10.EGL_ALPHA_SIZE, if (pixel.transparency) maxOf(1, pixel.alphaBits) else pixel.alphaBits,
            EGL10.EGL_DEPTH_SIZE, pixel.depthBits,
            EGL10.EGL_STENCIL_SIZE, pixel.stencilBits,
            EGL10.EGL_SAMPLE_BUFFERS, if (pixel.msaa > 0) 1 else 0,
            EGL10.EGL_SAMPLES, pixel.msaa,
            EGL10.EGL_NONE
        )
        val count = IntArray(1)
        if (!egl.eglChooseConfig(display, attrs, null, 0, count)) {
            failure = "eglChooseConfig failed: 0x${egl.eglGetError().toString(16)}"
            continue
        }
        if (count[0] == 0)
            continue

        val formats = arrayOfNulls<EGLConfig>(count[0])
        egl.requireSuccess(egl.eglChooseConfig(display, attrs, formats, formats.size, count), "eglChooseConfig")

        val contextAttrs = buildList {
            add(EGL_CONTEXT_CLIENT_VERSION)
            add(major)
            if (extended && config.minorVersion >= 0) {
                add(EGL_CONTEXT_MINOR_VERSION_KHR)
                add(config.minorVersion)
            }
            if (config.debug) {
                add(EGL_CONTEXT_FLAGS_KHR)
                add(EGL_CONTEXT_OPENGL_DEBUG_BIT_KHR)
            }
            add(EGL10.EGL_NONE)
        }.toIntArray()

        for (format in formats.filterNotNull()) {
            val context = egl.eglCreateContext(display, format, shared, contextAttrs)
            if (context != EGL10.EGL_NO_CONTEXT)
                return ContextChoice(format, context)
            failure = "eglCreateContext(ES $major) failed: 0x${egl.eglGetError().toString(16)}"
        }
    }
    throw GLContextCreationException(failure)
}
