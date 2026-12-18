package com.huskerdev.stdlibx.display

import kotlin.math.roundToInt

private fun DisplayDesc.toDisplay(): Display {
    var i = 0
    fun nextInt() = info[i++].toInt()
    fun nextDouble() = info[i++]

    return Display(
        id = id,
        systemName = name,
        x = nextDouble(),
        y = nextDouble(),
        width = nextDouble(),
        height = nextDouble(),
        dpi = nextDouble(),
        frequency = nextDouble(),
        bits = nextInt(),
        currentMode = DisplayMode(
            width = nextDouble(),
            height = nextDouble(),
            bits = nextInt(),
            frequency = nextDouble().roundToInt()
        ),
        availableModes = List(nextInt()) {
            DisplayMode(
                width = nextDouble(),
                height = nextDouble(),
                bits = nextInt(),
                frequency = nextDouble().roundToInt()
            )
        }.toSet(),
        edid = edid?.let(::EDID)
    )
}

data class Display(
    val id: String,
    val systemName: String,
    val x: Double,
    val y: Double,
    val width: Double,
    val height: Double,
    val dpi: Double,
    val frequency: Double,
    val bits: Int,
    val currentMode: DisplayMode,
    val availableModes: Set<DisplayMode>,
    val edid: EDID?
) {
    val pixelsX: Int  = (dpi * x).roundToInt()

    val pixelsY: Int = (dpi * y).roundToInt()

    val pixelsWidth: Int = (dpi * width).roundToInt()

    val pixelsHeight: Int = (dpi * height).roundToInt()

    companion object {
        init {
            loadLibStdlibxdisplaySync()
            init()
        }

        val primary: Display
            get() = getPrimaryDisplay().toDisplay()

        val all: List<Display>
            get() = getDisplays().map(DisplayDesc::toDisplay)

        private val listeners = arrayListOf<() -> Unit>()

        fun subscribeOnChanged(onChanged: () -> Unit) {
            listeners += onChanged
            if(listeners.size == 1) {
                subscribe {
                    listeners.toList().forEach {
                        try {
                            it()
                        } catch (_: Throwable) { }
                    }
                }
            }
        }

        fun unsubscribeOnChanged(onChanged: () -> Unit) {
            if(listeners.remove(onChanged) && listeners.isEmpty())
                unsubscribe()
        }
    }
}

data class DisplayMode(
    val width: Double,
    val height: Double,
    val bits: Int,
    val frequency: Int
) {
    override fun toString(): String =
        "$width x $height, $bits bit, $frequency hz"
}
