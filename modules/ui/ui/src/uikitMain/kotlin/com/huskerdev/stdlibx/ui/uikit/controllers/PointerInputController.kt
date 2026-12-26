@file:OptIn(ExperimentalForeignApi::class)

package com.huskerdev.stdlibx.ui.uikit.controllers

import com.huskerdev.stdlibx.ui.input.*
import com.huskerdev.stdlibx.ui.uikit.UIKitElement
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.GameController.GCMouse
import platform.UIKit.*
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.dispatch_after
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time
import kotlin.math.*
import kotlin.time.Duration.Companion.milliseconds

internal class PointerInputController(
    private val element: UIKitElement,
    private val hasMouse: () -> Boolean = { GCMouse.mice().isNotEmpty() }
) {
    private val contacts = mutableMapOf<UITouch, Contact>()
    private val active = mutableListOf<Pointer>()

    val pointers: List<Pointer>
        get() = active.toList()

    private val slop = UILongPressGestureRecognizer().allowableMovement
    private var mouse: Pointer? = null
    private var hoveringPen: Pointer? = null
    private var hovering = false
    private var pendingHoverExit: Any? = null
    private var indirectGestures = 0

    private class Contact(val pointer: Pointer, val button: Int) {
        val x = pointer.x
        val y = pointer.y
        var click = true
    }

    private fun create(type: PointerType, x: Float, y: Float): Pointer {
        val id = (0..active.size).first { id -> active.none { it.id == id } }
        return Pointer(id, 0, type, x, y)
    }

    private fun enter(pointer: Pointer, flags: Int) {
        if (pointer in active)
            return
        active += pointer
        val event = PointerEvent.Impl(pointer, flags)
        element.onPointerEnter.invokeEach { it(event) }
    }

    private fun leave(pointer: Pointer, flags: Int, canceled: Boolean = false) {
        if (!active.remove(pointer))
            return
        if (pointer === mouse)
            mouse = null
        val event = PointerEvent.Impl(pointer, flags)
        val listeners = if (canceled) element.onPointerCanceled else element.onPointerLeave
        listeners.invokeEach { it(event) }
    }

    fun mouseAt(x: Float, y: Float, flags: Int): Pointer {
        val p = mouse ?: create(PointerType.MOUSE, x, y).also { mouse = it }
        p.move(x, y)
        enter(p, flags)
        return p
    }

    fun beginGesture() {
        indirectGestures++
    }

    fun endGesture(flags: Int) {
        if (indirectGestures > 0)
            indirectGestures--
        val p = mouse ?: return
        if (!hovering && indirectGestures == 0 && p.pressedButtons.isEmpty())
            leave(p, flags)
    }

    private fun hasAssistiveDrag() = contacts.any { [touch, contact] ->
        contact.pointer === mouse && touch.type == UITouchTypeDirect
    }

    fun hover(x: Float, y: Float, flags: Int, inside: Boolean, canceled: Boolean = false) {
        pendingHoverExit = null
        hovering = inside

        // During an AssistiveTouch drag, touchesMoved already supplies the mouse position.
        if (hasAssistiveDrag())
            return

        if (inside) {
            val p = mouseAt(x, y, flags)
            val event = PointerEvent.Impl(p, flags)
            element.onPointerMove.invokeEach { it(event) }
            return
        }

        val p = mouse ?: return
        if (!canceled)
            p.move(x, y)
        if (indirectGestures != 0 || p.pressedButtons.isNotEmpty())
            return

        if (!canceled) {
            leave(p, flags)
            return
        }

        // AssistiveTouch can cancel hover shortly before sending the emulated press.
        val token = Any()
        pendingHoverExit = token
        val deadline = dispatch_time(DISPATCH_TIME_NOW, 100.milliseconds.inWholeNanoseconds)
        dispatch_after(deadline, dispatch_get_main_queue()) {
            if (pendingHoverExit === token) {
                pendingHoverExit = null
                if (mouse === p && indirectGestures == 0 && p.pressedButtons.isEmpty())
                    leave(p, flags)
            }
        }
    }

    fun pencilHover(
        x: Float, y: Float, flags: Int, inside: Boolean, distance: Float,
        altitude: Double, azimuth: Double, twist: Float
    ) {
        val pen = hoveringPen ?: if (inside) create(PointerType.PEN, x, y) else return
        pen.move(x, y)
        if (!inside) {
            hoveringPen = null
            leave(pen, flags)
            return
        }

        hoveringPen = pen
        pen.distance = distance
        pen.orientation(altitude, azimuth)
        pen.twist = twist
        enter(pen, flags)

        val event = PointerEvent.Impl(pen, flags)
        element.onPointerMove.invokeEach { it(event) }
    }

    private fun Pointer.sample(touch: UITouch, released: Boolean) {
        touch.preciseLocationInView(element.view)
            .useContents { move(x.toFloat(), y.toFloat()) }

        pressure = when {
            released -> 0f
            touch.maximumPossibleForce > 0 && touch.force > 0 ->
                (touch.force / touch.maximumPossibleForce).toFloat().coerceIn(0f, 1f)
            else -> 0.5f
        }

        if (type == PointerType.MOUSE)
            return
        val diameter = (touch.majorRadius * 2).toFloat()
        width = if (diameter > 0) diameter else 1f
        height = width

        if (type != PointerType.PEN)
            return
        distance = 0f
        twist = element.platformInput.twist(touch)
        orientation(touch.altitudeAngle, touch.azimuthAngleInView(element.view))
    }

    private fun Pointer.orientation(altitude: Double, azimuth: Double) {
        altitudeAngle = altitude.toFloat()
        azimuthAngle = ((azimuth + 2 * PI) % (2 * PI)).toFloat()
        tiltX = (atan2(cos(altitude) * cos(azimuth), sin(altitude)) * 180 / PI).toFloat()
        tiltY = (atan2(cos(altitude) * sin(azimuth), sin(altitude)) * 180 / PI).toFloat()
    }

    // Observed on iPhone: AssistiveTouch reports a direct touch with a nonzero
    // radius and zero tolerance. UIKit does not guarantee this distinction.
    private fun isAssistiveClick(touch: UITouch): Boolean {
        if (touch.majorRadius <= 0.0 || touch.majorRadiusTolerance != 0.0)
            return false

        // UIKit can deliver hover before GameController discovers the mouse.
        // Query GameController only for a press with no preceding hover.
        return mouse?.pressedButtons?.isEmpty() ?: hasMouse()
    }

    fun begin(touches: Set<*>, event: UIEvent?) {
        val flags = modifiers(event?.modifierFlags ?: 0L)

        for (touch in touches.filterIsInstance<UITouch>()) {
            val type = when (touch.type) {
                UITouchTypeIndirectPointer -> PointerType.MOUSE
                UITouchTypePencil -> PointerType.PEN
                UITouchTypeDirect -> if (isAssistiveClick(touch)) PointerType.MOUSE else PointerType.TOUCH
                else -> PointerType.TOUCH
            }
            val pointer = when (type) {
                PointerType.MOUSE -> mouse ?: create(type, 0f, 0f).also { mouse = it }

                PointerType.PEN -> hoveringPen
                    ?.also { hoveringPen = null }
                    ?: create(type, 0f, 0f)

                else -> create(type, 0f, 0f)
            }
            pointer.sample(touch, false)

            val button = if (type == PointerType.MOUSE) {
                pendingHoverExit = null
                val mask = element.platformInput.buttons(event)
                (0 until Int.SIZE_BITS).firstOrNull {
                    mask and (1 shl it) != 0 && it !in pointer.pressedButtons
                } ?: BUTTON_PRIMARY
            } else BUTTON_PRIMARY

            contacts[touch] = Contact(pointer, button)
            enter(pointer, flags)
            if (pointer !in active)
                continue

            pointer.buttonDown(button)
            val down = PointerButtonEvent.Impl(pointer, button, flags)
            element.onPointerDown.invokeEach { it(down) }
        }
    }

    private fun Contact.update(touch: UITouch, released: Boolean) {
        pointer.sample(touch, released)
        if (hypot(pointer.x - x, pointer.y - y) > slop)
            click = false
    }

    fun move(touches: Set<*>, event: UIEvent?) {
        val flags = modifiers(event?.modifierFlags ?: 0L)
        for (touch in touches.filterIsInstance<UITouch>()) {
            val contact = contacts[touch] ?: continue
            contact.update(touch, false)

            val move = PointerEvent.Impl(contact.pointer, flags)
            element.onPointerMove.invokeEach { it(move) }
        }
    }

    fun end(touches: Set<*>, event: UIEvent?, canceled: Boolean) {
        val flags = modifiers(event?.modifierFlags ?: 0L)

        for (touch in touches.filterIsInstance<UITouch>()) {
            val contact = contacts.remove(touch) ?: continue
            val p = contact.pointer
            val button = contact.button

            contact.update(touch, true)
            p.buttonUp(button)
            if (p.pressedButtons.isNotEmpty())
                p.pressure = 0.5f

            if (canceled) {
                contacts.entries.removeAll { it.value.pointer === p }
                p.pressedButtons.forEach(p::buttonUp)
                p.pressure = 0f
                leave(p, flags, canceled = true)
                continue
            }

            val inside = p.x >= 0 && p.y >= 0 && p.x < element.width && p.y < element.height
            if (p === mouse && touch.type == UITouchTypeDirect)
                hovering = inside

            val remove = p !== mouse || (!hovering && indirectGestures == 0 && p.pressedButtons.isEmpty())
            if (remove) {
                active.remove(p)
                if (p === mouse)
                    mouse = null
            }

            val up = PointerButtonEvent.Impl(p, button, flags)
            element.onPointerUp.invokeEach { it(up) }

            if (contact.click && inside) {
                val click = PointerClickEvent.Impl(
                    pointer = p,
                    button = button,
                    clicks = touch.tapCount.toInt().coerceAtLeast(1),
                    modifiers = flags)
                element.onPointerClick.invokeEach { it(click) }
            }
            if (remove) {
                val exit = PointerEvent.Impl(p, flags)
                element.onPointerLeave.invokeEach { it(exit) }
            }
        }
    }

    fun cancelAll() {
        pendingHoverExit = null
        contacts.clear()
        hoveringPen = null
        hovering = false
        indirectGestures = 0

        for (pointer in pointers) {
            val pressed = pointer.pressedButtons
            pressed.forEach(pointer::buttonUp)
            pointer.pressure = 0f
            leave(pointer, 0, canceled = pressed.isNotEmpty())
        }
    }
}
