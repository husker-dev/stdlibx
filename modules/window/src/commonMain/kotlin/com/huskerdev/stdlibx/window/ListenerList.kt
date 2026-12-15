package com.huskerdev.stdlibx.window

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

class ListenerList<T> {
    private val list = MutableStateFlow<List<T>>(emptyList())

    operator fun plusAssign(listener: T) {
        list.update { it + listener }
    }

    operator fun minusAssign(listener: T) {
        list.update { it - listener }
    }

    val value: List<T>
        get() = list.value
}