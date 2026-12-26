package com.huskerdev.stdlibx.graphics.gl

import com.huskerdev.stdlibx.graphics.PixelFormat

class GLPixelFormat(
    msaa: Int                    = 0,
    redBits: Int                 = 8,
    greenBits: Int               = 8,
    blueBits: Int                = 8,
    alphaBits: Int               = 8,
    depthBits: Int               = 24,
    stencilBits: Int             = 8,
    transparency: Boolean        = false,
    val doubleBuffering: Boolean = true,
): PixelFormat(msaa, redBits, greenBits, blueBits, alphaBits, depthBits, stencilBits, transparency) {

    constructor(pixelFormat: PixelFormat): this(
        msaa = pixelFormat.msaa,
        redBits = pixelFormat.redBits,
        greenBits = pixelFormat.greenBits,
        blueBits = pixelFormat.blueBits,
        alphaBits = pixelFormat.alphaBits,
        depthBits = pixelFormat.depthBits,
        stencilBits = pixelFormat.stencilBits,
        transparency = pixelFormat.transparency,
        doubleBuffering = (pixelFormat as? GLPixelFormat)?.doubleBuffering ?: true,
    )
}