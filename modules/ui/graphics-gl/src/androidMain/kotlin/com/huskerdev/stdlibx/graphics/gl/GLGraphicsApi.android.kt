package com.huskerdev.stdlibx.graphics.gl

import android.graphics.PixelFormat
import android.os.Looper
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.huskerdev.stdlibx.graphics.GraphicsApi
import com.huskerdev.stdlibx.graphics.GraphicsApiCreationException
import com.huskerdev.stdlibx.graphics.GraphicsConfiguration
import com.huskerdev.stdlibx.graphics.GraphicsDevice
import com.huskerdev.stdlibx.graphics.GraphicsRenderer
import com.huskerdev.stdlibx.graphics.GraphicsUIElement
import com.huskerdev.stdlibx.ui.android.AndroidSurfaceViewElement
import com.huskerdev.stdlibx.ui.android.AndroidViewElement

private const val EGL_CONTEXT_LOST = 0x300e
private const val EGL_BAD_SURFACE = 0x300d
private const val EGL_BAD_NATIVE_WINDOW = 0x300b

actual class GLGraphicsApi private constructor(
    actual override val element: GraphicsUIElement,
    val renderer: GraphicsRenderer,
    private val configuration: GLGraphicsConfiguration,
    private val holder: SurfaceHolder
) : GraphicsApi {
    actual companion object: GraphicsApi.Companion {
        actual override val name: String = "OpenGL"

        actual override val devices: List<GraphicsDevice> by lazy {
            createEglContext(null, GLGraphicsConfiguration(
                pixelFormat = GLPixelFormat(depthBits = 0, stencilBits = 0, alphaBits = 0)
            )).use { probe ->
                listOf(GLGraphicsDevice(0L, probe.rendererName))
            }
        }

        actual override fun supportsElement(element: GraphicsUIElement): Boolean =
            element is AndroidSurfaceViewElement

        actual override fun installOn(
            element: GraphicsUIElement,
            renderer: GraphicsRenderer,
            configuration: GraphicsConfiguration
        ) {
            check(Looper.myLooper() == Looper.getMainLooper()) { "Install graphics on the UI thread" }
            check(element.api == null) { "Graphics API is already set" }

            val view = (element as? AndroidViewElement)?.view as? SurfaceView
                ?: throw IllegalArgumentException("OpenGL requires SurfaceView")

            val config = GLGraphicsConfiguration(configuration)
            if (config.pixelFormat.transparency)
                view.holder.setFormat(PixelFormat.TRANSLUCENT)

            val api = GLGraphicsApi(element, renderer, config, view.holder)
            element.api = api

            view.holder.addCallback(api.surfaceCallback)
            if (view.holder.surface.isValid)
                api.surfaceCallback.surfaceCreated(view.holder)
        }
    }

    @Volatile
    var context: GLContext = createContext()
        private set

    private var initialized = false
    private val worker = GLRenderThread(::detachSurface, ::paint, ::release)

    private fun createContext(): EGLContextImpl = try {
        createEglContext(null, configuration, attachable = true)
    } catch (e: GLContextCreationException) {
        throw GraphicsApiCreationException(e)
    }

    private val surfaceCallback = object: SurfaceHolder.Callback {
        override fun surfaceCreated(holder: SurfaceHolder) {
            if (element.api !== this@GLGraphicsApi)
                return
            val frame = holder.surfaceFrame
            worker.resize(frame.width(), frame.height())
            element.requestFrame()
        }

        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            worker.resize(width, height)
            element.requestFrame()
        }

        override fun surfaceDestroyed(holder: SurfaceHolder) {
            worker.detachSurface()
        }
    }

    actual override fun dispatchPaint() {
        worker.requestFrame()
    }

    actual override fun dispatchDestroy() {
        check(Looper.myLooper() == Looper.getMainLooper()) { "Destroy graphics on the UI thread" }

        holder.removeCallback(surfaceCallback)
        if (element.api === this)
            element.api = null
        worker.shutdown()
    }

    private fun recoverContext() {
        initialized = false
        context.close()
        context = createContext()
        element.requestFrame()
    }

    private fun detachSurface() {
        try {
            (context as EGLContextImpl).detachWindow()
        } catch (e: EglFailure) {
            if (e.error != EGL_CONTEXT_LOST) throw e
            recoverContext()
        }
    }

    private fun paint(width: Int, height: Int) {
        if (width <= 0 || height <= 0 || !holder.surface.isValid)
            return

        val gl = context as EGLContextImpl
        try {
            gl.attachWindow(holder)
            gl.makeCurrent()
            if (!initialized) {
                renderer.init(this)
                initialized = true
            }
            renderer.paint(this, width, height)
            gl.swapBuffers()
        } catch (e: EglFailure) {
            when (e.error) {
                EGL_CONTEXT_LOST -> recoverContext()
                EGL_BAD_SURFACE, EGL_BAD_NATIVE_WINDOW -> detachSurface()
                else -> throw e
            }
        }
    }

    private fun release() {
        context.use { gl ->
            if (initialized) {
                initialized = false
                try {
                    gl.makeCurrent()
                } catch (_: EglFailure) {
                    return
                }
                renderer.destroy(this)
            }
        }
    }
}
