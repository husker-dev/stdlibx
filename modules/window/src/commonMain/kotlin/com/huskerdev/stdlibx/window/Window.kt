@file:OptIn(ExperimentalAtomicApi::class)

package com.huskerdev.stdlibx.window

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi

class Window {
    companion object {
        init {
            loadLibStdlibxwindowSync()
            initApplication()
        }

        private val applicationIsRunning = AtomicBoolean(false)

        fun runOnApplicationThread(action: () -> Unit) =
            invokeOnApplicationThread(action)

        fun pollMessage() =
            com.huskerdev.stdlibx.window.pollMessage()

        fun waitMessage(timeoutMs: Int) =
            com.huskerdev.stdlibx.window.waitMessage(timeoutMs)

        fun postEmptyMessage() =
            com.huskerdev.stdlibx.window.postEmptyMessage()

        fun runApplicationLoop() {
            if(!applicationIsRunning.compareAndSet(expectedValue = false, newValue = true))
                return
            if(isMainThread()) {
                while(applicationIsRunning.load()) {
                    waitMessage(-1)
                }
            } else {
                invokeOnApplicationThread {
                    while (applicationIsRunning.load()) {
                        waitMessage(-1)
                    }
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
                onPointerEnter.value.forEach { it(event) }
            }
    }

    // Listeners: types

    typealias OnClosingListener = () -> Boolean
    typealias OnClosedListener = () -> Unit
    typealias OnResizedListener = (width: Float, height: Float) -> Unit
    typealias OnMovedListener = (x: Float, y: Float) -> Unit
    typealias OnFocusChangedListener = (focused: Boolean) -> Unit
    typealias OnDpiChangedChangedListener = (dpi: Float) -> Unit
    typealias OnDisplayChangedChangedListener = (id: Int) -> Unit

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
        else onClosing.value.all { it() }
    }

    private val onWillCloseCallback: OnEventCallback = {
        closed.store(true)
        handle.close()
        onClosed.value.forEach { it() }
    }

    private val onResizeCallback: OnResizeCallback = { width: Float, height: Float ->
        _width = width
        _height = height
        onResized.value.forEach { it(width, height) }
    }

    private val onMoveCallback: OnMoveCallback = { x: Float, y: Float ->
        _x = x
        _y = y
        onMove.value.forEach { it(x, y) }
    }

    private val onFocusCallback: OnFocusChangedCallback = { value: Boolean ->
        focused = value
        onFocusChanged.value.forEach { it(value) }
    }

    private val onDpiChangedCallback: OnDpiChangedCallback = { value ->
        dpi = value
        onDpiChanged.value.forEach { it(value) }
    }

    private val onDisplayChangedCallback: OnDisplayChangedCallback = { value: Int ->
        if (displayId != value) {
            displayId = value
            onDisplayChanged.value.forEach { it(value) }
        }
    }

    private val onPointerMoveCallback: OnPointerCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, modifiers: Int ->
        val pointer = findPointerById(pointerId, type, x, y, modifiers)
        val event = PointerEvent.Impl(pointer, modifiers)
        onPointerMove.value.forEach { it(event) }
    }

    private val onPointerEnterCallback: OnPointerCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, modifiers: Int ->
        findPointerById(pointerId, type, x, y, modifiers)
    }

    private val onPointerLeaveCallback: OnPointerCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, modifiers: Int ->
        val pointer = findPointerById(pointerId, type, x, y, modifiers)
        if(pointer.pressedButtons.isEmpty()) {
            pointersList.update { it - pointer }
            val event = PointerEvent.Impl(pointer, modifiers)
            onPointerLeave.value.forEach { it(event) }
        }
    }

    private val onPointerDownCallback: OnPointerButtonCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, button: Int, modifiers: Int ->
        val pointer = findPointerById(pointerId, type, x, y, modifiers)
        pointer.buttonDown(button)
        val event = PointerButtonEvent.Impl(pointer, button, modifiers)
        onPointerDown.value.forEach { it(event) }
    }

    private val onPointerUpCallback: OnPointerButtonCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, button: Int, modifiers: Int ->
        val pointer = findPointerById(pointerId, type, x, y, modifiers)
        pointer.buttonUp(button)
        val event = PointerButtonEvent.Impl(pointer, button, modifiers)
        onPointerUp.value.forEach { it(event) }
        
        if(pointer.x < 0 || pointer.y < 0 || pointer.x > width || pointer.y > height)
            onPointerLeaveCallback(pointerId, type, x, y, modifiers)
    }

    private val onPointerCanceledCallback: OnPointerCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, modifiers: Int ->
        val pointer = findPointerById(pointerId, type, x, y, modifiers)
        pointersList.update { it - pointer }

        val event = PointerEvent.Impl(pointer, modifiers)
        onPointerCanceled.value.forEach { it(event) }
    }

    private val onPointerScrollCallback: OnPointerScrollCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, deltaX: Float, deltaY: Float, modifiers: Int ->
        val pointer = findPointerById(pointerId, type, x, y, modifiers)
        val event = PointerScrollEvent.Impl(pointer, deltaX, deltaY, modifiers)
        onPointerScroll.value.forEach { it(event) }
    }

    private val onPointerZoomBeginCallback: OnPointerCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, modifiers: Int ->
        val pointer = findPointerById(pointerId, type, x, y, modifiers)
        val event = PointerEvent.Impl(pointer, modifiers)
        onPointerZoomBegin.value.forEach { it(event) }
    }

    private val onPointerZoomCallback: OnPointerDataCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, value: Float, modifiers: Int ->
        val pointer = findPointerById(pointerId, type, x, y, modifiers)
        val event = PointerZoomEvent.Impl(pointer, magnification = value, modifiers)
        onPointerZoom.value.forEach { it(event) }
    }

    private val onPointerZoomEndCallback: OnPointerCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, modifiers: Int ->
        val pointer = findPointerById(pointerId, type, x, y, modifiers)
        val event = PointerEvent.Impl(pointer, modifiers)
        onPointerZoomEnd.value.forEach { it(event) }
    }

    private val onPointerRotationBeginCallback: OnPointerCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, modifiers: Int ->
        val pointer = findPointerById(pointerId, type, x, y, modifiers)
        val event = PointerEvent.Impl(pointer, modifiers)
        onPointerRotationBegin.value.forEach { it(event) }
    }

    private val onPointerRotationCallback: OnPointerDataCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, value: Float, modifiers: Int ->
        val pointer = findPointerById(pointerId, type, x, y, modifiers)
        val event = PointerRotationEvent.Impl(pointer, rotation = value, modifiers)
        onPointerRotation.value.forEach { it(event) }
    }

    private val onPointerRotationEndCallback: OnPointerCallback = { pointerId: Int, type: PointerType, x: Float, y: Float, modifiers: Int ->
        val pointer = findPointerById(pointerId, type, x, y, modifiers)
        val event = PointerEvent.Impl(pointer, modifiers)
        onPointerRotationEnd.value.forEach { it(event) }
    }

    private val onKeyDownCallback: OnKeyEventCallback = { virtualKey: VirtualKey, keyCode: Int, characters: String?, modifiers: Int ->
        val event = KeyEvent.Impl(virtualKey, keyCode, characters, modifiers)
        onKeyDown.value.forEach { it(event) }
    }

    private val onKeyUpCallback: OnKeyEventCallback = { virtualKey: VirtualKey, keyCode: Int, characters: String?, modifiers: Int ->
        val event = KeyEvent.Impl(virtualKey, keyCode, characters, modifiers)
        onKeyUp.value.forEach { it(event) }
    }

    private val onKeyTypedCallback: OnKeyEventCallback = { virtualKey: VirtualKey, keyCode: Int, characters: String?, modifiers: Int ->
        val event = KeyEvent.Impl(virtualKey, keyCode, characters, modifiers)
        onKeyTyped.value.forEach { it(event) }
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

    var displayId: Int = handle.getDisplayId()
        get() = assertNotClosed { field }
        private set

    var focused: Boolean = true
        get() = assertNotClosed { field }
        private set

    private var _x: Float = 0f
    var x: Float
        get() = assertNotClosed {
            _x
        }
        set(value) = assertNotClosed {
            _x = value
            handle.setPosition(_x, _y)
        }
    var pixelsX: Int
        get() = assertNotClosed {
            (_x * dpi).toInt()
        }
        set(value) = assertNotClosed {
            _x = value / dpi
            handle.setPosition(_x, _y)
        }

    private var _y: Float = 0f
    var y: Float
        get() = assertNotClosed {
            _y
        }
        set(value) = assertNotClosed {
            _y = value
            handle.setPosition(_x, _y)
        }
    var pixelsY: Int
        get() = assertNotClosed {
            (_y * dpi).toInt()
        }
        set(value) = assertNotClosed {
            _y = value / dpi
            handle.setPosition(_x, _y)
        }

    private var _width: Float = 400f
    var width: Float
        get() = assertNotClosed {
            _width
        }
        set(value) = assertNotClosed {
            _width = value
            handle.setSize(_width, _height)
        }
    var pixelsWidth: Int
        get() = assertNotClosed {
            (_width * dpi).toInt()
        }
        set(value) = assertNotClosed {
            _width = value / dpi
            handle.setSize(_width, _height)
        }

    private var _height: Float = 400f
    var height: Float
        get() = assertNotClosed {
            _height
        }
        set(value) = assertNotClosed {
            _height = value
            handle.setSize(_width, _height)
        }
    var pixelsHeight: Int
        get() = assertNotClosed {
            (_height * dpi).toInt()
        }
        set(value) = assertNotClosed {
            _height = value / dpi
            handle.setSize(_width, _height)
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
            (_minWidth * dpi).toInt()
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
            (_minHeight * dpi).toInt()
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
            (_maxWidth * dpi).toInt()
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
            (_maxHeight * dpi).toInt()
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
    }

    fun setMaxSize(width: Float, height: Float) = assertNotClosed {
        handle.setMaxSize(width, height)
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
