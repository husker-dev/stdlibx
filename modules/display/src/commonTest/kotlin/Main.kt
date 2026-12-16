import com.huskerdev.stdlibx.display.*
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class Main {
    @Test
    fun test() = runTest {
        fun printInfo(display: Display) {
            println("===== ${display.id} =======")
            println("- system name: ${display.systemName}")
            println("- size: [${display.width}, ${display.height}]")
            println("- position: [${display.x}, ${display.y}]")
            println("- frequency: ${display.frequency}")
            println("- dpi: ${display.dpi}")
            println("- bits: ${display.bits}")
            println("- mode: ")

            val currentMode = display.currentMode
            println("- current mode: $currentMode")

            println("- available modes:")
            display.availableModes.forEach {
                val isCurrent = if(currentMode == it) " (current)" else ""
                println("\t- $it$isCurrent")
            }

            val edid = display.edid
            if(edid != null) {
                println("- edid:")
                println("\t- name: ${edid.name}")
                println("\t- size (mm): ${edid.mmWidth} x ${edid.mmHeight}")
                println("\t- manufacturer id: ${edid.manufacturerId}")
                println("\t- manufacture date: ${edid.manufactureDate}")
                println("\t- product id: ${edid.productId}")
                println("\t- serial number: ${edid.serialNumber}")
                println("\t- video interface: ${edid.videoInterface}")
                println("\t- digital: ${edid.isDigital}")
                println("\t- EDID version: ${edid.version}")
            }
        }

        Display.init()
        Display.all.forEach(::printInfo)
    }
}