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
target_compile_options(swisseph_jni PRIVATE -O2)
target_link_libraries(swisseph_jni m log)
