#pragma once

#pragma clang diagnostic push
#pragma clang diagnostic ignored "-Wmacro-redefined"
#define WINVER 0x0A00
#define _WIN32_WINNT 0x0A00
#pragma clang diagnostic pop

#include <windows.h>
#include <directmanipulation.h>

namespace compat {
    inline BOOL (WINAPI *SetProcessDpiAwarenessContext)(DPI_AWARENESS_CONTEXT) = nullptr;
    inline UINT (WINAPI *GetDpiForWindow)(HWND) = nullptr;
    inline BOOL (WINAPI *AdjustWindowRectExForDpi)(LPRECT, DWORD, BOOL, DWORD, UINT) = nullptr;

    inline void init() {
        static const bool initialized = [] {
            const auto user32 = GetModuleHandleW(L"user32.dll");
            if (!user32) return false;

            SetProcessDpiAwarenessContext = reinterpret_cast<decltype(SetProcessDpiAwarenessContext)>(
                GetProcAddress(user32, "SetProcessDpiAwarenessContext"));
            GetDpiForWindow = reinterpret_cast<decltype(GetDpiForWindow)>(
                GetProcAddress(user32, "GetDpiForWindow"));
            AdjustWindowRectExForDpi = reinterpret_cast<decltype(AdjustWindowRectExForDpi)>(
                GetProcAddress(user32, "AdjustWindowRectExForDpi"));

            if (SetProcessDpiAwarenessContext)
                SetProcessDpiAwarenessContext(DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2);
            return true;
        }();
        (void)initialized;
    }
}
