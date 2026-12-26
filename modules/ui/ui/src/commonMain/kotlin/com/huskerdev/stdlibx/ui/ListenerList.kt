package com.huskerdev.stdlibx.ui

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

    fun invokeEach(action: (T) -> Unit) {
        list.value.forEach {
            try {
                action(it)
            } catch (e: Throwable) {
                e.printStackTrace()
            }
        }
    }
}