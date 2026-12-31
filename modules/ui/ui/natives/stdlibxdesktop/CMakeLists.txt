cmake_minimum_required(VERSION 3.24)

project("stdlibxdesktop")


# Load dependencies
include(FetchContent)
FetchContent_Declare(nativekt
        GIT_REPOSITORY https://github.com/husker-dev/native-kt-cmake.git
        GIT_TAG 4.1.5
)
FetchContent_MakeAvailable(nativekt)

# Create library
if(WIN32)
    enable_language(CXX)
    set(CMAKE_CXX_STANDARD 17)
    set(CMAKE_CXX_STANDARD_REQUIRED ON)

    add_library(stdlibxdesktop OBJECT
            src/windows/windows.cpp
            src/windows/windows_window.cpp
    )
    target_include_directories(stdlibxdesktop SYSTEM BEFORE PRIVATE
            "../../../../../mingw-w64/include"
    )
    target_link_libraries(stdlibxdesktop PRIVATE
            -luser32
            -lole32
            -lwindowscodecs
    )
elseif(APPLE)
    enable_language(OBJC)
    add_library(stdlibxdesktop OBJECT
            src/macos/utils/thread_utils.m
            src/macos/macos_desktop.m
            src/macos/app.m
            src/macos/view.m
            src/macos/touch_recognizer.m
    )
    target_compile_options(stdlibxdesktop PRIVATE
            -fobjc-arc
            -Wno-nullability-completeness
    )
    target_link_libraries(stdlibxdesktop PRIVATE
            "-framework Foundation"
            "-framework AppKit"
            "-framework IOKit"
    )
elseif(UNIX)
    # Linux
endif()

nativekt_configure(stdlibxdesktop "nativekt.toml")
target_compile_options(stdlibxdesktop PRIVATE -Wno-initializer-overrides)