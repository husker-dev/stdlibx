@file:OptIn(ExperimentalAtomicApi::class)

package com.huskerdev.stdlibx.window

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.math.roundToInt

class Window {
    companion object {
        init {
            loadLibStdlibxwindowSync()
            initApplication()
        }

        private val applicationIsRunning = AtomicBoolean(false)

        fun runOnEventCompatibleThread(action: () -> Unit) {
            if (isEventCompatibleThread())
                action()
            else
                com.huskerdev.stdlibx.window.runOnEventCompatibleThread(action)
        }

        fun pollMessage() =
            com.huskerdev.stdlibx.window.pollMessage()

        fun waitMessage(timeoutMs: Int) =
            com.huskerdev.stdlibx.window.waitMessage(timeoutMs)

        fun postEmptyMessage() =
            com.huskerdev.stdlibx.window.postEmptyMessage()

        fun runApplicationLoop() {
            if(!applicationIsRunning.compareAndSet(expectedValue = false, newValue = true))
                return

            runOnEventCompatibleThread {
                try {
                    while (applicationIsRunning.load()) {
                        waitMessage(-1)
                    }
                } finally {
                    applicationIsRunning.store(false)
                }
            }
        }

        fun cancelApplicationLoop() {
            if(!applicationIsRunning.compareAndSet(expectedValue = true, newValue = false))
                return
            postEmptyMessage()
        }
    }

    private val closed = AtomicBoolean(false)
    private val forcedClosing = AtomicBoolean(false)

    private inline fun <T> assertNotClosed(action: () -> T): T {
        if(!closed.load()) return action()
        else throw IllegalStateException("Can not perform operation because window is closed.")
    }

    // Pointers

    private val pointersList = MutableStateFlow<List<Pointer>>(emptyList())

    val pointers: List<Pointer>
        get() = pointersList.value

    private fun findPointerById(id: Int, type: PointerType, x: Float, y: Float, modifiers: Int): Pointer {
        return pointers.firstOrNull { it.id == id }
            ?.also { it.move(x, y) }
            ?: Pointer(id, type, x, y).also { pointer ->
                pointersList.update { it + pointer }

                val event = PointerEvent.Impl(pointer, modifiers)
                onPointerEnter.invokeEach { it(event) }
            }
    }

    // Listeners: types

    typealias OnClosingListener = () -> Boolean
    typealias OnClosedListener = () -> Unit
    typealias OnResizedListener = (width: Float, height: Float) -> Unit
    typealias OnMovedListener = (x: Float, y: Float) -> Unit
    typealias OnFocusChangedListener = (focused: Boolean) -> Unit
    typealias OnDpiChangedChangedListener = (dpi: Float) -> Unit
    typealias OnDisplayChangedChangedListener = (id: String) -> Unit

    typealias PointerListener = (event: PointerEvent) -> Unit
    typealias PointerButtonListener = (event: PointerButtonEvent) -> Unit
    typealias PointerScrollListener = (event: PointerScrollEvent) -> Unit
    typealias PointerZoomListener = (event: PointerZoomEvent) -> Unit
    typealias PointerRotationListener = (event: PointerRotationEvent) -> Unit

    typealias KeyListener = (event: KeyEvent) -> Unit

    // Listeners: arrays

    val onClosing = ListenerList<OnClosingListener>()
    val onClosed = ListenerList<OnClosedListener>()
    val onResized = ListenerList<OnResizedListener>()
    val onMove = ListenerList<OnMovedListener>()
    val onFocusChanged = ListenerList<OnFocusChangedListener>()
    val onDpiChanged = ListenerList<OnDpiChangedChangedListener>()
    val onDisplayChanged = ListenerList<OnDisplayChangedChangedListener>()

    val onPointerMove = ListenerList<PointerListener>()
    val onPointerEnter = ListenerList<PointerListener>()
    val onPointerLeave = ListenerList<PointerListener>()
    val onPointerDown = ListenerList<PointerButtonListener>()
    val onPointerUp = ListenerList<PointerButtonListener>()
    val onPointerCanceled = ListenerList<PointerListener>()
    val onPointerScroll = ListenerList<PointerScrollListener>()

    val onPointerZoomBegin = ListenerList<PointerListener>()
    val onPointerZoom = ListenerList<PointerZoomListener>()
    val onPointerZoomEnd = ListenerList<PointerListener>()

    val onPointerRotationBegin = ListenerList<PointerListener>()
    val onPointerRotation = ListenerList<PointerRotationListener>()
    val onPointerRotationEnd = ListenerList<PointerListener>()

    val onKeyDown = ListenerList<KeyListener>()
    val onKeyUp = ListenerList<KeyListener>()
    val onKeyTyped = ListenerList<KeyListener>()

    private val onShouldCloseCallback: OnClosingCallback = {
        if(forcedClosing.load()) true
        else {
            var shouldClose = true
            onClosing.invokeEach {
                if(!it()) shouldClose = false
            }
            shouldClose
        }
    }

    private val onWillCloseCallback: OnEventCallback = {
        closed.store(true)
        handle.close()
        onClosed.invokeEach { it() }
    }

    private val onResizeCallback: OnResizeCallback = { width: Float, height: Float ->
        _width = width
        _height = height
        onResized.invokeEach { it(width, height) }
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

    private val onPointerMoveCallback: OnPointerCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, modifiers: Int ->
        val pointer = findPointerById(pointerId, type, x, y, modifiers)
        val event = PointerEvent.Impl(pointer, modifiers)
        onPointerMove.invokeEach { it(event) }
    }

    private val onPointerEnterCallback: OnPointerCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, modifiers: Int ->
        findPointerById(pointerId, type, x, y, modifiers)
    }

    private val onPointerLeaveCallback: OnPointerCallback = leave@{ pointerId: Int, type: PointerType, x: Float, y: Float, modifiers: Int ->
        val pointer = pointers.firstOrNull { it.id == pointerId && it.type == type } ?: return@leave
        pointer.move(x, y)

        if(pointer.pressedButtons.isEmpty()) {
            pointersList.update { it - pointer }
            val event = PointerEvent.Impl(pointer, modifiers)
            onPointerLeave.invokeEach { it(event) }
        }
    }

    private val onPointerDownCallback: OnPointerButtonCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, button: Int, modifiers: Int ->
        val pointer = findPointerById(pointerId, type, x, y, modifiers)
        pointer.buttonDown(button)
        val event = PointerButtonEvent.Impl(pointer, button, modifiers)
        onPointerDown.invokeEach { it(event) }
    }

    private val onPointerUpCallback: OnPointerButtonCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, button: Int, modifiers: Int ->
        val pointer = findPointerById(pointerId, type, x, y, modifiers)
        pointer.buttonUp(button)
        val event = PointerButtonEvent.Impl(pointer, button, modifiers)
        onPointerUp.invokeEach { it(event) }
        
        if(pointer.x < 0 || pointer.y < 0 || pointer.x > width || pointer.y > height)
            onPointerLeaveCallback(pointerId, type, x, y, modifiers)
    }

    private val onPointerCanceledCallback: OnPointerCancelCallback = cancel@{ pointerId: Int, modifiers: Int ->
        val pointer = pointers.firstOrNull { it.id == pointerId } ?: return@cancel
        pointersList.update { it - pointer }

        val event = PointerEvent.Impl(pointer, modifiers)
        onPointerCanceled.invokeEach { it(event) }
    }

    private val onPointerScrollCallback: OnPointerScrollCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, deltaX: Float, deltaY: Float, modifiers: Int ->
        val pointer = findPointerById(pointerId, type, x, y, modifiers)
        val event = PointerScrollEvent.Impl(pointer, deltaX, deltaY, modifiers)
        onPointerScroll.invokeEach { it(event) }
    }

    private val onPointerZoomBeginCallback: OnPointerCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, modifiers: Int ->
        val pointer = findPointerById(pointerId, type, x, y, modifiers)
        val event = PointerEvent.Impl(pointer, modifiers)
        onPointerZoomBegin.invokeEach { it(event) }
    }

    private val onPointerZoomCallback: OnPointerDataCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, value: Float, modifiers: Int ->
        val pointer = findPointerById(pointerId, type, x, y, modifiers)
        val event = PointerZoomEvent.Impl(pointer, magnification = value, modifiers)
        onPointerZoom.invokeEach { it(event) }
    }

    private val onPointerZoomEndCallback: OnPointerCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, modifiers: Int ->
        val pointer = findPointerById(pointerId, type, x, y, modifiers)
        val event = PointerEvent.Impl(pointer, modifiers)
        onPointerZoomEnd.invokeEach { it(event) }
    }

    private val onPointerRotationBeginCallback: OnPointerCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, modifiers: Int ->
        val pointer = findPointerById(pointerId, type, x, y, modifiers)
        val event = PointerEvent.Impl(pointer, modifiers)
        onPointerRotationBegin.invokeEach { it(event) }
    }

    private val onPointerRotationCallback: OnPointerDataCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, value: Float, modifiers: Int ->
        val pointer = findPointerById(pointerId, type, x, y, modifiers)
        val event = PointerRotationEvent.Impl(pointer, rotation = value, modifiers)
        onPointerRotation.invokeEach { it(event) }
    }

    private val onPointerRotationEndCallback: OnPointerCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, modifiers: Int ->
        val pointer = findPointerById(pointerId, type, x, y, modifiers)
        val event = PointerEvent.Impl(pointer, modifiers)
        onPointerRotationEnd.invokeEach { it(event) }
    }

    private val onKeyDownCallback: OnKeyEventCallback = { virtualKey: VirtualKey, keyCode: Int, characters: String?, modifiers: Int ->
        val event = KeyEvent.Impl(virtualKey, keyCode, characters, modifiers)
        onKeyDown.invokeEach { it(event) }
    }

    private val onKeyUpCallback: OnKeyEventCallback = { virtualKey: VirtualKey, keyCode: Int, characters: String?, modifiers: Int ->
        val event = KeyEvent.Impl(virtualKey, keyCode, characters, modifiers)
        onKeyUp.invokeEach { it(event) }
    }

    private val onKeyTypedCallback: OnKeyEventCallback = { virtualKey: VirtualKey, keyCode: Int, characters: String?, modifiers: Int ->
        val event = KeyEvent.Impl(virtualKey, keyCode, characters, modifiers)
        onKeyTyped.invokeEach { it(event) }
    }

    private val handle = WindowHandle(CallbackContainer(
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
        onPointerCancel = onPointerCanceledCallback,
        onPointerScroll = onPointerScrollCallback,

        onPointerZoomBegin = onPointerZoomBeginCallback,
        onPointerZoom = onPointerZoomCallback,
        onPointerZoomEnd = onPointerZoomEndCallback,

        onPointerRotationBegin = onPointerRotationBeginCallback,
        onPointerRotation = onPointerRotationCallback,
        onPointerRotationEnd = onPointerRotationEndCallback,

        onKeyDown = onKeyDownCallback,
        onKeyUp = onKeyUpCallback,
        onKeyTyped = onKeyTypedCallback
    ))

    val nativeHandle: NativeWindowHandle = when (handle.getType()) {
        WindowHandleType.WINDOWS -> WinWindowHandle(handle.getHandle1())
        WindowHandleType.NS -> NSWindowHandle(handle.getHandle1())
        WindowHandleType.X11 -> X11WindowHandle(handle.getHandle1(), handle.getHandle2())
        WindowHandleType.WAYLAND -> WaylandWindowHandle(handle.getHandle1())
    }

    var title: String = ""
        get() = assertNotClosed { field }
        set(value) = assertNotClosed {
            field = value
            handle.setTitle(value)
        }

    var visible: Boolean = false
        get() = assertNotClosed { field }
        set(value) = assertNotClosed {
            field = value
            handle.setVisibility(value)
        }

    var enabled: Boolean = true
        get() = assertNotClosed { field }
        set(value) = assertNotClosed {
            field = value
            handle.setEnabled(value)
        }

    var cursor: Cursor = Cursor.DEFAULT
        get() = assertNotClosed { field }
        set(value) = assertNotClosed {
            field = value
            handle.setCursor(value)
        }

    var resizable: Boolean = true
        get() = assertNotClosed { field }
        set(value) = assertNotClosed {
            field = value
            handle.setResizable(value)
        }

    var closeable: Boolean = true
        get() = assertNotClosed { field }
        set(value) = assertNotClosed {
            field = value
            handle.setCloseable(value)
        }

    var minimizable: Boolean = true
        get() = assertNotClosed { field }
        set(value) = assertNotClosed {
            field = value
            handle.setMinimizable(value)
        }

    var maximizable: Boolean = true
        get() = assertNotClosed { field }
        set(value) = assertNotClosed {
            field = value
            handle.setMaximizable(value)
        }

    var dpi: Float = handle.getDpi()
        get() = assertNotClosed { field }
        private set

    var displayId: String = handle.getDisplayId()
        get() = assertNotClosed { field }
        private set

    var focused: Boolean = false
        get() = assertNotClosed { field }
        private set

    private var _x: Float = 0f
    var x: Float
        get() = assertNotClosed { _x }
        set(value) = assertNotClosed {
            handle.setPosition(value, _y)
        }
    var pixelsX: Int
        get() = assertNotClosed {
            (_x * dpi).roundToInt()
        }
        set(value) = assertNotClosed {
            handle.setPosition(value / dpi, _y)
        }

    private var _y: Float = 0f
    var y: Float
        get() = assertNotClosed { _y }
        set(value) = assertNotClosed {
            handle.setPosition(_x, value)
        }
    var pixelsY: Int
        get() = assertNotClosed {
            (_y * dpi).roundToInt()
        }
        set(value) = assertNotClosed {
            handle.setPosition(_x, value / dpi)
        }

    private var _width: Float = 400f
    var width: Float
        get() = assertNotClosed { _width }
        set(value) = assertNotClosed {
            handle.setSize(value, _height)
        }
    var pixelsWidth: Int
        get() = assertNotClosed {
            (_width * dpi).roundToInt()
        }
        set(value) = assertNotClosed {
            handle.setSize(value / dpi, _height)
        }

    private var _height: Float = 400f
    var height: Float
        get() = assertNotClosed { _height }
        set(value) = assertNotClosed {
            handle.setSize(_width, value)
        }
    var pixelsHeight: Int
        get() = assertNotClosed {
            (_height * dpi).roundToInt()
        }
        set(value) = assertNotClosed {
            handle.setSize(_width, value / dpi)
        }

    private var _minWidth: Float = 0f
    var minWidth: Float
        get() = assertNotClosed {
            _minWidth
        }
        set(value) = assertNotClosed {
            _minWidth = value
            handle.setMinSize(_minWidth, _minHeight)
        }
    var pixelsMinWidth: Int
        get() = assertNotClosed {
            (_minWidth * dpi).roundToInt()
        }
        set(value) = assertNotClosed {
            _minWidth = value / dpi
            handle.setMinSize(_minWidth, _minHeight)
        }

    private var _minHeight: Float = 0f
    var minHeight: Float
        get() = assertNotClosed {
            _minHeight
        }
        set(value) = assertNotClosed {
            _minHeight = value
            handle.setMinSize(_minWidth, _minHeight)
        }
    var pixelsMinHeight: Int
        get() = assertNotClosed {
            (_minHeight * dpi).roundToInt()
        }
        set(value) = assertNotClosed {
            _minHeight = value / dpi
            handle.setMinSize(_minWidth, _minHeight)
        }

    private var _maxWidth: Float = Float.MAX_VALUE
    var maxWidth: Float
        get() = assertNotClosed {
            _maxWidth
        }
        set(value) = assertNotClosed {
            _maxWidth = value
            handle.setMaxSize(_maxWidth, _maxHeight)
        }
    var pixelsMaxWidth: Int
        get() = assertNotClosed {
            (_maxWidth * dpi).roundToInt()
        }
        set(value) = assertNotClosed {
            _maxWidth = value / dpi
            handle.setMaxSize(_maxWidth, _maxHeight)
        }

    private var _maxHeight: Float = Float.MAX_VALUE
    var maxHeight: Float
        get() = assertNotClosed {
            _maxHeight
        }
        set(value) = assertNotClosed {
            _maxHeight = value
            handle.setMaxSize(_maxWidth, _maxHeight)
        }
    var pixelsMaxHeight: Int
        get() = assertNotClosed {
            (_maxHeight * dpi).roundToInt()
        }
        set(value) = assertNotClosed {
            _maxHeight = value / dpi
            handle.setMaxSize(_maxWidth, _maxHeight)
        }

    fun setSize(width: Float, height: Float) = assertNotClosed {
        handle.setSize(width, height)
    }

    fun setPosition(x: Float, y: Float) = assertNotClosed {
        handle.setPosition(x, y)
    }

    fun setMinSize(width: Float, height: Float) = assertNotClosed {
        handle.setMinSize(width, height)
        _minWidth = width
        _minHeight = height
    }

    fun setMaxSize(width: Float, height: Float) = assertNotClosed {
        handle.setMaxSize(width, height)
        _maxWidth = width
        _maxHeight = height
    }

    fun requestFocus() = assertNotClosed {
        handle.requestFocus()
    }

    fun requestClose() = assertNotClosed {
        handle.requestClose()
    }

    fun close() = assertNotClosed {
        forcedClosing.store(true)
        handle.requestClose()
    }
}
