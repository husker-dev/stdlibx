package com.huskerdev.stdlibx.graphics

interface GraphicsApi {
    interface Companion {
        val name: String
        val devices: List<GraphicsDevice>

        fun supportsElement(element: GraphicsUIElement): Boolean

        fun installOn(
            element: GraphicsUIElement,
            renderer: GraphicsRenderer,
            configuration: GraphicsConfiguration = GraphicsConfiguration()
        )
    }

    val element: GraphicsUIElement

    fun dispatchPaint()
    fun dispatchDestroy()
}

fun GraphicsUIElement.firstSupportedGraphicsApi(vararg api: GraphicsApi.Companion): GraphicsApi.Companion? =
    api.firstOrNull { it.supportsElement(this) }

class GraphicsApiCreationException: Exception {
    constructor(message: String?): super(message)
    constructor(e: Throwable): super(e)
}