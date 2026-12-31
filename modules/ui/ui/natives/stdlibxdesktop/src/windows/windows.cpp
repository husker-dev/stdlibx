#include "windows.hpp"

namespace stdlibx_ui_desktop {
    static HANDLE wake_event = nullptr;

    void init_application() {
        compat::init();
        EnableMouseInPointer(TRUE);
        register_window_class();

        if (!wake_event)
            wake_event = CreateEventW(nullptr, FALSE, FALSE, nullptr);
    }

    bool is_event_compatible_thread() {
        return true;
    }

    void run_on_event_compatible_thread(std::shared_ptr<ApplicationThreadCallback> runnable) {
        runnable->invoke();
    }

    WindowHandleType get_window_type() {
        return WINDOWS;
    }

    bool poll_message() {
        MSG msg{};
        while (PeekMessageW(&msg, nullptr, 0, 0, PM_REMOVE)) {
            if (msg.message == WM_QUIT)
                return false;
            TranslateMessage(&msg);
            DispatchMessageW(&msg);
        }
        return true;
    }

    bool wait_message(const std::int32_t timeout_ms) {
        if (!wake_event)
            return false;
        const DWORD timeout = timeout_ms < 0
            ? INFINITE
            : static_cast<DWORD>(timeout_ms);

        if (MsgWaitForMultipleObjectsEx(
            1, &wake_event, timeout,
            QS_ALLINPUT, MWMO_INPUTAVAILABLE
        ) == WAIT_FAILED) return false;

        return poll_message();
    }

    void post_empty_message() {
        if (wake_event)
            SetEvent(wake_event);
    }
}