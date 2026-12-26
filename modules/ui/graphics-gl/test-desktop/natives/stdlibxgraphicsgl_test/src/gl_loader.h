#pragma once

#include <stdint.h>
#include <stdio.h>

#ifdef _WIN32
#include <windows.h>
#define GL_CALL APIENTRY

typedef struct {
    HMODULE library;
    PROC (WINAPI *get_proc)(LPCSTR);
} GLLoader;

static GLLoader open_gl(void) {
    GLLoader loader = {0};
    loader.library = LoadLibraryW(L"opengl32.dll");
    if (loader.library)
        loader.get_proc = (PROC (WINAPI *)(LPCSTR))GetProcAddress(loader.library, "wglGetProcAddress");
    return loader;
}

static PROC gl_symbol(GLLoader *loader, const char *name) {
    PROC proc = loader->get_proc ? loader->get_proc(name) : NULL;
    // WGL can return sentinel values for unsupported functions, including GL 1.1 exports.
    if ((uintptr_t)proc <= 3 || (intptr_t)proc == -1)
        return loader->library ? GetProcAddress(loader->library, name) : NULL;
    return proc;
}

static void close_gl(GLLoader *loader) {
    if (loader->library)
        FreeLibrary(loader->library);
}
#else
#include <dlfcn.h>
#ifdef __APPLE__
#include <TargetConditionals.h>
#endif
#define GL_CALL

typedef void (*GLProc)(void);
typedef struct {
    void *library;
    void *egl;
    GLProc (*get_proc)(const char *);
} GLLoader;

static GLLoader open_gl(void) {
    GLLoader loader = {0};
    const int flags = RTLD_LAZY | RTLD_LOCAL;
#if defined(__APPLE__)
#if TARGET_OS_OSX
    loader.library = dlopen("/System/Library/Frameworks/OpenGL.framework/OpenGL", flags);
#else
    loader.library = dlopen("/System/Library/Frameworks/OpenGLES.framework/OpenGLES", flags);
#endif
#else
#ifdef __ANDROID__
    loader.egl = dlopen("libEGL.so", flags);
#else
    loader.egl = dlopen("libEGL.so.1", flags | RTLD_NOLOAD);
#endif
    if (loader.egl) {
        void *(*current)(void) = (void *(*)(void))dlsym(loader.egl, "eglGetCurrentContext");
        if (current && current())
            loader.get_proc = (GLProc (*)(const char *))dlsym(loader.egl, "eglGetProcAddress");
    }
#ifdef __ANDROID__
    loader.library = dlopen("libGLESv3.so", flags);
#else
    if (loader.get_proc) {
        unsigned int (*query_api)(void) = (unsigned int (*)(void))dlsym(loader.egl, "eglQueryAPI");
        const int es = query_api && query_api() == 0x30A0; // EGL_OPENGL_ES_API
        loader.library = dlopen(es ? "libGLESv2.so.2" : "libOpenGL.so.0", flags);
    } else {
        loader.library = dlopen("libGL.so.1", flags);
        if (loader.library)
            loader.get_proc = (GLProc (*)(const char *))dlsym(loader.library, "glXGetProcAddressARB");
    }
#endif
#endif
    return loader;
}

static GLProc gl_symbol(GLLoader *loader, const char *name) {
    GLProc proc = loader->library ? (GLProc)dlsym(loader->library, name) : NULL;
    return !proc && loader->get_proc ? loader->get_proc(name) : proc;
}

static void close_gl(GLLoader *loader) {
    if (loader->library)
        dlclose(loader->library);
    if (loader->egl)
        dlclose(loader->egl);
}
#endif

// Keep the dispatch table local to the current context (especially for WGL).
#define GL_FUNCTIONS(X) \
    X(const unsigned char *, GetString, unsigned) \
    X(void, GetIntegerv, unsigned, int *) \
    X(unsigned, CreateShader, unsigned) \
    X(void, ShaderSource, unsigned, int, const char *const *, const int *) \
    X(void, CompileShader, unsigned) \
    X(void, GetShaderiv, unsigned, unsigned, int *) \
    X(void, GetShaderInfoLog, unsigned, int, int *, char *) \
    X(void, DeleteShader, unsigned) \
    X(unsigned, CreateProgram, void) \
    X(void, AttachShader, unsigned, unsigned) \
    X(void, LinkProgram, unsigned) \
    X(void, GetProgramiv, unsigned, unsigned, int *) \
    X(void, GetProgramInfoLog, unsigned, int, int *, char *) \
    X(void, UseProgram, unsigned) \
    X(void, DeleteProgram, unsigned) \
    X(void, GenVertexArrays, int, unsigned *) \
    X(void, BindVertexArray, unsigned) \
    X(void, DeleteVertexArrays, int, const unsigned *) \
    X(void, ClearBufferfv, unsigned, int, const float *) \
    X(void, Viewport, int, int, int, int) \
    X(void, DrawArrays, unsigned, int, int)

typedef struct {
#define DECLARE(result, name, ...) result (GL_CALL *name)(__VA_ARGS__);
    GL_FUNCTIONS(DECLARE)
#undef DECLARE
} GL;

static int load_gl(GLLoader *loader, GL *gl) {
#define LOAD(result, name, ...) \
    gl->name = (result (GL_CALL *)(__VA_ARGS__))gl_symbol(loader, "gl" #name); \
    if (!gl->name) { \
        fprintf(stderr, "Example scene: missing gl%s\n", #name); \
        return 0; \
    }
    GL_FUNCTIONS(LOAD)
#undef LOAD
    return 1;
}
#undef GL_FUNCTIONS
