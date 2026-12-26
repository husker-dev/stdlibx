@file:OptIn(ExperimentalForeignApi::class)

package com.huskerdev.stdlibx.graphics.gl

import com.huskerdev.stdlibx.ui.uikit.UIKitViewElement
import kotlinx.cinterop.*
import platform.EAGL.*
import platform.QuartzCore.CAEAGLLayer
import platform.QuartzCore.CATransaction
import platform.gles2.glRenderbufferStorageMultisampleAPPLE
import platform.gles2.glResolveMultisampleFramebufferAPPLE
import platform.gles3.*

internal class GLDrawable(
    private val element: UIKitViewElement,
    private val format: GLPixelFormat
) {
    private val layer = CAEAGLLayer()
    private var buffers: GLFramebuffer? = null
    private var width = 0
    private var height = 0
    private var scale = 0f

    init {
        if (!format.doubleBuffering)
            throw GLContextCreationException("Single-buffered EAGL layers are unsupported")
        if (listOf(format.redBits, format.greenBits, format.blueBits, format.alphaBits).any { it !in 0..8 } ||
            format.depthBits !in 0..24 || format.stencilBits !in 0..8 || format.msaa < 0)
            throw GLContextCreationException("Unsupported EAGL pixel format")

        layer.opaque = !format.transparency
        layer.drawableProperties = mapOf(kEAGLDrawablePropertyColorFormat to kEAGLColorFormatRGBA8)
        element.view.layer.insertSublayer(layer, atIndex = 0u)
        updateSize()
    }

    fun needsResize() =
        width != element.pixelsWidth || height != element.pixelsHeight || scale != element.dpi

    fun updateSize() {
        width = element.pixelsWidth
        height = element.pixelsHeight
        scale = element.dpi
        CATransaction.begin()
        try {
            CATransaction.setDisableActions(true)
            layer.contentsScale = scale.toDouble()
            layer.frame = element.view.bounds
        } finally {
            CATransaction.commit()
        }
    }

    fun bind(context: platform.EAGL.EAGLContext): GLFramebuffer? {
        if (width <= 0 || height <= 0) return null
        val target = buffers ?: GLFramebuffer().also {
            try {
                if (!it.allocate(context, layer, format)) {
                    it.close()
                    return null
                }
                buffers = it
            } catch (e: Throwable) {
                it.close()
                throw e
            }
        }
        target.bind()
        return target
    }

    fun discard() {
        buffers?.close()
        buffers = null
    }

    fun detach() {
        layer.removeFromSuperlayer()
    }

    fun close() {
        discard()
        detach()
    }
}

internal class GLFramebuffer {
    private var framebuffer = 0u
    private var color = 0u
    private var multisample = 0u
    private var multisampleColor = 0u
    private var depthStencil = 0u
    private var es3 = false

    var width = 0
        private set
    var height = 0
        private set

    private fun newFramebuffer(): UInt = memScoped {
        val id = alloc<UIntVar>()
        glGenFramebuffers(1, id.ptr)
        glBindFramebuffer(GL_FRAMEBUFFER.toUInt(), id.value)
        id.value
    }

    private fun newRenderbuffer(): UInt = memScoped {
        val id = alloc<UIntVar>()
        glGenRenderbuffers(1, id.ptr)
        glBindRenderbuffer(GL_RENDERBUFFER.toUInt(), id.value)
        id.value
    }

    private fun attach(point: Int, buffer: UInt) {
        glFramebufferRenderbuffer(GL_FRAMEBUFFER.toUInt(), point.toUInt(), GL_RENDERBUFFER.toUInt(), buffer)
    }

    private fun storage(samples: Int, format: Int) {
        val target = GL_RENDERBUFFER.toUInt()
        when {
            samples <= 1 -> glRenderbufferStorage(target, format.toUInt(), width, height)
            es3 -> glRenderbufferStorageMultisample(target, samples, format.toUInt(), width, height)
            else -> glRenderbufferStorageMultisampleAPPLE(target, samples, format.toUInt(), width, height)
        }
    }

    private fun checkComplete() {
        val status = glCheckFramebufferStatus(GL_FRAMEBUFFER.toUInt())
        check(status == GL_FRAMEBUFFER_COMPLETE.toUInt()) { "Incomplete EAGL framebuffer: 0x${status.toString(16)}" }
    }

    fun allocate(context: platform.EAGL.EAGLContext, layer: CAEAGLLayer, format: GLPixelFormat) = memScoped {
        es3 = context.API == kEAGLRenderingAPIOpenGLES3
        framebuffer = newFramebuffer()
        color = newRenderbuffer()
        if (!context.renderbufferStorage(GL_RENDERBUFFER.toULong(), layer))
            return@memScoped false

        val size = alloc<IntVar>()
        glGetRenderbufferParameteriv(GL_RENDERBUFFER.toUInt(), GL_RENDERBUFFER_WIDTH.toUInt(), size.ptr)
        width = size.value
        glGetRenderbufferParameteriv(GL_RENDERBUFFER.toUInt(), GL_RENDERBUFFER_HEIGHT.toUInt(), size.ptr)
        height = size.value
        attach(GL_COLOR_ATTACHMENT0, color)
        checkComplete()

        if (format.msaa > 1) {
            multisample = newFramebuffer()
            multisampleColor = newRenderbuffer()
            storage(format.msaa, GL_RGBA8)
            attach(GL_COLOR_ATTACHMENT0, multisampleColor)
        }
        if (format.depthBits > 0 || format.stencilBits > 0) {
            depthStencil = newRenderbuffer()
            val depthFormat = when {
                format.depthBits == 0 -> GL_STENCIL_INDEX8
                format.stencilBits > 0 -> GL_DEPTH24_STENCIL8
                format.depthBits > 16 -> GL_DEPTH_COMPONENT24
                else -> GL_DEPTH_COMPONENT16
            }
            storage(format.msaa, depthFormat)
            if (format.depthBits > 0)
                attach(GL_DEPTH_ATTACHMENT, depthStencil)
            if (format.stencilBits > 0)
                attach(GL_STENCIL_ATTACHMENT, depthStencil)
        }
        checkComplete()
        true
    }

    fun bind() {
        glBindFramebuffer(GL_FRAMEBUFFER.toUInt(), if (multisample != 0u) multisample else framebuffer)
    }

    fun present(context: platform.EAGL.EAGLContext): Boolean {
        if (multisample != 0u) {
            glBindFramebuffer(GL_READ_FRAMEBUFFER.toUInt(), multisample)
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER.toUInt(), framebuffer)

            if (es3) {
                val scissor = glIsEnabled(GL_SCISSOR_TEST.toUInt()).toInt() != 0
                if (scissor)
                    glDisable(GL_SCISSOR_TEST.toUInt())
                glBlitFramebuffer(
                    0, 0, width, height, 0, 0, width, height,
                    GL_COLOR_BUFFER_BIT.toUInt(), GL_NEAREST.toUInt()
                )
                if (scissor)
                    glEnable(GL_SCISSOR_TEST.toUInt())
            } else glResolveMultisampleFramebufferAPPLE()
        }
        glBindRenderbuffer(GL_RENDERBUFFER.toUInt(), color)
        return context.presentRenderbuffer(GL_RENDERBUFFER.toULong())
    }

    fun close() = memScoped {
        val id = alloc<UIntVar>()
        for (buffer in listOf(framebuffer, multisample)) {
            id.value = buffer
            if (buffer != 0u) glDeleteFramebuffers(1, id.ptr)
        }
        for (buffer in listOf(color, multisampleColor, depthStencil)) {
            id.value = buffer
            if (buffer != 0u) glDeleteRenderbuffers(1, id.ptr)
        }
    }
}
