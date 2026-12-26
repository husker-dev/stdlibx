#pragma once

#include <nativekt.hpp>
#include "compat.hpp"
#import "../common.h"

#include <climits>
#include <memory>
#include <string>
#include <windows.h>
#include <directmanipulation.h>
#include <windowsx.h>
#include <algorithm>
#include <cfloat>
#include <cmath>


struct WindowHandle : IWindowHandle {
    HWND hwnd = nullptr;
    virtual LRESULT handle_message(UINT msg, WPARAM wParam, LPARAM lParam) = 0;
};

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
    GetMonitorInfoW(monitor, &mi);

    DISPLAY_DEVICEW dd = {};
    dd.cb = sizeof(dd);
    EnumDisplayDevicesW(mi.szDevice, 0, &dd, 0);

    return wchar_to_kstring(dd.DeviceID);
}

static LPSTR find_cursor(const Cursor cursor) {
    switch (cursor) {
        case DEFAULT:                   return IDC_ARROW;
        case HAND:                      return IDC_HAND;
        case TEXT:                      return IDC_IBEAM;
        case WAIT:                      return IDC_WAIT;
        case PROGRESS:                  return IDC_APPSTARTING;
        case CROSSHAIR:                 return IDC_CROSS;
        case NOT_ALLOWED:               return IDC_NO;
        case HELP:                      return IDC_HELP;
        case SIZE_W:
        case SIZE_E:
        case SIZE_HORIZONTAL_DOUBLE:    return IDC_SIZEWE;
        case SIZE_N:
        case SIZE_S:
        case SIZE_VERTICAL_DOUBLE:      return IDC_SIZENS;
        case SIZE_NE:                   return IDC_SIZENESW;
        case SIZE_SE:                   return IDC_SIZENWSE;
        case MOVE:                      return IDC_SIZEALL;
        case SCROLL_ALL:                return MAKEINTRESOURCE(32654);
        case SCROLL_UP:                 return MAKEINTRESOURCE(32655);
        case SCROLL_DOWN:               return MAKEINTRESOURCE(32656);
        case SCROLL_LEFT:               return MAKEINTRESOURCE(32657);
        case SCROLL_RIGHT:              return MAKEINTRESOURCE(32658);
        case SCROLL_TOP_LEFT:           return MAKEINTRESOURCE(32659);
        case SCROLL_TOP_RIGHT:          return MAKEINTRESOURCE(32660);
        case SCROLL_BOTTOM_LEFT:        return MAKEINTRESOURCE(32661);
        case SCROLL_BOTTOM_RIGHT:       return MAKEINTRESOURCE(32662);
    }
    return IDC_ARROW;
}

static int32_t get_modifier_keys(){
    int32_t res = 0;
    if(GetKeyState(VK_MENU) < 0)    res |= 1;
    if(GetKeyState(VK_CONTROL) < 0) res |= 2;
    if(GetKeyState(VK_SHIFT) < 0)   res |= 4;
    if(GetKeyState(VK_LWIN) < 0 ||
       GetKeyState(VK_RWIN) < 0)   res |= 8;
    return res;
}

#pragma push_macro("DELETE")
#undef DELETE
static VirtualKey translate_key(const WPARAM key){
    switch(key){
        case 0x039: return SPACE;
        case 0x028: return APOSTROPHE;
        case 0x033: return COMMA;
        case 0x00C: return MINUS;
        case 0x034: return PERIOD;
        case 0x035: return SLASH;

        case 0x00B: return NUM_0;
        case 0x002: return NUM_1;
        case 0x003: return NUM_2;
        case 0x004: return NUM_3;
        case 0x005: return NUM_4;
        case 0x006: return NUM_5;
        case 0x007: return NUM_6;
        case 0x008: return NUM_7;
        case 0x009: return NUM_8;
        case 0x00A: return NUM_9;

        case 0x027: return SEMICOLON;
        case 0x00D: return EQUAL;

        case 0x01E: return A;
        case 0x030: return B;
        case 0x02E: return C;
        case 0x020: return D;
        case 0x012: return E;
        case 0x021: return F;
        case 0x022: return G;
        case 0x023: return H;
        case 0x017: return I;
        case 0x024: return J;
        case 0x025: return K;
        case 0x026: return L;
        case 0x032: return M;
        case 0x031: return N;
        case 0x018: return O;
        case 0x019: return P;
        case 0x010: return Q;
        case 0x013: return R;
        case 0x01F: return S;
        case 0x014: return T;
        case 0x016: return U;
        case 0x02F: return V;
        case 0x011: return W;
        case 0x02D: return X;
        case 0x015: return Y;
        case 0x02C: return Z;

        case 0x01A: return LEFT_BRACKET;
        case 0x02B: return BACKSLASH;
        case 0x01B: return RIGHT_BRACKET;
        case 0x029: return GRAVE_ACCENT;
        case 0x001: return ESCAPE;
        case 0x01C: return ENTER;
        case 0x00F: return TAB;
        case 0x00E: return BACKSPACE;
        case 0x152: return INSERT;
        case 0x153: return DELETE;

        case 0x14D: return RIGHT;
        case 0x14B: return LEFT;
        case 0x150: return DOWN;
        case 0x148: return UP;

        case 0x149: return PAGE_UP;
        case 0x151: return PAGE_DOWN;
        case 0x147: return HOME;
        case 0x14F: return END;
        case 0x03A: return CAPS_LOCK;
        case 0x046: return SCROLL_LOCK;
        case 0x145: return NUM_LOCK;
        case 0x137: return PRINT_SCREEN;
        case 0x03B: return F1;
        case 0x03C: return F2;
        case 0x03D: return F3;
        case 0x03E: return F4;
        case 0x03F: return F5;
        case 0x040: return F6;
        case 0x041: return F7;
        case 0x042: return F8;
        case 0x043: return F9;
        case 0x044: return F10;
        case 0x057: return F11;
        case 0x058: return F12;
        case 0x064: return F13;
        case 0x065: return F14;
        case 0x066: return F15;
        case 0x067: return F16;
        case 0x068: return F17;
        case 0x069: return F18;
        case 0x06A: return F19;
        case 0x06B: return F20;
        case 0x06C: return F21;
        case 0x06D: return F22;
        case 0x06E: return F23;
        case 0x076: return F24;

        case 0x052: return KP_0;
        case 0x04F: return KP_1;
        case 0x050: return KP_2;
        case 0x051: return KP_3;
        case 0x04B: return KP_4;
        case 0x04C: return KP_5;
        case 0x04D: return KP_6;
        case 0x047: return KP_7;
        case 0x048: return KP_8;
        case 0x049: return KP_9;
        case 0x053: return KP_DECIMAL;
        case 0x135: return KP_DIVIDE;
        case 0x037: return KP_MULTIPLY;
        case 0x04A: return KP_SUBTRACT;
        case 0x04E: return KP_ADD;
        case 0x11C: return KP_ENTER;
        case 0x059: return KP_EQUAL;

        case 0x02A: return LEFT_SHIFT;
        case 0x01D: return LEFT_CONTROL;
        case 0x038: return LEFT_ALT;
        case 0x15B: return LEFT_SUPER;

        case 0x036: return RIGHT_SHIFT;
        case 0x11D: return RIGHT_CONTROL;
        case 0x138: return RIGHT_ALT;
        case 0x15C: return RIGHT_SUPER;

        case 0x110: return MEDIA_PREVIOUS;
        case 0x119: return MEDIA_NEXT;
        case 0x122: return MEDIA_PAUSE;

        case 0x130: return VOLUME_UP;
        case 0x12E: return VOLUME_DOWN;
        case 0x120: return VOLUME_MUTE;
        default: return UNKNOWN;
    }
}
#pragma pop_macro("DELETE")