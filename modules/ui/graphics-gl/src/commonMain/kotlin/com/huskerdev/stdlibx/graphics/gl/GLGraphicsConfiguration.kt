package com.huskerdev.stdlibx.graphics.gl

import com.huskerdev.stdlibx.graphics.*

class GLGraphicsConfiguration(
    override val pixelFormat: GLPixelFormat = GLPixelFormat(),
    device: GraphicsDevice? = null,
    val shareWith: GLContext? = null,
    val profile: GLProfile = GLProfile.CORE,
    val majorVersion: Int = -1,
    val minorVersion: Int = -1,
    val debug: Boolean = false
): GraphicsConfiguration(pixelFormat, device) {

    constructor(configuration: GraphicsConfiguration): this(
        pixelFormat = GLPixelFormat(configuration.pixelFormat),
        device = configuration.device,
        shareWith = (configuration as? GLGraphicsConfiguration)?.shareWith,
        profile = (configuration as? GLGraphicsConfiguration)?.profile ?: GLProfile.CORE,
        majorVersion = (configuration as? GLGraphicsConfiguration)?.majorVersion ?: -1,
        minorVersion = (configuration as? GLGraphicsConfiguration)?.minorVersion ?: -1,
        debug = (configuration as? GLGraphicsConfiguration)?.debug ?: false,
    )
}