package com.huskerdev.stdlibx.ui.desktop

import com.huskerdev.stdlibx.graphics.GraphicsUIElement
import com.huskerdev.stdlibx.ui.Window

actual interface DesktopWindow : Window, GraphicsUIElement {
    actual val handles: LongArray
}
