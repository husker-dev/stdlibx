package com.huskerdev.stdlibx.graphics

interface GraphicsRenderer {
    fun init(api: GraphicsApi)
    fun paint(api: GraphicsApi, width: Int, height: Int)
    fun destroy(api: GraphicsApi)
}