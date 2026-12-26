cmake_minimum_required(VERSION 3.22.1)
project(emu7en C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_C_STANDARD 99)

find_package(oboe REQUIRED CONFIG)

# rcheevos скачивается cores/fetch_rcheevos.sh в third_party/.
set(RC ${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party/rcheevos)
file(GLOB RC_SOURCES
    ${RC}/src/api/*.c
    ${RC}/src/client/*.c
    ${RC}/src/hash/*.c
    ${RC}/src/libretro/*.c
    ${RC}/src/runtime/*.c
    ${RC}/src/util/*.c)
# Интеграция RAIntegration нужна только Windows-эмуляторам.
list(FILTER RC_SOURCES EXCLUDE REGEX "rc_client_raintegration\\.c$")

add_library(rcheevos STATIC ${RC_SOURCES})
target_include_directories(rcheevos PUBLIC ${RC}/include ${RC}/src ${RC}/src/libretro ${CMAKE_CURRENT_SOURCE_DIR})
target_compile_definitions(rcheevos PUBLIC
    RC_CLIENT_SUPPORTS_HASH RC_HASH_NO_DISC RC_HASH_NO_ZIP RC_HASH_NO_ENCRYPTED)
target_compile_options(rcheevos PRIVATE -w -fno-signed-char -D_GNU_SOURCE)

add_library(emu7en SHARED host.cpp audio.cpp video.cpp jni.cpp achievements.cpp)
target_compile_options(emu7en PRIVATE -Wall -Wextra -Wno-unused-parameter)
target_link_libraries(emu7en oboe::oboe rcheevos android EGL GLESv3 log dl)
