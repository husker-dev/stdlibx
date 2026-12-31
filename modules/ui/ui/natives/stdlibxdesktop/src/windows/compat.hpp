#pragma once

#pragma clang diagnostic push
#pragma clang diagnostic ignored "-Wmacro-redefined"
#define WINVER 0x0A00
#define _WIN32_WINNT 0x0A00
#pragma clang diagnostic pop

#include <memory>
#include <type_traits>
#include <windows.h>
#include <directmanipulation.h>

namespace compat {
    inline BOOL(WINAPI* SetProcessDpiAwarenessContext)(DPI_AWARENESS_CONTEXT) = nullptr;
    inline UINT(WINAPI* GetDpiForWindow)(HWND) = nullptr;
    inline BOOL(WINAPI* AdjustWindowRectExForDpi)(LPRECT, DWORD, BOOL, DWORD, UINT) = nullptr;

    inline BOOL(WINAPI* EnableSynchronizedLayout)(HWND) = nullptr;
    inline void(WINAPI* NtUserLayoutCompleted)(HWND) = nullptr;

    inline UINT window_dpi(const HWND hwnd) {
        if (const UINT dpi = GetDpiForWindow ? GetDpiForWindow(hwnd) : 0)
            return dpi;

        const HDC dc = GetDC(nullptr);
        if (!dc)
            return USER_DEFAULT_SCREEN_DPI;

        const int system_dpi = GetDeviceCaps(dc, LOGPIXELSX);
        ReleaseDC(nullptr, dc);
        return system_dpi > 0
            ? static_cast<UINT>(system_dpi)
            : USER_DEFAULT_SCREEN_DPI;
    }

    inline int cursor_size(UINT dpi) {
        using Metrics = int(WINAPI*)(int, UINT);
        static const auto metrics = reinterpret_cast<Metrics>(GetProcAddress(
            GetModuleHandleW(L"user32.dll"),
            "GetSystemMetricsForDpi")
        );
        const int size = metrics
            ? metrics(SM_CXCURSOR, dpi)
            : 0;
        return size > 0
            ? size
            : MulDiv(32, dpi, USER_DEFAULT_SCREEN_DPI);
    }

    // A single client area can straddle monitors with different scaling.
    inline UINT pointer_dpi(const HWND hwnd, const HMONITOR monitor) {
        if (monitor != MonitorFromWindow(hwnd, MONITOR_DEFAULTTONEAREST)) {
            using MonitorDpi = HRESULT(WINAPI*)(HMONITOR, int, UINT*, UINT*);

            static const std::unique_ptr<
                std::remove_pointer_t<HMODULE>,
                decltype(&FreeLibrary)
            > library(
                LoadLibraryExW(L"shcore.dll", nullptr, LOAD_LIBRARY_SEARCH_SYSTEM32),
                &FreeLibrary
            );

            static const auto query = library
                ? reinterpret_cast<MonitorDpi>(GetProcAddress(library.get(), "GetDpiForMonitor"))
                : nullptr;

            UINT x = 0, y = 0;
            if (query && SUCCEEDED(query(monitor, 0, &x, &y)) && x)
                return x;
        }
        return window_dpi(hwnd);
    }

    inline bool adjust_frame(const HWND hwnd, RECT& rect, const DWORD style, const DWORD ex_style) {
        if (AdjustWindowRectExForDpi) {
            RECT adjusted = rect;
            if (AdjustWindowRectExForDpi(&adjusted, style, FALSE, ex_style, window_dpi(hwnd))) {
                rect = adjusted;
                return true;
            }
        }
        return AdjustWindowRectEx(&rect, style, FALSE, ex_style);
    }

    inline void init() {
        static const bool initialized = [] {
            const auto user32 = GetModuleHandleW(L"user32.dll");
            if (!user32)
                return false;

            SetProcessDpiAwarenessContext = reinterpret_cast<decltype(SetProcessDpiAwarenessContext)>(
                GetProcAddress(user32, "SetProcessDpiAwarenessContext"));
            GetDpiForWindow =reinterpret_cast<decltype(GetDpiForWindow)>(
                GetProcAddress(user32, "GetDpiForWindow"));
            AdjustWindowRectExForDpi = reinterpret_cast<decltype(AdjustWindowRectExForDpi)>(
                GetProcAddress(user32, "AdjustWindowRectExForDpi"));

            if (const auto win32u = GetModuleHandleW(L"win32u.dll")) {
                EnableSynchronizedLayout = reinterpret_cast<decltype(EnableSynchronizedLayout)>(
                    GetProcAddress(user32, "EnableSynchronizedLayout"));
                NtUserLayoutCompleted = reinterpret_cast<decltype(NtUserLayoutCompleted)>(
                    GetProcAddress(win32u, "NtUserLayoutCompleted"));
            }

            if (SetProcessDpiAwarenessContext)
                SetProcessDpiAwarenessContext(DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2);
            return true;
        }();
        (void)initialized;
    }
}
