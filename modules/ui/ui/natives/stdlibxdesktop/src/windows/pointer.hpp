#pragma once

#include "click.hpp"
#include <unordered_map>

namespace stdlibx_ui_desktop {
    // Kotlin expects Int IDs. Preserve distinct 64-bit device handles on the UI thread.
    inline int32_t pointer_device_id(const HANDLE device) {
        if (!device || device == INVALID_HANDLE_VALUE)
            return 0;
        thread_local std::unordered_map<HANDLE, int32_t> devices;
        return devices.try_emplace(device, static_cast<int32_t>(devices.size() + 1)).first->second;
    }

    struct PointerSample {
        int32_t id, device, type;
        float x, y;
        float pressure = 0, tilt_x = 0, tilt_y = 0, twist = 0;
        float width = 1, height = 1;

        // WM_POINTER does not expose the pen's distance from the digitizer.
        static constexpr float distance = 0;

        void apply_touch(const POINTER_TOUCH_INFO& touch, const float scale) {
            if (touch.touchMask & TOUCH_MASK_PRESSURE)
                pressure = (std::min)(1.f, touch.pressure / 1024.f);

            if (touch.touchMask & TOUCH_MASK_CONTACTAREA) {
                const auto& r = touch.rcContact;
                if (r.right > r.left)
                    width = (r.right - r.left) / scale;
                if (r.bottom > r.top)
                    height = (r.bottom - r.top) / scale;
            }
        }

        void apply_pen(const POINTER_PEN_INFO& pen) {
            if (pen.penFlags & (PEN_FLAG_ERASER | PEN_FLAG_INVERTED))
                type = PointerType_ERASER;
            if (pen.penMask & PEN_MASK_PRESSURE)
                pressure = (std::min)(1.f, pen.pressure / 1024.f);
            if (pen.penMask & PEN_MASK_TILT_X)
                tilt_x = static_cast<float>(pen.tiltX);
            if (pen.penMask & PEN_MASK_TILT_Y)
                tilt_y = static_cast<float>(pen.tiltY);
            if (pen.penMask & PEN_MASK_ROTATION)
                twist = static_cast<float>(pen.rotation);
        }

        void send(const std::shared_ptr<OnPointerCallback>& callback, const int32_t mods) const {
            callback->invoke(
                id, device, type, x, y,
                pressure, tilt_x, tilt_y, twist, distance, width, height,
                mods
            );
        }

        void dispatch(
            const CallbackContainer& events,
            const UINT msg,
            const WPARAM param,
            const POINTER_INFO& info,
            int32_t mods,
            const HWND& hwnd,
            ClickTracker& clicks
        ) const {
            const auto point = info.ptPixelLocation;
            const auto change = info.ButtonChangeType;
            switch (msg) {
                case WM_POINTERENTER: return send(events.on_pointer_enter, mods);
                case WM_POINTERLEAVE: return send(events.on_pointer_leave, mods);
                case WM_POINTERWHEEL:
                case WM_POINTERHWHEEL: {
                    const float delta = GET_WHEEL_DELTA_WPARAM(param) / 10.f;
                    events.on_pointer_scroll->invoke(
                        id, device, type, x, y,
                        msg == WM_POINTERHWHEEL ? delta : 0.f,
                        msg == WM_POINTERWHEEL ? delta : 0.f, mods
                    );
                    return;
                }
                default: break;
            }

            // Chorded mouse buttons also change during WM_POINTERUPDATE.
            int button = 0;
            bool down = msg == WM_POINTERDOWN;

            if (change >= POINTER_CHANGE_FIRSTBUTTON_DOWN && change <= POINTER_CHANGE_FIFTHBUTTON_UP) {
                const int offset = change - POINTER_CHANGE_FIRSTBUTTON_DOWN;
                down = offset % 2 == 0;
                button = offset / 2;

                if ((type == PointerType_PEN || type == PointerType_ERASER) && (button == 1 || button == 2))
                    button += 4; // BUTTON_STYLUS_PRIMARY or BUTTON_STYLUS_SECONDARY
            } else if (msg == WM_POINTERUPDATE)
                return send(events.on_pointer_move, mods);

            const auto send_button = [&](const auto& callback, int count) {
                callback->invoke(
                    id, device, type, x, y, button,
                    pressure, tilt_x, tilt_y, twist, distance, width, height,
                    count, mods
                );
            };
            if (down) {
                const int count = clicks.begin(id, device, type, button, point, info.dwTime);
                return send_button(events.on_pointer_down, count);
            }

            RECT client{};
            const int count = clicks.finish(id, button, GetClientRect(hwnd, &client) && PtInRect(&client, point));
            send_button(events.on_pointer_up, count);
            if (count && hwnd)
                send_button(events.on_pointer_click, count);
        }
    };

    struct WindowPointers {
        ClickTracker clicks;

        // Capture loss can arrive after GetPointerInfo stops returning data.
        struct ActivePointer {
            int32_t device, type;
        };
        std::unordered_map<int32_t, ActivePointer> active;
        int32_t mouse_id = -1, mouse_device = 0;

        void cancel(const CallbackContainer& events, int32_t id, int32_t mods) {
            clicks.cancel(id);
            const auto it = active.find(id);
            if (it == active.end())
                return;

            const auto device = it->second.device;
            active.erase(it);
            if (mouse_id == id)
                mouse_id = -1;
            events.on_pointer_cancel->invoke(id, device, mods);
        }

        template <typename PenCursor>
        bool handle(
            const HWND& hwnd,
            const CallbackContainer& events,
            UINT msg,
            WPARAM param,
            float scale,
            PenCursor&& update_pen_cursor
        ) {
            const int32_t id = GET_POINTERID_WPARAM(param);
            const auto mods = get_modifier_keys();

            POINTER_INFO info{};
            const bool valid = msg != WM_POINTERCAPTURECHANGED && GetPointerInfo(id, &info);
            const POINT screen = info.ptPixelLocation;

            if (!valid || (info.pointerFlags & POINTER_FLAG_CANCELED) || !ScreenToClient(hwnd, &info.ptPixelLocation)) {
                cancel(events, id, mods);
                return true;
            }

            PointerSample sample {
                id, pointer_device_id(info.sourceDevice), PointerType_MOUSE,
                info.ptPixelLocation.x / scale, info.ptPixelLocation.y / scale
            };
            switch (info.pointerType) {
                case PT_MOUSE:
                    mouse_id = msg == WM_POINTERLEAVE ? -1 : id;
                    mouse_device = sample.device;
                    break;
                case PT_TOUCH: {
                    sample.type = PointerType_TOUCH;
                    POINTER_TOUCH_INFO touch{};
                    if (GetPointerTouchInfo(id, &touch))
                        sample.apply_touch(touch, scale);
                    break;
                }
                case PT_PEN: {
                    if (msg == WM_POINTERENTER || msg == WM_POINTERUPDATE || msg == WM_POINTERDOWN) {
                        RECT client{};
                        if (GetClientRect(hwnd, &client) && PtInRect(&client, info.ptPixelLocation))
                            update_pen_cursor(screen);
                    }
                    sample.type = PointerType_PEN;
                    POINTER_PEN_INFO pen{};
                    if (GetPointerPenInfo(id, &pen))
                        sample.apply_pen(pen);
                    else if (auto it = active.find(id); it != active.end())
                        sample.type = it->second.type;
                    break;
                }
                default: return false;
            }

            clicks.move(id, info.ptPixelLocation);
            if (msg == WM_POINTERLEAVE) {
                if (info.pointerFlags & POINTER_FLAG_INCONTACT)
                    return true;
                clicks.cancel(id);

                // The inverted flag can disappear on the last eraser packet.
                if (auto it = active.find(id); it != active.end()) {
                    sample.type = it->second.type;
                    sample.device = it->second.device;
                    active.erase(it);
                }
            } else {
                if (auto it = active.find(id); it != active.end() && (it->second.device != sample.device || it->second.type != sample.type))
                    clicks.cancel(id);
                active[id] = {sample.device, sample.type};
            }
            sample.dispatch(events, msg, param, info, mods, hwnd, clicks);
            return true;
        }
    };
}
