#pragma once

#include <algorithm>
#include <cstdint>
#include <cstring>
#include <initializer_list>
#include <map>
#include <numeric>
#include <vector>
#include <windows.h>
#include <wincodec.h>
#include <wrl/client.h>
#include "../common.h"

namespace stdlibx_ui_desktop {

    // Private Windows resources can be absent or change between releases.
    // Keep the standard cursor mapping as a fallback for every value.
    namespace window_cursors {

        struct Source {
            const wchar_t* library;
            WORD id;
            bool center_grip = false;
        };

        // WIC normalizes color and monochrome cursors to premultiplied BGRA.
        inline std::vector<DWORD> cursor_pixels(const HCURSOR cursor, const int src, const int size) {
            using Microsoft::WRL::ComPtr;
            ComPtr<IWICImagingFactory> factory;
            ComPtr<IWICBitmap> bitmap;
            ComPtr<IWICBitmapSource> image;

            if (FAILED(CoCreateInstance(
                    CLSID_WICImagingFactory, nullptr,
                    CLSCTX_INPROC_SERVER, IID_PPV_ARGS(&factory)
                )) ||
                FAILED(factory->CreateBitmapFromHICON(cursor, &bitmap)) ||
                FAILED(WICConvertBitmapSource(GUID_WICPixelFormat32bppPBGRA, bitmap.Get(), &image)))
                return {};

            const auto scale = [&](const int width, const WICBitmapInterpolationMode mode) {
                ComPtr<IWICBitmapScaler> scaler;
                if (FAILED(factory->CreateBitmapScaler(&scaler)) ||
                    FAILED(scaler->Initialize(image.Get(), width, width, mode))
                ) return false;

                image = scaler;
                return true;
            };
            if (src > size) {
                // Align source and destination pixels for exact area averaging.
                // Bound the intermediate grid for uncommon DPI values.
                const auto grid = std::lcm(static_cast<long long>(src), size);
                if (grid != src && grid <= 1024 &&
                    !scale(static_cast<int>(grid), WICBitmapInterpolationModeNearestNeighbor)
                ) return {};

                if (!scale(size, WICBitmapInterpolationModeFant))
                    return {};
            }

            std::vector<DWORD> pixels(size * size);
            if (FAILED(image->CopyPixels(nullptr, size * 4, size * size * 4, reinterpret_cast<BYTE*>(pixels.data()))))
                return {};
            return pixels;
        }

        inline HCURSOR prepare_cursor(
            const HCURSOR cursor,
            const int src,
            const int size,
            const bool is_text,
            const bool grip
        ) {
            const auto pixels = cursor_pixels(cursor, src, size);
            ICONINFO info{};
            if (pixels.empty() || !GetIconInfo(cursor, &info))
                return nullptr;

            const auto release_bitmaps = [&] {
                if (info.hbmColor)
                    DeleteObject(info.hbmColor);
                if (info.hbmMask)
                    DeleteObject(info.hbmMask);
            };
            info.xHotspot = (std::min)(size - 1, MulDiv(info.xHotspot, size, src));
            info.yHotspot = (std::min)(size - 1, MulDiv(info.yHotspot, size, src));

            const int stride = (size + 15) / 16 * 2;
            std::vector<BYTE> mask(stride * size);
            if (is_text) {
                release_bitmaps();

                // AND preserves the background. XOR inverts strokes darker than 50% on white.
                for (int y = 0; y < size; ++y) {
                    for (int x = 0; x < size; ++x) {
                        const DWORD pixel = pixels[y * size + x];
                        if (pixel >> 24 >= (pixel & 255) + 128)
                            mask[y * stride + x / 8] |= 0x80 >> (x % 8);
                    }
                }
                if (std::none_of(mask.begin(), mask.end(), [](const BYTE b) { return b; }))
                    return nullptr;

                const std::vector<BYTE> background(mask.size(), 0xff);
                return CreateCursor(
                    GetModuleHandleW(nullptr),
                    info.xHotspot, info.yHotspot,
                    size, size,
                    background.data(), mask.data()
                );
            }

            if (grip) {
                // Align both wrists using the last non-white pixel on a white background.
                int i = size * size - 1;
                while (i >= 0 && (pixels[i] & 0xffffff) == (pixels[i] >> 24) * 0x010101)
                    --i;
                const int y = i / size - MulDiv(size, 12, 32);
                if (y >= 0) {
                    info.xHotspot = MulDiv(size, 9, 32);
                    info.yHotspot = y;
                }
            }
            if (src > size) {
                release_bitmaps();
                info.hbmColor = CreateBitmap(size, size, 1, 32, pixels.data());
                info.hbmMask = CreateBitmap(size, size, 1, 1, mask.data());
            }
            const auto result = info.hbmColor && info.hbmMask ? CreateIconIndirect(&info) : nullptr;
            release_bitmaps();
            return result;
        }

        // RT_GROUP_CURSOR consists of a 6-byte NEWHEADER and packed 14-byte
        // RESDIR entries. Read WORDs without assuming alignment or struct padding.
        inline int source_size(const HMODULE module, const WORD id, const int target) {
            const auto group = FindResource(module, MAKEINTRESOURCE(id), RT_GROUP_CURSOR);
            if (!group)
                return target;

            const DWORD bytes = SizeofResource(module, group);
            constexpr DWORD header = 6, entry = 14;
            if (bytes < header)
                return target;

            const auto resource = LoadResource(module, group);
            const auto data = resource ? static_cast<const BYTE*>(LockResource(resource)) : nullptr;
            if (!data)
                return target;

            WORD fields[3];
            std::memcpy(fields, data, sizeof(fields));
            const auto& [reserved, type, count] = fields;
            if (reserved || type != 2 || count > (bytes - header) / entry)
                return target;

            int best = 0;
            for (DWORD i = 0; i < count; ++i) {
                WORD dimensions[2];
                std::memcpy(dimensions, data + header + i * entry, sizeof(dimensions));
                const auto& [width, height] = dimensions;

                // The stored height may include both the image and the AND mask.
                if (height != width && height != 2 * width)
                    continue;
                if (width == target)
                    return target;
                if (width > target && (!best || width < best))
                    best = width;
            }
            // If only smaller images exist, let Windows scale the resource.
            return best ? best : target;
        }

        struct Resource {
            HCURSOR handle = nullptr;

            // The caller has already selected the monitor's pixel size. Suppress
            // Windows 11's extra scaling for both loaded and reconstructed cursors.
            struct ExactSize {
                using SetScaling = UINT(WINAPI*)(UINT);
                inline static const auto set_scaling = reinterpret_cast<SetScaling>(
                    GetProcAddress(GetModuleHandleW(L"user32.dll"), "SetThreadCursorCreationScaling"));
                static constexpr UINT no_scaling = 1; // CURSOR_CREATION_SCALING_NONE
                const UINT previous = set_scaling ? set_scaling(no_scaling) : 0;

                ~ExactSize() {
                    if (set_scaling)
                        set_scaling(previous);
                }
            };

            Resource(const int size, const int value, const std::initializer_list<Source> sources) {
                const bool text = value == Cursor_VERTICAL_TEXT;

                for (const auto& source : sources) {
                    const auto module = LoadLibraryExW(
                        source.library, nullptr,
                        LOAD_LIBRARY_SEARCH_SYSTEM32 | LOAD_LIBRARY_AS_DATAFILE | LOAD_LIBRARY_AS_IMAGE_RESOURCE
                    );
                    if (!module)
                        continue;

                    // Own a copy so the resource module can be released immediately.
                    const ExactSize exact_size{};
                    const auto load = [&](const int pixels) {
                        return static_cast<HCURSOR>(
                            LoadImageW(module, MAKEINTRESOURCEW(source.id), IMAGE_CURSOR, pixels, pixels, 0));
                    };

                    const int pixels = source_size(module, source.id, size);
                    if (pixels > size || text || source.center_grip) {
                        if (const auto original = load(pixels)) {
                            handle = prepare_cursor(original, pixels, size, text, source.center_grip);
                            DestroyCursor(original);
                        }
                    }
                    if (!handle)
                        handle = load(size);
                    FreeLibrary(module);
                    if (handle)
                        break;
                }
            }

            Resource(const Resource&) = delete;
            Resource& operator=(const Resource&) = delete;

            ~Resource() {
                if (handle)
                    DestroyCursor(handle);
            }
        };
    }

    inline HCURSOR load_window_cursor(std::int32_t value, int size = GetSystemMetrics(SM_CXCURSOR)) {
        using window_cursors::Resource;
        using window_cursors::Source;

        // Use a smaller magnifier at 100% and retain the native size at 150%.
        if (value == Cursor_ZOOM_IN || value == Cursor_ZOOM_OUT)
            size = size <= 32 ? 44 : (std::max)(size, 64);

        // A window can keep using its current cursor while another monitor needs a different size.
        thread_local std::map<std::pair<int, int>, Resource> cache;
        const auto load = [&](
            const LPCTSTR fallback,
            std::initializer_list<Source> sources
        ) {
            const auto key = std::make_pair(value, size);
            const auto cursor = cache.try_emplace(key, size, value, sources).first->second.handle;
            return cursor ? cursor : LoadCursor(nullptr, fallback);
        };

        switch (value) {
            case Cursor_VERTICAL_TEXT:
                return load(IDC_IBEAM, {
                    {L"msftedit.dll", 129},
                    {L"mshtml.dll", 9803},
                    {L"edgehtml.dll", 9803},
                    {L"WebRuntimeManager.dll", 9803}
                });
            case Cursor_COLUMN_SIZE:
                return load(IDC_SIZEWE, {
                    {L"comctl32.dll", 107},
                    {L"msftedit.dll", 131},
                    {L"mshtml.dll", 9805}
                });
            case Cursor_ROW_SIZE:
                return load(IDC_SIZENS, {
                    {L"comctl32.dll", 135},
                    {L"msftedit.dll", 132},
                    {L"mshtml.dll", 9804}
                });
            case Cursor_COPY:
                return load(IDC_ARROW, {
                    {L"mshtml.dll", 9819},
                    {L"edgehtml.dll", 9819},
                    {L"WebRuntimeManager.dll", 9819},
                    {L"ole32.dll", 6}
                });
            case Cursor_ALIAS:
                return load(IDC_ARROW, {
                    {L"mshtml.dll", 9820},
                    {L"edgehtml.dll", 9820},
                    {L"WebRuntimeManager.dll", 9820},
                    {L"ole32.dll", 7}
                });
            case Cursor_CELL:
                return load(IDC_CROSS, {
                    {L"mshtml.dll", 9818},
                    {L"edgehtml.dll", 9818},
                    {L"WebRuntimeManager.dll", 9818}
                });
            case Cursor_CONTEXT_MENU:
                return load(IDC_ARROW, {
                    {L"mshtml.dll", 9817},
                    {L"edgehtml.dll", 9817},
                    {L"WebRuntimeManager.dll", 9817}
                });
            case Cursor_GRAB:
                return load(IDC_HAND, {
                    {L"edgehtml.dll", 9823, true},
                    {L"WebRuntimeManager.dll", 9823, true},
                    {L"ieframe.dll", 104}
                });
            case Cursor_GRABBING:
                return load(IDC_HAND, {
                    {L"edgehtml.dll", 9824, true},
                    {L"WebRuntimeManager.dll", 9824, true},
                    {L"ieframe.dll", 105}});
            case Cursor_ZOOM_IN:
                return load(IDC_CROSS, {
                    {L"edgehtml.dll", 9821},
                    {L"WebRuntimeManager.dll", 9821},
                    {L"ieframe.dll", 845}
                });
            case Cursor_ZOOM_OUT:
                return load(IDC_CROSS, {
                    {L"edgehtml.dll", 9822},
                    {L"WebRuntimeManager.dll", 9822},
                    {L"ieframe.dll", 846}
                });
            case Cursor_NULL: return nullptr;
            case Cursor_DEFAULT:
            default: return LoadCursor(nullptr, IDC_ARROW);
            case Cursor_HELP: return LoadCursor(nullptr, IDC_HELP);
            case Cursor_POINTER: return LoadCursor(nullptr, IDC_HAND);
            case Cursor_PROGRESS: return LoadCursor(nullptr, IDC_APPSTARTING);
            case Cursor_WAIT: return LoadCursor(nullptr, IDC_WAIT);
            case Cursor_CROSSHAIR: return LoadCursor(nullptr, IDC_CROSS);
            case Cursor_TEXT: return LoadCursor(nullptr, IDC_IBEAM);
            case Cursor_MOVE:
            case Cursor_SCROLL_ALL: return LoadCursor(nullptr, IDC_SIZEALL);
            case Cursor_NO_DROP:
            case Cursor_NOT_ALLOWED: return LoadCursor(nullptr, IDC_NO);
            case Cursor_E_RESIZE:
            case Cursor_W_RESIZE:
            case Cursor_EW_RESIZE: return LoadCursor(nullptr, IDC_SIZEWE);
            case Cursor_N_RESIZE:
            case Cursor_S_RESIZE:
            case Cursor_NS_RESIZE: return LoadCursor(nullptr, IDC_SIZENS);
            case Cursor_NE_RESIZE:
            case Cursor_SW_RESIZE:
            case Cursor_NESW_RESIZE: return LoadCursor(nullptr, IDC_SIZENESW);
            case Cursor_NW_RESIZE:
            case Cursor_SE_RESIZE:
            case Cursor_NWSE_RESIZE: return LoadCursor(nullptr, IDC_SIZENWSE);
        }
    }
}
