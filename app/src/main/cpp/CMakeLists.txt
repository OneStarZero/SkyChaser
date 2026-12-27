cmake_minimum_required(VERSION 3.22.1)
project(sky_ncnn CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# ---------------------------------------------------------------
# ncnn 预编译静态库（按 ABI 分目录）
# app/src/main/cpp/ncnn/<abi>/include/ncnn/*.h
# app/src/main/cpp/ncnn/<abi>/lib/libncnn.a
# ---------------------------------------------------------------
set(NCNN_ROOT "${CMAKE_CURRENT_SOURCE_DIR}/ncnn")

set(NCNN_INCLUDE_DIR "${NCNN_ROOT}/${ANDROID_ABI}/include")
if(NOT EXISTS "${NCNN_INCLUDE_DIR}")
    set(NCNN_INCLUDE_DIR "${NCNN_ROOT}/include")
endif()

set(NCNN_LIB_DIR "${NCNN_ROOT}/${ANDROID_ABI}/lib")
if(NOT EXISTS "${NCNN_LIB_DIR}")
    set(NCNN_LIB_DIR "${NCNN_ROOT}/lib/${ANDROID_ABI}")
endif()

if(EXISTS "${NCNN_LIB_DIR}/libncnn.a")
    set(NCNN_LIB "${NCNN_LIB_DIR}/libncnn.a")
elseif(EXISTS "${NCNN_LIB_DIR}/libncnn.so")
    # 用 .so 时还需手动放进 jniLibs，推荐用静态库
    set(NCNN_LIB "${NCNN_LIB_DIR}/libncnn.so")
else()
    message(FATAL_ERROR "libncnn not found for ${ANDROID_ABI} in ${NCNN_LIB_DIR}")
endif()

add_library(sky_ncnn SHARED yolo_ncnn.cpp)

target_include_directories(sky_ncnn PRIVATE "${NCNN_INCLUDE_DIR}")

target_compile_options(sky_ncnn PRIVATE
        -O2
        -fopenmp
        -fno-rtti
        -fno-exceptions
        -Wno-unused-function
)

target_link_options(sky_ncnn PRIVATE -fopenmp)

target_link_libraries(sky_ncnn
        "${NCNN_LIB}"
        jnigraphics
        android
        log
)
