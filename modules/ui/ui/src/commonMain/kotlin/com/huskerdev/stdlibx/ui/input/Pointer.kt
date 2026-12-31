package com.huskerdev.stdlibx.ui.input

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

const val BUTTON_PRIMARY = 0
const val BUTTON_SECONDARY = 1
const val BUTTON_TERTIARY = 2
const val BUTTON_BACK = 3
const val BUTTON_FORWARD = 4
const val BUTTON_STYLUS_PRIMARY = 5
const val BUTTON_STYLUS_SECONDARY = 6

enum class PointerType {
    MOUSE,
    TOUCH,
    PEN,
    ERASER
}

class Pointer(
    val id: Int,
    var deviceId: Int,
    val type: PointerType,
    var x: Float,
    var y: Float
) {
    private val pressedButtonsList = MutableStateFlow<Set<Int>>(emptySet())

    val pressedButtons: Set<Int>
        get() = pressedButtonsList.value

    var altitudeAngle: Float = 0f
    var azimuthAngle: Float = 0f
    var tiltX: Float = 0f
    var tiltY: Float = 0f
    var pressure: Float = 0f
    var twist: Float = 0f
    var distance: Float = 0f
    var width: Float = 1f
    var height: Float = 1f

    fun move(x: Float, y: Float) {
        this.x = x
        this.y = y
    }

    fun buttonDown(button: Int) =
        pressedButtonsList.update { it + button }

    fun buttonUp(button: Int) =
        pressedButtonsList.update { it - button }

    override fun toString(): String = buildString {
        append("Pointer(id=$id,type=$type,x=$x,y=$y")
        if(altitudeAngle != 0f)
            append(",altitudeAngle=$altitudeAngle")
        if(azimuthAngle != 0f)
            append(",azimuthAngle=$azimuthAngle")
        if(tiltX != 0f)
            append(",tiltX=$tiltX")
        if(tiltY != 0f)
            append(",tiltX=$tiltY")
        if(pressure != 0f)
            append(",pressure=$pressure")
        if(twist != 0f)
            append(",twist=$twist")
        if(distance != 0f)
            append(",distance=$distance")
        if(width != 1f)
            append(",width=$width")
        if(height != 1f)
            append(",height=$height")
        append(")")
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        return other != null &&
                this::class == other::class &&
                id == (other as Pointer).id
    }

    override fun hashCode(): Int = id
}