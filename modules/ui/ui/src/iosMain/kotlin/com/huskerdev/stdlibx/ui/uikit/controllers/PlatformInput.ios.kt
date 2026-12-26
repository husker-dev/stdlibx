@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package com.huskerdev.stdlibx.ui.uikit.controllers

import com.huskerdev.stdlibx.ui.input.*
import com.huskerdev.stdlibx.ui.uikit.CustomUIView
import com.huskerdev.stdlibx.ui.uikit.UIKitElement
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGPointMake
import platform.Foundation.NSSelectorFromString
import platform.Foundation.NSNumber
import platform.UIKit.*
import platform.darwin.NSObject
import kotlin.math.PI

internal actual class PlatformInput actual constructor(private val element: UIKitElement) {
    private val gestures = IndirectInput(element)

    actual val focused: Boolean
        get() = element.view.isFirstResponder()

    actual fun requestFocus() {
        element.view.becomeFirstResponder()
    }

    actual fun updateCursor() =
        gestures.cursor.invalidate()

    actual fun buttons(event: UIEvent?) =
        event?.buttonMask?.toInt() ?: 0

    actual fun twist(touch: UITouch): Float {
        if (!touch.respondsToSelector(NSSelectorFromString("rollAngle")))
            return 0f
        return ((touch.rollAngle * 180 / PI + 360) % 360).toFloat()
    }
}

// Transform and scroll events require UIApplicationSupportsIndirectInputEvents in the host app.
private class IndirectInput(private val element: UIKitElement):
    NSObject(),
    UIPointerInteractionDelegateProtocol,
    UIGestureRecognizerDelegateProtocol
{
    val cursor = UIPointerInteraction(this)

    private val view: CustomUIView
        get() = element.view

    private val input: PointerInputController
        get() = element.input

    private val action = NSSelectorFromString("gesture:")
    private val pencil = UIHoverGestureRecognizer(this, action)

    init {
        view.multipleTouchEnabled = true
        view.addInteraction(cursor)

        val mouse = UIHoverGestureRecognizer(this, action)
        mouse.allowedTouchTypes = listOf(NSNumber(long = UITouchTypeIndirectPointer))

        val scroll = UIPanGestureRecognizer(this, action)
        scroll.allowedScrollTypesMask = UIScrollTypeMaskAll

        pencil.allowedTouchTypes = listOf(NSNumber(long = UITouchTypePencil))

        val gestures = listOf(
            scroll, mouse, pencil,
            UIPinchGestureRecognizer(this, action),
            UIRotationGestureRecognizer(this, action)
        )
        for (gesture in gestures) {
            gesture.delegate = this
            gesture.cancelsTouchesInView = false
            gesture.delaysTouchesEnded = false
            view.addGestureRecognizer(gesture)
        }
    }

    override fun gestureRecognizer(gestureRecognizer: UIGestureRecognizer, shouldReceiveEvent: UIEvent): Boolean =
        when (gestureRecognizer) {
            is UIPanGestureRecognizer -> shouldReceiveEvent.type == UIEventTypeScroll
            is UIHoverGestureRecognizer -> shouldReceiveEvent.type == UIEventTypeHover
            else -> shouldReceiveEvent.type == UIEventTypeTransform
        }

    override fun gestureRecognizer(
        gestureRecognizer: UIGestureRecognizer,
        shouldRecognizeSimultaneouslyWithGestureRecognizer: UIGestureRecognizer
    ) = shouldRecognizeSimultaneouslyWithGestureRecognizer.delegate === this

    override fun pointerInteraction(interaction: UIPointerInteraction, styleForRegion: UIPointerRegion): UIPointerStyle? {
        val style = element.cursor
        if (style == Cursor.NULL)
            return UIPointerStyle.hiddenPointerStyle()

        val axis = when (style) {
            Cursor.TEXT -> UIAxisVertical
            Cursor.VERTICAL_TEXT -> UIAxisHorizontal
            else -> return null
        }
        val shape = UIPointerShape.beamWithPreferredLength(UIFont.systemFontSize, axis)
        return UIPointerStyle.styleWithShape(shape, constrainedAxes = 0uL)
    }

    @ObjCAction
    @Suppress("unused")
    fun gesture(sender: UIGestureRecognizer) {
        if (!element.enabled || !element.visible)
            return
        val state = sender.state
        val begin = state == UIGestureRecognizerStateBegan
        val end = state == UIGestureRecognizerStateEnded || state == UIGestureRecognizerStateCancelled
        val pos = sender.locationInView(view)
        val x = pos.useContents { x.toFloat() }
        val y = pos.useContents { y.toFloat() }
        val flags = modifiers(sender.modifierFlags)

        if (sender === pencil) {
            val angles = pencil.respondsToSelector(NSSelectorFromString("altitudeAngle"))
            val distance = if (pencil.respondsToSelector(NSSelectorFromString("zOffset")))
                pencil.zOffset else 0.0
            val roll = if (pencil.respondsToSelector(NSSelectorFromString("rollAngle")))
                pencil.rollAngle else 0.0

            input.pencilHover(
                x, y, flags, !end, distance.toFloat(),
                altitude = if (angles) pencil.altitudeAngle else PI / 2,
                azimuth = if (angles) pencil.azimuthAngleInView(view) else 0.0,
                twist = ((roll * 180 / PI + 360) % 360).toFloat()
            )
            return
        }
        if (sender is UIHoverGestureRecognizer) {
            input.hover(x, y, flags, !end, canceled = state == UIGestureRecognizerStateCancelled)
            return
        }

        if (begin)
            input.beginGesture()
        val pointer = input.mouseAt(x, y, flags)
        when (sender) {
            is UIPanGestureRecognizer -> {
                sender.translationInView(view).useContents {
                    if (this.x != 0.0 || this.y != 0.0) {
                        val event = PointerScrollEvent.Impl(
                            pointer = pointer,
                            deltaX = this.x.toFloat(),
                            deltaY = this.y.toFloat(),
                            modifiers =  flags)
                        element.onPointerScroll.invokeEach { it(event) }
                    }
                }
                sender.setTranslation(CGPointMake(0.0, 0.0), view)
            }
            is UIPinchGestureRecognizer -> {
                val event = PointerZoomEvent.Impl(
                    pointer = pointer,
                    magnification = sender.scale.toFloat(),
                    modifiers = flags
                )
                if (begin) element.onTouchpadZoomBegin.invokeEach { it(event) }
                if (!end) element.onTouchpadZoom.invokeEach { it(event) }
                if (end) element.onTouchpadZoomEnd.invokeEach { it(event) }
            }
            is UIRotationGestureRecognizer -> {
                val degrees = (-sender.rotation * 180 / PI).toFloat()
                val event = PointerRotationEvent.Impl(
                    pointer = pointer,
                    rotation = degrees,
                    modifiers = flags
                )
                if (begin) element.onTouchpadRotationBegin.invokeEach { it(event) }
                if (!end) element.onTouchpadRotation.invokeEach { it(event) }
                if (end) element.onTouchpadRotationEnd.invokeEach { it(event) }
            }
        }
        if (end)
            input.endGesture(flags)
    }
}
