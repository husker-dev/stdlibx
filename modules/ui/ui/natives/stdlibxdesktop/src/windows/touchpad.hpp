#pragma once

#include "pointer.hpp"
#include <wrl/client.h>
#include <cmath>

namespace stdlibx_ui_desktop {
    using Microsoft::WRL::ComPtr;

    struct TouchpadGesture {

        CallbackContainer* callbacks;
        const WindowPointers& pointers;
        int32_t gesture_id = -1, device_id = 0;
        bool started = false, zooming = false;

        // Direct Manipulation reports absolute transforms, including inertia.
        float last_x = 0, last_y = 0, last_scale = 1;
        float initial_scale = 1, x = 0, y = 0;

        bool transformed() const {
            return last_x != 0 || last_y != 0 || last_scale != 1;
        }

        void reset_transform() {
            last_x = last_y = 0;
            initial_scale = last_scale = 1;
        }

        void update(const HWND hwnd, const float* m) {
            POINT point {};
            if (!callbacks || !GetCursorPos(&point) || !ScreenToClient(hwnd, &point))
                return;

            const float factor = static_cast<float>(USER_DEFAULT_SCREEN_DPI) / compat::window_dpi(hwnd);
            apply(m[0], m[4], m[5], point, factor, get_modifier_keys());
        }

        void apply(
            const float scale,
            const float tx,
            const float ty,
            const POINT point,
            const float factor,
            const int32_t mods
        ) {
            if (!callbacks || !std::isfinite(scale) || scale <= 0 || !std::isfinite(tx) || !std::isfinite(ty))
                return;

            const float dx = (tx - last_x) * factor;
            const float dy = (ty - last_y) * factor;
            last_x = tx;
            last_y = ty;
            const bool changed = std::abs(scale - last_scale) > 0.00001f;

            // Translation during a pinch moves the zoom center, not the scroll position.
            if (!changed && (zooming || (!dx && !dy)))
                return;

            if (!started) {
                gesture_id = pointers.mouse_id;
                device_id = gesture_id == -1 ? 0 : pointers.mouse_device;
                started = true;
            }
            x = point.x * factor;
            y = point.y * factor;

            if (!changed) {
                return callbacks->on_pointer_scroll->invoke(
                    gesture_id, device_id, PointerType_MOUSE,
                    x, y, dx, dy, mods
                );
            }

            last_scale = scale;
            if (!zooming) {
                zooming = true;
                callbacks->on_touchpad_zoom_begin->invoke(
                    gesture_id, device_id, PointerType_MOUSE,
                    x, y, mods
                );
                if (!callbacks || !zooming)
                    return;
            }
            callbacks->on_touchpad_zoom->invoke(
                gesture_id, device_id, PointerType_MOUSE,
                x, y, scale / initial_scale, mods
            );
        }

        void finish() {
            // A new contact can interrupt inertia without an intermediate READY.
            initial_scale = last_scale;
            if (!started || !callbacks)
                return;

            const bool end_zoom = zooming;
            const bool leave = gesture_id == -1 || gesture_id != pointers.mouse_id;
            const PointerSample sample { gesture_id, device_id, PointerType_MOUSE, x, y };
            started = zooming = false;

            const auto mods = get_modifier_keys();
            if (end_zoom) {
                callbacks->on_touchpad_zoom_end->invoke(
                    sample.id, sample.device, sample.type,
                    sample.x, sample.y, mods
                );
            }
            if (leave && callbacks && !started)
                sample.send(callbacks->on_pointer_leave, mods);
        }
    };

    // Direct Manipulation dispatches events on the thread owning the HWND.
    class Touchpad final : public IDirectManipulationViewportEventHandler,
                           public IDirectManipulationInteractionEventHandler {
        LONG refs = 1;
        HWND hwnd;
        ComPtr<IDirectManipulationManager> manager;
        ComPtr<IDirectManipulationUpdateManager> updates;
        ComPtr<IDirectManipulationViewport> viewport;

        DWORD cookie = 0;
        bool registered = false, activated = false;
        UINT_PTR timer = 0;
        RECT bounds = {};
        bool moving = false, interacting = false;

        bool resetting = false;

        ~Touchpad() = default;

        void sync_timer() {
            if (!hwnd || static_cast<bool>(timer) == (moving || interacting))
                return;

            if (timer) {
                KillTimer(hwnd, timer);
                timer = 0;
            } else {
                timer = SetTimer(hwnd, reinterpret_cast<UINT_PTR>(this), USER_TIMER_MINIMUM, nullptr);
                if (!timer)
                    stop();
            }
        }

        void stop() {
            if (!hwnd)
                return;

            interacting = moving = false;
            sync_timer();

            if (const auto current = viewport)
                current->Stop();
            gesture.finish();
        }

    public:
        TouchpadGesture gesture;

        Touchpad(HWND window, CallbackContainer& events, const WindowPointers& pointers)
            : hwnd(window), gesture{&events, pointers} {}

        HRESULT STDMETHODCALLTYPE QueryInterface(REFIID iid, void** out) override {
            if (!out)
                return E_POINTER;
            if (iid == __uuidof(IUnknown) || iid == __uuidof(IDirectManipulationViewportEventHandler))
                *out = static_cast<IDirectManipulationViewportEventHandler*>(this);
            else if (iid == __uuidof(IDirectManipulationInteractionEventHandler))
                *out = static_cast<IDirectManipulationInteractionEventHandler*>(this);
            else {
                *out = nullptr;
                return E_NOINTERFACE;
            }
            AddRef();
            return S_OK;
        }

        ULONG STDMETHODCALLTYPE AddRef() override {
            return InterlockedIncrement(&refs);
        }

        ULONG STDMETHODCALLTYPE Release() override {
            const auto count = InterlockedDecrement(&refs);
            if (!count)
                delete this;
            return count;
        }

        bool init() {
            if (FAILED(CoCreateInstance(
                    __uuidof(DirectManipulationManager), nullptr,
                    CLSCTX_INPROC_SERVER, IID_PPV_ARGS(&manager)
                )) ||
                FAILED(manager->GetUpdateManager(IID_PPV_ARGS(&updates))) ||
                FAILED(manager->CreateViewport(nullptr, hwnd, IID_PPV_ARGS(&viewport))) ||
                FAILED(viewport->ActivateConfiguration(
                    DIRECTMANIPULATION_CONFIGURATION_INTERACTION |
                    DIRECTMANIPULATION_CONFIGURATION_TRANSLATION_X |
                    DIRECTMANIPULATION_CONFIGURATION_TRANSLATION_Y |
                    DIRECTMANIPULATION_CONFIGURATION_TRANSLATION_INERTIA |
                    DIRECTMANIPULATION_CONFIGURATION_SCALING |
                    DIRECTMANIPULATION_CONFIGURATION_SCALING_INERTIA
                )) ||
                FAILED(viewport->SetViewportOptions(DIRECTMANIPULATION_VIEWPORT_OPTIONS_MANUALUPDATE)) ||
                FAILED(viewport->AddEventHandler(hwnd, this, &cookie)))
                return false;

            registered = true;
            if (!resize() || FAILED(manager->Activate(hwnd)))
                return false;
            activated = true;

            return SUCCEEDED(viewport->Enable()) && SUCCEEDED(updates->Update(nullptr));
        }

        void close() {
            if (!hwnd)
                return;
            const HWND window = hwnd;

            if (timer)
                KillTimer(window, timer);
            timer = 0;
            hwnd = nullptr;

            if (registered)
                viewport->RemoveEventHandler(cookie);
            if (viewport) {
                viewport->Stop();
                viewport->Abandon();
                viewport.Reset();
            }
            if (activated)
                manager->Deactivate(window);

            updates.Reset();
            manager.Reset();
            gesture.finish();
            gesture.callbacks = nullptr;
        }

        bool resize() {
            RECT rect = {};
            if (!GetClientRect(hwnd, &rect))
                return false;
            if (EqualRect(&rect, &bounds))
                return true;

            if (activated)
                stop();
            if (!hwnd)
                return false;
            if (!rect.right || !rect.bottom)
                return true;
            if (FAILED(viewport->SetViewportRect(&rect)))
                return false;
            bounds = rect;
            return true;
        }

        bool hit_test(const UINT32 id) const {
            POINTER_INPUT_TYPE type;
            return hwnd && GetPointerType(id, &type) &&
                type == PT_TOUCHPAD && SUCCEEDED(viewport->SetContact(id));
        }

        bool tick(const UINT_PTR id) {
            if (!timer || id != timer)
                return false;

            const auto current = updates;
            if (FAILED(current->Update(nullptr)) && hwnd)
                stop();
            return true;
        }

        HRESULT STDMETHODCALLTYPE OnInteraction(
            IDirectManipulationViewport2*,
            DIRECTMANIPULATION_INTERACTION_TYPE interaction
        ) override {
            if (!hwnd || resetting)
                return S_OK;
            if (interaction == DIRECTMANIPULATION_INTERACTION_BEGIN)
                interacting = true;
            if (interaction == DIRECTMANIPULATION_INTERACTION_END) {
                interacting = false;
                if (!moving)
                    gesture.finish();
            }
            sync_timer();
            return S_OK;
        }

        HRESULT STDMETHODCALLTYPE OnViewportStatusChanged(
            IDirectManipulationViewport* source,
            DIRECTMANIPULATION_STATUS current,
            DIRECTMANIPULATION_STATUS previous
        ) override {
            if (!hwnd || resetting || current == previous)
                return S_OK;

            moving = current == DIRECTMANIPULATION_RUNNING || current == DIRECTMANIPULATION_INERTIA;
            if (current == DIRECTMANIPULATION_DISABLED || current == DIRECTMANIPULATION_SUSPENDED)
                interacting = false;

            // READY may follow a suspended viewport, not just RUNNING.
            if (current == DIRECTMANIPULATION_READY && gesture.transformed()) {
                resetting = true;
                const HRESULT result = source->ZoomToRect(0, 0, bounds.right, bounds.bottom, FALSE);
                resetting = false;
                if (SUCCEEDED(result))
                    gesture.reset_transform();
            }

            sync_timer();
            if (!moving || (previous == DIRECTMANIPULATION_INERTIA && current == DIRECTMANIPULATION_RUNNING))
                gesture.finish();
            return S_OK;
        }

        HRESULT STDMETHODCALLTYPE OnViewportUpdated(IDirectManipulationViewport*) override {
            return S_OK;
        }

        HRESULT STDMETHODCALLTYPE OnContentUpdated(
            IDirectManipulationViewport*,
            IDirectManipulationContent* content
        ) override {
            if (!hwnd || resetting || !moving)
                return S_OK;

            float m[6]{};
            if (SUCCEEDED(content->GetContentTransform(m, 6)))
                gesture.update(hwnd, m);
            return S_OK;
        }
    };
}
