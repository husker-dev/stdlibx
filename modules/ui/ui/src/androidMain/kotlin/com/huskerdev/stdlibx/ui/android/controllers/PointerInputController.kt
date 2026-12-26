package com.huskerdev.stdlibx.ui.android.controllers

import android.annotation.SuppressLint
import android.os.Build
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.huskerdev.stdlibx.ui.android.AndroidViewElement
import com.huskerdev.stdlibx.ui.input.BUTTON_PRIMARY
import com.huskerdev.stdlibx.ui.input.Pointer
import com.huskerdev.stdlibx.ui.input.PointerButtonEvent
import com.huskerdev.stdlibx.ui.input.PointerClickEvent
import com.huskerdev.stdlibx.ui.input.PointerEvent
import com.huskerdev.stdlibx.ui.input.PointerScrollEvent
import com.huskerdev.stdlibx.ui.input.PointerType
import com.huskerdev.stdlibx.ui.input.PointerZoomEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlin.collections.plus
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin


internal class PointerInputController(
    val element: AndroidViewElement,
    val pointersList: MutableStateFlow<List<Pointer>>
) {
    private class Press(
        val pointer: Pointer,
        val button: Int,
        val x: Float,
        val y: Float,
        val time: Long,
        val count: Int
    ) {
        fun contains(x: Float, y: Float, radius: Int): Boolean {
            val dx = x - this.x
            val dy = y - this.y
            return dx * dx + dy * dy <= radius.toFloat() * radius
        }
    }

    private val view = element.view
    private val configuration = ViewConfiguration.get(view.context)

    private var press: Press? = null
    private var lastClick: Press? = null
    private var lastReleaseTime = 0L

    private var touchpadZoomPointer: Pointer? = null
    private var magnification = 1f

    init {
        // default input
        @SuppressLint("ClickableViewAccessibility")
        view.setOnTouchListener { _, event -> handlePointerEvent(event) }

        // attach/detach + generic input
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.HONEYCOMB_MR1) {
            view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {}
                override fun onViewDetachedFromWindow(v: View) {
                    resetClicks()
                    endZoom(0)
                    element.pointers.forEach { removePointer(it, 0, canceled = true) }
                }
            })
            view.setOnGenericMotionListener { _, event ->
                val pointer = event.source and InputDevice.SOURCE_CLASS_POINTER != 0
                (pointer || isTouchpadScroll(event)) && handlePointerEvent(event)
            }
        }

        // hover events
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.ICE_CREAM_SANDWICH)
            view.setOnHoverListener { _, event -> handlePointerEvent(event) }
    }

    private fun handlePointerEvent(event: MotionEvent): Boolean {
        val modifiers = inputModifiers(event.metaState)

        // Consume the entire gesture so its synthetic contacts never generate clicks.
        if (isTouchpadScroll(event)) {
            resetClicks()
            if (event.actionMasked == MotionEvent.ACTION_MOVE || event.actionMasked == MotionEvent.ACTION_SCROLL)
                scrollTouchpad(event, modifiers)
            return true
        }

        // Touchpad pinch gesture
        if (Build.VERSION.SDK_INT >= 34 && event.classification == MotionEvent.CLASSIFICATION_PINCH) {
            resetClicks()

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    endZoom(modifiers)
                    val pointer = pointerAt(event, 0, modifiers, PointerType.MOUSE)
                    touchpadZoomPointer = pointer
                    magnification = 1f

                    val begin = PointerEvent.Impl(pointer, modifiers)
                    element.onTouchpadZoomBegin.invokeEach { it(begin) }
                }
                MotionEvent.ACTION_MOVE if(touchpadZoomPointer != null) -> {
                    for (i in 0 until event.historySize)
                        magnification *= event.getHistoricalAxisValue(MotionEvent.AXIS_GESTURE_PINCH_SCALE_FACTOR, 0, i)
                    magnification *= event.getAxisValue(MotionEvent.AXIS_GESTURE_PINCH_SCALE_FACTOR)

                    val zoom = PointerZoomEvent.Impl(touchpadZoomPointer!!, magnification, modifiers)
                    element.onTouchpadZoom.invokeEach { it(zoom) }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    endZoom(modifiers)
            }
            return true
        }

        // actionMasked and actionIndex are unavailable on API 5–7.
        val kind = event.action and MotionEvent.ACTION_MASK
        val index = (event.action and MotionEvent.ACTION_POINTER_INDEX_MASK) shr MotionEvent.ACTION_POINTER_INDEX_SHIFT
        val buttons = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.ICE_CREAM_SANDWICH)
            event.buttonState else 0

        when (kind) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (kind == MotionEvent.ACTION_POINTER_DOWN)
                    resetClicks()

                // Android may start a new stream without delivering the previous UP.
                if (kind == MotionEvent.ACTION_DOWN && pointerType(event, index) == PointerType.TOUCH) {
                    element.pointers
                        .filter { it.type == PointerType.TOUCH }
                        .forEach { removePointer(it, modifiers, canceled = true) }
                }
                val pointer = pointerAt(event, index, modifiers)
                syncButtons(event, pointer, convertButtonState(pointer.type, buttons), modifiers)
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val pointer = element.pointers
                    .firstOrNull { it.id == event.getPointerId(index) }
                    ?: return true
                val dpi = element.dpi

                pointer.move(
                    x = event.getX(index) / dpi,
                    y = event.getY(index) / dpi
                )
                updatePointerProperties(pointer, event, index)

                if (syncButtons(event, pointer, 0, modifiers))
                    view.performClick()
            }

            MotionEvent.ACTION_CANCEL -> {
                resetClicks()
                val type = pointerType(event, 0)

                element.pointers.forEach { pointer ->
                    if(pointer.type == type) {
                        for(i in 0 until event.pointerCount) {
                            if (event.getPointerId(i) == pointer.id)
                                removePointer(pointer, modifiers, canceled = true)
                        }
                    }
                }
            }

            MotionEvent.ACTION_HOVER_ENTER -> {
                syncButtons(event, pointerAt(event, index, modifiers), buttons, modifiers)
            }

            MotionEvent.ACTION_HOVER_EXIT -> {
                val pointer = element.pointers
                    .firstOrNull { it.id == event.getPointerId(index) && it.type == pointerType(event, index) }
                    ?: return true
                val dpi = element.dpi

                pointer.move(event.getX(index) / dpi, event.getY(index) / dpi)
                updatePointerProperties(pointer, event, index)

                if (pointer.pressedButtons.isEmpty())
                    removePointer(pointer, modifiers)
            }

            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_HOVER_MOVE -> {
                if(press != null) {
                    val press = press!!
                    val slop = configuration.scaledTouchSlop
                    if (press.contains(event.x, event.y, slop)) {
                        for (i in 0 until event.historySize) {
                            if (!press.contains(
                                    x = event.getHistoricalX(i),
                                    y = event.getHistoricalY(i),
                                    radius = slop
                            )) {
                                resetClicks()
                                break
                            }
                        }
                    } else resetClicks()
                }

                // iterate pointers
                for (i in 0 until event.pointerCount) {
                    val pointer = pointerAt(event, i, modifiers)

                    if (kind == MotionEvent.ACTION_MOVE && pointer.type != PointerType.MOUSE)
                        syncButtons(event, pointer, convertButtonState(pointer.type, buttons), modifiers)
                    else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.ICE_CREAM_SANDWICH)
                        syncButtons(event, pointer, buttons, modifiers)

                    val move = PointerEvent.Impl(pointer, modifiers)
                    element.onPointerMove.invokeEach { it(move) }
                }
            }

            MotionEvent.ACTION_BUTTON_PRESS, MotionEvent.ACTION_BUTTON_RELEASE -> {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M)
                    return false
                if (changeButton(event, index, modifiers))
                    view.performClick()
            }

            MotionEvent.ACTION_SCROLL -> {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.HONEYCOMB_MR1)
                    return false
                resetClicks()
                val scroll = PointerScrollEvent.Impl(
                    pointer = pointerAt(event, index, modifiers),
                    deltaX = event.getAxisValue(MotionEvent.AXIS_HSCROLL),
                    deltaY = event.getAxisValue(MotionEvent.AXIS_VSCROLL),
                    modifiers = modifiers
                )
                element.onPointerScroll.invokeEach { it(scroll) }
            }
            else -> return false
        }
        return true
    }

    private fun isTouchpadScroll(event: MotionEvent): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            event.classification == MotionEvent.CLASSIFICATION_TWO_FINGER_SWIPE

    @SuppressLint("NewApi")
    private fun scrollTouchpad(event: MotionEvent, modifiers: Int) {
        var dx = 0f
        var dy = 0f
        for (i in 0 until event.historySize) {
            dx += event.getHistoricalAxisValue(MotionEvent.AXIS_GESTURE_SCROLL_X_DISTANCE, 0, i)
            dy += event.getHistoricalAxisValue(MotionEvent.AXIS_GESTURE_SCROLL_Y_DISTANCE, 0, i)
        }
        dx += event.getAxisValue(MotionEvent.AXIS_GESTURE_SCROLL_X_DISTANCE)
        dy += event.getAxisValue(MotionEvent.AXIS_GESTURE_SCROLL_Y_DISTANCE)
        if (dx == 0f && dy == 0f)
            return

        val dpi = element.dpi
        val scroll = PointerScrollEvent.Impl(
            pointer = pointerAt(event, 0, modifiers, PointerType.MOUSE),
            deltaX = dx / dpi,
            deltaY = dy / dpi,
            modifiers = modifiers
        )
        element.onPointerScroll.invokeEach { it(scroll) }
    }

    @SuppressLint("SwitchIntDef")
    private fun pointerType(event: MotionEvent, index: Int): PointerType {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.ICE_CREAM_SANDWICH) {
            return when (event.getToolType(index)) {
                MotionEvent.TOOL_TYPE_MOUSE -> PointerType.MOUSE
                MotionEvent.TOOL_TYPE_STYLUS -> PointerType.PEN
                MotionEvent.TOOL_TYPE_ERASER -> PointerType.ERASER
                else -> PointerType.TOUCH
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.GINGERBREAD &&
            event.source and InputDevice.SOURCE_MOUSE == InputDevice.SOURCE_MOUSE
        ) return PointerType.MOUSE
        return PointerType.TOUCH
    }

    private fun pointerAt(
        event: MotionEvent,
        index: Int,
        modifiers: Int,
        type: PointerType = pointerType(event, index)
    ): Pointer {
        val id = event.getPointerId(index)
        val dpi = element.dpi
        val x = event.getX(index) / dpi
        val y = event.getY(index) / dpi

        element.pointers.forEach {
            if(it.id == id) {
                // Update position or remove if different device
                if (it.type == type) {
                    it.move(x, y)
                    updatePointerProperties(it, event, index)
                    return it
                } else removePointer(it, modifiers, canceled = it.pressedButtons.isNotEmpty())
            }
        }
        val pointer = Pointer(id, event.deviceId, type, x, y)
        updatePointerProperties(pointer, event, index)
        pointersList.update { it + pointer }

        val event = PointerEvent.Impl(pointer, modifiers)
        element.onPointerEnter.invokeEach { it(event) }
        return pointer
    }

    private fun updatePointerProperties(
        pointer: Pointer,
        event: MotionEvent,
        index: Int
    ) {
        pointer.pressure = event.getPressure(index)

        if (pointer.type == PointerType.MOUSE)
            return

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.GINGERBREAD)
            return

        val orientation = event.getOrientation(index)
        val sinOrientation = sin(orientation)
        val cosOrientation = cos(orientation)

        // Contact area
        val dpi = element.dpi
        val major = event.getTouchMajor(index) / dpi
        val minor = event.getTouchMinor(index) / dpi

        val width = hypot(
            major * sinOrientation,
            minor * cosOrientation
        )

        val height = hypot(
            major * cosOrientation,
            minor * sinOrientation
        )

        pointer.width = if (width > 0f) width else 1f
        pointer.height = if (height > 0f) height else 1f

        if (pointer.type != PointerType.PEN &&
            pointer.type != PointerType.ERASER)
            return

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.ICE_CREAM_SANDWICH)
            return

        // Stylus distance
        pointer.distance = event.getAxisValue(
            MotionEvent.AXIS_DISTANCE, index
        )

        // Stylus orientation
        val tilt = event.getAxisValue(MotionEvent.AXIS_TILT, index)
        val halfPi = (PI / 2).toFloat()
        val twoPi = (PI * 2).toFloat()

        pointer.altitudeAngle = halfPi - tilt
        pointer.azimuthAngle = if (tilt == 0f) 0f else (orientation - halfPi + twoPi) % twoPi

        // Project the stylus direction onto the X-Z and Y-Z planes.
        val sinTilt = sin(tilt)
        val cosTilt = cos(tilt).coerceAtLeast(0f)
        val radToDeg = (180 / PI).toFloat()

        pointer.tiltX = atan2(
            sinTilt * sinOrientation,
            cosTilt
        ) * radToDeg

        pointer.tiltY = atan2(
            -sinTilt * cosOrientation,
            cosTilt
        ) * radToDeg
    }

    private fun removePointer(
        pointer: Pointer,
        modifiers: Int,
        canceled: Boolean = false
    ) {
        pointersList.update { it - pointer }
        notifyPointerRemoved(pointer, modifiers, canceled)
    }

    private fun notifyPointerRemoved(pointer: Pointer, modifiers: Int, canceled: Boolean) {
        if (press?.pointer === pointer)
            resetClicks()
        if (pointer === touchpadZoomPointer)
            endZoom(modifiers)

        val event = PointerEvent.Impl(pointer, modifiers)
        val listeners = if (canceled) element.onPointerCanceled else element.onPointerLeave
        listeners.invokeEach { it(event) }
    }

    private fun resetClicks() {
        press = null
        lastClick = null
    }

    @SuppressLint("InlinedApi")
    private fun convertButtonState(pointerType: PointerType, buttons: Int): Int =
        if (pointerType == PointerType.MOUSE && buttons != 0) buttons
        else buttons or MotionEvent.BUTTON_PRIMARY

    private fun changeButton(event: MotionEvent, index: Int, modifiers: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M)
            return false

        val pressing = event.actionMasked == MotionEvent.ACTION_BUTTON_PRESS
        if (!pressing && element.pointers.none { it.id == event.getPointerId(index) })
            return false

        val pointer = pointerAt(event, index, modifiers)
        var state = if (pressing) event.buttonState or event.actionButton
                    else event.buttonState and event.actionButton.inv()

        // A pen tip or finger stays down when a side button changes.
        if (pointer.type != PointerType.MOUSE && BUTTON_PRIMARY in pointer.pressedButtons)
            state = state or MotionEvent.BUTTON_PRIMARY

        return syncButtons(event, pointer, state, modifiers)
    }

    /**
     * @return true if was clicked with the primary button
     */
    @SuppressLint("InlinedApi")
    private fun syncButtons(event: MotionEvent, pointer: Pointer, state: Int, modifiers: Int): Boolean {
        var changed = state
        for (button in pointer.pressedButtons) {
            changed = changed xor (1 shl button)
        }

        val kind = event.action and MotionEvent.ACTION_MASK
        val pressing = kind == MotionEvent.ACTION_DOWN || kind == MotionEvent.ACTION_BUTTON_PRESS
        val releasing = kind == MotionEvent.ACTION_UP || kind == MotionEvent.ACTION_BUTTON_RELEASE

        // A mouse can still hover over the view after its last button is released.
        val leavesView = state == 0 && (changed != 0 || kind == MotionEvent.ACTION_UP) &&
            (pointer.type != PointerType.MOUSE ||
                    pointer.x < 0 || pointer.y < 0 || pointer.x >= element.width || pointer.y >= element.height)

        // Publish the new active set before Up, but keep the press until Click is resolved.
        if (leavesView)
            pointersList.update { it - pointer }

        var primaryClick = false
        while (changed != 0) {
            val button = changed.countTrailingZeroBits()
            changed = changed and (changed - 1)

            val buttonEvent = PointerButtonEvent.Impl(pointer, button, modifiers)

            if (state and (1 shl button) != 0) {
                if (pressing && event.pointerCount == 1 && state.countOneBits() == 1)
                    beginClick(event, pointer, button)
                else resetClicks()

                pointer.buttonDown(button)
                element.onPointerDown.invokeEach { it(buttonEvent) }
            } else {
                pointer.buttonUp(button)
                element.onPointerUp.invokeEach { it(buttonEvent) }
                
                if (releasing && finishClick(event, pointer, button, modifiers))
                    primaryClick = true
                if (!releasing && press?.pointer === pointer)
                    resetClicks()
            }
        }
        if (leavesView)
            notifyPointerRemoved(pointer, modifiers, canceled = false)
        return primaryClick
    }

    private fun beginClick(event: MotionEvent, pointer: Pointer, button: Int) {
        val previous = lastClick
        val repeated = previous != null &&
                previous.button == button &&
                previous.pointer.type == pointer.type &&
                previous.pointer.id == pointer.id &&
                event.eventTime - lastReleaseTime in 0L..ViewConfiguration.getDoubleTapTimeout().toLong() &&
                previous.contains(event.x, event.y, configuration.scaledDoubleTapSlop)

        val count = if (repeated) previous.count + 1 else 1
        press = Press(pointer, button, event.x, event.y, event.eventTime, count)
        lastClick = null
    }

    private fun finishClick(event: MotionEvent, pointer: Pointer, button: Int, modifiers: Int): Boolean {
        val current = press ?: return false
        if (current.pointer !== pointer || current.button != button)
            return false
        press = null

        val x = event.x
        val y = event.y
        if (event.eventTime - current.time >= ViewConfiguration.getLongPressTimeout() ||
            !current.contains(x, y, configuration.scaledTouchSlop) ||
            x < 0 || y < 0 || x >= view.width || y >= view.height
        ) return false

        lastClick = current
        lastReleaseTime = event.eventTime

        val event = PointerClickEvent.Impl(pointer, button, current.count, modifiers)
        element.onPointerClick.invokeEach { it(event) }
        return button == BUTTON_PRIMARY
    }

    private fun endZoom(modifiers: Int) {
        val pointer = touchpadZoomPointer ?: return
        touchpadZoomPointer = null

        val event = PointerEvent.Impl(pointer, modifiers)
        element.onTouchpadZoomEnd.invokeEach { it(event) }
    }
}