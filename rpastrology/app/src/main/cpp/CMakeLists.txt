cmake_minimum_required(VERSION 3.22.1)
project("swisseph_jni" C)

# Official Swiss Ephemeris C source (Astrodienst AG), vendored verbatim in
# swisseph/ from https://github.com/aloistr/swisseph. Licensed under the
# GNU AGPL-3.0; see ../../../../LICENSE in this module.
set(SWISSEPH_DIR "${CMAKE_CURRENT_SOURCE_DIR}/swisseph")

add_library(swisseph_jni SHARED
    swisseph_jni.c
    ${SWISSEPH_DIR}/swecl.c
    ${SWISSEPH_DIR}/swedate.c
    ${SWISSEPH_DIR}/swehel.c
    ${SWISSEPH_DIR}/swehouse.c
    ${SWISSEPH_DIR}/swejpl.c
    ${SWISSEPH_DIR}/swemmoon.c
    ${SWISSEPH_DIR}/swemplan.c
    ${SWISSEPH_DIR}/sweph.c
    ${SWISSEPH_DIR}/swephlib.c
)

target_include_directories(swisseph_jni PRIVATE ${SWISSEPH_DIR})
if(MSVC)
    target_compile_options(swisseph_jni PRIVATE /O2)
else()
    target_compile_options(swisseph_jni PRIVATE -O2)
endif()

# Android's NDK toolchain defines ANDROID. Desktop JVM builds use the host
# JNI headers and do not link Android's log library.
if(ANDROID)
    target_link_libraries(swisseph_jni m log)
else()
    find_package(JNI REQUIRED)
    target_include_directories(swisseph_jni PRIVATE ${JNI_INCLUDE_DIRS})
    if(NOT WIN32)
        target_link_libraries(swisseph_jni m)
    endif()

    # Keep the Android output name (libswisseph_jni.so), while giving the
    # desktop artifacts the names used by the portable Windows/Linux bundles.
    if(WIN32)
        set_target_properties(swisseph_jni PROPERTIES OUTPUT_NAME "swisseph_jni")
    elseif(UNIX)
        set_target_properties(swisseph_jni PROPERTIES OUTPUT_NAME "swisseph")
    endif()

    # Multi-config generators (Visual Studio) still put the library directly
    # in the desktop build directory, where the Gradle test/run tasks look.
    set_target_properties(swisseph_jni PROPERTIES
        RUNTIME_OUTPUT_DIRECTORY "${CMAKE_BINARY_DIR}"
        LIBRARY_OUTPUT_DIRECTORY "${CMAKE_BINARY_DIR}"
    )
    foreach(CONFIG DEBUG RELEASE RELWITHDEBINFO MINSIZEREL)
        set_target_properties(swisseph_jni PROPERTIES
            "RUNTIME_OUTPUT_DIRECTORY_${CONFIG}" "${CMAKE_BINARY_DIR}"
            "LIBRARY_OUTPUT_DIRECTORY_${CONFIG}" "${CMAKE_BINARY_DIR}"
        )
    endforeach()
endif()
