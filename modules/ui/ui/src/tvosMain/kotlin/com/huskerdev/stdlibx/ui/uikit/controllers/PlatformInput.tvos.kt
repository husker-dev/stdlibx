package com.huskerdev.stdlibx.ui.uikit.controllers

import com.huskerdev.stdlibx.ui.uikit.UIKitElement
import platform.UIKit.*

internal actual class PlatformInput actual constructor(private val element: UIKitElement) {
    actual fun buttons(event: UIEvent?) = 1

    actual val focused: Boolean
        get() = element.view.isFocused()

    actual fun requestFocus() {
        UIFocusSystem.focusSystemForEnvironment(element.view)?.requestFocusUpdateToEnvironment(element.view)
    }

    actual fun updateCursor() = Unit

    actual fun twist(touch: UITouch) = 0f
}
