package com.huskerdev.stdlibx.ui.uikit

import com.huskerdev.stdlibx.ui.Application

expect object UIKitApplication : Application {
    override fun invokeLater(block: () -> Unit)
    override fun invokeOnApplicationThread(block: () -> Unit)
}