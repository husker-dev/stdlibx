@file:OptIn(
    kotlinx.cinterop.BetaInteropApi::class,
    kotlin.concurrent.atomics.ExperimentalAtomicApi::class,
    kotlin.experimental.ExperimentalNativeApi::class
)


package com.huskerdev.stdlibx.graphics.gl

import com.huskerdev.stdlibx.graphics.*
import com.huskerdev.stdlibx.ui.uikit.UIKitViewElement
import kotlinx.cinterop.autoreleasepool
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.native.ref.WeakReference
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSThread
import platform.UIKit.*
import platform.darwin.*
import platform.gles3.glFinish

actual class GLGraphicsApi private constructor(
    actual override val element: GraphicsUIElement,
    val renderer: GraphicsRenderer,
    private val gl: AppleGLContext
) : GraphicsApi {
    actual companion object : GraphicsApi.Companion {
        actual override val name = "OpenGL"

        actual override val devices: List<GraphicsDevice> by lazy {
            createContext(null, GLGraphicsConfiguration()).use {
                listOf(GLGraphicsDevice(0L, it.rendererName()))
            }
        }

        actual override fun supportsElement(element: GraphicsUIElement) =
            element is UIKitViewElement

        actual override fun installOn(
            element: GraphicsUIElement,
            renderer: GraphicsRenderer,
            configuration: GraphicsConfiguration
        ) {
            check(NSThread.isMainThread) { "Install graphics on the main thread" }
            check(element.api == null) { "Graphics API is already set" }
            require(element is UIKitViewElement) { "OpenGL ES requires a UIKitViewElement" }

            val gl = try {
                createContext(element, GLGraphicsConfiguration(configuration))
            } catch (e: GLContextCreationException) {
                throw GraphicsApiCreationException(e)
            }
            element.api = GLGraphicsApi(element, renderer, gl)
            element.requestFrame()
        }
    }

    val context: GLContext get() = gl

    private val drawable = checkNotNull(gl.drawable)
    private val queue = dispatch_queue_create("stdlibx.eagl", null)
    private val pending = AtomicBoolean(false)
    private var initialized = false
    private var paused = UIApplication.sharedApplication.applicationState != UIApplicationState.UIApplicationStateActive
    private var destroyed = false
    private val notifications = NSNotificationCenter.defaultCenter

    private val resign = observe(UIApplicationWillResignActiveNotification) {
        paused = true
        dispatch_sync(queue) { gl.withCurrent { glFinish() } }
    }
    private val resume = observe(UIApplicationDidBecomeActiveNotification) {
        paused = false
        element.requestFrame()
    }

    private fun observe(name: String?, action: GLGraphicsApi.() -> Unit): NSObjectProtocol {
        val owner = WeakReference(this)
        return notifications.addObserverForName(name, null, NSOperationQueue.mainQueue) {
            owner.get()?.action()
        }
    }

    actual override fun dispatchPaint() {
        check(NSThread.isMainThread) { "Use requestFrame() outside the main thread" }
        if (paused || destroyed || element.api !== this)
            return

        // Layer geometry belongs to UIKit. Drain pending GL work before changing it.
        if (drawable.needsResize()) {
            dispatch_sync(queue) { gl.withCurrent { drawable.discard() } }
            drawable.updateSize()
        }
        if (!pending.compareAndSet(expectedValue = false, newValue = true))
            return

        dispatch_async(queue) {
            pending.store(false)
            autoreleasepool {
                gl.withCurrent { context ->
                    val target = drawable.bind(context) ?: return@withCurrent
                    if (!initialized) {
                        renderer.init(this)
                        initialized = true
                        target.bind()
                    }
                    renderer.paint(this, target.width, target.height)
                    if (!target.present(context))
                        drawable.discard()
                }
            }
        }
    }

    actual override fun dispatchDestroy() {
        check(NSThread.isMainThread) { "Destroy graphics on the main thread" }
        if (destroyed)
            return
        destroyed = true

        notifications.removeObserver(resign)
        notifications.removeObserver(resume)
        if (element.api === this)
            element.api = null

        // iOS forbids issuing GL commands while the application is in the background.
        if (UIApplication.sharedApplication.applicationState == UIApplicationState.UIApplicationStateBackground) {
            drawable.detach()

            var token: NSObjectProtocol? = null
            token = notifications.addObserverForName(
                UIApplicationWillEnterForegroundNotification,
                null,
                NSOperationQueue.mainQueue
            ) {
                token?.let { notifications.removeObserver(it) }
                token = null
                release()
            }
        } else release()
    }

    private fun release() {
        try {
            dispatch_sync(queue) {
                if (initialized) gl.withCurrent {
                    renderer.destroy(this)
                }
            }
        } finally {
            gl.close()
        }
    }
}
