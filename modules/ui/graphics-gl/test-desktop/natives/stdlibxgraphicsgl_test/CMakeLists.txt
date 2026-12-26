cmake_minimum_required(VERSION 3.24)

project("stdlibxgraphicsgl_test")

# Load dependencies
include(FetchContent)
FetchContent_Declare(nativekt
        GIT_REPOSITORY https://github.com/husker-dev/native-kt-cmake.git
        GIT_TAG 4.1.3
)
FetchContent_MakeAvailable(nativekt)

add_library(stdlibxgrapics_test OBJECT
        src/scene.c
)

if(CMAKE_DL_LIBS)
    target_link_libraries(stdlibxgrapics_test PRIVATE ${CMAKE_DL_LIBS})
endif()

nativekt_configure(stdlibxgrapics_test "nativekt.toml")
target_compile_options(stdlibxgrapics_test PRIVATE -Wno-initializer-overrides)