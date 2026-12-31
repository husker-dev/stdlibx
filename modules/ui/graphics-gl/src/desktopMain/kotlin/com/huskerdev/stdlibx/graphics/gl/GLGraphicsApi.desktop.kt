package com.huskerdev.stdlibx.graphics.gl

import com.huskerdev.stdlibx.graphics.GraphicsApi
import com.huskerdev.stdlibx.graphics.GraphicsApiCreationException
import com.huskerdev.stdlibx.graphics.GraphicsConfiguration
import com.huskerdev.stdlibx.graphics.GraphicsDevice
import com.huskerdev.stdlibx.graphics.GraphicsRenderer
import com.huskerdev.stdlibx.graphics.GraphicsUIElement
import com.huskerdev.stdlibx.ui.desktop.DesktopWindow

actual class GLGraphicsApi(
    actual override val element: GraphicsUIElement,
    val renderer: GraphicsRenderer,
    val context: GLContext
): GraphicsApi {
    actual companion object: GraphicsApi.Companion {
        init {
            loadLibStdlibxgraphicsglSync()
        }

        actual override val name: String = "OpenGL"

        actual override val devices: List<GraphicsDevice>
            get() = getDevices().map { GLGraphicsDevice(it.handle, it.name) }

        actual override fun supportsElement(element: GraphicsUIElement): Boolean =
            element is DesktopWindow

        actual override fun installOn(
            element: GraphicsUIElement,
            renderer: GraphicsRenderer,
            configuration: GraphicsConfiguration
        ) {
            if(element.api != null)
                throw IllegalStateException("Graphics API is already set")
            if(!supportsElement(element))
                throw IllegalArgumentException("Graphics API '$name' is not supported in the current element")
            
            val context = try {
                GLContext(element, configuration)
            } catch (e: GLContextCreationException) {
                throw GraphicsApiCreationException(e)
            }

            element.api = GLGraphicsApi(element, renderer, context)
            element.requestFrame()
        }
    }

    private var initialized = false
    private var backingWidth: Int = 0
    private var backingHeight: Int = 0

    private val handles = context.handles

    actual override fun dispatchPaint() {
        context.makeCurrent()
        if(backingWidth != element.pixelsWidth || backingHeight != element.pixelsHeight) {
            backingWidth = element.pixelsWidth
            backingHeight = element.pixelsHeight
            setBackingSize(
                handles[0], handles[1], handles[2], handles[3],
                backingWidth, backingHeight
            )
        }
        if(!initialized) {
            initialized = true
            renderer.init(this)
        }
        renderer.paint(this, backingWidth, backingHeight)
        swapBuffers(handles[0], handles[1], handles[2], handles[3])
    }

    actual override fun dispatchDestroy() {
        try {
            if (initialized) {
                context.makeCurrent()
                renderer.destroy(this)
            }
        } finally {
            context.close()
        }
    }
}