#ifndef _WIN32_WINNT
#define _WIN32_WINNT 0x0A00
#endif
#ifndef WINVER
#define WINVER _WIN32_WINNT
#endif

#include <nativekt.h>

#include <windows.h>
#include "compat.hpp"
#include <setupapi.h>

static const GUID MY_GUID_DEVINTERFACE_MONITOR = {
    0xe6f07b5f, 0xee97, 0x4a90, { 0xb0, 0x76, 0x33, 0xf5, 0x7b, 0xf4, 0xea, 0xa7 }
};

static KString* wchar_to_kstring(const WCHAR* str) {
    const int size = WideCharToMultiByte(
        CP_UTF8, WC_ERR_INVALID_CHARS, str, -1,
        NULL, 0, NULL, NULL);
    if (size  <= 1)
        return k_string_new("");

    char* buffer = (char*) malloc((size_t) size);
    if (!WideCharToMultiByte(
            CP_UTF8, WC_ERR_INVALID_CHARS, str, -1,
            buffer, size, NULL, NULL
    )) {
        free(buffer);
        return k_string_new("");
    }

    return k_string_new(buffer, .size = size - 1, .make_copy = false);
}

static KByteArray* get_edid(HMONITOR hMonitor){

    // Get display name (e.g. "\\.\DISPLAY1")
    MONITORINFOEXW mi = {0};
    mi.cbSize = sizeof(mi);
    if (!GetMonitorInfoW(hMonitor, (LPMONITORINFO)&mi))
        return NULL;

    // Get PnP-device interface path
    DISPLAY_DEVICEW dd = {0};
    dd.cb = sizeof(dd);
    if (!EnumDisplayDevicesW(mi.szDevice, 0, &dd, EDD_GET_DEVICE_INTERFACE_NAME))
        return NULL;

    // Open device
    HDEVINFO devInfo = SetupDiCreateDeviceInfoList(NULL, NULL);
    if (devInfo == INVALID_HANDLE_VALUE)
        return NULL;

    SP_DEVICE_INTERFACE_DATA ifData = {0};
    ifData.cbSize = sizeof(ifData);
    if (!SetupDiOpenDeviceInterfaceW(devInfo, dd.DeviceID, 0, &ifData)) {
        SetupDiDestroyDeviceInfoList(devInfo);
        return NULL;
    }

    SP_DEVINFO_DATA devData = {0};
    devData.cbSize = sizeof(devData);
    if (!SetupDiGetDeviceInterfaceDetailW(devInfo, &ifData, NULL, 0, NULL, &devData) &&
        GetLastError() != ERROR_INSUFFICIENT_BUFFER
    ) {
        SetupDiDestroyDeviceInfoList(devInfo);
        return NULL;
    }

    // Read registry "Device Parameters" and read EDID
    HKEY hRegKey = SetupDiOpenDevRegKey(
        devInfo, &devData, DICS_FLAG_GLOBAL, 0, DIREG_DEV, KEY_READ
    );
    SetupDiDestroyDeviceInfoList(devInfo);

    if (hRegKey == INVALID_HANDLE_VALUE)
        return NULL;

    DWORD size = 0;
    DWORD type = 0;
    LSTATUS st = RegQueryValueExW(hRegKey, L"EDID", NULL, &type, NULL, &size);
    if (st != ERROR_SUCCESS || type != REG_BINARY || size == 0) {
        RegCloseKey(hRegKey);
        return NULL;
    }

    BYTE* buffer = (BYTE*) malloc(size);
    if (!buffer) {
        RegCloseKey(hRegKey);
        return NULL;
    }

    if (RegQueryValueExW(hRegKey, L"EDID", NULL, NULL, buffer, &size) != ERROR_SUCCESS) {
        free(buffer);
        RegCloseKey(hRegKey);
        return NULL;
    }

    RegCloseKey(hRegKey);
    return k_byte_array_new((int8_t*) buffer, size, false);
}

static KDoubleArray* get_info(HMONITOR monitor) {
    MONITORINFOEXW info = {};
    info.cbSize = sizeof(info);
    GetMonitorInfoW(monitor, (LPMONITORINFO) &info);

    DEVMODEW devmode = {};
    devmode.dmSize = sizeof(devmode);

    UINT dpi_x = 0, dpi_y;
    if (FAILED(compat.GetDpiForMonitor(monitor, MDT_EFFECTIVE_DPI, &dpi_x, &dpi_y)))
        dpi_x = compat.GetDpiForSystem();
    const double dpi = dpi_x / 96.0;

    DWORD modes_count = 0;
    while (EnumDisplaySettingsW(info.szDevice, modes_count, &devmode)) {
        modes_count++;
    }
    EnumDisplaySettingsW(info.szDevice, ENUM_CURRENT_SETTINGS, &devmode);

    int32_t data_length = 12 + (modes_count * 4);
    double* data = malloc(data_length * sizeof(double));

    // bounds
    data[0] = info.rcMonitor.left / dpi;
    data[1] = info.rcMonitor.top / dpi;
    data[2] = (info.rcMonitor.right - info.rcMonitor.left) / dpi;
    data[3] = (info.rcMonitor.bottom - info.rcMonitor.top) / dpi;

    // dpi
    data[4] = dpi;

    // frequency
    data[5] = devmode.dmDisplayFrequency;

    // bits
    data[6] = devmode.dmBitsPerPel;

    // current mode
    data[7] = (double) devmode.dmPelsWidth;
    data[8] = (double) devmode.dmPelsHeight;
    data[9] = (double) devmode.dmBitsPerPel;
    data[10] = (double) devmode.dmDisplayFrequency;

    data[11] = modes_count;
    for (int32_t i = 0; i < modes_count; i++) {
        EnumDisplaySettingsW(info.szDevice, i, &devmode);
        data[12 + 4*i  ] = (double) devmode.dmPelsWidth;
        data[12 + 4*i+1] = (double) devmode.dmPelsHeight;
        data[12 + 4*i+2] = (double) devmode.dmBitsPerPel;
        data[12 + 4*i+3] = (double) devmode.dmDisplayFrequency;
    }
    return k_double_array_new(data, data_length, false);
}

static KString* get_id(HMONITOR monitor) {
    MONITORINFOEXW mi = {0};
    mi.cbSize = sizeof(mi);
    GetMonitorInfoW(monitor, (LPMONITORINFO)&mi);

    DISPLAY_DEVICEW dd = {0};
    dd.cb = sizeof(dd);
    EnumDisplayDevicesW(mi.szDevice, 0, &dd, 0);

    return wchar_to_kstring(dd.DeviceID);
}

static KString* get_name(HMONITOR monitor) {
    MONITORINFOEXW mi = {0};
    mi.cbSize = sizeof(mi);
    GetMonitorInfoW(monitor, (LPMONITORINFO)&mi);

    return wchar_to_kstring(mi.szDevice);
}

static DisplayDesc* wrap_monitor(HMONITOR monitor) {
    return DisplayDesc_new(
        get_id(monitor),
        get_name(monitor),
        get_info(monitor),
        get_edid(monitor)
    );
}

// ======================

static HCMNOTIFICATION hNotify = NULL;
static RC_OnDisplayChangedCallback* display_changed_callback = NULL;

static BOOL CALLBACK MonitorEnumProc(HMONITOR hMon, HDC hdc, LPRECT lprcMonitor, LPARAM pData){
    (void)hdc;
    (void)lprcMonitor;

    KArray* array = (KArray*) pData;
    k_array_push(array, wrap_monitor(hMon));
    return TRUE;
}

static DWORD CALLBACK OnMonitorDeviceNotify(
    HCMNOTIFICATION hNotify,
    PVOID context,
    CM_NOTIFY_ACTION action,
    PCM_NOTIFY_EVENT_DATA eventData,
    DWORD eventDataSize
) {
    (void)hNotify;
    (void)action;
    (void)eventData;
    (void)eventDataSize;

    RC_OnDisplayChangedCallback* callback = (RC_OnDisplayChangedCallback*) context;
    ondisplaychangedcallback_invoke(callback);
    return ERROR_SUCCESS;
}

// ======================

void init(void) {
    init_display();
}

DisplayDesc* _Nonnull get_primary_display(void) {
    const POINT zero = { .x = 0, .y = 0 };
    return wrap_monitor(MonitorFromPoint(zero, MONITOR_DEFAULTTOPRIMARY));
}

KArray* _Nonnull get_displays(void) {
    KArray* array = k_array_with_capacity(GetSystemMetrics(SM_CMONITORS));
    EnumDisplayMonitors(0, 0, MonitorEnumProc, (LPARAM) array);
    return array;
}

void subscribe(RC_OnDisplayChangedCallback* _Nonnull on_changed) {
    CM_NOTIFY_FILTER filter = {0};
    filter.cbSize = sizeof(filter);
    filter.FilterType = CM_NOTIFY_FILTER_TYPE_DEVICEINTERFACE;
    filter.u.DeviceInterface.ClassGuid = MY_GUID_DEVINTERFACE_MONITOR;

    compat.CM_Register_Notification(&filter, on_changed, OnMonitorDeviceNotify, &hNotify);
    display_changed_callback = on_changed;
}

void unsubscribe(void) {
    compat.CM_Unregister_Notification(hNotify);
    display_changed_callback->free(display_changed_callback);

    hNotify = NULL;
    display_changed_callback = NULL;
}