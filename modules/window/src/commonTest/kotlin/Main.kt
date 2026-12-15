import com.huskerdev.stdlibx.window.*
import kotlin.test.Test

class Main {

    @Test
    fun test() {
        Window().apply {
            title = "Title"
            cursor = Cursor.HAND

            onPointerDown += {
                cursor = Cursor.entries[(cursor.ordinal + 1) % Cursor.entries.size]
                title = cursor.name
            }
            onClosed += {
                Window.cancelApplicationLoop()
            }
            visible = true
        }
        Window.runApplicationLoop()
    }
}
