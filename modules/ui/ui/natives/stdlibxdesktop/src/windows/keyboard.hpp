#pragma once

#include "windows.hpp"

namespace stdlibx_ui_desktop {
    inline std::int32_t translate_key(const UINT key) {
        if (key >= 0x002 && key <= 0x00A)
            return VirtualKey_NUM_1 + (key - 0x002);
        if (key >= 0x03B && key <= 0x044)
            return VirtualKey_F1 + (key - 0x03B);
        if (key >= 0x064 && key <= 0x06E)
            return VirtualKey_F13 + (key - 0x064);

        switch (key) {
            case 0x039: return VirtualKey_SPACE;
            case 0x028: return VirtualKey_APOSTROPHE;
            case 0x033: return VirtualKey_COMMA;
            case 0x00C: return VirtualKey_MINUS;
            case 0x034: return VirtualKey_PERIOD;
            case 0x035: return VirtualKey_SLASH;

            case 0x00B: return VirtualKey_NUM_0;

            case 0x027: return VirtualKey_SEMICOLON;
            case 0x00D: return VirtualKey_EQUAL;

            case 0x01E: return VirtualKey_A;
            case 0x030: return VirtualKey_B;
            case 0x02E: return VirtualKey_C;
            case 0x020: return VirtualKey_D;
            case 0x012: return VirtualKey_E;
            case 0x021: return VirtualKey_F;
            case 0x022: return VirtualKey_G;
            case 0x023: return VirtualKey_H;
            case 0x017: return VirtualKey_I;
            case 0x024: return VirtualKey_J;
            case 0x025: return VirtualKey_K;
            case 0x026: return VirtualKey_L;
            case 0x032: return VirtualKey_M;
            case 0x031: return VirtualKey_N;
            case 0x018: return VirtualKey_O;
            case 0x019: return VirtualKey_P;
            case 0x010: return VirtualKey_Q;
            case 0x013: return VirtualKey_R;
            case 0x01F: return VirtualKey_S;
            case 0x014: return VirtualKey_T;
            case 0x016: return VirtualKey_U;
            case 0x02F: return VirtualKey_V;
            case 0x011: return VirtualKey_W;
            case 0x02D: return VirtualKey_X;
            case 0x015: return VirtualKey_Y;
            case 0x02C: return VirtualKey_Z;

            case 0x01A: return VirtualKey_LEFT_BRACKET;
            case 0x02B: return VirtualKey_BACKSLASH;
            case 0x01B: return VirtualKey_RIGHT_BRACKET;
            case 0x029: return VirtualKey_GRAVE_ACCENT;
            case 0x001: return VirtualKey_ESCAPE;
            case 0x01C: return VirtualKey_ENTER;
            case 0x00F: return VirtualKey_TAB;
            case 0x00E: return VirtualKey_BACKSPACE;
            case 0x152: return VirtualKey_INSERT;
            case 0x153: return VirtualKey_DELETE;

            case 0x14D: return VirtualKey_RIGHT;
            case 0x14B: return VirtualKey_LEFT;
            case 0x150: return VirtualKey_DOWN;
            case 0x148: return VirtualKey_UP;

            case 0x149: return VirtualKey_PAGE_UP;
            case 0x151: return VirtualKey_PAGE_DOWN;
            case 0x147: return VirtualKey_HOME;
            case 0x14F: return VirtualKey_END;
            case 0x03A: return VirtualKey_CAPS_LOCK;
            case 0x046: return VirtualKey_SCROLL_LOCK;
            case 0x145: return VirtualKey_NUM_LOCK;
            case 0x137: return VirtualKey_PRINT_SCREEN;
            case 0x057: return VirtualKey_F11;
            case 0x058: return VirtualKey_F12;
            case 0x076: return VirtualKey_F24;

            case 0x052: return VirtualKey_KP_0;
            case 0x04F: return VirtualKey_KP_1;
            case 0x050: return VirtualKey_KP_2;
            case 0x051: return VirtualKey_KP_3;
            case 0x04B: return VirtualKey_KP_4;
            case 0x04C: return VirtualKey_KP_5;
            case 0x04D: return VirtualKey_KP_6;
            case 0x047: return VirtualKey_KP_7;
            case 0x048: return VirtualKey_KP_8;
            case 0x049: return VirtualKey_KP_9;
            case 0x053: return VirtualKey_KP_DECIMAL;
            case 0x135: return VirtualKey_KP_DIVIDE;
            case 0x037: return VirtualKey_KP_MULTIPLY;
            case 0x04A: return VirtualKey_KP_SUBTRACT;
            case 0x04E: return VirtualKey_KP_ADD;
            case 0x11C: return VirtualKey_KP_ENTER;
            case 0x059: return VirtualKey_KP_EQUAL;

            case 0x02A: return VirtualKey_LEFT_SHIFT;
            case 0x01D: return VirtualKey_LEFT_CONTROL;
            case 0x038: return VirtualKey_LEFT_ALT;
            case 0x15B: return VirtualKey_LEFT_SUPER;

            case 0x036: return VirtualKey_RIGHT_SHIFT;
            case 0x11D: return VirtualKey_RIGHT_CONTROL;
            case 0x138: return VirtualKey_RIGHT_ALT;
            case 0x15C: return VirtualKey_RIGHT_SUPER;

            case 0x110: return VirtualKey_MEDIA_PREVIOUS;
            case 0x119: return VirtualKey_MEDIA_NEXT;
            case 0x122: return VirtualKey_MEDIA_PLAY_PAUSE;
            case 0x124: return VirtualKey_MEDIA_STOP;
            case 0x15D: return VirtualKey_MENU;
            case 0x16A: return VirtualKey_BACK;

            case 0x130: return VirtualKey_VOLUME_UP;
            case 0x12E: return VirtualKey_VOLUME_DOWN;
            case 0x120: return VirtualKey_VOLUME_MUTE;
            default: return VirtualKey_UNKNOWN;
        }
    }

    inline UINT key_scan_code(const UINT vk, const LPARAM data) {
        UINT scan = HIWORD(data) & (KF_EXTENDED | 0xff);
        if (!(scan & 0xff)) {
            const UINT mapped = MapVirtualKeyW(vk, MAPVK_VK_TO_VSC_EX);
            scan |= mapped & 0xff;

            // MapVirtualKey may omit E0 for navigation keys. Keep explicit keypad scans intact.
            if ((mapped & 0xff00) == 0xe000 ||
                (vk >= VK_PRIOR && vk <= VK_DOWN) || vk == VK_INSERT || vk == VK_DELETE || vk == VK_DIVIDE
            ) scan |= KF_EXTENDED;
        }

        // Normalize alternate sequences used by Alt+PrintScreen, Ctrl+Pause and IMEs.
        if (vk == VK_SNAPSHOT)
            return 0x137;
        if (vk == VK_NUMLOCK)
            return 0x145;
        if (scan == 0x146)
            return 0x045;
        if (scan == 0x136)
            return 0x036;
        return scan;
    }

    inline KOptional<KString> key_characters(const UINT vk, const UINT scan) {
        BYTE state[256]{};
        if (!GetKeyboardState(state))
            return {};

        // TranslateMessage owns the dead-key state. Only preview the active layout.
        constexpr UINT preserve_state = 4;
        WCHAR text[16]{};
        const int length = ToUnicode(vk, scan & 0xff, state, text, std::size(text), preserve_state);
        if (length <= 0)
            return {};
        return KOptional(wchar_to_kstring(text, length));
    }

    inline void handle_key_message(
        const HWND& hwnd,
        const CallbackContainer& callbacks,
        const UINT msg,
        const UINT vk,
        const LPARAM data
    ) {
        const UINT scan = key_scan_code(vk, data);
        const auto key = translate_key(scan);
        const auto modifiers = get_modifier_keys();
        const auto characters = key_characters(vk, scan);

        // Window messages do not identify individual keyboards.
        constexpr std::int32_t device_id = 0;
        if (msg == WM_KEYUP || msg == WM_SYSKEYUP) {
            callbacks.on_key_up->invoke(key, device_id, scan, characters, modifiers);
            return;
        }

        if (!(HIWORD(data) & KF_REPEAT))
            callbacks.on_key_down->invoke(key, device_id, scan, characters, modifiers);

        // Match macOS flagsChanged: modifiers do not generate typed events.
        if (vk == VK_SHIFT || vk == VK_CONTROL || vk == VK_MENU || vk == VK_LWIN || vk == VK_RWIN || vk == VK_CAPITAL)
            return;

        // on_key_down or a previous repeat can destroy the window, so check it every iteration.
        for (UINT i = 0; hwnd && i < LOWORD(data); ++i)
            callbacks.on_key_typed->invoke(key, device_id, scan, characters, modifiers);
    }
}
