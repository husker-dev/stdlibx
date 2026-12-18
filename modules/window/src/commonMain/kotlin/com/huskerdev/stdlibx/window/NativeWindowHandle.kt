package com.huskerdev.stdlibx.window

sealed interface NativeWindowHandle {
    val handle: Long
}

data class WinWindowHandle(
    override val handle: Long
): NativeWindowHandle

data class NSWindowHandle(
    override val handle: Long
): NativeWindowHandle

data class X11WindowHandle(
    override val handle: Long,
    val display: Long,
): NativeWindowHandle

data class WaylandWindowHandle(
    override val handle: Long
): NativeWindowHandle