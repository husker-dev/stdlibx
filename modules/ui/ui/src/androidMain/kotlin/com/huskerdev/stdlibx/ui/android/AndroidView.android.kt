package com.huskerdev.stdlibx.ui.android

import android.content.Context
import android.os.Build
import android.view.PointerIcon
import android.view.SurfaceView
import android.view.View
import com.huskerdev.stdlibx.graphics.GraphicsApi
import com.huskerdev.stdlibx.graphics.GraphicsUIElement
import com.huskerdev.stdlibx.ui.*
import com.huskerdev.stdlibx.ui.android.controllers.KeyboardInputController
import com.huskerdev.stdlibx.ui.android.controllers.PointerInputController
import com.huskerdev.stdlibx.ui.android.controllers.ViewEventController
import com.huskerdev.stdlibx.ui.input.Cursor
import com.huskerdev.stdlibx.ui.input.Pointer
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.roundToInt

actual interface AndroidViewElement: UIElement {
    companion object {
        operator fun invoke(context: Context): AndroidViewElement =
            AndroidViewElementImpl(View(context))

        operator fun invoke(view: View): AndroidViewElement =
            AndroidViewElementImpl(view)
    }

    val view: View
}

actual interface AndroidSurfaceViewElement: AndroidViewElement, GraphicsUIElement {
    companion object {
        operator fun invoke(context: Context): AndroidSurfaceViewElement =
            AndroidSurfaceViewElementImpl(SurfaceView(context))

        operator fun invoke(view: SurfaceView): AndroidSurfaceViewElement =
            AndroidSurfaceViewElementImpl(view)
    }

    override val view: SurfaceView
}

private class AndroidSurfaceViewElementImpl(
    override val view: SurfaceView
): AndroidViewElementImpl(view), AndroidSurfaceViewElement {

    @Volatile
    override var api: GraphicsApi? = null

    private val frameRequested = AtomicBoolean()

    private val paintFrame = Runnable {
        frameRequested.set(false)
        api?.dispatchPaint()
    }

    override fun requestFrame() {
        if (!frameRequested.compareAndSet(false, true))
            return
        application.invokeLater {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN && view.windowToken != null)
                view.postOnAnimation(paintFrame)
            else paintFrame.run()
        }
    }
}

private open class AndroidViewElementImpl(
    override val view: View
): AndroidViewElement {

    override val parent: UIElement? = null

    override val application: Application = AndroidApplication

    override val x: Float
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.HONEYCOMB) {
            view.x / dpi
        } else view.left / dpi

    override val y: Float
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.HONEYCOMB) {
            view.y / dpi
        } else view.top / dpi

    override var width: Float
        get() = pixelsWidth / dpi
        set(value) {
            pixelsWidth = (value * dpi).roundToInt()
        }

    override var height: Float
        get() = pixelsHeight / dpi
        set(value) {
            pixelsHeight = (value * dpi).roundToInt()
        }

    override val pixelsX: Int
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.HONEYCOMB) {
            view.x.toInt()
        } else view.left

    override val pixelsY: Int
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.HONEYCOMB) {
            view.y.toInt()
        } else view.top

    override var pixelsWidth: Int
        get() = view.width
        set(value) {
            val value = max(0, value)
            if(view.layoutParams != null && view.width != value)
                view.layoutParams = view.layoutParams.apply { this.width = value }
        }

    override var pixelsHeight: Int
        get() = view.height
        set(value) {
            val value = max(0, value)
            if(view.layoutParams != null && view.height != value)
                view.layoutParams = view.layoutParams.apply { this.height = value }
        }

    override var minWidth: Float
        get() = minPixelsWidth / dpi
        set(value) {
            minPixelsWidth = (value * dpi).roundToInt()
        }

    override var minHeight: Float
        get() = minPixelsHeight / dpi
        set(value) {
            minPixelsHeight = (value * dpi).roundToInt()
        }

    override var maxWidth: Float = 0f
    override var maxHeight: Float = 0f

    override var minPixelsWidth: Int = 0
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
            view.minimumWidth
        } else field
        set(value) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN)
                view.minimumWidth = value
            else field = value
        }

    override var minPixelsHeight: Int = 0
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
            view.minimumHeight
        } else field
        set(value) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN)
                view.minimumHeight = value
            else field = value
        }

    override var maxPixelsWidth: Int = 0
    override var maxPixelsHeight: Int = 0

    override val dpi: Float
        get() = view.resources.displayMetrics.density

    override val focused: Boolean
        get() = view.isFocused

    override var enabled: Boolean
        get() = view.isEnabled
        set(value) {
            view.isEnabled = value
        }

    override var visible: Boolean
        get() = view.visibility == View.VISIBLE
        set(value) {
            view.visibility = if(value) View.VISIBLE else View.GONE
        }

    private val pointersList = MutableStateFlow<List<Pointer>>(emptyList())

    override val pointers: List<Pointer>
        get() = pointersList.value

    override var cursor: Cursor = Cursor.DEFAULT
        set(value) {
            field = value
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                view.pointerIcon = PointerIcon.getSystemIcon(view.context, when (value) {
                    Cursor.NULL -> PointerIcon.TYPE_NULL
                    Cursor.DEFAULT -> PointerIcon.TYPE_ARROW
                    Cursor.CONTEXT_MENU -> PointerIcon.TYPE_CONTEXT_MENU
                    Cursor.HELP -> PointerIcon.TYPE_HELP
                    Cursor.POINTER -> PointerIcon.TYPE_HAND
                    Cursor.PROGRESS,
                    Cursor.WAIT -> PointerIcon.TYPE_WAIT
                    Cursor.CELL -> PointerIcon.TYPE_CELL
                    Cursor.CROSSHAIR -> PointerIcon.TYPE_CROSSHAIR
                    Cursor.TEXT -> PointerIcon.TYPE_TEXT
                    Cursor.VERTICAL_TEXT -> PointerIcon.TYPE_VERTICAL_TEXT
                    Cursor.ALIAS -> PointerIcon.TYPE_ALIAS
                    Cursor.COPY -> PointerIcon.TYPE_COPY
                    Cursor.NO_DROP,
                    Cursor.NOT_ALLOWED -> PointerIcon.TYPE_NO_DROP
                    Cursor.GRAB -> PointerIcon.TYPE_GRAB
                    Cursor.GRABBING -> PointerIcon.TYPE_GRABBING
                    Cursor.MOVE,
                    Cursor.SCROLL_ALL -> PointerIcon.TYPE_ALL_SCROLL
                    Cursor.N_RESIZE,
                    Cursor.S_RESIZE,
                    Cursor.NS_RESIZE,
                    Cursor.ROW_SIZE -> PointerIcon.TYPE_VERTICAL_DOUBLE_ARROW
                    Cursor.E_RESIZE,
                    Cursor.W_RESIZE,
                    Cursor.EW_RESIZE,
                    Cursor.COLUMN_SIZE -> PointerIcon.TYPE_HORIZONTAL_DOUBLE_ARROW
                    Cursor.NE_RESIZE,
                    Cursor.SW_RESIZE,
                    Cursor.NESW_RESIZE -> PointerIcon.TYPE_TOP_RIGHT_DIAGONAL_DOUBLE_ARROW
                    Cursor.NW_RESIZE,
                    Cursor.SE_RESIZE,
                    Cursor.NWSE_RESIZE -> PointerIcon.TYPE_TOP_LEFT_DIAGONAL_DOUBLE_ARROW
                    Cursor.ZOOM_IN -> PointerIcon.TYPE_ZOOM_IN
                    Cursor.ZOOM_OUT -> PointerIcon.TYPE_ZOOM_OUT
                })
            }
        }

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

    init {
        PointerInputController(this, pointersList)
        KeyboardInputController(this)
        ViewEventController(this)
    }

    override fun setSize(width: Float, height: Float) {
        val params = view.layoutParams ?: return
        val newWidth = (width * dpi).roundToInt().coerceAtLeast(0)
        val newHeight = (height * dpi).roundToInt().coerceAtLeast(0)
        if (params.width == newWidth && params.height == newHeight) return

        params.width = newWidth
        params.height = newHeight
        view.layoutParams = params
    }

    override fun setMinSize(width: Float, height: Float) {
        minWidth = width
        minHeight = height
    }

    override fun setMaxSize(width: Float, height: Float) {
        maxWidth = width
        maxHeight = height
    }

    override fun requestFocus() {
        view.requestFocus()
    }
}