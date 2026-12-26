package com.huskerdev.stdlibx.ui.android

import com.huskerdev.stdlibx.graphics.GraphicsUIElement
import com.huskerdev.stdlibx.ui.UIElement

expect interface AndroidViewElement: UIElement

expect interface AndroidSurfaceViewElement: AndroidViewElement, GraphicsUIElement