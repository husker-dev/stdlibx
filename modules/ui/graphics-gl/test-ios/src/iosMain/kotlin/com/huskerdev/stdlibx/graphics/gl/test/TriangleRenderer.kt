@file:OptIn(ExperimentalForeignApi::class)

package com.huskerdev.stdlibx.graphics.gl.test

import com.huskerdev.stdlibx.graphics.GraphicsApi
import com.huskerdev.stdlibx.graphics.GraphicsRenderer
import kotlinx.cinterop.*
import platform.gles3.*

internal class TriangleRenderer : GraphicsRenderer {
    private var program = 0u

    override fun init(api: GraphicsApi) {
        program = glCreateProgram()
        check(program != 0u) { "glCreateProgram failed" }

        try {
            attachShader(GL_VERTEX_SHADER, """
                out vec3 color;
                void main() {
                    const vec2 positions[3] = vec2[3](
                        vec2(-0.75, -0.65), vec2(0.75, -0.65), vec2(0.0, 0.75)
                    );
                    const vec3 colors[3] = vec3[3](
                        vec3(1.0, 0.2, 0.1), vec3(0.1, 1.0, 0.3), vec3(0.2, 0.4, 1.0)
                    );
                    gl_Position = vec4(positions[gl_VertexID], 0.0, 1.0);
                    color = colors[gl_VertexID];
                }
            """)
            attachShader(GL_FRAGMENT_SHADER, """
                in vec3 color;
                out vec4 fragColor;
                void main() { fragColor = vec4(color, 1.0); }
            """)
            glLinkProgram(program)

            memScoped {
                val linked = alloc<IntVar>()
                glGetProgramiv(program, GL_LINK_STATUS.toUInt(), linked.ptr)
                check(linked.value != 0) {
                    val log = allocArray<ByteVar>(2048)
                    glGetProgramInfoLog(program, 2048, null, log)
                    "Program link failed: ${log.toKString()}"
                }
            }
        } catch (e: Throwable) {
            destroy(api)
            throw e
        }
    }

    private fun attachShader(type: Int, source: String) = memScoped {
        val shader = glCreateShader(type.toUInt())
        check(shader != 0u) { "glCreateShader failed" }
        try {
            val text = alloc<CPointerVar<ByteVar>>()
            text.value = ("#version 300 es\nprecision highp float;\n" + source.trimIndent()).cstr.ptr
            glShaderSource(shader, 1, text.ptr, null)
            glCompileShader(shader)

            val compiled = alloc<IntVar>()
            glGetShaderiv(shader, GL_COMPILE_STATUS.toUInt(), compiled.ptr)
            check(compiled.value != 0) {
                val log = allocArray<ByteVar>(2048)
                glGetShaderInfoLog(shader, 2048, null, log)
                "Shader compilation failed: ${log.toKString()}"
            }
            glAttachShader(program, shader)
        } finally {
            glDeleteShader(shader)
        }
    }

    override fun paint(api: GraphicsApi, width: Int, height: Int) = memScoped {
        val previous = alloc<IntVar>()
        glGetIntegerv(GL_CURRENT_PROGRAM.toUInt(), previous.ptr)
        glViewport(0, 0, width, height)
        glClearColor(0.05f, 0.07f, 0.12f, 1f)
        glClear(GL_COLOR_BUFFER_BIT.toUInt())
        glUseProgram(program)
        glDrawArrays(GL_TRIANGLES.toUInt(), 0, 3)
        glUseProgram(previous.value.toUInt())
    }

    override fun destroy(api: GraphicsApi) {
        glDeleteProgram(program)
        program = 0u
    }
}
