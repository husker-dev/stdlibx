#include "scene.h"
#include "gl_loader.h"
#include <string.h>

enum {
    GL_VERSION = 0x1F02,
    GL_VERTEX_SHADER = 0x8B31,
    GL_FRAGMENT_SHADER = 0x8B30,
    GL_COMPILE_STATUS = 0x8B81,
    GL_LINK_STATUS = 0x8B82,
    GL_CURRENT_PROGRAM = 0x8B8D,
    GL_VERTEX_ARRAY_BINDING = 0x85B5,
    GL_COLOR = 0x1800,
    GL_TRIANGLES = 0x0004
};

static const char vertex_shader[] =
    "out vec3 color;\n"
    "void main() {\n"
    "    const vec2 positions[3] = vec2[3](vec2(-0.75, -0.65), vec2(0.75, -0.65), vec2(0.0, 0.75));\n"
    "    const vec3 colors[3] = vec3[3](vec3(1.0, 0.2, 0.1), vec3(0.1, 1.0, 0.3), vec3(0.2, 0.4, 1.0));\n"
    "    gl_Position = vec4(positions[gl_VertexID], 0.0, 1.0);\n"
    "    color = colors[gl_VertexID];\n"
    "}\n";

static const char fragment_shader[] =
    "in vec3 color;\n"
    "out vec4 fragColor;\n"
    "void main() { fragColor = vec4(color, 1.0); }\n";

static int attach_shader(const GL *gl, unsigned program, unsigned type,
                         const char *header, const char *source) {
    const unsigned shader = gl->CreateShader(type);
    if (!shader)
        return 0;

    const char *parts[] = {header, source};
    gl->ShaderSource(shader, 2, parts, NULL);
    gl->CompileShader(shader);

    int compiled = 0;
    gl->GetShaderiv(shader, GL_COMPILE_STATUS, &compiled);
    if (compiled) {
        gl->AttachShader(program, shader);
    } else {
        char log[1024] = {0};
        gl->GetShaderInfoLog(shader, sizeof(log), NULL, log);
        fprintf(stderr, "Example scene: %s shader compilation failed: %s\n",
                type == GL_VERTEX_SHADER ? "vertex" : "fragment", log);
    }
    gl->DeleteShader(shader);
    return compiled;
}

static unsigned create_program(const GL *gl, const char *header) {
    const unsigned program = gl->CreateProgram();
    if (!program)
        return 0;

    if (attach_shader(gl, program, GL_VERTEX_SHADER, header, vertex_shader) &&
        attach_shader(gl, program, GL_FRAGMENT_SHADER, header, fragment_shader)) {
        gl->LinkProgram(program);
        int linked = 0;
        gl->GetProgramiv(program, GL_LINK_STATUS, &linked);
        if (linked)
            return program;

        char log[1024] = {0};
        gl->GetProgramInfoLog(program, sizeof(log), NULL, log);
        fprintf(stderr, "Example scene: program link failed: %s\n", log);
    }
    gl->DeleteProgram(program);
    return 0;
}

// One example scene at a time. Keep the same context current for all three calls.
typedef struct {
    GLLoader loader;
    GL gl;
    unsigned program;
    unsigned vao;
} ExampleScene;

static ExampleScene scene;

void destroy_example_gl_scene(void) {
    if (scene.vao)
        scene.gl.DeleteVertexArrays(1, &scene.vao);
    if (scene.program)
        scene.gl.DeleteProgram(scene.program);
    close_gl(&scene.loader);
    scene = (ExampleScene){0};
}

void init_example_gl_scene(void) {
    if (scene.vao)
        return;

    scene.loader = open_gl();
    if (!load_gl(&scene.loader, &scene.gl))
        goto fail;

    const char *version = (const char *)scene.gl.GetString(GL_VERSION);
    if (!version)
        goto fail;

    const char *header = strncmp(version, "OpenGL ES", 9) == 0
        ? "#version 300 es\nprecision highp float;\n"
        : "#version 150\n";
    scene.program = create_program(&scene.gl, header);
    if (!scene.program)
        goto fail;

    // Core profile requires a VAO even when vertices come from gl_VertexID.
    scene.gl.GenVertexArrays(1, &scene.vao);
    if (scene.vao)
        return;

fail:
    destroy_example_gl_scene();
}

void render_example_gl_scene(int32_t width, int32_t height) {
    if (!scene.vao)
        return;

    const GL *gl = &scene.gl;
    int previous_program = 0, previous_vao = 0;
    gl->GetIntegerv(GL_CURRENT_PROGRAM, &previous_program);
    gl->GetIntegerv(GL_VERTEX_ARRAY_BINDING, &previous_vao);

    gl->Viewport(0, 0, width, height);
    gl->BindVertexArray(scene.vao);
    gl->UseProgram(scene.program);
    const float background[] = {0.05f, 0.07f, 0.12f, 1.0f};
    gl->ClearBufferfv(GL_COLOR, 0, background);
    gl->DrawArrays(GL_TRIANGLES, 0, 3);

    gl->UseProgram(previous_program);
    gl->BindVertexArray(previous_vao);
}
