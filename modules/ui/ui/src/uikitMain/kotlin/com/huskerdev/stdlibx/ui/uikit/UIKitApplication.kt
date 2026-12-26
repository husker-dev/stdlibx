package com.huskerdev.stdlibx.ui.uikit

import com.huskerdev.stdlibx.ui.Application
import platform.Foundation.NSThread
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

actual object UIKitApplication: Application {

    actual override fun invokeLater(block: () -> Unit) =
        dispatch_async(dispatch_get_main_queue(), block)

    actual override fun invokeOnApplicationThread(block: () -> Unit) {
        if (NSThread.isMainThread)
            block()
        else invokeLater(block)
    }
}
