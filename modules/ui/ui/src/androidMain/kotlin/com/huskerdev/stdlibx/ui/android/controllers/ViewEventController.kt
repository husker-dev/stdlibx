package com.huskerdev.stdlibx.ui.android.controllers

import android.annotation.SuppressLint
import android.os.Build
import android.view.View
import android.view.ViewTreeObserver
import com.huskerdev.stdlibx.ui.android.AndroidViewElement
import java.lang.ref.WeakReference

internal class ViewEventController(
    private val element: AndroidViewElement
) : ViewTreeObserver.OnPreDrawListener {
    private val view = element.view
    private var x = element.x
    private var y = element.y
    private var width = element.width
    private var height = element.height
    private var dpi = element.dpi
    private var displayId = currentDisplayId()

    init {
        val previous = view.onFocusChangeListener
        view.setOnFocusChangeListener { target, focused ->
            previous?.onFocusChange(target, focused)
            element.onFocusChanged.invokeEach { it(focused) }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.HONEYCOMB_MR1) {
            observeLayout()
        } else {
            // Before API 12 there is no detach callback to unregister a tree listener.
            view.viewTreeObserver.addOnPreDrawListener(LegacyPreDrawListener(this))
        }
    }

    @SuppressLint("NewApi")
    private fun observeLayout() {
        view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateBounds() }
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                v.viewTreeObserver.addOnPreDrawListener(this@ViewEventController)
            }

            override fun onViewDetachedFromWindow(v: View) {
                v.viewTreeObserver.removeOnPreDrawListener(this@ViewEventController)
            }
        })
        if (view.windowToken != null)
            view.viewTreeObserver.addOnPreDrawListener(this)
    }

    override fun onPreDraw(): Boolean {
        // Translations and display changes do not always trigger a layout callback.
        updateBounds()
        return true
    }

    private fun currentDisplayId(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1)
            view.display?.displayId ?: -1
        else 0

    private fun updateBounds() {
        val newDisplayId = currentDisplayId()
        val newDpi = element.dpi
        val newX = element.x
        val newY = element.y
        val newWidth = element.width
        val newHeight = element.height

        val displayChanged = newDisplayId >= 0 && displayId >= 0 && displayId != newDisplayId
        val dpiChanged = dpi != newDpi
        val moved = x != newX || y != newY
        val resized = width != newWidth || height != newHeight

        // Save the complete state before callbacks can request another layout.
        if (newDisplayId >= 0) displayId = newDisplayId
        dpi = newDpi
        x = newX
        y = newY
        width = newWidth
        height = newHeight

        if (displayChanged) element.onDisplayChanged.invokeEach { it(newDisplayId.toString()) }
        if (dpiChanged) element.onDpiChanged.invokeEach { it(newDpi) }
        if (moved) element.onMove.invokeEach { it(newX, newY) }
        if (resized) element.onResized.invokeEach { it(newWidth, newHeight) }
    }

    private class LegacyPreDrawListener(controller: ViewEventController) : ViewTreeObserver.OnPreDrawListener {
        private val reference = WeakReference(controller)

        override fun onPreDraw(): Boolean =
            reference.get()?.onPreDraw() ?: true
    }
}
