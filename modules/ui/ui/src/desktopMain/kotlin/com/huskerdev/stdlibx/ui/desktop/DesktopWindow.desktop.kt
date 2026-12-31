@file:OptIn(ExperimentalAtomicApi::class)

package com.huskerdev.stdlibx.ui.desktop

import com.huskerdev.stdlibx.graphics.*
import com.huskerdev.stdlibx.ui.*
import com.huskerdev.stdlibx.ui.input.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlin.collections.List
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.tan

actual interface DesktopWindow: Window, GraphicsUIElement {
    actual val handles: LongArray

    companion object {
        operator fun invoke(): DesktopWindow = when(DesktopApplication.windowHandleType) {
            WindowHandleType.WINDOWS -> WinDesktopWindowImpl()
            WindowHandleType.NS -> NSDesktopWindowImpl()
            WindowHandleType.X11 -> X11DesktopWindowImpl()
            WindowHandleType.WAYLAND -> WaylandDesktopWindowImpl()
        }
    }
}

private open class DesktopWindowImpl: DesktopWindow {

    private val frameRequested = AtomicBoolean(false)

    private val closed = AtomicBoolean(false)
    private val forcedClosing = AtomicBoolean(false)

    // Pointers

    private val pointersList = MutableStateFlow<List<Pointer>>(emptyList())

    override val pointers: List<Pointer>
        get() = pointersList.value

    private inline fun findPointerById(
        id: Int, deviceId: Int, type: Int, x: Float, y: Float, modifiers: Int,
        update: Pointer.() -> Unit = {}
    ): Pointer {
        var existing = pointers.firstOrNull { it.id == id }

        // A pen may switch to its eraser without leaving the digitizer.
        if (existing != null && existing.type.ordinal != type) {
            onPointerCanceledCallback(id, existing.deviceId, modifiers)
            existing = null
        }

        val pointer = existing ?: Pointer(id, deviceId, PointerType.entries[type], x, y)
        if (existing != null) {
            pointer.deviceId = deviceId
            pointer.move(x, y)
        }
        pointer.update()

        if (existing == null) {
            pointersList.update { it + pointer }
            val event = PointerEvent.Impl(pointer, modifiers)
            onPointerEnter.invokeEach { it(event) }
        }
        return pointer
    }

    private fun Pointer.updatePointerProperties(
        tiltX: Float,
        tiltY: Float,
        pressure: Float,
        twist: Float,
        distance: Float,
        width: Float,
        height: Float,
    ) {
        this.pressure = pressure
        if (type == PointerType.MOUSE)
            return

        this.width = if (width > 0f) width else 1f
        this.height = if (height > 0f) height else 1f
        if (type == PointerType.TOUCH)
            return

        this.tiltX = tiltX
        this.tiltY = tiltY
        this.twist = twist
        this.distance = distance

        // Tilt is in degrees. Both spherical angles are in radians.
        if (abs(tiltX) == 90f || abs(tiltY) == 90f) {
            altitudeAngle = 0f
            azimuthAngle = when {
                tiltY == 0f && tiltX < 0f -> PI.toFloat()
                tiltX == 0f && tiltY > 0f -> (PI / 2).toFloat()
                tiltX == 0f && tiltY < 0f -> (3 * PI / 2).toFloat()
                else -> 0f
            }
            return
        }

        val dx = tan(tiltX * PI / 180)
        val dy = tan(tiltY * PI / 180)
        val angle = if (dx == 0.0 && dy == 0.0)
            0.0 else atan2(dy, dx)

        altitudeAngle = atan2(1.0, hypot(dx, dy)).toFloat()
        azimuthAngle = (if (angle < 0) angle + 2 * PI else angle).toFloat()
    }

    // Listeners: arrays

    override val onClosing = ListenerList<OnClosingListener>()
    override val onClosed = ListenerList<OnClosedListener>()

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

    private val onShouldCloseCallback: OnClosingCallback = {
        if(forcedClosing.load()) true
        else {
            @Suppress("CanBeVal")
            var shouldClose = true
            onClosing.invokeEach {
                if(!it()) shouldClose = false
            }
            shouldClose
        }
    }

    private val onWillCloseCallback: OnEventCallback = {
        DesktopApplication.activeWindows.update { it - this }
        closed.store(true)

        try {
            api?.dispatchDestroy()
        } finally {
            handle.close()
            onClosed.invokeEach { it() }
        }
    }

    private val onResizeCallback: OnResizeCallback = { width: Float, height: Float ->
        _width = width
        _height = height
        onResized.invokeEach { it(width, height) }
        if (!closed.load())
            api?.dispatchPaint()
    }

    private val onMoveCallback: OnMoveCallback = { x: Float, y: Float ->
        _x = x
        _y = y
        onMove.invokeEach { it(x, y) }
    }

    private val onFocusCallback: OnFocusChangedCallback = { value: Boolean ->
        focused = value
        onFocusChanged.invokeEach { it(value) }
    }

    private val onDpiChangedCallback: OnDpiChangedCallback = { value ->
        dpi = value
        onDpiChanged.invokeEach { it(value) }
    }

    private val onDisplayChangedCallback: OnDisplayChangedCallback = { value: String ->
        if (displayId != value) {
            displayId = value
            onDisplayChanged.invokeEach { it(value) }
        }
    }

    private val onPointerMoveCallback: OnPointerCallback = {
        pointerId: Int, deviceId: Int, type: Int, x: Float, y: Float,
        pressure: Float, tiltX: Float, tiltY: Float, twist: Float, distance: Float,
        width: Float, height: Float, modifiers: Int ->

        val pointer = findPointerById(pointerId, deviceId, type, x, y, modifiers) {
            updatePointerProperties(tiltX, tiltY, pressure, twist, distance, width, height)
        }

        val event = PointerEvent.Impl(pointer, modifiers)
        onPointerMove.invokeEach { it(event) }
    }

    private val onPointerEnterCallback: OnPointerCallback = {
        pointerId: Int, deviceId: Int, type: Int, x: Float, y: Float,
        pressure: Float, tiltX: Float, tiltY: Float, twist: Float, distance: Float,
        width: Float, height: Float, modifiers: Int ->

        findPointerById(pointerId, deviceId, type, x, y, modifiers) {
            updatePointerProperties(tiltX, tiltY, pressure, twist, distance, width, height)
        }
    }

    private val onPointerLeaveCallback: OnPointerCallback = leave@{
        pointerId: Int, _: Int, type: Int, x: Float, y: Float,
        pressure: Float, tiltX: Float, tiltY: Float, twist: Float, distance: Float,
        width: Float, height: Float, modifiers: Int ->

        val pointer = pointers.firstOrNull { it.id == pointerId && it.type.ordinal == type } ?: return@leave
        pointer.move(x, y)
        pointer.updatePointerProperties(tiltX, tiltY, pressure, twist, distance, width, height)

        if(pointer.pressedButtons.isEmpty()) {
            pointersList.update { it - pointer }
            val event = PointerEvent.Impl(pointer, modifiers)
            onPointerLeave.invokeEach { it(event) }
        }
    }

    private val onPointerDownCallback: OnPointerButtonCallback = {
        pointerId: Int, deviceId: Int, type: Int, x: Float, y: Float, button: Int,
        pressure: Float, tiltX: Float, tiltY: Float, twist: Float, distance: Float,
        width: Float, height: Float, _: Int, modifiers: Int ->

        val pointer = findPointerById(pointerId, deviceId, type, x, y, modifiers) {
            updatePointerProperties(tiltX, tiltY, pressure, twist, distance, width, height)
        }
        pointer.buttonDown(button)

        val event = PointerButtonEvent.Impl(pointer, button, modifiers)
        onPointerDown.invokeEach { it(event) }
    }

    private val onPointerUpCallback: OnPointerButtonCallback = {
        pointerId: Int, deviceId: Int, type: Int, x: Float, y: Float, button: Int,
        pressure: Float, tiltX: Float, tiltY: Float, twist: Float, distance: Float,
        width: Float, height: Float, _: Int, modifiers: Int ->

        val pointer = findPointerById(pointerId, deviceId, type, x, y, modifiers) {
            updatePointerProperties(tiltX, tiltY, pressure, twist, distance, width, height)
        }
        pointer.buttonUp(button)

        val event = PointerButtonEvent.Impl(pointer, button, modifiers)
        onPointerUp.invokeEach { it(event) }

        if (pointer.x < 0 || pointer.y < 0 || pointer.x > this.width || pointer.y > this.height)
            onPointerLeaveCallback(pointerId, deviceId, type, x, y, pressure, tiltX, tiltY, twist, distance, width, height, modifiers)
    }

    private val onPointerClickCallback: OnPointerButtonCallback = {
        pointerId: Int, deviceId: Int, type: Int, x: Float, y: Float, button: Int,
        pressure: Float, tiltX: Float, tiltY: Float, twist: Float, distance: Float,
        width: Float, height: Float, clicks: Int, modifiers: Int ->

        val pointer = findPointerById(pointerId, deviceId, type, x, y, modifiers) {
            updatePointerProperties(tiltX, tiltY, pressure, twist, distance, width, height)
        }

        val event = PointerClickEvent.Impl(pointer, button, clicks, modifiers)
        onPointerClick.invokeEach { it(event) }
    }

    private val onPointerCanceledCallback: OnPointerCancelCallback = cancel@{ pointerId: Int, _: Int, modifiers: Int ->
        val pointer = pointers.firstOrNull { it.id == pointerId } ?: return@cancel
        pointersList.update { it - pointer }

        val event = PointerEvent.Impl(pointer, modifiers)
        onPointerCanceled.invokeEach { it(event) }
    }

    private val onPointerScrollCallback: OnPointerScrollCallback = { pointerId: Int, deviceId: Int, type: Int, x: Float, y: Float, deltaX: Float, deltaY: Float, modifiers: Int ->
        val pointer = findPointerById(pointerId, deviceId, type, x, y, modifiers)
        val event = PointerScrollEvent.Impl(pointer, deltaX, deltaY, modifiers)
        onPointerScroll.invokeEach { it(event) }
    }

    private val onPointerZoomBeginCallback: OnTouchpadCallback = {
        pointerId: Int, deviceId: Int, type: Int, x: Float, y: Float, modifiers: Int ->

        val pointer = findPointerById(pointerId, deviceId, type, x, y, modifiers)
        val event = PointerEvent.Impl(pointer, modifiers)
        onTouchpadZoomBegin.invokeEach { it(event) }
    }

    private val onPointerZoomCallback: OnTouchpadDataCallback = {
        pointerId: Int, deviceId: Int, type: Int, x: Float, y: Float, value: Float, modifiers: Int ->

        val pointer = findPointerById(pointerId, deviceId, type, x, y, modifiers)
        val event = PointerZoomEvent.Impl(pointer, magnification = value, modifiers)
        onTouchpadZoom.invokeEach { it(event) }
    }

    private val onPointerZoomEndCallback: OnTouchpadCallback = {
        pointerId: Int, deviceId: Int, type: Int, x: Float, y: Float, modifiers: Int ->

        val pointer = findPointerById(pointerId, deviceId, type, x, y, modifiers)
        val event = PointerEvent.Impl(pointer, modifiers)
        onTouchpadZoomEnd.invokeEach { it(event) }
    }

    private val onPointerRotationBeginCallback: OnTouchpadCallback = {
        pointerId: Int, deviceId: Int, type: Int, x: Float, y: Float, modifiers: Int ->

        val pointer = findPointerById(pointerId, deviceId, type, x, y, modifiers)
        val event = PointerEvent.Impl(pointer, modifiers)
        onTouchpadRotationBegin.invokeEach { it(event) }
    }

    private val onPointerRotationCallback: OnTouchpadDataCallback = {
        pointerId: Int, deviceId: Int, type: Int, x: Float, y: Float, value: Float, modifiers: Int ->

        val pointer = findPointerById(pointerId, deviceId, type, x, y, modifiers)
        val event = PointerRotationEvent.Impl(pointer, rotation = value, modifiers)
        onTouchpadRotation.invokeEach { it(event) }
    }

    private val onPointerRotationEndCallback: OnTouchpadCallback = {
        pointerId: Int, deviceId: Int, type: Int, x: Float, y: Float, modifiers: Int ->

        val pointer = findPointerById(pointerId, deviceId, type, x, y, modifiers)
        val event = PointerEvent.Impl(pointer, modifiers)
        onTouchpadRotationEnd.invokeEach { it(event) }
    }

    private val onKeyDownCallback: OnKeyEventCallback = { virtualKey: Int, deviceId: Int, keyCode: Int, characters: String?, modifiers: Int ->
        val event = KeyEvent.Impl(VirtualKey.entries[virtualKey], keyCode, characters, deviceId, modifiers)
        onKeyDown.invokeEach { it(event) }
    }

    private val onKeyUpCallback: OnKeyEventCallback = { virtualKey: Int, deviceId: Int, keyCode: Int, characters: String?, modifiers: Int ->
        val event = KeyEvent.Impl(VirtualKey.entries[virtualKey], keyCode, characters, deviceId, modifiers)
        onKeyUp.invokeEach { it(event) }
    }

    private val onKeyTypedCallback: OnKeyEventCallback = { virtualKey: Int, deviceId: Int, keyCode: Int, characters: String?, modifiers: Int ->
        val event = KeyEvent.Impl(VirtualKey.entries[virtualKey], keyCode, characters, deviceId, modifiers)
        onKeyTyped.invokeEach { it(event) }
    }

    // ===================================================

    override val parent: UIElement? = null
    override val application: Application = DesktopApplication

    override var api: GraphicsApi? = null

    override var title: String = ""
        get() {
            assertNotClosed()
            return field
        }
        set(value) {
            assertNotClosed()
            field = value
            handle.setTitle(value)
        }

    override var visible: Boolean = false
        get() {
            assertNotClosed()
            return field
        }
        set(value) {
            assertNotClosed()
            field = value
            handle.setVisibility(value)
        }

    override var enabled: Boolean = true
        get() {
            assertNotClosed()
            return field
        }
        set(value) {
            assertNotClosed()
            field = value
            handle.setEnabled(value)
        }

    override var cursor: Cursor = Cursor.DEFAULT
        get() {
            assertNotClosed()
            return field
        }
        set(value) {
            assertNotClosed()
            field = value
            handle.setCursor(value.ordinal)
        }

    override var resizable: Boolean = true
        get() {
            assertNotClosed()
            return field
        }
        set(value) {
            assertNotClosed()
            field = value
            handle.setResizable(value)
        }

    override var closeable: Boolean = true
        get() {
            assertNotClosed()
            return field
        }
        set(value) {
            assertNotClosed()
            field = value
            handle.setCloseable(value)
        }

    override var minimizable: Boolean = true
        get() {
            assertNotClosed()
            return field
        }
        set(value) {
            assertNotClosed()
            field = value
            handle.setMinimizable(value)
        }

    override var maximizable: Boolean = true
        get() {
            assertNotClosed()
            return field
        }
        set(value) {
            assertNotClosed()
            field = value
            handle.setMaximizable(value)
        }

    override var dpi: Float = 0f
        get() {
            assertNotClosed()
            return field
        }

    override var displayId: String = ""
        get() {
            assertNotClosed()
            return field
        }

    override var focused: Boolean = false
        get() {
            assertNotClosed()
            return field
        }

    private var _x: Float = 0f
    override var x: Float
        get() {
            assertNotClosed()
            return _x
        }
        set(value) {
            assertNotClosed()
            handle.setPosition(value, _y)
        }
    override var pixelsX: Int
        get() {
            assertNotClosed()
            return (_x * dpi).roundToInt()
        }
        set(value) {
            assertNotClosed()
            handle.setPosition(value / dpi, _y)
        }

    private var _y: Float = 0f
    override var y: Float
        get() {
            assertNotClosed()
            return _y
        }
        set(value) {
            assertNotClosed()
            handle.setPosition(_x, value)
        }
    override var pixelsY: Int
        get() {
            assertNotClosed()
            return (_y * dpi).roundToInt()
        }
        set(value) {
            assertNotClosed()
            handle.setPosition(_x, value / dpi)
        }

    private var _width: Float = 400f
    override var width: Float
        get() {
            assertNotClosed()
            return _width
        }
        set(value) {
            assertNotClosed()
            handle.setSize(value, _height)
        }
    override var pixelsWidth: Int
        get() {
            assertNotClosed()
            return (_width * dpi).roundToInt()
        }
        set(value) {
            assertNotClosed()
            handle.setSize(value / dpi, _height)
        }

    private var _height: Float = 400f
    override var height: Float
        get() {
            assertNotClosed()
            return _height
        }
        set(value) {
            assertNotClosed()
            handle.setSize(_width, value)
        }
    override var pixelsHeight: Int
        get() {
            assertNotClosed()
            return (_height * dpi).roundToInt()
        }
        set(value) {
            assertNotClosed()
            handle.setSize(_width, value / dpi)
        }

    private var _minWidth: Float = 0f
    override var minWidth: Float
        get() {
            assertNotClosed()
            return _minWidth
        }
        set(value) {
            assertNotClosed()
            _minWidth = value
            handle.setMinSize(_minWidth, _minHeight)
        }
    override var minPixelsWidth: Int
        get() {
            assertNotClosed()
            return (_minWidth * dpi).roundToInt()
        }
        set(value) {
            assertNotClosed()
            _minWidth = value / dpi
            handle.setMinSize(_minWidth, _minHeight)
        }

    private var _minHeight: Float = 0f
    override var minHeight: Float
        get() {
            assertNotClosed()
            return _minHeight
        }
        set(value) {
            assertNotClosed()
            _minHeight = value
            handle.setMinSize(_minWidth, _minHeight)
        }
    override var minPixelsHeight: Int
        get() {
            assertNotClosed()
            return (_minHeight * dpi).roundToInt()
        }
        set(value) {
            assertNotClosed()
            _minHeight = value / dpi
            handle.setMinSize(_minWidth, _minHeight)
        }

    private var _maxWidth: Float = Float.MAX_VALUE
    override var maxWidth: Float
        get() {
            assertNotClosed()
            return _maxWidth
        }
        set(value) {
            assertNotClosed()
            _maxWidth = value
            handle.setMaxSize(_maxWidth, _maxHeight)
        }
    override var maxPixelsWidth: Int
        get() {
            assertNotClosed()
            return (_maxWidth * dpi).roundToInt()
        }
        set(value) {
            assertNotClosed()
            _maxWidth = value / dpi
            handle.setMaxSize(_maxWidth, _maxHeight)
        }

    private var _maxHeight: Float = Float.MAX_VALUE
    override var maxHeight: Float
        get() {
            assertNotClosed()
            return _maxHeight
        }
        set(value) {
            assertNotClosed()
            _maxHeight = value
            handle.setMaxSize(_maxWidth, _maxHeight)
        }
    override var maxPixelsHeight: Int
        get() {
            assertNotClosed()
            return (_maxHeight * dpi).roundToInt()
        }
        set(value) {
            assertNotClosed()
            _maxHeight = value / dpi
            handle.setMaxSize(_maxWidth, _maxHeight)
        }

    private val handle = WindowHandle(
        CallbackContainer.Companion(
            onClosing = onShouldCloseCallback,
            onClosed = onWillCloseCallback,
            onResize = onResizeCallback,
            onMove = onMoveCallback,
            onFocus = onFocusCallback,
            onDpiChanged = onDpiChangedCallback,
            onDisplayChanged = onDisplayChangedCallback,

            onPointerMove = onPointerMoveCallback,
            onPointerEnter = onPointerEnterCallback,
            onPointerLeave = onPointerLeaveCallback,
            onPointerDown = onPointerDownCallback,
            onPointerUp = onPointerUpCallback,
            onPointerClick = onPointerClickCallback,
            onPointerCancel = onPointerCanceledCallback,
            onPointerScroll = onPointerScrollCallback,

            onTouchpadZoomBegin = onPointerZoomBeginCallback,
            onTouchpadZoom = onPointerZoomCallback,
            onTouchpadZoomEnd = onPointerZoomEndCallback,

            onTouchpadRotationBegin = onPointerRotationBeginCallback,
            onTouchpadRotation = onPointerRotationCallback,
            onTouchpadRotationEnd = onPointerRotationEndCallback,

            onKeyDown = onKeyDownCallback,
            onKeyUp = onKeyUpCallback,
            onKeyTyped = onKeyTypedCallback
        )
    )

    override val handles: LongArray = handle.getHandles()

    init {
        dpi = handle.getDpi()
        displayId = handle.getDisplayId()

        DesktopApplication.activeWindows.update { it + this }
    }

    override fun setSize(width: Float, height: Float) {
        assertNotClosed()
        handle.setSize(width, height)
    }

    override fun setPosition(x: Float, y: Float) {
        assertNotClosed()
        handle.setPosition(x, y)
    }

    override fun setMinSize(width: Float, height: Float) {
        assertNotClosed()
        handle.setMinSize(width, height)
        _minWidth = width
        _minHeight = height
    }

    override fun setMaxSize(width: Float, height: Float) {
        assertNotClosed()
        handle.setMaxSize(width, height)
        _maxWidth = width
        _maxHeight = height
    }

    override fun requestFocus() {
        assertNotClosed()
        handle.requestFocus()
    }

    override fun requestClose() {
        assertNotClosed()
        handle.requestClose()
    }

    override fun close() {
        assertNotClosed()
        forcedClosing.store(true)
        handle.requestClose()
    }

    override fun requestFrame() {
        if(frameRequested.compareAndSet(expectedValue = false, newValue = true)) {
            DesktopApplication.invokeLater {
                frameRequested.store(false)
                if(!closed.load())
                    api?.dispatchPaint()
            }
        }
    }

    private fun assertNotClosed() {
        if(closed.load())
            throw IllegalStateException("Can not perform operation because window is closed.")
    }
}

private class WinDesktopWindowImpl: DesktopWindowImpl(), WinDesktopWindow
private class NSDesktopWindowImpl: DesktopWindowImpl(), NSDesktopWindow
private class X11DesktopWindowImpl: DesktopWindowImpl(), X11DesktopWindow {
    override val displayHandle: Long = handles[1]
}
private class WaylandDesktopWindowImpl: DesktopWindowImpl(), WaylandDesktopWindow {
    override val displayHandle: Long = handles[1]
}