package com.huskerdev.stdlibx.ui.desktop

import com.huskerdev.stdlibx.ui.Window

expect object DesktopApplication {
    val windows: List<Window>

    fun runApplicationLoop(init: () -> Unit)
    fun cancelApplicationLoop()
}