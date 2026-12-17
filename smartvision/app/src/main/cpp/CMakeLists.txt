cmake_minimum_required(VERSION 3.22)
project(cactusbridge C)

# Prebuilt Cactus engine 4.2.2 (Apache-2.0), android-arm64 static library.
add_library(cactus STATIC IMPORTED)
set_target_properties(cactus PROPERTIES
    IMPORTED_LOCATION ${CMAKE_CURRENT_SOURCE_DIR}/../../../build/engine/libcactus.a)

add_library(cactusbridge SHARED cactus_bridge.c)
target_include_directories(cactusbridge PRIVATE ${CMAKE_CURRENT_SOURCE_DIR}/third_party/include)

# libcactus.a is C++ built with NDK r27's libc++: link arm64 static libc++
# and clang's android aarch64 builtins explicitly, after the engine archive.
string(TOLOWER "${CMAKE_HOST_SYSTEM_NAME}-${CMAKE_HOST_SYSTEM_PROCESSOR}" HOST_TAG)
if(HOST_TAG STREQUAL "windows-amd64")
    set(HOST_TAG "windows")
endif()
set(LLVM_PREBUILT "${CMAKE_ANDROID_NDK}/toolchains/llvm/prebuilt/${HOST_TAG}")
file(GLOB CPP_STATIC
    "${LLVM_PREBUILT}/sysroot/usr/lib/aarch64-linux-android/2[6-9]/libc++.a"
    "${LLVM_PREBUILT}/sysroot/usr/lib/aarch64-linux-android/3[0-5]/libc++.a")
list(SORT CPP_STATIC)
list(GET CPP_STATIC 0 CPP_STATIC)
file(GLOB BUILTIN_RT "${LLVM_PREBUILT}/lib/clang/*/lib/linux/libclang_rt.builtins-aarch64-android.a")

find_library(log-lib log)

target_link_libraries(cactusbridge
    cactus
    ${log-lib}
    android
    ${BUILTIN_RT}
    ${CPP_STATIC})

enable_language(CXX)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(LL ${CMAKE_CURRENT_SOURCE_DIR}/../../../build/engine/llama)
foreach(flag BUILD_SHARED_LIBS LLAMA_BUILD_COMMON LLAMA_BUILD_TOOLS LLAMA_BUILD_EXAMPLES LLAMA_BUILD_TESTS LLAMA_BUILD_SERVER GGML_NATIVE GGML_OPENMP GGML_LLAMAFILE GGML_CPU_KLEIDIAI GGML_BACKEND_DL)
    set(${flag} OFF CACHE BOOL "" FORCE)
endforeach()
set(GGML_CPU_ARM_ARCH armv8-a CACHE STRING "" FORCE)
add_subdirectory(${LL} llama-build EXCLUDE_FROM_ALL)
set(M ${LL}/tools/mtmd)
add_library(askvision SHARED ask.cpp ${M}/mtmd.cpp ${M}/mtmd-audio.cpp ${M}/clip.cpp ${M}/mtmd-helper.cpp)
target_include_directories(askvision PRIVATE ${M} ${LL} ${LL}/vendor)
target_link_libraries(askvision PRIVATE llama ggml android log)
target_link_options(askvision PRIVATE -Wl,--exclude-libs,ALL -Wl,-z,max-page-size=16384)
