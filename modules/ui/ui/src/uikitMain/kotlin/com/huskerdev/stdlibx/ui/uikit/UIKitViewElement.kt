@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlin.concurrent.atomics.ExperimentalAtomicApi::class)

package com.huskerdev.stdlibx.ui.uikit

import com.huskerdev.stdlibx.graphics.GraphicsApi
import com.huskerdev.stdlibx.graphics.GraphicsUIElement
import com.huskerdev.stdlibx.ui.*
import com.huskerdev.stdlibx.ui.input.*
import com.huskerdev.stdlibx.ui.uikit.controllers.PlatformInput
import com.huskerdev.stdlibx.ui.uikit.controllers.PointerInputController
import kotlinx.cinterop.useContents
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.math.roundToInt
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSThread
import platform.UIKit.*

/** Create and configure on the main thread. The host owns the view hierarchy. */
actual interface UIKitViewElement: GraphicsUIElement {
    val view: UIView

    companion object {
        operator fun invoke(): UIKitViewElement {
            check(NSThread.isMainThread) { "UIView must be created on the main thread" }
            return UIKitElement()
        }
    }
}

internal class UIKitElement: UIKitViewElement {

    override val view = CustomUIView()

    private val pendingFrame = AtomicBoolean(false)

    val input = PointerInputController(this)
    val platformInput = PlatformInput(this)

    private val limits = listOf(
        view.widthAnchor.constraintGreaterThanOrEqualToConstant(0.0),
        view.heightAnchor.constraintGreaterThanOrEqualToConstant(0.0),
        view.widthAnchor.constraintLessThanOrEqualToConstant(0.0),
        view.heightAnchor.constraintLessThanOrEqualToConstant(0.0)
    )

    override val onResized = ListenerList<OnResizedListener>()
    override val onMove = ListenerList<OnMovedListener>()
    override val onFocusChanged = ListenerList<OnFocusChangedListener>()
    override val onDpiChanged = ListenerList<OnDpiChangedChangedListener>()
    override val onDisplayChanged = ListenerList<OnDisplayChangedChangedListener>()
    override val onPointerMove = ListenerList<PointerListener>()
    override val onPointerEnter = ListenerList<PointerListener>()
    override val onPointerLeave = ListenerList<PointerListener>()
    override val onPointerDown = ListenerList<PointerButtonListener>()
    override val onPointerUp = ListenerList<PointerButtonListener>()
    override val onPointerClick = ListenerList<PointerClickListener>()
    override val onPointerCanceled = ListenerList<PointerListener>()
    override val onPointerScroll = ListenerList<PointerScrollListener>()
    override val onTouchpadZoomBegin = ListenerList<PointerListener>()
    override val onTouchpadZoom = ListenerList<TouchpadZoomListener>()
    override val onTouchpadZoomEnd = ListenerList<PointerListener>()
    override val onTouchpadRotationBegin = ListenerList<PointerListener>()
    override val onTouchpadRotation = ListenerList<TouchpadRotationListener>()
    override val onTouchpadRotationEnd = ListenerList<PointerListener>()
    override val onKeyDown = ListenerList<KeyListener>()
    override val onKeyUp = ListenerList<KeyListener>()
    override val onKeyTyped = ListenerList<KeyListener>()

    override val application = UIKitApplication
    override val parent : UIElement? = null

    override var api: GraphicsApi? = null

    override val dpi: Float
        get() = (view.window?.screen?.scale ?: view.contentScaleFactor).toFloat()

    override val x: Float
        get() = view.frame.useContents { origin.x.toFloat() }

    override val y: Float
        get() = view.frame.useContents { origin.y.toFloat() }

    override var width: Float
        get() = view.bounds.useContents { size.width.toFloat() }
        set(value) = setSize(value, height)

    override var height: Float
        get() = view.bounds.useContents { size.height.toFloat() }
        set(value) = setSize(width, value)

    override val pixelsX: Int
        get() = (x * dpi).roundToInt()

    override val pixelsY: Int
        get() = (y * dpi).roundToInt()

    override var pixelsWidth: Int
        get() = (width * dpi).roundToInt()
        set(value) { width = value / dpi }

    override var pixelsHeight: Int
        get() = (height * dpi).roundToInt()
        set(value) { height = value / dpi }

    override var minWidth: Float = 0f
        set(value) {
            field = value.coerceAtLeast(0f)
            updateLimits()
        }

    override var minPixelsWidth: Int
        get() = (minWidth * dpi).roundToInt()
        set(value) { minWidth = value / dpi }

    override var minHeight: Float = 0f
        set(value) {
            field = value.coerceAtLeast(0f)
            updateLimits()
        }

    override var minPixelsHeight: Int
        get() = (minHeight * dpi).roundToInt()
        set(value) { minHeight = value / dpi }

    override var maxWidth: Float = 0f
        set(value) {
            field = value.coerceAtLeast(0f)
            updateLimits()
        }

    override var maxPixelsWidth: Int
        get() = (maxWidth * dpi).roundToInt()
        set(value) { maxWidth = value / dpi }

    override var maxHeight: Float = 0f
        set(value) {
            field = value.coerceAtLeast(0f)
            updateLimits()
        }

    override var maxPixelsHeight: Int
        get() = (maxHeight * dpi).roundToInt()
        set(value) { maxHeight = value / dpi }

    override var visible: Boolean
        get() = !view.hidden
        set(value) {
            view.hidden = !value
            if (value) requestFrame() else input.cancelAll()
        }

    override var enabled: Boolean
        get() = view.userInteractionEnabled
        set(value) {
            view.userInteractionEnabled = value
            if (!value)
                input.cancelAll()
        }

    override val focused: Boolean
        get() = platformInput.focused

    override var cursor = Cursor.DEFAULT
        set(value) {
            field = value
            platformInput.updateCursor()
        }

    override val pointers
        get() = input.pointers

    private var previousFocus = false
    private var previousX = x
    private var previousY = y
    private var previousWidth = width
    private var previousHeight = height
    private var previousDpi = dpi
    private var screen: UIScreen? = null

    init {
        view.element = this
    }

    private fun updateLimits() {
        // Zero = no maximum
        val values = listOf(minWidth, minHeight, maxWidth, maxHeight)
        limits.forEachIndexed { index, constraint ->
            val value = values[index]
            constraint.active = false
            if (value > 0) {
                val limit = if (index < 2)
                    value
                else maxOf(value, values[index - 2])
                constraint.constant = limit.toDouble()
                constraint.active = true
            }
        }
        if (view.translatesAutoresizingMaskIntoConstraints)
            setSize(width, height)
    }

    override fun setSize(width: Float, height: Float) {
        fun Float.limit(min: Float, max: Float): Float =
            (if (max > 0) coerceAtMost(max) else this).coerceAtLeast(min)

        val w = width.limit(minWidth, maxWidth)
        val h = height.limit(minHeight, maxHeight)
        if (w == this.width && h == this.height)
            return
        val frame = view.frame.useContents {
            CGRectMake(origin.x, origin.y, w.toDouble(), h.toDouble())
        }
        view.setFrame(frame)
    }

    override fun setMinSize(width: Float, height: Float) {
        minWidth = width
        minHeight = height
    }

    override fun setMaxSize(width: Float, height: Float) {
        maxWidth = width
        maxHeight = height
    }

    fun focusChanged() {
        val current = focused
        if (previousFocus == current)
            return
        previousFocus = current
        onFocusChanged.invokeEach { it(current) }
    }

    fun layoutChanged() {
        val display = view.window?.screen
        if (display != screen) {
            screen = display
            if (display != null) {
                val id = UIScreen.screens.indexOf(display).toString()
                onDisplayChanged.invokeEach { it(id) }
                requestFrame()
            }
        }
        if (dpi != previousDpi) {
            previousDpi = dpi
            onDpiChanged.invokeEach { it(previousDpi) }
            requestFrame()
        }
        if (x != previousX || y != previousY) {
            previousX = x
            previousY = y
            onMove.invokeEach { it(previousX, previousY) }
        }
        if (width != previousWidth || height != previousHeight) {
            previousWidth = width
            previousHeight = height
            onResized.invokeEach { it(previousWidth, previousHeight) }
            requestFrame()
        }
    }

    override fun requestFocus() =
        platformInput.requestFocus()

    override fun requestFrame() {
        if (!pendingFrame.compareAndSet(false, newValue = true))
            return

        application.invokeLater {
            pendingFrame.store(false)
            if (view.window != null && visible && width > 0 && height > 0)
                api?.dispatchPaint()
        }
    }
}
