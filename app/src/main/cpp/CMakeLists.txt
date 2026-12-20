cmake_minimum_required(VERSION 3.22.1)
project(bgstudio_upscaler LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(ncnn_DIR "${CMAKE_SOURCE_DIR}/ncnn-android-vulkan/${ANDROID_ABI}/lib/cmake/ncnn")
find_package(ncnn REQUIRED)

add_library(bgstudio_upscaler SHARED upscaler_jni.cpp)

target_link_libraries(
    bgstudio_upscaler
    ncnn
    jnigraphics
    android
    log
)
