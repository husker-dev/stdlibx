package com.huskerdev.stdlibx.ui.android

import android.os.Handler
import android.os.Looper
import com.huskerdev.stdlibx.ui.Application

actual object AndroidApplication: Application {
    private val mainLooper: Looper = Looper.getMainLooper()
    private val mainHandler: Handler = Handler(mainLooper)

    actual override fun invokeLater(block: () -> Unit) {
        mainHandler.post(block)
    }

    actual override fun invokeOnApplicationThread(block: () -> Unit) {
        if (Looper.myLooper() == mainLooper) block()
        else mainHandler.post(block)
    }
}