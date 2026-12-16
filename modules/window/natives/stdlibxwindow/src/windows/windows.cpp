#include "windows.hpp"
#include <memory>

// Redirect events to WindowHandle
static LRESULT CALLBACK WndProc(const HWND hwnd, const UINT msg, const WPARAM wParam, const LPARAM lParam) {
    WindowHandle* window;

    if (msg == WM_NCCREATE) {
        const auto cs = reinterpret_cast<CREATESTRUCTW*>(lParam);
        window = static_cast<WindowHandle*>(cs->lpCreateParams);
        window->hwnd = hwnd;

        SetWindowLongPtrW(hwnd, GWLP_USERDATA, reinterpret_cast<LONG_PTR>(window));
    } else
        window = reinterpret_cast<WindowHandle*>(GetWindowLongPtrW(hwnd, GWLP_USERDATA));

    if (window) {
        if (msg == WM_NCDESTROY)
            SetWindowLongPtrW(hwnd, GWLP_USERDATA, 0);
        return window->handle_message(msg, wParam, lParam);
    }
    return DefWindowProcW(hwnd, msg, wParam, lParam);
}

void init_application() {
    SetProcessDpiAwarenessContext(
        DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2
    );
    EnableMouseInPointer(TRUE);

    WNDCLASSW wc = {};
    wc.lpfnWndProc = WndProc;
    wc.hInstance = GetModuleHandle(nullptr);
    wc.lpszClassName = L"stdlibx-window";
    RegisterClassW(&wc);
}

bool is_event_compatible_thread() {
    return true;
}

void run_on_event_compatible_thread(std::shared_ptr<ApplicationThreadCallback> runnable) {
    runnable->invoke();
}

void poll_message() {
    MSG msg = {};
    while(PeekMessageW(&msg, nullptr, 0, 0, PM_REMOVE)){
        TranslateMessage(&msg);
        DispatchMessageW(&msg);
    }
}

static HANDLE wake_event() {
    static const std::unique_ptr<void, decltype(&CloseHandle)> event(
        CreateEventW(nullptr, FALSE, FALSE, nullptr), &CloseHandle
    );
    return event.get();
}

void wait_message(const std::int32_t timeout_ms) {
    const HANDLE event = wake_event();
    const DWORD timeout = timeout_ms == -1
        ? INFINITE
        : static_cast<DWORD>(timeout_ms);

    MsgWaitForMultipleObjectsEx(
        1, &event, timeout,
        QS_ALLINPUT, MWMO_INPUTAVAILABLE
    );
    poll_message();
}

void post_empty_message() {
    if (const HANDLE event = wake_event())
        SetEvent(event);
}
