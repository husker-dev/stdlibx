package com.huskerdev.stdlibx.graphics

interface GraphicsDevice {
    val api: GraphicsApi.Companion
    val handle: Long
    val name: String
}