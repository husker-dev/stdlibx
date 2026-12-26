package com.huskerdev.stdlibx.ui

interface Application {
    fun invokeLater(block: () -> Unit)
    fun invokeOnApplicationThread(block: () -> Unit)
}