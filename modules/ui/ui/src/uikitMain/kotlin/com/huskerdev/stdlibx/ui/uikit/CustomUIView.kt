@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.huskerdev.stdlibx.ui.uikit

import com.huskerdev.stdlibx.ui.input.VirtualKey
import com.huskerdev.stdlibx.ui.uikit.controllers.keys
import com.huskerdev.stdlibx.ui.uikit.controllers.typed
import kotlinx.cinterop.CValue
import platform.CoreGraphics.*
import platform.UIKit.*

internal class CustomUIView : UIView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)), UIKeyInputProtocol {
    var element: UIKitElement? = null

    override fun setFrame(frame: CValue<CGRect>) {
        super.setFrame(frame)
        element?.layoutChanged()
    }

    override fun setBounds(bounds: CValue<CGRect>) {
        super.setBounds(bounds)
        element?.layoutChanged()
    }

    override fun setCenter(center: CValue<CGPoint>) {
        super.setCenter(center)
        element?.layoutChanged()
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        element?.layoutChanged()
    }

    override fun didMoveToWindow() {
        super.didMoveToWindow()
        if (window == null)
            element?.input?.cancelAll()
        element?.layoutChanged()
        element?.focusChanged()
    }

    override fun setContentScaleFactor(contentScaleFactor: Double) {
        super.setContentScaleFactor(contentScaleFactor)
        element?.layoutChanged()
    }

    override fun canBecomeFirstResponder() = userInteractionEnabled && !hidden

    // The listener owns the text buffer. Keep Backspace available even before the first insert.
    override fun hasText() = element != null && userInteractionEnabled && !hidden

    override fun insertText(text: String) {
        element?.typed(text)
    }

    override fun deleteBackward() {
        element?.typed("\b", VirtualKey.BACKSPACE)
    }

    override fun canBecomeFocused() = true

    override fun becomeFirstResponder(): Boolean =
        super.becomeFirstResponder().also { element?.focusChanged() }

    override fun resignFirstResponder(): Boolean =
        super.resignFirstResponder().also { element?.focusChanged() }

    override fun didUpdateFocusInContext(context: UIFocusUpdateContext, withAnimationCoordinator: UIFocusAnimationCoordinator) {
        super.didUpdateFocusInContext(context, withAnimationCoordinator)
        element?.focusChanged()
    }

    override fun touchesBegan(touches: Set<*>, withEvent: UIEvent?) {
        element?.input?.begin(touches, withEvent)
    }

    override fun touchesMoved(touches: Set<*>, withEvent: UIEvent?) {
        element?.input?.move(touches, withEvent)
    }

    override fun touchesEnded(touches: Set<*>, withEvent: UIEvent?) {
        element?.input?.end(touches, withEvent, canceled = false)
    }

    override fun touchesCancelled(touches: Set<*>, withEvent: UIEvent?) {
        element?.input?.end(touches, withEvent, canceled = true)
    }

    override fun pressesBegan(presses: Set<*>, withEvent: UIPressesEvent?) {
        element?.keys(presses, true)
        super.pressesBegan(presses, withEvent)
    }

    override fun pressesEnded(presses: Set<*>, withEvent: UIPressesEvent?) {
        element?.keys(presses, false)
        super.pressesEnded(presses, withEvent)
    }

    override fun pressesCancelled(presses: Set<*>, withEvent: UIPressesEvent?) {
        element?.keys(presses, false)
        super.pressesCancelled(presses, withEvent)
    }
}
