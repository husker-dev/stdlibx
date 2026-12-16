#pragma once

#include "windows.hpp"
#include <directmanipulation.h>
#include <wrl/client.h>
#include <cmath>

using Microsoft::WRL::ComPtr;

struct TouchpadGesture {
    CallbackContainer* callbacks;

    int32_t mouse_id = -1, gesture_id = -1;
    bool started = false, zooming = false;

    float last_x = 0, last_y = 0, scale = 1;
    float x = 0, y = 0;

    void update(const HWND hwnd, const float* m) {
        POINT point;
        if (!GetCursorPos(&point) || !ScreenToClient(hwnd, &point))
            return;

        const UINT dpi = GetDpiForWindow(hwnd);
        const float factor = dpi ? static_cast<float>(USER_DEFAULT_SCREEN_DPI) / dpi : 1.f;
        const float dx = (m[4] - last_x) * factor;
        const float dy = (m[5] - last_y) * factor;

        last_x = m[4];
        last_y = m[5];
        const bool changed = std::abs(m[0] - scale) > 0.00001f;
        if (!changed && (zooming || (!dx && !dy)))
            return;

        if (!started) {
            gesture_id = mouse_id;
            started = true;
        }
        x = point.x * factor;
        y = point.y * factor;
        const auto mods = get_modifier_keys();

        if (changed) {
            scale = m[0];
            if (!zooming) {
                zooming = true;
                callbacks->on_pointer_zoom_begin->invoke(gesture_id, MOUSE, x, y, mods);
                if (!callbacks || !zooming)
                    return;
            }
            callbacks->on_pointer_zoom->invoke(gesture_id, MOUSE, x, y, scale, mods);
        } else
            callbacks->on_pointer_scroll->invoke(gesture_id, MOUSE, x, y, dx, dy, mods);
    }

    void finish() {
        const bool end_zoom = zooming;
        const bool leave = started && (gesture_id == -1 || gesture_id != mouse_id);
        const auto id = gesture_id;

        started = zooming = false;
        last_x = last_y = 0;
        scale = 1;

        if (end_zoom && callbacks)
            callbacks->on_pointer_zoom_end->invoke(id, MOUSE, x, y, get_modifier_keys());
        if (leave && callbacks)
            callbacks->on_pointer_leave->invoke(id, MOUSE, x, y, get_modifier_keys());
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

    void sync_timer() {
        if (!hwnd || static_cast<bool>(timer) == (moving || interacting))
            return;
        if (timer) {
            KillTimer(hwnd, timer);
            timer = 0;
        } else {
            timer = SetTimer(hwnd, reinterpret_cast<UINT_PTR>(this), USER_TIMER_MINIMUM, nullptr);
            if (!timer) stop();
        }
    }

    void stop() {
        interacting = moving = false;
        sync_timer();
        viewport->Stop();
        gesture.finish();
    }

public:
    TouchpadGesture gesture;

    Touchpad(const HWND window, CallbackContainer& events) : hwnd(window), gesture{&events} {}

    HRESULT STDMETHODCALLTYPE QueryInterface(REFIID iid, void** out) override {
        if (!out) return E_POINTER;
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
                CLSCTX_INPROC_SERVER, IID_PPV_ARGS(&manager))) ||
            FAILED(manager->GetUpdateManager(IID_PPV_ARGS(&updates))) ||
            FAILED(manager->CreateViewport(nullptr, hwnd, IID_PPV_ARGS(&viewport))) ||
            FAILED(viewport->ActivateConfiguration(
                DIRECTMANIPULATION_CONFIGURATION_INTERACTION |
                DIRECTMANIPULATION_CONFIGURATION_TRANSLATION_X |
                DIRECTMANIPULATION_CONFIGURATION_TRANSLATION_Y |
                DIRECTMANIPULATION_CONFIGURATION_TRANSLATION_INERTIA |
                DIRECTMANIPULATION_CONFIGURATION_SCALING |
                DIRECTMANIPULATION_CONFIGURATION_SCALING_INERTIA)) ||
            FAILED(viewport->SetViewportOptions(DIRECTMANIPULATION_VIEWPORT_OPTIONS_MANUALUPDATE)) ||
            FAILED(viewport->AddEventHandler(hwnd, this, &cookie))
        ) return false;

        registered = true;
        if (!resize() || FAILED(manager->Activate(hwnd)))
            return false;
        activated = true;

        return SUCCEEDED(viewport->Enable()) &&
            SUCCEEDED(updates->Update(nullptr));
    }

    void close() {
        if (!hwnd) return;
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
        if (!GetClientRect(hwnd, &rect)) return false;
        if (EqualRect(&rect, &bounds)) return true;
        if (activated) viewport->Stop();
        if (!rect.right || !rect.bottom) return true;
        if (FAILED(viewport->SetViewportRect(&rect))) return false;
        bounds = rect;
        return true;
    }

    bool hit_test(const UINT32 id) const {
        POINTER_INPUT_TYPE type;
        return hwnd
            && GetPointerType(id, &type)
            && type == PT_TOUCHPAD
            && SUCCEEDED(viewport->SetContact(id));
    }

    bool tick(const UINT_PTR id) {
        if (!timer || id != timer)
            return false;
        if (FAILED(updates->Update(nullptr)) && hwnd)
            stop();
        return true;
    }

    HRESULT STDMETHODCALLTYPE OnInteraction(
        IDirectManipulationViewport2*,
        DIRECTMANIPULATION_INTERACTION_TYPE interaction
    ) override {
        if (!hwnd)
            return S_OK;
        if (interaction == DIRECTMANIPULATION_INTERACTION_BEGIN)
            interacting = true;
        if (interaction == DIRECTMANIPULATION_INTERACTION_END) {
            interacting = false;
            if (!moving) gesture.finish();
        }
        sync_timer();
        return S_OK;
    }

    HRESULT STDMETHODCALLTYPE OnViewportStatusChanged(
        IDirectManipulationViewport* source,
        DIRECTMANIPULATION_STATUS current,
        DIRECTMANIPULATION_STATUS previous
    ) override {
        if (!hwnd || current == previous)
            return S_OK;
        moving = current == DIRECTMANIPULATION_RUNNING || current == DIRECTMANIPULATION_INERTIA;
        if (current == DIRECTMANIPULATION_DISABLED || current == DIRECTMANIPULATION_SUSPENDED)
            interacting = false;
        sync_timer();
        if (!moving && (previous == DIRECTMANIPULATION_RUNNING || previous == DIRECTMANIPULATION_INERTIA)) {
            if (current == DIRECTMANIPULATION_READY && gesture.started)
                source->ZoomToRect(0, 0, bounds.right, bounds.bottom, FALSE);
            gesture.finish();
        }
        return S_OK;
    }

    HRESULT STDMETHODCALLTYPE OnViewportUpdated(IDirectManipulationViewport*) override {
        return S_OK;
    }

    HRESULT STDMETHODCALLTYPE OnContentUpdated(
        IDirectManipulationViewport*,
        IDirectManipulationContent* content
    ) override {
        if (!hwnd || !moving)
            return S_OK;
        float m[6];
        if (SUCCEEDED(content->GetContentTransform(m, 6)))
            gesture.update(hwnd, m);
        return S_OK;
    }
};