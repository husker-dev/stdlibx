package com.huskerdev.stdlibx.ui.desktop

import com.huskerdev.stdlibx.graphics.GraphicsUIElement
import com.huskerdev.stdlibx.ui.Window

expect interface DesktopWindow: Window, GraphicsUIElement {
    val handles: LongArray // 2-elements array
}

interface WinDesktopWindow: DesktopWindow

interface NSDesktopWindow: DesktopWindow

interface X11DesktopWindow: DesktopWindow {
    val displayHandle: Long
}

interface WaylandDesktopWindow: DesktopWindow {
    val displayHandle: Long
}