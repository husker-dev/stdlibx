package com.huskerdev.stdlibx.graphics

import com.huskerdev.stdlibx.ui.UIElement

interface GraphicsUIElement: UIElement {
    var api: GraphicsApi?

    fun requestFrame()

    fun <T: GraphicsConfiguration> bindGraphicsApi(
        api: GraphicsApi.Companion,
        renderer: GraphicsRenderer,
        configuration: T
    ) = api.installOn(this, renderer, configuration)
}