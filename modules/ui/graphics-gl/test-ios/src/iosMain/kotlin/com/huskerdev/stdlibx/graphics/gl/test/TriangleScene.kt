package com.huskerdev.stdlibx.graphics.gl.test

import com.huskerdev.stdlibx.graphics.gl.GLGraphicsApi
import com.huskerdev.stdlibx.graphics.gl.GLGraphicsConfiguration
import com.huskerdev.stdlibx.ui.uikit.UIKitViewElement
import platform.UIKit.UIViewController

@Suppress("unused")
class TriangleScene {
    private val element = UIKitViewElement()
    val viewController = UIViewController()

    init {
        GLGraphicsApi.installOn(
            element = element,
            renderer = TriangleRenderer(),
            configuration = GLGraphicsConfiguration(majorVersion = 3, minorVersion = 0)
        )
        viewController.view = element.view
    }

    fun close() {
        element.api?.dispatchDestroy()
    }
}
