package com.huskerdev.stdlibx.ui

import com.huskerdev.stdlibx.ui.input.*

typealias OnResizedListener = (width: Float, height: Float) -> Unit
typealias OnMovedListener = (x: Float, y: Float) -> Unit
typealias OnFocusChangedListener = (focused: Boolean) -> Unit
typealias OnDpiChangedChangedListener = (dpi: Float) -> Unit
typealias OnDisplayChangedChangedListener = (id: String) -> Unit

typealias PointerListener = (event: PointerEvent) -> Unit
typealias PointerButtonListener = (event: PointerButtonEvent) -> Unit
typealias PointerClickListener = (event: PointerClickEvent) -> Unit
typealias PointerScrollListener = (event: PointerScrollEvent) -> Unit
typealias TouchpadZoomListener = (event: PointerZoomEvent) -> Unit
typealias TouchpadRotationListener = (event: PointerRotationEvent) -> Unit

typealias KeyListener = (event: KeyEvent) -> Unit


interface UIElement {

    val parent: UIElement?
    val application: Application

    val x: Float
    val y: Float
    var width: Float
    var height: Float

    val pixelsX: Int
    val pixelsY: Int
    var pixelsWidth: Int
    var pixelsHeight: Int

    var minWidth: Float
    var minHeight: Float
    var maxWidth: Float
    var maxHeight: Float

    var minPixelsWidth: Int
    var minPixelsHeight: Int
    var maxPixelsWidth: Int
    var maxPixelsHeight: Int

    val dpi: Float
    val focused: Boolean
    var enabled: Boolean
    var visible: Boolean

    val pointers: List<Pointer>

    var cursor: Cursor

    // Listeners

    val onResized: ListenerList<OnResizedListener>
    val onMove: ListenerList<OnMovedListener>
    val onFocusChanged: ListenerList<OnFocusChangedListener>
    val onDpiChanged: ListenerList<OnDpiChangedChangedListener>
    val onDisplayChanged: ListenerList<OnDisplayChangedChangedListener>

    val onPointerMove: ListenerList<PointerListener>
    val onPointerEnter: ListenerList<PointerListener>
    val onPointerLeave: ListenerList<PointerListener>
    val onPointerDown: ListenerList<PointerButtonListener>
    val onPointerUp: ListenerList<PointerButtonListener>
    val onPointerClick: ListenerList<PointerClickListener>
    val onPointerCanceled: ListenerList<PointerListener>
    val onPointerScroll: ListenerList<PointerScrollListener>

    val onTouchpadZoomBegin: ListenerList<PointerListener>
    val onTouchpadZoom: ListenerList<TouchpadZoomListener>
    val onTouchpadZoomEnd: ListenerList<PointerListener>

    val onTouchpadRotationBegin: ListenerList<PointerListener>
    val onTouchpadRotation: ListenerList<TouchpadRotationListener>
    val onTouchpadRotationEnd: ListenerList<PointerListener>

    val onKeyDown: ListenerList<KeyListener>
    val onKeyUp: ListenerList<KeyListener>
    val onKeyTyped: ListenerList<KeyListener>

    fun setSize(width: Float, height: Float)
    fun setMinSize(width: Float, height: Float)
    fun setMaxSize(width: Float, height: Float)

    fun requestFocus()
}