@file:OptIn(ExperimentalAtomicApi::class)

package com.huskerdev.stdlibx.ui.desktop

import com.huskerdev.stdlibx.ui.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi

actual object DesktopApplication: Application {

    init {
        loadLibStdlibxwindowSync()
        initApplication()
    }

    private val applicationIsRunning = AtomicBoolean(false)
    internal val activeWindows = MutableStateFlow<List<Window>>(emptyList())

    actual val windows: List<Window>
        get() = activeWindows.value

    internal val windowHandleType: WindowHandleType
        get() = getWindowType()

    private val tasks = Channel<() -> Unit>(Channel.UNLIMITED)
    private val wakeupPending = AtomicBoolean(false)

    override fun invokeOnApplicationThread(block: () -> Unit) {
        // TODO: Make ThreadLocal thread checker flag
        tasks.trySend(block).getOrThrow()

        if (wakeupPending.compareAndSet(expectedValue = false, newValue = true))
            postEmptyMessage()
    }

    override fun invokeLater(block: () -> Unit) {
        tasks.trySend(block).getOrThrow()

        if (wakeupPending.compareAndSet(expectedValue = false, newValue = true))
            postEmptyMessage()
    }

    actual fun runApplicationLoop(init: () -> Unit) {
        if(!applicationIsRunning.compareAndSet(expectedValue = false, newValue = true))
            return

        runOnEventCompatibleThread {
            try {
                init()
                while (applicationIsRunning.load()) {
                    if (!waitMessage(-1))
                        break

                    wakeupPending.store(false)
                    while (true) {
                        tasks.tryReceive().getOrNull()?.invoke() ?: break
                    }
                }
            } finally {
                applicationIsRunning.store(false)
            }
        }
    }

    actual fun cancelApplicationLoop() {
        if(!applicationIsRunning.compareAndSet(expectedValue = true, newValue = false))
            return
        postEmptyMessage()
    }
}