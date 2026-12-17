cmake_minimum_required(VERSION 3.24)

project("stdlibxdisplay")

# Load dependencies
include(FetchContent)
FetchContent_Declare(nativekt
        GIT_REPOSITORY https://github.com/husker-dev/native-kt-cmake.git
        GIT_TAG 4.1.3
)
FetchContent_MakeAvailable(nativekt)

# Create library
if(WIN32)
    add_library(stdlibxdisplay OBJECT src/windows/windows.c)
    target_include_directories(stdlibxdisplay SYSTEM BEFORE PRIVATE
            "${CMAKE_CURRENT_LIST_DIR}/../../../../mingw-w64/include"
    )
    target_link_libraries(stdlibxdisplay PRIVATE
            -luser32
            -lsetupapi
            -ladvapi32
    )
elseif(APPLE)
    enable_language(OBJC)
    add_library(stdlibxdisplay OBJECT src/macos/macos.m src/macos/macos_utils.m)
    target_compile_options(stdlibxdisplay PRIVATE -fobjc-arc)
    target_link_libraries(stdlibxdisplay PRIVATE
            "-framework Foundation"
            "-framework AppKit"
            "-framework IOKit"
    )
elseif(UNIX)
    # Linux
endif()

nativekt_configure(stdlibxdisplay "nativekt.toml")
target_compile_options(stdlibxdisplay PRIVATE -Wno-initializer-overrides)
