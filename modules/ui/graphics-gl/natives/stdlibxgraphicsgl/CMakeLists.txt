cmake_minimum_required(VERSION 3.24)

project("stdlibxgraphicsmetal")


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

    add_library(stdlibxgraphicsgl OBJECT
            src/windows/windows.cpp
            src/windows/windows_window.cpp
    )
    target_include_directories(stdlibxgraphicsgl SYSTEM BEFORE PRIVATE
            "${CMAKE_CURRENT_LIST_DIR}/../../../../mingw-w64/include"
    )
    target_link_libraries(stdlibxgraphicsgl PRIVATE
            -luser32
            -lole32
    )
elseif(APPLE)
    enable_language(OBJC)
    add_library(stdlibxgraphicsgl OBJECT
            src/macos/macos_gl.m
            src/macos/thread_utils.m
    )
    target_compile_options(stdlibxgraphicsgl PRIVATE
            -fobjc-arc
    )
    target_link_libraries(stdlibxgraphicsgl PRIVATE
            "-framework Foundation"
            "-framework AppKit"
            "-framework OpenGL"
            "-framework Metal"
    )
elseif(UNIX)
    # Linux
endif()

nativekt_configure(stdlibxgraphicsgl "nativekt.toml")
target_compile_options(stdlibxgraphicsgl PRIVATE -Wno-initializer-overrides)