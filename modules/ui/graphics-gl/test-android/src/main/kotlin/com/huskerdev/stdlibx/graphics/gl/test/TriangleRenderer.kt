package com.huskerdev.stdlibx.graphics.gl.test

import android.opengl.GLES30.*
import com.huskerdev.stdlibx.graphics.GraphicsApi
import com.huskerdev.stdlibx.graphics.GraphicsRenderer

internal class TriangleRenderer : GraphicsRenderer {
    private var program = 0
    private val vao = IntArray(1)
    private val background = floatArrayOf(0.05f, 0.07f, 0.12f, 1f)
    private val previous = IntArray(2)

    override fun init(api: GraphicsApi) {
        program = glCreateProgram()
        check(program != 0) { "glCreateProgram failed" }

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

            val linked = IntArray(1)
            glGetProgramiv(program, GL_LINK_STATUS, linked, 0)
            check(linked[0] != 0) { glGetProgramInfoLog(program) }

            glGenVertexArrays(1, vao, 0)
            check(vao[0] != 0) { "glGenVertexArrays failed" }
        } catch (e: Throwable) {
            destroy(api)
            throw e
        }
    }

    private fun attachShader(type: Int, source: String) {
        val shader = glCreateShader(type)
        check(shader != 0) { "glCreateShader failed" }
        try {
            glShaderSource(shader, "#version 300 es\nprecision highp float;\n" + source.trimIndent())
            glCompileShader(shader)

            val compiled = IntArray(1)
            glGetShaderiv(shader, GL_COMPILE_STATUS, compiled, 0)
            check(compiled[0] != 0) { glGetShaderInfoLog(shader) }
            glAttachShader(program, shader)
        } finally {
            glDeleteShader(shader)
        }
    }

    override fun paint(api: GraphicsApi, width: Int, height: Int) {
        glGetIntegerv(GL_CURRENT_PROGRAM, previous, 0)
        glGetIntegerv(GL_VERTEX_ARRAY_BINDING, previous, 1)
        glViewport(0, 0, width, height)
        glBindVertexArray(vao[0])
        glUseProgram(program)
        glClearBufferfv(GL_COLOR, 0, background, 0)
        glDrawArrays(GL_TRIANGLES, 0, 3)
        glUseProgram(previous[0])
        glBindVertexArray(previous[1])
    }

    override fun destroy(api: GraphicsApi) {
        glDeleteVertexArrays(1, vao, 0)
        glDeleteProgram(program)
        vao[0] = 0
        program = 0
    }
}
