cmake_minimum_required(VERSION 3.22.1)
project(nativepatcher)

add_library(nativepatcher SHARED
    jni_bridge.cpp
    elf_patcher.cpp
    pattern_patch.cpp
    native_patch_extra.cpp
)

find_library(log-lib log)
target_include_directories(nativepatcher PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})
target_link_libraries(nativepatcher ${log-lib})
