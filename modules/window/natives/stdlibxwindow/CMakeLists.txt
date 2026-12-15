cmake_minimum_required(VERSION 3.24)

project("stdlibxwindow")

enable_language(OBJC)

# Load dependencies
include(FetchContent)
FetchContent_Declare(nativekt
        GIT_REPOSITORY https://github.com/husker-dev/native-kt-cmake.git
        GIT_TAG 4.1.3
)
FetchContent_MakeAvailable(nativekt)

# Create library
add_library(stdlibxwindow OBJECT src/macos.m src/macos_utils.m)
nativekt_configure(stdlibxwindow "nativekt.toml")
target_compile_options(stdlibxwindow PRIVATE -Wno-initializer-overrides -fobjc-arc)
target_link_libraries(stdlibxwindow PRIVATE
        "-framework Foundation"
        "-framework AppKit"
        "-framework IOKit"
)