package com.huskerdev.stdlibx.ui.android

import com.huskerdev.stdlibx.graphics.GraphicsUIElement
import com.huskerdev.stdlibx.ui.UIElement

actual interface AndroidViewElement : UIElement

actual interface AndroidSurfaceViewElement : AndroidViewElement,
    GraphicsUIElement