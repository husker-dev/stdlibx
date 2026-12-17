cmake_minimum_required(VERSION 3.24)

project("stdlibxwindow")


# Load dependencies
include(FetchContent)
FetchContent_Declare(nativekt
        GIT_REPOSITORY https://github.com/husker-dev/native-kt-cmake.git
        GIT_TAG 4.1.3
)
FetchContent_MakeAvailable(nativekt)

# Create library
if(WIN32)
    enable_language(CXX)
    set(CMAKE_CXX_STANDARD 17)
    set(CMAKE_CXX_STANDARD_REQUIRED ON)

    add_library(stdlibxwindow OBJECT
            src/windows/windows.cpp
            src/windows/windows_window.cpp
    )
    target_include_directories(stdlibxwindow SYSTEM BEFORE PRIVATE
            "${CMAKE_CURRENT_LIST_DIR}/../../../../mingw-w64/include"
    )
    target_link_libraries(stdlibxwindow PRIVATE
            -luser32
            -lole32
    )
elseif(APPLE)
    enable_language(OBJC)
    add_library(stdlibxwindow OBJECT src/macos/macos.m src/macos/macos_utils.m)
    target_compile_options(stdlibxwindow PRIVATE -fobjc-arc)
    target_link_libraries(stdlibxwindow PRIVATE
            "-framework Foundation"
            "-framework AppKit"
            "-framework IOKit"
    )
elseif(UNIX)
    # Linux
endif()

nativekt_configure(stdlibxwindow "nativekt.toml")
target_compile_options(stdlibxwindow PRIVATE -Wno-initializer-overrides)