#include "touchpad.hpp"
#include "cursor.hpp"
#include "keyboard.hpp"
#include <new>

namespace stdlibx_ui_desktop {
    namespace {
        constexpr wchar_t window_class_name[] = L"stdlibx-window";
        constexpr wchar_t resize_pending[] = L"stdlibx.ResizePending";

        struct WindowHandleImpl final : IWindowHandle {
            HWND hwnd = nullptr;
            CallbackContainer callbacks;

            WindowPointers pointers;
            ComPtr<Touchpad> touchpad;
            bool synchronized_layout = false;
            bool com_initialized = false;

            float min_width = 0.f;
            float min_height = 0.f;
            float max_width = FLT_MAX;
            float max_height = FLT_MAX;

            int32_t cursor_type = Cursor_DEFAULT;
            int cursor_size = 0;
            HCURSOR cursor = nullptr;
            HMONITOR cursor_monitor = nullptr;

            HMONITOR last_monitor = nullptr;

            bool initialized = false, closing = false;

            explicit WindowHandleImpl(CallbackContainer&& callbacks) : callbacks(std::move(callbacks)) {
                update_cursor(USER_DEFAULT_SCREEN_DPI);
            }

            void initialize() {
                last_monitor = MonitorFromWindow(hwnd, MONITOR_DEFAULTTONEAREST);
                set_size(400.f, 400.f);
                if (!hwnd)
                    return;

                initialized = true;
                const auto hr = CoInitializeEx(nullptr, COINIT_APARTMENTTHREADED);
                com_initialized = SUCCEEDED(hr);
                if (com_initialized || hr == RPC_E_CHANGED_MODE) {
                    touchpad.Attach(new Touchpad(hwnd, callbacks, pointers));
                    if (!touchpad->init())
                        release_touchpad();
                }

                // Enable hidden Windows hack to enable resizing synchronization
                if (hwnd && compat::EnableSynchronizedLayout && compat::NtUserLayoutCompleted)
                    synchronized_layout = compat::EnableSynchronizedLayout(hwnd);
            }

            void release_touchpad() {
                if (const auto current = std::move(touchpad))
                    current->close();
            }

            SIZE frame_size() const {
                RECT rect = {};
                const DWORD style = GetWindowLongW(hwnd, GWL_STYLE);
                const DWORD ex_style = GetWindowLongW(hwnd, GWL_EXSTYLE);
                if (!compat::adjust_frame(hwnd, rect, style, ex_style))
                    return {};
                return { rect.right - rect.left, rect.bottom - rect.top };
            }

            KArray<std::int64_t> get_handles() override {
                return KArray<std::int64_t>{reinterpret_cast<std::int64_t>(hwnd), 0};
            }

            KString get_display_id() override {
                return get_monitor_id(MonitorFromWindow(hwnd, MONITOR_DEFAULTTONEAREST));
            }

            float get_dpi() override {
                return static_cast<float>(compat::window_dpi(hwnd)) / USER_DEFAULT_SCREEN_DPI;
            }

            void request_close() override {
                if (hwnd)
                    PostMessageW(hwnd, WM_CLOSE, 0, 0);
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
            }

            void set_min_size(const float width, const float height) override {
                this->min_width = width;
                this->min_height = height;
            }

            void set_max_size(const float width, const float height) override {
                this->max_width = width;
                this->max_height = height;
            }

            void update_cursor(UINT dpi) {
                const int size = compat::cursor_size(dpi);
                if (size == cursor_size)
                    return;
                cursor_size = size;
                cursor = load_window_cursor(cursor_type, size);
            }

            void update_pointer_cursor(POINT point) {
                cursor_monitor = MonitorFromPoint(point, MONITOR_DEFAULTTONEAREST);
                update_cursor(compat::pointer_dpi(hwnd, cursor_monitor));
                SetCursor(cursor);
            }

            void set_cursor(std::int32_t value) override {
                cursor_type = value;
                cursor_size = 0;
                refresh_cursor();
            }

            void refresh_cursor() {
                update_cursor(compat::window_dpi(hwnd));

                POINT point = {};
                RECT rect = {};
                if (!GetCursorPos(&point) || WindowFromPoint(point) != hwnd)
                    return;
                POINT client = point;
                if (ScreenToClient(hwnd, &client) && GetClientRect(hwnd, &rect) && PtInRect(&rect, client))
                    update_pointer_cursor(point);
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
                    if (!compat::adjust_frame(hwnd, rect, updated, ex_style))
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

            LRESULT handle_message(const UINT msg, const WPARAM wParam, const LPARAM lParam) {
                switch (msg) {
                    case WM_CLOSE: {
                        if (!initialized || closing)
                            return 0;
                        closing = true;

                        if (callbacks.on_closing->invoke() && hwnd)
                            DestroyWindow(hwnd);
                        closing = false;
                        return 0;
                    }
                    case WM_NCDESTROY: {
                        if (synchronized_layout)
                            RemovePropW(hwnd, resize_pending);
                        release_touchpad();

                        if (initialized)
                            callbacks.on_closed->invoke();

                        const LRESULT result = DefWindowProcW(hwnd, msg, wParam, lParam);
                        hwnd = nullptr;

                        if (com_initialized)
                            CoUninitialize();

                        return result;
                    }
                    case DM_POINTERHITTEST:
                        if (const auto current = touchpad; current && current->hit_test(GET_POINTERID_WPARAM(wParam)))
                            return 0;
                        break;
                    case WM_TIMER: {
                        if (const auto current = touchpad; current && current->tick(wParam))
                            return 0;
                        break;
                    }
                    case WM_SIZE: {
                        if (const auto current = touchpad; current && !current->resize())
                            release_touchpad();

                        if (!hwnd || wParam == SIZE_MINIMIZED)
                            return 0;

                        RECT client = {};
                        const float scale = get_dpi();

                        // Windows handles window content resizing poorly,
                        // so we use a hidden hack to ensure synchronization.
                        // Specifically, we set a "pending resize" property that allows the content
                        // to properly complete its frame (for example, by calling glFinish).
                        // ...
                        const bool sync = synchronized_layout && !GetPropW(hwnd, resize_pending);
                        if (sync)
                            SetPropW(hwnd, resize_pending, hwnd);

                        if (GetClientRect(hwnd, &client))
                            callbacks.on_resize->invoke(client.right / scale, client.bottom / scale);

                        // ...
                        // Remove "pending resize" property
                        // and notify Windows that the resizing is complete
                        if (sync && hwnd) {
                            RemovePropW(hwnd, resize_pending);
                            compat::NtUserLayoutCompleted(hwnd);
                        }
                        break;
                    }
                    case WM_DISPLAYCHANGE:
                        last_monitor = MonitorFromWindow(hwnd, MONITOR_DEFAULTTONEAREST);
                        callbacks.on_display_changed->invoke(get_monitor_id(last_monitor));
                        return 0;
                    case WM_MOVE: {
                        if (IsIconic(hwnd))
                            return 0;

                        RECT rect {};
                        const float scale = get_dpi();
                        if (GetWindowRect(hwnd, &rect))
                            callbacks.on_move->invoke(rect.left / scale, rect.top / scale);

                        if (!hwnd)
                            return 0;
                        const HMONITOR monitor = MonitorFromWindow(hwnd, MONITOR_DEFAULTTONEAREST);
                        if (last_monitor != monitor) {
                            this->last_monitor = monitor;
                            callbacks.on_display_changed->invoke(get_monitor_id(monitor));
                        }
                        break;
                    }
                    case WM_SETCURSOR: {
                        if (reinterpret_cast<HWND>(wParam) == hwnd && LOWORD(lParam) == HTCLIENT) {
                            POINT point {};
                            if (GetCursorPos(&point))
                                update_pointer_cursor(point);
                            else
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
                        if (msg == WM_KILLFOCUS)
                            pointers.clicks.reset();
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
                    case WM_POINTERCAPTURECHANGED:
                        // During a drag the captured mouse may not generate WM_SETCURSOR.
                        if (msg == WM_POINTERUPDATE && pointers.mouse_id == GET_POINTERID_WPARAM(wParam) && cursor && GetCursor() == cursor) {
                            const POINT point {GET_X_LPARAM(lParam), GET_Y_LPARAM(lParam)};
                            if (MonitorFromPoint(point, MONITOR_DEFAULTTONEAREST) != cursor_monitor)
                                update_pointer_cursor(point);
                        }

                        // Pen hover can reach the client area without WM_SETCURSOR.
                        if (pointers.handle(hwnd, callbacks, msg, wParam, get_dpi(), [&](const POINT screen) {
                            if (
                                msg == WM_POINTERENTER || GetCursor() != cursor ||
                                MonitorFromPoint(screen, MONITOR_DEFAULTTONEAREST) != cursor_monitor
                            ) update_pointer_cursor(screen);
                        })) return 0;
                        break;
                    case WM_KEYDOWN:
                    case WM_SYSKEYDOWN:
                    case WM_KEYUP:
                    case WM_SYSKEYUP:
                        handle_key_message(hwnd, callbacks, msg, static_cast<UINT>(wParam), lParam);
                        break;
                    case WM_DPICHANGED: {
                        const RECT rect = *reinterpret_cast<const RECT*>(lParam);
                        update_cursor(LOWORD(wParam));
                        callbacks.on_dpi_changed->invoke(static_cast<float>(LOWORD(wParam)) / USER_DEFAULT_SCREEN_DPI);
                        if (!hwnd)
                            return 0;

                        SetWindowPos(
                            hwnd, nullptr,
                            rect.left, rect.top,
                            rect.right - rect.left, rect.bottom - rect.top,
                            SWP_NOZORDER | SWP_NOACTIVATE
                        );
                        if (hwnd)
                            refresh_cursor();
                        return 0;
                    }
                    default: break;
                }
                return hwnd ? DefWindowProcW(hwnd, msg, wParam, lParam) : 0;
            }
        };

        LRESULT CALLBACK WndProc(const HWND hwnd, const UINT msg, const WPARAM wParam, const LPARAM lParam) {
            using WindowRef = std::shared_ptr<WindowHandleImpl>;
            WindowRef* ref;

            // Place WindowHandleImpl into GWLP_USERDATA on WM_NCCREATE and clear on WM_NCDESTROY
            if (msg == WM_NCCREATE) {
                const auto cs = reinterpret_cast<CREATESTRUCTW*>(lParam);
                if (!cs->lpCreateParams)
                    return FALSE;

                ref = new (std::nothrow) WindowRef(*static_cast<WindowRef*>(cs->lpCreateParams));
                if (!ref)
                    return FALSE;

                SetLastError(ERROR_SUCCESS);
                if (!SetWindowLongPtrW(hwnd, GWLP_USERDATA, reinterpret_cast<LONG_PTR>(ref)) &&
                    GetLastError() != ERROR_SUCCESS) {
                    delete ref;
                    return FALSE;
                }
                (*ref)->hwnd = hwnd;
            } else {
                ref = reinterpret_cast<WindowRef*>(GetWindowLongPtrW(hwnd, GWLP_USERDATA));
                if (!ref)
                    return DefWindowProcW(hwnd, msg, wParam, lParam);
            }

            // Keep the object alive until WM_NCDESTROY.
            const auto window = *ref;
            if (msg == WM_NCDESTROY) {
                SetWindowLongPtrW(hwnd, GWLP_USERDATA, 0);
                delete ref;
            }
            return window->handle_message(msg, wParam, lParam);
        }
    }

    void register_window_class() {
        WNDCLASSW wc{};
        wc.style = CS_OWNDC;
        wc.lpfnWndProc = WndProc;
        wc.hInstance = GetModuleHandleW(nullptr);
        wc.lpszClassName = window_class_name;
        RegisterClassW(&wc);
    }

    std::shared_ptr<IWindowHandle> IWindowHandle::_create(CallbackContainer callbacks) {
        auto window = std::make_shared<WindowHandleImpl>(std::move(callbacks));
        if (CreateWindowW(
            window_class_name, L"",
            WS_OVERLAPPEDWINDOW,
            CW_USEDEFAULT, CW_USEDEFAULT,
            400, 400,
            nullptr, nullptr,
            GetModuleHandleW(nullptr), &window
        )) window->initialize();
        return window;
    }
}
