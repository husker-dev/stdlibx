package com.huskerdev.stdlibx.graphics.gl.test

import android.app.Activity
import android.os.Bundle
import com.huskerdev.stdlibx.graphics.gl.GLGraphicsApi
import com.huskerdev.stdlibx.graphics.gl.GLGraphicsConfiguration
import com.huskerdev.stdlibx.ui.android.AndroidSurfaceViewElement

class MainActivity : Activity() {
    private lateinit var element: AndroidSurfaceViewElement

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        element = AndroidSurfaceViewElement(this)
        GLGraphicsApi.installOn(
            element = element,
            renderer = TriangleRenderer(),
            configuration = GLGraphicsConfiguration(majorVersion = 3, minorVersion = 0)
        )
        setContentView(element.view)
    }

    override fun onDestroy() {
        element.api?.dispatchDestroy()
        super.onDestroy()
    }
}
