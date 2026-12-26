cmake_minimum_required(VERSION 3.24)
project(root)

add_subdirectory(./modules/font/natives/stdlibxfont)
add_subdirectory(./modules/display/natives/stdlibxdisplay)

add_subdirectory(./modules/ui/ui/natives/stdlibxdesktop)
add_subdirectory(./modules/ui/graphics-gl/natives/stdlibxgraphicsgl)
add_subdirectory(./modules/ui/graphics-gl/test-desktop/natives/stdlibxgraphicsgl_test)