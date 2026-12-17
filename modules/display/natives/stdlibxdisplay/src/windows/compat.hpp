#pragma once

#include <windows.h>
#include <cfgmgr32.h>
#include <shellscalingapi.h>

static struct {
    BOOL (WINAPI *SetProcessDpiAwarenessContext)(DPI_AWARENESS_CONTEXT);
    UINT (WINAPI *GetDpiForSystem)(void);
    HRESULT (WINAPI *GetDpiForMonitor)(HMONITOR, MONITOR_DPI_TYPE, UINT*, UINT*);
    CONFIGRET (WINAPI *CM_Register_Notification)(PCM_NOTIFY_FILTER, PVOID, PCM_NOTIFY_CALLBACK, PHCMNOTIFICATION);
    CONFIGRET (WINAPI *CM_Unregister_Notification)(HCMNOTIFICATION);
} compat;

static void init_display() {
    HMODULE user = GetModuleHandleW(L"user32.dll");
    HMODULE shcore = LoadLibraryExW(L"shcore.dll", NULL, LOAD_LIBRARY_SEARCH_SYSTEM32);
    HMODULE cfg = LoadLibraryExW(L"cfgmgr32.dll", NULL, LOAD_LIBRARY_SEARCH_SYSTEM32);

    if (user) {
        compat.SetProcessDpiAwarenessContext = (__typeof__(compat.SetProcessDpiAwarenessContext))
            GetProcAddress(user, "SetProcessDpiAwarenessContext");
        compat.GetDpiForSystem = (__typeof__(compat.GetDpiForSystem))
            GetProcAddress(user, "GetDpiForSystem");

        if (compat.SetProcessDpiAwarenessContext)
            compat.SetProcessDpiAwarenessContext(DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2);
    }
    if (shcore)
        compat.GetDpiForMonitor = (__typeof__(compat.GetDpiForMonitor))
            GetProcAddress(shcore, "GetDpiForMonitor");
    if (cfg) {
        compat.CM_Register_Notification = (__typeof__(compat.CM_Register_Notification))
            GetProcAddress(cfg, "CM_Register_Notification");
        compat.CM_Unregister_Notification = (__typeof__(compat.CM_Unregister_Notification))
            GetProcAddress(cfg, "CM_Unregister_Notification");
    }
}