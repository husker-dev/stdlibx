package com.huskerdev.stdlibx.graphics.gl

import com.huskerdev.stdlibx.graphics.GraphicsApi
import com.huskerdev.stdlibx.graphics.GraphicsConfiguration
import com.huskerdev.stdlibx.graphics.GraphicsDevice
import com.huskerdev.stdlibx.graphics.GraphicsRenderer
import com.huskerdev.stdlibx.graphics.GraphicsUIElement

expect class GLGraphicsApi: GraphicsApi {
    companion object: GraphicsApi.Companion {
        override val name: String
        override val devices: List<GraphicsDevice>

        override fun supportsElement(element: GraphicsUIElement): Boolean
        override fun installOn(
            element: GraphicsUIElement,
            renderer: GraphicsRenderer,
            configuration: GraphicsConfiguration
        )
    }

    override val element: GraphicsUIElement

    override fun dispatchPaint()
    override fun dispatchDestroy()
}