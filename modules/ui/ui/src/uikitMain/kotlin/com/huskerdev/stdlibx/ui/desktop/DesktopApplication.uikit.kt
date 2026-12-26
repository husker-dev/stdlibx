package com.huskerdev.stdlibx.ui.desktop

import com.huskerdev.stdlibx.ui.Window

actual object DesktopApplication {
    actual val windows: List<Window>
        get() = throw UnsupportedOperationException()

    actual fun runApplicationLoop(init: () -> Unit) {
        throw UnsupportedOperationException()
    }

    actual fun cancelApplicationLoop() {
        throw UnsupportedOperationException()
    }
}
