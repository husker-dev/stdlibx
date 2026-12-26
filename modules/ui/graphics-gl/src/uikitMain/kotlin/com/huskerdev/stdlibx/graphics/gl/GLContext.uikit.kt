@file:OptIn(ExperimentalForeignApi::class)

package com.huskerdev.stdlibx.graphics.gl

import com.huskerdev.stdlibx.graphics.gl.EAGLContext as IEAGLContext
import com.huskerdev.stdlibx.graphics.*
import com.huskerdev.stdlibx.ui.uikit.UIKitViewElement
import kotlinx.cinterop.*
import platform.EAGL.*
import platform.Foundation.NSThread
import platform.gles3.*

actual sealed interface GLContext : AutoCloseable {
    actual val handle: Long
    actual val handles: LongArray
    actual val majorVersion: Int
    actual val minorVersion: Int
    actual val profile: GLProfile
    actual val debug: Boolean

    actual fun makeCurrent() =
        (this as AppleGLContext).bind()

    actual override fun close() =
        (this as AppleGLContext).release()

    actual companion object {
        actual fun clear() {
            check(EAGLContext.setCurrentContext(null)) { "Cannot clear the current EAGL context" }
        }

        actual operator fun invoke(
            element: GraphicsUIElement?,
            configuration: GraphicsConfiguration
        ): GLContext {
            if (element != null && element !is UIKitViewElement)
                throw GLContextCreationException("OpenGL ES requires a UIKitViewElement")
            return createContext(element, GLGraphicsConfiguration(configuration))
        }
    }
}

internal fun createContext(element: UIKitViewElement?, config: GLGraphicsConfiguration): AppleGLContext {
    if (element != null)
        check(NSThread.isMainThread) { "Attach EAGL layers on the main thread" }
    val device = config.device

    if (device != null && (device !is GLGraphicsDevice || device.handle != 0L))
        throw GLContextCreationException("EAGL only supports the default device")
    if (config.debug)
        throw GLContextCreationException("EAGL does not support debug contexts")
    if (config.minorVersion !in -1..0 || config.majorVersion !in listOf(-1, 2, 3))
        throw GLContextCreationException("EAGL supports OpenGL ES 2.0 and 3.0")

    val shared = config.shareWith?.let {
        (it as? AppleGLContext)?.native
            ?: throw GLContextCreationException("A live EAGL context is required for sharing")
    }
    val versions = when {
        config.majorVersion != -1 -> listOf(config.majorVersion)
        shared != null -> listOf(shared.API.toInt())
        else -> listOf(3, 2)
    }
    for (major in versions) {
        if (shared != null && shared.API.toInt() != major)
            throw GLContextCreationException("Shared EAGL contexts must have the same OpenGL ES version")
        val context = allocateContext(major.toULong(), shared?.sharegroup)
            ?: continue
        return AppleGLContext(context, element, config.pixelFormat)
    }
    throw GLContextCreationException("Unable to create OpenGL ES context for versions $versions")
}

// The Objective-C initializers can return nil. Keep that result for the ES 3 -> 2 fallback.
@Suppress("DEPRECATION", "DEPRECATION_ERROR")
private fun allocateContext(api: EAGLRenderingAPI, group: EAGLSharegroup?): EAGLContext? =
    if (group == null) EAGLContext.alloc()?.initWithAPI(api)
    else EAGLContext.alloc()?.initWithAPI(api, group)

internal class AppleGLContext(
    context: EAGLContext,
    element: UIKitViewElement?,
    format: GLPixelFormat
) : IEAGLContext {
    var native: EAGLContext? = context
        private set

    override val handle = context.objcPtr().toLong()
    override val handles = longArrayOf(handle, 0, 0, 0)
    override val majorVersion = context.API.toInt()
    override val minorVersion = 0
    override val profile = GLProfile.CORE
    override val debug = false

    val drawable = element?.let {
        if (format.msaa > 1) {
            val maxSamples = withCurrent {
                memScoped {
                    val limit = alloc<IntVar>()
                    glGetIntegerv(GL_MAX_SAMPLES.toUInt(), limit.ptr)
                    limit.value
                }
            }
            if (format.msaa > maxSamples)
                throw GLContextCreationException("Requested ${format.msaa} samples, device supports $maxSamples")
        }
        GLDrawable(it, format)
    }

    fun bind() {
        val context = checkNotNull(native) { "GL context is closed" }
        check(EAGLContext.setCurrentContext(context)) { "Cannot make EAGL context current" }
        drawable?.let {
            if (NSThread.isMainThread && it.needsResize()) {
                it.discard()
                it.updateSize()
            }
            it.bind(context)
        }
    }

    fun <T> withCurrent(block: (EAGLContext) -> T): T {
        val context = checkNotNull(native) { "GL context is closed" }
        val previous = EAGLContext.currentContext()
        if (previous != context)
            check(EAGLContext.setCurrentContext(context)) { "Cannot make EAGL context current" }
        try {
            return block(context)
        } finally {
            if (EAGLContext.currentContext() != previous) EAGLContext.setCurrentContext(previous)
        }
    }

    fun rendererName() = withCurrent {
        glGetString(GL_RENDERER.toUInt())?.reinterpret<ByteVar>()?.toKString() ?: "Apple OpenGL ES"
    }

    fun release() {
        val context = native ?: return
        if (drawable != null) check(NSThread.isMainThread) { "Detach EAGL layers on the main thread" }
        try {
            drawable?.let { target ->
                withCurrent { target.close() }
            }
        } finally {
            if (EAGLContext.currentContext() == context) GLContext.clear()
            native = null
        }
    }
}
