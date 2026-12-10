cmake_minimum_required(VERSION 3.22.1)
project(stratos_jni LANGUAGES CXX)

add_library(stratos_jni SHARED
    stratos_jni_bridge.cpp
)

find_library(log-lib log)
find_library(android-lib android)
find_library(dl-lib dl)

target_link_libraries(stratos_jni
    ${log-lib}
    ${android-lib}
    ${dl-lib}
)
