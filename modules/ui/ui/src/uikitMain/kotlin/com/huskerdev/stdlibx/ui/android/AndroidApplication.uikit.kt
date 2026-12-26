package com.huskerdev.stdlibx.ui.android

import com.huskerdev.stdlibx.ui.Application

actual object AndroidApplication : Application {
    actual override fun invokeLater(block: () -> Unit) {
        throw UnsupportedOperationException()
    }

    actual override fun invokeOnApplicationThread(block: () -> Unit) {
        throw UnsupportedOperationException()
    }
}
