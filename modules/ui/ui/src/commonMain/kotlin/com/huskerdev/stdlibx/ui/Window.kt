package com.huskerdev.stdlibx.ui

typealias OnClosingListener = () -> Boolean
typealias OnClosedListener = () -> Unit

interface Window: UIElement {
    val onClosing: ListenerList<OnClosingListener>
    val onClosed: ListenerList<OnClosedListener>

    var title: String

    var resizable: Boolean
    var closeable: Boolean
    var minimizable: Boolean
    var maximizable: Boolean

    val displayId: String

    fun setPosition(x: Float, y: Float)
    fun requestClose()
    fun close()
}