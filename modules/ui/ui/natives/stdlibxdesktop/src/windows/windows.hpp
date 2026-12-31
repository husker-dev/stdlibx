#pragma once

#include <nativekt.hpp>
#include "compat.hpp"
#include "../common.h"

#include <climits>
#include <memory>
#include <string>
#include <windows.h>
#include <directmanipulation.h>
#include <windowsx.h>
#include <algorithm>
#include <cfloat>
#include <cmath>

namespace stdlibx_ui_desktop {
    void register_window_class();

    static KString wchar_to_kstring(const WCHAR* str, int length = -1) {
        if (!str || length == 0)
            return KString("");

        const int size = WideCharToMultiByte(
            CP_UTF8, WC_ERR_INVALID_CHARS, str, length,
            nullptr, 0, nullptr, nullptr);

        if (size <= 0)
            return KString("");

        auto buffer = std::make_unique<char[]>(size);
        if (!WideCharToMultiByte(
            CP_UTF8, WC_ERR_INVALID_CHARS, str, length,
            buffer.get(), size, nullptr, nullptr
        )) return KString("");

        return KString(buffer.release(), static_cast<size_t>(size - (length == -1)), false);
    }

    static std::wstring kstring_to_wstring(const KString& value) {
        if (value.get_size() == 0 || value.get_size() > INT_MAX)
            return {};

        const int length = static_cast<int>(value.get_size());
        const int size = MultiByteToWideChar(
            CP_UTF8, MB_ERR_INVALID_CHARS,
            value.get_data(), length, nullptr, 0
        );

        if (size <= 0)
            return {};

        std::wstring result(size, L'\0');

        if (!MultiByteToWideChar(
            CP_UTF8, MB_ERR_INVALID_CHARS,
            value.get_data(), length, result.data(), size
        )) return {};

        return result;
    }

    static LONG pixels(const float logical, const float scale, const LONG frame = 0) {
        const double value = std::round(static_cast<double>(logical) * scale) + frame;
        if (std::isnan(value))
            return 0;
        return static_cast<LONG>(std::clamp(value, static_cast<double>(LONG_MIN), static_cast<double>(LONG_MAX)));
    }

    static KString get_monitor_id(const HMONITOR monitor) {
        MONITORINFOEXW mi = {};
        mi.cbSize = sizeof(mi);
        if (!monitor || !GetMonitorInfoW(monitor, &mi))
            return KString("");

        DISPLAY_DEVICEW dd = {};
        dd.cb = sizeof(dd);
        if (!EnumDisplayDevicesW(mi.szDevice, 0, &dd, 0) || !dd.DeviceID[0])
            return wchar_to_kstring(mi.szDevice);

        return wchar_to_kstring(dd.DeviceID);
    }

    static int32_t get_modifier_keys() {
        int32_t res = 0;
        if (GetKeyState(VK_MENU) < 0)    res |= 1;
        if (GetKeyState(VK_CONTROL) < 0) res |= 2;
        if (GetKeyState(VK_SHIFT) < 0)   res |= 4;
        if (GetKeyState(VK_LWIN) < 0 || GetKeyState(VK_RWIN) < 0) res |= 8;
        return res;
    }
}