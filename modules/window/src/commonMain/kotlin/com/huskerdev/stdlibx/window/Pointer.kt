package com.huskerdev.stdlibx.window

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

const val MOUSE_BUTTON_LEFT = 0
const val MOUSE_BUTTON_RIGHT = 1
const val MOUSE_BUTTON_MIDDLE = 2
const val MOUSE_BUTTON_BACK = 3
const val MOUSE_BUTTON_FORWARD = 4

class Pointer(
    val id: Int,
    val type: PointerType,
    var x: Float,
    var y: Float
) {
    private val pressedButtonsList = MutableStateFlow<Set<Int>>(emptySet())

    val pressedButtons: Set<Int>
        get() = pressedButtonsList.value

    fun move(x: Float, y: Float) {
        this.x = x
        this.y = y
    }

    fun buttonDown(button: Int) =
        pressedButtonsList.update { it + button }

    fun buttonUp(button: Int) =
        pressedButtonsList.update { it - button }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        return other != null &&
                this::class == other::class &&
                id == (other as Pointer).id
    }

    override fun hashCode(): Int = id
}