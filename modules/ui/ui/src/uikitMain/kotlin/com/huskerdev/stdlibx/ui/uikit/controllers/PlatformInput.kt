package com.huskerdev.stdlibx.ui.uikit.controllers

import com.huskerdev.stdlibx.ui.uikit.UIKitElement
import platform.UIKit.UIEvent
import platform.UIKit.UITouch

internal expect class PlatformInput(element: UIKitElement) {
    val focused: Boolean

    fun buttons(event: UIEvent?): Int
    fun requestFocus()
    fun updateCursor()
    fun twist(touch: UITouch): Float
}
