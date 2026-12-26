package com.huskerdev.stdlibx.graphics.gl

import com.huskerdev.stdlibx.graphics.GraphicsConfiguration
import com.huskerdev.stdlibx.graphics.GraphicsUIElement

class GLContextCreationException(message: String): Exception(message)

expect sealed interface GLContext: AutoCloseable {
    companion object {
        fun clear()

        operator fun invoke(
            element: GraphicsUIElement? = null,
            configuration: GraphicsConfiguration
        ): GLContext
    }
    val handle: Long

    val majorVersion: Int
    val minorVersion: Int
    val profile: GLProfile
    val debug: Boolean

    val handles: LongArray

    @Suppress("RedundantModalityModifier")
    open fun makeCurrent()

    @Suppress("RedundantModalityModifier")
    open override fun close()
}

// Window
interface WGLContext: GLContext {
    val dcHandle: Long
}

// macOS
interface CGLContext: GLContext {
    val nsHandle: Long
}

// ios/tvos
interface EAGLContext: GLContext

// Linux (X11)
interface GLXContext: GLContext {
    val display: Long
    val drawable: Long
}

// Linux (X11/Wayland), Android
interface EGLContext: GLContext {
    val display: Long
    val surfaceRead: Long
    val surfaceWrite: Long
}

// Browser
interface WebGLContext: GLContext {
    val version: Int
}