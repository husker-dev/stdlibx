package com.huskerdev.stdlibx.graphics

open class PixelFormat(
    open val msaa: Int                = 0,
    open val redBits: Int             = 8,
    open val greenBits: Int           = 8,
    open val blueBits: Int            = 8,
    open val alphaBits: Int           = 8,
    open val depthBits: Int           = 24,
    open val stencilBits: Int         = 8,
    open val transparency: Boolean    = false
)