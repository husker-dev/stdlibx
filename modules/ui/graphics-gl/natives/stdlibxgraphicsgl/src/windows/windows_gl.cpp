#include <nativekt.hpp>
#include "../common.h"

#include <cstdio>
#include <utility>
#include <windows.h>

#include <GL/gl.h>
#include <GL/glext.h>
#include <GL/wglext.h>

using namespace stdlibx_ui_graphics_gl;

namespace {
    constexpr int OPTION_SINGLE_BUFFER = 1;

    struct WglBootstrap {
        HWND window;
        HDC dc;
        HGLRC context;
        HDC previous_dc;
        HGLRC previous_context;
        PFNWGLCHOOSEPIXELFORMATARBPROC choose_pixel_format;
        PFNWGLCREATECONTEXTATTRIBSARBPROC create_context;
    };

    struct PixelFormatRequest {
        int msaa;
        bool double_buffering;
        int red_bits, green_bits, blue_bits, alpha_bits;
        int depth_bits, stencil_bits;
    };
}

static PROC wgl_proc(const char* name) {
    PROC proc = wglGetProcAddress(name);
    const auto address = reinterpret_cast<std::intptr_t>(proc);
    if (address >= -1 && address <= 3)
        return nullptr;
    return proc;
}

static const char* init_wgl(WglBootstrap& wgl) {

    // Create temporary window
    wgl.window = CreateWindowW(
        L"STATIC", nullptr,
        WS_POPUP | WS_CLIPSIBLINGS | WS_CLIPCHILDREN,
        0, 0, 1, 1,
        nullptr, nullptr, nullptr, nullptr
    );
    if (!wgl.window)
        return "Failed to create temporary WGL window";

    wgl.dc = GetDC(wgl.window);
    if (!wgl.dc)
        return "Failed to get temporary WGL device context";

    // Choose basic pixel format
    PIXELFORMATDESCRIPTOR pfd{};
    pfd.nSize = sizeof(pfd);
    pfd.nVersion = 1;
    pfd.dwFlags = PFD_DRAW_TO_WINDOW | PFD_SUPPORT_OPENGL | PFD_DOUBLEBUFFER;
    pfd.iPixelType = PFD_TYPE_RGBA;
    pfd.cColorBits = 24;

    const int format = ChoosePixelFormat(wgl.dc, &pfd);
    if (!format || !SetPixelFormat(wgl.dc, format, &pfd))
        return "Failed to set temporary WGL pixel format";

    // Create context
    wgl.context = wglCreateContext(wgl.dc);
    if (!wgl.context)
        return "wglCreateContext failed";

    // Remember previous context
    wgl.previous_dc = wglGetCurrentDC();
    wgl.previous_context = wglGetCurrentContext();
    if (!wglMakeCurrent(wgl.dc, wgl.context))
        return "wglMakeCurrent failed";

    // Get functions
    wgl.choose_pixel_format = reinterpret_cast<PFNWGLCHOOSEPIXELFORMATARBPROC>(wgl_proc("wglChoosePixelFormatARB"));
    wgl.create_context = reinterpret_cast<PFNWGLCREATECONTEXTATTRIBSARBPROC>(wgl_proc("wglCreateContextAttribsARB"));
    if (!wgl.create_context)
        return "WGL_ARB_create_context is unavailable";
    return nullptr;
}

static GlContextDescription creation_error(const char* error) {
    return {KOptional(KString(error)), WGL, {}, 0, 0, 0, false};
}

static const char* set_window_format(
    const WglBootstrap& wgl,
    const HWND window,
    const HDC dc,
    const PixelFormatRequest& request
) {
    if (!wgl.choose_pixel_format)
        return "WGL_ARB_pixel_format is unavailable";

    // Choose pixel format
    int format = 0;
    UINT count = 0;
    const int attributes[] = {
        WGL_DRAW_TO_WINDOW_ARB, TRUE,
        WGL_SUPPORT_OPENGL_ARB, TRUE,
        WGL_PIXEL_TYPE_ARB, WGL_TYPE_RGBA_ARB,
        WGL_DOUBLE_BUFFER_ARB, request.double_buffering,
        WGL_STEREO_ARB, FALSE,
        WGL_RED_BITS_ARB, request.red_bits,
        WGL_GREEN_BITS_ARB, request.green_bits,
        WGL_BLUE_BITS_ARB, request.blue_bits,
        WGL_ALPHA_BITS_ARB, request.alpha_bits,
        WGL_DEPTH_BITS_ARB, request.depth_bits,
        WGL_STENCIL_BITS_ARB, request.stencil_bits,
        request.msaa > 1 ? WGL_SAMPLE_BUFFERS_ARB : 0, 1,
        WGL_SAMPLES_ARB, request.msaa,
        0
    };
    if (!wgl.choose_pixel_format(dc, attributes, nullptr, 1, &format, &count) || !count)
        return "wglChoosePixelFormatARB failed";

    // Update window style to support OpenGL
    const LONG style = GetWindowLongW(window, GWL_STYLE);
    const LONG updated = style | WS_CLIPCHILDREN | WS_CLIPSIBLINGS;
    if (updated != style)
        SetWindowLongW(window, GWL_STYLE, updated);

    // Set window pixel format
    PIXELFORMATDESCRIPTOR pfd {};
    if (!DescribePixelFormat(dc, format, sizeof(pfd), &pfd) || !SetPixelFormat(dc, format, &pfd))
        return "Failed to set window pixel format";

    return nullptr;
}

static bool read_version(int& major, int& minor) {
    const auto version = reinterpret_cast<const char*>(glGetString(GL_VERSION));
    return version && std::sscanf(version, "%d.%d", &major, &minor) == 2;
}

static void read_context_flags(const int major, const int minor, int& flags, int& mask) {
    if (major >= 3)
        glGetIntegerv(GL_CONTEXT_FLAGS, &flags);
    if (major > 3 || (major == 3 && minor >= 2))
        glGetIntegerv(GL_CONTEXT_PROFILE_MASK, &mask);
}

static GlContextDescription describe_context(
    const HGLRC context,
    const HDC dc,
    const HWND owned_window,
    const int options,
    const int major,
    const int minor,
    const int mask,
    const int flags
) {
    KArray<std::int64_t> handles {
        reinterpret_cast<std::int64_t>(context),
        reinterpret_cast<std::int64_t>(dc),
        reinterpret_cast<std::int64_t>(owned_window),
        options
    };
    int profile = mask & GL_CONTEXT_CORE_PROFILE_BIT
        ? GLProfile_CORE
        : GLProfile_COMPATIBILITY;

    return {
        {},
        WGL,
        KOptional(std::move(handles)),
        major, minor, profile,
        (flags & GL_CONTEXT_FLAG_DEBUG_BIT) != 0
    };
}

static GlContextDescription create_wgl_context(
    const HWND window,
    const PixelFormatRequest* request,
    const HGLRC share,
    const int profile,
    int major,
    int minor,
    const bool debug
) {
    // Check version
    if (major == 0 || major < -1 || minor < -1 || (major == -1 && minor != -1))
        return creation_error("Invalid OpenGL version");
    if (minor == -1 && major != -1)
        minor = 0;
    if (profile == GLProfile_CORE && major != -1 && (major < 3 || (major == 3 && minor < 2)))
        return creation_error("OpenGL Core Profile requires version 3.2 or later");

    WglBootstrap wgl {};
    HDC dc = nullptr;
    HGLRC context = nullptr;
    int actual_major = 0, actual_minor = 0, mask = 0, flags = 0;

    // Create temporary context
    const char* error = init_wgl(wgl);
    if (error)
        goto cleanup;
    if (major == -1 && !read_version(major, minor)) {
        error = "Failed to query the OpenGL version";
        goto cleanup;
    }

    // Offscreen context gets temporary DC.
    // Non-offscreen gets DC from existing window and applies pixel format
    if (window) {
        dc = GetDC(window);
        if (!dc) {
            error = "Failed to get window device context";
            goto cleanup;
        }
        if ((error = set_window_format(wgl, window, dc, *request)))
            goto cleanup;
    } else dc = wgl.dc;

    // Create actual WGL context
    {
        const int attributes[] = {
            WGL_CONTEXT_MAJOR_VERSION_ARB, major,
            WGL_CONTEXT_MINOR_VERSION_ARB, minor,
            WGL_CONTEXT_FLAGS_ARB, debug
                ? WGL_CONTEXT_DEBUG_BIT_ARB
                : 0,
            WGL_CONTEXT_PROFILE_MASK_ARB, profile == GLProfile_CORE
                ? WGL_CONTEXT_CORE_PROFILE_BIT_ARB
                : WGL_CONTEXT_COMPATIBILITY_PROFILE_BIT_ARB,
            0
        };
        context = wgl.create_context(dc, share, attributes);

        // Handle errors
        if (!context) {
            error = "wglCreateContextAttribsARB failed";
            goto cleanup;
        }
        if (!wglMakeCurrent(dc, context)) {
            error = "Failed to activate the new OpenGL context";
            goto cleanup;
        }
    }

    // Read version and other info
    if (!read_version(actual_major, actual_minor)) {
        error = "Failed to read the OpenGL version";
        goto cleanup;
    }
    read_context_flags(actual_major, actual_minor, flags, mask);

    // Check actual version
    if (actual_major < major || (actual_major == major && actual_minor < minor))
        error = "The requested OpenGL version is unavailable";
    else if ((profile == GLProfile_CORE) != (mask & GL_CONTEXT_CORE_PROFILE_BIT))
        error = "The requested OpenGL profile is unavailable";

cleanup:
    // Restore temporary context and make previous as current (if any)
    if (wgl.context) {
        if (!wglMakeCurrent(wgl.previous_dc, wgl.previous_context) && !error)
            error = "Failed to restore previous WGL context";
        wglDeleteContext(wgl.context);
    }

    // Remove created context
    if (error && context)
        wglDeleteContext(context);

    // Remove temporary window if we have existing window or error
    if (window || error) {
        if (wgl.dc)
            ReleaseDC(wgl.window, wgl.dc);
        if (wgl.window)
            DestroyWindow(wgl.window);
    }

    // Handle error
    if (error) {
        // Release window DC if got one
        if (window && dc)
            ReleaseDC(window, dc);
        return creation_error(error);
    }

    return describe_context(
        context,
        dc,
        window ? nullptr : wgl.window,
        request && request->double_buffering ? 0 : OPTION_SINGLE_BUFFER,
        actual_major, actual_minor, mask, flags
    );
}

namespace stdlibx_ui_graphics_gl {

    KArray<GlDevice> get_devices() {
        return KArray<GlDevice>(0);
    }

    GlContextDescription create_context_in_window(
        const std::int64_t window_handle1,
        const std::int64_t,
        const std::int64_t,
        const std::int64_t share_with,
        const std::int32_t profile,
        const std::int32_t major_version,
        const std::int32_t minor_version,
        const bool debug,
        const std::int32_t msaa,
        const bool double_buffering,
        const std::int32_t red_bits,
        const std::int32_t green_bits,
        const std::int32_t blue_bits,
        const std::int32_t alpha_bits,
        const std::int32_t depth_bits,
        const std::int32_t stencil_bits,
        const bool /* transparency */
    ) {
        const PixelFormatRequest request{
            msaa,
            double_buffering,
            red_bits, green_bits, blue_bits, alpha_bits,
            depth_bits, stencil_bits
        };
        return create_wgl_context(
            reinterpret_cast<HWND>(window_handle1),
            &request,
            reinterpret_cast<HGLRC>(share_with),
            profile, major_version, minor_version, debug
        );
    }

    GlContextDescription create_context(
        const std::int64_t share_with,
        const std::int64_t,
        const std::int32_t profile,
        const std::int32_t major_version,
        const std::int32_t minor_version,
        const bool debug
    ) {
        return create_wgl_context(
            nullptr, nullptr,
            reinterpret_cast<HGLRC>(share_with),
            profile, major_version, minor_version, debug
        );
    }

    void context_clear() {
        wglMakeCurrent(nullptr, nullptr);
    }

    void context_make_current(
        const std::int64_t handle,
        const std::int64_t dc_handle,
        const std::int64_t,
        const std::int64_t
    ) {
        const auto context = reinterpret_cast<HGLRC>(handle);
        const auto dc = reinterpret_cast<HDC>(dc_handle);
        if (wglGetCurrentContext() != context || wglGetCurrentDC() != dc)
            wglMakeCurrent(dc, context);
    }

    KOptional<GlContextDescription> context_get_current() {
        const HGLRC context = wglGetCurrentContext();
        const HDC dc = wglGetCurrentDC();

        // Read basic context info
        int major = 0, minor = 0, flags = 0, mask = 0;
        if (!context || !dc || !read_version(major, minor))
            return {};
        read_context_flags(major, minor, flags, mask);

        // Read double-buffered flag
        GLboolean double_buffered = GL_FALSE;
        glGetBooleanv(GL_DOUBLEBUFFER, &double_buffered);

        return KOptional(describe_context(
            context, dc, nullptr,
            double_buffered ? 0 : OPTION_SINGLE_BUFFER,
            major, minor, mask, flags
        ));
    }

    void context_close(
        const std::int64_t handle,
        const std::int64_t handle2,
        const std::int64_t handle3,
        const std::int64_t
    ) {
        const auto context = reinterpret_cast<HGLRC>(handle);
        const auto dc = reinterpret_cast<HDC>(handle2);
        const auto owned = reinterpret_cast<HWND>(handle3);
        const HWND window = owned ? owned : WindowFromDC(dc);

        if (wglGetCurrentContext() == context)
            context_clear();
        if (!wglDeleteContext(context))
            return;
        ReleaseDC(window, dc);
        if (owned)
            DestroyWindow(owned);
    }

    void swap_buffers(
        const std::int64_t,
        const std::int64_t handle2,
        const std::int64_t,
        const std::int64_t handle4
    ) {
        // Do not call SwapBuffers with single-buffer
        if (handle4 & OPTION_SINGLE_BUFFER) {
            glFlush();
            return;
        }
        const auto dc = reinterpret_cast<HDC>(handle2);
        if (SwapBuffers(dc) && GetPropW(WindowFromDC(dc), L"stdlibx.ResizePending"))
            glFinish();
    }

    void set_swap_interval(
        const std::int64_t handle,
        const std::int64_t handle2,
        const std::int64_t,
        const std::int64_t handle4,
        const std::int32_t interval
    ) {
        // Swap interval does not work with single-buffer
        if (handle4 & OPTION_SINGLE_BUFFER)
            return;

        const HGLRC previous = wglGetCurrentContext();
        const HDC previous_dc = wglGetCurrentDC();
        const auto context = reinterpret_cast<HGLRC>(handle);
        const auto dc = reinterpret_cast<HDC>(handle2);

        const bool change = previous != context || previous_dc != dc;
        if (!change || wglMakeCurrent(dc, context)) {
            if (const auto set_interval = reinterpret_cast<PFNWGLSWAPINTERVALEXTPROC>(wgl_proc("wglSwapIntervalEXT")))
                set_interval(interval);
        }
        if (change)
            wglMakeCurrent(previous_dc, previous);
    }

    void set_backing_size(std::int64_t, std::int64_t, std::int64_t, std::int64_t, std::int32_t, std::int32_t) {}
}