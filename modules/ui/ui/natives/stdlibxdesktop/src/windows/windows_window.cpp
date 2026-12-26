#include "touchpad.hpp"

namespace {
    struct WindowHandleImpl : WindowHandle {
        CallbackContainer callbacks;
        float min_width = 0.f, min_height = 0.f;
        float max_width = FLT_MAX, max_height = FLT_MAX;
        HCURSOR cursor;
        HMONITOR last_monitor;
        ComPtr<Touchpad> touchpad;
        bool com_initialized = false;

        explicit WindowHandleImpl(CallbackContainer&& callbacks) : callbacks(std::move(callbacks)) {
            this->cursor = LoadCursor(nullptr, IDC_ARROW);
            this->last_monitor = nullptr;

            if (CreateWindowW(
                L"stdlibx-window", L"",
                WS_OVERLAPPEDWINDOW,
                CW_USEDEFAULT, CW_USEDEFAULT,
                400, 400,
                nullptr, nullptr, GetModuleHandle(nullptr),
                this
            )) {
                last_monitor = MonitorFromWindow(hwnd, MONITOR_DEFAULTTONEAREST);
                WindowHandleImpl::set_size(400.f, 400.f);

                const auto hr = CoInitializeEx(nullptr, COINIT_APARTMENTTHREADED);
                com_initialized = SUCCEEDED(hr);
                if (com_initialized || hr == RPC_E_CHANGED_MODE) {
                    touchpad.Attach(new Touchpad(hwnd, this->callbacks));
                    if (!touchpad->init())
                        release_touchpad();
                }
            }
        }

        void release_touchpad() {
            const ComPtr<Touchpad> current = std::move(touchpad);
            if (current) current->close();
        }

        SIZE frame_size() const {
            RECT rect = {};
            const DWORD style = GetWindowLongW(hwnd, GWL_STYLE);
            const DWORD ex_style = GetWindowLongW(hwnd, GWL_EXSTYLE);
            const UINT dpi = compat::GetDpiForWindow(hwnd);

            if (!compat::AdjustWindowRectExForDpi(&rect, style, FALSE, ex_style, dpi))
                return {};
            return { rect.right - rect.left, rect.bottom - rect.top };
        }

        WindowHandleType get_type() override {
            return WINDOWS;
        }

        std::int64_t get_handle1() override {
            return reinterpret_cast<std::int64_t>(hwnd);
        }

        std::int64_t get_handle2() override {
            return 0;
        }

        KString get_display_id() override {
            return get_monitor_id(MonitorFromWindow(hwnd, MONITOR_DEFAULTTONEAREST));
        }

        float get_dpi() override {
            const UINT dpi = compat::GetDpiForWindow ? compat::GetDpiForWindow(hwnd) : 0;
            return dpi ? static_cast<float>(dpi) / USER_DEFAULT_SCREEN_DPI : 1.f;
        }

        void request_close() override {
            PostMessage(hwnd, WM_CLOSE, 0, 0);
        }

        void request_focus() override {
            if (IsIconic(hwnd))
                ShowWindow(hwnd, SW_RESTORE);
            SetForegroundWindow(hwnd);
        }

        void set_visibility(const bool value) override {
            ShowWindow(hwnd, value ? SW_SHOW : SW_HIDE);
        }

        void set_title(const KString value) override {
            SetWindowTextW(hwnd, kstring_to_wstring(value).c_str());
        }

        void set_position(const float x, const float y) override {
            const float scale = get_dpi();
            SetWindowPos(
                hwnd, nullptr,
                pixels(x, scale), pixels(y, scale),
                0, 0,
                SWP_NOSIZE | SWP_NOZORDER | SWP_NOACTIVATE
            );
            UpdateWindow(hwnd);
        }

        void set_size(const float width, const float height) override {
            const float scale = get_dpi();
            const SIZE frame = frame_size();
            SetWindowPos(
                hwnd, nullptr, 0, 0,
                pixels(std::clamp(width, min_width, (std::max)(min_width, max_width)), scale, frame.cx),
                pixels(std::clamp(height, min_height, (std::max)(min_height, max_height)), scale, frame.cy),
                SWP_NOMOVE | SWP_NOZORDER | SWP_NOACTIVATE
            );
            UpdateWindow(hwnd);
        }

        void set_min_size(const float width, const float height) override {
            this->min_width = width;
            this->min_height = height;
        }

        void set_max_size(const float width, const float height) override {
            this->max_width = width;
            this->max_height = height;
        }

        void set_cursor(const Cursor value) override {
            cursor = LoadCursor(nullptr, find_cursor(value));

            POINT point = {};
            RECT rect = {};
            if (GetCursorPos(&point) &&
                WindowFromPoint(point) == hwnd &&
                ScreenToClient(hwnd, &point) &&
                GetClientRect(hwnd, &rect) &&
                PtInRect(&rect, point)
            ) SetCursor(cursor);
        }

        void set_style_flag(const LONG flag, const bool value) const {
            const LONG style = GetWindowLongW(hwnd, GWL_STYLE);
            const LONG updated = value ? style | flag : style & ~flag;
            if (style == updated)
                return;

            UINT flags = SWP_NOMOVE | SWP_NOZORDER | SWP_NOACTIVATE | SWP_FRAMECHANGED;
            RECT rect = {};
            if (IsIconic(hwnd) || IsZoomed(hwnd)) {
                flags |= SWP_NOSIZE;
            } else {
                if (!GetClientRect(hwnd, &rect))
                    return;
                const DWORD ex_style = GetWindowLongW(hwnd, GWL_EXSTYLE);
                const UINT dpi = compat::GetDpiForWindow(hwnd);
                if (!compat::AdjustWindowRectExForDpi(&rect, updated, FALSE, ex_style, dpi))
                    return;
            }

            SetLastError(ERROR_SUCCESS);
            if (!SetWindowLongW(hwnd, GWL_STYLE, updated) && GetLastError() != ERROR_SUCCESS)
                return;

            SetWindowPos(
                hwnd, nullptr,
                0, 0,
                rect.right - rect.left, rect.bottom - rect.top,
                flags
            );
        }

        void set_minimizable(const bool value) override {
            set_style_flag(WS_MINIMIZEBOX, value);
        }

        void set_maximizable(const bool value) override {
            set_style_flag(WS_MAXIMIZEBOX, value);
        }

        void set_closeable(const bool value) override {
            EnableMenuItem(
                GetSystemMenu(hwnd, FALSE), SC_CLOSE,
                MF_BYCOMMAND | (value ? MF_ENABLED : MF_DISABLED | MF_GRAYED)
            );
        }

        void set_resizable(const bool value) override {
            set_style_flag(WS_THICKFRAME, value);
        }

        void set_enabled(const bool value) override {
            EnableWindow(hwnd, value);
        }

        LRESULT handle_message(const UINT msg, const WPARAM wParam, const LPARAM lParam) override {
            switch (msg){
                case WM_CLOSE: {
                    if (callbacks.on_closing->invoke())
                        DestroyWindow(hwnd);
                    return 0;
                }
                case WM_DESTROY:
                    release_touchpad();
                    break;
                case WM_NCDESTROY: {
                    if (com_initialized) CoUninitialize();
                    const auto callback = std::move(callbacks.on_closed);
                    const LRESULT result = DefWindowProcW(hwnd, msg, wParam, lParam);

                    hwnd = nullptr;
                    callback->invoke();
                    return result;
                }
                case DM_POINTERHITTEST:
                    if (touchpad && touchpad->hit_test(GET_POINTERID_WPARAM(wParam)))
                        return 0;
                    break;
                case WM_TIMER: {
                    if (touchpad && touchpad->tick(wParam))
                        return 0;
                    break;
                }
                case WM_SIZE: {
                    if (touchpad && !touchpad->resize())
                        release_touchpad();

                    RECT client = {};
                    const float scale = get_dpi();
                    if (GetClientRect(hwnd, &client))
                        callbacks.on_resize->invoke(client.right / scale, client.bottom / scale);
                    break;
                }
                case WM_MOVE: {
                    RECT rect{};
                    const float scale = get_dpi();
                    if (GetWindowRect(hwnd, &rect))
                        callbacks.on_move->invoke(rect.left / scale, rect.top / scale);

                    const HMONITOR monitor = MonitorFromWindow(hwnd, MONITOR_DEFAULTTONEAREST);
                    if(this->last_monitor != monitor){
                        this->last_monitor = monitor;
                        callbacks.on_display_changed->invoke(get_monitor_id(monitor));
                    }
                    break;
                }
                case WM_SETCURSOR: {
                    if (LOWORD(lParam) == HTCLIENT) {
                        SetCursor(cursor);
                        return TRUE;
                    }
                    break;
                }
                case WM_GETMINMAXINFO: {
                    const auto info = reinterpret_cast<LPMINMAXINFO>(lParam);
                    const float scale = get_dpi();
                    const SIZE frame = frame_size();

                    if (min_width > 0)
                        info->ptMinTrackSize.x = pixels(min_width, scale, frame.cx);
                    if (min_height > 0)
                        info->ptMinTrackSize.y = pixels(min_height, scale, frame.cy);
                    if (max_width < FLT_MAX)
                        info->ptMaxTrackSize.x = pixels((std::max)(min_width, max_width), scale, frame.cx);
                    if (max_height < FLT_MAX)
                        info->ptMaxTrackSize.y = pixels((std::max)(min_height, max_height), scale, frame.cy);
                    return 0;
                }
                case WM_KILLFOCUS:
                case WM_SETFOCUS: {
                    callbacks.on_focus->invoke(msg == WM_SETFOCUS);
                    break;
                }
                case WM_POINTERENTER:
                case WM_POINTERLEAVE:
                case WM_POINTERDOWN:
                case WM_POINTERUPDATE:
                case WM_POINTERUP:
                case WM_POINTERWHEEL:
                case WM_POINTERHWHEEL:
                case WM_POINTERCAPTURECHANGED: {
                    const int32_t id = GET_POINTERID_WPARAM(wParam);
                    POINTER_INFO info = {};
                    
                    if (msg == WM_POINTERCAPTURECHANGED ||
                        !GetPointerInfo(id, &info) ||
                        (info.pointerFlags & POINTER_FLAG_CANCELED) ||
                        !ScreenToClient(hwnd, &info.ptPixelLocation)
                    ) {
                        if (touchpad && touchpad->gesture.mouse_id == id)
                            touchpad->gesture.mouse_id = -1;
                        callbacks.on_pointer_cancel->invoke(id, get_modifier_keys());
                        return 0;
                    }

                    PointerType type;
                    switch (info.pointerType) {
                        case PT_MOUSE: type = MOUSE; break;
                        case PT_TOUCH: type = TOUCH; break;
                        case PT_PEN:   type = PEN;   break;
                        default: return 0;
                    }

                    const float scale = get_dpi();
                    const float x = info.ptPixelLocation.x / scale, y = info.ptPixelLocation.y / scale;
                    const auto modifiers = get_modifier_keys();

                    if (touchpad && type == MOUSE)
                        touchpad->gesture.mouse_id = msg == WM_POINTERLEAVE ? -1 : id;

                    if (msg == WM_POINTERLEAVE) {
                        if (!(info.pointerFlags & POINTER_FLAG_INCONTACT))
                            callbacks.on_pointer_leave->invoke(id, type, x, y, modifiers);
                        return 0;
                    }

                    if (msg == WM_POINTERENTER) {
                        callbacks.on_pointer_enter->invoke(id, type, x, y, modifiers);
                        return 0;
                    }

                    if (msg == WM_POINTERWHEEL || msg == WM_POINTERHWHEEL) {
                        const float delta = GET_WHEEL_DELTA_WPARAM(wParam) / 10.f;
                        callbacks.on_pointer_scroll->invoke(id, type, x, y,
                            msg == WM_POINTERHWHEEL ? delta : 0.f,
                            msg == WM_POINTERWHEEL ? delta : 0.f, modifiers);
                        return 0;
                    }

                    // Additional mouse buttons can change during WM_POINTERUPDATE.
                    const auto change = info.ButtonChangeType;
                    if (change >= POINTER_CHANGE_FIRSTBUTTON_DOWN && change <= POINTER_CHANGE_FIFTHBUTTON_UP) {
                        const int offset = change - POINTER_CHANGE_FIRSTBUTTON_DOWN;
                        const auto& callback = offset % 2 == 0 ?
                            callbacks.on_pointer_down :
                            callbacks.on_pointer_up;
                        callback->invoke(id, type, x, y, offset / 2, modifiers);

                    } else if (msg == WM_POINTERUPDATE) {
                        callbacks.on_pointer_move->invoke(id, type, x, y, modifiers);

                    } else if (change == POINTER_CHANGE_NONE && type != MOUSE) {
                        const auto& callback = msg == WM_POINTERDOWN ?
                            callbacks.on_pointer_down :
                            callbacks.on_pointer_up;
                        callback->invoke(id, type, x, y, 0, modifiers);
                    }
                    return 0;
                }
                case WM_KEYDOWN:
                case WM_SYSKEYDOWN:
                case WM_KEYUP:
                case WM_SYSKEYUP: {
                    int scancode = HIWORD(lParam) & (KF_EXTENDED | 0xff);
                    if (!scancode)
                        scancode = MapVirtualKeyW(static_cast<UINT>(wParam), MAPVK_VK_TO_VSC);

                    // HACK: Alt+PrtSc has a different scancode than just PrtSc
                    if (scancode == 0x54)
                        scancode = 0x137;

                    // HACK: Ctrl+Pause has a different scancode than just Pause
                    if (scancode == 0x146)
                        scancode = 0x45;

                    // HACK: CJK IME sets the extended bit for right Shift
                    if (scancode == 0x136)
                        scancode = 0x36;

                    BYTE keyboardState[256]{};
                    WCHAR unicodeBuffer[16]{};
                    int bufferLength = 0;

                    if (GetKeyboardState(keyboardState)) {
                        bufferLength = ToUnicode(
                            static_cast<UINT>(wParam), scancode,
                            keyboardState, unicodeBuffer,
                            std::size(unicodeBuffer), 4
                        );
                    }
                    const auto unicodeString = bufferLength > 0
                        ? KOptional(wchar_to_kstring(unicodeBuffer, bufferLength))
                        : KOptional<KString>();

                    if(HIWORD(lParam) & KF_UP){
                        callbacks.on_key_up->invoke(
                            translate_key(scancode),
                            scancode,
                            std::move(unicodeString),
                            get_modifier_keys()
                        );
                    } else {
                        if (!(HIWORD(lParam) & KF_REPEAT)) {
                            callbacks.on_key_down->invoke(
                                translate_key(scancode),
                                scancode,
                                unicodeString,
                                get_modifier_keys()
                            );
                        }
                        callbacks.on_key_typed->invoke(
                            translate_key(scancode),
                            scancode,
                            std::move(unicodeString),
                            get_modifier_keys()
                        );
                    }
                    break;
                }
                case WM_DPICHANGED: {
                    const auto rect = reinterpret_cast<RECT*>(lParam);
                    SetWindowPos(
                        hwnd, nullptr,
                        rect->left,
                        rect->top,
                        rect->right - rect->left,
                        rect->bottom - rect->top,
                        SWP_NOZORDER
                    );
                    callbacks.on_dpi_changed->invoke(get_dpi());
                    return 0;
                }
                case WM_NCCALCSIZE: {
                    /*
                    int style = wrapper->style;

                    if (wParam == TRUE && style != 0) {
                        auto& params = *reinterpret_cast<NCCALCSIZE_PARAMS*>(lParam);

                        if (IsMaximized(hwnd)) {
                            MONITORINFO info {};
                            info.cbSize = sizeof(MONITORINFO);
                            GetMonitorInfo(MonitorFromRect(params.rgrc, MONITOR_DEFAULTTONEAREST), &info);

                            params.rgrc[0] = info.rcWork;
                        } else if(style == 2)
                            params.rgrc[0].right -= 1;
                        return 0;
                    }*/
                    break;
                }
                /*
                case WM_PAINT: {
                     wrapper->onPaintDirtyCallback->call();
                     break;
                }
                case WM_SETTINGCHANGE: {
                    if(wcscmp((wchar_t*)lParam, L"ImmersiveColorSet") == 0)
                        updateTheme(hwnd, wrapper->theme);

                    break;
                }
                */
                default: break;
            }
            return DefWindowProcW(hwnd, msg, wParam, lParam);
        }
    };
}

IWindowHandle* IWindowHandle::_create(CallbackContainer callbacks) {
    return new WindowHandleImpl(std::move(callbacks));
}