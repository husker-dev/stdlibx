package com.huskerdev.stdlibx.ui.android

import com.huskerdev.stdlibx.ui.Application

expect object AndroidApplication: Application {
    override fun invokeLater(block: () -> Unit)
    override fun invokeOnApplicationThread(block: () -> Unit)
}