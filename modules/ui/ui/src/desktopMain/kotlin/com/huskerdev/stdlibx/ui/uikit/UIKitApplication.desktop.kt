package com.huskerdev.stdlibx.ui.uikit

import com.huskerdev.stdlibx.ui.Application

actual object UIKitApplication : Application {
    actual override fun invokeLater(block: () -> Unit) {
        throw UnsupportedOperationException()
    }

    actual override fun invokeOnApplicationThread(block: () -> Unit) {
        throw UnsupportedOperationException()
    }
}