package com.huskerdev.stdlibx.graphics.gl

import com.huskerdev.stdlibx.graphics.*
import com.huskerdev.stdlibx.ui.desktop.DesktopWindow

actual sealed interface GLContext: AutoCloseable {
    actual companion object {
        init {
            loadLibStdlibxgraphicsglSync()
        }

        actual fun clear() =
            contextClear()

        actual operator fun invoke(
            element: GraphicsUIElement?,
            configuration: GraphicsConfiguration
        ): GLContext {
            val configuration = GLGraphicsConfiguration(configuration)
            val pixelFormat = configuration.pixelFormat

            val description = when (element) {
                null -> createContext(
                    deviceHandle = configuration.device?.handle ?: 0,
                    shareWith = configuration.shareWith?.handle ?: 0,
                    profile = configuration.profile.ordinal,
                    majorVersion = configuration.majorVersion,
                    minorVersion = configuration.minorVersion,
                    debug = configuration.debug
                )
                is DesktopWindow -> createContextInWindow(
                    windowHandle1 = element.handles[0],
                    windowHandle2 = element.handles[1],
                    deviceHandle = configuration.device?.handle ?: 0,
                    shareWith = configuration.shareWith?.handle ?: 0,
                    profile = configuration.profile.ordinal,
                    majorVersion = configuration.majorVersion,
                    minorVersion = configuration.minorVersion,
                    debug = configuration.debug,
                    msaa = pixelFormat.msaa,
                    doubleBuffering = pixelFormat.doubleBuffering,
                    redBits = pixelFormat.redBits,
                    greenBits = pixelFormat.greenBits,
                    blueBits = pixelFormat.blueBits,
                    alphaBits = pixelFormat.alphaBits,
                    depthBits = pixelFormat.depthBits,
                    stencilBits = pixelFormat.stencilBits,
                    transparency = pixelFormat.transparency
                )
                else -> throw UnsupportedOperationException()
            }

            if(description.error != null)
                throw GLContextCreationException("Failed to create GL context: ${description.error}")

            return when (description.type) {
                GlContextType.WGL -> WGLContextImpl(description)
                GlContextType.CGL -> CGLContextImpl(description)
                GlContextType.GLX -> GLXContextImpl(description)
                GlContextType.EGL -> EGLContextImpl(description)
            }
        }
    }

    actual val handle: Long
    actual val majorVersion: Int
    actual val minorVersion: Int
    actual val profile: GLProfile
    actual val debug: Boolean

    actual val handles: LongArray

    actual fun makeCurrent() = contextMakeCurrent(
        handles[0],
        handles[1],
        handles[2],
        handles[3]
    )

    actual override fun close() = contextClose(
        handles[0],
        handles[1],
        handles[2],
        handles[3]
    )
}

// Window
data class WGLContextImpl(
    override val dcHandle: Long,
    override val handle: Long,
    override val majorVersion: Int,
    override val minorVersion: Int,
    override val profile: GLProfile,
    override val debug: Boolean,
): WGLContext {
    override val handles: LongArray = longArrayOf(handle, dcHandle, 0, 0)

    internal constructor(description: GlContextDescription): this(
        handle = description.handles!![0],
        dcHandle = description.handles!![1],
        majorVersion = description.majorVersion,
        minorVersion = description.minorVersion,
        profile = GLProfile.entries[description.profile],
        debug = description.debug
    ) {
        handles[2] = description.handles!![2]
        handles[3] = description.handles!![3]
    }
}

// macOS
data class CGLContextImpl(
    override val nsHandle: Long,
    override val handle: Long,
    override val majorVersion: Int,
    override val minorVersion: Int,
    override val profile: GLProfile,
    override val debug: Boolean,
): CGLContext {
    override val handles: LongArray = longArrayOf(handle, nsHandle, 0, 0)

    internal constructor(description: GlContextDescription): this(
        handle = description.handles!![0],
        nsHandle = description.handles!![1],
        majorVersion = description.majorVersion,
        minorVersion = description.minorVersion,
        profile = GLProfile.entries[description.profile],
        debug = description.debug
    )
}

// Linux (X11)
data class GLXContextImpl(
    override val display: Long,
    override val drawable: Long,
    override val handle: Long,
    override val majorVersion: Int,
    override val minorVersion: Int,
    override val profile: GLProfile,
    override val debug: Boolean,
): GLXContext {
    override val handles: LongArray = longArrayOf(handle, display, drawable, 0)

    internal constructor(description: GlContextDescription): this(
        handle = description.handles!![0],
        display = description.handles!![1],
        drawable = description.handles!![2],
        majorVersion = description.majorVersion,
        minorVersion = description.minorVersion,
        profile = GLProfile.entries[description.profile],
        debug = description.debug
    )
}

// Linux (X11/Wayland)
data class EGLContextImpl(
    override val display: Long,
    override val surfaceRead: Long,
    override val surfaceWrite: Long,
    override val handle: Long,
    override val majorVersion: Int,
    override val minorVersion: Int,
    override val profile: GLProfile,
    override val debug: Boolean,
): EGLContext {
    override val handles: LongArray = longArrayOf(handle, display, surfaceRead, surfaceWrite)

    internal constructor(description: GlContextDescription): this(
        handle = description.handles!![0],
        display = description.handles!![1],
        surfaceRead = description.handles!![2],
        surfaceWrite = description.handles!![3],
        majorVersion = description.majorVersion,
        minorVersion = description.minorVersion,
        profile = GLProfile.entries[description.profile],
        debug = description.debug
    )
}