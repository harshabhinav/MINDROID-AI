cmake_minimum_required(VERSION 3.22)
project(mindroid_llm LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# llama.cpp b12870, vendored (core library, CPU backend, mtmd for images, headers; see llama.cpp/LICENSE).
# Its options are passed from llm-engine/build.gradle.kts.
add_subdirectory(llama.cpp build-llama)

add_library(mindroid_llm SHARED mindroid_llm.cpp)
target_link_libraries(mindroid_llm PRIVATE llama mtmd ggml log)
