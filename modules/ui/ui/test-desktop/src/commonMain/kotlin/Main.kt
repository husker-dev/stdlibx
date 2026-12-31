import com.huskerdev.stdlibx.ui.input.Cursor
import com.huskerdev.stdlibx.ui.desktop.DesktopApplication
import com.huskerdev.stdlibx.ui.desktop.DesktopWindow

fun main() = DesktopApplication.runApplicationLoop {
    DesktopWindow().apply {
        title = "Title"
        cursor = Cursor.DEFAULT

        onPointerDown += {
            cursor = Cursor.entries[(cursor.ordinal + 1) % Cursor.entries.size]
            title = cursor.name
        }
        onClosed += {
            DesktopApplication.cancelApplicationLoop()
        }
        onPointerMove += {
            println(it.pointer)
        }
        visible = true
    }
}