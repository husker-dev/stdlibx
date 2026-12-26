package com.huskerdev.stdlibx.graphics.gl

import android.os.Handler
import android.os.HandlerThread
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean

/** One worker per GLGraphicsApi. Never wait for the UI thread inside a renderer. */
internal class GLRenderThread(
    private val detach: () -> Unit,
    private val paint: (Int, Int) -> Unit,
    private val release: () -> Unit
) : HandlerThread("Stdlibx GL") {
    private val handler: Handler
    private val pending = AtomicBoolean()

    @Volatile private var stopped = false
    @Volatile private var size = 0 to 0

    init {
        start()
        handler = Handler(looper)
    }

    fun resize(width: Int, height: Int) {
        size = width to height
    }

    fun detachSurface() {
        resize(0, 0)

        val done = CountDownLatch(1)
        val posted = handler.post {
            try {
                detach()
            } finally {
                done.countDown()
            }
        }
        if (!posted)
            return

        // The GL thread must stop using the window before surfaceDestroyed returns.
        awaitCompletion { done.await() }
    }

    private fun awaitCompletion(wait: () -> Unit) {
        var interrupted = false
        while (true) {
            try {
                wait()
                break
            } catch (_: InterruptedException) {
                interrupted = true
            }
        }
        if (interrupted)
            currentThread().interrupt()
    }

    fun requestFrame() {
        if (stopped || !pending.compareAndSet(false, true))
            return

        handler.post {
            pending.set(false)
            if (!stopped) {
                val [width, height] = size
                paint(width, height)
            }
        }
    }

    override fun run() {
        try {
            super.run()
        } finally {
            release()
        }
    }

    fun shutdown() {
        stopped = true
        quit()
        awaitCompletion { join() }
    }
}
