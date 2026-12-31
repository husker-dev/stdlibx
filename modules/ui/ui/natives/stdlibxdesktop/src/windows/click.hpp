#pragma once

#include "windows.hpp"
#include <vector>

namespace stdlibx_ui_desktop {
    class ClickTracker {
        struct Press {
            int32_t id, device, type, button;
            POINT origin;
            DWORD time;
            int count;
            int drag_x, drag_y;
            bool simultaneous = false;
        };

        std::vector<Press> pressed, recent;

        template <class Predicate> static void discard(std::vector<Press>& list, Predicate matches) {
            list.erase(std::remove_if(list.begin(), list.end(), matches), list.end());
        }

        static bool within(const LONG a, const LONG b, const int limit) {
            return std::abs(static_cast<int64_t>(a) - b) <= limit;
        }

    public:
        void reset() {
            pressed.clear();
            recent.clear();
        }

        void cancel(const int32_t id) {
            discard(pressed, [=](const Press& p) {
                return p.id == id;
            });
        }

        // Track physical pixels, including moves that return to the original position.
        void move(const int32_t id, const POINT point) {
            discard(pressed, [=](const Press& p) {
                return p.id == id &&
                       (!within(point.x, p.origin.x, p.drag_x) || !within(point.y, p.origin.y, p.drag_y));
            });
        }

        int begin(
            const int32_t id,
            const int32_t device,
            const int32_t type,
            const int button,
            const POINT point,
            const DWORD time
        ) {
            Press next {
                id,
                device,
                type,
                button,
                point,
                time,
                1,
                std::abs(GetSystemMetrics(SM_CXDRAG)),
                std::abs(GetSystemMetrics(SM_CYDRAG))
            };
            discard(pressed, [=](const Press& p) {
                return p.id == id && p.button == button;
            });

            // Sequential taps may have different IDs. Overlapping fingers are separate presses.
            if (type == PointerType_TOUCH) {
                for (auto& p : pressed) {
                    if (p.device == device && p.type == type && p.id != id)
                        p.simultaneous = next.simultaneous = true;
                }
            }

            const UINT interval = GetDoubleClickTime();
            const int dx = GetSystemMetrics(SM_CXDOUBLECLK) / 2;
            const int dy = GetSystemMetrics(SM_CYDOUBLECLK) / 2;

            discard(recent, [&](const Press& p) {
                if (time - p.time > interval)
                    return true;

                if (device != p.device || type != p.type || button != p.button ||
                    (type != PointerType_TOUCH && id != p.id))
                    return false;

                if (!next.simultaneous && within(point.x, p.origin.x, dx) && within(point.y, p.origin.y, dy))
                    next.count = p.count + 1;
                return true;
            });
            pressed.push_back(next);
            return next.count;
        }

        int finish(const int32_t id, const int button, const bool inside) {
            const auto it = std::find_if(
                pressed.begin(), pressed.end(),
                [=](const Press& p) {
                    return p.id == id && p.button == button;
                }
            );
            if (it == pressed.end())
                return 0;

            const auto press = *it;
            pressed.erase(it);
            if (!inside)
                return 0;
            if (!press.simultaneous)
                recent.push_back(press);
            return press.count;
        }
    };
}
