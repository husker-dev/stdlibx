package com.huskerdev.stdlibx.graphics.gl

import com.huskerdev.stdlibx.graphics.GraphicsDevice

data class GLGraphicsDevice(
    override val handle: Long,
    override val name: String
): GraphicsDevice {
    override val api = GLGraphicsApi.Companion
}