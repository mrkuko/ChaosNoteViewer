# The test driver of src/Updater.cpp (see main.cpp). Build it with the same Qt as the app:
#   cmake -S desktop/tests/updater -B build-updtest -DCMAKE_PREFIX_PATH=<Qt> && cmake --build build-updtest
cmake_minimum_required(VERSION 3.21)
project(updtest LANGUAGES CXX)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_AUTOMOC ON)
find_package(Qt6 6.5 REQUIRED COMPONENTS Core Network Qml)
add_executable(updtest main.cpp ../../src/Updater.cpp ../../src/Updater.h)
target_include_directories(updtest PRIVATE ../../src)
target_link_libraries(updtest PRIVATE Qt6::Core Qt6::Network Qt6::Qml)
