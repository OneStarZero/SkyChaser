cmake_minimum_required(VERSION 3.22.1)
project(sky_ncnn CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(NCNN_ROOT ${CMAKE_SOURCE_DIR}/ncnn)
set(NCNN_INCLUDE ${NCNN_ROOT}/include)
set(NCNN_LIB ${NCNN_ROOT}/${ANDROID_ABI}/lib/libncnn.a)

add_library(sky_ncnn SHARED yolo_ncnn.cpp)
target_include_directories(sky_ncnn PRIVATE ${NCNN_INCLUDE})
target_link_libraries(sky_ncnn PRIVATE ${NCNN_LIB} android log jnigraphics)

target_compile_options(sky_ncnn PRIVATE -fopenmp)
target_link_libraries(sky_ncnn PRIVATE -fopenmp -static-openmp)
