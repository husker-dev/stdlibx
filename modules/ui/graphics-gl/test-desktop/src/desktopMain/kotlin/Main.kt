import com.huskerdev.stdlibx.graphics.*
import com.huskerdev.stdlibx.graphics.gl.*
import com.huskerdev.stdlibx.graphics.gl.test.*
import com.huskerdev.stdlibx.ui.desktop.DesktopApplication
import com.huskerdev.stdlibx.ui.input.Cursor
import com.huskerdev.stdlibx.ui.desktop.DesktopWindow

fun main() = DesktopApplication.runApplicationLoop {

    val window = DesktopWindow().apply {
        title = "Title"
        cursor = Cursor.POINTER
        onClosed += {
            DesktopApplication.cancelApplicationLoop()
        }
    }

    val renderer = object: GraphicsRenderer {
        override fun init(api: GraphicsApi) {
            println((api as GLGraphicsApi).context)
            loadLibStdlibxgraphicsglTestSync()
            initExampleGlScene()
        }
        override fun paint(api: GraphicsApi, width: Int, height: Int) {
            renderExampleGlScene(window.pixelsWidth, window.pixelsHeight)
        }
        override fun destroy(api: GraphicsApi) {
            destroyExampleGlScene()
        }
    }

    GLGraphicsApi.installOn(
        element = window,
        renderer = renderer,
        configuration = GLGraphicsConfiguration(
            pixelFormat = GLPixelFormat(
                msaa = 8
            )
        ))

    println("devices: ")
    GLGraphicsApi.devices.forEach {
        println(" - $it")
    }

    window.visible = true
}